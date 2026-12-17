package com.dishanhai.gt_shanhai.client.loading;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterInstallation;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterWorld;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ThreadLocalRandom;

import static org.lwjgl.glfw.GLFW.*;

/** Owns the session clock and GL resources for the loading and announcement backgrounds. */
@Mod.EventBusSubscriber(modid = "gt_shanhai", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class StarHarvesterBackdrop {
    private static StarHarvesterPass pass;
    private static StarHarvesterMotion motion;
    private static ResourceManager resources;
    private static Object owner;
    private static long worldSession;
    private static WorldLoadingScene worldScene = WorldLoadingScene.HARVESTER;
    private static int worldLifterTier;
    static final Object WORLD = new Object();
    private static final StarHarvesterSettings WELCOME = welcomeSettings();
    private static final StarHarvesterSettings TERMINAL_BALANCED = terminalSettings(12);
    private static final StarHarvesterSettings TERMINAL_REFRESH = terminalSettings(36);
    private static ClientLevel sourceLevel;
    private static StarLifterInstallation bound;
    private static long nextLookup;
    private static boolean failed, worldFailed, keySkip, keyPause;

    private StarHarvesterBackdrop() {}

    @SubscribeEvent
    public static void registerReload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> {
            if (RenderSystem.isOnRenderThread()) reload(manager);
            else RenderSystem.recordRenderCall(() -> reload(manager));
        });
    }

    private static void reload(ResourceManager manager) {
        resources = manager;
        closePass();
        failed = worldFailed = false;
    }

    static boolean draw(Object session, boolean reduced, boolean expanded, float opacity) {
        return draw(session, reduced, expanded, opacity, false, null, null);
    }

    static void beginWorld() {
        var random = ThreadLocalRandom.current();
        worldScene = WorldLoadingScene.choose(random);
        if (worldScene.harvester()) worldLifterTier = WorldLoadingScene.nextLifterTier(random, worldLifterTier);
        worldFailed = false;
    }

    static boolean drawWorld(ShanhaiLoadingState.Frame frame, boolean reduced, float opacity) {
        return draw(WORLD, reduced, false, opacity, false, frame, null);
    }

    /** Draws the same backdrop behind the startup announcement, regardless of the loading theme. */
    public static boolean drawAnnouncement(Object session, boolean reduced, float opacity) {
        return draw(session, reduced, false, opacity, true, null, null);
    }

    /** Uses a bounded demo viewport and never binds to installations in the world. */
    public static boolean drawWelcome(Object session, float opacity) {
        return draw(session, false, false, opacity, true, null, WELCOME);
    }

    public static boolean drawPersonnel(Object session, float opacity, int refreshRate) {
        var config = refreshRate <= 12 ? TERMINAL_BALANCED : refreshRate > 24 ? TERMINAL_REFRESH : WELCOME;
        return draw(session, false, false, opacity, true, null, config);
    }

    private static boolean draw(Object session, boolean reduced, boolean expanded, float opacity, boolean announcement,
                                ShanhaiLoadingState.Frame world, StarHarvesterSettings panelSettings) {
        var cfg = panelSettings == null ? ShanhaiLoadingPreferences.background() : panelSettings;
        if (!announcement && cfg.theme != StarHarvesterSettings.Theme.STAR_HARVESTER) {
            release();
            return false;
        }
        var mc = Minecraft.getInstance();
        var target = mc.getMainRenderTarget();
        WorldLoadingScene scene = world == null ? WorldLoadingScene.HARVESTER : worldScene;
        if (target == null || target.width < 1 || target.height < 1 || (world != null ? worldFailed : failed)) return false;
        if (owner != session || world != null && worldSession != world.sessionId()) {
            owner = session;
            worldSession = world == null ? 0 : world.sessionId();
            motion = new StarHarvesterMotion();
            motion.skipped = announcement || world != null;
            keySkip = keyPause = false;
        }

        boolean focused = mc.isWindowActive();
        long now = System.nanoTime();
        var window = mc.getWindow();
        long handle = window.getWindow();
        if (focused && world == null && !announcement) {
            boolean skip = glfwGetKey(handle, GLFW_KEY_F8) == GLFW_PRESS;
            boolean pause = glfwGetKey(handle, GLFW_KEY_F9) == GLFW_PRESS;
            if (skip && !keySkip) motion.skipped = true;
            if (pause && !keyPause && !motion.skipped) motion.paused = !motion.paused;
            keySkip = skip;
            keyPause = pause;
        }
        boolean demo = world == null && cfg.source == StarHarvesterSettings.Source.DEMO;
        if (world == null && !announcement && !demo) refreshBinding(mc, now);
        var device = world != null || announcement || demo || bound == null ? null : bound.visual();
        StarHarvesterMotion.State state = null;
        float power = 0, reserve = 1;
        if (device != null) {
            double tick = mc.level.getGameTime();
            power = Math.clamp(device.power() / 16f, 0, 1);
            reserve = device.reserveFraction(tick);
            state = switch (device.stage(tick)) {
                case STANDBY, DORMANT -> StarHarvesterMotion.State.STANDBY;
                case SELF_CHECK, PRECHARGE -> StarHarvesterMotion.State.INITIALIZING;
                case SPIN_UP, FIELD_ESTABLISHMENT, SCANNING -> StarHarvesterMotion.State.CALIBRATING;
                case STELLAR_CAPTURE, HIGH_LOAD -> StarHarvesterMotion.State.HARVESTING;
                case ACTIVE -> power >= 1 ? StarHarvesterMotion.State.FULL_POWER : StarHarvesterMotion.State.HARVESTING;
                case LIMIT_LOAD -> StarHarvesterMotion.State.FULL_POWER;
                case OVERLOAD -> StarHarvesterMotion.State.OVERLOAD;
                case EMERGENCY, SHUTDOWN, DEPLETED -> StarHarvesterMotion.State.SHUTDOWN;
            };
        }
        float x = (float) Math.clamp(mc.mouseHandler.xpos() * 2 / Math.max(1, window.getScreenWidth()) - 1, -1, 1);
        float y = (float) Math.clamp(mc.mouseHandler.ypos() * 2 / Math.max(1, window.getScreenHeight()) - 1, -1, 1);
        if (world != null) {
            motion.tier = scene.harvester() ? worldLifterTier : 4;
            motion.updateWorld(now, cfg, world, focused, reduced, x, y);
        } else if (announcement && panelSettings == null) {
            motion.updateAnnouncement(now, cfg, focused, reduced, x, y);
        } else {
            motion.tier = device == null ? 4 : device.engineeringTier();
            motion.spectrum = device == null ? -1 : device.spectrum();
            motion.update(now, cfg, state, power, reserve, focused, reduced, x, y);
        }
        try {
            if (pass != null && !pass.sceneChoice.equals(scene)) closePass();
            if (pass == null) pass = new StarHarvesterPass(StarHarvesterBackdrop::open, scene);
            if (!scene.harvester()) pass.layout(window.getGuiScaledWidth(), window.getGuiScaledHeight());
            int maxSide = cfg == TERMINAL_BALANCED ? 580 : cfg == WELCOME || cfg == TERMINAL_REFRESH ? 740 : 0;
            float scale = maxSide > 0 ? Math.min(1f, (float) maxSide / Math.max(target.width, target.height)) : 1f;
            pass.draw(cfg, motion, now, Math.max(1, Math.round(target.width * scale)),
                    Math.max(1, Math.round(target.height * scale)), focused, reduced, expanded, opacity);
            return true;
        } catch (IOException | RuntimeException error) {
            if (world != null) worldFailed = true;
            else failed = true;
            closePass();
            LogManager.getLogger("gt_shanhai:loading").warn("Loading backdrop unavailable for {}", scene, error);
            return false;
        }
    }

    private static StarHarvesterSettings welcomeSettings() {
        var cfg = new StarHarvesterSettings();
        cfg.quality = StarHarvesterSettings.Quality.LOW;
        cfg.set(StarHarvesterSettings.Control.FPS, 24);
        cfg.set(StarHarvesterSettings.Control.RING_COUNT, 2);
        cfg.set(StarHarvesterSettings.Control.PARALLAX, 8);
        cfg.set(StarHarvesterSettings.Control.RING_SPEED, 38);
        cfg.set(StarHarvesterSettings.Control.ORBIT, 6);
        cfg.setLayer(StarHarvesterSettings.Layer.SURFACE, 2);
        cfg.setLayer(StarHarvesterSettings.Layer.TRANSPORT, 0);
        cfg.setLayer(StarHarvesterSettings.Layer.FIELD, 0);
        cfg.setLayer(StarHarvesterSettings.Layer.POST, 1);
        return cfg;
    }

    private static StarHarvesterSettings terminalSettings(int fps) {
        var cfg = welcomeSettings();
        cfg.set(StarHarvesterSettings.Control.FPS, fps);
        return cfg;
    }

    private static void refreshBinding(Minecraft mc, long now) {
        if (sourceLevel != mc.level) {
            sourceLevel = mc.level;
            bound = null;
            nextLookup = 0;
        }
        if (mc.level == null || mc.player == null || mc.getConnection() == null) {
            bound = null;
            return;
        }
        var snapshots = StarLifterWorld.installations(mc.level);
        if (bound != null && !snapshots.contains(bound)) {
            bound = null;
            nextLookup = 0;
        }
        if (now < nextLookup) return;
        nextLookup = now + 350_000_000;
        bound = null;
        double nearest = Double.POSITIVE_INFINITY;
        for (var installation : snapshots) {
            if (!installation.isController()) continue;
            String id = installation.name();
            long pos;
            try { pos = Long.parseLong(id, "controller:".length(), id.length(), 10); }
            catch (NumberFormatException malformed) { continue; }
            if (!mc.level.hasChunkAt(BlockPos.of(pos))) continue;
            double distance = mc.player.distanceToSqr(installation.center());
            if (distance < nearest) {
                nearest = distance;
                bound = installation;
            }
        }
    }

    static void releaseIfStartupEnded() {
        if (owner instanceof net.minecraft.client.gui.screens.Overlay && Minecraft.getInstance().getOverlay() == null) release();
    }


    public static void release(Object session) {
        if (owner == session) release();
    }

    static void release() {
        closePass();
        owner = null;
        motion = null;
        sourceLevel = null;
        bound = null;
        nextLookup = 0;
    }

    private static void closePass() {
        if (pass != null) pass.close();
        pass = null;
    }

    private static InputStream open(String path) throws IOException {
        if (resources != null) {
            var resource = resources.getResource(new ResourceLocation("gt_shanhai", path));
            if (resource.isPresent()) return resource.get().open();
        }
        InputStream builtin = StarHarvesterBackdrop.class.getResourceAsStream("/assets/gt_shanhai/" + path);
        if (builtin == null) throw new IOException("Missing Star Harvester resource: " + path);
        return builtin;
    }
}
