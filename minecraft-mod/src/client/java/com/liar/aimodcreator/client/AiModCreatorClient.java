package com.liar.aimodcreator.client;

import com.liar.aimodcreator.network.GeneratedTexturePayload;
import com.liar.aimodcreator.network.ReloadResultPayload;
import com.liar.aimodcreator.network.ResourceSyncPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;

public final class AiModCreatorClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientLifecycleEvents.CLIENT_STARTED.register(client ->
                GeneratedResourceReloader.restoreOnStartup(client).exceptionally(error -> {
                    com.liar.aimodcreator.AiModCreator.LOGGER.error(
                            "Could not restore generated resource pack on startup", error
                    );
                    return null;
                })
        );
        ClientPlayNetworking.registerGlobalReceiver(
                GeneratedTexturePayload.TYPE,
                (payload, context) -> GeneratedResourceReloader
                        .installAndReload(payload.itemId(), payload.texture())
                        .whenComplete((ignored, error) -> context.client().execute(() ->
                                ClientPlayNetworking.send(new ReloadResultPayload(
                                        payload.requestId(),
                                        error == null,
                                        error == null ? "ok" : safeMessage(error)
                                ))
                        ))
        );
        ClientPlayNetworking.registerGlobalReceiver(
                ResourceSyncPayload.TYPE,
                (payload, context) -> {
                    var future = payload.remove()
                            ? GeneratedResourceReloader.removeAndReload(payload.itemId())
                            : GeneratedResourceReloader.installAndReload(payload.itemId(), payload.texture());
                    future.exceptionally(error -> {
                        com.liar.aimodcreator.AiModCreator.LOGGER.error(
                                "Generated resource synchronization failed", error
                        );
                        context.client().execute(() -> context.player().sendSystemMessage(
                                net.minecraft.network.chat.Component.literal(
                                        "[AI Creator] リソース同期に失敗しました。"
                                )
                        ));
                        return null;
                    });
                }
        );
    }

    private static String safeMessage(Throwable error) {
        String message = error.getMessage();
        if (message == null || message.isBlank()) {
            return error.getClass().getSimpleName();
        }
        return message.substring(0, Math.min(message.length(), 300));
    }
}
