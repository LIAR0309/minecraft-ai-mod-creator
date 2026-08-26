package com.liar.aimodcreator.network;

import com.liar.aimodcreator.backend.BackendGenerationClient;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import com.liar.aimodcreator.backend.BackendManagementClient;

public final class AiCreatorNetworking {
    private AiCreatorNetworking() {
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().registerLarge(
                GeneratedTexturePayload.TYPE,
                GeneratedTexturePayload.CODEC,
                1_100_000
        );
        PayloadTypeRegistry.clientboundPlay().registerLarge(
                ResourceSyncPayload.TYPE,
                ResourceSyncPayload.CODEC,
                1_100_000
        );
        PayloadTypeRegistry.serverboundPlay().register(
                ReloadResultPayload.TYPE,
                ReloadResultPayload.CODEC
        );
        ServerPlayNetworking.registerGlobalReceiver(
                ReloadResultPayload.TYPE,
                (payload, context) -> context.server().execute(
                        () -> BackendGenerationClient.handleReloadResult(context.player(), payload)
                )
        );
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                BackendManagementClient.refreshRegistry(handler.getPlayer())
        );
    }
}
