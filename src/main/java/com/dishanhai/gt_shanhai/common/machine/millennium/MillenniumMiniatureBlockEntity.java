package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.common.block.StellarMiniatureBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public final class MillenniumMiniatureBlockEntity extends StellarMiniatureBlockEntity {
    public MillenniumMiniatureBlockEntity(BlockEntityType<MillenniumMiniatureBlockEntity> type,
                                          BlockPos pos, BlockState state) {
        super(type, pos, state);
    }
}
