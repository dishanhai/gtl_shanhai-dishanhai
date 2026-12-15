package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Objects;

/** Three rigid, radially separated orbits inside the cage. Only the world shader draws these collectors. */
public final class MillenniumSwarm {
    static final int LEADS = 8;
    static final int COUNT = LEADS * 3;
    static final int PERIOD = 800;
    static final float RADIUS = MillenniumGeometry.CORE_RADIUS + 7.4f;
    static final int INNER_COUNT = 12, OUTER_COUNT = 18;
    static final float INNER_RADIUS = 14.95f, OUTER_RADIUS = 22.36f;
    static final int INNER_PERIOD = 540, OUTER_PERIOD = 1080;
    static final int WING = 13, HUB = 14, RIM = 15;
    private static final float QUARTER = (float) (Math.PI * .5);
    private static final float[] PANEL_X = {.32f, .54f, 1.83f, 2f, 2f, 1.83f, .54f, .32f};
    private static final float[] PANEL_Y = {-.20f, -.40f, -.40f, -.27f, .27f, .40f, .40f, .20f};

    private MillenniumSwarm() {}

    /** In the host frame +X points to the approach. Incline the orbit so the star stays visible. */
    public static Matrix4f orbit(Matrix4f heading, double ticks) {
        return heading.rotateX(.40f).rotateZ(-1.1f).rotateX(-QUARTER)
                .rotateZ((float) (Math.TAU * (ticks % PERIOD) / PERIOD));
    }

    /** Same clock and heading as the main orbit. The outer pickets run retrograde. */
    public static Matrix4f escort(Matrix4f heading, double ticks, int group) {
        return switch (group) {
            case 1 -> heading.rotateX(-.71f).rotateZ(.89f).rotateX(-QUARTER)
                    .rotateZ((float) (.19 + Math.TAU * (ticks % INNER_PERIOD) / INNER_PERIOD));
            case 2 -> heading.rotateX(1.24f).rotateZ(-.68f).rotateX(-QUARTER)
                    .rotateZ((float) (1.07 - Math.TAU * (ticks % OUTER_PERIOD) / OUTER_PERIOD));
            default -> throw new IllegalArgumentException("Unknown escort orbit " + group);
        };
    }

    private static Matrix4f primaryPose(int i) {
        float a = (float) (i * Math.TAU / COUNT);
        float offset = (i % 3 - 1) * .22f;
        return new Matrix4f().rotationZ(a).translate(RADIUS, 0, offset);
    }

    private static int primarySeed(int i) {
        return Math.round(255f * i / COUNT);
    }

    /** Light attachments use exactly the local hub positions and phase codes of the large craft. */
    static Vector3f leadCenter(int index) {
        return primaryPose(3 * Objects.checkIndex(index, LEADS)).getTranslation(new Vector3f());
    }

    static int leadSeed(int index) {
        return primarySeed(3 * Objects.checkIndex(index, LEADS));
    }

    /** Emitted once into the opaque TRIANGLES buffer. One octagonal bus and four two-sided wings per craft. */
    public static void emit(MillenniumMesh.Sink out) {
        for (int i = 0; i < COUNT; i++) {
            float scale = i % 3 == 0 ? 1f : .68f;
            // Cant the lower face toward the stellar disc. Each leading collector has two smaller neighbours.
            var body = primaryPose(i).rotateY(.24f).scale(scale);
            craft(out, body, primarySeed(i), 255, 4);
        }
    }

    /** Smaller cruciform collectors near the star and two-wing pickets just inside the struts. */
    public static void emitEscorts(MillenniumMesh.Sink out) {
        for (int group = 1; group <= 2; group++) {
            boolean inner = group == 1;
            int count = inner ? INNER_COUNT : OUTER_COUNT;
            float radius = inner ? INNER_RADIUS : OUTER_RADIUS;
            for (int i = 0; i < count; i++) {
                float a = (float) (i * Math.TAU / count);
                float scale = (inner ? .55f : .32f) * (i % 3 == 0 ? 1f : .84f);
                var body = new Matrix4f().rotationZ(a).translate(radius, 0, 0)
                        .rotateY(inner ? .86f : 1.12f).rotateZ(inner ? QUARTER / 2 : QUARTER).scale(scale);
                craft(out, body, Math.round(255f * i / count), group, inner ? 4 : 2);
            }
        }
    }

    private static void craft(MillenniumMesh.Sink out, Matrix4f body, int seed, int group, int wings) {
        part(out, body, seed, group, HUB);
        for (int j = 0; j < wings; j++) {
            part(out, new Matrix4f(body).rotateZ(QUARTER * j * (4 / wings)), seed, group, WING);
        }
    }

    private static void part(MillenniumMesh.Sink out, Matrix4f pose, int seed, int group, int material) {
        boolean hub = material == HUB;
        float h = hub ? .27f : .085f;
        var top = new Vector3f[8];
        var bottom = new Vector3f[8];
        var u = new float[8];
        var v = new float[8];
        for (int j = 0; j < 8; j++) {
            double a = (j + .5) * Math.PI / 4;
            float x = hub ? .57f * (float) Math.cos(a) : PANEL_X[j];
            float y = hub ? .57f * (float) Math.sin(a) : PANEL_Y[j];
            u[j] = hub ? x / .57f : (x - .32f) / 1.68f;
            v[j] = y / (hub ? .57f : .4f);
            top[j] = pose.transformPosition(x, y, h, new Vector3f());
            bottom[j] = pose.transformPosition(x, y, -h, new Vector3f());
        }
        for (int i = 1; i < 7; i++) {
            vertex(out, top[0], u[0], v[0], material, seed, group);
            vertex(out, top[i], u[i], v[i], material, seed, group);
            vertex(out, top[i+1], u[i+1], v[i+1], material, seed, group);
            vertex(out, bottom[0], u[0], v[0], material, seed, group);
            vertex(out, bottom[i+1], u[i+1], v[i+1], material, seed, group);
            vertex(out, bottom[i], u[i], v[i], material, seed, group);
        }
        for (int i = 0; i < 8; i++) {
            int j = (i + 1) % 8;
            vertex(out, bottom[i], 0, -1, RIM, seed, group);
            vertex(out, bottom[j], 1, -1, RIM, seed, group);
            vertex(out, top[j], 1, 1, RIM, seed, group);
            vertex(out, bottom[i], 0, -1, RIM, seed, group);
            vertex(out, top[j], 1, 1, RIM, seed, group);
            vertex(out, top[i], 0, 1, RIM, seed, group);
        }
    }

    private static void vertex(MillenniumMesh.Sink out, Vector3f p, float u, float v, int material, int seed, int group) {
        out.put(p.x, p.y, p.z, u, v, 8, material, seed, group, 0);
    }
}
