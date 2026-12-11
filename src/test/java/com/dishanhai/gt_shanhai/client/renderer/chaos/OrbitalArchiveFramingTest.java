package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalMesh;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OrbitalArchiveFramingTest {
    @Test void sealedArchiveFitsInWideNarrowAndPortraitAtReset() {
        var surface = OrbitalTerminalMesh.request(true, true).join();
        var archive = OrbitalTerminalStructure.packArchive(surface);
        var vertices = archive.vertices().duplicate().order(java.nio.ByteOrder.nativeOrder());
        assertEquals(surface.faces().length * 64, vertices.remaining());
        for (float aspect : new float[]{2.5f, 1.55f, .82f}) {
            float tan = archive.framing().halfAngleTan(aspect);
            var projected = new Matrix4f().perspective((float)(2 * Math.atan(tan)), aspect, .5f, 1150f)
                    .translate(0, 0, -OrbitalArchiveFraming.DISTANCE)
                    .rotateX(OrbitalArchiveFraming.PITCH).rotateY(OrbitalArchiveFraming.YAW);
            var point = new Vector3f();
            float maxX = 0, maxY = 0;
            for (int i = 0; i < vertices.limit(); i += 16) {
                projected.transformProject(point.set(vertices.getFloat(i), vertices.getFloat(i + 4), vertices.getFloat(i + 8)));
                maxX = Math.max(maxX, Math.abs(point.x));
                maxY = Math.max(maxY, Math.abs(point.y));
            }
            assertTrue(maxX <= .8801f && maxY <= .8601f, "all archive surface vertices inside safe frame at " + aspect);
            assertTrue(Math.max(maxX, maxY) >= .8599f, "reset framing uses at least one usable axis at " + aspect);
        }
    }
}
