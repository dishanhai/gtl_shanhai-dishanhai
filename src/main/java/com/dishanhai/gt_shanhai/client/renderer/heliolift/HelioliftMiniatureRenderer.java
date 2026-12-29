package com.dishanhai.gt_shanhai.client.renderer.heliolift;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.MiniatureProjection;
import com.dishanhai.gt_shanhai.client.time.ShanhaiClientClock;
import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.dishanhai.gt_shanhai.common.block.StellarMiniatureBlockEntity;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class HelioliftMiniatureRenderer implements BlockEntityRenderer<StellarMiniatureBlockEntity> {
    // The O-type star has a radius of 45.3 blocks. Leave room for both service bays as they swing past.
    static final float SCALE = .0038f, HEIGHT = .60f;
    private final MiniatureProjection fallback = new MiniatureProjection(DShanhaiBlocks.HELIOLIFT_MINIATURE.getId());

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(DShanhaiBlocks.HELIOLIFT_MINIATURE_ENTITY.get(),
                context -> new HelioliftMiniatureRenderer());
    }

    @Override
    public int getViewDistance() {
        return 32;
    }

    static float heading(double tick) {
        return (float) (.34 + Math.TAU * (tick % 1200) / 1200);
    }

    @Override
    public void render(StellarMiniatureBlockEntity entity, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int packedLight, int packedOverlay) {
        var level = entity.getLevel();
        if (level == null || entity.isRemoved()) return;
        double time = level.getGameTime() + (ShanhaiClientClock.frozen() ? 0.0 : partialTick);
        double tick = entity.animationTick(UiPreferences.configured().reducedMotion() ? 0.0 : time);
        pose.pushPose();
        try {
            pose.translate(.5, HEIGHT, .5);
            pose.mulPose(Axis.YP.rotation(heading(tick)));
            var view = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose.last().pose());
            float distance2 = view.m30() * view.m30() + view.m31() * view.m31() + view.m32() * view.m32();
            // Keep the full optical mesh for close inspection. The baked projection also covers
            // shader reloads and rotates around the same pivot without redrawing the pedestal.
            if (distance2 <= 8 * 8 && HelioliftRenderer.drawMiniature(view, RenderSystem.getProjectionMatrix(),
                    SCALE, (float) ((tick % 72_000) * .05))) return;
            pose.translate(-.5, -HEIGHT, -.5);
            fallback.render(pose, buffers, packedOverlay);
        } finally {
            pose.popPose();
        }
    }
}
