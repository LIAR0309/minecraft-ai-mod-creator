package com.liar.aimodcreator.backend;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.liar.aimodcreator.AiModCreator;
import com.liar.aimodcreator.config.AiCreatorConfig;
import com.liar.aimodcreator.item.GeneratedStackFactory;
import com.liar.aimodcreator.item.RuntimeGeneratedRegistry;
import com.liar.aimodcreator.network.GeneratedTexturePayload;
import com.liar.aimodcreator.network.ReloadResultPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.item.ItemStack;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;

public final class BackendGenerationClient {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    private static final Gson GSON = new Gson();
    private static final Map<String, PendingGeneration> PENDING = new ConcurrentHashMap<>();
    private static final Map<UUID, ActiveGeneration> ACTIVE = new ConcurrentHashMap<>();

    private BackendGenerationClient() {
    }

    public static void generate(ServerPlayer player, String prompt) {
        if (ACTIVE.containsKey(player.getUUID())) {
            player.sendSystemMessage(Component.literal(
                    "[AI Creator] 生成処理が進行中です。/aic cancel で中止できます。"
            ));
            return;
        }
        MinecraftServer server = player.level().getServer();
        String requestId = UUID.randomUUID().toString();
        String worldId = stableWorldId(server);
        JsonObject request = createGenerationRequest(requestId, prompt, worldId);

        player.sendSystemMessage(Component.literal("[AI Creator] AIサーバーへ接続しています..."));
        HTTP.newWebSocketBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .buildAsync(
                        AiCreatorConfig.get().webSocketUri(),
                        new GenerationListener(server, player.getUUID(), requestId, GSON.toJson(request))
                )
                .exceptionally(error -> {
                    sendMessage(server, player.getUUID(),
                            "[AI Creator] AIサーバーに接続できません。ai-serverを起動してください。");
                    AiModCreator.LOGGER.warn("Could not connect to AI server", error);
                    return null;
                });
    }

    public static void cancel(ServerPlayer player) {
        ActiveGeneration active = ACTIVE.remove(player.getUUID());
        if (active == null) {
            player.sendSystemMessage(Component.literal("[AI Creator] 実行中の生成処理はありません。"));
            return;
        }
        active.webSocket().abort();
        abortPrepared(active.requestId());
        PENDING.remove(active.requestId());
        player.sendSystemMessage(Component.literal("[AI Creator] 生成処理をキャンセルしました。"));
    }

    public static void handleReloadResult(ServerPlayer player, ReloadResultPayload result) {
        PendingGeneration pending = PENDING.remove(result.requestId());
        if (pending == null || !pending.playerId().equals(player.getUUID())) {
            player.sendSystemMessage(Component.literal("[AI Creator] 期限切れの生成応答を無視しました。"));
            return;
        }
        if (!result.success()) {
            abortPrepared(result.requestId());
            player.sendSystemMessage(Component.literal("[AI Creator] 反映に失敗しました: " + result.message()));
            return;
        }
        commitAndGive(player.level().getServer(), player.getUUID(), result.requestId(), pending);
    }

    private static void commitAndGive(
            MinecraftServer server,
            UUID playerId,
            String requestId,
            PendingGeneration pending
    ) {
        HttpRequest request = HttpRequest.newBuilder(
                        AiCreatorConfig.get().httpBaseUri().resolve("generations/" + requestId + "/commit")
                )
                .timeout(Duration.ofSeconds(15))
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        HTTP.sendAsync(request, HttpResponse.BodyHandlers.discarding())
                .thenAccept(response -> {
                    if (response.statusCode() != 200) {
                        throw new IllegalStateException("Commit endpoint returned HTTP " + response.statusCode());
                    }
                    server.execute(() -> giveGeneratedItem(server, playerId, pending));
                })
                .exceptionally(error -> {
                    AiModCreator.LOGGER.error("Could not commit prepared generation", error);
                    sendMessage(server, playerId, "[AI Creator] 生成物を安全に保存できなかったため付与を中止しました。");
                    abortPrepared(requestId);
                    return null;
                });
    }

    private static void giveGeneratedItem(
            MinecraftServer server,
            UUID playerId,
            PendingGeneration pending
    ) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        if (player == null) {
            return;
        }
        try {
            RuntimeGeneratedRegistry.add(pending.itemSpec().get("id").getAsString());
            ItemStack stack = GeneratedStackFactory.create(pending.itemSpec());
            if (!player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
            player.sendSystemMessage(Component.literal(
                    "[AI Creator] ✓ " + pending.itemSpec().get("display_name").getAsString() + "を追加しました！"
            ));
        } catch (RuntimeException error) {
            AiModCreator.LOGGER.error("Could not construct generated item", error);
            player.sendSystemMessage(Component.literal("[AI Creator] アイテムデータの適用に失敗しました。"));
        }
    }

    private static void abortPrepared(String requestId) {
        HttpRequest request = HttpRequest.newBuilder(
                        AiCreatorConfig.get().httpBaseUri().resolve("generations/" + requestId)
                )
                .timeout(Duration.ofSeconds(5))
                .DELETE()
                .build();
        HTTP.sendAsync(request, HttpResponse.BodyHandlers.discarding())
                .exceptionally(error -> {
                    AiModCreator.LOGGER.warn("Could not abort prepared generation " + requestId, error);
                    return null;
                });
    }

    private static void fetchAndSend(
            MinecraftServer server,
            UUID playerId,
            String requestId,
            JsonObject itemSpec,
            String textureUrl
    ) {
        String itemId = itemSpec.get("id").getAsString();
        URI assetUri = AiCreatorConfig.get().httpBaseUri().resolve(textureUrl);
        HttpRequest request = HttpRequest.newBuilder(assetUri)
                .timeout(Duration.ofSeconds(15))
                .GET()
                .build();
        HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray())
                .thenAccept(response -> {
                    if (response.statusCode() != 200 || response.body().length > 1_048_576) {
                        throw new IllegalStateException("Texture endpoint returned HTTP " + response.statusCode());
                    }
                    server.execute(() -> {
                        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
                        if (player == null || !ServerPlayNetworking.canSend(player, GeneratedTexturePayload.TYPE)) {
                            sendMessage(server, playerId, "[AI Creator] クライアントへ生成物を送信できません。");
                            return;
                        }
                        PENDING.put(requestId, new PendingGeneration(playerId, itemSpec));
                        ServerPlayNetworking.send(
                                player,
                                new GeneratedTexturePayload(requestId, itemId, response.body())
                        );
                        player.sendSystemMessage(Component.literal("[AI Creator] リソースを再読み込みしています..."));
                    });
                })
                .exceptionally(error -> {
                    AiModCreator.LOGGER.error("Could not fetch generated texture", error);
                    sendMessage(server, playerId, "[AI Creator] 生成テクスチャの取得に失敗しました。");
                    return null;
                });
    }

    private static void sendMessage(MinecraftServer server, UUID playerId, String message) {
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            if (player != null) {
                player.sendSystemMessage(Component.literal(message));
            }
        });
    }

    static String stableWorldId(String levelName) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(levelName.getBytes(StandardCharsets.UTF_8));
            return "world_" + HexFormat.of().formatHex(digest, 0, 12);
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("Java runtime does not provide SHA-256", error);
        }
    }

    static String stableWorldId(MinecraftServer server) {
        var saveRoot = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        var saveDirectory = saveRoot.getFileName();
        return stableWorldId(saveDirectory == null ? saveRoot.toString() : saveDirectory.toString());
    }

    static JsonObject createGenerationRequest(String requestId, String prompt, String worldId) {
        JsonObject request = new JsonObject();
        request.addProperty("protocol_version", 1);
        request.addProperty("request_id", requestId);
        request.addProperty("prompt", prompt);
        request.addProperty("world_id", worldId);
        return request;
    }

    static JsonObject parseGenerationEvent(String expectedRequestId, String eventJson) {
        JsonObject event = JsonParser.parseString(eventJson).getAsJsonObject();
        if (!event.has("request_id")
                || !expectedRequestId.equals(event.get("request_id").getAsString())) {
            throw new IllegalArgumentException("Mismatched request ID from AI server");
        }
        if (!event.has("type")) {
            throw new IllegalArgumentException("AI server event is missing its type");
        }
        String type = event.get("type").getAsString();
        if (!type.equals("progress") && !type.equals("completed") && !type.equals("error")) {
            throw new IllegalArgumentException("Unknown AI server event");
        }
        return event;
    }

    private record PendingGeneration(UUID playerId, JsonObject itemSpec) {
    }

    private record ActiveGeneration(String requestId, WebSocket webSocket) {
    }

    private static final class GenerationListener implements WebSocket.Listener {
        private final MinecraftServer server;
        private final UUID playerId;
        private final String requestId;
        private final String requestJson;
        private final StringBuilder message = new StringBuilder();

        private GenerationListener(
                MinecraftServer server,
                UUID playerId,
                String requestId,
                String requestJson
        ) {
            this.server = server;
            this.playerId = playerId;
            this.requestId = requestId;
            this.requestJson = requestJson;
        }

        @Override
        public void onOpen(WebSocket webSocket) {
            ACTIVE.put(playerId, new ActiveGeneration(requestId, webSocket));
            webSocket.sendText(requestJson, true);
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            message.append(data);
            if (last) {
                String eventJson = message.toString();
                message.setLength(0);
                handleEvent(webSocket, eventJson);
            }
            webSocket.request(1);
            return null;
        }

        private void handleEvent(WebSocket webSocket, String eventJson) {
            try {
                JsonObject event = parseGenerationEvent(requestId, eventJson);
                switch (event.get("type").getAsString()) {
                    case "progress" -> sendMessage(
                            server,
                            playerId,
                            "[AI Creator] " + event.get("message").getAsString()
                    );
                    case "completed" -> {
                        JsonObject item = event.getAsJsonObject("generated_item");
                        fetchAndSend(
                                server,
                                playerId,
                                requestId,
                                item,
                                event.get("texture_url").getAsString()
                        );
                        webSocket.sendClose(WebSocket.NORMAL_CLOSURE, "complete");
                    }
                    case "error" -> {
                        sendMessage(server, playerId, "[AI Creator] " + event.get("message").getAsString());
                        webSocket.sendClose(WebSocket.NORMAL_CLOSURE, "error");
                    }
                    default -> throw new IllegalStateException("Validated event type became unknown");
                }
            } catch (RuntimeException error) {
                AiModCreator.LOGGER.error("Invalid AI server response", error);
                sendMessage(server, playerId, "[AI Creator] AIサーバーの応答を読み取れませんでした。");
                webSocket.abort();
            }
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            ACTIVE.remove(playerId);
            AiModCreator.LOGGER.error("AI server WebSocket failed", error);
            sendMessage(server, playerId, "[AI Creator] AIサーバーとの通信に失敗しました。");
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            ACTIVE.remove(playerId);
            return WebSocket.Listener.super.onClose(webSocket, statusCode, reason);
        }
    }
}
