package com.dishanhai.gt_shanhai.client.renderer.starfall;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.MiniatureProjection;
import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class StarfallSpearMiniatureItemRenderer extends BlockEntityWithoutLevelRenderer {
    // Forge loads subscribers before the GT addon assigns the creative tab. Resolve block IDs only at bake time.
    private static final class Model {
        static final MiniatureProjection DISPLAY = new MiniatureProjection(DShanhaiBlocks.STARFALL_SPEAR_MINIATURE.getId());
        // A steady beam after the flash keeps the inventory icon legible even with reduced motion.
        static final StarfallSpearOptics.Frame STILL = StarfallSpearMiniatureRenderer.frame(40, false);
    }

    public StarfallSpearMiniatureItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @SubscribeEvent
    public static void bake(ModelEvent.ModifyBakingResult event) {
        Model.DISPLAY.useItemRenderer(event);
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose,
                             MultiBufferSource buffers, int light, int overlay) {
        Model.DISPLAY.renderPedestal(pose, buffers, light, overlay);
        if (!StarfallSpearMiniatureRenderer.draw(pose, Model.STILL)) Model.DISPLAY.render(pose, buffers, overlay);
    }
}
