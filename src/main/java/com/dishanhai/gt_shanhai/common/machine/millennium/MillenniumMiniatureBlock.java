package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.dishanhai.gt_shanhai.common.block.StellarMiniatureBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class MillenniumMiniatureBlock extends StellarMiniatureBlock {
    static final VoxelShape OUTLINE = Shapes.or(BASE, box(6, 3, 6, 10, 4.5, 10),
            box(3, 4.5, 3, 13, 14.5, 13), box(0.4, 6.5, 0.4, 15.6, 12.5, 15.6));

    public MillenniumMiniatureBlock(Properties properties) {
        super(properties, OUTLINE, "millennium_miniature");
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return DShanhaiBlocks.MILLENNIUM_MINIATURE_ENTITY.create(pos, state);
    }
}
