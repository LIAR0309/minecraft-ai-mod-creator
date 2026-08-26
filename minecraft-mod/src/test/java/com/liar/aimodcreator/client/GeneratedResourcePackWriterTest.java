package com.liar.aimodcreator.client;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class GeneratedResourcePackWriterTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void writesCompleteModernResourcePack() throws Exception {
        byte[] texture = texture(32, 32);
        Path packRoot = temporaryDirectory.resolve("pack");

        new GeneratedResourcePackWriter(packRoot, 88, 0).install("blue_curry", texture);

        String metadata = Files.readString(packRoot.resolve("pack.mcmeta"));
        String model = Files.readString(packRoot.resolve("assets/aimodcreator/models/item/blue_curry.json"));
        String item = Files.readString(packRoot.resolve("assets/aimodcreator/items/blue_curry.json"));
        assertTrue(metadata.contains("\"min_format\": [88, 0]"));
        assertTrue(model.contains("aimodcreator:item/blue_curry"));
        assertTrue(item.contains("aimodcreator:item/blue_curry"));
        assertArrayEquals(texture, Files.readAllBytes(
                packRoot.resolve("assets/aimodcreator/textures/item/blue_curry.png")
        ));
    }

    @Test
    void rejectsUnsafeIdentifiers() throws Exception {
        var writer = new GeneratedResourcePackWriter(temporaryDirectory.resolve("pack"), 88, 0);
        assertThrows(IllegalArgumentException.class, () -> writer.install("../escape", texture(32, 32)));
    }

    @Test
    void rejectsWrongTextureDimensions() throws Exception {
        var writer = new GeneratedResourcePackWriter(temporaryDirectory.resolve("pack"), 88, 0);
        assertThrows(IllegalArgumentException.class, () -> writer.install("tiny_food", texture(16, 16)));
    }

    @Test
    void removesOnlyRequestedGeneratedResources() throws Exception {
        Path packRoot = temporaryDirectory.resolve("pack");
        var writer = new GeneratedResourcePackWriter(packRoot, 88, 0);
        writer.install("blue_curry", texture(32, 32));
        writer.install("red_apple", texture(32, 32));

        writer.remove("blue_curry");

        assertTrue(Files.notExists(packRoot.resolve("assets/aimodcreator/items/blue_curry.json")));
        assertTrue(Files.exists(packRoot.resolve("assets/aimodcreator/items/red_apple.json")));
    }

    private static byte[] texture(int width, int height) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, 0xff4d8cff);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }
}
