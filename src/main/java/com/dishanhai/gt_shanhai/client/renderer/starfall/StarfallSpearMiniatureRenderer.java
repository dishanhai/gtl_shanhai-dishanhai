package com.dishanhai.gt_shanhai.client.renderer.starfall;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.MiniatureProjection;
import com.dishanhai.gt_shanhai.client.renderer.blackhole.BlackHoleIris;
import com.dishanhai.gt_shanhai.client.renderer.blackhole.BlackHoleLensRenderer;
import com.dishanhai.gt_shanhai.client.time.ShanhaiClientClock;
import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.dishanhai.gt_shanhai.common.block.StellarMiniatureBlockEntity;
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearPulse;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class StarfallSpearMiniatureRenderer implements BlockEntityRenderer<StellarMiniatureBlockEntity> {
    private static final int CYCLE = StarfallSpearPulse.DURATION_TICKS + 60;
    private final MiniatureProjection fallback = new MiniatureProjection(DShanhaiBlocks.STARFALL_SPEAR_MINIATURE.getId());
    private static final StarfallMiniatureSamples SAMPLES = new StarfallMiniatureSamples();
    private static boolean drawFailed;

    static void release() {
        SAMPLES.close();
        drawFailed = false;
    }

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(DShanhaiBlocks.STARFALL_SPEAR_MINIATURE_ENTITY.get(),
                context -> new StarfallSpearMiniatureRenderer());
    }

    @Override
    public int getViewDistance() {
        return 32;
    }

    // Fit the 350-block assembly along the diagonal. Keep the star, lenses and tail in one coordinate system.
    static Matrix4f model(Matrix4f view) {
        return view.translate(.5f, .58f, .5f).rotateY((float) (-Math.PI / 4))
                .scale(.01232f).translate(-16.5f, 0, 0);
    }

    static StarfallSpearOptics.Frame frame(double ticks, boolean reduced) {
        // Keep the eight motors on their continuous clock. Only the firing sequence repeats every 8 seconds.
        long tick = (long) ticks;
        return StarfallSpearOptics.frame(tick, (float) (ticks - tick), tick - tick % CYCLE, reduced);
    }

    @Override
    public void render(StellarMiniatureBlockEntity entity, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int packedLight, int packedOverlay) {
        var level = entity.getLevel();
        if (level == null || entity.isRemoved()) return;
        boolean reduced = UiPreferences.configured().reducedMotion();
        double time = level.getGameTime() + (ShanhaiClientClock.frozen() ? 0.0 : partialTick);
        if (!draw(pose, frame(entity.animationTick(reduced ? 0.0 : time), reduced))) {
            fallback.render(pose, buffers, packedOverlay);
        }
    }

    static boolean draw(PoseStack pose, StarfallSpearOptics.Frame frame) {
        if (drawFailed || !StarfallSpearRenderer.ready()
                || BlackHoleIris.update(BlackHoleLensRenderer.upcomingFrameSerial())) return false;
        try {
            var view = model(new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose.last().pose()));
            var projection = RenderSystem.getProjectionMatrix();
            if (projection.m33() == 1f) {
                // In an orthographic item slot the screen offset must not steer the corona or the reflections.
                float distance = 2048 * Vector3f.length(view.m00(), view.m01(), view.m02());
                projection = new Matrix4f(projection).translate(view.m30(), view.m31(), view.m32() + distance);
                view.setTranslation(0, 0, -distance);
            }
            if (!SAMPLES.draw(view, projection, frame)) StarfallSpearRenderer.draw(view, projection, frame, 1f);
            return true;
        } catch (RuntimeException error) {
            // A miniature failure must never unload an active controller or change its construction mask.
            drawFailed = true;
            GTDishanhaiMod.LOGGER.error("Starfall Spear miniature draw failed, using item projection", error);
            return false;
        }
    }
}
