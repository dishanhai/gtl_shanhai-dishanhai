// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api.gui;

import com.lowdragmc.lowdraglib.gui.texture.GuiTextureGroup;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget;
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget.WidgetSlotItemTransfer;
import com.lowdragmc.lowdraglib.side.item.IItemTransfer;
import com.lowdragmc.lowdraglib.utils.Position;
import com.lowdragmc.lowdraglib.utils.Size;
import javax.annotation.Nonnull;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

public class LockStackSlotWidget extends SlotWidget {
   protected IGuiTexture occupiedTexture;

   public LockStackSlotWidget(IItemTransfer itemHandler, int slotIndex, int xPosition, int yPosition, boolean canTakeItems, boolean canPutItems) {
      super(itemHandler, slotIndex, xPosition, yPosition, canTakeItems, canPutItems);
   }

   public ItemStack slotClick(int dragType, ClickType clickTypeIn, Player player) {
      return clickTypeIn == ClickType.SWAP && this.slotReference != null && this.slotReference.getItem().getCount() > this.slotReference.getItem().getMaxStackSize()
         ? ItemStack.EMPTY
         : super.slotClick(dragType, clickTypeIn, player);
   }

   public LockStackSlotWidget setOccupiedTexture(IGuiTexture... occupiedTexture) {
      this.occupiedTexture = (IGuiTexture)(occupiedTexture.length > 1 ? new GuiTextureGroup(occupiedTexture) : occupiedTexture[0]);
      return this;
   }

   protected Slot createSlot(IItemTransfer itemHandler, int index) {
      return new LockStackSlotWidget.LockedItemTransfer(itemHandler, index, 0, 0);
   }

   @OnlyIn(Dist.CLIENT)
   public void updateScreen() {
      super.updateScreen();
      if (this.occupiedTexture != null) {
         this.occupiedTexture.updateTick();
      }
   }

   @OnlyIn(Dist.CLIENT)
   protected void drawBackgroundTexture(@NotNull GuiGraphics graphics, int mouseX, int mouseY) {
      Position pos = this.getPosition();
      Size size = this.getSize();
      if (this.getHandler() != null && this.getHandler().hasItem()) {
         if (this.occupiedTexture != null) {
            this.occupiedTexture.draw(graphics, mouseX, mouseY, pos.x, pos.y, size.width, size.height);
         }
      } else if (this.backgroundTexture != null) {
         this.backgroundTexture.draw(graphics, mouseX, mouseY, pos.x, pos.y, size.width, size.height);
      }

      if (this.hoverTexture != null && this.isMouseOverElement(mouseX, mouseY)) {
         this.hoverTexture.draw(graphics, mouseX, mouseY, pos.x, pos.y, size.width, size.height);
      }
   }

   public class LockedItemTransfer extends WidgetSlotItemTransfer implements IUnlimitedStack {
      public LockedItemTransfer(IItemTransfer itemHandler, int index, int xPosition, int yPosition) {
         super(itemHandler, index, xPosition, yPosition);
      }

      public int getMaxStackSize(@Nonnull ItemStack stack) {
         int limit = this.getItemHandler().getSlotLimit(this.getSlotIndex());
         return Math.min(limit, stack.getMaxStackSize() * (limit / 64));
      }
   }
}
