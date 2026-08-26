package com.liar.aimodcreator.client;

import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.repository.PackRepository;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.concurrent.CompletableFuture;

public final class GeneratedResourceReloader {
    private GeneratedResourceReloader() {
    }

    public static CompletableFuture<Void> installAndReload(String itemId, byte[] png) {
        Minecraft minecraft = Minecraft.getInstance();
        Path packRoot = minecraft.getResourcePackDirectory()
                .resolve(GeneratedResourcePackWriter.PACK_FOLDER_NAME);
        var format = SharedConstants.getCurrentVersion().packVersion(net.minecraft.server.packs.PackType.CLIENT_RESOURCES);

        try {
            new GeneratedResourcePackWriter(packRoot, format.major(), format.minor()).install(itemId, png);
        } catch (IOException | IllegalArgumentException error) {
            return CompletableFuture.failedFuture(error);
        }

        return reloadPack(minecraft, itemId);
    }

    public static CompletableFuture<Void> removeAndReload(String itemId) {
        Minecraft minecraft = Minecraft.getInstance();
        Path packRoot = minecraft.getResourcePackDirectory()
                .resolve(GeneratedResourcePackWriter.PACK_FOLDER_NAME);
        var format = SharedConstants.getCurrentVersion().packVersion(net.minecraft.server.packs.PackType.CLIENT_RESOURCES);
        try {
            new GeneratedResourcePackWriter(packRoot, format.major(), format.minor()).remove(itemId);
        } catch (IOException | IllegalArgumentException error) {
            return CompletableFuture.failedFuture(error);
        }
        return reloadPack(minecraft, itemId);
    }

    private static CompletableFuture<Void> reloadPack(Minecraft minecraft, String itemId) {
        PackRepository repository = minecraft.getResourcePackRepository();
        repository.reload();
        if (!repository.isAvailable(GeneratedResourcePackWriter.PACK_ID)) {
            return CompletableFuture.failedFuture(
                    new IOException("Minecraft did not discover generated resource pack "
                            + GeneratedResourcePackWriter.PACK_ID)
            );
        }
        if (!repository.getSelectedIds().contains(GeneratedResourcePackWriter.PACK_ID)
                && !repository.addPack(GeneratedResourcePackWriter.PACK_ID)) {
            return CompletableFuture.failedFuture(
                    new IOException("Minecraft could not select the generated resource pack")
            );
        }

        return minecraft.reloadResourcePacks().whenComplete((ignored, error) -> minecraft.execute(() -> {
            if (minecraft.player == null) {
                return;
            }
            if (error == null) {
                minecraft.player.sendSystemMessage(
                        Component.literal("[AI Creator] ✓ テクスチャを反映しました: " + itemId)
                );
            } else {
                minecraft.player.sendSystemMessage(
                        Component.literal("[AI Creator] テクスチャの反映に失敗しました。")
                );
            }
        }));
    }

    public static CompletableFuture<Void> restoreOnStartup(Minecraft minecraft) {
        Path packRoot = minecraft.getResourcePackDirectory()
                .resolve(GeneratedResourcePackWriter.PACK_FOLDER_NAME);
        if (!Files.isRegularFile(packRoot.resolve("pack.mcmeta"))) {
            return CompletableFuture.completedFuture(null);
        }
        PackRepository repository = minecraft.getResourcePackRepository();
        repository.reload();
        if (!repository.isAvailable(GeneratedResourcePackWriter.PACK_ID)) {
            return CompletableFuture.failedFuture(
                    new IOException("Minecraft did not rediscover the generated resource pack")
            );
        }
        if (!repository.getSelectedIds().contains(GeneratedResourcePackWriter.PACK_ID)
                && !repository.addPack(GeneratedResourcePackWriter.PACK_ID)) {
            return CompletableFuture.failedFuture(
                    new IOException("Minecraft could not select the generated resource pack")
            );
        }
        return minecraft.reloadResourcePacks();
    }
}
