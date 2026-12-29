package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.machine.OrbitMeshState;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterMeshUpload;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.Locale;
import java.util.function.Consumer;

import static com.dishanhai.gt_shanhai.client.renderer.preview.StellarShaderInput.*;
import static org.lwjgl.opengl.GL32C.*;

/** The optical study and literal block inspections share the same HDR viewport. HUD seals stay independent. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class HelioliftArt implements AutoCloseable {
    private static ShaderInstance chart, model, sky, treeSky;
    private static int resourceGeneration;
    static final HelioliftObservatory.Resources RESOURCES = file -> Minecraft.getInstance().getResourceManager()
            .open(ResourceLocation.fromNamespaceAndPath(GTDishanhaiMod.MOD_ID, "shaders/heliolift/" + file));
    private final int[] bounds = new int[4];
    private int generation = -1;
    private boolean failed;
    private HelioliftObservatory observatory;
    private VertexBuffer hull;
    private HelioliftLayout displayed;
    private final HelioliftProjection projection = new HelioliftProjection();

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) {
        resourceGeneration++;
        chart = model = sky = treeSky = null;
        HelioliftGlyphs.register(event);
        HelioliftInstrument.register(event);
        HelioliftOrthography.register(event);
        HelioliftTraceStrip.register(event);
        HelioliftLeader.register(event);
        register(event, "heliolift_chart", DefaultVertexFormat.POSITION_TEX, value -> {
            if (acceptsDraw(value) && VEC4.required(value, "Scene", "ColorModulator")
                    && VEC3.required(value, "Tint")) {
                chart = value;
            } else GTDishanhaiMod.LOGGER.warn("Heliolift chart has an incompatible program");
        });
        register(event, "heliolift_model", DefaultVertexFormat.POSITION_COLOR_TEX, value -> {
            if (acceptsDraw(value) && MAT4.required(value, "Orbit") && VEC4.required(value, "Reading")
                    && VEC3.required(value, "Tint") && FLOAT.required(value, "Radius", "Contrast", "SurveyLayer")) {
                model = value;
            } else GTDishanhaiMod.LOGGER.warn("Heliolift block shader incompatible. Keeping the survey readings.");
        });
        register(event, "heliolift_sky", DefaultVertexFormat.POSITION_TEX, HelioliftArt::acceptSky);
        register(event, "heliolift_tree_sky", DefaultVertexFormat.POSITION_TEX, value -> {
            if (acceptsDraw(value) && VEC4.required(value, "Scene")) treeSky = value;
            else GTDishanhaiMod.LOGGER.warn("Heliolift tree sky incompatible. Using the still sky.");
        });
    }

    // Resource packs can replace the JSON and GLSL independently. Check both once on reload:
    // a failed link can still produce a ShaderInstance, and a short buffer fails on the first draw.
    private static void acceptSky(ShaderInstance candidate) {
        if (acceptsDraw(candidate)
                && VEC4.required(candidate, "Scene", "View", "Weights", "Tones", "LiftWeights", "LiftTones")
                && FLOAT.required(candidate, "LimbTone")) {
            sky = candidate;
        } else {
            // GameRenderer owns the instance, including the vertex stage shared with the chart.
            GTDishanhaiMod.LOGGER.warn("Heliolift shader heliolift_sky has an incompatible program, using the chart");
        }
    }

    static void register(RegisterShadersEvent event, String name, VertexFormat format,
                         Consumer<ShaderInstance> loaded) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(GTDishanhaiMod.MOD_ID, name), format), loaded);
        } catch (IOException | RuntimeException e) {
            GTDishanhaiMod.LOGGER.warn("Heliolift shader {} unavailable, keeping instrument readouts", name, e);
        }
    }

    public static Component tier(Tier tier) {
        return Component.translatable("gt_shanhai.heliolift.ui.tier." + tier.name().toLowerCase(Locale.ROOT));
    }

    public static int accent(@Nullable Tier tier) {
        return switch (tier) {
            case STANDARD -> 0xffffbd71;
            case AB -> 0xff8bd9ff;
            case O -> 0xffc2b2ff;
            case null -> 0xffb9ccf6;
        };
    }

    private static void tint(ShaderInstance shader, @Nullable Tier tier) {
        int ink = accent(tier);
        shader.safeGetUniform("Tint").set((ink >> 16 & 255) / 255f, (ink >> 8 & 255) / 255f, (ink & 255) / 255f);
    }

    public static void badge(GuiGraphics g, int x, int y, int size, @Nullable Tier tier, boolean motion) {
        if (size <= 0) return;
        var preferences = UiPreferences.configured();
        float phase = motion && !preferences.reducedMotion() ? (Util.getMillis() % 12000L) * .0005235988f : 0;
        if (chart != null) {
            prepareChart(tier, phase, preferences.highContrast(), true, size);
            plot(g, chart, x, y, size, size, .5f * size, .5f * size, size);
        } else {
            int d = size / 4;
            g.renderOutline(x + d, y + d, size - d * 2, size - d * 2, accent(tier));
            g.hLine(x, x + size - 1, y + size / 2, accent(tier));
        }
    }

    private static void prepareChart(@Nullable Tier tier, float phase, boolean contrast, boolean badge, float side) {
        tint(chart, tier);
        chart.safeGetUniform("Scene").set(phase, badge ? 1f : 0f, contrast ? 1f : 0f, side);
    }

    private static void plot(GuiGraphics g, ShaderInstance program, int x, int y, int w, int h,
                             float cx, float cy, float side) {
        g.flush();
        try (var ignored = new OrbitMeshState()) {
            RenderSystem.setShader(() -> program);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            float u0 = -2 * cx / side, v0 = -2 * cy / side;
            float u1 = 2 * (w - cx) / side, v1 = 2 * (h - cy) / side;
            var m = g.pose().last().pose();
            var b = Tesselator.getInstance().getBuilder();
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            b.vertex(m, x, y, 0).uv(u0, v0).endVertex();
            b.vertex(m, x, y + h, 0).uv(u0, v1).endVertex();
            b.vertex(m, x + w, y + h, 0).uv(u1, v1).endVertex();
            b.vertex(m, x + w, y, 0).uv(u1, v0).endVertex();
            BufferUploader.drawWithShader(b.end());
        } finally {
            // OrbitMeshState restores the previous VAO. Invalidate the immediate uploader's cached one.
            BufferUploader.invalidate();
        }
    }

    /** Only one tier lives on the GPU. Light and selection data are uniforms, never rebuilt per frame. */
    private void show(HelioliftLayout layout) {
        if (displayed == layout) return;
        releaseHull();
        hull = StarLifterMeshUpload.upload(DefaultVertexFormat.POSITION_COLOR_TEX, b -> HelioliftMesh.emit(layout, b));
        displayed = layout;
    }

    static boolean hasSky() {
        return sky != null;
    }

    static boolean drawTreeSky(GuiGraphics g, HelioliftDesk desk, int cx, int cy, boolean engineering,
                               int group, float completed, float phase) {
        if (treeSky == null) return false;
        treeSky.safeGetUniform("Scene").set(phase, engineering ? 1f : 0f, completed, (float) group);
        plot(g, treeSky, 0, 0, desk.getWidth(), desk.getHeight(), cx, cy, desk.getHeight());
        return true;
    }

    /** Colour-only capture for the shared workbench optics. Zoom never resizes the sky. */
    void drawSky(GuiGraphics g, HelioliftDesk desk, Tier tier, boolean contrast, HelioliftSkyMotion background) {
        int cx = desk.getCx(), cy = desk.getCy();
        float dial = desk.getSkyDiameter();
        if (sky != null) {
            float k = 2f / dial;
            sky.safeGetUniform("View").set(cx * k, cy * k,
                    (desk.getWidth() - cx) * k, (desk.getHeight() - cy) * k);
            sky.safeGetUniform("Scene").set(background.getPhase(), (float) background.getTarget(),
                    contrast ? 1f : 0f, background.getReference());
            float[] weights = background.getWeights(), tones = background.getTones();
            sky.safeGetUniform("Weights").set(weights[0], weights[1], weights[2], weights[3]);
            sky.safeGetUniform("Tones").set(tones[0], tones[1], tones[2], tones[3]);
            sky.safeGetUniform("LimbTone").set(tones[4]);
            sky.safeGetUniform("LiftWeights").set(weights[5], weights[6], weights[7], weights[8]);
            sky.safeGetUniform("LiftTones").set(tones[5], tones[6], tones[7], tones[8]);
            plot(g, sky, 0, 0, desk.getWidth(), desk.getHeight(), cx, cy, dial);
        } else if (chart != null) {
            prepareChart(tier, background.getPhase(), contrast, false, dial);
            plot(g, chart, 0, 0, desk.getWidth(), desk.getHeight(), cx, cy, dial);
        } else {
            g.fill(0, 0, desk.getWidth(), desk.getHeight(), 0xff0b0c1c);
        }
    }

    private boolean available() {
        if (generation != resourceGeneration) {
            close();
            generation = resourceGeneration;
            failed = false;
        }
        if (failed) return false;
        if (observatory == null) observatory = new HelioliftObservatory();
        return true;
    }

    private void unavailable(Exception failure) {
        failed = true;
        close();
        GTDishanhaiMod.LOGGER.warn("Heliolift HDR view unavailable until resource reload. Keeping readings.", failure);
    }

    int hover(HelioliftDesk desk, HelioliftCamera camera, int count, int mask, int x, int y) {
        if (observatory == null || generation != resourceGeneration) return -1;
        var viewport = desk.modelViewport();
        return viewport == null ? -1 : observatory.hover(viewport, camera, count, mask, x, y);
    }

    /** Draw after the glass. Use framebuffer pixels even when the logical GUI scale is fractional. */
    @Nullable
    HelioliftProjection drawModel(GuiGraphics g, HelioliftDesk desk, HelioliftLayout layout, HelioliftCamera camera,
                                  ReferenceStar star, float seconds, float phase, boolean contrast, int channels,
                                  int focus, boolean blocks, @Nullable String material, float scanLayer) {
        var viewport = desk.modelViewport();
        if (viewport == null || !available() || (blocks && model == null)) return null;
        g.flush();
        g.enableScissor(viewport.getViewportX(), viewport.getHead(), viewport.getSplit(), viewport.getDock());
        try {
            glGetIntegerv(GL_SCISSOR_BOX, bounds);
            if (bounds[2] < 1 || bounds[3] < 1) return null;
            int count = layout.beams().size();
            var frame = new HelioliftObservatory.Frame(HelioliftLens.View.OVERVIEW,
                    HelioliftLens.Spectrum.valueOf(star.name()), seconds, true, contrast,
                    HelioliftProjection.lights(count, channels), HelioliftProjection.outlet(count, focus),
                    scanLayer == -128 ? -128 : scanLayer * 3.6f / layout.tier().height());
            if (blocks) {
                projection.update(viewport, camera, HelioliftMesh.width(layout));
                drawBlueprint(viewport, layout, camera, frame, phase, channels, focus, material, scanLayer);
            } else {
                var lens = observatory.draw(RESOURCES, bounds[0], bounds[1], bounds[2], bounds[3], camera, frame);
                projection.observe(viewport, lens);
            }
            return projection;
        } catch (IOException | RuntimeException error) {
            unavailable(error);
            return null;
        } finally {
            g.disableScissor();
        }
    }

    /** A clean, independent reference camera. It has no production overlays and no claims about the site. */
    boolean preview(GuiGraphics g, HelioliftCamera camera, HelioliftLens.View view,
                    ReferenceStar star, float seconds, boolean contrast) {
        if (!available()) return false;
        g.flush();
        glGetIntegerv(GL_VIEWPORT, bounds);
        if (bounds[2] < 1 || bounds[3] < 1) return false;
        try {
            var frame = new HelioliftObservatory.Frame(view, HelioliftLens.Spectrum.valueOf(star.name()),
                    seconds, false, contrast, 255, -1, -128);
            observatory.draw(RESOURCES, bounds[0], bounds[1], bounds[2], bounds[3], camera, frame);
            return true;
        } catch (IOException | RuntimeException error) {
            unavailable(error);
            return false;
        }
    }

    private static final String[] BLOCK_UNIFORMS = {"ModelViewMat", "ProjMat", "Tint", "SurveyLayer",
            "Orbit", "Reading", "Radius", "Contrast"};

    /** Retain all exposed construction faces for exact material or block locations. No inferred positions. */
    private void drawBlueprint(HelioliftDesk desk, HelioliftLayout layout, HelioliftCamera camera,
                               HelioliftObservatory.Frame frame, float phase, int channels, int focus,
                               @Nullable String material, float scanLayer) throws IOException {
        try (var ignored = new OrbitMeshState()) {
            show(layout);
            var color = model.safeGetUniform("Tint");
            switch (layout.tier()) {
                case STANDARD -> color.set(1f, .69f, .34f);
                case AB -> color.set(.98f, .94f, .86f);
                case O -> color.set(.86f, .76f, .96f);
            }
            model.safeGetUniform("ModelViewMat").set(projection.transform(new Matrix4f()));
            model.safeGetUniform("ProjMat").set(new Matrix4f().setOrtho(desk.getViewportX(), desk.getSplit(),
                    desk.getDock(), desk.getHead(), -500, 500));
            model.safeGetUniform("SurveyLayer").set(scanLayer);
            model.safeGetUniform("Orbit").set(projection.rotation());
            int selected = material == null ? -1 : HelioliftMesh.id(material);
            model.safeGetUniform("Reading").set(phase, (float) channels, (float) focus, (float) selected);
            model.safeGetUniform("Radius").set(HelioliftMesh.width(layout) * .5f);
            model.safeGetUniform("Contrast").set(0f); // High contrast is applied once at the HDR composite.
            var blocks = new HelioliftObservatory.BlockView(layout, selected, phase, desk.getViewportX(),
                    desk.getHead(), desk.getSplit(), desk.getDock(), desk.getDiameter());
            hull.bind();
            try {
                observatory.draw(RESOURCES, bounds[0], bounds[1], bounds[2], bounds[3], camera, frame, blocks, () -> {
                    glUseProgram(model.getId());
                    for (String name : BLOCK_UNIFORMS) model.getUniform(name).upload();
                    hull.draw();
                });
            } finally {
                VertexBuffer.unbind();
            }
        } finally {
            BufferUploader.invalidate();
        }
    }

    private void releaseHull() {
        if (hull != null) hull.close();
        hull = null;
        displayed = null;
    }

    @Override public void close() {
        releaseHull();
        if (observatory != null) observatory.close();
        observatory = null;
    }
}
