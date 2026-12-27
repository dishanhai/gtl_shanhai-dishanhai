package com.dishanhai.gt_shanhai.common.machine.heliolift;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Detect edits behind the verification cursor, including edits made by commands and pistons. */
public class HelioliftPart extends Block {
    HelioliftPart(Properties properties) {
        super(properties);
    }

    public final String material() {
        return BuiltInRegistries.BLOCK.getKey(this).getPath().substring("heliolift_".length());
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || player.isShiftKeyDown() || !player.getMainHandItem().isEmpty()
                || !player.getOffhandItem().isEmpty()) return InteractionResult.PASS;
        if (level.isClientSide) {
            com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftTerminal.open(pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (state != next && level instanceof ServerLevel server) HelioliftCommands.changed(server, pos);
        super.onRemove(state, level, pos, next, moving);
    }
}
