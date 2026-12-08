// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.blackhole.BlackHoleIris;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.opengl.GL;

import static org.lwjgl.opengl.GL33C.*;

/** Owns the opt-in world target between the normal frame's world and hand passes. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class OrbitalWorldResolution {
    public enum Mode { NO_WORLD, DISABLED, NATIVE, SCALED, FABULOUS, SHADER_PACK, PANORAMA, OVERLAY, TARGET_UNAVAILABLE }

    private static final OrbitalResolutionScale SCALE = new OrbitalResolutionScale();
    private static final WorldTiming TIMING = new WorldTiming();
    private static final long MONITOR_REFRESH_NS = 1_000_000_000L;
    private static Mode mode = Mode.NO_WORLD;
    private static WorldTarget scaled;
    private static RenderTarget nativeTarget;
    private static int worldWidth, worldHeight, nativeWidth, nativeHeight, displayFps;
    private static int checkedColor, checkedDepth;
    private static long lastMonitorCheck;
    private static boolean allocationFailed;
    private static double lastScale = 1;

    private OrbitalWorldResolution() {}

    public static Mode mode() { return mode; }
    public static int lastWorldWidth() { return worldWidth; }
    public static int lastWorldHeight() { return worldHeight; }
    public static int lastNativeWidth() { return nativeWidth; }
    public static int lastNativeHeight() { return nativeHeight; }
    public static double lastScale() { return lastScale; }
    public static boolean allocated() { return scaled != null; }
    public static boolean scaledStencil() { return scaled != null && scaled.isStencilEnabled(); }
    public static long lastGpuTimeNanos() { return TIMING.lastGpuNs; }

    public static boolean begin(GameRenderer renderer) {
        Minecraft game = Minecraft.getInstance();
        RenderTarget destination = game.getMainRenderTarget();
        if (nativeWidth != destination.viewWidth || nativeHeight != destination.viewHeight) allocationFailed = false;
        worldWidth = nativeWidth = destination.viewWidth;
        worldHeight = nativeHeight = destination.viewHeight;
        lastScale = 1;
        var options = OrbitalClientConfig.worldResolution();
        if (!options.enabled()) return useNative(Mode.DISABLED);
        if (renderer.isPanoramicMode()) return useNative(Mode.PANORAMA);
        if (game.getOverlay() != null) return useNative(Mode.OVERLAY);
        if (Minecraft.useShaderTransparency()) return useNative(Mode.FABULOUS);
        if (BlackHoleIris.requiresNativeFramebuffer()) return useNative(Mode.SHADER_PACK);
        if (allocationFailed || destination.frameBufferId <= 0 || nativeWidth < 2 || nativeHeight < 2) {
            return useNative(Mode.TARGET_UNAVAILABLE);
        }

        long now = System.nanoTime();
        boolean adaptive = options.minimumScale() < options.maximumScale();
        boolean sample = adaptive && game.screen == null && !game.isPaused() && game.isWindowActive();
        double scale = sample ? SCALE.update(now, TIMING.workTime(now, game.getFrameTimeNs()),
                effectiveTargetFps(game, options.targetFps(), now), options.minimumScale(), options.maximumScale())
                : SCALE.pause(options.minimumScale(), options.maximumScale());
        int width = OrbitalResolutionScale.pixels(nativeWidth, scale);
        int height = OrbitalResolutionScale.pixels(nativeHeight, scale);
        mode = Mode.NATIVE;
        if (width < nativeWidth || height < nativeHeight) {
            if (glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING) != destination.frameBufferId || glGetInteger(GL_SAMPLE_BUFFERS) != 0) {
                return useNative(Mode.TARGET_UNAVAILABLE);
            }
            if (!prepare(width, height, destination)) {
                allocationFailed = true;
                return useNative(Mode.TARGET_UNAVAILABLE);
            }
            nativeTarget = destination;
            scaled.bindWrite(true);
            worldWidth = scaled.viewWidth;
            worldHeight = scaled.viewHeight;
            lastScale = scale;
            mode = Mode.SCALED;
        } else if (scaled != null) {
            destroyTargetPreservingBinding();
        }
        if (sample) TIMING.begin();
        else TIMING.close();
        return true;
    }

    private static boolean prepare(int width, int height, RenderTarget destination) {
        boolean stencil = destination.isStencilEnabled();
        try {
            if (scaled == null || scaled.isStencilEnabled() != stencil) {
                destroyTarget();
                scaled = new WorldTarget();
            }
            boolean resize = scaled.viewWidth != width || scaled.viewHeight != height;
            if (resize) scaled.resizeWorld(width, height, stencil);
            int color = destination.getColorTextureId();
            int depth = destination.getDepthTextureId();
            if (resize || checkedColor != color || checkedDepth != depth) {
                if (!matchesWindowAttachments(color, depth)) {
                    throw new IllegalStateException("Scaled and window framebuffer formats must match");
                }
                checkedColor = color;
                checkedDepth = depth;
            }
            return true;
        } catch (RuntimeException failure) {
            destroyTarget();
            destination.bindWrite(true);
            GTDishanhaiMod.LOGGER.warn("Could not prepare the scaled world target ({}x{})", width, height, failure);
            return false;
        }
    }

    private static boolean matchesWindowAttachments(int color, int depth) {
        if (color <= 0 || depth <= 0) return false;
        int bound = glGetInteger(GL_TEXTURE_BINDING_2D);
        try {
            return textureFormat(color) == textureFormat(scaled.getColorTextureId())
                    && textureFormat(depth) == textureFormat(scaled.getDepthTextureId());
        } finally {
            glBindTexture(GL_TEXTURE_2D, bound);
        }
    }

    private static int textureFormat(int texture) {
        glBindTexture(GL_TEXTURE_2D, texture);
        return glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_INTERNAL_FORMAT);
    }

    private static int effectiveTargetFps(Minecraft game, int requested, long now) {
        int effective = Math.min(requested, game.getWindow().getFramerateLimit());
        if (game.options.enableVsync().get()) {
            if (lastMonitorCheck == 0 || now - lastMonitorCheck >= MONITOR_REFRESH_NS) {
                var monitor = game.getWindow().findBestMonitor();
                displayFps = monitor == null ? 0 : monitor.getCurrentMode().getRefreshRate();
                lastMonitorCheck = now;
            }
            if (displayFps > 0) effective = Math.min(effective, displayFps);
        } else {
            lastMonitorCheck = 0;
        }
        return Math.max(1, effective);
    }

    /** Exposes the true 3D framebuffer to ordinary Forge world renderers. */
    public static RenderTarget redirect(RenderTarget destination) {
        return nativeTarget == destination && RenderSystem.isOnRenderThread() ? scaled : destination;
    }

    public static boolean isScaledTarget(RenderTarget target) {
        return nativeTarget != null && target == scaled;
    }

    public static boolean useOutlineViewport(RenderTarget outline) {
        if (nativeTarget == null || outline == null) return false;
        RenderSystem.viewport(0, 0, outline.viewWidth, outline.viewHeight);
        return true;
    }

    public static void restoreWorldViewport() {
        if (nativeTarget != null) scaled.bindWrite(true);
    }

    /** Called before vanilla clears world depth for the native hand pass. */
    public static void present() {
        RenderTarget destination = nativeTarget;
        if (destination == null) return;
        nativeTarget = null;
        try (var ignored = StarLifterProfile.begin("Chaos.WorldResolve", true)) {
            resolve(scaled, destination);
        }
    }

    static void resolve(RenderTarget source, RenderTarget destination) {
        boolean scissor = glIsEnabled(GL_SCISSOR_TEST);
        if (scissor) glDisable(GL_SCISSOR_TEST);
        try {
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, source.frameBufferId);
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, destination.frameBufferId);
            blit(source, destination, GL_COLOR_BUFFER_BIT, GL_LINEAR);
            int depthMask = GL_DEPTH_BUFFER_BIT;
            if (source.isStencilEnabled() && destination.isStencilEnabled()) depthMask |= GL_STENCIL_BUFFER_BIT;
            blit(source, destination, depthMask, GL_NEAREST);
        } finally {
            destination.bindWrite(true);
            if (scissor) glEnable(GL_SCISSOR_TEST);
        }
    }

    private static void blit(RenderTarget source, RenderTarget destination, int mask, int filter) {
        GlStateManager._glBlitFrameBuffer(0, 0, source.viewWidth, source.viewHeight,
                0, 0, destination.viewWidth, destination.viewHeight, mask, filter);
    }

    public static void end(boolean completed) {
        try {
            if (completed) present(); // A camera without a hand pass still needs the resolve.
            else restoreNative();
        } finally {
            TIMING.end();
        }
    }

    @SubscribeEvent
    public static void onWorldUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide() && event.getLevel() == Minecraft.getInstance().level) release();
    }

    public static void release() {
        useNative(Mode.NO_WORLD);
        allocationFailed = false;
        nativeWidth = nativeHeight = worldWidth = worldHeight = 0;
        lastScale = 1;
    }

    private static boolean useNative(Mode reason) {
        mode = reason;
        restoreNative();
        if (scaled != null) destroyTargetPreservingBinding();
        SCALE.reset();
        TIMING.close();
        lastMonitorCheck = 0;
        if (reason != Mode.TARGET_UNAVAILABLE) allocationFailed = false;
        return false;
    }

    private static void restoreNative() {
        if (nativeTarget != null) {
            RenderTarget destination = nativeTarget;
            nativeTarget = null;
            destination.bindWrite(true);
        }
    }

    private static void destroyTarget() {
        if (scaled != null) scaled.destroyBuffers();
        scaled = null;
    }

    private static void destroyTargetPreservingBinding() {
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        int draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int texture = glGetInteger(GL_TEXTURE_BINDING_2D);
        if (read == scaled.frameBufferId) read = 0;
        if (draw == scaled.frameBufferId) draw = 0;
        if (texture == scaled.getColorTextureId() || texture == scaled.getDepthTextureId()) texture = 0;
        destroyTarget();
        GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
        GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
        GlStateManager._bindTexture(texture);
    }

    private static final class WorldTarget extends RenderTarget {
        WorldTarget() { super(true); }

        void resizeWorld(int width, int height, boolean stencil) {
            if (stencil && !isStencilEnabled()) {
                // Forge allocates depth32f/stencil8 by resizing to these view dimensions.
                viewWidth = width;
                viewHeight = height;
                enableStencil();
            } else {
                resize(width, height, Minecraft.ON_OSX);
            }
        }
    }

    /** Sparse timestamp pairs coexist with instrumented subpasses and never wait for the GPU. */
    private static final class WorldTiming {
        private static final int FRAME_STRIDE = 8;
        private static final long FRESH_NS = 500_000_000L;
        private int startQuery, endQuery, frame;
        private boolean measuring, pending;
        private long lastGpuNs, readyAt;

        long workTime(long now, long cpuFrameNs) {
            if (pending && glGetQueryObjecti(endQuery, GL_QUERY_RESULT_AVAILABLE) != 0) {
                lastGpuNs = glGetQueryObjectui64(endQuery, GL_QUERY_RESULT) - glGetQueryObjectui64(startQuery, GL_QUERY_RESULT);
                readyAt = now;
                pending = false;
            }
            return lastGpuNs > 0 && now - readyAt <= FRESH_NS ? lastGpuNs : cpuFrameNs;
        }

        void begin() {
            if (++frame % FRAME_STRIDE != 0 || pending) return;
            if (startQuery == 0) {
                var caps = GL.getCapabilities();
                if (!caps.OpenGL33 && !caps.GL_ARB_timer_query) return;
                startQuery = glGenQueries();
                endQuery = glGenQueries();
            }
            glQueryCounter(startQuery, GL_TIMESTAMP);
            measuring = true;
        }

        void end() {
            if (!measuring) return;
            glQueryCounter(endQuery, GL_TIMESTAMP);
            measuring = false;
            pending = true;
        }

        void close() {
            if (startQuery != 0) {
                glDeleteQueries(startQuery);
                glDeleteQueries(endQuery);
            }
            startQuery = endQuery = frame = 0;
            lastGpuNs = readyAt = 0;
            measuring = pending = false;
        }
    }
}
