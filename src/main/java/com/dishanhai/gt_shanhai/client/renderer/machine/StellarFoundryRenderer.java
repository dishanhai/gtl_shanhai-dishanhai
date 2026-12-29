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
    private static ShaderInstance alloy, surface, corona;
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
        alloy = surface = corona = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "foundry_alloy"), DefaultVertexFormat.POSITION_TEX_COLOR),
                    loaded -> alloy = loaded);
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "foundry_star"), DefaultVertexFormat.POSITION),
                    loaded -> surface = loaded);
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "foundry_corona"), DefaultVertexFormat.POSITION),
                    loaded -> corona = loaded);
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
                bounds = new AABB(center).inflate(Math.max(StellarFoundryStructure.RADIUS * 1.38, offset.getY() + 4));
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
            if (owner == null || SITES.isEmpty() || alloy == null || surface == null || corona == null) return;
            var game = Minecraft.getInstance();
            if (owner != game.level) return;
            if (stage == RenderLevelStageEvent.Stage.AFTER_LEVEL && deferred != owner) return;
            deferred = null;
            try (var ignored = new OrbitMeshState()) {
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
                    for (var site : SITES.values()) if (site.visible) drawSite(site, ticks, reduced);
                } finally {
                    VertexBuffer.unbind();
                }
            } catch (RuntimeException | LinkageError failure) {
                alloy = null;
                release();
                GTDishanhaiMod.LOGGER.error("Stellar Foundry model disabled until resource reload", failure);
            }
        }
    }

    private static void drawSite(Site site, float ticks, boolean reduced) {
        boolean working = site.machine.getRecipeLogic().isWorking();
        var model = site.view;
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        var pose = site.moving;
        draw(mesh.star, pose.set(model).scale(StellarFoundryStructure.RADIUS), surface, ticks, working);
        alloy.safeGetUniform("Sockets").set(site.sockets);
        alloy.safeGetUniform("Temper").set(0f);
        draw(mesh.frame, model, alloy, ticks, working);
        float cycle = reduced ? .5f : (ticks % 40) / 40;
        float descent = working ? 1.61f * (ease((cycle - .27f) / .19f) - ease((cycle - .54f) / .19f)) : 0;
        draw(mesh.ram, pose.set(model).translate(0, -descent, 0), alloy, ticks, working);
        // Anchor the cylinder heads to the crossbeam and their other ends to the moving ram.
        pose.set(model).mul(mesh.deck).translate(0, 3.84f, 0).scale(1, 3.84f - 3.612f + descent, 1);
        draw(mesh.pistons, pose, alloy, ticks, working);
        draw(mesh.rotor, pose.set(model).rotateY(working ? cycle * Mth.TWO_PI / 12 : 0), alloy, ticks, working);
        if (working) {
            float travel = 4.65f * (ease(cycle / .27f) + ease((cycle - .73f) / .27f) - 1);
            // The bottom stays tangent to the rollers. Preserve volume when the die flattens the billet.
            float height = cycle >= .5f ? .48f : Math.min(.68f, 2.69f - descent - .60f);
            float spread = Mth.sqrt(.48f / height);
            pose.set(model).mul(mesh.deck).translate(travel, .60f, 0).scale(spread, height / .48f, spread);
            alloy.safeGetUniform("Temper").set(ease((cycle - .53f) / .42f));
            draw(mesh.billet, pose, alloy, ticks, true);
        }
        var sphere = pose.set(model).scale(StellarFoundryStructure.RADIUS);
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        draw(mesh.star, sphere, corona, ticks, working);
    }

    private static void draw(VertexBuffer part, Matrix4f model, ShaderInstance shader, float ticks, boolean working) {
        shader.safeGetUniform("Phase").set(ticks * (Mth.TWO_PI / 24000f));
        shader.safeGetUniform("Working").set(working ? 1f : 0f);
        part.bind();
        part.drawWithShader(model, PROJECTION, shader);
    }

    private static float ease(float value) {
        float t = Mth.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
