package com.dishanhai.gt_shanhai.common.machine.starfall;

import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.dishanhai.gt_shanhai.common.block.StellarMiniatureBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class StarfallSpearMiniatureBlock extends StellarMiniatureBlock {
    // Follow the diagonal from the rear jets through the stellar ring to the gate.
    static final VoxelShape OUTLINE = Shapes.or(BASE, box(5, 3, 5, 11, 4.5, 11),
            box(.4, 8.6, .4, 5.2, 10, 5.2), box(1.8, 7, 1.8, 6.5, 11.5, 6.5),
            box(4, 6.8, 4, 9.5, 11.8, 9.5), box(8, 7.5, 8, 12.5, 11, 12.5),
            box(12, 8, 12, 15.7, 10.5, 15.7));

    public StarfallSpearMiniatureBlock(Properties properties) {
        super(properties, OUTLINE, "starfall_spear_miniature");
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return DShanhaiBlocks.STARFALL_SPEAR_MINIATURE_ENTITY.create(pos, state);
    }
}
