package com.dishanhai.gt_shanhai.common.machine.heliolift;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

import javax.annotation.Nullable;
import java.util.List;

/** Only the lower polar tower tip hosts the renderer. Every lens keeps its original material. */
final class HelioliftFlare extends HelioliftPart implements EntityBlock {
    static final IntegerProperty ANCHOR = IntegerProperty.create("anchor", 0, 3);

    HelioliftFlare(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(ANCHOR, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ANCHOR);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, level, lines, flag);
        lines.add(Component.translatable("gt_shanhai.heliolift.tip").withStyle(ChatFormatting.GRAY));
    }

    static int code(HelioliftLayout.Tier tier) {
        return switch (tier) {
            case STANDARD -> 1;
            case AB -> 2;
            case O -> 3;
        };
    }

    @Nullable
    static HelioliftLayout.Tier tier(BlockState state) {
        if (!(state.getBlock() instanceof HelioliftFlare)) return null;
        return switch (state.getValue(ANCHOR)) {
            case 1 -> HelioliftLayout.Tier.STANDARD;
            case 2 -> HelioliftLayout.Tier.AB;
            case 3 -> HelioliftLayout.Tier.O;
            default -> null;
        };
    }

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return tier(state) == null ? null : HelioliftBlocks.ANCHOR.create(pos, state);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (next.is(this) && tier(state) != null && tier(next) == null) level.removeBlockEntity(pos);
        super.onRemove(state, level, pos, next, moving);
    }

    @Override
    public void onBlockStateChange(LevelReader world, BlockPos pos, BlockState previous, BlockState current) {
        // LevelChunk skips onRemove for same-block client updates.
        if (world instanceof Level level && level.isClientSide && tier(previous) != null && tier(current) == null) {
            level.removeBlockEntity(pos);
        }
    }
}
