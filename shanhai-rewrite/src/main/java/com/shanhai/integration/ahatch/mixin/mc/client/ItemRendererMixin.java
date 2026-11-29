// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.mixin.mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.shanhai.integration.ahatch.util.AHFormattingUtil;
import com.shanhai.integration.ahatch.util.AHUtil;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font.DisplayMode;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin({GuiGraphics.class})
public abstract class ItemRendererMixin {
   @Redirect(
      method = {"renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V"},
      at = @At(
         value = "INVOKE",
         target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"
      )
   )
   private void doNothing1(PoseStack instance, float p_254202_, float p_253782_, float p_254238_) {
   }

   @Redirect(
      method = {"renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)I"
      )
   )
   private int doNothing2(GuiGraphics instance, Font p_283343_, String p_281896_, int p_283569_, int p_283418_, int p_281560_, boolean p_282130_) {
      return 0;
   }

   @Inject(
      method = {"renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)I"
      )}
   )
   private void renderText(Font font, ItemStack itemStack, int x, int y, String alternateCount, CallbackInfo ci) {
      PoseStack poseStack = ((GuiGraphics)(Object)this).pose();
      String text = alternateCount == null ? AHFormattingUtil.formatLongToShort(itemStack.getCount(), 9999L) : alternateCount;
      float scale = (float)AHUtil.calculateStringScale(font, text);
      float inverseScale = 1.0F / scale;
      float xTransform = (x + 16) * inverseScale - font.width(text);
      float yTransform = (y + 16) * inverseScale - 9.0F;
      poseStack.scale(scale, scale, 1.0F);
      poseStack.translate(xTransform, yTransform, 200.0F);
      BufferSource bufferSource = MultiBufferSource.immediate(Tesselator.getInstance().getBuilder());
      font.drawInBatch(text, 0.0F, 0.0F, 16777215, true, poseStack.last().pose(), bufferSource, DisplayMode.NORMAL, 0, 15728880);
      poseStack.translate(-xTransform, -yTransform, 0.0F);
      bufferSource.endBatch();
   }
}
