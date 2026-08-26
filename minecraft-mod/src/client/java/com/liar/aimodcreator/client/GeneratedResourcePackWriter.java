package com.liar.aimodcreator.client;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.regex.Pattern;

public final class GeneratedResourcePackWriter {
    public static final String PACK_FOLDER_NAME = "aimodcreator-generated";
    public static final String PACK_ID = "file/" + PACK_FOLDER_NAME;
    private static final Pattern SAFE_ITEM_ID = Pattern.compile("[a-z][a-z0-9_]{1,47}");
    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a
    };

    private final Path packRoot;
    private final int packFormatMajor;
    private final int packFormatMinor;

    public GeneratedResourcePackWriter(Path packRoot, int packFormatMajor, int packFormatMinor) {
        this.packRoot = packRoot.toAbsolutePath().normalize();
        this.packFormatMajor = packFormatMajor;
        this.packFormatMinor = packFormatMinor;
    }

    public void install(String itemId, byte[] png) throws IOException {
        validateItemId(itemId);
        validateTexture(png);

        writeText(safeResolve("pack.mcmeta"), """
                {
                  "pack": {
                    "description": "AI MOD Creator generated resources",
                    "min_format": [%d, %d],
                    "max_format": [%d, %d]
                  }
                }
                """.formatted(packFormatMajor, packFormatMinor, packFormatMajor, packFormatMinor));
        writeText(safeResolve("assets/aimodcreator/models/item/" + itemId + ".json"), """
                {
                  "parent": "minecraft:item/generated",
                  "textures": { "layer0": "aimodcreator:item/%s" }
                }
                """.formatted(itemId));
        writeText(safeResolve("assets/aimodcreator/items/" + itemId + ".json"), """
                {
                  "model": {
                    "type": "minecraft:model",
                    "model": "aimodcreator:item/%s"
                  }
                }
                """.formatted(itemId));
        atomicWrite(safeResolve("assets/aimodcreator/textures/item/" + itemId + ".png"), png);
    }

    public void remove(String itemId) throws IOException {
        validateItemId(itemId);
        Files.deleteIfExists(safeResolve("assets/aimodcreator/models/item/" + itemId + ".json"));
        Files.deleteIfExists(safeResolve("assets/aimodcreator/items/" + itemId + ".json"));
        Files.deleteIfExists(safeResolve("assets/aimodcreator/textures/item/" + itemId + ".png"));
    }

    private void validateItemId(String itemId) {
        if (itemId == null || !SAFE_ITEM_ID.matcher(itemId).matches()) {
            throw new IllegalArgumentException("Item ID must be a safe lowercase ASCII identifier");
        }
    }

    private void validateTexture(byte[] png) throws IOException {
        if (png == null || png.length < PNG_SIGNATURE.length) {
            throw new IllegalArgumentException("Texture is not a PNG file");
        }
        for (int index = 0; index < PNG_SIGNATURE.length; index++) {
            if (png[index] != PNG_SIGNATURE[index]) {
                throw new IllegalArgumentException("Texture is not a PNG file");
            }
        }
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        if (image == null || image.getWidth() != 32 || image.getHeight() != 32) {
            throw new IllegalArgumentException("Texture must be a valid 32x32 PNG");
        }
    }

    private Path safeResolve(String relativePath) {
        Path resolved = packRoot.resolve(relativePath).normalize();
        if (!resolved.startsWith(packRoot)) {
            throw new IllegalArgumentException("Generated resource path escaped the pack root");
        }
        return resolved;
    }

    private void writeText(Path destination, String value) throws IOException {
        atomicWrite(destination, value.getBytes(StandardCharsets.UTF_8));
    }

    private void atomicWrite(Path destination, byte[] value) throws IOException {
        Files.createDirectories(destination.getParent());
        Path temporary = Files.createTempFile(destination.getParent(), destination.getFileName().toString(), ".tmp");
        try {
            Files.write(temporary, value);
            try {
                Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
