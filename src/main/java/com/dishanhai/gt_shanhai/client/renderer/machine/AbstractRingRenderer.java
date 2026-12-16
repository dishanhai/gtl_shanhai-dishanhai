package com.dishanhai.gt_shanhai.client.renderer.machine;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.platform.GlStateManager;

import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.client.renderer.machine.WorkableCasingMachineRenderer;

import com.dishanhai.gt_shanhai.client.ShanhaiRingHelper;

import org.joml.Quaternionf;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * 轨道环机器渲染器基类。
 * 统一处理环方块隐藏/恢复（每帧）和轨道环渲染，
 * 子类实现各自的特殊效果（恒星/光晕/微型宇宙等）。
 */
public abstract class AbstractRingRenderer extends WorkableCasingMachineRenderer {

    public AbstractRingRenderer(ResourceLocation baseCasing, ResourceLocation workableModel) {
        super(baseCasing, workableModel);
    }

    /** 子类提供环缓冲区 */
    protected abstract VertexBuffer[] getRingBuffers(MetaMachine machine);

    /**
     * 子类渲染特殊效果（环渲染之后、完全自定义）。
     * <p>
     * smoothTick 沿用「停机即 0」的哨兵语义（isWorking 就是由它推导的），所以它<b>不是</b>连续时钟：
     * 工作状态翻转时会在 0 与大数值之间硬跳。常驻可见的特效若把它当累积角度用会看到突兀的弹跳，
     * 这类子类应改用 partialTick 自行取连续时钟（{@code RenderUtil.getSmoothTick}）。
     */
    protected abstract void renderSpecialEffects(MetaMachine machine, BlockEntity blockEntity,
                                                  float smoothTick, boolean isWorking,
                                                  Direction facing, float partialTick,
                                                  PoseStack poseStack, MultiBufferSource buffer);

    /** 子类计算平滑 tick，用于环旋转动画 */
    protected abstract float getSmoothTick(MetaMachine machine, float partialTick);

    /** 子类注册额外模型 */
    protected abstract void registerAdditionalModels(Consumer<ResourceLocation> registry);

    // ========== TESR ==========

    @Override
    public boolean hasTESR(BlockEntity blockEntity) { return true; }

    @Override
    public boolean isGlobalRenderer(BlockEntity blockEntity) { return true; }

    @Override
    public int getViewDistance() { return 384; }

    @Override
    public void onAdditionalModel(Consumer<ResourceLocation> registry) {
        super.onAdditionalModel(registry);
        registerAdditionalModels(registry);
    }

    @Override
    public void render(BlockEntity blockEntity, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        MetaMachine meta = getMetaMachine(blockEntity);
        if (!(meta instanceof IMultiController controller)) return;

        Direction facing = meta.getFrontFacing();
        var level = Minecraft.getInstance().level;
        boolean omega = this instanceof PrimordialOmegaEngineRenderer;
        boolean inWorld = level != null && blockEntity.getLevel() == level;
        if (!controller.isFormed() || !facing.getAxis().isHorizontal()) {
            if (inWorld) ShanhaiRingHelper.restoreRings(level, blockEntity.getBlockPos(), facing);
            return;
        }

        try (var ignored = new OrbitMeshState()) {
            VertexBuffer[] meshes = getRingBuffers(meta);
            boolean ready = meshes != null && meshes.length != 0;
            if (inWorld) {
                if (ready) ShanhaiRingHelper.hideRings(level, blockEntity.getBlockPos(), facing, omega);
                else ShanhaiRingHelper.restoreRings(level, blockEntity.getBlockPos(), facing);
            }

            float smoothTick = getSmoothTick(meta, partialTick);
            boolean isWorking = smoothTick > 0;
            boolean motion = !omega || !com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences.configured().reducedMotion();
            if (ready) drawRings(meshes, facing, smoothTick, motion && isWorking, poseStack);
            renderSpecialEffects(meta, blockEntity, motion ? smoothTick : 0, isWorking, facing, partialTick, poseStack, buffer);
        }
    }

    // ========== 轨道环渲染（共享） ==========

    public static void renderAllRings(VertexBuffer[] ringBuffers, Direction facing,
                                      float smoothTick, boolean isWorking, PoseStack poseStack) {
        if (ringBuffers == null || ringBuffers.length == 0) return;

        try (var ignored = new OrbitMeshState()) {
            drawRings(ringBuffers, facing, smoothTick, isWorking, poseStack);
        }
    }

    private static void drawRings(VertexBuffer[] ringBuffers, Direction facing,
                                  float smoothTick, boolean isWorking, PoseStack poseStack) {
        Vec3 centerPos = PrimordialSphereAnchor.center(facing);
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.setShader(GameRenderer::getRendertypeSolidShader);
        RenderSystem.setShaderTexture(0, InventoryMenu.BLOCK_ATLAS);
        Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();

        var shader = Objects.requireNonNull(RenderSystem.getShader());
        var rotation = com.mojang.math.Axis.YP.rotationDegrees(yaw(facing));
        poseStack.pushPose();
        try {
            poseStack.translate(centerPos.x, centerPos.y, centerPos.z);
            poseStack.mulPose(rotation);
            for (int i = 0; i < ringBuffers.length; i++) {
                VertexBuffer buffer = ringBuffers[i];
                poseStack.pushPose();
                try {
                    if (isWorking) {
                        float angle = PrimordialEngineRingOffset.angleDegrees(i, smoothTick);
                        poseStack.mulPose(new Quaternionf().fromAxisAngleDeg(1, 0, 0, angle));
                    }
                    buffer.bind();
                    buffer.drawWithShader(poseStack.last().pose(), RenderSystem.getProjectionMatrix(), shader);
                } finally {
                    poseStack.popPose();
                }
            }
        } finally {
            poseStack.popPose();
            VertexBuffer.unbind();
        }
    }

    static int yaw(Direction facing) {
        return switch (facing) {
            case NORTH -> 270;
            case SOUTH -> 90;
            case EAST -> 180;
            case WEST -> 0;
            default -> throw new IllegalArgumentException("Orbit requires a horizontal front");
        };
    }

    // ========== 工具 ==========

    protected static MetaMachine getMetaMachine(BlockEntity blockEntity) {
        if (blockEntity instanceof IMachineBlockEntity) {
            return ((IMachineBlockEntity) blockEntity).getMetaMachine();
        }
        return null;
    }
}
