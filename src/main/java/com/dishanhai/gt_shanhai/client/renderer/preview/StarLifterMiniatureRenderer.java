package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.machine.OrbitMeshState;
import com.dishanhai.gt_shanhai.client.time.ShanhaiClientClock;
import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterMiniatureBlockEntity;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterVisualState;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 将摘星者四重星环缩入一格展台，模型几何与世界演出共享。 */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class StarLifterMiniatureRenderer implements BlockEntityRenderer<StarLifterMiniatureBlockEntity> {
    static final float SCALE = .34f;
    // A local exhibition has no installation, controller, or production telemetry.
    static final StarLifterVisualState EXHIBIT = new StarLifterVisualState(StarLifterVisualState.Mode.RUNNING, 0, false);

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(DShanhaiBlocks.STAR_LIFTER_MINIATURE_ENTITY.get(),
                context -> new StarLifterMiniatureRenderer());
    }

    @Override
    public int getViewDistance() {
        return 32;
    }

    static StarLifterEffects.Activity stellarActivity(double ticks) {
        // Keep the sphere, corona, illumination and stream origins in the same local coordinates.
        float safe = StellarRadiusController.geometry().maxSafeRadius();
        var size = new StellarRadiusController.Overrides(Math.min(1f, (float) StarLifterGeometry.STAR_RADIUS / safe), 1, 1);
        return StarLifterEffects.Activity.at(EXHIBIT, ticks, ticks, null)
                .withRadius(StellarRadiusController.settled(EXHIBIT.spectrum(), EXHIBIT.engineeringTier(), ticks, size));
    }

    static Vec3 localEye(Matrix4f star) {
        return new Vec3(new Matrix4f(star).invertAffine().getTranslation(new Vector3f()));
    }

    @Override
    public void render(StarLifterMiniatureBlockEntity entity, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int packedLight, int packedOverlay) {
        var level = entity.getLevel();
        if (level == null || entity.isRemoved()) return;
        boolean reduced = UiPreferences.configured().reducedMotion();
        double time = level.getGameTime() + (ShanhaiClientClock.frozen() ? 0.0 : partialTick);
        double tick = entity.animationTick(reduced ? 0.0 : time);
        var model = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose.last().pose())
                .translate(.5f, .62f, .5f).scale(SCALE);
        // The equipment, corona and streams multiply the global view themselves. As in the
        // terminal, use one camera transform for the solid meshes and all three effects.
        var view = RenderSystem.getModelViewStack();
        view.pushPose();
        try (var ignored = new OrbitMeshState(); var samplers = StellarHdr.SamplerScope.clear()) {
            view.last().pose().identity();
            RenderSystem.applyModelViewMatrix();
            StarLifterRenderer.drawMiniature(model, RenderSystem.getProjectionMatrix(), tick);
        } finally {
            view.popPose();
            RenderSystem.applyModelViewMatrix();
        }
    }
}
