package com.dishanhai.gt_shanhai.client.renderer.preview;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.BitSet;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumEnvironment.*;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumEnvironmentTest {
    @Test void mirrorVoxelsAndDiffuseBricksUseDisjointTextureRows() {
        var occupied = new BitSet(WIDTH * HEIGHT);
        for (int z = 0; z < 64; z++) for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            occupied.set(index(x, y, z));
            int coarse = brick(x, y, z);
            assertTrue(coarse >= FINE);
            occupied.set(coarse);
        }
        assertEquals(WIDTH * HEIGHT, occupied.nextClearBit(0));
        assertEquals(WIDTH * HEIGHT, occupied.length());
    }

    @Test void roughMaterialsAverageOnlySolidNeighboursWithinTheSameFourBlockCell() {
        int[] data = new int[WIDTH * HEIGHT];
        data[index(60, 49, 48)] = 0x800000ff;
        data[index(63, 51, 50)] = 0xf8ff0000;
        data[index(59, 49, 48)] = 0x8000ff00;
        summarize(data, 48, 48, 48);
        assertEquals(0x107f007f, data[brick(63, 49, 49)]);
        assertEquals(0x0800ff00, data[brick(59, 49, 48)]);
        assertEquals(0, data[brick(63, 52, 48)]);
        assertEquals(0x800000ff, data[index(60, 49, 48)]);
    }

    @Test void negativeCoordinatesAndWorldEdgeKeepTwentyFourBlocksOnAllSides() {
        for (double n : new double[]{-29_999_999.1, -32, -24.01, -1, -.001, 0, 7.99, 8, 31.99, 29_999_999}) {
            var eye = new Vec3(n, n, n);
            var min = aligned(eye);
            assertEquals(0, min.getX() & 15);
            assertEquals(min.getX(), min.getY());
            assertEquals(min.getX(), min.getZ());
            assertTrue(n - min.getX() >= 24 && n - min.getX() < 40);
        }
    }

    @Test void orbitingTheTerminalReprojectsTheSameLoadedBlockWithoutMovingTheWorldProbe() {
        var origin = new BlockPos(29_998_112, 96, -29_998_112);
        var block = new Vector3f(12.5f, 27.5f, 48.5f);
        var world = new Matrix4f().rotationY(.65f).translate(.2f, 0f, -.55f);
        var actual = Vec3.atLowerCornerOf(origin).add(31, 32, 36);
        var worldBasis = basis(world, actual, origin);
        var preserved = new Matrix4f(worldBasis);
        var seen = world.transformPosition(new Vector3f(block).sub(31, 32, 36));
        assertTrue(block.equals(worldBasis.transformPosition(seen), .0001f));
        for (int frame = 0; frame < 24; frame++) {
            var view = new Matrix4f().rotationX(.52f).rotateY(frame * .4f);
            var camera = view.positiveZ(new Vector3f()).mul(360f);
            var virtual = actual.add(camera.x, camera.y, camera.z);
            var relative = new Vector3f(block).sub(31, 32, 36).sub(camera);
            var fromTerminal = view.transformPosition(relative);
            assertTrue(block.equals(basis(view, virtual, origin).transformPosition(fromTerminal), .0002f));
            assertEquals(preserved, worldBasis);
        }
    }

    @Test void fiveCoreGuidesAreOnlyLightAndFitInsideTheCage() {
        int[] counts = new int[5];
        MillenniumFlux.emitBands((x, y, z, u, v, layer, material, seed, edge, color) -> {
            assertEquals(7, layer);
            assertEquals(28, material);
            assertEquals(1f, Math.abs(v));
            assertTrue(u >= 0 && u <= 1);
            assertTrue(x - Math.abs(y)*.28 > 12 && x + Math.abs(y) < 24);
            counts[seed]++;
        });
        for (int count : counts) assertEquals(192 * 4, count);
    }
}
