package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumMaterialTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/gt_shanhai");
    private static final Path BLOCKS = ASSETS.resolve("textures/block");
    private static final int LEFT = 1, RIGHT = 2, TOP = 4, BOTTOM = 8;

    @ParameterizedTest
    @CsvSource({"armor,0", "rim,0", "dock,0", "reflector,8", "signal,5", "joint,6", "lattice,4", "core,3", "corona,4"})
    void everyFrameHasSixteenDistinctMasksAndSeamlessJoins(String material, int ticks) throws IOException {
        String name = "millennium_" + material;
        assertEquals("gt_shanhai:block/" + name, modelTextures(name).get("all").getAsString());
        Path connected = BLOCKS.resolve("connected/" + name);
        assertFalse(Files.exists(Path.of(connected + ".png")), name + " obsolete atlas");
        assertFalse(Files.exists(Path.of(connected + ".png.mcmeta")), name + " obsolete metadata");
        var masks = new BufferedImage[16];
        masks[0] = sheet(BLOCKS.resolve(name + ".png"), ticks);
        try (var files = Files.list(connected)) {
            assertEquals(15, files.filter(file -> file.toString().endsWith(".png")).count(), name);
        }
        for (int mask = 1; mask < 16; mask++) {
            masks[mask] = sheet(connected.resolve(mask + ".png"), ticks);
        }
        for (int frame = 0; frame < masks[0].getHeight() / 16; frame++) {
            String label = name + " frame " + frame;
            var tiles = new BufferedImage[16];
            var variants = new HashSet<IntBuffer>();
            for (int mask = 0; mask < 16; mask++) {
                tiles[mask] = masks[mask].getSubimage(0, frame * 16, 16, 16);
                assertTrue(variants.add(pixels(tiles[mask])), label + " duplicate mask " + mask);
            }
            assertSeams(tiles, label);
        }
    }

    private static void assertSeams(BufferedImage[] tiles, String label) {
        // Joined tiles share the perpendicular neighbours. Their two far edges may differ.
        for (int a = 0; a < 16; a++) {
            for (int b = 0; b < 16; b++) {
                if ((a & RIGHT) != 0 && (b & LEFT) != 0 && ((a ^ b) & (TOP | BOTTOM)) == 0) {
                    assertArrayEquals(tiles[a].getRGB(15, 0, 1, 16, null, 0, 1),
                            tiles[b].getRGB(0, 0, 1, 16, null, 0, 1), label + " horizontal " + a + "/" + b);
                }
                if ((a & BOTTOM) != 0 && (b & TOP) != 0 && ((a ^ b) & (LEFT | RIGHT)) == 0) {
                    assertArrayEquals(tiles[a].getRGB(0, 15, 16, 1, null, 0, 16),
                            tiles[b].getRGB(0, 0, 16, 1, null, 0, 16), label + " vertical " + a + "/" + b);
                }
            }
        }
    }

    @ParameterizedTest
    @CsvSource({"NORTH,EAST,WEST,UP,DOWN", "SOUTH,WEST,EAST,UP,DOWN", "WEST,NORTH,SOUTH,UP,DOWN",
            "EAST,SOUTH,NORTH,UP,DOWN", "UP,WEST,EAST,NORTH,SOUTH", "DOWN,WEST,EAST,SOUTH,NORTH"})
    void modelSelectsTheSameMasksOnEveryFace(Direction face, Direction left, Direction right,
                                            Direction top, Direction bottom) {
        Direction[] edges = {left, right, top, bottom};
        for (int mask = 0; mask < 16; mask++) {
            int neighbours = 1 << face.ordinal() | 1 << face.getOpposite().ordinal();
            for (int i = 0; i < edges.length; i++) {
                if ((mask & (1 << i)) != 0) neighbours |= 1 << edges[i].ordinal();
            }
            assertEquals(mask, StarLifterConnectedModel.faceMask(face, neighbours));
        }
    }

    @Test
    void controllerUsesAnimatedFrontAndStaticDockSides() throws IOException {
        var textures = modelTextures("millennium_stars");
        assertEquals("gt_shanhai:block/millennium_stars", textures.get("front").getAsString());
        assertEquals("gt_shanhai:block/millennium_dock", textures.get("side").getAsString());
        assertEquals(textures.get("side"), textures.get("top"));
        sheet(BLOCKS.resolve("millennium_stars.png"), 5);
    }

    @Test
    void panelEdgesMeetEvenWhenAdjacentMachinesUseDifferentFrameRates() throws IOException {
        var transmitter = port("transmitter", 4);
        BufferedImage[] panel = {
                port("input_bus", 4), port("dynamo", 3), port("output_bus", 4),
                port("fuel_hatch", 3), sheet(BLOCKS.resolve("millennium_stars.png"), 5), port("product_hatch", 4),
                transmitter, port("reagent_hatch", 4), transmitter
        };
        for (int i = 0; i < panel.length; i++) {
            if (i % 3 < 2) assertPanelJoin(panel[i], panel[i + 1], RIGHT, i);
            if (i < 6) assertPanelJoin(panel[i], panel[i + 3], BOTTOM, i);
        }
    }

    private static void assertPanelJoin(BufferedImage first, BufferedImage next, int edge, int slot) {
        for (int a = 0; a < first.getHeight(); a += 16) {
            for (int b = 0; b < next.getHeight(); b += 16) {
                var label = "slot " + slot + ", frames " + a / 16 + "/" + b / 16;
                if (edge == RIGHT) {
                    assertArrayEquals(first.getRGB(15, a, 1, 16, null, 0, 1),
                            next.getRGB(0, b, 1, 16, null, 0, 1), label + " right");
                } else {
                    assertArrayEquals(first.getRGB(0, a + 15, 16, 1, null, 0, 16),
                            next.getRGB(0, b, 16, 1, null, 0, 16), label + " below");
                }
            }
        }
    }

    @Test
    void researchReceiverKeepsItsOwnFacesOutsideTheControlCabin() throws IOException {
        var textures = modelTextures("millennium_research_hatch");
        assertEquals("gt_shanhai:block/millennium_research_hatch", textures.get("front").getAsString());
        assertEquals("gt_shanhai:block/millennium_research_hatch_side", textures.get("side").getAsString());
        assertEquals("gt_shanhai:block/millennium_rim", textures.get("top").getAsString());
        var receiver = sheet(BLOCKS.resolve("millennium_research_hatch.png"), 4);
        assertNotEquals(pixels(port("transmitter", 4)), pixels(receiver));
        assertNotEquals(pixels(sheet(BLOCKS.resolve("millennium_dock.png"), 0)),
                pixels(sheet(BLOCKS.resolve("millennium_research_hatch_side.png"), 0)));
        assertNotEquals(pixels(sheet(BLOCKS.resolve("millennium_rim.png"), 0)),
                pixels(sheet(BLOCKS.resolve("millennium_port_top.png"), 0)));
    }

    private static BufferedImage port(String suffix, int ticks) throws IOException {
        var name = "millennium_" + suffix;
        var textures = modelTextures(name);
        assertEquals("gt_shanhai:block/" + name, textures.get("front").getAsString());
        assertEquals("gt_shanhai:block/millennium_dock", textures.get("side").getAsString());
        assertEquals("gt_shanhai:block/millennium_port_top", textures.get("top").getAsString());
        return sheet(BLOCKS.resolve(name + ".png"), ticks);
    }

    private static JsonObject modelTextures(String name) throws IOException {
        var file = ASSETS.resolve("models/block/" + name + ".json");
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject().getAsJsonObject("textures");
    }

    private static BufferedImage sheet(Path file, int ticks) throws IOException {
        var image = ImageIO.read(file.toFile());
        assertNotNull(image, file.toString());
        assertEquals(16, image.getWidth(), file.toString());
        assertEquals(16 * (ticks == 0 ? 1 : 8), image.getHeight(), file.toString());
        var metadata = Path.of(file + ".mcmeta");
        if (ticks == 0) {
            assertFalse(Files.exists(metadata), metadata.toString());
        } else {
            var expected = new JsonObject();
            expected.addProperty("frametime", ticks);
            expected.addProperty("interpolate", false);
            var actual = JsonParser.parseString(Files.readString(metadata)).getAsJsonObject();
            assertEquals(expected, actual.getAsJsonObject("animation"), metadata.toString());
            var frames = new HashSet<IntBuffer>();
            for (int y = 0; y < image.getHeight(); y += 16) frames.add(pixels(image.getSubimage(0, y, 16, 16)));
            assertTrue(frames.size() > 1, file + " has no visible animation");
        }
        return image;
    }

    private static IntBuffer pixels(BufferedImage image) {
        return IntBuffer.wrap(image.getRGB(0, 0, 16, 16, null, 0, 16));
    }
}
