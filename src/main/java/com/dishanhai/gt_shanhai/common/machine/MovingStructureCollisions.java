package com.dishanhai.gt_shanhai.common.machine;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumCollision;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterWorld;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

/** 原版移动和 Radium 的移动、相交查询必须使用相同的动态几何。 */
public final class MovingStructureCollisions {
    private MovingStructureCollisions() {}

    public static List<VoxelShape> query(Level level, Entity entity, AABB box) {
        var rings = StarLifterWorld.collisions(level, entity, box);
        var installations = MillenniumWorld.installations(level);
        if (installations.isEmpty() || entity != null && entity.isSpectator()) return rings;
        List<VoxelShape> combined = null;
        for (var site : installations) {
            if (!site.bounds().intersects(box)) continue;
            var shell = MillenniumCollision.shape(site, level.getGameTime(), box, entity);
            if (shell.isEmpty()) continue;
            if (combined == null) combined = new ArrayList<>(rings);
            combined.add(shell);
        }
        return combined == null ? rings : combined;
    }
}
