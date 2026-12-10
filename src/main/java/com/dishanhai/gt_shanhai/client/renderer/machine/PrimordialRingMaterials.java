package com.dishanhai.gt_shanhai.client.renderer.machine;

import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;

/** Registry paths for the Omega host, keyed by the external orbit-only BIN's symbols. */
public final class PrimordialRingMaterials {
    private PrimordialRingMaterials() {}

    static final Map<Character, String> BY_CELL = Map.of(
            'C', "bronze_pipe_casing", 'D', "firebricks", 'E', "industrial_steam_casing",
            'F', "coke_oven_bricks", 'G', "bronze_pipe_casing", 'H', "firebricks",
            'I', "bronze_pipe_casing", 'J', "bronze_machine_casing", 'K', "bronze_brick_casing");

    // Resolve only after registry setup, once per symbol, never per world cell.
    private static final class Registered {
        private static final Block[] BLOCKS = resolve();

        private static Block[] resolve() {
            Block[] blocks = new Block['K' + 1];
            BY_CELL.forEach((c, path) -> blocks[c] =
                    ForgeRegistries.BLOCKS.getValue(new ResourceLocation("gtceu", path)));
            return blocks;
        }
    }

    static Block block(char symbol) {
        return symbol < Registered.BLOCKS.length ? Registered.BLOCKS[symbol] : null;
    }

    public static boolean matches(char symbol, BlockState state) {
        Block block = block(symbol);
        return block != null && block != Blocks.AIR && state.is(block);
    }
}
