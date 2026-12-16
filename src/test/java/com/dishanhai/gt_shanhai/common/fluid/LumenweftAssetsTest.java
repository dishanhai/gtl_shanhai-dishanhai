package com.dishanhai.gt_shanhai.common.fluid;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import javax.imageio.ImageIO;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class LumenweftAssetsTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/gt_shanhai");

    @TestFactory
    Stream<DynamicTest> sprites() {
        return Stream.of("item/lumenweft/ingot", "item/lumenweft/dust", "item/lumenweft/gem",
                        "block/fluids/fluid.lumenweft", "block/fluids/fluid.molten_lumenweft")
                .map(id -> DynamicTest.dynamicTest(id, () -> nativeAnimatedSprite(id)));
    }

    private static void nativeAnimatedSprite(String texture) throws Exception {
        var path = ASSETS.resolve("textures/" + texture + ".png");
        if (texture.startsWith("item/")) {
            var modelFile = ASSETS.resolveSibling("gtceu").resolve("models/item/material_sets/gt_shanhai_lumenweft")
                    .resolve(path.getFileName().toString().replace(".png", ".json"));
            var model = JsonParser.parseString(Files.readString(modelFile)).getAsJsonObject();
            assertEquals("minecraft:item/generated", model.get("parent").getAsString());
            assertEquals("gt_shanhai:" + texture, model.getAsJsonObject("textures").get("layer0").getAsString());
        }
        var image = ImageIO.read(path.toFile());
        var animation = JsonParser.parseString(Files.readString(Path.of(path + ".mcmeta")))
                .getAsJsonObject().getAsJsonObject("animation");
        assertEquals(16, image.getWidth());
        assertEquals(16 * 76, image.getHeight());
        assertEquals(16, animation.get("width").getAsInt());
        assertEquals(16, animation.get("height").getAsInt());
        assertEquals(1, animation.get("frametime").getAsInt());
        assertFalse(animation.get("interpolate").getAsBoolean());
        var frames = new HashSet<IntBuffer>();
        var alpha = new int[256];
        for (int i = 0; i < 76; i++) {
            var pixels = image.getRGB(0, i * 16, 16, 16, null, 0, 16);
            frames.add(IntBuffer.wrap(pixels));
            for (int j = 0; j < pixels.length; j++) {
                if (i == 0) alpha[j] = pixels[j] >>> 24;
                else assertEquals(alpha[j], pixels[j] >>> 24);
            }
        }
        assertEquals(76, frames.size());
    }
}
