package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterLifecycle.Stage;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterVisualState;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterMotion;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterVisual;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StellarBackgroundQuality;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryStack;

import java.io.IOException;
import java.util.function.DoubleSupplier;

import static com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL14.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL30.*;
import static org.lwjgl.opengl.GL33.*;

/** The terminal's passive observation layer. Geometry is projected in device-local coordinates. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class StellarBackgroundRenderer implements AutoCloseable {
    public static final int STARS = 1, NEBULA = 2, LENS = 4, PHOTOSPHERE = 8, RINGS = 16, ALL = 31;
    public static final int DISTANT_STARS = 32;

    public enum Page {
        TERMINAL(.75f, .29f, .78f, .60f), TERMINAL_MONITOR(.83f, .26f, 0f, .36f),
        OBSERVATION(.78f, .31f, 0f, .19f),
        RESEARCH(.83f, .30f, .19f, .30f), CERTIFICATION(.73f, .51f, .19f, .95f),
        ARCHIVE(.88f, .34f, .07f, .12f), TRAINING(.83f, .33f, .13f, .21f),
        BOOT(.69f, .42f, .93f, .79f);

        final float x, y, star, diagram;

        Page(float x, float y, float star, float diagram) {
            this.x = x;
            this.y = y;
            this.star = star;
            this.diagram = diagram;
        }
    }

    /** Absolute GUI coordinates, sampled before drawing foreground content. */
    public record Readable(float left, float top, float right, float bottom) {}

    private static final Matrix4f IDENTITY = new Matrix4f();
    private static ShaderInstance shader;
    private final Matrix4f ringU = new Matrix4f(), ringV = new Matrix4f();
    private final Quaternionf camera = new Quaternionf(), orientation = new Quaternionf();
    private final Vector3f axis = new Vector3f();
    private final Vector4f column = new Vector4f();
    private final AdaptiveQuality adaptive = new AdaptiveQuality();
    private long last = -1, lastRaster = -1;
    private double ringTicks;
    private float time, flowPhase, pointerX, pointerY, centerX, centerY, star, diagram, quiet, risk;
    private float red, green, blue;
    private float charge, flow, acquisition, targetAcquisition;
    private Stage stage = Stage.STANDBY;
    private long lastStage = -1;
    private Vec3 failedPosition;
    private float failedX, failedY, failedZ, failedAlpha;
    private int rasterQuality = -1, rasterEffects;
    private TextureTarget target;
    private ShaderInstance rasterShader;
    private long peakTargetBytes;
    private int timerStart, timerEnd, frame, submitted;
    private boolean timing, pendingTimer;

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) {
        shader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "stellar_background"), DefaultVertexFormat.POSITION_TEX),
                    ready -> shader = ready);
        } catch (IOException | RuntimeException failure) {
            GTDishanhaiMod.LOGGER.warn("Unable to load the stellar terminal background", failure);
        }
    }

    /** Budget feedback is sampled asynchronously and never blocks presentation. */
    public double gpuSample(boolean enabled) {
        timing = enabled;
        frame++;
        if (!pendingTimer || frame - submitted < 3 || glGetQueryObjecti(timerEnd, GL_QUERY_RESULT_AVAILABLE) == 0) return -1;
        pendingTimer = false;
        return (glGetQueryObjectui64(timerEnd, GL_QUERY_RESULT) - glGetQueryObjectui64(timerStart, GL_QUERY_RESULT)) / 1_000_000.0;
    }

    public double seconds() { return time; }

    public int qualityRank(long now, long pixels) { return quality(now, pixels); }

    public void locateFault(Vec3 position) { failedPosition = position; }

    public void draw(GuiGraphics g, int x, int y, int width, int height, int mouseX, int mouseY,
                     Page page, StarLifterVisualState visual, double tick, float heading, float reveal, float opacity,
                     boolean still, float distraction, int effects, int qualityLimit, Readable readable) {
        draw(g, x, y, width, height, mouseX, mouseY, page, visual, tick, heading, reveal, opacity,
                still, distraction, effects, qualityLimit, readable, motion().nowMs());
    }

    public void draw(GuiGraphics g, int x, int y, int width, int height, int mouseX, int mouseY,
                     Page page, StarLifterVisualState visual, double tick, float heading, float reveal, float opacity,
                     boolean still, float distraction, int effects, int qualityLimit, Readable readable, long now) {
        if (width <= 0 || height <= 0 || opacity <= 0) return;
        var active = shader;
        if (active == null) {
            g.fillGradient(x, y, x + width, y + height,
                    fadeColor(AstralPalette.SPACE_ALLOY & 0xffffff, opacity),
                    fadeColor(AstralPalette.DEEP_SPACE & 0xffffff, opacity));
            return;
        }
        var window = Minecraft.getInstance().getWindow();
        var matrix = g.pose().last().pose();
        double pixelScale = (double) window.getWidth() / window.getGuiScaledWidth();
        double pixelWidth = width * pixelScale * Math.abs(matrix.m00());
        double pixelHeight = height * pixelScale * Math.abs(matrix.m11());
        var preferences = UiPreferences.configured();
        int quality = Math.min(quality(now, pixelWidth * pixelHeight), qualityLimit);
        var preference = StarLifterMotion.current();
        boolean reduced = still || ShanhaiUiClientConfig.stellarBackgroundReducedMotion()
                || preferences.reducedMotion() || !StarLifterVisual.TERMINAL_MOTION.enabled()
                || preference == StarLifterMotion.REDUCED || preference == StarLifterMotion.MINIMAL;
        // Cap the fragment workload independently of the foreground GUI scale and framebuffer size.
        int budget = switch (quality) {
            case 4 -> 2_073_600;
            case 3 -> 1_296_000;
            case 2 -> 640_000;
            default -> 400_000;
        };
        float scale = (float) Math.sqrt(budget / Math.max(1, pixelWidth * pixelHeight));
        boolean cached = quality <= 2 && pixelWidth * pixelHeight >= 240_000;
        boolean offscreen = scale < 1 || cached;
        int rw = Math.max(1, (int) Math.round(pixelWidth * Math.min(1, scale)));
        int rh = Math.max(1, (int) Math.round(pixelHeight * Math.min(1, scale)));
        g.flush();
        var previous = RenderSystem.getShader();
        int texture = RenderSystem.getShaderTexture(0);
        boolean depth = glIsEnabled(GL_DEPTH_TEST);
        boolean blend = glIsEnabled(GL_BLEND);
        int src = glGetInteger(GL_BLEND_SRC_RGB), dst = glGetInteger(GL_BLEND_DST_RGB);
        int srcAlpha = glGetInteger(GL_BLEND_SRC_ALPHA), dstAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
        float[] tint = RenderSystem.getShaderColor();
        float r = tint[0], greenTint = tint[1], b = tint[2], alpha = tint[3];
        boolean timed = timing && !pendingTimer && frame - submitted >= 12 && beginTiming();
        try (var profile = StarLifterProfile.begin("StarLifterUI.StellarBackground", true)) {
            sample(now, page, visual, tick, reduced, quality,
                    (mouseX - x) / (float) width, (mouseY - y) / (float) height, distraction);
            RenderSystem.disableDepthTest();
            if (offscreen) {
                boolean resized = target == null || resizeNeeded(target.width, rw) || resizeNeeded(target.height, rh);
                if (resized || rasterShader != active || rasterQuality != quality || rasterEffects != effects
                        || now - lastRaster >= (cached ? 33 : 0)) {
                    uniforms(active, x, y, width, height, visual, tick, heading, reveal, 1, effects, quality, readable, true);
                    rasterize(rw, rh, resized);
                    lastRaster = now;
                    rasterShader = active;
                    rasterQuality = quality;
                    rasterEffects = effects;
                    StarLifterProfile.framebuffer(profile);
                    StarLifterProfile.draw(profile, 1, 4, 0);
                }
                RenderSystem.setShader(GameRenderer::getPositionTexShader);
                RenderSystem.setShaderTexture(0, target.getColorTextureId());
                RenderSystem.setShaderColor(1, 1, 1, opacity);
            } else {
                releaseTarget();
                uniforms(active, x, y, width, height, visual, tick, heading, reveal, opacity, effects, quality, readable, false);
            }
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            quad(matrix, x, y, width, height, offscreen);
            StarLifterProfile.draw(profile, 1, 4, 0);
            StarLifterProfile.backgroundStorage(profile, target == null ? 0 : (long) target.width * target.height * 4);
        } finally {
            if (timed) {
                glQueryCounter(timerEnd, GL_TIMESTAMP);
                submitted = frame;
                pendingTimer = true;
            }
            RenderSystem.setShader(() -> previous);
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.setShaderColor(r, greenTint, b, alpha);
            RenderSystem.blendFuncSeparate(src, dst, srcAlpha, dstAlpha);
            if (!blend) RenderSystem.disableBlend();
            if (depth) RenderSystem.enableDepthTest();
        }
    }

    private boolean beginTiming() {
        var caps = GL.getCapabilities();
        if (!caps.OpenGL33 && !caps.GL_ARB_timer_query) return false;
        if (timerStart == 0) {
            timerStart = glGenQueries();
            timerEnd = glGenQueries();
        }
        glQueryCounter(timerStart, GL_TIMESTAMP);
        return true;
    }

    private static boolean resizeNeeded(int current, int next) {
        return Math.abs(next - current) > Math.max(24, current / 10);
    }

    private int quality(long now, double pixels) {
        var setting = StellarBackgroundQuality.current();
        if (StarLifterMotion.current() == StarLifterMotion.MINIMAL) return 0;
        if (setting != StellarBackgroundQuality.ADAPTIVE) return setting.ordinal();
        return Math.min(adaptive.sample(now, StellarBackgroundRenderer::frameBudget), pixels > 5_000_000 ? 2 : 3);
    }

    private static double frameBudget() {
        var mc = Minecraft.getInstance();
        int fps = mc.options.framerateLimit().get();
        if (mc.options.enableVsync().get() || fps >= 260) {
            int refresh = mc.getWindow().getRefreshRate();
            if (refresh > 0) fps = Math.min(fps, refresh);
        }
        return Math.max(16.67, 1000.0 / Math.max(1, fps));
    }

    static final class AdaptiveQuality {
        private long lastFrame = -1, lastAdjustment;
        private double frameMs = 16.7;
        private int rank = 3;

        int sample(long now, DoubleSupplier frameBudget) {
            // A retained scene can redraw at the same timestamp as its UI quality sample.
            if (now <= lastFrame) return rank;
            long delta = now - lastFrame;
            if (lastFrame < 0 || delta > 250) {
                lastAdjustment = now;
                frameMs = 16.7;
            } else {
                frameMs += (delta - frameMs) * .045;
                if (now - lastAdjustment > 1800) {
                    double limit = frameBudget.getAsDouble();
                    if (frameMs > limit * 1.45) rank = Math.max(0, rank - 1);
                    else if (frameMs < limit * 1.12) rank = Math.min(3, rank + 1);
                    lastAdjustment = now;
                }
            }
            lastFrame = now;
            return rank;
        }

        void resetClock() { lastFrame = -1; }
    }

    private void sample(long now, Page page, StarLifterVisualState visual, double tick, boolean reduced, int quality,
                        float px, float py, float distraction) {
        long delta = last < 0 ? 0 : Math.clamp(now - last, 0, 100);
        float mix = last < 0 || reduced ? 1 : (float) -Math.expm1(-delta / 175.0);
        if (lastStage < 0 || now - lastStage >= 50) {
            stage = visual.stage(tick);
            targetAcquisition = switch (stage) {
                case SELF_CHECK -> .22f;
                case PRECHARGE -> .41f;
                case SPIN_UP -> .58f;
                case FIELD_ESTABLISHMENT -> .79f;
                case STELLAR_CAPTURE -> .92f;
                default -> 1;
            };
            lastStage = now;
        }
        acquisition += (targetAcquisition - acquisition) * mix;
        charge = visual.charge(tick);
        float load = visual.ring().loadAt(tick);
        flow = switch (stage) {
            case STELLAR_CAPTURE, ACTIVE, HIGH_LOAD, LIMIT_LOAD, SHUTDOWN -> charge * load;
            default -> 0;
        };
        if (visual.mode().stressed()) flow = 0;
        float targetRisk = visual.mode() == StarLifterVisualState.Mode.OVERLOAD ? 1 : 0;
        var color = StarLifterEffects.spectralColor(visual.spectrum(), visual.engineeringTier());
        centerX += (page.x - centerX) * mix;
        centerY += (page.y - centerY) * mix;
        star += (page.star - star) * mix;
        diagram += (page.diagram - diagram) * mix;
        quiet += (Math.clamp(distraction, 0, 1) - quiet) * mix;
        risk += (targetRisk - risk) * mix;
        red += (((color >> 16 & 255) / 255f) - red) * mix;
        green += (((color >> 8 & 255) / 255f) - green) * mix;
        blue += (((color & 255) / 255f) - blue) * mix;
        failedAlpha += ((failedPosition == null ? 0 : 1) - failedAlpha) * mix;
        boolean follow = !reduced && quality > 1 && px >= 0 && px <= 1 && py >= 0 && py <= 1;
        pointerX += ((follow ? px - .5f : 0) - pointerX) * mix;
        pointerY += ((follow ? py - .5f : 0) - pointerY) * mix;
        double actualPhase = visual.ringTicks(tick);
        if (last < 0) ringTicks = actualPhase;
        else if (!reduced && quality > 1) ringTicks += (actualPhase - ringTicks) * mix;
        if (!reduced) {
            if (quality > 1) time += delta * .001f;
            // Accumulate phase to prevent slowing or reversing the pulse on load changes.
            if (flow > .001f) {
                flowPhase = (flowPhase + delta * (.00055f + load * .00125f)) % 1;
            }
        }
        last = now;
    }

    private void uniforms(ShaderInstance active, int x, int y, int width, int height,
                          StarLifterVisualState visual, double tick, float heading, float reveal, float opacity,
                          int effects, int quality, Readable readable, boolean offscreen) {
        var ring = visual.ring();
        active.safeGetUniform("Scene").set((float) width / height, time, reveal, opacity);
        active.safeGetUniform("Theme").set(centerX, centerY, star, diagram);
        active.safeGetUniform("Optics").set(pointerX, pointerY, quiet, risk);
        active.safeGetUniform("Stellar").set(red, green, blue, visual.reserveFraction(tick));
        active.safeGetUniform("Operations").set(charge, flow, ring.fieldAt(visual.mode(), tick), acquisition);
        active.safeGetUniform("Telemetry").set(visual.telemetry().energyAt(tick), visual.telemetry().progressAt(tick),
                ring.tierAt(tick), flowPhase);
        active.safeGetUniform("Interlock").set(ring.nodes());
        active.safeGetUniform("NodeOpening").set((float) (ring.nodeAnchor() & 0xfffff),
                (float) (ring.nodeAnchor() >>> 20 & 0xfffff), (float) (ring.nodeAnchor() >>> 40 & 0xfffff), ring.nodeBlendAt(tick));
        active.safeGetUniform("Collector").set((float) StarLifterGeometry.collectorFaceRadius(),
                (float) StarLifterGeometry.collectorFaceAngle(0), (float) StarLifterGeometry.collectorFaceAngle(1)
                        - (float) StarLifterGeometry.collectorFaceAngle(0), StarLifterGeometry.COLLECTOR_COUNT);
        active.safeGetUniform("Display").set(quality, effects, offscreen ? 1 : 0,
                UiPreferences.configured().highContrast() ? 1 : 0);
        camera.rotationX(.52f).rotateY((float) Math.toRadians(heading) + .24f);
        if (failedPosition != null) {
            camera.transform(axis.set((float) failedPosition.x, (float) failedPosition.y, (float) failedPosition.z));
            failedX = axis.x;
            failedY = axis.y;
            failedZ = axis.z;
        }
        active.safeGetUniform("Failure").set(failedX, failedY, failedZ, failedAlpha);
        if (readable == null) active.safeGetUniform("Readability").set(2f, 2f, 2f, 2f);
        else active.safeGetUniform("Readability").set((readable.left - x) / width, (readable.top - y) / height,
                (readable.right - x) / width, (readable.bottom - y) / height);
        if (quality > 0 && (effects & RINGS) != 0) {
            for (int i = 0; i < StarLifterGeometry.RINGS.size(); i++) {
                var model = StarLifterGeometry.RINGS.get(i);
                model.orientation(ringTicks, orientation).premul(camera);
                orientation.transform(axis.set(1, 0, 0));
                ringU.setColumn(i, column.set(axis.x, axis.y, axis.z, (float) model.radius()));
                orientation.transform(axis.set(0, 0, 1));
                ringV.setColumn(i, column.set(axis.x, axis.y, axis.z, (float) model.width()));
            }
            active.safeGetUniform("RingU").set(ringU);
            active.safeGetUniform("RingV").set(ringV);
        }
        RenderSystem.setShader(() -> active);
    }

    private void rasterize(int width, int height, boolean resized) {
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING), draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        boolean scissor = glIsEnabled(GL_SCISSOR_TEST);
        try (var stack = MemoryStack.stackPush()) {
            var viewport = stack.mallocInt(4);
            glGetIntegerv(GL_VIEWPORT, viewport);
            if (scissor) glDisable(GL_SCISSOR_TEST);
            try {
                if (resized) {
                    if (target != null) target.destroyBuffers();
                    target = new TextureTarget(width, height, false, Minecraft.ON_OSX);
                    target.setFilterMode(GL_LINEAR);
                    long bytes = (long) width * height * 4;
                    if (bytes > peakTargetBytes) {
                        peakTargetBytes = bytes;
                        StarLifterProfile.mark("StarLifterUI.StellarBackground.TargetAllocation");
                    }
                }
                target.bindWrite(true);
                RenderSystem.disableBlend();
                quad(IDENTITY, 0, 0, 1, 1, false);
            } finally {
                glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
                RenderSystem.viewport(viewport.get(0), viewport.get(1), viewport.get(2), viewport.get(3));
                if (scissor) glEnable(GL_SCISSOR_TEST);
            }
        }
    }

    private static void quad(Matrix4f matrix, int x, int y, int width, int height, boolean flip) {
        var buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        float top = flip ? 1 : 0, bottom = 1 - top;
        buffer.vertex(matrix, x, y + height, 0).uv(0, bottom).endVertex();
        buffer.vertex(matrix, x + width, y + height, 0).uv(1, bottom).endVertex();
        buffer.vertex(matrix, x + width, y, 0).uv(1, top).endVertex();
        buffer.vertex(matrix, x, y, 0).uv(0, top).endVertex();
        BufferUploader.drawWithShader(buffer.end());
    }

    private static int fadeColor(int rgb, float opacity) { return Math.round(opacity * 255) << 24 | rgb; }

    private void releaseTarget() {
        if (target == null) return;
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING), draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        target.destroyBuffers();
        glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
        target = null;
    }

    @Override
    public void close() {
        releaseTarget();
        rasterShader = null;
        last = -1;
        lastRaster = -1;
        lastStage = -1;
        adaptive.resetClock();
        if (timerStart != 0) {
            glDeleteQueries(timerStart);
            glDeleteQueries(timerEnd);
            timerStart = timerEnd = 0;
        }
        pendingTimer = timing = false;
        frame = submitted = 0;
    }
}
