package com.dishanhai.gt_shanhai.client.gui.starlifter;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterItemSpecifications;
import com.dishanhai.sh_better_ui.client.gui.display.BuiltInSvgIcons;
import com.github.weisj.jsvg.parser.LoaderContext;
import com.github.weisj.jsvg.parser.SVGLoader;
import com.github.weisj.jsvg.parser.resources.ResourcePolicy;
import com.github.weisj.jsvg.view.ViewBox;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.PreparableReloadListener.PreparationBarrier;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;

import static com.dishanhai.gt_shanhai.client.gui.starlifter.StarLifterDossier.*;

final class StarLifterDossierArt extends SimplePreparableReloadListener<StarLifterDossierArt.Prepared> {
    private static final ResourceLocation SOURCE = new ResourceLocation("gt_shanhai", "textures/gui/star_lifter/dossier.svg");
    private static final ResourceLocation ATLAS = new ResourceLocation("gt_shanhai", "star_lifter/dossier_atlas");
    private static final ResourceLocation COMPONENTS = new ResourceLocation("gt_shanhai", "textures/gui/star_lifter/components.svg");
    private static final int SIDE = 1536;
    private static final int CELL = SIDE / 4;
    private static final int CONTROL_TEXELS = 64;
    private static final int CONTROL_BOTTOM = SIDE + CONTROL_TEXELS;
    private static final int ATLAS_HEIGHT = CONTROL_BOTTOM + 3 * CELL;
    private static final int COMPONENT_TILE = 20;
    private static final double TAU = 2 * Math.PI;
    private static final float CAMERA_COS = .819152f, CAMERA_SIN = .573576f;
    private static final OrbitSamples LOW = new OrbitSamples(24), STANDARD = new OrbitSamples(32),
            FULL = new OrbitSamples(48);
    private final Quaternionf rotation = new Quaternionf();
    private final Vector3f uAxis = new Vector3f(), vAxis = new Vector3f();
    private final float[][] orbits = new float[StarLifterGeometry.RINGS.size()][6];
    private boolean ready;
    private final AtomicInteger outstanding = new AtomicInteger();
    private BufferBuilder batch;
    private Matrix4f matrix;
    private int vertices;
    StarLifterItemSpecifications reference;
    record Prepared(NativeImage image, StarLifterItemSpecifications reference) {}

    private record OrbitSamples(float[] cos, float[] sin, float[] midCos, float[] midSin) {
        OrbitSamples(int segments) {
            this(new float[segments + 1], new float[segments + 1], new float[segments], new float[segments]);
            for (int j = 0; j <= segments; j++) {
                double angle = TAU * j / segments;
                cos[j] = (float) Math.cos(angle);
                sin[j] = (float) Math.sin(angle);
                if (j == segments) break;
                double midpoint = TAU * (j + .5) / segments;
                midCos[j] = (float) Math.cos(midpoint);
                midSin[j] = (float) Math.sin(midpoint);
            }
        }
    }

    boolean ready() {
        return ready;
    }

    boolean waiting() { return !ready && outstanding.get() > 0; }

    CompletableFuture<Void> trackedReload(PreparationBarrier barrier, ResourceManager resources, ProfilerFiller prepare,
                                          ProfilerFiller apply, Executor prepareExecutor, Executor applyExecutor) {
        outstanding.incrementAndGet();
        return reload(barrier, resources, prepare, apply, prepareExecutor, applyExecutor)
                .whenComplete((done, error) -> outstanding.decrementAndGet());
    }

    @Override
    protected Prepared prepare(ResourceManager resources, ProfilerFiller profiler) {
        StarLifterItemSpecifications data = null;
        try {
            data = StarLifterItemSpecifications.load();
        } catch (IOException | RuntimeException failure) {
            GTDishanhaiMod.LOGGER.warn("Failed to load the Star Lifter tooltip engineering reference", failure);
        }
        try (var stream = resources.open(SOURCE); var components = resources.open(COMPONENTS)) {
            var image = rasterize(stream);
            var parts = new BufferedImage(SIDE, 3 * CELL, BufferedImage.TYPE_INT_ARGB);
            paintSvg(components, parts, SIDE, parts.getHeight());
            var pixels = new NativeImage(SIDE, ATLAS_HEIGHT, false);
            copy(image, pixels, 0);
            copy(parts, pixels, CONTROL_BOTTOM);
            for (int i = 0; i < 12; i++) {
                int alpha = Math.round(255 * (1 - Math.abs(i - 5.5f) / 5.5f));
                pixels.setPixelRGBA(SIDE - 4, SIDE + i, alpha << 24 | 0xffffff);
                pixels.setPixelRGBA(SIDE - 3, SIDE + i, alpha << 24 | 0xffffff);
            }
            pixels.setPixelRGBA(SIDE - 2, SIDE, 0xffffffff);
            return new Prepared(pixels, data);
        } catch (IOException | RuntimeException failure) {
            GTDishanhaiMod.LOGGER.warn("Failed to load the Star Lifter tooltip SVG", failure);
            return new Prepared(null, data);
        }
    }

    private static void copy(BufferedImage source, NativeImage target, int top) {
        int[] colors = ((DataBufferInt) source.getRaster().getDataBuffer()).getData();
        for (int y = 0; y < source.getHeight(); y++) {
            for (int x = 0; x < SIDE; x++) {
                int c = colors[y * SIDE + x];
                target.setPixelRGBA(x, top + y, c & 0xff00ff00 | (c & 255) << 16 | c >>> 16 & 255);
            }
        }
    }

    private static void paintSvg(InputStream stream, BufferedImage image, int width, int height) throws IOException {
        var context = LoaderContext.builder().externalResourcePolicy(ResourcePolicy.DENY_ALL).build();
        var svg = new SVGLoader().load(stream, null, context);
        if (svg == null) throw new IOException("Invalid Star Lifter SVG");
        var graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            svg.render(null, graphics, new ViewBox(0, 0, width, height));
        } finally {
            graphics.dispose();
        }
    }

    static BufferedImage rasterize(InputStream stream) throws IOException {
        var image = new BufferedImage(SIDE, CONTROL_BOTTOM, BufferedImage.TYPE_INT_ARGB);
        paintSvg(stream, image, SIDE, SIDE);
        var graphics = image.createGraphics();
        try {
            for (int i = 0; i < CONTROL_SVGS.size(); i++) {
                String icon = CONTROL_SVGS.get(i);
                // Older SH-Better-UI builds ship a general mouse SVG instead of the wheel glyph.
                if (icon.equals("mouse_wheel") && !BuiltInSvgIcons.hasSource(icon)) icon = "mouse";
                var control = BuiltInSvgIcons.render(icon, CONTROL_TEXELS);
                graphics.drawImage(control, i * CONTROL_TEXELS, SIDE, null);
            }
        } finally {
            graphics.dispose();
        }
        return image;
    }

    @Override
    protected void apply(Prepared prepared, ResourceManager resources, ProfilerFiller profiler) {
        reference = prepared.reference();
        var image = prepared.image();
        var textures = Minecraft.getInstance().getTextureManager();
        if (ready) textures.release(ATLAS);
        ready = image != null;
        if (ready) {
            var texture = new DynamicTexture(image);
            texture.setFilter(true, false);
            textures.register(ATLAS, texture);
        }
    }

    void begin(GuiGraphics gui) {
        matrix = gui.pose().last().pose();
        batch = Tesselator.getInstance().getBuilder();
        batch.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
        vertices = 0;
    }

    int end() {
        var shader = RenderSystem.getShader();
        int texture = RenderSystem.getShaderTexture(0);
        RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
        RenderSystem.setShaderTexture(0, ATLAS);
        try {
            var built = batch.endOrDiscardIfEmpty();
            if (built != null) BufferUploader.drawWithShader(built);
        } finally {
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.setShader(() -> shader);
            batch = null;
            matrix = null;
        }
        return vertices;
    }

    void frame(float width, float height, float alpha, double time, int quality,
               float build, int accent, boolean controller) {
        float right = width - 2, bottom = height - 2;
        float corner = controller ? 17 : 13;
        float edge = smooth((build - .15f) / .55f);
        float horizontal = Math.max(0, right - 2 * corner), vertical = Math.max(0, bottom - 2 * corner);
        float h = horizontal * edge * .5f, v = vertical * edge * .5f;
        for (int i = 0; i < 2; i++) {
            float offset = 2 + i * 2.5f;
            int color = i == 0 ? VIOLET : accent;
            float intensity = alpha * (i == 0 ? .65f : .36f);
            line(corner, offset, corner + h, offset, .85f, color, intensity);
            line(right - corner, offset, right - corner - h, offset, .85f, color, intensity);
            line(corner, bottom - offset + 2, corner + h, bottom - offset + 2, .85f, color, intensity);
            line(right - corner, bottom - offset + 2, right - corner - h, bottom - offset + 2, .85f, color, intensity);
            line(offset, corner, offset, corner + v, .85f, color, intensity);
            line(offset, bottom - corner, offset, bottom - corner - v, .85f, color, intensity);
            line(right - offset + 2, corner, right - offset + 2, corner + v, .85f, color, intensity);
            line(right - offset + 2, bottom - corner, right - offset + 2, bottom - corner - v, .85f, color, intensity);
        }
        float appear = smooth(build * 3);
        sprite(CORNER, 1, 1, corner, corner, accent, alpha * appear);
        sprite(CORNER, width - 1, 1, -corner, corner, VIOLET, alpha * smooth((build - .09f) * 3));
        sprite(CORNER, 1, height - 1, corner, -corner, VIOLET, alpha * smooth((build - .16f) * 3));
        sprite(CORNER, width - 1, height - 1, -corner, -corner, accent, alpha * smooth((build - .24f) * 3));
        for (int i = 0; i < (controller ? 9 : 5); i++) {
            float x = width / 2 + (i - (controller ? 4 : 2)) * 3;
            rect(x, 6, x + 1, i % 4 == 0 ? 9 : 8, accent, alpha * edge * .55f);
        }
        if (quality > 0) {
            float progress = build < 1 ? build : (float) fract(time / 8.2);
            float dim = alpha * (quality > 1 ? .75f : .48f);
            edgePulse(right, bottom, progress, accent, dim);
        }
    }

    private void edgePulse(float right, float bottom, float progress, int color, float alpha) {
        float width = right - 8, height = bottom - 8;
        float position = progress * 2 * (width + height);
        float x, y;
        if (position < width) {
            x = 4 + position;
            y = 2;
        } else if ((position -= width) < height) {
            x = right;
            y = 4 + position;
        } else if ((position -= height) < width) {
            x = right - 4 - position;
            y = bottom;
        } else {
            x = 2;
            y = bottom - 4 - (position - width);
        }
        dot(x, y, 9, color, alpha);
        rect(x - .55f, y - .55f, x + .55f, y + .55f, color, alpha);
    }

    void preview(StarLifterTooltipProfile profile, float x, float y, float progress,
                 double time, int quality, float alpha, int mode, int page) {
        int color = profile.accent;
        float reveal = smooth(progress);
        float radius = 27;
        if (profile == StarLifterTooltipProfile.CONTROLLER) {
            star(x, y, time, quality, alpha, progress);
        } else {
            float cycle = (float) fract(time / profile.period);
            float pulse = .5f - .5f * (float) Math.cos(cycle * TAU);
            float size = 60;
            float split = (1 - reveal) * 5;
            int tile = COMPONENT_TILE + profile.symbol - 'B';
            sprite(tile, x - size / 2, y - size / 2, size, size, color, alpha * (.22f + .69f * reveal));
            switch (profile.motion) {
                case ASSEMBLE -> {
                    line(x - 18, y + split + 17, x + 19, y + split + 17, 1, color, alpha * (.30f + pulse * .28f));
                    line(x - 12, y - split - 17, x + 13, y - split - 17, 1, color, alpha * .48f);
                }
                case FIELD -> {
                    float d = (1 - reveal) * 6 + pulse * 3;
                    sprite(CORNER, x - 22 - d, y - 18 - d, 12, 12, color, alpha * .55f);
                    sprite(CORNER, x + 22 + d, y + 18 + d, -12, -12, color, alpha * .55f);
                }
                case CONVERGE -> {
                    float d = (1 - (progress < 1 ? reveal : pulse)) * 16 + 2;
                    node(x - d, y, color, alpha * .6f);
                    node(x + d, y, color, alpha * .6f);
                }
                case ROUTE -> {
                    float d = (progress < 1 ? reveal : cycle) * 2 - 1;
                    float routeY = profile == StarLifterTooltipProfile.CONDUIT ? y - d * 8 + 3 : y - 5;
                    node(x + d * 22, routeY, color, alpha * .85f);
                    if (profile == StarLifterTooltipProfile.INTERFACE) node(x - d * 22, y + 5, color, alpha * .75f);
                }
                case SIGNAL -> {
                    for (int i = 0; i < 3; i++) {
                        float glow = .44f + .56f * (float) Math.cos((cycle + i / 3f) * TAU);
                        node(x - 13 + 13 * i, y + (i == 1 ? 0 : 7), color, alpha * reveal * glow);
                    }
                }
                default -> { }
            }
        }
        if (mode != OVERVIEW) {
            float inset = mode == ENGINEERING ? 0 : 4;
            float left = x - radius - 2 + inset, right = x + radius + 2 - inset;
            line(left, y + 24, right, y + 24, 1, color, alpha * .42f);
            for (int i = 0; i < 7; i++) {
                float tick = left + (right - left) * i / 6;
                line(tick, y + 24, tick, y + (i == Math.floorMod(page, 7) ? 19 : 22),
                        1, color, alpha * .58f);
            }
            if (quality >= 2) {
                float scan = y - 21 + (float) fract(time / 8.9) * 42;
                line(left, scan, right, scan, 1, color, alpha * .16f);
            }
        }
    }

    private void star(float x, float y, double time, int quality, float alpha, float progress) {
        for (int i = 0; i < orbits.length; i++) {
            var ring = StarLifterGeometry.RINGS.get(i);
            ring.orientation(86 + time * 20, rotation);
            uAxis.set(1, 0, 0).rotate(rotation);
            vAxis.set(0, 0, 1).rotate(rotation);
            var basis = orbits[i];
            project(uAxis, basis, 0);
            project(vAxis, basis, 3);
        }
        rings(x, y, time, quality, alpha, progress, false);
        float core = smooth((progress + .15f) * 1.7f);
        float size = 36 + (quality == 0 ? 0 : 1.15f * (float) Math.sin(time * .84));
        double spin = time * TAU / 39;
        rotated(ART, x, y, size, size, (float) Math.cos(spin), (float) Math.sin(spin),
                0xffffff, alpha * core);
        rings(x, y, time, quality, alpha, progress, true);
    }

    private static void project(Vector3f axis, float[] basis, int offset) {
        basis[offset] = axis.x;
        basis[offset + 1] = -axis.y * CAMERA_COS + axis.z * CAMERA_SIN;
        basis[offset + 2] = axis.y * CAMERA_SIN + axis.z * CAMERA_COS;
    }

    private void rings(float x, float y, double time, int quality, float alpha, float progress, boolean front) {
        var samples = quality >= 3 ? FULL : quality == 2 ? STANDARD : LOW;
        int segments = samples.midCos.length;
        var rings = StarLifterGeometry.RINGS;
        for (int i = 0; i < rings.size(); i++) {
            var ring = rings.get(i);
            var basis = orbits[i];
            int color = i == StarLifterGeometry.OUTER_RING ? VIOLET : GOLD;
            float reveal = smooth((progress - .08f * i) / (.72f - .08f * i));
            int active = Math.round(reveal * segments);
            float radius = 20.9f * (float) ring.radius();
            for (int j = 0; j < active; j++) {
                if (front != (samples.midCos[j] * basis[2] + samples.midSin[j] * basis[5] >= 0)) continue;
                float ca = samples.cos[j], sa = samples.sin[j];
                float cb = samples.cos[j + 1], sb = samples.sin[j + 1];
                float ax = ca * basis[0] + sa * basis[3], ay = ca * basis[1] + sa * basis[4];
                float bx = cb * basis[0] + sb * basis[3], by = cb * basis[1] + sb * basis[4];
                line(x + radius * ax, y + radius * ay, x + radius * bx, y + radius * by,
                        1.28f, color, alpha * (front ? .92f : .53f));
                if (quality >= 2 && j % 4 != 3) {
                    float rail = radius + (float) ring.width() * 9;
                    line(x + rail * ax, y + rail * ay, x + rail * bx, y + rail * by,
                            .97f, color, alpha * (front ? .53f : .29f));
                }
            }
            if (reveal < .8f) continue;
            int count = quality >= 3 ? 3 : 1;
            for (int j = 0; j < count; j++) {
                double a = TAU * (j / 3.0 + i * .17 + time / (11 + i * 3.7));
                if (front != isFront(basis, a)) continue;
                float c = (float) Math.cos(a), s = (float) Math.sin(a);
                node(x + radius * (c * basis[0] + s * basis[3]), y + radius * (c * basis[1] + s * basis[4]),
                        color, alpha * (front ? .96f : .48f));
            }
        }
    }

    private static boolean isFront(float[] basis, double a) {
        return Math.cos(a) * basis[2] + Math.sin(a) * basis[5] >= 0;
    }

    private void node(float x, float y, int color, float alpha) {
        if (alpha <= .005f) return;
        dot(x, y, 5, color, alpha * .7f);
        rect(x - .65f, y - .65f, x + .65f, y + .65f, CORE, alpha);
    }

    void rect(float x, float y, float right, float bottom, int rgb, float alpha) {
        float u = (SIDE - 1.5f) / SIDE, v = (SIDE + .5f) / ATLAS_HEIGHT;
        int a = Math.round(255 * alpha);
        vertex(x, y, u, v, rgb, a);
        vertex(x, bottom, u, v, rgb, a);
        vertex(right, bottom, u, v, rgb, a);
        vertex(right, y, u, v, rgb, a);
        vertices += 4;
    }

    void line(float x, float y, float right, float bottom, float width, int rgb, float alpha) {
        if (alpha < .008f) return;
        float dx = right - x, dy = bottom - y;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        if (length < .04f) return;
        float w = width * .72f / length;
        float ox = -dy * w, oy = dx * w;
        float u = (SIDE - 3.5f) / SIDE, v = (SIDE + .5f) / ATLAS_HEIGHT, end = (SIDE + 11.5f) / ATLAS_HEIGHT;
        int a = Math.round(255 * alpha);
        vertex(x + ox, y + oy, u, end, rgb, a);
        vertex(right + ox, bottom + oy, u, end, rgb, a);
        vertex(right - ox, bottom - oy, u, v, rgb, a);
        vertex(x - ox, y - oy, u, v, rgb, a);
        vertices += 4;
    }

    static float smooth(float progress) {
        float p = Math.min(1, Math.max(0, progress));
        return p * p * (3 - 2 * p);
    }

    void dot(float x, float y, float size, int rgb, float alpha) {
        sprite(GLOW, x - size * .5f, y - size * .5f, size, size, rgb, alpha);
    }

    void sprite(int tile, float x, float y, float w, float h, int rgb, float a) {
        rotated(tile, x + w * .5f, y + h * .5f, w, h, 1, 0, rgb, a);
    }

    private void rotated(int tile, float cx, float cy, float w, float h, float c, float s, int rgb, float a) {
        if (a <= .005f || w == 0 || h == 0) return;
        // Half-texel inset prevents neighboring SVG cells leaking through linear sampling.
        boolean component = tile >= COMPONENT_TILE;
        boolean control = tile >= CONTROL_TILE && !component;
        if (component) tile -= COMPONENT_TILE;
        int texels = control ? CONTROL_TEXELS : CELL;
        int atlasX = control ? (tile - CONTROL_TILE) * CONTROL_TEXELS : (tile % 4) * CELL;
        int atlasY = control ? SIDE : (tile / 4) * CELL + (component ? CONTROL_BOTTOM : 0);
        float u = (atlasX + .5f) / SIDE, v = (atlasY + .5f) / ATLAS_HEIGHT;
        float du = (texels - 1f) / SIDE, dv = (texels - 1f) / ATLAS_HEIGHT;
        float wx = w * .5f * c, wy = w * .5f * s, hx = -h * .5f * s, hy = h * .5f * c;
        int alpha = Math.round(a * 255);
        if (w * h >= 0) {
            vertex(cx - wx - hx, cy - wy - hy, u, v, rgb, alpha);
            vertex(cx - wx + hx, cy - wy + hy, u, v + dv, rgb, alpha);
            vertex(cx + wx + hx, cy + wy + hy, u + du, v + dv, rgb, alpha);
            vertex(cx + wx - hx, cy + wy - hy, u + du, v, rgb, alpha);
        } else {
            vertex(cx - wx - hx, cy - wy - hy, u, v, rgb, alpha);
            vertex(cx + wx - hx, cy + wy - hy, u + du, v, rgb, alpha);
            vertex(cx + wx + hx, cy + wy + hy, u + du, v + dv, rgb, alpha);
            vertex(cx - wx + hx, cy - wy + hy, u, v + dv, rgb, alpha);
        }
        vertices += 4;
    }

    private void vertex(float x, float y, float u, float v, int rgb, int alpha) {
        batch.vertex(matrix, x, y, 0).color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, alpha).uv(u, v).endVertex();
    }

    private static double fract(double x) { return x - Math.floor(x); }
}
