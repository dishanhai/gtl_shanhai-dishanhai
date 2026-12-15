package com.dishanhai.gt_shanhai.common.machine.millennium;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

public final class MillenniumMiniatureBlockEntity extends BlockEntity {
    private final AABB renderBounds;
    private Playback playback = new Playback(0, 0);

    public MillenniumMiniatureBlockEntity(BlockEntityType<MillenniumMiniatureBlockEntity> type,
                                          BlockPos pos, BlockState state) {
        super(type, pos, state);
        renderBounds = new AABB(pos);
    }

    @Override
    public AABB getRenderBoundingBox() {
        // The projection extends above the pedestal's collision shape.
        return renderBounds;
    }

    public double animationTick(double gameTime) {
        return playback.tick(gameTime, getBlockState().getValue(MillenniumMiniatureBlock.DYNAMIC));
    }

    void rebase(long gameTime, boolean wasDynamic) {
        playback = playback.rebase(gameTime, wasDynamic);
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        playback.write(tag);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        playback = Playback.read(tag);
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        playback.write(tag);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    // The block state owns the mode. Only placement and toggles change these two timestamps.
    record Playback(long elapsed, long anchor) {
        private static final String ELAPSED = "AnimationTicks";
        private static final String ANCHOR = "AnimationAnchor";

        double tick(double gameTime, boolean dynamic) {
            if (!dynamic || !Double.isFinite(gameTime) || gameTime <= anchor) return elapsed;
            return elapsed + (gameTime - anchor);
        }

        Playback rebase(long gameTime, boolean wasDynamic) {
            return new Playback((long) tick(gameTime, wasDynamic), Math.max(0, gameTime));
        }

        void write(CompoundTag tag) {
            tag.putLong(ELAPSED, elapsed);
            tag.putLong(ANCHOR, anchor);
        }

        static Playback read(CompoundTag tag) {
            if (!tag.contains(ELAPSED, Tag.TAG_LONG) || !tag.contains(ANCHOR, Tag.TAG_LONG)) return new Playback(0, 0);
            return new Playback(Math.max(0, tag.getLong(ELAPSED)), Math.max(0, tag.getLong(ANCHOR)));
        }
    }
}
