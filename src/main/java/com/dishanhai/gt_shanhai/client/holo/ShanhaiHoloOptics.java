package com.dishanhai.gt_shanhai.client.holo;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.RenderTargetBindings;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.io.IOException;

import static org.lwjgl.opengl.GL33C.*;

/** One reduced scene copy for all visible, depth-tested lenses. No full-screen effect. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ShanhaiHoloOptics {
    private static TextureTarget scene;
    private static ShaderInstance shader;
    private static RenderType lens;
    private static boolean failed;
    private static final int[] viewport = new int[4];

    private ShanhaiHoloOptics() {}

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) {
        release();
        shader = null;
        failed = false;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "holo_prism"), DefaultVertexFormat.POSITION_COLOR_TEX),
                    loaded -> shader = loaded);
        } catch (IOException | RuntimeException e) {
            GTDishanhaiMod.LOGGER.warn("[SHANHAI-HOLO] Prism unavailable; using ink plates", e);
        }
    }

    static void release() {
        if (scene == null) return;
        try (var state = new RenderTargetBindings()) {
            state.useUnitZero();
            state.retiring(scene);
            scene.destroyBuffers();
            scene = null;
        }
    }

    static RenderType capture(Minecraft mc, RenderStateShard.TransparencyStateShard blend) {
        if (shader == null || failed || glIsEnabled(GL_SCISSOR_TEST)) return null;
        var world = mc.getMainRenderTarget();
        int w = world.viewWidth, h = world.viewHeight;
        if (w <= 0 || h <= 0 || glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING) != world.frameBufferId) return null;
        glGetIntegerv(GL_VIEWPORT, viewport);
        if (viewport[0] != 0 || viewport[1] != 0 || viewport[2] != w || viewport[3] != h) return null;
        // Do not borrow the scene with an unfamiliar viewport (e.g. a shader pack's shadow pass).
        int divisor = Math.max(2, (Math.max(w, h) + 959) / 960);
        int x = Math.max(1, w / divisor), y = Math.max(1, h / divisor);
        boolean resize = scene == null || scene.width != x || scene.height != y;
        try (var state = new RenderTargetBindings()) {
            if (resize) {
                state.useUnitZero();
                if (scene == null) scene = new TextureTarget(x, y, false, Minecraft.ON_OSX);
                else {
                    state.retiring(scene);
                    scene.resize(x, y, Minecraft.ON_OSX);
                }
                scene.setFilterMode(GL_LINEAR);
            }
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, world.frameBufferId);
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, scene.frameBufferId);
            glBlitFramebuffer(0, 0, w, h, 0, 0, x, y, GL_COLOR_BUFFER_BIT, GL_LINEAR);
            shader.setSampler("Scene", scene.getColorTextureId());
            shader.safeGetUniform("OutputSize").set((float) w, (float) h);
            if (lens == null) {
                lens = RenderType.create("shanhai_holo_prism", DefaultVertexFormat.POSITION_COLOR_TEX,
                        VertexFormat.Mode.QUADS, 2048, false, false, RenderType.CompositeState.builder()
                                .setShaderState(new RenderStateShard.ShaderStateShard(() -> shader))
                                .setTransparencyState(blend)
                                .setDepthTestState(new RenderStateShard.DepthTestStateShard("lequal", GL_LEQUAL))
                                .setCullState(new RenderStateShard.CullStateShard(false))
                                .createCompositeState(false));
            }
            if (resize) GTDishanhaiMod.LOGGER.debug("[SHANHAI-HOLO] prism_capture={}x{} scene={}x{}", x, y, w, h);
            return lens;
        } catch (RuntimeException error) {
            failed = true;
            release();
            GTDishanhaiMod.LOGGER.warn("[SHANHAI-HOLO] Scene copy failed; using ink plates until reload", error);
            return null;
        } finally {
            if (resize) RenderSystem.viewport(0, 0, w, h);
        }
    }

    static void face(VertexConsumer v, Matrix4f m, ShanhaiHoloMenuLayout.Board b, int tint, float alpha) {
        float x = b.widthBu() * .5f, y = b.heightBu() * .5f;
        int color = (tint & 0xffffff) | (int) (alpha * 255) << 24;
        v.vertex(m, -x, -y, 0).color(color).uv(0, 0).endVertex();
        v.vertex(m,  x, -y, 0).color(color).uv(1, 0).endVertex();
        v.vertex(m,  x,  y, 0).color(color).uv(1, 1).endVertex();
        v.vertex(m, -x,  y, 0).color(color).uv(0, 1).endVertex();
    }
}
