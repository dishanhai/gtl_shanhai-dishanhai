package com.dishanhai.gt_shanhai.common.machine.chaos;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;

/** Maps the north-facing archive basis to a site's actual horizontal basis. */
public enum OrbitalOrientation {
    NORTH(Direction.NORTH, Rotation.NONE),
    EAST(Direction.EAST, Rotation.CLOCKWISE_90),
    SOUTH(Direction.SOUTH, Rotation.CLOCKWISE_180),
    WEST(Direction.WEST, Rotation.COUNTERCLOCKWISE_90);

    public static final String KEY = "archiveFacing";
    private final Direction front;
    private final Rotation rotation;

    OrbitalOrientation(Direction front, Rotation rotation) {
        this.front = front;
        this.rotation = rotation;
    }

    public static OrbitalOrientation from(Direction front) {
        if (front == null) return NORTH;
        return switch (front) {
            case EAST -> EAST;
            case SOUTH -> SOUTH;
            case WEST -> WEST;
            default -> NORTH;
        };
    }

    public static OrbitalOrientation read(CompoundTag tag) {
        var front = tag == null ? null : Direction.byName(tag.getString(KEY));
        return front == null ? NORTH : from(front);
    }

    void write(CompoundTag tag) { tag.putString(KEY, front.getName()); }
    public Direction front() { return front; }
    public Rotation rotation() { return rotation; }
    public float modelYaw() {
        return switch (this) {
            case NORTH -> 0;
            case EAST -> (float) (-Math.PI / 2);
            case SOUTH -> (float) Math.PI;
            case WEST -> (float) (Math.PI / 2);
        };
    }

    public OrbitalOrientation inverse() {
        return switch (this) {
            case EAST -> WEST;
            case WEST -> EAST;
            default -> this;
        };
    }

    public BlockPos rotate(BlockPos offset) {
        return switch (this) {
            case NORTH -> offset;
            case EAST -> new BlockPos(-offset.getZ(), offset.getY(), offset.getX());
            case SOUTH -> new BlockPos(-offset.getX(), offset.getY(), -offset.getZ());
            case WEST -> new BlockPos(offset.getZ(), offset.getY(), -offset.getX());
        };
    }

    public Vec3 rotate(Vec3 offset) {
        return switch (this) {
            case NORTH -> offset;
            case EAST -> new Vec3(-offset.z, offset.y, offset.x);
            case SOUTH -> new Vec3(-offset.x, offset.y, -offset.z);
            case WEST -> new Vec3(offset.z, offset.y, -offset.x);
        };
    }

    public BlockPos world(BlockPos origin, BlockPos offset) { return world(origin,offset.getX(),offset.getY(),offset.getZ()); }
    public BlockPos world(BlockPos origin, int x, int y, int z) {
        return switch (this) {
            case NORTH -> origin.offset(x,y,z);
            case EAST -> origin.offset(-z,y,x);
            case SOUTH -> origin.offset(-x,y,-z);
            case WEST -> origin.offset(z,y,-x);
        };
    }
    public BlockPos local(BlockPos origin, BlockPos position) {
        return inverse().world(BlockPos.ZERO, position.getX()-origin.getX(), position.getY()-origin.getY(), position.getZ()-origin.getZ());
    }
}
