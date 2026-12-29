package com.dishanhai.gt_shanhai.client.renderer.starfall;

import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterMeshUpload;
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearLayout;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;

import static com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearPulse.*;

/** Solid photosphere and additive, depth-tested rays. No light blocks, particles or projectiles. */
final class StarfallSpearOptics implements AutoCloseable {
    static final double RADIUS = 5.9;
    private VertexBuffer star, glows;

    record Frame(float time, float charge, float beam, float flash, float transit,
                 int spectrum, float stored, float intensity, float advance, StarfallSpearFocus focus) {
        Tint tint() {
            return TINTS[spectrum];
        }

        float flux() {
            return stored * intensity;
        }

        float bank(int index) {
            return smooth(4 * stored - index) * intensity;
        }

        void uniforms(ShaderInstance shader) {
            shader.safeGetUniform("Pulse").set(time, charge, beam, flash);
            shader.safeGetUniform("Transit").set(transit);
            shader.safeGetUniform("FocusPose").set(focus.bigAngle(), focus.smallAngle(),
                    focus.bigOffset(), focus.smallOffset());
            var tint = tint();
            shader.safeGetUniform("StarFlux").set(tint.red, tint.green, tint.blue, flux());
            shader.safeGetUniform("Banks").set(bank(0), bank(1), bank(2), bank(3));
        }
    }

    static Frame frame(long tick, float partial, long start, boolean reduced) {
        return frame(tick, partial, start, reduced, 0, 0, 0, null);
    }

    // Art-directed transfer of the existing O-type emission. Only the blue excess
    // is remapped, leaving white-hot plasma, neutral highlights and dark hulls intact.
    record Tint(float red, float green, float blue) {}
    private static final Tint[] TINTS = {
            new Tint(0, 0, 0),             // O
            new Tint(.27f, .20f, 0),       // B
            new Tint(.65f, .36f, -.03f),   // A
            new Tint(.98f, .42f, -.27f),   // F
            new Tint(1, .31f, -.58f),      // G
            new Tint(1, .10f, -.83f),      // K
            new Tint(1, -.275f, -.925f)    // M
    };

    /** Interpolate the last received charge step without predicting unpaid work. */
    static final class Rotor {
        private double changedAt;
        private float from, to, interval;

        float sample(double now, float stored) {
            double elapsed = now - changedAt;
            if (interval == 0 || elapsed < 0 || stored < to) {
                changedAt = now;
                interval = 1;
                from = to = stored;
                return stored;
            }
            float current = elapsed >= interval ? to : from + (to - from) * (float) (elapsed / interval);
            if (stored != to) {
                from = current;
                to = stored;
                changedAt = now;
                // The longest job advances a percentage point in at most 46 ticks.
                interval = (float) Math.max(1, Math.min(46, elapsed));
            }
            return current;
        }
    }

    static Frame frame(long tick, float partial, long start, boolean reduced,
                       int spectrum, int permille, int targets, Rotor rotor) {
        // The six stellar orbits and the plasma loop together. The two lenses have their own clock.
        float time = reduced ? 0 : (Math.floorMod(tick, 4800) + partial) / 20f;
        boolean firing = start >= 0 && start <= tick && tick - start < DURATION_TICKS;
        float age = firing ? tick - start + partial : 0;
        float tail = smooth((DURATION_TICKS - age) / 12f);
        float intensity = reduced ? tail * .56f : tail;
        float charge = smooth(age / BEAM_TICK) * tail;
        float beam = smooth((age - BEAM_TICK) / (reduced ? 10f : 3f)) * tail;
        float flash = reduced ? 0 : smooth(age - GATE_TICK) * smooth(1 - (age - GATE_TICK) / 10f);
        float transit = reduced && firing ? 1 : Math.max(0, Math.min(1, (age - BEAM_TICK) / (GATE_TICK - BEAM_TICK)));
        float stored = targets > 0 && targets <= 5 ? Math.max(0, Math.min(1000, permille)) / 1000f : 0;
        float position = rotor == null ? stored : rotor.sample(tick + (double) partial, stored);
        // One extra revolution per paid cycle. World time continues to drive the
        // idle motors, so their phase agrees again at full charge and at reset.
        float advance = reduced || position == 1 ? 0 : (float) (2 * Math.PI) * position * position;
        return new Frame(time, reduced ? charge * .56f : charge, reduced ? beam * .74f : beam, flash, transit,
                spectrum >= 0 && spectrum < TINTS.length ? spectrum : 0, stored, intensity, advance,
                StarfallSpearFocus.sample(tick, partial, reduced));
    }

    private static float smooth(float x) {
        x = Math.max(0, Math.min(x, 1));
        return x * x * (3 - 2 * x);
    }

    void drawStar(Matrix4f pose, Matrix4f projection, ShaderInstance material) {
        if (star == null) star = StarLifterMeshUpload.upload(DefaultVertexFormat.POSITION_COLOR_TEX,
                StarfallSpearOptics::photosphere);
        draw(star, pose, projection, material);
    }

    void drawLight(Matrix4f pose, Matrix4f projection, ShaderInstance light) {
        if (glows == null) glows = StarLifterMeshUpload.upload(DefaultVertexFormat.POSITION_COLOR_TEX,
                StarfallSpearOptics::emit);
        draw(glows, pose, projection, light);
    }

    private static void draw(VertexBuffer buffer, Matrix4f pose, Matrix4f projection, ShaderInstance shader) {
        buffer.bind();
        try {
            buffer.drawWithShader(pose, projection, shader);
        } finally {
            VertexBuffer.unbind();
        }
    }

    private static void photosphere(BufferBuilder out) {
        for (int row = -24; row < 24; row++) for (int col = 0; col < 96; col++) {
            surface(out, row, col);
            surface(out, row + 1, col);
            surface(out, row + 1, col + 1);
            surface(out, row, col + 1);
        }
    }

    private static void surface(BufferBuilder out, int row, int col) {
        double latitude = row * Math.PI / 48, longitude = col * Math.PI / 48;
        double r = RADIUS * Math.cos(latitude);
        out.vertex(r * Math.cos(longitude), RADIUS * Math.sin(latitude), r * Math.sin(longitude))
                .color(11, 0, 0, 255).uv(0, 0).endVertex();
    }

    static void emit(BufferBuilder out) {
        // Camera-facing disks (0..3), axial ribbons (4..6), aperture planes (7..9).
        disk(out, 0, 0, 0, 0);
        disk(out, 1, StarfallSpearLayout.GATE, 0, 0);
        ray(out, 4, 0, 1, 0, 0, 3, StarfallSpearLayout.GATE);
        for (var axis : StarfallSpearLayout.AXES) {
            boolean main = axis.primary();
            double d = main ? 16.7 : 13.2;
            int bank = StarfallSpearMesh.obeliskBank(axis);
            disk(out, main ? 2 : 3, bank, axis.x() * d, axis.y() * d, axis.z() * d);
            ray(out, main ? 5 : 6, bank, axis.x(), axis.y(), axis.z(), main ? 14.6 : 12.0, main ? 18.2 : 14.1);
        }
        // Bind each caustic to the plane of its actual lens; it foreshortens in side views.
        disk(out, 7, StarfallSpearLayout.FOCUS, 0, 0);
        disk(out, 8, StarfallSpearLayout.SECONDARY, 0, 0);
        disk(out, 9, StarfallSpearLayout.GATE, 0, 0);
        // The thin exhaust continues past each taper. The soft part is deliberately
        // wider than the shaft, and depth testing hides its central section.
        for (var axis : StarfallSpearLayout.AXES) {
            boolean main = axis.primary();
            ray(out, main ? 10 : 11, StarfallSpearMesh.obeliskBank(axis), axis.x(), axis.y(), axis.z(),
                    main ? 15 : 12, main ? 42.8 : 28.3);
        }
        disk(out, 12, 0, 0, 0);
    }

    private static void disk(BufferBuilder out, int type, double x, double y, double z) {
        disk(out, type, 0, x, y, z);
    }

    private static void disk(BufferBuilder out, int type, int bank, double x, double y, double z) {
        out.vertex(x, y, z).color(type, 0, bank, 255).uv(-1, -1).endVertex();
        out.vertex(x, y, z).color(type, 0, bank, 255).uv( 1, -1).endVertex();
        out.vertex(x, y, z).color(type, 0, bank, 255).uv( 1,  1).endVertex();
        out.vertex(x, y, z).color(type, 0, bank, 255).uv(-1,  1).endVertex();
    }

    private static void ray(BufferBuilder out, int type, int bank, double x, double y, double z, double a, double b) {
        out.vertex(x * a, y * a, z * a).color(type, 0, bank, 255).uv(-1, 0).endVertex();
        out.vertex(x * a, y * a, z * a).color(type, 0, bank, 255).uv( 1, 0).endVertex();
        out.vertex(x * b, y * b, z * b).color(type, 0, bank, 255).uv( 1, 1).endVertex();
        out.vertex(x * b, y * b, z * b).color(type, 0, bank, 255).uv(-1, 1).endVertex();
    }

    @Override public void close() {
        if (star != null) star.close();
        if (glows != null) glows.close();
        star = glows = null;
    }
}
