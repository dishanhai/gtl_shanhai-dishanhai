// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api.gui;

import com.gregtechceu.gtceu.api.gui.widget.ScrollablePhantomFluidWidget;
import com.gregtechceu.gtceu.utils.GTUtil;
import com.lowdragmc.lowdraglib.Platform;
import com.lowdragmc.lowdraglib.gui.texture.GuiTextureGroup;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.texture.ResourceTexture;
import com.lowdragmc.lowdraglib.gui.util.DrawerHelper;
import com.lowdragmc.lowdraglib.misc.FluidStorage;
import com.lowdragmc.lowdraglib.side.fluid.FluidHelper;
import com.lowdragmc.lowdraglib.side.fluid.FluidStack;
import com.lowdragmc.lowdraglib.side.fluid.FluidTransferHelper;
import com.lowdragmc.lowdraglib.side.fluid.IFluidTransfer;
import com.lowdragmc.lowdraglib.utils.ColorUtils;
import com.lowdragmc.lowdraglib.utils.Position;
import com.lowdragmc.lowdraglib.utils.Size;
import com.mojang.blaze3d.systems.RenderSystem;
import com.shanhai.integration.ahatch.api.IConfigTransfer;
import com.shanhai.integration.ahatch.util.AHFormattingUtil;
import com.shanhai.integration.ahatch.util.AHUtil;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.annotation.Nonnull;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

public class PhantomFluidCapacityWidget extends ScrollablePhantomFluidWidget implements IPhantomAmountWidget<FluidStack> {
   private final Supplier<FluidStack> phantomFluidGetter;
   private final Consumer<FluidStack> phantomFluidSetter;
   FluidStack currentJEIRenderedIngredient;
   private static IGuiTexture lockTexture = new GuiTextureGroup(
      new IGuiTexture[]{new ResourceTexture("gtceu:textures/gui/widget/button_lock.png").scale(0.65F)}
   );
   protected long maxCapacity;
   protected boolean lockScroll = true;
   protected boolean isWarned = false;
   private IConfigTransfer<FluidStorage[], FluidStorage, FluidStack> icFluidTank;

   public PhantomFluidCapacityWidget(
      @Nonnull IConfigTransfer<FluidStorage[], FluidStorage, FluidStack> cTransfer,
      @Nonnull IFluidTransfer fluidTank,
      long currentCapacity,
      long maxCapacity,
      int tank,
      int x,
      int y,
      int width,
      int height
   ) {
      this(cTransfer, currentCapacity, maxCapacity, tank, x, y, width, height, () -> cTransfer.getLockedRef()[tank].getFluid(), f -> {
         if (f != null && !f.isEmpty()) {
            if (fluidTank.getFluidInTank(tank).isEmpty() || fluidTank.getFluidInTank(tank).getFluid() == f.getFluid()) {
               cTransfer.setLocked(true, tank, f.copy());
            }
         } else {
            cTransfer.setLocked(false, tank);
         }
      });
   }

   public PhantomFluidCapacityWidget(
      @Nonnull IConfigTransfer<FluidStorage[], FluidStorage, FluidStack> cTransfer,
      long currentCapacity,
      long maxCapacity,
      int tank,
      int x,
      int y,
      int width,
      int height,
      Supplier<FluidStack> phantomFluidGetter,
      Consumer<FluidStack> phantomFluidSetter
   ) {
      super((IFluidTransfer)cTransfer.getIndexLocked(tank), tank, x, y, width, height, phantomFluidGetter, phantomFluidSetter);
      this.icFluidTank = cTransfer;
      this.lastTankCapacity = currentCapacity;
      this.maxCapacity = maxCapacity;
      this.phantomFluidGetter = phantomFluidGetter;
      this.phantomFluidSetter = phantomFluidSetter;
   }

   @Override
   public long getAmount(int slot) {
      return this.lastTankCapacity;
   }

   @Override
   public void setAmount(int slot, long capacity) {
      this.lastTankCapacity = capacity;
   }

   public FluidStack getPhantomStack(int slot) {
      return this.lastPhantomStack;
   }

   @OnlyIn(Dist.CLIENT)
   public boolean mouseWheelMove(double mouseX, double mouseY, double wheelDelta) {
      if (this.isMouseOverElement(mouseX, mouseY) && !this.lockScroll) {
         long newCapacity = this.getNewCapacity(wheelDelta > 0.0 ? 1 : -1);
         this.writeClientAction(65537, buf -> buf.writeLong(newCapacity));
         return true;
      } else {
         return false;
      }
   }

   private long getNewCapacity(int wheel) {
      if (GTUtil.isCtrlDown()) {
         long multi = 2L;
         if (GTUtil.isShiftDown()) {
            multi *= 2L;
         }

         if (GTUtil.isAltDown()) {
            multi *= 4L;
         }

         return wheel > 0
            ? Math.min(this.maxCapacity, AHUtil.multiplyWithLongBounds(this.getAmount(this.tank), multi))
            : AHUtil.divWithLongBounds(this.getAmount(this.tank), multi);
      } else {
         long add = wheel;
         if (GTUtil.isShiftDown()) {
            add *= 10L;
            if (GTUtil.isAltDown()) {
               add *= 10L;
            }
         }

         if (!GTUtil.isAltDown()) {
            add *= 1000L;
         }

         return Math.min(this.maxCapacity, AHUtil.addWithLongBounds(this.getAmount(this.tank), add));
      }
   }

   @OnlyIn(Dist.CLIENT)
   public boolean mouseClicked(double mouseX, double mouseY, int button) {
      if (this.isMouseOverElement(mouseX, mouseY)) {
         if (this.isClientSideWidget) {
            this.handlePhantomClick();
         } else if (button == 0) {
            this.writeClientAction(1, buffer -> {});
         } else if (button == 1) {
            this.writeClientAction(2, buffer -> {});
         } else if (button == 2) {
            this.writeClientAction(3, buffer -> buffer.writeBoolean(isCtrlDown()));
         }

         return true;
      } else {
         return false;
      }
   }

   @OnlyIn(Dist.DEDICATED_SERVER)
   public void handleClientAction(int id, FriendlyByteBuf buffer) {
      switch (id) {
         case 1:
            this.handlePhantomClick();
            break;
         case 2:
            super.handleClientAction(2, buffer);
            break;
         case 3:
            this.handleMiddleClick(buffer.readBoolean());
            break;
         case 65537:
            this.handleScrollAction(buffer.readLong());
            break;
         default:
            super.handleClientAction(id, buffer);
      }

      this.detectAndSendChanges();
   }

   @OnlyIn(Dist.DEDICATED_SERVER)
   private void handleScrollAction(long newAmount) {
      if (this.getFluidTank() != null) {
         if (this.icFluidTank.isTruncate(this.tank, newAmount) && !this.isWarned) {
            this.setWarnedAndWrite(true);
            this.reverseLockScroll();
         } else {
            this.setWarnedAndWrite(false);
            this.icFluidTank.newCapacity(this.tank, Math.max(newAmount, 0L));
         }
      }
   }

   @OnlyIn(Dist.DEDICATED_SERVER)
   private void handleMiddleClick(boolean isCtrlDown) {
      if (!isCtrlDown || this.lockScroll) {
         this.reverseLockScroll();
      } else if (this.getFluidTank() != null) {
         if (this.icFluidTank.isTruncate(this.tank, 0L) && !this.isWarned) {
            this.setWarnedAndWrite(true);
            this.reverseLockScroll();
         } else {
            this.setWarnedAndWrite(false);
            this.icFluidTank.newCapacity(this.tank, 0L);
         }
      }
   }

   private void setWarnedAndWrite(boolean setTo) {
      this.isWarned = setTo;
      this.writeUpdateInfo(7, buf -> buf.writeBoolean(setTo));
   }

   private void reverseLockScroll() {
      this.lockScroll = !this.lockScroll;
      this.writeUpdateInfo(6, buf -> buf.writeBoolean(this.lockScroll));
   }

   @OnlyIn(Dist.CLIENT)
   public void readUpdateInfo(int id, FriendlyByteBuf buffer) {
      switch (id) {
         case 6:
            this.lockScroll = buffer.readBoolean();
            break;
         case 7:
            this.isWarned = buffer.readBoolean();
            break;
         default:
            super.readUpdateInfo(id, buffer);
      }
   }

   @OnlyIn(Dist.DEDICATED_SERVER)
   private void handlePhantomClick() {
      ItemStack itemStack = this.gui.getModularUIContainer().getCarried().copy();
      if (!itemStack.isEmpty()) {
         itemStack.setCount(1);
         IFluidTransfer handler = FluidTransferHelper.getFluidTransfer(this.gui.entityPlayer, this.gui.getModularUIContainer());
         if (handler != null) {
            FluidStack resultFluid = handler.drain(2147483647L, true);
            if (this.phantomFluidSetter != null) {
               this.phantomFluidSetter.accept(resultFluid);
            }
         }
      } else if (this.phantomFluidSetter != null) {
         this.phantomFluidSetter.accept(FluidStack.empty());
      }
   }

   @OnlyIn(Dist.CLIENT)
   public void drawInBackground(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
      this.drawBackgroundTexture(graphics, 0, 0);
      if (this.isClientSideWidget && this.fluidTank != null) {
         FluidStack fluidStack = this.fluidTank.getFluidInTank(this.tank);
         long capacity = this.fluidTank.getTankCapacity(this.tank);
         if (capacity != this.getAmount(-1)) {
            this.setAmount(-1, capacity);
         }

         if (!fluidStack.isFluidEqual(this.lastFluidInTank)) {
            this.lastFluidInTank = fluidStack.copy();
         } else if (fluidStack.getAmount() != this.lastFluidInTank.getAmount()) {
            this.lastFluidInTank.setAmount(fluidStack.getAmount());
         }
      }

      Position pos = this.getPosition();
      Size size = this.getSize();
      RenderSystem.disableBlend();
      if (this.lastFluidInTank != null && !this.lastFluidInTank.isEmpty()) {
         double progress = this.lastFluidInTank.getAmount() * 1.0 / Math.max(Math.max(this.lastFluidInTank.getAmount(), this.getAmount(-1)), 1L);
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
            this.lastFluidInTank,
            this.lastFluidInTank.getAmount(),
            (int)(x + drawnU * width),
            (int)(y + drawnV * height),
            (int)(width * drawnWidth),
            (int)(height * drawnHeight)
         );
      }

      this.drawOverlay(graphics, mouseX, mouseY, partialTicks);
      if (this.showAmount) {
         graphics.pose().pushPose();
         graphics.pose().scale(0.5F, 0.5F, 1.0F);
         String s = "/" + AHFormattingUtil.formatLongBucketsCompactStringBuckets(this.getAmount(-1)) + "B";
         Font fontRenderer = Minecraft.getInstance().font;
         graphics.drawString(
            fontRenderer,
            s,
            (int)((pos.x + size.width / 3.0F) * 2.0F - fontRenderer.width(s) + 21.0F),
            (int)((pos.y + size.height / 3.0F + 6.0F) * 2.0F),
            16777215,
            true
         );
         graphics.pose().popPose();
      }

      if (this.lockScroll && lockTexture != null) {
         lockTexture.draw(graphics, mouseX, mouseY, pos.x + 6, pos.y - 6, size.width, size.height);
      }

      if (this.isWarned) {
         graphics.pose().pushPose();
         float tickBy20 = AHUtil.tickAndWaitByNumberCycle(partialTicks, 10, 10);
         graphics.renderOutline(pos.x, pos.y, size.width, size.height, ColorUtils.color((int)(255.0F * tickBy20), 255, 0, 0));
         graphics.pose().popPose();
      }

      RenderSystem.enableBlend();
      RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
   }

   public List<Component> getFullTooltipTexts() {
      long min = 128000L;
      ArrayList<Component> tooltips = new ArrayList<>();
      FluidStack fluidStack = this.currentJEIRenderedIngredient != null ? this.currentJEIRenderedIngredient : this.lastFluidInTank;
      if (fluidStack != null && !fluidStack.isEmpty()) {
         tooltips.add(FluidHelper.getDisplayName(fluidStack));
         if (!isShiftDown() && (fluidStack.getAmount() > min || this.getAmount(-1) > min)) {
            tooltips.add(
               Component.translatable(
                  "ldlib.fluid.amount",
                  new Object[]{
                     AHFormattingUtil.formatLongBucketsToShort(fluidStack.getAmount(), min), AHFormattingUtil.formatLongBucketsToShort(this.getAmount(-1), min)
                  }
               )
            );
            if (!Platform.isForge()) {
               tooltips.add(
                  Component.literal(
                        "\u00a76mB:\u00a7r %d/%d"
                           .formatted(fluidStack.getAmount() * 1000L / FluidHelper.getBucket(), this.getAmount(-1) * 1000L / FluidHelper.getBucket())
                     )
                     .append(" mB")
               );
            }

            tooltips.add(Component.translatable("ldlib.fluid.temperature", new Object[]{FluidHelper.getTemperature(fluidStack)}));
            tooltips.add(
               FluidHelper.isLighterThanAir(fluidStack) ? Component.translatable("ldlib.fluid.state_gas") : Component.translatable("ldlib.fluid.state_liquid")
            );
            if (this.getAmount(-1) != 0L) {
               tooltips.add(Component.translatable("gtmadvancedhatch.gui.clear_phantom_capacity.tooltips").withStyle(ChatFormatting.GOLD));
            }

            tooltips.add(Component.translatable("gtmadvancedhatch.gui.shift_expand_tooltips").withStyle(ChatFormatting.DARK_GRAY));
         } else {
            tooltips.add(
               Component.translatable("ldlib.fluid.amount", new Object[]{fluidStack.getAmount(), this.getAmount(-1)}).append(" " + FluidHelper.getUnit())
            );
            if (!Platform.isForge()) {
               tooltips.add(
                  Component.literal(
                        "\u00a76mB:\u00a7r %d/%d"
                           .formatted(fluidStack.getAmount() * 1000L / FluidHelper.getBucket(), this.getAmount(-1) * 1000L / FluidHelper.getBucket())
                     )
                     .append(" mB")
               );
            }

            tooltips.add(Component.translatable("ldlib.fluid.temperature", new Object[]{FluidHelper.getTemperature(fluidStack)}));
            tooltips.add(
               FluidHelper.isLighterThanAir(fluidStack) ? Component.translatable("ldlib.fluid.state_gas") : Component.translatable("ldlib.fluid.state_liquid")
            );
            if (!isShiftDown() && this.getAmount(-1) != 0L) {
               tooltips.add(Component.translatable("gtmadvancedhatch.gui.clear_phantom_capacity.tooltips").withStyle(ChatFormatting.GOLD));
            }
         }
      } else {
         tooltips.add(Component.translatable("ldlib.fluid.empty"));
         if (!isShiftDown() && this.getAmount(-1) > min) {
            tooltips.add(Component.translatable("ldlib.fluid.amount", new Object[]{0, AHFormattingUtil.formatLongBucketsToShort(this.getAmount(-1), min)}));
            if (this.getAmount(-1) != 0L) {
               tooltips.add(Component.translatable("gtmadvancedhatch.gui.clear_phantom_capacity.tooltips").withStyle(ChatFormatting.GOLD));
            }

            tooltips.add(Component.translatable("gtmadvancedhatch.gui.shift_expand_tooltips").withStyle(ChatFormatting.DARK_GRAY));
         } else {
            tooltips.add(Component.translatable("ldlib.fluid.amount", new Object[]{0, this.getAmount(-1)}).append(" " + FluidHelper.getUnit()));
            if (this.getAmount(-1) != 0L) {
               tooltips.add(Component.translatable("gtmadvancedhatch.gui.clear_phantom_capacity.tooltips").withStyle(ChatFormatting.GOLD));
            }
         }

         if (!Platform.isForge()) {
            tooltips.add(Component.literal("\u00a76mB:\u00a7r %d/%d".formatted(0, this.getAmount(-1) * 1000L / FluidHelper.getBucket())).append(" mB"));
         }
      }

      tooltips.addAll(this.getTooltipTexts());
      return tooltips;
   }

   public static void setLockTexture(final IGuiTexture lockTexture) {
      PhantomFluidCapacityWidget.lockTexture = lockTexture;
   }

   public void setMaxCapacity(final long maxCapacity) {
      this.maxCapacity = maxCapacity;
   }

   public void setLockScroll(final boolean lockScroll) {
      this.lockScroll = lockScroll;
   }

   public void setWarned(final boolean isWarned) {
      this.isWarned = isWarned;
   }

   public IConfigTransfer<FluidStorage[], FluidStorage, FluidStack> getIcFluidTank() {
      return this.icFluidTank;
   }
}
