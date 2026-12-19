package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumPlatform.*;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumDeckTest {
    @Test
    void shaderAndFallbackShareOneEllipticalTopAndAClosedThinRim() {
        record Point(double x, double y, double z, int color) {}
        var vertices = new ArrayList<Point>();
        MillenniumDeck.emit((x, y, z, color) -> vertices.add(new Point(x, y, z, color)));
        assertFalse(vertices.isEmpty());
        assertEquals(0, vertices.size() % 9);
        double area = 0;
        for (int i = 0; i < vertices.size(); i += 9) {
            var center = vertices.get(i);
            var b = vertices.get(i + 1);
            var a = vertices.get(i + 2);
            assertEquals(0., center.x);
            assertEquals(0., center.z);
            assertEquals(b, vertices.get((i + 9) % vertices.size() + 2));
            double triangle = (a.x * b.z - b.x * a.z) * .5;
            assertTrue(triangle > 0.);
            area += triangle;
            for (int j = 0; j < 9; j++) {
                var point = vertices.get(i + j);
                assertEquals(j == 5 || j >= 7 ? BOTTOM : TOP, TOP + point.y, 1e-9);
                if (j > 0) assertEquals(1., Math.hypot(point.x / RX, point.z / RZ), 1e-9);
                int alpha = point.color >>> 24;
                assertTrue(alpha > 0 && alpha < 255);
                assertEquals(j >= 3, alpha / 255. > .6);
            }
        }
        assertEquals(Math.PI * RX * RZ, area, .06);
    }

    @Test
    void contactCoordinatesInvertEveryInstallationHeading() {
        for (var front : List.of(Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST)) {
            var site = new MillenniumWorld.Installation(new BlockPos(-800, 200, 1024), front, 0);
            var pose = new Matrix4f().rotateY((float) Math.toRadians(site.heading()))
                    .translate((float) CENTER, (float) TOP, 0f);
            for (var contact : List.of(new Vector3f(), new Vector3f(3, 0, -8), new Vector3f(-6, 0, 2))) {
                var world = pose.transformPosition(contact, new Vector3f());
                assertEquals(contact.x, MillenniumDeck.localX(front, world.x, world.z), 3e-5);
                assertEquals(contact.z, MillenniumDeck.localZ(front, world.x, world.z), 3e-5);
                assertEquals(TOP, world.y, 1e-5);
            }
        }
    }
}
