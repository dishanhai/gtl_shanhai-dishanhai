package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.dishanhai.gt_shanhai.common.block.StellarMiniatureBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class HelioliftMiniatureBlock extends StellarMiniatureBlock {
    static final VoxelShape OUTLINE = Shapes.or(BASE, box(5, 3, 5, 11, 4.5, 11),
            box(2.5, 4, 2.5, 13.5, 15.2, 13.5), box(0.4, 8, 0.4, 15.6, 11.2, 15.6));

    public HelioliftMiniatureBlock(Properties properties) {
        super(properties, OUTLINE, "heliolift_miniature");
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return DShanhaiBlocks.HELIOLIFT_MINIATURE_ENTITY.create(pos, state);
    }
}
