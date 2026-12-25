package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWork;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumScaffoldTest {
    @Test
    void signedCoordinatesDoNotBleedIntoAdjacentBytesOrTheMaterialSymbol() {
        int[] offsets = {-128, -84, -1, 0, 1, 60, 127};
        for (int x : offsets) for (int y : offsets) for (int z : offsets) {
            for (int symbol = 'B'; symbol <= 'I'; symbol++) {
                int cell = MillenniumScaffoldCells.pack(x, y, z, symbol);
                assertEquals((x & 255) | (y & 255) << 8 | (z & 255) << 16 | symbol << 24, cell);
                assertEquals(x, MillenniumScaffoldCells.x(cell));
                assertEquals(y, MillenniumScaffoldCells.y(cell));
                assertEquals(z, MillenniumScaffoldCells.z(cell));
                assertEquals(symbol, MillenniumScaffoldCells.symbol(cell));
            }
        }
    }

    private static MillenniumWork order(String state) {
        boolean shortfall = state.equals("material");
        return new MillenniumWork(1, 2, "g1", 31, 60, state, 8,
                shortfall ? "block.gt_shanhai.millennium_reflector" : "", shortfall ? 10829 : 0, "off");
    }

    @Test
    void sweepInterpolatesPartialTicksAndRepeatsAfterEightyTicks() {
        var running = order("running");
        for (int i = 0; i <= 320; i++) {
            double tick = i / 4.0;
            float phase = MillenniumScaffold.sweep(running, tick, false);
            assertTrue(phase >= 0f && phase < 1f);
            assertEquals((tick % 80) / 80, phase, 1e-6);
            assertEquals(phase, MillenniumScaffold.sweep(running, 24_000_080 + tick, false), 1e-6f);
        }
    }

    @Test
    void heldOrdersOrdinaryResearchAndReducedMotionKeepTheScaffoldStill() {
        var research = new MillenniumWork(2, 2, "g1", 15, 30, "running", 9, "", 0, "off");
        for (double tick : new double[]{.25, 20, 79.75, 99}) {
            assertEquals(0f, MillenniumScaffold.sweep(order("running"), tick, true));
            assertEquals(0f, MillenniumScaffold.sweep(research, tick, false));
            assertEquals(0f, MillenniumScaffold.sweep(MillenniumWork.idle(1, "off"), tick, false));
            for (String state : List.of("material", "paused", "blocked", "offline")) {
                assertEquals(0f, MillenniumScaffold.sweep(order(state), tick, false), state);
            }
        }
    }

    private static Vector3f corner(int id) {
        assertTrue(id >= 0 && id < 8);
        return new Vector3f(id & 1, id >> 1 & 1, id >> 2 & 1);
    }

    @Test
    void vertexShaderStripCoversEachCubeFaceOnceWithOutwardWinding() throws IOException {
        var shader = Files.readString(Path.of("src/main/resources/assets/gt_shanhai/shaders/core/millennium_scaffold.vsh"));
        var declaration = Pattern.compile("constintcorners\\[14]=int\\[14]\\(([^)]+)\\);")
                .matcher(shader.replaceAll("(?s)/\\*.*?\\*/|//[^\\r\\n]*|\\s+", ""));
        assertTrue(declaration.find(), "Missing cube triangle strip");
        int[] strip = Arrays.stream(declaration.group(1).split(",")).mapToInt(Integer::parseInt).toArray();
        assertEquals(14, strip.length);
        int[] triangles = new int[6];
        int[] vertices = new int[6];
        for (int i = 0; i < strip.length - 2; i++) {
            // OpenGL reverses the first two vertices of every odd strip triangle.
            int a = strip[i + (i & 1)], b = strip[i + 1 - (i & 1)], c = strip[i + 2];
            var origin = corner(a);
            var normal = corner(b).sub(origin).cross(corner(c).sub(origin));
            assertEquals(1f, normal.lengthSquared(), "Not a half-face at triangle " + i);
            int axis = normal.maxComponent();
            int side = (a >> axis) & 1;
            assertEquals(2f * side - 1f, normal.get(axis), "Inward triangle " + i);
            int face = 2 * axis + side;
            int mask = (1 << a) | (1 << b) | (1 << c);
            if (triangles[face]++ == 1) {
                int shared = vertices[face] & mask;
                assertEquals(2, Integer.bitCount(shared));
                int first = Integer.numberOfTrailingZeros(shared);
                int second = Integer.numberOfTrailingZeros(Integer.highestOneBit(shared));
                assertEquals(7 ^ (1 << axis), first ^ second, "Must share the face diagonal");
            }
            vertices[face] |= mask;
        }
        for (int face = 0; face < 6; face++) {
            assertEquals(2, triangles[face]);
            assertEquals(4, Integer.bitCount(vertices[face]));
        }
    }
}
