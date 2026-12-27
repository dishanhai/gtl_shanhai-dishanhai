package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class HelioliftStructureTest {
    @ParameterizedTest
    @EnumSource(Tier.class)
    void controllerIsAccessibleAndNeverReplacesABlueprintBlock(Tier tier) {
        var layout = HelioliftLayout.of(tier);
        var controller = layout.controller();
        assertEquals(new BlockPos(switch (tier) { case STANDARD -> 62; case AB -> 75; case O -> 88; }, 0, 0), controller);
        assertEquals(-1, layout.findBuild(controller));
        assertEquals(-1, layout.findBuild(layout.anchor().offset(0, 1, 6)));
        assertEquals(45, layout.walkway().size());
        for (int z = -2; z <= 2; z++) {
            for (int y = -2; y <= 2; y++) {
                if (y != 0 || z != 0) assertTrue(layout.findBuild(controller.offset(0, y, z)) >= layout.size());
            }
            for (int x = 1; x <= 3; x++) {
                var floor = controller.offset(x, -2, z);
                assertTrue(layout.findBuild(floor) >= layout.size());
                for (int y = 1; y <= 3; y++) {
                    assertTrue(layout.walkway().contains(floor.above(y)));
                    assertEquals(-1, layout.findBuild(floor.above(y)));
                }
            }
        }
        var base = new BlockPos(-1127, 175, 914);
        var site = new HelioliftSite(new net.minecraft.resources.ResourceLocation("minecraft", "overworld"), base, tier);
        assertFalse(site.ports.containsValue(base.offset(controller)));
        assertEquals(site.anchor, base.offset(controller).subtract(controller).offset(layout.anchor()));
    }

    @ParameterizedTest
    @EnumSource(Tier.class)
    void gtCoordinatesContainEachPanelAndOpticalConstraintExactlyOnce(Tier tier) {
        var layout = HelioliftLayout.of(tier);
        var seen = new BitSet();
        var cells = new BitSet();
        var paths = new HashSet<BlockPos>();
        for (var beam : layout.beams()) paths.addAll(beam.path());
        assertTrue(paths.addAll(layout.walkway()));
        int total = layout.buildSize() + paths.size() + 1;
        HelioliftStructure.visit(layout, (x, y, z, index) -> {
            assertTrue(x >= 0 && x < layout.buildWidth() && y >= 0 && y < tier.height() && z >= 0 && z < tier.depth());
            var pos = new BlockPos(x - tier.width() / 2, y - tier.height() / 2, z - tier.depth() / 2);
            int address = (z * tier.height() + y) * layout.buildWidth() + x;
            assertFalse(cells.get(address));
            cells.set(address);
            if (index == HelioliftStructure.CLEARANCE) {
                assertTrue(paths.remove(pos));
            } else if (index == HelioliftStructure.CONTROLLER) {
                assertEquals(layout.controller(), pos);
            } else {
                assertEquals(index, layout.findBuild(pos));
                assertFalse(seen.get(index));
                seen.set(index);
            }
        });
        assertEquals(total, cells.cardinality());
        assertEquals(layout.buildSize(), seen.cardinality());
        assertTrue(paths.isEmpty());
        assertTrue(seen.get(layout.anchorIndex()));
    }

    @ParameterizedTest
    @EnumSource(Tier.class)
    void eachControllerHasAReadablePanelOnTheAccessibleSideAndInInventory(Tier tier) throws IOException {
        String variant = tier.name().toLowerCase(java.util.Locale.ROOT);
        String id = "heliolift_controller_" + variant;
        assertEquals(id, tier.controllerId());
        String model = "gt_shanhai:block/" + id;
        assertEquals(model, json("blockstates/" + id).getAsJsonObject("variants")
                .getAsJsonObject("").get("model").getAsString());
        assertEquals(model, json("models/item/" + id).get("parent").getAsString());
        var textures = json("models/block/" + id).getAsJsonObject("textures");
        assertEquals("gt_shanhai:block/heliolift/" + variant, textures.get("east").getAsString());
        assertEquals(textures.get("north"), textures.get("south"));
        assertEquals(textures.get("west"), textures.get("east"));
        assertNotEquals(textures.get("south"), textures.get("east"));
        for (String face : new String[]{"north", "east", "south", "west", "up", "down", "particle"}) {
            String file = textures.get(face).getAsString().replace("gt_shanhai:", "");
            try (var in = getClass().getResourceAsStream("/assets/gt_shanhai/textures/" + file + ".png")) {
                assertNotNull(in, file);
                var image = ImageIO.read(in);
                assertEquals(16, image.getWidth());
                assertEquals(16, image.getHeight());
                for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++)
                    assertEquals(255, image.getRGB(x, y) >>> 24);
            }
        }
        for (String lang : new String[]{"zh_cn", "zh_tw", "en_us"}) {
            // The release pipeline packs translations into the binary language archive.
            var text = JsonParser.parseString(Files.readString(Path.of(
                    "src/main/resources/assets/gt_shanhai/lang", lang + ".json"))).getAsJsonObject();
            assertFalse(text.get("block.gt_shanhai." + id).getAsString().isBlank());
        }
    }

    private JsonObject json(String path) throws IOException {
        try (var in = getClass().getResourceAsStream("/assets/gt_shanhai/" + path + ".json")) {
            assertNotNull(in, path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
