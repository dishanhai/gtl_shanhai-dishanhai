package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.GTDishanhaiRegistration;
import com.tterrag.registrate.util.entry.BlockEntityEntry;
import com.tterrag.registrate.util.entry.BlockEntry;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashMap;
import java.util.Map;

/** Builder and Minecraft share their material IDs and panel values. Only physical materials are registered. */
public final class HelioliftBlocks {
    private static final Map<String, BlockEntry<Block>> PARTS = register();
    public static final BlockEntityEntry<HelioliftAnchorEntity> ANCHOR = GTDishanhaiRegistration.REGISTRATE
            .blockEntity("heliolift_anchor", HelioliftAnchorEntity::new)
            .validBlock(PARTS.get("flare"))
            .register();

    private HelioliftBlocks() {}

    public static void init() { HelioliftCoupler.init(); }

    public static Block get(String material) {
        var entry = PARTS.get(material);
        if (entry == null) throw new IllegalArgumentException("Unknown Heliolift material " + material);
        return entry.get();
    }

    public static BlockState state(HelioliftLayout layout, int index) {
        Block block = get(layout.material(index));
        if (index == layout.anchorIndex()) {
            return block.defaultBlockState().setValue(HelioliftFlare.ANCHOR, HelioliftFlare.code(layout.tier()));
        }
        if (block instanceof HelioliftPanel panel) {
            return block.defaultBlockState().setValue(panel.pattern(), layout.panel(index));
        }
        return block.defaultBlockState();
    }

    private static Map<String, BlockEntry<Block>> register() {
        Map<String, BlockEntry<Block>> result = new LinkedHashMap<>();
        for (String key : new String[]{"frame", "armor", "nickel", "fins", "claret", "circuit", "red", "flare",
                "port", "night", "indigo", "rim", "violet", "ice", "amber", "node", "graphite", "alloy"}) {
            boolean luminous = switch (key) {
                case "red", "circuit", "flare", "port", "node", "violet", "ice", "amber" -> true;
                default -> false;
            };
            var entry = GTDishanhaiRegistration.REGISTRATE.<Block>block("heliolift_" + key, properties -> switch (key) {
                case "red", "alloy" -> new HelioliftPanel.Four(properties);
                case "frame", "armor", "nickel", "fins", "claret", "circuit", "graphite" -> new HelioliftPanel(properties);
                case "flare" -> new HelioliftFlare(properties);
                default -> new HelioliftPart(properties);
            }).initialProperties(() -> Blocks.IRON_BLOCK)
                    .properties(p -> p.emissiveRendering((state, level, pos) -> luminous))
                    .item(BlockItem::new).build().register();
            result.put(key, entry);
        }
        return Map.copyOf(result);
    }
}
