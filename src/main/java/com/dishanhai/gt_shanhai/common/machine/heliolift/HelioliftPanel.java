package com.dishanhai.gt_shanhai.common.machine.heliolift;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.HitResult;

/** Finishes are stable world state. Face joins are computed separately by the chunk renderer. */
class HelioliftPanel extends HelioliftPart {
    private static final IntegerProperty THREE = IntegerProperty.create("panel", 0, 2);
    private static final IntegerProperty FOUR = IntegerProperty.create("panel", 0, 3);

    HelioliftPanel(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(pattern(), 0));
    }

    // Minecraft constructs the state definition inside Block's constructor, before instance fields exist.
    IntegerProperty pattern() { return THREE; }

    static final class Four extends HelioliftPanel {
        Four(Properties properties) { super(properties); }
        @Override IntegerProperty pattern() { return FOUR; }
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(pattern());
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var property = pattern();
        var saved = context.getItemInHand().getTagElement(BlockItem.BLOCK_STATE_TAG);
        if (saved != null) {
            var panel = property.getValue(saved.getString("panel"));
            if (panel.isPresent()) return defaultBlockState().setValue(property, panel.get());
        }
        var pos = context.getClickedPos();
        int[] repeats = new int[property.getPossibleValues().size()];
        for (var direction : Direction.values()) {
            var adjacent = context.getLevel().getBlockState(pos.relative(direction));
            if (adjacent.is(this)) repeats[adjacent.getValue(property)]++;
        }
        int start = Math.floorMod(net.minecraft.util.Mth.getSeed(pos), repeats.length);
        int best = start;
        for (int i = 1; i < repeats.length; i++) {
            int trial = (start + i) % repeats.length;
            if (repeats[trial] < repeats[best]) best = trial;
        }
        return defaultBlockState().setValue(property, best);
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, BlockGetter level, BlockPos pos, Player player) {
        var item = new ItemStack(this);
        item.getOrCreateTagElement(BlockItem.BLOCK_STATE_TAG).putString("panel", pattern().getName(state.getValue(pattern())));
        return item;
    }
}
