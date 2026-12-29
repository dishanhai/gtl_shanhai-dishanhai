package com.dishanhai.gt_shanhai.common.machine.starfall;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearMiniatureBlock.*;
import static org.junit.jupiter.api.Assertions.*;

class StarfallSpearMiniatureTest {
    private static final String ID = "starfall_spear_miniature";
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path ASSETS = RESOURCES.resolve("assets/gt_shanhai");

    @Test
    void onlyThePedestalIsSolidAndTheDiagonalLeavesTwoCornersClear() {
        assertEquals(3.0 / 16, BASE.max(Direction.Axis.Y));
        // Aim down at the tail, photosphere, two lenses and gate. Stop above the pedestal.
        for (double d : new double[]{.10, .39, .67, .72, .90}) {
            Vec3 from = new Vec3(d, 1.2, d);
            Vec3 to = new Vec3(d, .38, d);
            assertNotNull(OUTLINE.clip(from, to, BlockPos.ZERO), "missed at " + d);
            assertNull(BASE.clip(from, to, BlockPos.ZERO));
        }
        for (double d : new double[]{.1, .9}) {
            assertNull(OUTLINE.clip(new Vec3(d, 1.2, 1 - d), new Vec3(d, .38, 1 - d), BlockPos.ZERO));
        }
    }

    @Test
    void bothModesUseTheSamePedestalAndTheItemProvidesASeparateFallback() throws IOException {
        String pedestal = "gt_shanhai:block/" + ID;
        var variants = json(ASSETS.resolve("blockstates/" + ID + ".json")).getAsJsonObject("variants");
        for (String mode : List.of("dynamic=true", "dynamic=false")) {
            assertEquals(pedestal, variants.getAsJsonObject(mode).get("model").getAsString());
        }
        assertTrue(Files.isRegularFile(ASSETS.resolve("models/block/" + ID + ".json")));
        var item = json(ASSETS.resolve("models/item/" + ID + ".json"));
        assertEquals("forge:composite", item.get("loader").getAsString());
        var children = item.getAsJsonObject("children");
        assertEquals(pedestal, children.getAsJsonObject("pedestal").get("parent").getAsString());
        var projection = children.getAsJsonObject("projection");
        assertEquals("forge:obj", projection.get("loader").getAsString());
        String model = "models/obj/" + ID + "_projection.obj";
        assertEquals("gt_shanhai:" + model, projection.get("model").getAsString());
        assertTrue(Files.size(ASSETS.resolve(model)) > 0);
    }

    @Test
    void theDisplayDropsItselfAndProvidesPlaybackLabelsInEachLocale() throws IOException {
        var loot = json(RESOURCES.resolve("data/gt_shanhai/loot_tables/blocks/" + ID + ".json"));
        assertEquals(1, loot.getAsJsonArray("pools").size());
        var pool = loot.getAsJsonArray("pools").get(0).getAsJsonObject();
        assertEquals(1, pool.get("rolls").getAsInt());
        var entries = pool.getAsJsonArray("entries");
        assertEquals(1, entries.size());
        assertEquals("gt_shanhai:" + ID, entries.get(0).getAsJsonObject().get("name").getAsString());
        for (String locale : List.of("zh_cn", "zh_tw", "en_us")) {
            var lang = json(ASSETS.resolve("lang/" + locale + ".json"));
            for (String key : List.of("block.gt_shanhai." + ID, "tooltip.gt_shanhai." + ID,
                    "message.gt_shanhai." + ID + ".dynamic", "message.gt_shanhai." + ID + ".static")) {
                assertTrue(lang.has(key) && !lang.get(key).getAsString().isBlank(), locale + "/" + key);
            }
        }
    }

    private static JsonObject json(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }
}
