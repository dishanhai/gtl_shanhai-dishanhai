package com.dishanhai.gt_shanhai.client.renderer.machine;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;

import com.gregtechceu.gtceu.api.machine.MetaMachine;

import org.gtlcore.gtlcore.utils.RenderUtil;

import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineMachine;
import com.dishanhai.gt_shanhai.client.ShanhaiRingHelper;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialSphereStyle;
import com.dishanhai.gt_shanhai.config.DShanhaiConfig;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;

import java.util.function.Consumer;

/**
 * 原始终焉引擎 TESR 渲染器。
 * <p>
 * 蒸汽时代轨道环由 {@link AbstractRingRenderer} 统一处理；中心球体按机器上的
 * {@link PrimordialSphereStyle} 分派给两套互斥的实现：
 * <ul>
 * <li>{@link PrimordialSphereStyle#UNIVERSE} → {@link PrimordialUniverseSphereRenderer}（鸿蒙微型宇宙）</li>
 * <li>{@link PrimordialSphereStyle#NEUTRON_STAR} → {@link PrimordialNeutronStarSphereRenderer}（伪神锻星体管线）</li>
 * </ul>
 * 两条分支的时钟语义不同：宇宙模式沿用「停机归零」的 smoothTick（行星停摆即可），
 * 中子星常驻可见必须用连续时钟，否则累积角度会在工作状态翻转时弹跳。
 */
public class PrimordialOmegaEngineRenderer extends AbstractRingRenderer {

    private static final ResourceLocation SPACE_MODEL = new ResourceLocation("gtlcore", "obj/space");
    private static final ResourceLocation STAR_MODEL = new ResourceLocation("gtlcore", "obj/star");

    public PrimordialOmegaEngineRenderer(ResourceLocation baseCasing, ResourceLocation workableModel) {
        super(baseCasing, workableModel);
    }

    @Override
    protected VertexBuffer[] getRingBuffers(MetaMachine machine) {
        if (!(machine instanceof PrimordialOmegaEngineMachine host)
                || !ShanhaiRingHelper.supportsOmegaPose(host.getFrontFacing(), host.getUpwardsFacing(), host.isFlipped())) {
            return null; // Keep the physical blocks rather than drawing the upright orbit over a different pose.
        }
        return PrimordialOmegaEngineRingBuffer.getRingBuffers();
    }

    @Override
    protected float getSmoothTick(MetaMachine machine, float partialTick) {
        if (machine instanceof PrimordialOmegaEngineMachine poe
                && (poe.getRecipeLogic().isWorking() || poe.isStarAlwaysWorking())) {
            return RenderUtil.getSmoothTick(poe, partialTick);
        }
        return 0f;
    }

    @Override
    protected void renderSpecialEffects(MetaMachine machine, BlockEntity blockEntity,
                                        float smoothTick, boolean isWorking,
                                        Direction facing, float partialTick,
                                        PoseStack poseStack, MultiBufferSource buffer) {
        if (sphereStyleOf(machine) == PrimordialSphereStyle.NEUTRON_STAR) {
            // 中子星常驻可见，必须用连续时钟：smoothTick 停机归零会让三层球壳的累积角度瞬间弹回基准。
            boolean reduced = UiPreferences.configured().reducedMotion();
            PrimordialNeutronStarSphereRenderer.enqueue(
                    blockEntity, facing, reduced ? 0 : RenderUtil.getSmoothTick(machine, partialTick), isWorking,
                    moduleSlotBonusOf(machine),
                    starRadiusOverrideOf(machine),
                    starHueOverrideOf(machine),
                    rainbowPaletteOf(machine),
                    rainbowPeriodOf(machine));
            if (!reduced) {
                PrimordialNeutronStarSphereRenderer.renderSuctionPlanets(
                        facing, RenderUtil.getSmoothTick(machine, partialTick), isWorking,
                        moduleSlotBonusOf(machine), starRadiusOverrideOf(machine), poseStack);
            }
        } else {
            PrimordialUniverseSphereRenderer.render(smoothTick, facing, poseStack);
        }
        renderCausalField(machine, blockEntity, facing, partialTick, poseStack, buffer);
    }

    private static void renderCausalField(MetaMachine machine, BlockEntity blockEntity, Direction facing,
                                          float partialTick, PoseStack poses, MultiBufferSource buffers) {
        var client = Minecraft.getInstance();
        if (!(machine instanceof PrimordialOmegaEngineMachine engine) || client.screen != null
                || blockEntity.getLevel() == null) return;
        var center = PrimordialSphereAnchor.center(facing);
        var camera = client.gameRenderer.getMainCamera().getPosition();
        var pos = blockEntity.getBlockPos();
        double distance = camera.distanceToSqr(pos.getX() + center.x, pos.getY() + center.y, pos.getZ() + center.z);
        if (distance > 96 * 96) return;
        boolean running = engine.getRecipeLogic().isWorking();
        boolean reduced = UiPreferences.configured().reducedMotion();
        int segments = distance < 36 * 36 ? 48 : 24;
        float phase = reduced ? 0 : ((blockEntity.getLevel().getGameTime() % 160) + partialTick) / 160f;
        poses.pushPose();
        try {
            poses.translate(center.x, center.y, center.z);
            var pose = poses.last();
            var lines = buffers.getBuffer(RenderType.lines());
            for (int i = 0; i < segments; i++) {
                double a = i * Math.TAU / segments;
                double b = (i + 1) * Math.TAU / segments;
                int alpha = 122;
                if (running && !reduced) alpha += (int) (105 * Math.max(0, Math.cos(2 * a - phase * Math.TAU)));
                fieldLine(lines, pose, (float) (5.2 * Math.cos(a)), (float) (1.1 * Math.sin(a)),
                        (float) (5.2 * Math.sin(a)), (float) (5.2 * Math.cos(b)),
                        (float) (1.1 * Math.sin(b)), (float) (5.2 * Math.sin(b)), 92, 151, 230, alpha);
            }
            if (running && segments == 48) {
                // One marker per surveyed axis. Runtime thread counts never allocate render instances.
                for (int i = 0; i < 4; i++) {
                    double angle = (i / 4.0 + phase) * Math.TAU;
                    float x = (float) (6.1 * Math.cos(angle)), z = (float) (6.1 * Math.sin(angle));
                    fieldLine(lines, pose, x - .34f, 0, z, x, .58f, z, 226, 197, 139, 214);
                    fieldLine(lines, pose, x, .58f, z, x + .34f, 0, z, 226, 197, 139, 214);
                }
            }
        } finally {
            poses.popPose();
        }
    }

    private static void fieldLine(VertexConsumer lines, PoseStack.Pose pose, float x, float y, float z,
                                  float xx, float yy, float zz, int red, int green, int blue, int alpha) {
        float dx = xx - x, dy = yy - y, dz = zz - z;
        float scale = 1f / (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        lines.vertex(pose.pose(), x, y, z).color(red, green, blue, alpha)
                .normal(pose.normal(), dx * scale, dy * scale, dz * scale).endVertex();
        lines.vertex(pose.pose(), xx, yy, zz).color(red, green, blue, alpha)
                .normal(pose.normal(), dx * scale, dy * scale, dz * scale).endVertex();
    }

    private static int moduleSlotBonusOf(MetaMachine machine) {
        return machine instanceof PrimordialOmegaEngineMachine poe ? poe.moduleSlotBonus() : 0;
    }

    private static int starRadiusOverrideOf(MetaMachine machine) {
        if (!(machine instanceof PrimordialOmegaEngineMachine poe)) {
            return PrimordialOmegaEngineMachine.STAR_OVERRIDE_UNSET;
        }
        return poe.canControlStarRender() && poe.isStarRenderManual()
                ? poe.getStarRadiusOverride()
                : PrimordialOmegaEngineMachine.STAR_OVERRIDE_UNSET;
    }

    private static int starHueOverrideOf(MetaMachine machine) {
        if (!(machine instanceof PrimordialOmegaEngineMachine poe)) {
            return PrimordialOmegaEngineMachine.STAR_OVERRIDE_UNSET;
        }
        return poe.canControlStarRender() && poe.isStarRenderManual()
                ? poe.getStarHueOverride()
                : PrimordialOmegaEngineMachine.STAR_OVERRIDE_UNSET;
    }

    private static boolean rainbowPaletteOf(MetaMachine machine) {
        if (!(machine instanceof PrimordialOmegaEngineMachine poe)) {
            return false;
        }
        return poe.canControlStarRender()
                && !poe.isStarRenderManual()
                && poe.getStarPalette() == PrimordialOmegaEngineMachine.STAR_PALETTE_RAINBOW;
    }

    private static int rainbowPeriodOf(MetaMachine machine) {
        if (!(machine instanceof PrimordialOmegaEngineMachine poe)) {
            return PrimordialOmegaEngineMachine.STAR_RAINBOW_PERIOD_OFF;
        }
        return rainbowPaletteOf(machine) ? poe.getStarRainbowPeriodTicks()
                : PrimordialOmegaEngineMachine.STAR_RAINBOW_PERIOD_OFF;
    }

    private static PrimordialSphereStyle sphereStyleOf(MetaMachine machine) {
        PrimordialSphereStyle forced = clientForcedStyle();
        if (forced != null) return forced;
        return machine instanceof PrimordialOmegaEngineMachine poe
                ? poe.getSphereStyle()
                : PrimordialSphereStyle.UNIVERSE;
    }

    /**
     * 模组配置里的客户端显示覆盖；返回 null 表示 FOLLOW_MACHINE（听机器的）。
     * <p>
     * 用 COMMON spec 是刻意的：Forge 的 COMMON 不同步（各端各读各自 global config 目录下的 toml），
     * 多人环境下玩家改的就是自己那份，正好符合「只影响我自己画面」的语义。
     * <p>
     * isLoaded() 兜底不可省：配置未加载时 ConfigValue.get() 在开发环境会直接抛 IllegalStateException。
     * 逐帧调用无额外开销——get() 命中 ConfigValue 内部的 cachedValue，cloth 保存走的 set() 与配置重载
     * 都会自行失效该缓存，所以这里不需要再包一层本地缓存或挂 ModConfigEvent 监听。
     */
    private static PrimordialSphereStyle clientForcedStyle() {
        if (!DShanhaiConfig.COMMON_SPEC.isLoaded()) return null;
        return switch (DShanhaiConfig.COMMON.primordialSphereStyle.get()) {
            case UNIVERSE -> PrimordialSphereStyle.UNIVERSE;
            case NEUTRON_STAR -> PrimordialSphereStyle.NEUTRON_STAR;
            default -> null;
        };
    }

    @Override
    protected void registerAdditionalModels(Consumer<ResourceLocation> registry) {
        registry.accept(SPACE_MODEL);
        registry.accept(STAR_MODEL);
        registry.accept(new ResourceLocation("gtlcore", "obj/the_nether"));
        registry.accept(new ResourceLocation("gtlcore", "obj/overworld"));
        registry.accept(new ResourceLocation("gtlcore", "obj/the_end"));
    }
}
