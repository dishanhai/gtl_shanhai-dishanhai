package com.dishanhai.gt_shanhai.client.renderer.machine;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.oreline.UvOreLineMachine;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;
import com.gregtechceu.gtceu.client.renderer.machine.WorkableCasingMachineRenderer;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.io.IOException;
import java.util.WeakHashMap;

/** A single opaque, depth-tested block entity pass per formed UV machine. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class UvOreLineRenderer extends WorkableCasingMachineRenderer {
    private static ShaderInstance shader;
    private static final RenderType METAL = RenderType.create("gt_shanhai_uv_ore",
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 262144, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(() -> shader))
                    .setCullState(new RenderStateShard.CullStateShard(false))
                    .createCompositeState(false));

    private final boolean prism;
    private final WeakHashMap<BlockEntity, Drive> drives = new WeakHashMap<>();

    public UvOreLineRenderer(ResourceLocation casing, ResourceLocation overlay, boolean prism) {
        super(casing, overlay);
        this.prism = prism;
    }

    @SubscribeEvent
    public static void registerShader(RegisterShadersEvent event) {
        shader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "uv_ore_line"),
                    DefaultVertexFormat.POSITION_TEX_COLOR), loaded -> shader = loaded);
        } catch (IOException | RuntimeException ex) {
            GTDishanhaiMod.LOGGER.warn("Cannot load uv_ore_line shader, keeping the GT casings", ex);
        }
    }

    @Override public boolean hasTESR(BlockEntity entity) { return true; }
    // The upper core and controller can lie in different render sections.
    @Override public boolean isGlobalRenderer(BlockEntity entity) { return true; }
    // GT's default 64 only bounds the controller. Use a multiblock-sized render box.
    @Override public int getViewDistance() { return 96; }

    @Override
    public void render(BlockEntity entity, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        var level = entity.getLevel();
        if (shader == null || level == null || level != Minecraft.getInstance().level
                || !(entity instanceof IMachineBlockEntity holder)
                || !(holder.getMetaMachine() instanceof UvOreLineMachine line) || !line.isFormed()) return;

        var front = line.getFrontFacing();
        var roll = line.getUpwardsFacing();
        var right = RelativeDirection.RIGHT.getRelativeFacing(front, roll, line.isFlipped());
        var up = RelativeDirection.UP.getRelativeFacing(front, roll, line.isFlipped());
        // Follow the same basis as OreLineStructure, including a rolled or mirrored pattern.
        var model = new Matrix4f(pose.last().pose()).translate(.5f, .5f, .5f).mul(new Matrix4f(
                right.getStepX(), right.getStepY(), right.getStepZ(), 0,
                up.getStepX(), up.getStepY(), up.getStepZ(), 0,
                front.getStepX(), front.getStepY(), front.getStepZ(), 0, 0, 0, 0, 1));
        boolean working = line.getRecipeLogic().isWorking();
        float phase = drives.computeIfAbsent(entity, key -> new Drive()).advance(
                level.getGameTime() + (double) partialTick, working, UiPreferences.configured().reducedMotion());
        // Sample outside the console, not inside its opaque controller. Pack the
        // light and work state into the face UV so adjacent machines can share a draw.
        int light = level.getMaxLocalRawBrightness(entity.getBlockPos().relative(front));
        int surface = 4 * light + (working ? 2 : 0);
        var vertices = buffers.getBuffer(METAL);
        if (prism) {
            UvOreMesh.collector(vertices, model.translate(0, 8, -5), phase, surface);
        } else {
            UvOreMesh.mill(vertices, model.translate(0, 5.5f, -5), phase, surface);
        }
    }

    // Integrate speed instead of multiplying world time by speed at a recipe boundary.
    private static final class Drive {
        private double lastTick = Double.NaN;
        private double phase;

        float advance(double now, boolean running, boolean reducedMotion) {
            if (!Double.isNaN(lastTick) && !reducedMotion) {
                double delta = Math.max(0, Math.min(now - lastTick, 2));
                phase += delta * (running ? .096 : .012);
            }
            lastTick = now;
            return (float) (phase % (Math.PI * 40));
        }
    }
}
