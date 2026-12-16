package com.dishanhai.gt_shanhai.client.renderer.machine;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import org.gtlcore.gtlcore.client.ClientUtil;

import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * 鸿蒙微型宇宙的静态模型 GPU 缓冲。
 * 模型烘焙只在首次使用或资源重载后发生，正常帧只提交 VBO 绘制。
 */
final class PrimordialOmegaEngineModelBuffers {

    static final int STAR = 0;
    static final int ORBIT_START = 1;
    static final int SPACE = 4;

    private static final List<ResourceLocation> MODEL_IDS = List.of(
            new ResourceLocation("gtlcore", "obj/star"),
            new ResourceLocation("gtlcore", "obj/the_nether"),
            new ResourceLocation("gtlcore", "obj/overworld"),
            new ResourceLocation("gtlcore", "obj/the_end"),
            new ResourceLocation("gtlcore", "obj/space")
    );

    // Render-thread scratch. Only a successful/failed rebuild holds a snapshot between frames.
    private static final BakedModel[] CURRENT = new BakedModel[MODEL_IDS.size()];
    private static BakedModel[] bakedModels;
    private static VertexBuffer[] buffers;
    private static BakedModel[] failedModels;

    private PrimordialOmegaEngineModelBuffers() {}

    static VertexBuffer[] getBuffers() {
        BakedModel[] currentModels = readCurrentModels();
        if (currentModels == null || java.util.Arrays.equals(currentModels, failedModels)) return null;
        if (buffers == null || bakedModels == null || modelsChanged(currentModels)) {
            rebuild(currentModels.clone());
        }
        return buffers;
    }

    static void beginRender() {
        RenderType.solid().setupRenderState();
        RenderSystem.setShader(GameRenderer::getRendertypeSolidShader);
        RenderSystem.setShaderTexture(0, net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS);
        Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();
    }

    static void draw(VertexBuffer buffer, PoseStack poseStack) {
        if (buffer == null) return;
        ShaderInstance shader = RenderSystem.getShader();
        if (shader == null) return;
        buffer.bind();
        try {
            buffer.drawWithShader(poseStack.last().pose(), RenderSystem.getProjectionMatrix(), shader);
        } finally {
            VertexBuffer.unbind();
        }
    }

    static void endRender() {
        VertexBuffer.unbind();
        RenderType.solid().clearRenderState();
    }

    private static BakedModel[] readCurrentModels() {
        BakedModel[] models = CURRENT;
        for (int i = 0; i < MODEL_IDS.size(); i++) {
            models[i] = ClientUtil.getBakedModel(MODEL_IDS.get(i));
            if (models[i] == null) return null;
        }
        return models;
    }

    private static boolean modelsChanged(BakedModel[] currentModels) {
        if (currentModels.length != bakedModels.length) return true;
        for (int i = 0; i < currentModels.length; i++) {
            if (currentModels[i] != bakedModels[i]) return true;
        }
        return false;
    }

    private static void rebuild(BakedModel[] currentModels) {
        closeBuffers();
        VertexBuffer[] rebuilt = new VertexBuffer[currentModels.length];
        try {
            for (int i = 0; i < currentModels.length; i++) {
                rebuilt[i] = buildBuffer(currentModels[i]);
            }
            bakedModels = currentModels;
            buffers = rebuilt;
            failedModels = null;
        } catch (RuntimeException exception) {
            for (VertexBuffer buffer : rebuilt) {
                if (buffer != null) buffer.close();
            }
            bakedModels = null;
            buffers = null;
            failedModels = currentModels;
            GTDishanhaiMod.LOGGER.warn("鸿蒙微型宇宙模型 VBO 构建失败，将在模型重载后重试", exception);
        }
    }

    private static VertexBuffer buildBuffer(BakedModel model) {
        BufferBuilder builder = new BufferBuilder(1 << 20);
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);

        PoseStack poseStack = new PoseStack();
        ClientUtil.modelRenderer().renderModel(
                poseStack.last(),
                builder,
                (BlockState) null,
                model,
                1.0f, 1.0f, 1.0f,
                15728880,
                OverlayTexture.NO_OVERLAY,
                ModelData.EMPTY,
                RenderType.solid()
        );

        var mesh = builder.end();
        VertexBuffer buffer = null;
        boolean submitted = false;
        try {
            buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
            buffer.bind();
            submitted = true;
            buffer.upload(mesh);
            return buffer;
        } catch (RuntimeException | Error exception) {
            if (!submitted) mesh.release();
            if (buffer != null) buffer.close();
            throw exception;
        } finally {
            VertexBuffer.unbind();
        }
    }

    @Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Reload {
        @SubscribeEvent
        public static void register(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) resources -> {
                if (RenderSystem.isOnRenderThread()) reset();
                else RenderSystem.recordRenderCall(PrimordialOmegaEngineModelBuffers::reset);
            });
        }
    }

    @Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
    public static final class Disconnect {
        @SubscribeEvent
        public static void onLogout(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
            if (RenderSystem.isOnRenderThread()) reset();
            else RenderSystem.recordRenderCall(PrimordialOmegaEngineModelBuffers::reset);
        }
    }

    private static void reset() {
        java.util.Arrays.fill(CURRENT, null);
        closeBuffers();
        bakedModels = null;
        failedModels = null;
    }

    private static void closeBuffers() {
        if (buffers == null) return;
        for (VertexBuffer buffer : buffers) {
            if (buffer != null) buffer.close();
        }
        buffers = null;
    }
}
