// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.google.gson.GsonBuilder;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Numerical companion to the framebuffer probe. Projected ellipsoids describe geometry, not luminous pixels. */
public final class OrbitalSceneStatistics {
    private static final int WIDTH = 800, HEIGHT = 600;
    private static final int[] VIEWPORT = {0, 0, WIDTH, HEIGHT};

    public static void main(String[] args) throws Exception {
        long seed = Long.parseLong(args[0]);
        var scene = new OrbitalCosmicScene(seed);
        var report = new LinkedHashMap<String, Object>();
        report.put("seed", seed);
        report.put("galaxies", scene.galaxies.size());
        int[] radial = new int[10], sizes = new int[7];
        float[] upper = {.05f, .10f, .20f, .32f, .48f, 1.8f};
        for (var g : scene.galaxies) {
            radial[Math.min(9, (int) (g.center().length() / OrbitalCosmicScene.RADIUS * 10))]++;
            int size = 0;
            while (size < upper.length && g.radius() >= upper[size]) size++;
            sizes[size]++;
        }
        report.put("radial_equal_width_deciles", radial);
        report.put("radius_bin_upper_exclusive_blocks", upper);
        report.put("radius_bin_counts_final_overflow", sizes);
        var groups = new ArrayList<>();
        for (var center : scene.clusterCenters) {
            long members = scene.galaxies.stream().filter(g -> g.center().distanceSquared(center) <= 4).count();
            groups.add(Map.of("center", xyz(center), "count_within_2_blocks", members,
                    "density_per_cubic_block", members / (32 * Math.PI / 3)));
        }
        report.put("cluster_sphere_measurements", groups);
        var network = new ArrayList<>();
        for (var link : scene.network) {
            var centerline = new ArrayList<>();
            for (int i = 0; i <= 16; i++) centerline.add(xyz(link.at(i / 16f)));
            network.add(Map.of("from", xyz(link.start()), "to", xyz(link.end()), "width", link.width(), "centerline", centerline));
        }
        report.put("filament_edges", network);
        var voids = new ArrayList<>();
        for (var v : scene.voidRegions) {
            long count = scene.galaxies.stream().filter(g -> {
                var p = g.center();
                return v.sample(p.x, p.y, p.z) > .5625f;
            }).count();
            voids.add(Map.of("center", xyz(v.center()), "semi_axes", xyz(v.size()), "galaxies_inside_half_radius", count));
        }
        report.put("void_ellipsoids", voids);
        int voxels = 0, clear = 0, bright = 0;
        for (int z = 0; z < OrbitalCosmicScene.LAYERS; z++) {
            for (int y = 0; y < OrbitalCosmicScene.LAYERS; y++) {
                for (int x = 0; x < OrbitalCosmicScene.LAYERS; x++) {
                    float norm = 2f / (OrbitalCosmicScene.LAYERS - 1);
                    float dx = x * norm - 1, dy = y * norm - 1, dz = z * norm - 1;
                    if (dx * dx + dy * dy + dz * dz > 1) continue;
                    var d = scene.atlas;
                    int i = OrbitalCosmicScene.atlasIndex(x,y,z);
                    voxels++;
                    if ((d[i] | d[i+1] | d[i+2] | d[i+3]) == 0) clear++;
                    if (Byte.toUnsignedInt(d[i]) >= 45) bright++;
                }
            }
        }
        report.put("atlas_inside_physical_sphere", Map.of("voxels", voxels, "zero_density", clear, "filament_over_45", bright));
        var projections = new LinkedHashMap<String, Object>();
        projections.put("front", projection(scene, 0, 0, 64, 63));
        projections.put("oblique", projection(scene, 51, 23, 24, 50));
        projections.put("side", projection(scene, 64, 0, 0, 63));
        projections.put("interior", projection(scene, 0, 0, 9, 103));
        report.put("projected_geometry_800x600", projections);
        Files.writeString(Path.of(args[1]), new GsonBuilder().setPrettyPrinting().create().toJson(report));
    }

    private static float[] xyz(Vector3f v) { return new float[]{v.x, v.y, v.z}; }

    private static Map<String, Object> projection(OrbitalCosmicScene scene, float x, float y, float z, int fov) {
        var view = new Matrix4f().lookAt(x,y,z,0,0,0,0,1,0);
        var clip = new Matrix4f().perspective((float) Math.toRadians(fov), (float) WIDTH / HEIGHT, .05f, 512).mul(view);
        var coverage = new BitSet(WIDTH * HEIGHT);
        int[] projected = new int[4];
        float focal = HEIGHT * .5f / (float) Math.tan(Math.toRadians(fov) * .5);
        var eye = new Vector3f(x, y, z);
        var cameraToWorld = new Matrix4f(view).invert();
        var cameraRight = cameraToWorld.transformDirection(new Vector3f(1, 0, 0));
        var cameraUp = cameraToWorld.transformDirection(new Vector3f(0, 1, 0));
        var cameraFront = cameraToWorld.transformDirection(new Vector3f(0, 0, -1));
        for (var g : scene.galaxies) {
            float depth = -view.transformPosition(g.center(), new Vector3f()).z;
            float radius = g.radius();
            if (depth + radius <= .05f) continue;
            int minX = 0, minY = 0, maxX = WIDTH - 1, maxY = HEIGHT - 1;
            if (depth > radius + .05f) {
                var c = clip.project(g.center(), VIEWPORT, new Vector3f());
                float dilation = radius / (depth - radius);
                float rx = dilation * (focal + Math.abs(c.x - WIDTH * .5f));
                float ry = dilation * (focal + Math.abs(c.y - HEIGHT * .5f));
                minX = Math.max(0, (int) Math.floor(c.x - rx)); maxX = Math.min(maxX, (int) Math.ceil(c.x + rx));
                minY = Math.max(0, (int) Math.floor(c.y - ry)); maxY = Math.min(maxY, (int) Math.ceil(c.y + ry));
            }
            if (minX > maxX || minY > maxY) continue;
            float diameter = 2 * focal * radius / Math.max(.05f, depth);
            projected[diameter < 1 ? 0 : diameter < 4 ? 1 : diameter < 16 ? 2 : 3]++;
            var origin = local(g, eye.sub(g.center(), new Vector3f()));
            Vector3f u = local(g, cameraRight), v = local(g, cameraUp), w = local(g, cameraFront);
            float constant = origin.lengthSquared() - 1;
            // Intersect the pixel-center ray with the oriented ellipsoid. A tangent-plane
            // approximation diverges near the interior camera and can cover the whole screen.
            for (int py = minY; py <= maxY; py++) {
                float dy = (py + .5f - HEIGHT * .5f) / focal;
                for (int px = minX; px <= maxX; px++) {
                    float dx = (px + .5f - WIDTH * .5f) / focal;
                    float ax = w.x + u.x * dx + v.x * dy, ay = w.y + u.y * dx + v.y * dy, az = w.z + u.z * dx + v.z * dy;
                    float b = origin.x * ax + origin.y * ay + origin.z * az, a = ax*ax + ay*ay + az*az;
                    float det = b*b - a*constant;
                    if (det >= 0 && -b + Math.sqrt(det) >= .05 * a) coverage.set(py*WIDTH+px);
                }
            }
        }
        return Map.of("eye", new float[]{x,y,z}, "vertical_fov", fov, "coverage_pixels", coverage.cardinality(),
                "viewport_fraction", coverage.cardinality() / (double) (WIDTH * HEIGHT),
                "bounds_touching_viewport", Arrays.stream(projected).sum(), "nominal_diameters_lt_1_4_16_else", projected);
    }

    private static Vector3f local(OrbitalCosmicScene.Galaxy galaxy, Vector3f v) {
        var p = galaxy.orientation().transformInverse(v, new Vector3f()).div(galaxy.radius());
        p.y /= galaxy.thickness();
        return p;
    }
}
