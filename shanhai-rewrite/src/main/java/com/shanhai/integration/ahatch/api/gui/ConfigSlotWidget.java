// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api.gui;

import com.lowdragmc.lowdraglib.gui.util.DrawerHelper;
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget;
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget.WidgetSlotItemTransfer;
import com.lowdragmc.lowdraglib.misc.ItemStackTransfer;
import com.lowdragmc.lowdraglib.side.item.IItemTransfer;
import com.lowdragmc.lowdraglib.utils.Position;
import com.lowdragmc.lowdraglib.utils.Size;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.datafixers.util.Pair;
import com.shanhai.integration.ahatch.api.ConfigNotifiableItemStack;
import com.shanhai.integration.ahatch.api.IConfigTransfer;
import com.shanhai.integration.ahatch.util.AHFormattingUtil;
import com.shanhai.integration.ahatch.util.AHUtil;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

public class ConfigSlotWidget extends SlotWidget {
   @Nullable
   ItemStack currentJEIRenderedIngredient;
   IConfigTransfer<ItemStackTransfer, ItemStack, ItemStack> icItemTransfer;
   public int slot;
   public int lastSlotCapacity;

   protected Slot createSlot(IItemTransfer itemHandler, int index) {
      return new ConfigSlotWidget.ConfigWidgetSlotItemTransfer(itemHandler, index, 0, 0);
   }

   public ConfigSlotWidget(
      IConfigTransfer<ItemStackTransfer, ItemStack, ItemStack> icItemTransfer,
      IItemTransfer itemHandler,
      int slotIndex,
      int xPosition,
      int yPosition,
      boolean canTakeItems,
      boolean canPutItems
   ) {
      super(itemHandler, slotIndex, xPosition, yPosition, canTakeItems, canPutItems);
      this.icItemTransfer = icItemTransfer;
      this.slot = slotIndex;
   }

   public ItemStack slotClick(int dragType, ClickType clickTypeIn, Player player) {
      return clickTypeIn == ClickType.SWAP && this.slotReference != null && this.slotReference.getItem().getCount() > this.slotReference.getItem().getMaxStackSize()
         ? ItemStack.EMPTY
         : super.slotClick(dragType, clickTypeIn, player);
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
         if (this.slotReference != null) {
            this.slotReference.set(ItemStack.EMPTY);
         }

         if (this.changeListener != null) {
            this.changeListener.run();
         }
      } else {
         super.handleClientAction(id, buffer);
      }
   }

   public void writeInitialData(FriendlyByteBuf buffer) {
      buffer.writeBoolean(this.icItemTransfer != null);
      if (this.icItemTransfer != null && this.icItemTransfer instanceof ConfigNotifiableItemStack cStack) {
         this.lastSlotCapacity = (int)this.icItemTransfer.getCapacity(this.slot);
         buffer.writeVarInt(this.lastSlotCapacity);
      }
   }

   public void readInitialData(FriendlyByteBuf buffer) {
      if (buffer.readBoolean()) {
         this.lastSlotCapacity = buffer.readVarInt();
      }
   }

   public void detectAndSendChanges() {
      if (this.icItemTransfer != null && this.icItemTransfer instanceof ConfigNotifiableItemStack cStack) {
         int capacity = (int)this.icItemTransfer.getCapacity(this.slot);
         if (capacity != this.lastSlotCapacity) {
            this.lastSlotCapacity = capacity;
            this.writeUpdateInfo(0, buffer -> buffer.writeVarLong(this.lastSlotCapacity));
         }
      }
   }

   public void readUpdateInfo(int id, FriendlyByteBuf buffer) {
      switch (id) {
         case 0:
            this.lastSlotCapacity = buffer.readVarInt();
            break;
         default:
            super.readUpdateInfo(id, buffer);
      }
   }

   @OnlyIn(Dist.CLIENT)
   public void drawInForeground(@Nonnull GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
      if (this.slotReference != null && this.drawHoverTips && this.isMouseOverElement(mouseX, mouseY) && this.getHoverElement(mouseX, mouseY) == this) {
         ItemStack stack = this.slotReference.getItem();
         if (this.gui != null) {
            this.gui.getModularUIGui().setHoveredSlot(this.slotReference);
            this.gui.getModularUIGui().setHoverTooltip(this.getFullTooltipTexts(), stack, (Font)null, (TooltipComponent)stack.getTooltipImage().orElse(null));
         } else {
            super.drawInForeground(graphics, mouseX, mouseY, partialTicks);
         }
      } else {
         super.drawInForeground(graphics, mouseX, mouseY, partialTicks);
      }
   }

   public List<Component> getFullTooltipTexts() {
      if (this.slotReference == null) {
         return Collections.emptyList();
      } else {
         long min = 102400L;
         int capacity = this.lastSlotCapacity;
         ArrayList<Component> tooltips = new ArrayList<>();
         ItemStack itemStack = this.currentJEIRenderedIngredient == null ? this.getRealStack(this.slotReference.getItem()) : this.currentJEIRenderedIngredient;
         if (itemStack != null && !itemStack.isEmpty()) {
            Pair<String, ChatFormatting> progressAndColor = AHUtil.getCapacityProgressAndColor(itemStack.getCount(), capacity, this.canPutItems);
            tooltips.add(
               Component.literal("")
                  .append(itemStack.getDisplayName())
                  .append(Component.literal((String)progressAndColor.getFirst()).withStyle((ChatFormatting)progressAndColor.getSecond()))
            );
            if (isShiftDown() || itemStack.getCount() <= min && capacity <= min) {
               tooltips.add(Component.translatable("ldlib.fluid.amount", new Object[]{itemStack.getCount(), capacity}));
               tooltips.add(Component.translatable("gtmadvancedhatch.gui.clear_content.tooltips").withStyle(ChatFormatting.GOLD));
            } else {
               tooltips.add(
                  Component.translatable(
                     "ldlib.fluid.amount",
                     new Object[]{AHFormattingUtil.formatLongToShort(itemStack.getCount(), min), AHFormattingUtil.formatLongToShort(capacity, min)}
                  )
               );
               tooltips.add(Component.translatable("gtmadvancedhatch.gui.clear_content.tooltips").withStyle(ChatFormatting.GOLD));
               tooltips.add(Component.translatable("gtmadvancedhatch.gui.shift_expand_tooltips").withStyle(ChatFormatting.DARK_GRAY));
            }
         } else {
            tooltips.add(Component.translatable("ldlib.fluid.empty"));
            if (!isShiftDown() && capacity > min) {
               tooltips.add(Component.translatable("ldlib.fluid.amount", new Object[]{0, AHFormattingUtil.formatLongToShort(capacity, min)}));
               tooltips.add(Component.translatable("gtmadvancedhatch.gui.shift_expand_tooltips").withStyle(ChatFormatting.DARK_GRAY));
            } else {
               tooltips.add(Component.translatable("ldlib.fluid.amount", new Object[]{0, capacity}));
            }
         }

         tooltips.addAll(this.getTooltipTexts());
         return tooltips;
      }
   }

   public void drawInBackground(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
      this.drawBackgroundTexture(graphics, mouseX, mouseY);
      Position pos = this.getPosition();
      Size size = this.getSize();
      if (this.slotReference != null) {
         ItemStack itemStack = this.currentJEIRenderedIngredient == null ? this.getRealStack(this.slotReference.getItem()) : this.currentJEIRenderedIngredient;
         if (!itemStack.isEmpty()) {
            DrawerHelper.drawItemStack(graphics, itemStack, pos.x + 1, pos.y + 1, -1, (String)null);
            graphics.pose().pushPose();
            graphics.pose().scale(0.5F, 0.5F, 1.0F);
            Font fontRenderer = Minecraft.getInstance().font;
            Pair<String, ChatFormatting> progressAndColor = AHUtil.getCapacityProgressAndColor(itemStack.getCount(), this.lastSlotCapacity, this.canPutItems);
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
      }

      this.drawOverlay(graphics, mouseX, mouseY, partialTicks);
      if (this.drawHoverOverlay && this.isMouseOverElement(mouseX, mouseY) && this.getHoverElement(mouseX, mouseY) == this) {
         RenderSystem.colorMask(true, true, true, false);
         DrawerHelper.drawSolidRect(graphics, this.getPosition().x + 1, this.getPosition().y + 1, 16, 16, -2130706433);
         RenderSystem.colorMask(true, true, true, true);
      }
   }

   public class ConfigWidgetSlotItemTransfer extends WidgetSlotItemTransfer implements IUnlimitedStack {
      public ConfigWidgetSlotItemTransfer(IItemTransfer itemHandler, int index, int xPosition, int yPosition) {
         super(itemHandler, index, xPosition, yPosition);
      }

      public int getMaxStackSize(@Nonnull ItemStack stack) {
         return this.getItemHandler().getSlotLimit(this.getSlotIndex());
      }
   }
}
