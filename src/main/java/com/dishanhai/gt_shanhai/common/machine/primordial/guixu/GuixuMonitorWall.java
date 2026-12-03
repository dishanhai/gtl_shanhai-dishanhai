package com.dishanhai.gt_shanhai.common.machine.primordial.guixu;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** The observation wall's bounds in the ring frame, shared by drawing and server interaction. */
public final class GuixuMonitorWall {
    public static final int CELL_X = 64;
    public static final int CELL_Y0 = 21;
    public static final int CELL_Y1 = 24;
    public static final int CELL_Z0 = -10;
    public static final int CELL_Z1 = 11;

    private GuixuMonitorWall() {}

    public static boolean contains(BlockPos controller, Direction facing, BlockPos glass) {
        if (!facing.getAxis().isHorizontal()) return false;
        var center = GuixuHostGeometry.centerWorld(controller, facing);
        int dx = glass.getX() - center.getX();
        int dz = glass.getZ() - center.getZ();
        int x = facing.getStepX() * dx + facing.getStepZ() * dz;
        int y = glass.getY() - center.getY() + GuixuHostGeometry.RING_Y;
        int z = -facing.getStepZ() * dx + facing.getStepX() * dz;
        return x == CELL_X && y >= CELL_Y0 && y <= CELL_Y1 && z >= CELL_Z0 && z <= CELL_Z1;
    }
}
