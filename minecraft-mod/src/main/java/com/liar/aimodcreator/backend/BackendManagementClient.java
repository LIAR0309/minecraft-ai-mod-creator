package com.liar.aimodcreator.backend;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.liar.aimodcreator.AiModCreator;
import com.liar.aimodcreator.config.AiCreatorConfig;
import com.liar.aimodcreator.network.ResourceSyncPayload;
import com.liar.aimodcreator.item.RuntimeGeneratedRegistry;
import com.liar.aimodcreator.item.GeneratedItems;
import com.liar.aimodcreator.item.GeneratedStackFactory;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public final class BackendManagementClient {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private BackendManagementClient() {
    }

    public static void list(ServerPlayer player) {
        request(player, "items", "GET", json -> {
            JsonObject items = json.getAsJsonObject("items");
            if (items.isEmpty()) {
                return "[AI Creator] 生成済みアイテムはありません。";
            }
            StringBuilder output = new StringBuilder("[AI Creator] 生成済みアイテム:");
            items.entrySet().stream().limit(12).forEach(entry -> output
                    .append("\n- ")
                    .append(entry.getKey())
                    .append(" — ")
                    .append(entry.getValue().getAsJsonObject().get("display_name").getAsString()));
            return output.toString();
        }, (current, json) -> { });
    }

    public static void info(ServerPlayer player, String itemId) {
        request(player, "items/" + itemId, "GET", json -> {
            StringBuilder output = new StringBuilder("[AI Creator] ")
                    .append(json.get("display_name").getAsString())
                    .append(" (").append(json.get("id").getAsString()).append(")")
                    .append("\n種類: ").append(json.get("type").getAsString())
                    .append(" / レア度: ").append(json.get("rarity").getAsString())
                    .append("\n").append(json.get("description").getAsString());
            if (json.has("food") && !json.get("food").isJsonNull()) {
                JsonObject food = json.getAsJsonObject("food");
                output.append("\n満腹度: ").append(food.get("nutrition").getAsInt());
            }
            return output.toString();
        }, (current, json) -> { });
    }

    public static void delete(ServerPlayer player, String itemId) {
        request(player, "items/" + itemId, "DELETE", json ->
                "[AI Creator] ✓ 削除しました: "
                        + json.getAsJsonObject("generated_item").get("display_name").getAsString()
        , (current, json) -> {
            RuntimeGeneratedRegistry.remove(itemId);
            ServerPlayNetworking.send(
                    current,
                    new ResourceSyncPayload(itemId, true, new byte[0])
            );
        });
    }

    public static void undo(ServerPlayer player) {
        request(player, "undo", "POST", json -> {
            JsonObject item = json.getAsJsonObject("generated_item");
            String status = json.get("status").getAsString();
            return "[AI Creator] ✓ Undo: " + item.get("display_name").getAsString()
                    + ("restored".equals(status) ? "を復元しました。" : "を取り消しました。");
        }, (current, json) -> {
            JsonObject item = json.getAsJsonObject("generated_item");
            String itemId = item.get("id").getAsString();
            if ("restored".equals(json.get("status").getAsString())) {
                RuntimeGeneratedRegistry.add(itemId);
                restoreInventoryStacks(current, item);
                syncTexture(current, itemId);
            } else {
                RuntimeGeneratedRegistry.remove(itemId);
                ServerPlayNetworking.send(
                        current,
                        new ResourceSyncPayload(itemId, true, new byte[0])
                );
            }
        });
    }

    public static void status(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        UUID playerId = player.getUUID();
        HttpRequest request = HttpRequest.newBuilder(
                        AiCreatorConfig.get().httpBaseUri().resolve("health")
                )
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();
        HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenAccept(response -> {
                    JsonObject health = JsonParser.parseString(response.body()).getAsJsonObject();
                    boolean configured = health.get("configured").getAsBoolean();
                    String message = "[AI Creator] Backend: " + health.get("status").getAsString()
                            + " / LLM: " + health.get("llm_provider").getAsString()
                            + " / Texture: " + health.get("texture_provider").getAsString()
                            + (configured ? " / ready" : " / API KeyまたはProvider設定が必要です");
                    server.execute(() -> {
                        ServerPlayer current = server.getPlayerList().getPlayer(playerId);
                        if (current != null) {
                            if (!message.isBlank()) {
                                current.sendSystemMessage(Component.literal(message));
                            }
                        }
                    });
                })
                .exceptionally(error -> {
                    server.execute(() -> {
                        ServerPlayer current = server.getPlayerList().getPlayer(playerId);
                        if (current != null) {
                            current.sendSystemMessage(Component.literal("[AI Creator] Backend: offline"));
                        }
                    });
                    return null;
                });
    }

    public static void refreshRegistry(ServerPlayer player) {
        refreshRegistry(player.level().getServer(), player.getUUID(), 20);
    }

    private static void refreshRegistry(MinecraftServer server, UUID playerId, int attemptsLeft) {
        String worldId = BackendGenerationClient.stableWorldId(server);
        HttpRequest request = HttpRequest.newBuilder(
                        AiCreatorConfig.get().httpBaseUri().resolve(
                                "worlds/" + worldId + "/items"
                        )
                )
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();
        HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenAccept(response -> {
                    if (response.statusCode() >= 300) {
                        retryRegistryRefresh(server, playerId, attemptsLeft);
                        return;
                    }
                    JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
                    server.execute(() -> {
                        if (server.getPlayerList().getPlayer(playerId) != null) {
                            RuntimeGeneratedRegistry.replace(json.getAsJsonObject("items").keySet());
                        }
                    });
                })
                .exceptionally(error -> {
                    retryRegistryRefresh(server, playerId, attemptsLeft);
                    return null;
                });
    }

    private static void retryRegistryRefresh(
            MinecraftServer server,
            UUID playerId,
            int attemptsLeft
    ) {
        if (attemptsLeft <= 1) {
            AiModCreator.LOGGER.warn("Could not refresh generated item registry after startup");
            server.execute(() -> {
                ServerPlayer current = server.getPlayerList().getPlayer(playerId);
                if (current != null) {
                    current.sendSystemMessage(Component.literal(
                            "[AI Creator] Worldデータの初期同期に失敗しました。/aic statusを確認してください。"
                    ));
                }
            });
            return;
        }
        CompletableFuture.runAsync(
                () -> server.execute(() -> {
                    ServerPlayer current = server.getPlayerList().getPlayer(playerId);
                    if (current != null) {
                        refreshRegistry(server, playerId, attemptsLeft - 1);
                    }
                }),
                CompletableFuture.delayedExecutor(250, TimeUnit.MILLISECONDS)
        );
    }

    private static void request(
            ServerPlayer player,
            String relativePath,
            String method,
            java.util.function.Function<JsonObject, String> formatter,
            java.util.function.BiConsumer<ServerPlayer, JsonObject> successAction
    ) {
        MinecraftServer server = player.level().getServer();
        UUID playerId = player.getUUID();
        String worldId = BackendGenerationClient.stableWorldId(server);
        HttpRequest.Builder builder = HttpRequest.newBuilder(
                        AiCreatorConfig.get().httpBaseUri()
                                .resolve("worlds/" + worldId + "/" + relativePath)
                )
                .timeout(Duration.ofSeconds(10));
        HttpRequest request = switch (method) {
            case "DELETE" -> builder.DELETE().build();
            case "POST" -> builder.POST(HttpRequest.BodyPublishers.noBody()).build();
            default -> builder.GET().build();
        };
        HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenAccept(response -> {
                    JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
                    String message = response.statusCode() < 300
                            ? formatter.apply(json)
                            : "[AI Creator] " + json.get("message").getAsString();
                    server.execute(() -> {
                        ServerPlayer current = server.getPlayerList().getPlayer(playerId);
                        if (current != null) {
                            if (response.statusCode() < 300) {
                                successAction.accept(current, json);
                            }
                            current.sendSystemMessage(Component.literal(message));
                        }
                    });
                })
                .exceptionally(error -> {
                    AiModCreator.LOGGER.warn("Management request failed", error);
                    server.execute(() -> {
                        ServerPlayer current = server.getPlayerList().getPlayer(playerId);
                        if (current != null) {
                            current.sendSystemMessage(Component.literal(
                                    "[AI Creator] AIサーバーへ接続できません。"
                            ));
                        }
                    });
                    return null;
                });
    }

    private static void syncTexture(ServerPlayer player, String itemId) {
        MinecraftServer server = player.level().getServer();
        UUID playerId = player.getUUID();
        String worldId = BackendGenerationClient.stableWorldId(server);
        HttpRequest request = HttpRequest.newBuilder(
                        AiCreatorConfig.get().httpBaseUri().resolve(
                                "worlds/" + worldId + "/assets/textures/item/" + itemId + ".png"
                        )
                )
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();
        HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray())
                .thenAccept(response -> server.execute(() -> {
                    ServerPlayer current = server.getPlayerList().getPlayer(playerId);
                    if (current != null && response.statusCode() == 200) {
                        ServerPlayNetworking.send(
                                current,
                                new ResourceSyncPayload(itemId, false, response.body())
                        );
                    }
                }))
                .exceptionally(error -> {
                    AiModCreator.LOGGER.warn("Could not sync restored texture", error);
                    return null;
                });
    }

    private static void restoreInventoryStacks(ServerPlayer player, JsonObject itemSpec) {
        String itemId = itemSpec.get("id").getAsString();
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            var stack = player.getInventory().getItem(slot);
            if (itemId.equals(stack.get(GeneratedItems.GENERATED_ITEM_ID))) {
                GeneratedStackFactory.apply(stack, itemSpec);
            }
        }
    }
}
