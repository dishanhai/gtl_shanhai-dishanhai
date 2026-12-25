package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumFlares;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.lwjgl.opengl.GL11;

/** World-only light geometry. Position is a direction or an unrotated socket; UV is the strip parameter. */
public final class MillenniumFlux {
    static final int ARCH = 9, FEED = 10, LENS = 11, TRACK = 12, HARVEST = 16;
    static final int CHART_STAR = 29, CHART_ARC = 30;
    private static final MillenniumFlares FLARES = new MillenniumFlares();

    private MillenniumFlux() {}

    /** Twelve stations, starting at the controller. Each third of the circle has its own source. */
    static void emitChart(MillenniumMesh.Sink out) {
        for (int index = 0; index < 3; index++) {
            for (int i = 0; i < 64; i++) {
                chartVertex(out, index, i, -1);
                chartVertex(out, index, i + 1, -1);
                chartVertex(out, index, i + 1, 1);
                chartVertex(out, index, i, 1);
            }
            var point = chartPoint(index, 32);
            vertex(out, point, -1, -1, 7, CHART_STAR, index, 255);
            vertex(out, point,  1, -1, 7, CHART_STAR, index, 255);
            vertex(out, point,  1,  1, 7, CHART_STAR, index, 255);
            vertex(out, point, -1,  1, 7, CHART_STAR, index, 255);
        }
    }

    private static void chartVertex(MillenniumMesh.Sink out, int index, int step, int side) {
        vertex(out, chartPoint(index, step), step / 64f, side, 7, CHART_ARC, index, 255);
    }

    private static Vector3f chartPoint(int index, int step) {
        double a = Math.TAU * ((index * 64 + step) % 192) / 192.;
        return new Vector3f((float) Math.cos(a), 5.5f, (float) -Math.sin(a));
    }

    /** The three parallels and two inclined guides are light only, inside the 24-block cage. */
    static void emitBands(MillenniumMesh.Sink out) {
        for (int i = 0; i < 5; i++) {
            // Original guide radii and offsets were drawn around a 75-unit model of the 12-block core.
            float radius = (i == 0 ? 103 : i < 3 ? 94 : i == 3 ? 121 : 131) * MillenniumGeometry.CORE_RADIUS / 75f;
            float height = (i == 1 ? 33 : i == 2 ? -33 : 0) * MillenniumGeometry.CORE_RADIUS / 75f;
            ribbon(out, new Vector3f(radius, height, 0), 28, i, 192);
        }
    }

    /** Keep the eight capture paths in the same frame as their actual orbiting receivers. */
    public static void emitHarvest(MillenniumMesh.Sink out) {
        for (int i = 0; i < MillenniumSwarm.LEADS; i++) {
            ribbon(out, MillenniumSwarm.leadCenter(i), HARVEST, MillenniumSwarm.leadSeed(i), 20);
        }
    }

    /** Called once per shader reload, in the same additive QUADS batch as the star's halo. */
    public static void emit(MillenniumMesh.Sink out) {
        // Evenly spaced magnetic regions. The two roots of each loop sit below the photosphere.
        for (int i = 0; i < MillenniumFlares.LOOPS; i++) {
            ribbon(out, MillenniumFlares.axis(i), ARCH, MillenniumFlares.seed(i), MillenniumFlares.SEGMENTS);
        }
        emitReceivers(out, true);
        // End both guides at the fixed clamps. Keep the controller approach clear.
        var rail = MillenniumRing.ROTOR.stream().filter(p -> p.part() == MillenniumRing.Part.RAIL)
                .findFirst().orElseThrow();
        float radius = rail.center().length();
        for (int side : new int[]{-1, 1}) {
            var anchor = new Vector3f(radius, side * (rail.height() * .5f + .27f), 0);
            ribbon(out, anchor, TRACK, 0, 240);
        }
    }

    static void emitReceivers(MillenniumMesh.Sink out, boolean feeds) {
        // Use real panel rear centres. The same layer matrices drive the mesh and its attachments.
        int index = 0;
        for (int layer = 0; layer < MillenniumGeometry.LAYERS.size(); layer++) {
            for (var plate : MillenniumGeometry.LAYERS.get(layer).panels()) {
                if (!plate.hub()) continue;
                var back = plate.center().fma(-plate.thickness(), plate.normal());
                int seed = index++ * 73 & 255;
                if (feeds && layer == 3) ribbon(out, back, FEED, seed, 40);
                // Alpha is available for the real face separation, in hundredths of a block.
                int depth = Math.round(plate.thickness() * 100);
                vertex(out, back, -1, -1, layer, LENS, seed, depth);
                vertex(out, back,  1, -1, layer, LENS, seed, depth);
                vertex(out, back,  1,  1, layer, LENS, seed, depth);
                vertex(out, back, -1,  1, layer, LENS, seed, depth);
            }
        }
    }

    /** Grades I–III. Keep the actual contact envelope visible even with the fallback shader or reduced motion. */
    static void drawFlares(Matrix4f pose, Matrix4f projection, double tick, boolean reduced) {
        var shader = GameRenderer.getPositionColorShader();
        if (shader == null) return;
        var builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        try {
            FLARES.sample(tick);
            emitFlares(FLARES, (x, y, z, argb) -> builder.vertex(x, y, z).color(argb).endVertex(),
                    pose, reduced ? 0 : tick);
            // Ribbon vertices are already in eye space, including the observation camera.
            shader.safeGetUniform("ModelViewMat").set(new Matrix4f());
            shader.safeGetUniform("ProjMat").set(projection);
            shader.safeGetUniform("ColorModulator").set(1f, 1f, 1f, 1f);
            shader.apply();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
            BufferUploader.draw(builder.end());
        } finally {
            if (builder.building()) {
                var unused = builder.endOrDiscardIfEmpty();
                if (unused != null) unused.release();
            }
            shader.clear();
            VertexBuffer.unbind();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableDepthTest();
        }
    }

    @FunctionalInterface
    interface FlareSink {
        void put(float x, float y, float z, int argb);
    }

    static void emitFlares(MillenniumFlares paths, FlareSink out, Matrix4f pose, double lightTick) {
        var a = new Section();
        var b = new Section();
        float scale = pose.getColumn(0, new Vector3f()).length();
        for (int loop = 0; loop < MillenniumFlares.LOOPS; loop++) {
            for (int i = 0; i <= MillenniumFlares.SEGMENTS; i++) {
                pose.transformPosition(paths.point(loop, i), b.center);
                paths.point(loop, Math.min(i + 1, MillenniumFlares.SEGMENTS))
                        .sub(paths.point(loop, Math.max(0, i - 1)), b.side);
                pose.transformDirection(b.side).cross(b.center);
                if (b.side.lengthSquared() < 1e-10f) b.side.set(1, 0, 0);
                if (i > 0 && b.side.dot(a.side) < 0) b.side.negate();
                b.side.normalize(scale * MillenniumFlares.RADIUS);
                double phase = loop * 2.4 + i * .59 - lightTick * .11;
                b.wave = .57f * (float) Math.sin(phase);
                if (i > 0) {
                    // The bright band between -1 and +1 has exactly the collision diameter.
                    for (int side = -1; side <= 1; side += 2) {
                        strip(out, a, b, side * 2.25f, side, 0x00ff283d, 0x48ff3628);
                        strip(out, a, b, side, 0, 0x48ff3628, 0xeaff992d);
                        int flash = side < 0 ? 0xb5ffdda8 : 0x99fff4cb;
                        a.put(out, side * a.wave - .085f, flash);
                        b.put(out, side * b.wave - .085f, flash);
                        b.put(out, side * b.wave + .085f, flash);
                        a.put(out, side * a.wave + .085f, flash);
                    }
                }
                var swap = a;
                a = b;
                b = swap;
            }
        }
    }

    private static void strip(FlareSink out, Section a, Section b, float outer, float inner, int dim, int hot) {
        a.put(out, outer, dim);
        b.put(out, outer, dim);
        b.put(out, inner, hot);
        a.put(out, inner, hot);
    }

    private static final class Section {
        private final Vector3f center = new Vector3f();
        private final Vector3f side = new Vector3f();
        private float wave;

        private void put(FlareSink out, float x, int argb) {
            out.put(center.x + side.x * x, center.y + side.y * x, center.z + side.z * x, argb);
        }
    }

    private static void ribbon(MillenniumMesh.Sink out, Vector3fc anchor, int type, int seed, int segments) {
        for (int i = 0; i < segments; i++) {
            float a = (float) i / segments, b = (float) (i + 1) / segments;
            vertex(out, anchor, a, -1, 7, type, seed, 255);
            vertex(out, anchor, b, -1, 7, type, seed, 255);
            vertex(out, anchor, b,  1, 7, type, seed, 255);
            vertex(out, anchor, a,  1, 7, type, seed, 255);
        }
    }

    private static void vertex(MillenniumMesh.Sink out, Vector3fc anchor, float u, float v,
                               int layer, int type, int seed, int depth) {
        out.put(anchor.x(), anchor.y(), anchor.z(), u, v, layer, type, seed, depth, 0);
    }
}
