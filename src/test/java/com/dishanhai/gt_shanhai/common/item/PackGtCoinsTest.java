package com.dishanhai.gt_shanhai.common.item;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class PackGtCoinsTest {
    private static final List<String> METALS = List.of("copper", "cupronickel", "silver", "gold",
            "platinum", "osmium", "naquadah", "neutronium");

    @Test
    void everyLegacySubsetGetsExactlyOneOwner() {
        for (int mask = 0; mask < 256; mask++) {
            Set<String> owners = new HashSet<>();
            for (int n = 0; n < METALS.size(); n++)
                if ((mask & (1 << n)) != 0) owners.add("dishanhai:" + METALS.get(n) + "_coin");
            PackGtCoins.forEachUnclaimed(id -> owners.contains(id.toString()), (id, tooltip) -> {
                assertTrue(owners.add(id.toString()), "duplicate " + id);
                assertEquals(3, tooltip.length);
            });
            assertEquals(8, owners.size());
            for (String metal : METALS) assertTrue(owners.contains("dishanhai:" + metal + "_coin"));
        }
    }

    @Test
    void everyItemResolvesItsOriginalModelTextureAndName() throws Exception {
        Path assets = Path.of("src/main/resources/assets");
        var names = JsonParser.parseString(Files.readString(assets.resolve("dishanhai/lang/en_us.json"))).getAsJsonObject();
        for (String metal : METALS) {
            String path = metal + "_coin";
            var model = JsonParser.parseString(Files.readString(assets.resolve("dishanhai/models/item/" + path + ".json"))).getAsJsonObject();
            assertEquals("minecraft:item/generated", model.get("parent").getAsString());
            assertEquals("dishanhai_item:item/" + path, model.getAsJsonObject("textures").get("layer0").getAsString());
            assertTrue(Files.size(assets.resolve("dishanhai_item/textures/item/" + path + ".png")) > 0);
            assertTrue(names.get("item.dishanhai." + path).getAsString().endsWith("GT币"));
        }
    }
}
