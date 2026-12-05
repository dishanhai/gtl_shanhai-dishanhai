// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class OrbitalAssemblyPoseTest {
    private static final Vec3 PIVOT = new Vec3(4, 1, 3);
    private static final AABB BOUNDS = new AABB(-1, -2, -3, 4, 5, 6);

    @Test
    void matchesTopologyForEveryTemplatePlacement() {
        var distinct = new HashSet<Vec3>();
        var origin = new BlockPos(37, 83, -101);
        for (Rotation rotation : Rotation.values()) {
            for (Mirror mirror : Mirror.values()) {
                var expected = new OrbitalEffectTopology.Placement(origin, rotation, mirror);
                var pose = OrbitalAssemblyPose.of(rotation, mirror);
                var center = Vec3.atCenterOf(origin);
                distinct.add(pose.anchor(PIVOT));
                assertVector(expected.toWorld(PIVOT), pose.anchor(PIVOT).add(center));
                assertEquals(expected.toWorld(BOUNDS), pose.bounds(BOUNDS).move(center));
                assertEquals(mirror != Mirror.NONE, pose.mirrored());

                var model = new Matrix4f();
                var local = new Matrix4f().translation(4, 1, 3).rotateY(.61f).rotateX(.24f);
                pose.setRoot(model, local);
                var testPoint = new Vector3f(1.5f, -3, 2);
                assertVector(expected.direction(toVec(local.transformPosition(new Vector3f(testPoint)))),
                        toVec(model.transformPosition(new Vector3f(testPoint))));
                // Reflections reverse triangle winding while the physical outside normal
                // remains the inverse-transpose image of the source normal.
                assertEquals(pose.mirrored() ? -1 : 1, model.determinant3x3(), 1e-5);
                var normal = new Vector3f(0, 1, 0);
                assertVector(expected.direction(toVec(local.normal(new Matrix4f()).transformDirection(new Vector3f(normal)))),
                        toVec(model.normal(new Matrix4f()).transformDirection(new Vector3f(normal))));

                var axis = new Vec3(1, 2, 3).normalize();
                var lever = new Vec3(2, -3, 1);
                // Velocity at a rotating mechanical port must reflect with the port.
                assertVector(expected.direction(axis.cross(lever)), pose.axis(axis).cross(pose.anchor(lever)));
            }
        }
        assertEquals(8, distinct.size());
        assertSame(OrbitalAssemblyPose.CONSTRUCTED, OrbitalAssemblyPose.of(Rotation.NONE, Mirror.NONE));
        assertSame(BOUNDS, OrbitalAssemblyPose.CONSTRUCTED.bounds(BOUNDS));
    }

    private static Vec3 toVec(Vector3f vector) {
        return new Vec3(vector.x, vector.y, vector.z);
    }

    private static void assertVector(Vec3 expected, Vec3 actual) {
        assertEquals(expected.x, actual.x, 1e-5);
        assertEquals(expected.y, actual.y, 1e-5);
        assertEquals(expected.z, actual.z, 1e-5);
    }
}
