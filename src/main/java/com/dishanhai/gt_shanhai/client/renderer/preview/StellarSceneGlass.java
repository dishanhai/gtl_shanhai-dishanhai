package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StellarSceneOption;
import com.dishanhai.sh_better_ui.client.gui.scaled.RoundedCorners;
import com.dishanhai.sh_better_ui.kernel.api.glass.GlassOptics;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

import java.io.IOException;

import static org.lwjgl.opengl.GL30C.*;
import static org.lwjgl.opengl.GL33C.GL_SAMPLER_BINDING;
import static org.lwjgl.opengl.GL33C.glBindSampler;

/** A workbench scene and two shared blur levels. Only the background callback can write to the scene. */
public final class StellarSceneGlass implements AutoCloseable {
    public enum Material {
        CLEAR(0x102333, .32f, 2.4f, 3, .34f, .58f, .08f),
        FROSTED(0x101e2e, .60f, 7, 6, .48f, .38f, .13f),
        DENSE(0x101b29, .77f, 12, 5, .40f, .24f, .19f),
        INVENTORY(0x101b29, .81f, 12, 6, .39f, .22f, .20f),
        CEREMONY(0x243343, .63f, 10, 6, .64f, .26f, .16f),
        MODAL(0x121e2d, .88f, 16, 8, .60f, .18f, .25f);

        final int tint;
        final float corner, shadow;
        final GlassOptics optics;

        Material(int tint, float opacity, float blur, float corner, float edge, float refraction, float shadow) {
            this.tint = tint;
            this.corner = corner;
            this.shadow = shadow;
            optics = new GlassOptics(1 - opacity, refraction, 0, opacity, edge, 1, blur);
        }
    }

    public record Geometry(int x, int y, int width, int height, float radius) {
        public Geometry {
            radius = RoundedCorners.fit(width, height, radius);
        }

        public boolean contains(double px, double py) {
            if (px < x || py < y || px >= x + width || py >= y + height) return false;
            double dx = px - Math.clamp(px, x + radius, x + width - radius);
            double dy = py - Math.clamp(py, y + radius, y + height - radius);
            return dx * dx + dy * dy <= radius * radius;
        }

        public void outline(GuiGraphics graphics, float offset, float stroke, int color) {
            float outset = offset + stroke;
            RoundedCorners.draw(graphics, x - outset, y - outset, width + 2 * outset, height + 2 * outset,
                    RoundedCorners.outsetRadius(width, height, radius, outset), stroke, color, 0);
        }

        public void border(GuiGraphics graphics, float stroke, int color) {
            RoundedCorners.draw(graphics, x, y, width, height, radius, stroke, color, 0);
        }
    }

    public static Geometry geometry(int x, int y, int width, int height, Material material) {
        return new Geometry(x, y, width, height, material.corner);
    }

    private static final Matrix4f IDENTITY = new Matrix4f();
    private static ShaderInstance shader;
    private ShaderInstance sceneShader;
    private final TextureTarget[] levels = new TextureTarget[2];
    private TextureTarget scene;
    private int outputWidth, outputHeight, blurWidth, blurHeight, spectrum, blur, tint;
    private long lastScene;
    private boolean refraction, nativeScene;
    private final int[] viewport = new int[4], scissor = new int[4];
    private float pointerX, pointerY, reflection;
    private long lastPointer;
    private boolean highContrast;

    /** Positions are normalized to the GUI while the strength follows the same frame clock as the controls. */
    public void appearance(float x, float y, boolean pointer, boolean highContrast, long now) {
        if (pointer) {
            pointerX = x;
            pointerY = 1 - y;
        }
        float blend = lastPointer == 0 ? 1 : (float) -Math.expm1(-Math.clamp(now - lastPointer, 0, 100) / 125d);
        reflection += ((pointer ? 1 : 0) - reflection) * blend;
        lastPointer = now;
        this.highContrast = highContrast;
    }

    static void register(RegisterShadersEvent event) {
        shader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "stellar_scene_glass"), DefaultVertexFormat.POSITION_TEX),
                    loaded -> shader = loaded);
        } catch (IOException exception) {
            GTDishanhaiMod.LOGGER.error("Could not load the stellar glass shader", exception);
        }
    }

    public void drawScene(GuiGraphics g, int width, int height, int pixelBudget, int blur, int tint, boolean refraction,
                          int spectrum, int tier, long now, int fps, boolean refresh, Runnable drawBackground) {
        drawScene(g, width, height, pixelBudget, blur, tint, refraction, spectrum, tier, now, fps, refresh, false,
                drawBackground);
    }

    public void drawScene(GuiGraphics g, int width, int height, int pixelBudget, int blur, int tint, boolean refraction,
                          int spectrum, int tier, long now, int fps, boolean refresh, boolean nativeScene,
                          Runnable drawBackground) {
        refresh |= (this.blur == 0) != (blur == 0) || this.nativeScene != nativeScene;
        this.blur = blur;
        this.nativeScene = nativeScene;
        this.tint = tint;
        this.refraction = refraction;
        this.spectrum = StarLifterEffects.spectralColor(spectrum, tier);
        if (shader == null) {
            drawBackground.run();
            return;
        }
        // Screens can also be rendered into an offscreen target at another scale.
        glGetIntegerv(GL_VIEWPORT, viewport);
        outputWidth = viewport[2];
        outputHeight = viewport[3];
        double scale = Math.min(1, Math.sqrt(pixelBudget / (double) (outputWidth * (long) outputHeight)));
        int rw = Math.max(1, (int) Math.round(outputWidth * scale));
        int rh = Math.max(1, (int) Math.round(outputHeight * scale));
        int sceneWidth = nativeScene ? outputWidth : rw;
        int sceneHeight = nativeScene ? outputHeight : rh;
        if (refresh || sceneShader != shader || scene == null || scene.width != sceneWidth || scene.height != sceneHeight
                || blur > 0 && (blurWidth != rw || blurHeight != rh)
                || fps == 0 || fps > 0 && now - lastScene >= 1000 / fps) {
            capture(g, sceneWidth, sceneHeight, rw, rh, drawBackground);
            sceneShader = shader;
            lastScene = now;
        }
        g.flush();
        try (var profile = StarLifterProfile.begin("StarLifterUI.ScenePresent", true); var state = new PaintState()) {
            shader.safeGetUniform("Mode").set(0);
            shader.safeGetUniform("OutputSize").set((float) outputWidth, (float) outputHeight);
            samplers(scene, scene, scene);
            quad(g.pose().last().pose(), 0, 0, width, height);
            StarLifterProfile.draw(profile, 1, 4, 0);
        }
    }

    private void capture(GuiGraphics g, int width, int height, int rw, int rh, Runnable drawBackground) {
        g.flush();
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING), draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        glGetIntegerv(GL_VIEWPORT, viewport);
        boolean clipped = glIsEnabled(GL_SCISSOR_TEST);
        if (clipped) glGetIntegerv(GL_SCISSOR_BOX, scissor);
        try {
            if (clipped) RenderSystem.disableScissor();
            scene = target(scene, width, height);
            scene.bindWrite(true);
            try (var profile = StarLifterProfile.begin("StarLifterUI.SceneColor", true)) {
                drawBackground.run();
                g.flush();
                StarLifterProfile.framebuffer(profile);
                StarLifterProfile.backgroundStorage(profile, bytes(scene));
            }
            if (blur > 0) {
                try (var profile = StarLifterProfile.begin("StarLifterUI.GlassBlur", true); var state = new PaintState()) {
                    TextureTarget input = scene;
                    for (int i = 0; i < levels.length; i++) {
                        int reduction = (nativeScene ? 1 : 2) + i;
                        levels[i] = target(levels[i], Math.max(1, rw >> reduction), Math.max(1, rh >> reduction));
                        levels[i].bindWrite(true);
                        samplers(input, input, input);
                        shader.safeGetUniform("Mode").set(1);
                        int originWidth = nativeScene ? width : rw, originHeight = nativeScene ? height : rh;
                        shader.safeGetUniform("Texel").set(1f / (i == 0 ? originWidth : input.width),
                                1f / (i == 0 ? originHeight : input.height));
                        quad(IDENTITY, 0, 0, 1, 1);
                        input = levels[i];
                        StarLifterProfile.framebuffer(profile);
                        StarLifterProfile.draw(profile, 1, 4, 0);
                    }
                    StarLifterProfile.backgroundStorage(profile, bytes(levels[0]) + bytes(levels[1]));
                }
                blurWidth = rw;
                blurHeight = rh;
            } else {
                releaseLevels();
            }
        } finally {
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
            RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            if (clipped) RenderSystem.enableScissor(scissor[0], scissor[1], scissor[2], scissor[3]);
        }
    }

    public void panel(GuiGraphics g, int x, int y, int w, int h, Material material, float emphasis) {
        panel(g, geometry(x, y, w, h, material), material, emphasis);
    }

    public void panel(GuiGraphics g, Geometry shape, Material material, float emphasis) {
        int w = shape.width(), h = shape.height();
        if (w <= 0 || h <= 0) return;
        if (shader == null || sceneShader != shader) {
            RoundedCorners.draw(g, shape.x(), shape.y(), w, h, shape.radius(), .6f,
                    0x407fa5be, Math.round(material.optics.scattering() * 255) << 24 | material.tint);
            return;
        }
        g.flush();
        try (var profile = StarLifterProfile.begin("StarLifterUI.GlassPanel", false); var state = new PaintState()) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            shader.safeGetUniform("Mode").set(2);
            shader.safeGetUniform("PanelSize").set((float) w, (float) h);
            shader.safeGetUniform("Corner").set(shape.radius());
            shader.safeGetUniform("Pointer").set(pointerX, pointerY, reflection, highContrast ? 1 : 0);
            float density = material == Material.INVENTORY ? StellarSceneOption.INVENTORY_DENSITY.current() : tint;
            // Preserve the sampled model contours beneath the full-screen terminal panels.
            float diffusion = material.optics.blurRadius() * blur / (nativeScene ? 250f : 100f);
            shader.safeGetUniform("Optics").set(material.optics.scattering() * density / 100f,
                    diffusion, material.optics.edgeHighlight(),
                    refraction ? material.optics.refraction() : 0);
            shader.safeGetUniform("Surface").set(emphasis, material.shadow, material == Material.CLEAR ? .77f : 1f);
            color("Tint", material.tint);
            color("Spectrum", material == Material.CEREMONY ? 0xd7b784 : spectrum);
            samplers(scene, levels[0] == null ? scene : levels[0], levels[1] == null ? scene : levels[1]);
            quad(g.pose().last().pose(), shape.x(), shape.y(), w, h);
            StarLifterProfile.draw(profile, 1, 4, 0);
        }
    }

    private static void color(String name, int rgb) {
        shader.safeGetUniform(name).set((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f);
    }

    private static void samplers(TextureTarget sharp, TextureTarget soft, TextureTarget dense) {
        shader.setSampler("Scene", sharp.getColorTextureId());
        shader.setSampler("Soft", soft.getColorTextureId());
        shader.setSampler("Dense", dense.getColorTextureId());
    }

    private static TextureTarget target(TextureTarget current, int width, int height) {
        if (current != null && current.width == width && current.height == height) return current;
        if (current == null) current = new TextureTarget(width, height, false, Minecraft.ON_OSX);
        else current.resize(width, height, Minecraft.ON_OSX);
        current.setFilterMode(GL_LINEAR);
        return current;
    }

    private static void quad(Matrix4f matrix, int x, int y, int width, int height) {
        var buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buffer.vertex(matrix, x, y + height, 0).uv(0, 0).endVertex();
        buffer.vertex(matrix, x + width, y + height, 0).uv(1, 0).endVertex();
        buffer.vertex(matrix, x + width, y, 0).uv(1, 1).endVertex();
        buffer.vertex(matrix, x, y, 0).uv(0, 1).endVertex();
        BufferUploader.drawWithShader(buffer.end());
    }

    private static long bytes(TextureTarget target) { return target.width * (long) target.height * 4; }

    private void releaseLevels() {
        for (int i = 0; i < levels.length; i++) {
            if (levels[i] == null) continue;
            levels[i].destroyBuffers();
            levels[i] = null;
        }
    }

    @Override
    public void close() {
        if (scene == null) return;
        try (var bindings = new FramebufferBindings()) {
            releaseLevels();
            scene.destroyBuffers();
            scene = null;
            sceneShader = null;
        }
    }

    private record FramebufferBindings(int read, int draw) implements AutoCloseable {
        FramebufferBindings() {
            this(glGetInteger(GL_READ_FRAMEBUFFER_BINDING), glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING));
        }

        @Override
        public void close() {
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
        }
    }

    private static final class PaintState implements AutoCloseable {
        private final ShaderInstance previous = RenderSystem.getShader();
        private final boolean depth = glIsEnabled(GL_DEPTH_TEST), blend = glIsEnabled(GL_BLEND);
        private final int src = glGetInteger(GL_BLEND_SRC_RGB), dst = glGetInteger(GL_BLEND_DST_RGB);
        private final int srcAlpha = glGetInteger(GL_BLEND_SRC_ALPHA), dstAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
        private final StellarHdr.SamplerScope samplers = StellarHdr.SamplerScope.clear();
        private final int third = StarLifterPreviewSamples.hasSamplerObjects() ? glGetIntegeri(GL_SAMPLER_BINDING, 2) : 0;

        PaintState() {
            RenderSystem.setShader(() -> shader);
            RenderSystem.disableDepthTest();
            RenderSystem.disableBlend();
            if (third != 0) glBindSampler(2, 0);
        }

        @Override
        public void close() {
            samplers.close();
            if (third != 0) glBindSampler(2, third);
            RenderSystem.setShader(() -> previous);
            if (depth) RenderSystem.enableDepthTest();
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
            RenderSystem.blendFuncSeparate(src, dst, srcAlpha, dstAlpha);
        }
    }
}
