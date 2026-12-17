package com.dishanhai.gt_shanhai.common.machine.asteria;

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

/** Moving cells lose their original hitbox. The stationary bridge keeps its solid hull. */
public final class AsteriaBlock extends Block {
    private final int material;

    AsteriaBlock(Properties properties, int material) {
        super(properties.dynamicShape().noOcclusion());
        this.material = material;
    }

    public int material() {
        return material;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        Level level = world instanceof Level direct ? direct : world instanceof LevelChunk chunk ? chunk.getLevel() : null;
        return level != null && AsteriaShell.moving(level, pos, state) ? Shapes.empty() : Shapes.block();
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return getShape(state, world, pos, context);
    }

    @Override
    public boolean skipRendering(BlockState state, BlockState adjacent, Direction face) {
        if (adjacent.getBlock() instanceof AsteriaBlock part) {
            return part.material != AsteriaBlocks.QUARTZ || material == AsteriaBlocks.QUARTZ;
        }
        return super.skipRendering(state, adjacent, face);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        super.onRemove(state, level, pos, newState, isMoving);
        if (state.getBlock() != newState.getBlock()) AsteriaShell.changed(level, pos);
    }
}
