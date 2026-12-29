package com.dishanhai.gt_shanhai.common.item;

import com.google.gson.JsonParser;
import net.minecraft.world.item.Rarity;
import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class PackMigratedItemsTest {
    private static final List<String> IDS = List.of("copper_coin", "cupronickel_coin", "silver_coin",
            "gold_coin", "platinum_coin", "osmium_coin", "naquadah_coin", "neutronium_coin",
            "gravitational_medium", "gravitational_antenna", "gravitational_vibration_string", "artificial_neutron_star",
            "strong_interaction_droplet", "gravitational_lens", "taixu_dust", "taixu_crystal_core", "taixu_liquid_droplet");
    private static final Set<String> KUBEJS_TEXTURES = Set.of(
            "gravitational_medium", "gravitational_antenna", "gravitational_vibration_string", "artificial_neutron_star",
            "taixu_dust", "taixu_crystal_core", "taixu_liquid_droplet");
    private static final Map<String, Rarity> RARITIES = Map.of(
            "gravitational_medium", Rarity.EPIC, "gravitational_antenna", Rarity.RARE,
            "gravitational_vibration_string", Rarity.RARE, "artificial_neutron_star", Rarity.EPIC,
            "strong_interaction_droplet", Rarity.EPIC);

    @Test
    void everyLegacySubsetGetsExactlyOneOwner() {
        for (int mask = 0; mask < (1 << IDS.size()); mask++) {
            Set<String> owners = new HashSet<>();
            for (int n = 0; n < IDS.size(); n++)
                if ((mask & (1 << n)) != 0) owners.add("dishanhai:" + IDS.get(n));
            PackMigratedItems.unclaimed(id -> owners.contains(id.toString())).toList().forEach(entry -> {
                assertTrue(owners.add(entry.id().toString()), "duplicate " + entry.id());
            });
            assertEquals(IDS.size(), owners.size());
            for (String path : IDS) assertTrue(owners.contains("dishanhai:" + path));
        }
    }

    @Test
    void everyItemKeepsItsModelTextureKeyAndOriginalProperties() throws Exception {
        Path assets = Path.of("src/main/resources/assets");
        var names = JsonParser.parseString(Files.readString(assets.resolve("dishanhai/lang/en_us.json"))).getAsJsonObject();
        var entries = PackMigratedItems.unclaimed(id -> false).toList();
        assertEquals(IDS, entries.stream().map(PackMigratedItems.Entry::path).toList());
        for (var entry : entries) {
            String path = entry.path();
            var model = JsonParser.parseString(Files.readString(assets.resolve("dishanhai/models/item/" + path + ".json"))).getAsJsonObject();
            assertEquals("minecraft:item/generated", model.get("parent").getAsString());
            assertEquals("dishanhai_item:item/" + path, model.getAsJsonObject("textures").get("layer0").getAsString());
            Path texture = assets.resolve("dishanhai_item/textures/item/" + path + ".png");
            Path metadata = texture.resolveSibling(texture.getFileName() + ".mcmeta");
            if (KUBEJS_TEXTURES.contains(path)) {
                assertTrue(Files.notExists(texture), "KubeJS owns texture " + path);
                assertTrue(Files.notExists(metadata), "KubeJS owns animation " + path);
            } else {
                assertTrue(Files.size(texture) > 0);
                if (!path.endsWith("_coin")) assertTrue(Files.isRegularFile(metadata));
            }
            assertFalse(names.get("item.dishanhai." + path).getAsString().isBlank());
            assertEquals(RARITIES.getOrDefault(path, Rarity.COMMON), entry.rarity());
            assertEquals(path.equals("strong_interaction_droplet") ? 16 : 64, entry.count());
            assertEquals(path.endsWith("_coin") || path.equals("gravitational_lens") ? 3 : path.equals("taixu_dust") ? 1 : 2, entry.tooltip().length);
        }
    }
}
