package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StellarSceneOption;
import com.dishanhai.sh_better_ui.client.gui.scaled.RoundedCorners;
import com.dishanhai.sh_better_ui.kernel.api.glass.GlassOptics;
import com.mojang.blaze3d.pipeline.RenderTarget;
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

import static com.dishanhai.gt_shanhai.client.renderer.preview.StellarShaderInput.*;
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
        MODAL(0x121e2d, .88f, 16, 8, .60f, .18f, .25f),
        DEEP_SPACE_GLASS(0x0b1422, .94f, 9, 8, .28f, .05f, .20f),
        FLOATING_GLASS(0x21374a, .82f, 6, 6, .46f, .10f, .14f),
        NAVIGATION_GLASS(0x121f30, .92f, 4, 6, .28f, .05f, .12f),
        ENERGY_GLASS(0x326477, .94f, 4, 5, .69f, .09f, .10f),
        STRUCTURAL_ALLOY(0x192a3c, .96f, 2, 7, .34f, .03f, .17f),
        CREDENTIAL_ALLOY(0x233349, .94f, 7, 8, .61f, .09f, .23f),
        DISABLED_GLASS(0x192634, .94f, 0, 5, .19f, 0f, .06f),
        TERMINAL_SMOKE(0x1a1a1b, .55f, 3.2f, 7, .58f, .42f, .11f),
        WORKBENCH_OPTICAL(0x151921, .66f, 2.25f, 4, .58f, .80f, .12f),
        CHAOS_OVERLAY(0x161a23, .84f, 3.50f, 4, .60f, .55f, .16f),
        HELIOLIFT_GLASS(0x151724, .64f, 2.14f, 5, 1f, .345f, .13f),
        HELIOLIFT_INSET(0x0e101b, .66f, 2.14f, 2, .74f, .345f, .13f);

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
    // A terminal with its own scene target lends the completed colour for one presentation.
    // The owner alone resizes, presents and destroys it. Only the blur pyramid belongs here.
    private RenderTarget borrowed;
    private int outputWidth, outputHeight, requestedWidth, requestedHeight, spectrum, blur, tint;
    private int blurBudget;
    private BlurSource blurSource;
    private final StellarTargetRetry retry = new StellarTargetRetry();
    private long lastScene;
    private boolean refraction, nativeScene, buffersReady;
    private final int[] viewport = new int[4], scissor = new int[4];
    private float pointerX, pointerY, reflection;
    private long lastPointer;
    private boolean highContrast;

    /** Positions are normalized to the GUI while the strength follows the same frame clock as the controls. */
    public void appearance(float x, float y, boolean pointer, boolean highContrast, long now) {
        appearance(x, y, pointer, highContrast, now, false);
    }

    /** A change to reduced motion must also stop an in-flight highlight fade on this frame. */
    public void appearance(float x, float y, boolean pointer, boolean highContrast, long now, boolean reducedMotion) {
        if (pointer) {
            pointerX = x;
            pointerY = 1 - y;
        }
        float blend = lastPointer == 0 ? 1 : (float) -Math.expm1(-Math.clamp(now - lastPointer, 0, 100) / 125d);
        reflection = reducedMotion ? 0 : reflection + ((pointer ? 1 : 0) - reflection) * blend;
        lastPointer = now;
        this.highContrast = highContrast;
    }

    static void register(RegisterShadersEvent event) {
        shader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "stellar_scene_glass"), DefaultVertexFormat.POSITION_TEX),
                    loaded -> {
                        if (compatible(loaded)) shader = loaded;
                        else GTDishanhaiMod.LOGGER.warn("Incompatible stellar glass program, using direct scene rendering");
                    });
        } catch (IOException | RuntimeException exception) {
            GTDishanhaiMod.LOGGER.error("Could not load the stellar glass shader", exception);
        }
    }

    // A resource pack can change a JSON buffer length without changing the linked GLSL.
    // Reject that before calling set(x,y,...) on a shorter buffer during presentation.
    private static boolean compatible(ShaderInstance loaded) {
        return acceptsDraw(loaded) && INT.required(loaded, "Mode")
                && FLOAT.required(loaded, "SceneOpacity", "Corner")
                && VEC2.required(loaded, "OutputSize", "PanelSize", "Texel")
                && VEC3.required(loaded, "Tint", "Spectrum", "Surface")
                && VEC4.required(loaded, "Pointer", "Optics") && VEC4.optional(loaded, "Millennium");
    }

    public void drawScene(GuiGraphics g, int width, int height, int pixelBudget, int blur, int tint, boolean refraction,
                          int spectrum, int tier, long now, int fps, boolean refresh, Runnable drawBackground) {
        drawScene(g, width, height, pixelBudget, blur, tint, refraction, spectrum, tier, now, fps, refresh, false,
                drawBackground);
    }

    public void drawScene(GuiGraphics g, int width, int height, int pixelBudget, int blur, int tint, boolean refraction,
                          int spectrum, int tier, long now, int fps, boolean refresh, boolean nativeScene,
                          Runnable drawBackground) {
        drawScene(g, width, height, pixelBudget, pixelBudget, blur, tint, refraction, spectrum, tier, now, fps,
                refresh, nativeScene, drawBackground);
    }

    public void drawScene(GuiGraphics g, int width, int height, int pixelBudget, int blurBudget, int blur, int tint,
                          boolean refraction, int spectrum, int tier, long now, int fps, boolean refresh,
                          boolean nativeScene, Runnable drawBackground) {
        if (borrowed != null) close();
        boolean blurChanged = (this.blur == 0) != (blur == 0);
        boolean blurGeometryChanged = this.nativeScene != nativeScene || this.blurBudget != blurBudget;
        this.blurBudget = blurBudget;
        refresh |= blurChanged || blurGeometryChanged;
        this.blur = blur;
        this.nativeScene = nativeScene;
        this.tint = tint;
        this.refraction = refraction;
        this.spectrum = StarLifterEffects.spectralColor(spectrum, tier);
        if (shader == null) {
            sceneShader = null;
            drawBackground.run();
            return;
        }
        // Screens can also be rendered into an offscreen target at another scale.
        glGetIntegerv(GL_VIEWPORT, viewport);
        outputWidth = viewport[2];
        outputHeight = viewport[3];
        int textureLimit = glGetInteger(GL_MAX_TEXTURE_SIZE);
        double scale = Math.min(pixelScale(outputWidth, outputHeight, pixelBudget),
                textureLimit / (double) Math.max(outputWidth, outputHeight));
        int sceneWidth = Math.max(1, (int) Math.floor(outputWidth * scale));
        int sceneHeight = Math.max(1, (int) Math.floor(outputHeight * scale));
        boolean resize = sceneShader != shader || requestedWidth != sceneWidth || requestedHeight != sceneHeight
                || blurChanged && (blur > 0 || !buffersReady) || blur > 0 && blurGeometryChanged;
        boolean allocate = retry.due(resize, buffersReady, now);
        if (allocate) {
            g.flush();
            requestedWidth = sceneWidth;
            requestedHeight = sceneHeight;
            sceneShader = shader;
            buffersReady = reserve(sceneWidth, sceneHeight)
                    || reserve(Math.max(1, sceneWidth / 2), Math.max(1, sceneHeight / 2));
            retry.result(buffersReady, now);
        } else if (blur == 0 && levels[0] != null) {
            try (var bindings = new FramebufferBindings()) { releaseLevels(); }
        }
        if (!buffersReady) {
            drawBackground.run();
            return;
        }
        if (refresh || allocate || fps == 0 || fps > 0 && now - lastScene >= 1000 / fps) {
            capture(g, drawBackground);
            lastScene = now;
        }
        presentScene(g, width, height, 1);
    }

    /** Share the workbench optics with a native, full-viewport colour pass. No GUI capture or second presentation. */
    public boolean borrowScene(GuiGraphics g, RenderTarget target, int width, int height, int blur, int tint,
                               boolean refraction, int accent, long frame, long now) {
        if (shader == null || target.getColorTextureId() <= 0 || target.frameBufferId < 0 ||
                target.width <= 0 || target.height <= 0 || width <= 0 || height <= 0) return false;
        if (scene != null) close();
        boolean changed = sceneShader != shader || borrowed != target || requestedWidth != target.width ||
                requestedHeight != target.height || (this.blur == 0) != (blur == 0);
        borrowed = target;
        outputWidth = width;
        outputHeight = height;
        nativeScene = true;
        this.blur = blur;
        this.tint = tint;
        this.refraction = refraction;
        spectrum = accent;
        boolean allocate = retry.due(changed, buffersReady, now);
        if (allocate) {
            g.flush();
            sceneShader = shader;
            requestedWidth = target.width;
            requestedHeight = target.height;
            buffersReady = reserve(target.width, target.height);
            retry.result(buffersReady, now);
        }
        if (buffersReady && blur > 0 && (allocate || lastScene != frame)) {
            capture(g, null);
            lastScene = frame;
        }
        return buffersReady;
    }

    /** Dissolve chrome against the same scene just presented, without a second capture or a moving scissor. */
    public void coverChrome(GuiGraphics g, int width, int height, float opacity) {
        if (scene != null && sceneAvailable() && opacity > 0) presentScene(g, width, height, Math.min(opacity, 1));
    }

    private void presentScene(GuiGraphics g, int width, int height, float opacity) {
        g.flush();
        try (var profile = StarLifterProfile.begin("StarLifterUI.ScenePresent", true); var state = new PaintState()) {
            if (opacity < 1) {
                RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            }
            shader.safeGetUniform("Mode").set(0);
            shader.safeGetUniform("SceneOpacity").set(opacity);
            shader.safeGetUniform("OutputSize").set((float) outputWidth, (float) outputHeight);
            samplers(scene, scene, scene);
            quad(g.pose().last().pose(), 0, 0, width, height);
            StarLifterProfile.draw(profile, 1, 4, 0);
        }
    }

    static double pixelScale(double width, double height, int budget) {
        return Math.min(1, Math.sqrt(budget / (width * height)));
    }

    record BlurSource(int width, int height) {}

    // Preserve both the blur pyramid and its first tap spacing when capturing a sharper scene.
    static BlurSource blurSource(int width, int height, int budget) {
        double scale = pixelScale(width, height, budget);
        return new BlurSource(Math.max(1, (int) (width * scale)), Math.max(1, (int) (height * scale)));
    }

    private boolean reserve(int width, int height) {
        glGetIntegerv(GL_VIEWPORT, viewport);
        int texture = glGetInteger(GL_TEXTURE_BINDING_2D);
        int unpack = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        try (var bindings = new FramebufferBindings()) {
            try {
                if (unpack != 0) glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
                if (borrowed == null) {
                    if (scene == null) scene = new TextureTarget(1, 1, false, Minecraft.ON_OSX);
                    resize(scene, width, height);
                }
                blurSource = borrowed == null ? blurSource(width, height, blurBudget) : new BlurSource(width, height);
                for (int i = 0; blur > 0 && i < levels.length; i++) {
                    int reduction = (nativeScene ? 1 : 2) + i;
                    if (levels[i] == null) levels[i] = new TextureTarget(1, 1, false, Minecraft.ON_OSX);
                    resize(levels[i], Math.max(1, blurSource.width >> reduction), Math.max(1, blurSource.height >> reduction));
                }
                if (blur == 0) releaseLevels();
                return true;
            } catch (RuntimeException failure) {
                releaseTargets();
                GTDishanhaiMod.LOGGER.warn("Could not allocate stellar scene targets at {}x{}", width, height, failure);
                return false;
            }
        } finally {
            GlStateManager._bindTexture(texture);
            if (unpack != 0) glBindBuffer(GL_PIXEL_UNPACK_BUFFER, unpack);
            RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        }
    }

    private void capture(GuiGraphics g, Runnable drawBackground) {
        g.flush();
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING), draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        glGetIntegerv(GL_VIEWPORT, viewport);
        boolean clipped = glIsEnabled(GL_SCISSOR_TEST);
        if (clipped) glGetIntegerv(GL_SCISSOR_BOX, scissor);
        try {
            if (clipped) RenderSystem.disableScissor();
            if (borrowed == null) {
                scene.bindWrite(true);
                try (var profile = StarLifterProfile.begin("StarLifterUI.SceneColor", true)) {
                    drawBackground.run();
                    g.flush();
                    StarLifterProfile.framebuffer(profile);
                    StarLifterProfile.backgroundStorage(profile, bytes(scene));
                }
            }
            if (blur > 0) {
                try (var profile = StarLifterProfile.begin("StarLifterUI.GlassBlur", true); var state = new PaintState()) {
                    RenderTarget input = borrowed != null ? borrowed : scene;
                    for (int i = 0; i < levels.length; i++) {
                        levels[i].bindWrite(true);
                        samplers(input, input, input);
                        shader.safeGetUniform("Mode").set(1);
                        shader.safeGetUniform("Texel").set(1f / (i == 0 ? blurSource.width : input.width),
                                1f / (i == 0 ? blurSource.height : input.height));
                        quad(IDENTITY, 0, 0, 1, 1);
                        input = levels[i];
                        StarLifterProfile.framebuffer(profile);
                        StarLifterProfile.draw(profile, 1, 4, 0);
                    }
                    StarLifterProfile.backgroundStorage(profile, bytes(levels[0]) + bytes(levels[1]));
                }
            }
        } finally {
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
            RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            if (clipped) RenderSystem.enableScissor(scissor[0], scissor[1], scissor[2], scissor[3]);
        }
    }

    public boolean sceneAvailable() {
        return shader != null && sceneShader == shader && buffersReady;
    }

    /** The Millennium viewport lends a completed, pre-UI scene. Older shader packs use the local fallback. */
    public boolean millenniumPanel(GuiGraphics g, Geometry shape, int layer, float pressure, float opacity) {
        if (borrowed == null || !sceneAvailable() || shader.getUniform("Millennium") == null) return false;
        g.flush();
        try (var state = new PaintState()) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            shader.safeGetUniform("Mode").set(5);
            shader.safeGetUniform("SceneOpacity").set(opacity);
            shader.safeGetUniform("OutputSize").set((float) outputWidth, (float) outputHeight);
            shader.safeGetUniform("PanelSize").set((float) shape.width(), (float) shape.height());
            shader.safeGetUniform("Corner").set(shape.radius());
            shader.safeGetUniform("Pointer").set(pointerX, pointerY, reflection, pressure);
            shader.safeGetUniform("Millennium").set((float) layer, tint * .01f, blur * .01f, refraction ? 1f : 0f);
            samplers(borrowed, levels[0] == null ? borrowed : levels[0], levels[1] == null ? borrowed : levels[1]);
            quad(g.pose().last().pose(), shape.x(), shape.y(), shape.width(), shape.height());
            return true;
        }
    }

    public void panel(GuiGraphics g, int x, int y, int w, int h, Material material, float emphasis) {
        panel(g, geometry(x, y, w, h, material), material, emphasis);
    }

    public void panel(GuiGraphics g, Geometry shape, Material material, float emphasis) {
        panel(g, shape, material, emphasis, 1f);
    }

    /** Alpha blends this individual optical surface onto the live underlying scene and UI. */
    public void panel(GuiGraphics g, Geometry shape, Material material, float emphasis, float opacity) {
        if (!(opacity > 0)) return;
        opacity = Math.min(1, opacity);
        int w = shape.width(), h = shape.height();
        if (w <= 0 || h <= 0) return;
        if (!sceneAvailable()) {
            RoundedCorners.draw(g, shape.x(), shape.y(), w, h, shape.radius(), .6f,
                    (Math.round(0x40 * opacity) << 24) | 0x7fa5be, Math.round(material.optics.scattering() * 255 * opacity) << 24 | material.tint);
            return;
        }
        g.flush();
        boolean optical = material == Material.WORKBENCH_OPTICAL || material == Material.CHAOS_OVERLAY;
        boolean heliolift = material == Material.HELIOLIFT_GLASS || material == Material.HELIOLIFT_INSET;
        String pass = heliolift ? "Heliolift.GlassPanel" : optical ? "Chaos.Workbench.OpticalPane" : "StarLifterUI.GlassPanel";
        try (var profile = StarLifterProfile.begin(pass, optical);
             var state = new PaintState()) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            boolean localFrost = heliolift || optical || material == Material.TERMINAL_SMOKE;
            shader.safeGetUniform("Mode").set(heliolift ? 6 : optical ? 4 : localFrost ? 3 : 2);
            shader.safeGetUniform("SceneOpacity").set(opacity);
            shader.safeGetUniform("PanelSize").set((float) w, (float) h);
            shader.safeGetUniform("Corner").set(shape.radius());
            shader.safeGetUniform("Pointer").set(pointerX, pointerY, reflection, highContrast ? 1 : 0);
            float density = material == Material.INVENTORY ? StellarSceneOption.INVENTORY_DENSITY.current() : tint;
            float diffusion = material.optics.blurRadius();
            if (!localFrost) diffusion *= blur / (nativeScene ? 250f : 100f);
            shader.safeGetUniform("Optics").set(material.optics.scattering() * density / 100f,
                    diffusion, material.optics.edgeHighlight(),
                    refraction ? material.optics.refraction() : 0);
            shader.safeGetUniform("Surface").set(emphasis, material.shadow, material == Material.CLEAR ? .77f : 1f);
            color("Tint", material.tint);
            color("Spectrum", material == Material.CEREMONY || material == Material.CREDENTIAL_ALLOY ? 0xd5be93 : spectrum);
            RenderTarget source = borrowed != null ? borrowed : scene;
            if (borrowed != null) shader.safeGetUniform("OutputSize").set((float) outputWidth, (float) outputHeight);
            samplers(source, levels[0] == null ? source : levels[0], levels[1] == null ? source : levels[1]);
            quad(g.pose().last().pose(), shape.x(), shape.y(), w, h);
            StarLifterProfile.draw(profile, 1, 4, 0);
        }
    }

    private static void color(String name, int rgb) {
        shader.safeGetUniform(name).set((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f);
    }

    private static void samplers(RenderTarget sharp, RenderTarget soft, RenderTarget dense) {
        shader.setSampler("Scene", sharp.getColorTextureId());
        shader.setSampler("Soft", soft.getColorTextureId());
        shader.setSampler("Dense", dense.getColorTextureId());
    }

    private static void resize(TextureTarget target, int width, int height) {
        if (target.width != width || target.height != height) target.resize(width, height, Minecraft.ON_OSX);
        target.setFilterMode(GL_LINEAR);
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
        if (scene != null || borrowed != null) {
            try (var bindings = new FramebufferBindings()) { releaseTargets(); }
        }
        borrowed = null;
        sceneShader = null;
    }

    private void releaseTargets() {
        releaseLevels();
        if (scene != null) scene.destroyBuffers();
        scene = null;
        buffersReady = false;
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
