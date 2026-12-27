package com.dishanhai.gt_shanhai.client.renderer.heliolift;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.gui.terminal.StellarTerminalVisibility;
import com.dishanhai.gt_shanhai.client.renderer.blackhole.BlackHoleIris;
import com.dishanhai.gt_shanhai.client.renderer.blackhole.BlackHoleLensRenderer;
import com.dishanhai.gt_shanhai.client.renderer.machine.OrbitMeshState;
import com.dishanhai.gt_shanhai.client.time.ShanhaiClientClock;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAnchorEntity;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftBlocks;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.io.IOException;
import java.util.IdentityHashMap;
import java.util.Map;

import static org.lwjgl.opengl.GL11.*;

/** One polar lens submits the entire optical assembly, even when the lens itself is outside the view. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class HelioliftRenderer implements BlockEntityRenderer<HelioliftAnchorEntity> {
    private static final Map<HelioliftAnchorEntity, Site> SITES = new IdentityHashMap<>();
    private static ShaderInstance shader;

    private static final class Site {
        final HelioliftLightMesh mesh;
        final Matrix4f view = new Matrix4f(), projection = new Matrix4f();
        boolean submitted;

        Site(HelioliftAnchorEntity anchor, HelioliftLayout layout) {
            mesh = new HelioliftLightMesh(layout, anchor.getBlockPos());
        }
    }

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(HelioliftBlocks.ANCHOR.get(), context -> new HelioliftRenderer());
    }

    @SubscribeEvent
    public static void shaders(RegisterShadersEvent event) {
        release();
        shader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(GTDishanhaiMod.MOD_ID, "heliolift"),
                    DefaultVertexFormat.POSITION_COLOR_TEX),
                    program -> shader = program);
        } catch (IOException | RuntimeException error) {
            GTDishanhaiMod.LOGGER.warn("Heliolift shader unavailable, keeping assembled blocks", error);
        }
    }

    private static void release() {
        SITES.values().forEach(site -> site.mesh.close());
        SITES.clear();
    }

    @Override public boolean shouldRenderOffScreen(HelioliftAnchorEntity anchor) { return true; }
    @Override public int getViewDistance() { return 512; }

    @Override
    public void render(HelioliftAnchorEntity anchor, float partial, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        if (shader == null || anchor.getLevel() != Minecraft.getInstance().level || !anchor.mounted()) return;
        HelioliftLayout layout = anchor.layout();
        if (layout == null) return;
        Site site = SITES.get(anchor);
        if (site == null || site.mesh.layout != layout) {
            if (site != null) site.mesh.close();
            site = new Site(anchor, layout);
            SITES.put(anchor, site);
        }
        var offset = layout.anchor();
        site.view.set(RenderSystem.getModelViewMatrix()).mul(pose.last().pose())
                .translate(.5f - offset.getX(), .5f - offset.getY(), .5f - offset.getZ());
        site.projection.set(RenderSystem.getProjectionMatrix());
        site.submitted = true;
    }

    @Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
    public static final class World {
        @SubscribeEvent
        public static void unload(LevelEvent.Unload event) {
            if (event.getLevel() instanceof ClientLevel level) {
                SITES.entrySet().removeIf(entry -> {
                    if (entry.getKey().getLevel() != level) return false;
                    entry.getValue().mesh.close();
                    return true;
                });
            }
        }

        @SubscribeEvent
        public static void render(RenderLevelStageEvent event) {
            if (SITES.isEmpty() || shader == null) return;
            var stage = event.getStage();
            if (stage != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES
                    && stage != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
            boolean deferred = BlackHoleIris.update(BlackHoleLensRenderer.upcomingFrameSerial());
            if (deferred != (stage == RenderLevelStageEvent.Stage.AFTER_LEVEL)) return;
            var game = Minecraft.getInstance();
            boolean visible = false;
            boolean covered = StellarTerminalVisibility.coversWorld();
            for (var it = SITES.entrySet().iterator(); it.hasNext();) {
                var entry = it.next();
                var anchor = entry.getKey();
                var site = entry.getValue();
                if (anchor.getLevel() != game.level || !anchor.mounted() || anchor.layout() != site.mesh.layout) {
                    site.mesh.close();
                    it.remove();
                    continue;
                }
                site.submitted &= !covered && event.getFrustum().isVisible(anchor.getRenderBoundingBox());
                visible |= site.submitted;
            }
            if (!visible || game.level == null) return;
            // A pack owns the framebuffer until its composite. Use the matrices captured by the block entity.
            if (deferred) game.getMainRenderTarget().bindWrite(false);
            try (var ignored = new OrbitMeshState()) {
                try {
                    draw(game.level, event.getPartialTick());
                } finally {
                    VertexBuffer.unbind();
                }
            } catch (RuntimeException error) {
                shader = null;
                release();
                GTDishanhaiMod.LOGGER.error("Heliolift optics disabled until resource reload", error);
            }
        }
    }

    private static void draw(ClientLevel level, float partial) {
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL_LEQUAL);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GL_ONE, GL_ONE_MINUS_SRC_ALPHA, GL_ZERO, GL_ONE);
        var settings = UiPreferences.configured();
        shader.safeGetUniform("HelioPhase").set(HelioliftOptics.phase(level.getGameTime(),
                ShanhaiClientClock.frozen() ? 0 : partial, settings.reducedMotion()));
        shader.safeGetUniform("Gain").set(settings.highContrast() ? .4f : 1f);
        boolean sky = level.dimensionType().hasSkyLight()
                && level.effects().skyType() == DimensionSpecialEffects.SkyType.NORMAL;
        shader.safeGetUniform("Daylight").set(HelioliftOptics.daylight(sky, level.getSkyDarken(partial)));
        var tint = shader.safeGetUniform("Tint");
        for (Site site : SITES.values()) {
            if (!site.submitted) continue;
            site.submitted = false;
            switch (site.mesh.layout.tier()) {
                case STANDARD -> tint.set(1f, .63f, .21f);
                case AB -> tint.set(.28f, .74f, 1f);
                case O -> tint.set(.55f, .49f, 1f);
            }
            site.mesh.refresh(level);
            site.mesh.draw(site.view, site.projection, shader);
        }
    }
}
