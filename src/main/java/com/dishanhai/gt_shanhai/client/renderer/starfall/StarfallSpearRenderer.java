package com.dishanhai.gt_shanhai.client.renderer.starfall;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.machine.OrbitMeshState;
import com.dishanhai.gt_shanhai.client.time.ShanhaiClientClock;
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearMachine;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.client.renderer.machine.MachineRenderer;
import com.gtladd.gtladditions.client.render.machine.MachineRenderBox;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.io.IOException;

import static com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearLayout.*;

/** One model shared by all formed controllers. The ordinary GT cube remains available for interaction. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class StarfallSpearRenderer extends MachineRenderer implements MachineRenderBox {
    private static final StarfallSpearOptics OPTICS = new StarfallSpearOptics();
    private static ShaderInstance metal, light;
    private static StarfallSpearMesh mesh;

    public StarfallSpearRenderer() {
        super(new ResourceLocation(GTDishanhaiMod.MOD_ID, "block/starfall_spear"));
    }

    @SubscribeEvent
    public static void registerShaders(RegisterShadersEvent event) {
        metal = light = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "starfall_spear"),
                    DefaultVertexFormat.POSITION_COLOR_TEX), shader -> metal = shader);
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "starfall_light"),
                    DefaultVertexFormat.POSITION_COLOR_TEX), shader -> light = shader);
        } catch (IOException | RuntimeException error) {
            GTDishanhaiMod.LOGGER.error("Starfall Spear shaders unavailable, retaining construction blocks", error);
        }
    }

    @SubscribeEvent
    public static void reload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new SimplePreparableReloadListener<StarfallSpearMesh>() {
            @Override protected StarfallSpearMesh prepare(ResourceManager resources, ProfilerFiller profiler) {
                try {
                    return StarfallSpearMesh.load(resources);
                } catch (IOException | RuntimeException error) {
                    GTDishanhaiMod.LOGGER.error("Cannot read Starfall Spear assembly", error);
                    return null;
                }
            }

            @Override protected void apply(StarfallSpearMesh next, ResourceManager resources, ProfilerFiller profiler) {
                release();
                mesh = next;
            }
        });
    }

    @Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
    public static final class World {
        @SubscribeEvent
        public static void unload(LevelEvent.Unload event) {
            if (event.getLevel() instanceof ClientLevel) Minecraft.getInstance().execute(StarfallSpearRenderer::release);
        }
    }

    private static void release() {
        StarfallSpearMiniatureRenderer.release();
        StarfallSpearShell.clear();
        if (mesh != null) mesh.close();
        OPTICS.close();
    }

    @Override public boolean hasTESR(BlockEntity entity) { return true; }
    @Override public boolean isGlobalRenderer(BlockEntity entity) { return true; }
    @Override public int getViewDistance() { return StarfallSpearShell.VIEW_DISTANCE; }

    @Override
    public AABB renderBox(BlockEntity entity) {
        var pos = entity.getBlockPos();
        if (!(entity instanceof IMachineBlockEntity holder)
                || !(holder.getMetaMachine() instanceof StarfallSpearMachine machine) || !machine.isFormed())
            return new AABB(pos);
        var front = machine.getFrontFacing();
        var right = front.getClockWise();
        // Conservative envelope includes the far gate flash and the outboard obelisk tips.
        var mid = Vec3.atCenterOf(pos).relative(front, -CENTER_Z).add(0, CENTER_Y, 0)
                .relative(right, (WIDTH - 1) * .5 - CONTROL_X);
        return right.getAxis() == Direction.Axis.X
                ? AABB.ofSize(mid, WIDTH + 64, HEIGHT + 12, DEPTH + 12)
                : AABB.ofSize(mid, DEPTH + 12, HEIGHT + 12, WIDTH + 64);
    }

    static Matrix4f model(Matrix4f pose, Direction front) {
        var right = front.getClockWise();
        var back = front.getOpposite();
        return new Matrix4f(pose).translate(.5f, .5f, .5f)
                .mul(new Matrix4f(right.getStepX(), 0, right.getStepZ(), 0, 0, 1, 0, 0,
                        back.getStepX(), 0, back.getStepZ(), 0, 0, 0, 0, 1))
                .translate(0, CENTER_Y, CENTER_Z).scale(SCALE);
    }

    @Override
    public void render(BlockEntity entity, float partialTick, PoseStack poses, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        var game = Minecraft.getInstance();
        if (!(entity.getLevel() instanceof ClientLevel level) || level != game.level
                || !(entity instanceof IMachineBlockEntity holder)
                || !(holder.getMetaMachine() instanceof StarfallSpearMachine machine)) return;
        var pos = entity.getBlockPos();
        var front = machine.getFrontFacing();
        if (!machine.isFormed() || !front.getAxis().isHorizontal() || !ready()
                || !pos.closerToCenterThan(game.gameRenderer.getMainCamera().getPosition(), getViewDistance())) {
            StarfallSpearShell.display(level, pos, front, false);
            return;
        }
        var pose = model(poses.last().pose(), front);
        var projection = RenderSystem.getProjectionMatrix();
        var frame = StarfallSpearOptics.frame(level.getGameTime(), ShanhaiClientClock.frozen() ? 0 : partialTick,
                machine.pulseStartTick(), UiPreferences.configured().reducedMotion(),
                machine.stellarSpectrum(), machine.chargePermille(), machine.chargedTargets(),
                StarfallSpearShell.rotor(level, pos));
        try {
            draw(pose, projection, frame, level.getMaxLocalRawBrightness(pos.relative(front)) / 15f);
        } catch (RuntimeException error) {
            GTDishanhaiMod.LOGGER.error("Starfall Spear draw failed, restoring construction blocks", error);
            release();
            mesh = null;
            return;
        }
        StarfallSpearShell.display(level, pos, front, true);
    }

    static boolean ready() {
        return mesh != null && metal != null && light != null;
    }

    /** Uses the resource-reload geometry and the miniature's rehearsal clock in a loading target. */
    public static final class Loading implements AutoCloseable {
        private final StarfallSpearOptics optics = new StarfallSpearOptics();
        private StarfallSpearMesh model;

        public void draw(Matrix4f view, Matrix4f projection, double ticks, boolean reduced,
                         boolean structure, boolean star, boolean beam) {
            if (!ready()) throw new IllegalStateException("Starfall Spear loading resources unavailable");
            if (model == null) model = new StarfallSpearMesh(mesh);
            var frame = StarfallSpearMiniatureRenderer.frame(ticks, reduced);
            drawModel(model, optics, view, projection, frame, .88f, structure, star, beam);
        }

        @Override public void close() {
            if (model != null) model.close();
            model = null;
            optics.close();
        }
    }

    /** Shared local-space pass. Only the full-size controller manages construction block visibility. */
    static void draw(Matrix4f pose, Matrix4f projection, StarfallSpearOptics.Frame frame, float ambient) {
        drawModel(mesh, OPTICS, pose, projection, frame, ambient, true, true, true);
    }

    private static void drawModel(StarfallSpearMesh model, StarfallSpearOptics optics, Matrix4f pose,
                                  Matrix4f projection, StarfallSpearOptics.Frame frame, float ambient,
                                  boolean structure, boolean star, boolean beam) {
        try (var ignored = new OrbitMeshState()) {
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.disableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            frame.uniforms(metal);
            metal.safeGetUniform("OrbitAdvance").set(frame.advance());
            metal.safeGetUniform("Ambient").set(ambient);
            if (structure) model.draw(pose, projection, metal);
            if (star) {
                optics.drawStar(pose, projection, metal);
                RenderSystem.depthMask(false);
                RenderSystem.enableBlend();
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                frame.uniforms(light);
                if (!beam) {
                    light.safeGetUniform("Pulse").set(frame.time(), 0, 0, 0);
                }
                optics.drawLight(pose, projection, light);
            }
        }
    }
}
