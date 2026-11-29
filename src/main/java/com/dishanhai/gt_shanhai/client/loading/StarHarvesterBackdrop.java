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
import java.util.Locale;

import static org.lwjgl.glfw.GLFW.*;

/** Owns the session clock and GL resources for the loading and announcement backgrounds. */
@Mod.EventBusSubscriber(modid = "gt_shanhai", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class StarHarvesterBackdrop {
    private static StarHarvesterPass pass;
    private static StarHarvesterMotion motion;
    private static ResourceManager resources;
    private static Object owner;
    private static ClientLevel sourceLevel;
    private static StarLifterInstallation bound;
    private static long nextLookup;
    private static boolean failed, keySkip, keyPause, liveAvailable, demo;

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
        failed = false;
    }

    static boolean draw(Object session, boolean reduced, boolean expanded, float opacity) {
        return draw(session, reduced, expanded, opacity, false);
    }

    /** Draws the same backdrop behind the startup announcement, regardless of the loading theme. */
    public static boolean drawAnnouncement(Object session) {
        return draw(session, ShanhaiLoadingPreferences.reduceMotion(), false, 1, true);
    }

    private static boolean draw(Object session, boolean reduced, boolean expanded, float opacity, boolean announcement) {
        var cfg = ShanhaiLoadingPreferences.background();
        if (!announcement && cfg.theme != StarHarvesterSettings.Theme.STAR_HARVESTER) {
            release();
            return false;
        }
        var mc = Minecraft.getInstance();
        var target = mc.getMainRenderTarget();
        if (target == null || target.width < 1 || target.height < 1 || failed) return false;
        if (owner != session || motion == null) {
            owner = session;
            motion = new StarHarvesterMotion();
            motion.skipped = announcement;
            keySkip = keyPause = false;
        }

        boolean focused = mc.isWindowActive();
        long now = System.nanoTime();
        var window = mc.getWindow();
        long handle = window.getWindow();
        if (focused) {
            boolean skip = glfwGetKey(handle, GLFW_KEY_F8) == GLFW_PRESS;
            boolean pause = glfwGetKey(handle, GLFW_KEY_F9) == GLFW_PRESS;
            if (skip && !keySkip) motion.skipped = true;
            if (pause && !keyPause && !motion.skipped) motion.paused = !motion.paused;
            keySkip = skip;
            keyPause = pause;
        }
        demo = cfg.source == StarHarvesterSettings.Source.DEMO;
        if (!demo) refreshBinding(mc, now);
        var device = demo || bound == null ? null : bound.visual();
        liveAvailable = device != null;
        StarHarvesterMotion.State state = null;
        float power = 0, reserve = 1;
        if (liveAvailable) {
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
        motion.update(now, cfg, state, power, reserve, focused, reduced, x, y);
        try {
            if (pass == null) pass = new StarHarvesterPass(StarHarvesterBackdrop::open);
            pass.draw(cfg, motion, now, target.width, target.height, focused, reduced, expanded, opacity);
            return true;
        } catch (IOException | RuntimeException error) {
            failed = true;
            closePass();
            LogManager.getLogger("gt_shanhai:loading").warn("Star Harvester backdrop unavailable", error);
            return false;
        }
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

    static float brand() { return motion == null ? 0 : motion.brand; }

    static String caption() {
        if (motion == null || !demo && !liveAvailable) return ShanhaiLoadingText.text("harvester.no_device");
        String state = ShanhaiLoadingText.text("harvester.state." + motion.state.name().toLowerCase(Locale.ROOT));
        return ShanhaiLoadingText.text(demo ? "harvester.demo" : "harvester.live", state);
    }

    static void releaseIfStartupEnded() {
        if (owner instanceof net.minecraft.client.gui.screens.Overlay && Minecraft.getInstance().getOverlay() == null) release();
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
