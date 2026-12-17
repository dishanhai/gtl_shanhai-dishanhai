package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.client.time.ShanhaiClientClock;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumOrbit;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld;
import net.minecraft.client.Minecraft;
import org.joml.Matrix3f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;

/** 原版精美画质最多绘制相机周围 21×21 列雨。仅向这片区域投影运行中的巨构。 */
public final class MillenniumRainOcclusion {
    private static final int RANGE = 10, WIDTH = 2 * RANGE + 1;
    private final int[] heights = new int[WIDTH * WIDTH];
    private final Matrix3f rotation = new Matrix3f();
    private final Vector3f origin = new Vector3f(), a = new Vector3f(), b = new Vector3f(), c = new Vector3f();
    private int left, north;
    private boolean active;

    public void prepare(float partial, double x, double y, double z) {
        var level = Minecraft.getInstance().level;
        active = false;
        if (level == null) return;
        var sites = MillenniumWorld.installations(level);
        if (sites.isEmpty()) return;
        // Same interpolated contact pose as MillenniumRenderer.geometryTick, including replay freeze.
        double now = level.getGameTime() + (ShanhaiClientClock.frozen() ? 0. : (double) partial - 1.);
        prepare(sites, now, x, y, z);
    }

    void prepare(List<MillenniumWorld.Installation> sites, double now, double x, double y, double z) {
        active = false;
        left = (int) Math.floor(x) - RANGE;
        north = (int) Math.floor(z) - RANGE;
        int floor = (int) Math.floor(y) - RANGE;
        for (var site : sites) {
            var center = site.center();
            if (now < site.startTick() || center.distanceToSqr(x, y, z) > 512 * 512) continue;
            double dx = center.x - .5 - left - RANGE, dz = center.z - .5 - north - RANGE;
            int grade = site.work().grade();
            double reach = (grade >= 6 ? MillenniumOrbit.REACH : MillenniumRing.RADIUS) + 1.5 * RANGE;
            double height = grade >= 6 ? MillenniumOrbit.REACH : MillenniumGeometry.SWEEP_RADIUS;
            if (dx * dx + dz * dz > reach * reach || center.y + height < floor) continue;
            if (!active) Arrays.fill(heights, Integer.MIN_VALUE);
            active = true;
            origin.set((float) dx + RANGE, (float) center.y, (float) dz + RANGE);
            double tick = now - site.startTick();
            float heading = (float) Math.toRadians(site.heading());
            if (Math.hypot(dx, dz) <= 50.) {
                boolean shielded = site.work().shielded();
                sphere(shielded ? MillenniumGeometry.CAGE_RADIUS : MillenniumGeometry.CORE_RADIUS);
                rotation.rotationY(heading).rotate(MillenniumGeometry.cageOrientation(tick));
                project(shielded ? Roofs.STABILIZERS : Roofs.STRUTS, floor);
            }
            for (int i = 0; i < Math.min(grade, MillenniumGeometry.LAYERS.size()); i++) {
                var layer = MillenniumGeometry.LAYERS.get(i);
                if (center.y + layer.radius() < floor) continue;
                rotation.rotationY(heading).rotate(layer.orientation(tick));
                project(Roofs.LAYERS.get(i), floor);
            }
            if (grade < 5) continue;
            rotation.rotationY(heading);
            project(Roofs.STATION, floor);
            rotation.rotate(MillenniumRing.orientation(tick));
            project(Roofs.ROTOR, floor);
            if (grade >= 6) for (int i = 0; i < 2; i++) {
                rotation.rotationY(heading).rotate(MillenniumOrbit.orientation(i, tick));
                project(Orbits.BELTS.get(i), floor);
            }
        }
    }

    public int clip(int x, int z, int bottom, int top) {
        if (!active || x < left || z < north || x >= left + WIDTH || z >= north + WIDTH) return bottom;
        return Math.min(top, Math.max(bottom, heights[(z - north) * WIDTH + x - left]));
    }

    private void sphere(float radius) {
        if (Math.abs(origin.x - RANGE) > radius + RANGE || Math.abs(origin.z - RANGE) > radius + RANGE) return;
        for (int z = 0; z < WIDTH; z++) for (int x = 0; x < WIDTH; x++) {
            float dx = origin.x - x, dz = origin.z - z;
            float h2 = radius * radius - dx * dx - dz * dz;
            if (h2 >= 0) cover(x, z, origin.y + Math.sqrt(h2));
        }
    }

    private void project(Patch[] patches, int floor) {
        for (var patch : patches) {
            rotation.transform(patch.center, a).add(origin);
            if (Math.abs(a.x - RANGE) > RANGE + patch.radius || Math.abs(a.z - RANGE) > RANGE + patch.radius
                    || a.y + patch.radius < floor) continue;
            float[] p = patch.vertices;
            for (int i = 0; i < p.length; i += 9) {
                rotation.transform(p[i], p[i + 1], p[i + 2], a).add(origin);
                rotation.transform(p[i + 3], p[i + 4], p[i + 5], b).add(origin);
                rotation.transform(p[i + 6], p[i + 7], p[i + 8], c).add(origin);
                triangle();
            }
        }
    }

    // All three meshes wind outwards. Only upward faces can be the first hit from above.
    private void triangle() {
        float bx = b.x - a.x, bz = b.z - a.z, cx = c.x - a.x, cz = c.z - a.z;
        float det = bx * cz - bz * cx;
        if (det >= -1e-6f) return;
        int x0 = Math.max(0, (int) Math.ceil(Math.min(a.x, Math.min(b.x, c.x))));
        int x1 = Math.min(WIDTH - 1, (int) Math.floor(Math.max(a.x, Math.max(b.x, c.x))));
        int z0 = Math.max(0, (int) Math.ceil(Math.min(a.z, Math.min(b.z, c.z))));
        int z1 = Math.min(WIDTH - 1, (int) Math.floor(Math.max(a.z, Math.max(b.z, c.z))));
        for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) {
            float dx = x - a.x, dz = z - a.z;
            float u = (dx * cz - dz * cx) / det, v = (dz * bx - dx * bz) / det;
            if (u >= -1e-5f && v >= -1e-5f && u + v <= 1.00001f) {
                cover(x, z, a.y + u * (b.y - a.y) + v * (c.y - a.y));
            }
        }
    }

    private void cover(int x, int z, double height) {
        int index = z * WIDTH + x;
        heights[index] = Math.max(heights[index], (int) Math.ceil(height));
    }

    private record Patch(Vector3f center, float radius, float[] vertices) {}

    private static final class Orbits {
        static final List<Patch[]> BELTS = IntStream.range(0, 2)
                .mapToObj(i -> Roofs.capture(out -> MillenniumOrbit.belt(i).forEach(p -> MillenniumMesh.emitRing(out, p))))
                .toList();
    }

    // Build once on the first nearby downpour. Six consecutive triangles span one panel edge
    // including its bevel, side and back. Keep each group local for cheap bounding-sphere culling.
    private static final class Roofs implements MillenniumMesh.Sink {
        static final List<Patch[]> LAYERS = IntStream.range(0, MillenniumGeometry.LAYERS.size())
                .mapToObj(i -> capture(out -> MillenniumMesh.emitLayer(out, i))).toList();
        static final Patch[] STABILIZERS = capture(MillenniumStabilizers::emit);
        static final Patch[] STRUTS = capture(MillenniumMesh::emitCage);
        static final Patch[] STATION = capture(MillenniumMesh::emitStation);
        static final Patch[] ROTOR = capture(out -> MillenniumRing.ROTOR.forEach(piece -> MillenniumMesh.emitRing(out, piece)));
        private final List<Patch> patches = new ArrayList<>();
        private final float[] vertices = new float[6 * 9];
        private int size;

        private static Patch[] capture(Consumer<MillenniumMesh.Sink> emit) {
            var mesh = new Roofs();
            emit.accept(mesh);
            if (mesh.size > 0) mesh.flush();
            return mesh.patches.toArray(Patch[]::new);
        }

        @Override
        public void put(double x, double y, double z, float u, float v, int layer, int material, int seed, int edge, int color) {
            vertices[size++] = (float) x;
            vertices[size++] = (float) y;
            vertices[size++] = (float) z;
            if (size == vertices.length) flush();
        }

        private void flush() {
            var center = new Vector3f();
            for (int i = 0; i < size; i += 3) center.add(vertices[i], vertices[i + 1], vertices[i + 2]);
            center.mul(3f / size);
            float radius = 0;
            for (int i = 0; i < size; i += 3) {
                radius = Math.max(radius, center.distance(vertices[i], vertices[i + 1], vertices[i + 2]));
            }
            patches.add(new Patch(center, radius, Arrays.copyOf(vertices, size)));
            size = 0;
        }
    }
}
