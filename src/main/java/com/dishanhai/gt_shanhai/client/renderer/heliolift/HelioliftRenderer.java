package com.dishanhai.gt_shanhai.client.renderer.heliolift;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftWorldArt;
import com.dishanhai.gt_shanhai.client.gui.terminal.StellarTerminalVisibility;
import com.dishanhai.gt_shanhai.client.renderer.blackhole.BlackHoleIris;
import com.dishanhai.gt_shanhai.client.renderer.blackhole.BlackHoleLensRenderer;
import com.dishanhai.gt_shanhai.client.renderer.machine.OrbitMeshState;
import com.dishanhai.gt_shanhai.client.time.ShanhaiClientClock;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import static org.lwjgl.opengl.GL11.GL_LEQUAL;

/** One terminal-quality model per formed GT structure. Raw block geometry stays available for repairs. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class HelioliftRenderer {
    private static final Map<BlockPos, Site> SITES = new HashMap<>();
    private static final Matrix4f PROJECTION = new Matrix4f();
    private static ClientLevel owner, deferred;
    private static ShaderInstance shader;
    private static HelioliftWorldArt art;
    private static HelioliftDockMesh miniatureDock;
    private static boolean miniatureDockFailed;

    private HelioliftRenderer() {}

    private static final class Site {
        final HelioliftLayout layout;
        final BlockPos center, anchor;
        final AABB bounds;
        final Matrix4f view = new Matrix4f();
        HelioliftDockMesh dock;
        boolean submitted, hidden;

        Site(BlockPos center, HelioliftLayout layout) {
            this.layout = layout;
            this.center = center;
            anchor = center.offset(layout.anchor());
            // Include the tips, the equatorial rails and the halo. Always pivot at the actual star.
            bounds = new AABB(center).inflate(Math.max(layout.buildWidth(), layout.buildDepth()) * .5 + 10);
        }

        void showBlocks() {
            if (hidden) HelioliftBlockMask.remove(owner, anchor);
            hidden = false;
        }

        void drawDock(ClientLevel level, float seconds) {
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL_LEQUAL);
            RenderSystem.depthMask(true);
            RenderSystem.disableCull();
            RenderSystem.disableBlend();
            if (dock == null) dock = new HelioliftDockMesh(layout);
            dock.draw(level, center, view, PROJECTION, shader, seconds);
        }

        void release() {
            if (dock != null) dock.close();
            dock = null;
            hidden = submitted = false;
        }
    }

    /** Opening a local survey may require the layout before the polar chunk enters view. */
    public static Map<BlockPos, HelioliftLayout> tracked(ClientLevel level) {
        if (level != owner || Minecraft.getInstance().level != level || SITES.isEmpty()) return Map.of();
        var result = new HashMap<BlockPos, HelioliftLayout>(SITES.size());
        SITES.forEach((center, site) -> result.put(center, site.layout));
        return Map.copyOf(result);
    }

    public static void update(Connection connection, ResourceLocation dimension, BlockPos center,
                              @Nullable HelioliftLayout layout) {
        var game = Minecraft.getInstance();
        var level = game.level;
        if (level == null || game.getConnection() == null || game.getConnection().getConnection() != connection
                || !level.dimension().location().equals(dimension) || level.isOutsideBuildHeight(center)) return;
        if (owner != level) {
            reset();
            owner = level;
        }
        var previous = SITES.get(center);
        if (previous != null && previous.layout == layout) return;
        var next = layout != null && layout.inWorld(center) ? new Site(center, layout) : null;
        if (previous != null) {
            if (previous.hidden && next != null && previous.anchor.equals(next.anchor)
                    && !HelioliftMaskTransition.terrainSuspended(level)) {
                HelioliftBlockMask.set(level, next.anchor, next.layout);
                next.hidden = true;
            } else previous.showBlocks();
            previous.release();
            SITES.remove(center);
        }
        if (next != null) SITES.put(center, next);
        if (SITES.isEmpty()) freeGraphics();
    }

    @SubscribeEvent
    public static void shaders(RegisterShadersEvent event) {
        // Keep server formation messages through F3+T, discard only objects from the old context.
        freeGraphics();
        shader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(GTDishanhaiMod.MOD_ID, "heliolift"),
                    DefaultVertexFormat.POSITION_COLOR_TEX), program -> shader = program);
        } catch (IOException | RuntimeException error) {
            GTDishanhaiMod.LOGGER.warn("Heliolift shader unavailable, keeping assembled blocks", error);
        }
    }

    private static void freeGraphics() {
        deferred = null;
        if (owner != null) HelioliftBlockMask.clear(owner);
        SITES.values().forEach(Site::release);
        if (miniatureDock != null) miniatureDock.close();
        miniatureDock = null;
        miniatureDockFailed = false;
        if (art != null) art.close();
        art = null;
    }

    private static void reset() {
        freeGraphics();
        SITES.clear();
        owner = null;
    }

    static boolean visible(AABB bounds, Frustum frustum) {
        // Formation messages already limit the sites to watched chunks. Altitude does not
        // change that set, and the real camera's far plane can extend well beyond 512 blocks.
        return frustum.isVisible(bounds);
    }

    private static boolean prepare(RenderLevelStageEvent event) {
        if (SITES.isEmpty() || StellarTerminalVisibility.coversWorld()) return false;
        Vec3 eye = event.getCamera().getPosition();
        boolean any = false;
        for (var site : SITES.values()) {
            site.submitted = false;
            if (!visible(site.bounds, event.getFrustum())) continue;
            var center = site.bounds.getCenter();
            site.view.set(event.getPoseStack().last().pose()).translate(
                    (float) (center.x - eye.x), (float) (center.y - eye.y), (float) (center.z - eye.z));
            site.submitted = true;
            any = true;
        }
        if (any) PROJECTION.set(event.getProjectionMatrix());
        return any;
    }

    @Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
    public static final class World {
        @SubscribeEvent
        public static void unload(LevelEvent.Unload event) {
            if (event.getLevel() == owner) reset();
            else if (owner == null && event.getLevel() instanceof ClientLevel && art != null) freeGraphics();
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void outline(RenderHighlightEvent.Block event) {
            if (owner != null && owner == Minecraft.getInstance().level
                    && HelioliftBlockMask.hidden(owner, event.getTarget().getBlockPos())) event.setCanceled(true);
        }

        @SubscribeEvent
        public static void render(RenderLevelStageEvent event) {
            var stage = event.getStage();
            if (stage != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES
                    && stage != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
            if (shader == null || owner == null) return;
            var game = Minecraft.getInstance();
            if (stage == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
                deferred = null;
                if (game.level != owner || !prepare(event)) return;
                // Shader packs own the target until composite. Preserve the original camera matrices.
                if (BlackHoleIris.update(BlackHoleLensRenderer.upcomingFrameSerial())) {
                    deferred = game.level;
                    return;
                }
            } else {
                var pending = deferred;
                deferred = null;
                if (pending == null || pending != game.level || pending != owner) return;
                game.getMainRenderTarget().bindWrite(false);
            }
            try (var ignored = new OrbitMeshState()) {
                try {
                    float seconds = UiPreferences.configured().reducedMotion() ? 0f :
                            (Math.floorMod(owner.getGameTime(), 72_000) +
                                    (ShanhaiClientClock.frozen() ? 0 : event.getPartialTick())) * .05f;
                    draw(owner, seconds);
                } finally {
                    VertexBuffer.unbind();
                }
            } catch (RuntimeException error) {
                shader = null;
                freeGraphics();
                GTDishanhaiMod.LOGGER.error("Heliolift model disabled until resource reload", error);
            }
        }
    }

    // One shared target serves every site. Losing depth during either preparation or
    // composition must also restore the masks of stations later in the draw order.
    private static void failedFrame(ClientLevel level) {
        if (art.requiresReload()) {
            shader = null;
            freeGraphics();
        } else {
            HelioliftBlockMask.clear(level);
            for (var current : SITES.values()) current.hidden = false;
        }
    }

    static boolean drawMiniature(Matrix4f view, Matrix4f projection, float scale, float seconds) {
        // A shader pack owns the G-buffer during the block entity pass. Use the baked
        // projection there instead of writing a single color attachment into it.
        if (shader == null || miniatureDockFailed || BlackHoleIris.update(BlackHoleLensRenderer.upcomingFrameSerial())) {
            return false;
        }
        if (art == null) art = new HelioliftWorldArt();
        if (!art.drawMiniature(view, projection, scale, seconds)) return false;
        try (var ignored = new OrbitMeshState()) {
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL_LEQUAL);
            RenderSystem.depthMask(true);
            RenderSystem.disableCull();
            RenderSystem.disableBlend();
            if (miniatureDock == null) miniatureDock = new HelioliftDockMesh(HelioliftLayout.expanded());
            miniatureDock.draw(new Matrix4f(view).scale(scale), projection, shader, seconds);
        } catch (RuntimeException error) {
            miniatureDockFailed = true;
            GTDishanhaiMod.LOGGER.warn("Heliolift display dock unavailable, switching to the baked projection", error);
            // The optical shell is already on screen. Switch on the next frame to avoid two shells.
        }
        return true;
    }

    /** Holds the temporary loading model independently of world sites and miniatures. */
    public static final class Loading implements AutoCloseable {
        private final HelioliftLayout layout = HelioliftLayout.expanded();
        private final HelioliftWorldArt art = new HelioliftWorldArt();
        private final HelioliftDockMesh dock = new HelioliftDockMesh(layout);

        public float radius() {
            return .5f * Math.max(layout.buildWidth(), layout.buildDepth()) + 5;
        }

        public void draw(Matrix4f view, Matrix4f projection, float seconds, boolean structure, boolean surface,
                         boolean streams) {
            try (var ignored = new OrbitMeshState()) {
                RenderSystem.enableDepthTest();
                RenderSystem.depthFunc(GL_LEQUAL);
                RenderSystem.depthMask(true);
                RenderSystem.disableCull();
                RenderSystem.disableBlend();
                if (structure) {
                    if (shader == null) throw new IllegalStateException("Heliolift dock shader unavailable");
                    dock.draw(view, projection, shader, seconds);
                }
                art.drawLoading(layout, view, projection, seconds, structure, surface, streams);
            } catch (IOException error) {
                throw new IllegalStateException("Heliolift loading resources unavailable", error);
            }
        }

        @Override public void close() {
            dock.close();
            art.close();
        }
    }

    private static void draw(ClientLevel level, float seconds) {
        // A renderer reset can temporarily drop the old section manager before it drops the world.
        // Restore the blocks here, then republish against the next live manager.
        if (HelioliftMaskTransition.terrainSuspended(level)) {
            HelioliftBlockMask.clear(level);
            for (var site : SITES.values()) site.hidden = false;
            return;
        }
        if (art == null) art = new HelioliftWorldArt();
        for (Site site : SITES.values()) {
            if (!site.submitted) continue;
            site.submitted = false;
            if (!site.hidden) {
                if (!art.prepare()) {
                    failedFrame(level);
                    return;
                }
                HelioliftBlockMask.set(level, site.anchor, site.layout);
                site.hidden = true;
            }
            // The terrain pass ran before this event. Never overlay a still-visible pre-mask VBO.
            if (!HelioliftMaskTransition.ready(level, site.anchor)) continue;
            // GT requires every single optical path to be clear. An obstruction invalidates the
            // structure, even if that part of the station is outside this client's chunk radius.
            int channels = (1 << site.layout.beams().size()) - 1;
            if (!art.draw(site.layout, site.view, PROJECTION, seconds, channels, () -> site.drawDock(level, seconds))) {
                failedFrame(level);
                return;
            }
        }
    }
}
