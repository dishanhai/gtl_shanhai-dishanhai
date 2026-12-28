package com.dishanhai.gt_shanhai.common.machine.heliolift;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** One stationary, non-ticking block entity per assembly. Its tier is synchronized by the block state. */
public final class HelioliftAnchorEntity extends BlockEntity {
    // Only the client thread touches this index. No client classes are linked on the server.
    private static final Set<HelioliftAnchorEntity> LOADED = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<HelioliftAnchorEntity> VIEW = Collections.unmodifiableSet(LOADED);
    private long checkedAt = Long.MIN_VALUE;
    private boolean mounted;

    public HelioliftAnchorEntity(BlockEntityType<HelioliftAnchorEntity> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** The polar block can be outside the camera frustum while the star fills the screen. */
    public static Set<HelioliftAnchorEntity> clientAnchors() {
        return VIEW;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && level.isClientSide) {
            checkedAt = Long.MIN_VALUE;
            LOADED.add(this);
        }
    }

    @Override
    public void setRemoved() {
        if (level != null && level.isClientSide) LOADED.remove(this);
        super.setRemoved();
    }

    @Nullable
    public HelioliftLayout layout() {
        var tier = HelioliftFlare.tier(getBlockState());
        return tier == null ? null : HelioliftLayout.of(tier);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        // Also notify tracking clients when the server repaired a missing entity without changing the block.
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** Reject a loose lens before allocating an assembly. All tiers share four identical mounting arms. */
    public boolean mounted() {
        if (level == null || isRemoved() || HelioliftFlare.tier(getBlockState()) == null) return false;
        long tick = level.getGameTime();
        if (checkedAt == tick) return mounted;
        checkedAt = tick;
        int arms = 0;
        var probe = new BlockPos.MutableBlockPos();
        for (var direction : Direction.Plane.HORIZONTAL) {
            probe.setWithOffset(worldPosition, direction);
            if (!level.isLoaded(probe) || !level.getBlockState(probe).is(getBlockState().getBlock())) continue;
            probe.move(direction).move(Direction.UP);
            if (level.isLoaded(probe) && level.getBlockState(probe).is(HelioliftBlocks.get("claret"))) arms++;
        }
        // Leave the other channels running through local repairs at the pole.
        mounted = arms >= 2;
        return mounted;
    }

    @Override
    public AABB getRenderBoundingBox() {
        var layout = layout();
        if (layout == null) return new AABB(worldPosition);
        int reach = switch (layout.tier()) {
            case STANDARD -> 67;
            case AB -> 81;
            case O -> 96;
        };
        return new AABB(worldPosition.subtract(layout.anchor())).inflate(reach);
    }
}
