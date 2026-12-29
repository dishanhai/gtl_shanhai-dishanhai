package com.dishanhai.gt_shanhai.client.renderer.machine;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.gui.terminal.StellarTerminalVisibility;
import com.dishanhai.gt_shanhai.client.renderer.blackhole.BlackHoleIris;
import com.dishanhai.gt_shanhai.client.renderer.blackhole.BlackHoleLensRenderer;
import com.dishanhai.gt_shanhai.client.renderer.heliolift.HelioliftBlockMask;
import com.dishanhai.gt_shanhai.client.renderer.heliolift.HelioliftMaskTransition;
import com.dishanhai.gt_shanhai.client.time.ShanhaiClientClock;
import com.dishanhai.gt_shanhai.common.machine.foundry.StellarFoundryMachine;
import com.dishanhai.gt_shanhai.common.machine.foundry.StellarFoundryStructure;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.client.renderer.machine.WorkableCasingMachineRenderer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import static org.lwjgl.opengl.GL11.GL_LEQUAL;

/** The world pass stays alive after the terrain mask removes even the controller's block entity. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class StellarFoundryRenderer extends WorkableCasingMachineRenderer {
    private static final Map<BlockPos, Site> SITES = new HashMap<>();
    private static final Matrix4f PROJECTION = new Matrix4f();
    private static ClientLevel owner, deferred;
    private static ShaderInstance surface, corona, starforge, alloy;
    private static StellarFoundryMesh mesh;

    public StellarFoundryRenderer() {
        super(new ResourceLocation("gtceu", "block/casings/solid/machine_casing_robust_tungstensteel"),
                new ResourceLocation(GTDishanhaiMod.MOD_ID, "block/multiblock/stellar_foundry"));
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        StellarFoundryMesh.register(event);
    }

    @SubscribeEvent
    public static void rebake(ModelEvent.BakingCompleted event) {
        release();
    }

    @SubscribeEvent
    public static void shaders(RegisterShadersEvent event) {
        release();
        surface = corona = starforge = alloy = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "foundry_star"), DefaultVertexFormat.POSITION),
                    loaded -> surface = loaded);
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "foundry_alloy"), DefaultVertexFormat.POSITION_TEX_COLOR),
                    loaded -> alloy = loaded);
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "foundry_corona"), DefaultVertexFormat.POSITION),
                    loaded -> corona = loaded);
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "foundry_starforge"), DefaultVertexFormat.PARTICLE),
                    loaded -> starforge = loaded);
        } catch (IOException | RuntimeException failure) {
            GTDishanhaiMod.LOGGER.warn("Cannot load Stellar Foundry shaders", failure);
        }
    }

    public static void track(StellarFoundryMachine machine) {
        var level = Minecraft.getInstance().level;
        if (level == null || machine.getLevel() != level) return;
        if (owner != level) {
            reset();
            owner = level;
        }
        var previous = SITES.get(machine.getPos());
        if (previous != null) {
            if (previous.machine == machine) return;
            previous.restore();
        }
        SITES.put(machine.getPos(), new Site(machine));
    }

    public static void untrack(StellarFoundryMachine machine) {
        var site = SITES.get(machine.getPos());
        if (site == null || site.machine != machine) return;
        site.restore();
        SITES.remove(machine.getPos());
        if (SITES.isEmpty()) reset();
    }

    private static void release() {
        deferred = null;
        SITES.values().forEach(Site::restore);
        if (mesh != null) mesh.close();
        mesh = null;
    }

    private static void reset() {
        release();
        SITES.clear();
        owner = null;
    }

    private static final class Site {
        final StellarFoundryMachine machine;
        final BlockPos controller;
        final Matrix4f view = new Matrix4f();
        final Matrix4f moving = new Matrix4f();
        Direction facing;
        BlockPos center;
        AABB bounds;
        int sockets;
        long portTick;
        boolean visible;

        Site(StellarFoundryMachine machine) {
            this.machine = machine;
            controller = machine.getPos().immutable();
        }

        void restore() {
            visible = false;
            if (facing != null) HelioliftBlockMask.removeGrid(owner, controller);
            facing = null;
        }

        void prepare(RenderLevelStageEvent event) {
            visible = false;
            if (machine.isInValid() || !machine.isFormed()) {
                restore();
                return;
            }
            var front = machine.getFrontFacing();
            if (front != facing) {
                if (mesh == null) mesh = new StellarFoundryMesh();
                facing = front;
                var offset = StellarFoundryStructure.CENTER;
                center = controller.above(offset.getY()).relative(front.getOpposite(), offset.getZ())
                        .relative(front.getClockWise(), offset.getX());
                // Include the corona's ray volume and the low service dock.
                bounds = new AABB(center).inflate(Math.max(StellarFoundryStructure.RADIUS * 1.38, offset.getY() + 2));
                var block = machine.getDefinition().getBlock();
                HelioliftBlockMask.setGrid(owner, controller, front, new HelioliftBlockMask.Grid(
                        StellarFoundryStructure.GRID, StellarFoundryStructure.CONTROLLER,
                        code -> StellarFoundryStructure.modelBlocks((char) code, block)));
                portTick = Long.MIN_VALUE;
            }
            if (!event.getFrustum().isVisible(bounds) || !HelioliftMaskTransition.ready(owner, controller)) return;
            long tick = owner.getGameTime();
            if (tick >= portTick) {
                // Three bits per port. Labels follow the real GT abilities, including replacements at the same cell.
                sockets = 0;
                for (int x = -5; x <= 5; x++) {
                    if (x == 0) continue;
                    var pos = controller.relative(front.getClockWise(), x);
                    var chunk = owner.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
                    if (chunk != null) {
                        var part = chunk.getBlockState(pos).getBlock();
                        sockets |= role(part) << (3 * (x < 0 ? x + 5 : x + 4));
                    }
                }
                portTick = tick + 10;
            }
            var eye = event.getCamera().getPosition();
            view.set(event.getPoseStack().last().pose())
                    .translate((float) (center.getX() + .5 - eye.x), (float) (center.getY() + .5 - eye.y),
                            (float) (center.getZ() + .5 - eye.z))
                    .rotateY((180 - front.toYRot()) * Mth.DEG_TO_RAD);
            visible = true;
        }

        private static int role(Block block) {
            if (PartAbility.IMPORT_ITEMS.isApplicable(block)) return 1;
            if (PartAbility.EXPORT_ITEMS.isApplicable(block)) return 2;
            if (PartAbility.IMPORT_FLUIDS.isApplicable(block)) return 3;
            if (PartAbility.INPUT_ENERGY.isApplicable(block)) return 4;
            if (PartAbility.MAINTENANCE.isApplicable(block)) return 5;
            return 0;
        }
    }

    @Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
    public static final class World {
        @SubscribeEvent
        public static void unload(LevelEvent.Unload event) {
            if (event.getLevel() == owner) reset();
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
            if (owner == null || SITES.isEmpty() || surface == null || corona == null
                    || starforge == null || alloy == null) return;
            var game = Minecraft.getInstance();
            if (owner != game.level) return;
            if (stage == RenderLevelStageEvent.Stage.AFTER_LEVEL && deferred != owner) return;
            deferred = null;
            try (var ignored = new OrbitMeshState(true)) {
                if (stage == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
                    if (HelioliftMaskTransition.terrainSuspended(owner)) {
                        SITES.values().forEach(Site::restore);
                        return;
                    }
                    boolean visible = false;
                    for (var site : SITES.values()) {
                        site.prepare(event);
                        visible |= site.visible;
                    }
                    if (!visible || StellarTerminalVisibility.coversWorld()) return;
                    PROJECTION.set(event.getProjectionMatrix());
                    if (BlackHoleIris.update(BlackHoleLensRenderer.upcomingFrameSerial())) {
                        deferred = owner;
                        return;
                    }
                } else {
                    game.getMainRenderTarget().bindWrite(false);
                }
                boolean reduced = UiPreferences.configured().reducedMotion();
                float ticks = reduced ? 0 : Math.floorMod(owner.getGameTime(), 24000)
                        + (ShanhaiClientClock.frozen() ? 0 : event.getPartialTick());
                try {
                    for (var site : SITES.values()) if (site.visible) drawSite(site, ticks);
                } finally {
                    VertexBuffer.unbind();
                }
            } catch (RuntimeException | LinkageError failure) {
                surface = corona = starforge = alloy = null;
                release();
                GTDishanhaiMod.LOGGER.error("Stellar Foundry model disabled until resource reload", failure);
            }
        }
    }

    private static void drawSite(Site site, float ticks) {
        drawModel(mesh, site.view, PROJECTION, site.moving, ticks, site.machine.getRecipeLogic().isWorking(),
                site.sockets, true, true);
    }

    /** Baked chambers and a working light cycle for the loading target. */
    public static final class Loading implements AutoCloseable {
        private final Matrix4f sphere = new Matrix4f();
        private StellarFoundryMesh model;

        public float radius() {
            return Math.max(StellarFoundryStructure.RADIUS * 1.4f, StellarFoundryStructure.CENTER.getY() + 5);
        }

        public void draw(Matrix4f view, Matrix4f projection, float ticks, boolean structure, boolean star) {
            if (surface == null || corona == null || starforge == null || alloy == null)
                throw new IllegalStateException("Stellar Foundry loading shaders unavailable");
            try (var ignored = new OrbitMeshState(true)) {
                if (model == null) model = new StellarFoundryMesh();
                try {
                    drawModel(model, view, projection, sphere, ticks, true, 0, structure, star);
                } finally {
                    VertexBuffer.unbind();
                }
            }
        }

        @Override public void close() {
            if (model != null) model.close();
            model = null;
        }
    }

    private static void drawModel(StellarFoundryMesh mesh, Matrix4f model, Matrix4f projection, Matrix4f sphere,
                                  float ticks, boolean working, int sockets, boolean structure, boolean star) {
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        if (star) {
            sphere.set(model).scale(StellarFoundryStructure.RADIUS);
            draw(mesh.star, sphere, projection, surface, ticks, working);
            // Draw the analytic halo behind the chambers to keep their silhouettes intact.
            RenderSystem.depthMask(false);
            RenderSystem.enableBlend();
            draw(mesh.star, sphere, projection, corona, ticks, working);
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
        }
        if (structure) {
            starforge.safeGetUniform("StarRadius").set(StellarFoundryStructure.RADIUS);
            starforge.setSampler("DiffuseMap", mesh.diffuse);
            starforge.setSampler("NormalMap", mesh.normal);
            starforge.setSampler("SpecularMap", mesh.specular);
            draw(mesh.frame, model, projection, starforge, ticks, working);
            alloy.safeGetUniform("Sockets").set(sockets);
            draw(mesh.dock, model, projection, alloy, ticks, working);
        }
    }

    private static void draw(VertexBuffer part, Matrix4f model, Matrix4f projection,
                             ShaderInstance shader, float ticks, boolean working) {
        shader.safeGetUniform("Phase").set(ticks * (Mth.TWO_PI / 24000f));
        shader.safeGetUniform("Working").set(working ? 1f : 0f);
        part.bind();
        part.drawWithShader(model, projection, shader);
    }

}
