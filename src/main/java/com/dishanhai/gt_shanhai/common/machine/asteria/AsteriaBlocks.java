package com.dishanhai.gt_shanhai.common.machine.asteria;

import com.dishanhai.gt_shanhai.GTDishanhaiRegistration;
import com.tterrag.registrate.util.entry.BlockEntry;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Blocks;

import java.util.LinkedHashMap;
import java.util.Map;

/** Only the 24 structural slots of the shared R5 material palette are placeable. */
public final class AsteriaBlocks {
    static final int QUARTZ = 21;
    private static final String[] KEYS = {
            "alloy", null, "atrium", null, "baffle", null, "carbon", "cell",
            "chevron", "coil", "conduit", "fin", "foil", "gravity", "helm", "iris",
            null, null, "optic", "plating", "port", "quartz", "rivet", "shell",
            null, "skin", "slate", "spar", null, null, "strip", "vent"
    };
    private static final Map<String, BlockEntry<AsteriaBlock>> ENTRIES = register();

    private AsteriaBlocks() {}

    public static void init() {}

    public static Map<String, BlockEntry<AsteriaBlock>> entries() {
        return ENTRIES;
    }

    public static String key(int material) {
        if (material < 0 || material >= KEYS.length || KEYS[material] == null)
            throw new IllegalArgumentException("Unknown ASTERIA ring material " + material);
        return KEYS[material];
    }

    public static AsteriaBlock get(int material) {
        return get(key(material));
    }

    public static AsteriaBlock get(String shortName) {
        var entry = ENTRIES.get(shortName);
        if (entry == null) throw new IllegalArgumentException("Unknown ASTERIA part " + shortName);
        return entry.get();
    }

    private static Map<String, BlockEntry<AsteriaBlock>> register() {
        var entries = new LinkedHashMap<String, BlockEntry<AsteriaBlock>>();
        for (int i = 0; i < KEYS.length; i++) {
            String key = KEYS[i];
            if (key == null) continue;
            int material = i;
            boolean luminous = key.equals("strip") || key.equals("atrium") || key.equals("optic");
            var block = GTDishanhaiRegistration.REGISTRATE
                    .block("asteria_" + key, properties -> new AsteriaBlock(properties, material))
                    .initialProperties(() -> Blocks.IRON_BLOCK)
                    .properties(p -> p.emissiveRendering((state, world, pos) -> luminous))
                    .item(BlockItem::new)
                    .build()
                    .register();
            entries.put(key, block);
        }
        return Map.copyOf(entries);
    }
}
