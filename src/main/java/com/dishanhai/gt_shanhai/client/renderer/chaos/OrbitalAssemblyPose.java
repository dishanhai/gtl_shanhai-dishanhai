// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Signed orthogonal placement about the site center, before world translation. */
final class OrbitalAssemblyPose {
    // ChaosConstruction currently places every archive at its original orientation.
    static final OrbitalAssemblyPose CONSTRUCTED = new OrbitalAssemblyPose(Rotation.NONE, Mirror.NONE);

    private final OrbitalEffectTopology.Placement placement;
    private final Matrix4f basis;

    static OrbitalAssemblyPose of(Rotation rotation, Mirror mirror) {
        return rotation == Rotation.NONE && mirror == Mirror.NONE ? CONSTRUCTED :
                new OrbitalAssemblyPose(rotation, mirror);
    }

    private OrbitalAssemblyPose(Rotation rotation, Mirror mirror) {
        placement = new OrbitalEffectTopology.Placement(BlockPos.ZERO, rotation, mirror);
        var x = placement.direction(new Vec3(1, 0, 0));
        var z = placement.direction(new Vec3(0, 0, 1));
        basis = new Matrix4f().m00((float) x.x).m02((float) x.z).m20((float) z.x).m22((float) z.z);
    }

    void setRoot(Matrix4f destination, Matrix4f local) {
        if (this == CONSTRUCTED) destination.set(local);
        else basis.mul(local, destination);
    }

    Vec3 anchor(Vec3 local) {
        return this == CONSTRUCTED ? local : placement.direction(local);
    }

    /** Signed world-space spin axis for an unchanged right-hand angular velocity. */
    Vec3 axis(Vec3 local) {
        Vec3 axis = anchor(local);
        return mirrored() ? axis.scale(-1) : axis;
    }

    boolean mirrored() {
        return placement.mirror() != Mirror.NONE;
    }

    AABB bounds(AABB local) {
        if (this == CONSTRUCTED) return local;
        // A signed permutation maps each coordinate to exactly one coordinate.
        return new AABB(anchor(new Vec3(local.minX, local.minY, local.minZ)),
                anchor(new Vec3(local.maxX, local.maxY, local.maxZ)));
    }
}
