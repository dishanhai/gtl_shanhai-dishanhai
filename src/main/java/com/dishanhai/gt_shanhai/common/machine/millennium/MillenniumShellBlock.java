package com.dishanhai.gt_shanhai.common.machine.millennium;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Only installed moving cells yield their static shape to the animated shells. */
public final class MillenniumShellBlock extends Block {
    public MillenniumShellBlock(Properties properties) {
        super(properties.dynamicShape().noOcclusion());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        Level level = world instanceof Level direct ? direct : world instanceof LevelChunk chunk ? chunk.getLevel() : null;
        return level != null && MillenniumWorld.isReplaced(level, pos, state) ? Shapes.empty() : Shapes.block();
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return getShape(state, world, pos, context);
    }

    @Override
    public boolean skipRendering(BlockState state, BlockState adjacent, Direction face) {
        return adjacent.getBlock() instanceof MillenniumShellBlock || super.skipRendering(state, adjacent, face);
    }
}
