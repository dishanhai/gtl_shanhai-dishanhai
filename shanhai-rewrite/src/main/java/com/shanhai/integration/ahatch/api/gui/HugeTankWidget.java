// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api.gui;

import com.lowdragmc.lowdraglib.Platform;
import com.lowdragmc.lowdraglib.gui.util.DrawerHelper;
import com.lowdragmc.lowdraglib.gui.widget.TankWidget;
import com.lowdragmc.lowdraglib.side.fluid.FluidHelper;
import com.lowdragmc.lowdraglib.side.fluid.FluidStack;
import com.lowdragmc.lowdraglib.side.fluid.IFluidStorage;
import com.lowdragmc.lowdraglib.utils.Position;
import com.lowdragmc.lowdraglib.utils.Size;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.datafixers.util.Pair;
import com.shanhai.integration.ahatch.util.AHFormattingUtil;
import com.shanhai.integration.ahatch.util.AHUtil;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nonnull;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

public class HugeTankWidget extends TankWidget {
   FluidStack currentJEIRenderedIngredient;

   public HugeTankWidget(IFluidStorage fluidTank, int x, int y, boolean allowClickContainerFilling, boolean allowClickContainerEmptying) {
      super(fluidTank, x, y, allowClickContainerFilling, allowClickContainerEmptying);
   }

   @OnlyIn(Dist.CLIENT)
   public boolean mouseClicked(double mouseX, double mouseY, int button) {
      if (this.isMouseOverElement(mouseX, mouseY) && button == 2) {
         this.writeClientAction(3, buffer -> {});
         return true;
      } else {
         return super.mouseClicked(mouseX, mouseY, button);
      }
   }

   public void handleClientAction(int id, FriendlyByteBuf buffer) {
      if (id == 3 && isCtrlDown()) {
         if (this.fluidTank != null) {
            this.fluidTank.getFluidInTank(this.tank).setAmount(0L);
         }

         if (this.changeListener != null) {
            this.changeListener.run();
         }
      } else {
         super.handleClientAction(id, buffer);
      }
   }

   public List<Component> getFullTooltipTexts() {
      long min = 128000L;
      ArrayList<Component> tooltips = new ArrayList<>();
      FluidStack fluidStack = this.currentJEIRenderedIngredient != null ? this.currentJEIRenderedIngredient : this.lastFluidInTank;
      if (fluidStack != null && !fluidStack.isEmpty()) {
         Pair<String, ChatFormatting> progressAndColor = AHUtil.getCapacityProgressAndColor(
            fluidStack.getAmount(), this.lastTankCapacity, this.allowClickDrained
         );
         tooltips.add(
            Component.literal("")
               .append(FluidHelper.getDisplayName(fluidStack))
               .append(Component.literal((String)progressAndColor.getFirst()).withStyle((ChatFormatting)progressAndColor.getSecond()))
         );
         if (!isShiftDown() && (fluidStack.getAmount() > min || this.lastTankCapacity > min)) {
            tooltips.add(
               Component.translatable(
                  "ldlib.fluid.amount",
                  new Object[]{
                     AHFormattingUtil.formatLongBucketsToShort(fluidStack.getAmount(), min),
                     AHFormattingUtil.formatLongBucketsToShort(this.lastTankCapacity, min)
                  }
               )
            );
            if (!Platform.isForge()) {
               tooltips.add(
                  Component.literal(
                        "\u00a76mB:\u00a7r %d/%d"
                           .formatted(fluidStack.getAmount() * 1000L / FluidHelper.getBucket(), this.lastTankCapacity * 1000L / FluidHelper.getBucket())
                     )
                     .append(" mB")
               );
            }

            tooltips.add(Component.translatable("ldlib.fluid.temperature", new Object[]{FluidHelper.getTemperature(fluidStack)}));
            tooltips.add(
               FluidHelper.isLighterThanAir(fluidStack) ? Component.translatable("ldlib.fluid.state_gas") : Component.translatable("ldlib.fluid.state_liquid")
            );
            tooltips.add(Component.translatable("gtmadvancedhatch.gui.clear_content.tooltips").withStyle(ChatFormatting.GOLD));
            tooltips.add(Component.translatable("gtmadvancedhatch.gui.shift_expand_tooltips").withStyle(ChatFormatting.DARK_GRAY));
         } else {
            tooltips.add(
               Component.translatable("ldlib.fluid.amount", new Object[]{fluidStack.getAmount(), this.lastTankCapacity}).append(" " + FluidHelper.getUnit())
            );
            if (!Platform.isForge()) {
               tooltips.add(
                  Component.literal(
                        "\u00a76mB:\u00a7r %d/%d"
                           .formatted(fluidStack.getAmount() * 1000L / FluidHelper.getBucket(), this.lastTankCapacity * 1000L / FluidHelper.getBucket())
                     )
                     .append(" mB")
               );
            }

            tooltips.add(Component.translatable("ldlib.fluid.temperature", new Object[]{FluidHelper.getTemperature(fluidStack)}));
            tooltips.add(
               FluidHelper.isLighterThanAir(fluidStack) ? Component.translatable("ldlib.fluid.state_gas") : Component.translatable("ldlib.fluid.state_liquid")
            );
            tooltips.add(Component.translatable("gtmadvancedhatch.gui.clear_content.tooltips").withStyle(ChatFormatting.GOLD));
         }
      } else {
         tooltips.add(Component.translatable("ldlib.fluid.empty"));
         if (!isShiftDown() && this.lastTankCapacity > min) {
            tooltips.add(Component.translatable("ldlib.fluid.amount", new Object[]{0, AHFormattingUtil.formatLongBucketsToShort(this.lastTankCapacity, min)}));
            tooltips.add(Component.translatable("gtmadvancedhatch.gui.shift_expand_tooltips").withStyle(ChatFormatting.DARK_GRAY));
         } else {
            tooltips.add(Component.translatable("ldlib.fluid.amount", new Object[]{0, this.lastTankCapacity}).append(" " + FluidHelper.getUnit()));
         }

         if (!Platform.isForge()) {
            tooltips.add(Component.literal("\u00a76mB:\u00a7r %d/%d".formatted(0, this.lastTankCapacity * 1000L / FluidHelper.getBucket())).append(" mB"));
         }
      }

      tooltips.addAll(this.getTooltipTexts());
      return tooltips;
   }

   @OnlyIn(Dist.CLIENT)
   public void drawInBackground(@Nonnull GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
      this.drawBackgroundTexture(graphics, mouseX, mouseY);
      if (this.isClientSideWidget && this.fluidTank != null) {
         FluidStack fluidStack = this.fluidTank.getFluidInTank(this.tank);
         long capacity = this.fluidTank.getTankCapacity(this.tank);
         if (capacity != this.lastTankCapacity) {
            this.lastTankCapacity = capacity;
         }

         if (!fluidStack.isFluidEqual(this.lastFluidInTank)) {
            this.lastFluidInTank = fluidStack.copy();
         } else if (fluidStack.getAmount() != this.lastFluidInTank.getAmount()) {
            this.lastFluidInTank.setAmount(fluidStack.getAmount());
         }
      }

      Position pos = this.getPosition();
      Size size = this.getSize();
      FluidStack renderedFluid = this.currentJEIRenderedIngredient != null ? this.currentJEIRenderedIngredient : this.lastFluidInTank;
      if (renderedFluid != null) {
         RenderSystem.disableBlend();
         if (!renderedFluid.isEmpty()) {
            double progress = renderedFluid.getAmount() * 1.0 / Math.max(Math.max(renderedFluid.getAmount(), this.lastTankCapacity), 1L);
            float drawnU = (float)this.fillDirection.getDrawnU(progress);
            float drawnV = (float)this.fillDirection.getDrawnV(progress);
            float drawnWidth = (float)this.fillDirection.getDrawnWidth(progress);
            float drawnHeight = (float)this.fillDirection.getDrawnHeight(progress);
            int width = size.width - 2;
            int height = size.height - 2;
            int x = pos.x + 1;
            int y = pos.y + 1;
            DrawerHelper.drawFluidForGui(
               graphics,
               renderedFluid,
               renderedFluid.getAmount(),
               (int)(x + drawnU * width),
               (int)(y + drawnV * height),
               (int)(width * drawnWidth),
               (int)(height * drawnHeight)
            );
         }

         if (this.showAmount && !renderedFluid.isEmpty()) {
            graphics.pose().pushPose();
            graphics.pose().scale(0.5F, 0.5F, 1.0F);
            long fluidAmount = renderedFluid.getAmount();
            String s = AHFormattingUtil.formatLongBucketsCompactStringBuckets(fluidAmount) + "B";
            Font fontRenderer = Minecraft.getInstance().font;
            graphics.drawString(
               fontRenderer,
               s,
               (int)((pos.x + size.width / 3.0F) * 2.0F - fontRenderer.width(s) + 21.0F),
               (int)((pos.y + size.height / 3.0F + 6.0F) * 2.0F),
               16777215,
               true
            );
            Pair<String, ChatFormatting> progressAndColor = AHUtil.getCapacityProgressAndColor(fluidAmount, this.lastTankCapacity, this.allowClickDrained);
            graphics.drawString(
               fontRenderer,
               (String)progressAndColor.getFirst(),
               (int)((pos.x + size.width / 3.0F) * 2.0F - fontRenderer.width((String)progressAndColor.getFirst()) + 21.0F) + 1,
               (int)(pos.y + size.height / 3.0F + 6.0F) * 2.0F - 20.0F,
               ((ChatFormatting)progressAndColor.getSecond()).getColor(),
               true
            );
            graphics.pose().popPose();
         }

         RenderSystem.enableBlend();
         RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
      }

      this.drawOverlay(graphics, mouseX, mouseY, partialTicks);
      if (this.drawHoverOverlay && this.isMouseOverElement(mouseX, mouseY) && this.getHoverElement(mouseX, mouseY) == this) {
         RenderSystem.colorMask(true, true, true, false);
         DrawerHelper.drawSolidRect(
            graphics, this.getPosition().x + 1, this.getPosition().y + 1, this.getSize().width - 2, this.getSize().height - 2, -2130706433
         );
         RenderSystem.colorMask(true, true, true, true);
      }
   }
}
