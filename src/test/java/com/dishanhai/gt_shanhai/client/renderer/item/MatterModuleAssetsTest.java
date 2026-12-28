package com.dishanhai.gt_shanhai.client.renderer.item;

import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineModuleBase;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class MatterModuleAssetsTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/gt_shanhai");

    @Test
    void eachModuleHasADistinctAnimatedModelWithStableEdges() throws IOException {
        var covers = new HashSet<IntBuffer>();
        for (String id : PrimordialOmegaEngineModuleBase.registeredModuleIds()) {
            String path = "item/matter_module/" + new ResourceLocation(id).getPath();
            var model = JsonParser.parseString(Files.readString(ASSETS.resolve("models/" + path + ".json"))).getAsJsonObject();
            assertEquals("minecraft:item/generated", model.get("parent").getAsString(), id);
            assertEquals("gt_shanhai:" + path, model.getAsJsonObject("textures").get("layer0").getAsString(), id);

            Path png = ASSETS.resolve("textures/" + path + ".png");
            var animation = JsonParser.parseString(Files.readString(Path.of(png + ".mcmeta")))
                    .getAsJsonObject().getAsJsonObject("animation");
            assertEquals(1, animation.get("frametime").getAsInt(), id);
            assertFalse(animation.has("frames"), id);
            assertFalse(animation.has("interpolate") && animation.get("interpolate").getAsBoolean(), id);

            var sheet = ImageIO.read(png.toFile());
            assertEquals(16, sheet.getWidth(), id);
            assertEquals(16 * 80, sheet.getHeight(), id);
            var frames = new HashSet<IntBuffer>();
            int[] first = sheet.getRGB(0, 0, 16, 16, null, 0, 16);
            assertTrue(covers.add(IntBuffer.wrap(first)), id);
            for (int frame = 0; frame < 80; frame++) {
                int[] pixels = sheet.getRGB(0, frame * 16, 16, 16, null, 0, 16);
                for (int i = 0; i < pixels.length; i++) {
                    assertEquals(first[i] >>> 24, pixels[i] >>> 24, id);
                }
                frames.add(IntBuffer.wrap(pixels));
            }
            assertTrue(frames.size() > 1, id);
        }
        assertEquals(17, covers.size());
    }
}
