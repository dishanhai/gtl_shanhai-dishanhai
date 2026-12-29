package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.dishanhai.gt_shanhai.common.block.StellarMiniatureBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class StarLifterMiniatureBlock extends StellarMiniatureBlock {
    static final VoxelShape OUTLINE = Shapes.or(BASE, box(3, 3, 3, 13, 5, 13),
            box(0.4, 4.5, 0.4, 15.6, 13.5, 15.6), box(3, 13.5, 3, 13, 15.75, 13));

    public StarLifterMiniatureBlock(Properties properties) {
        super(properties, OUTLINE, "star_lifter_miniature");
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return DShanhaiBlocks.STAR_LIFTER_MINIATURE_ENTITY.create(pos, state);
    }
}
