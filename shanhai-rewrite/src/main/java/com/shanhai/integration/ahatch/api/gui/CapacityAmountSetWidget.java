// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api.gui;

import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.lowdragmc.lowdraglib.gui.util.DrawerHelper;
import com.lowdragmc.lowdraglib.gui.widget.TextFieldWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.utils.Position;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

public class CapacityAmountSetWidget<T> extends Widget {
   private int index = -1;
   private final TextFieldWidget amountText;
   private final IPhantomAmountWidget<T> parentWidget;

   public CapacityAmountSetWidget(int x, int y, IPhantomAmountWidget<T> widget) {
      super(x, y, 80, 30);
      this.parentWidget = widget;
      this.amountText = new TextFieldWidget(x + 3, y + 12, 65, 13, this::getAmountStr, this::setNewAmount)
         .setNumbersOnly(0, Integer.MAX_VALUE)
         .setMaxStringLength(10);
   }

   @OnlyIn(Dist.CLIENT)
   public void setSlotIndexClient(int slotIndex) {
      this.index = slotIndex;
      this.writeClientAction(0, buf -> buf.writeVarInt(this.index));
   }

   public void setSlotIndex(int slotIndex) {
      this.index = slotIndex;
   }

   public String getAmountStr() {
      if (this.index < 0) {
         return "0";
      } else {
         T phantomStack = this.parentWidget.getPhantomStack(this.index);
         return phantomStack != null ? String.valueOf(this.parentWidget.getAmount(this.index)) : "0";
      }
   }

   public void setNewAmount(String amount) {
      try {
         long newAmount = Long.parseLong(amount);
         if (this.index < 0) {
            return;
         }

         T phantomStack = this.parentWidget.getPhantomStack(this.index);
         if (newAmount > 0L && phantomStack != null) {
            this.parentWidget.setAmount(this.index, newAmount);
         }
      } catch (NumberFormatException var5) {
      }
   }

   public void handleClientAction(int id, FriendlyByteBuf buffer) {
      super.handleClientAction(id, buffer);
      if (id == 0) {
         this.index = buffer.readVarInt();
      }
   }

   @OnlyIn(Dist.CLIENT)
   public void drawInBackground(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
      super.drawInBackground(graphics, mouseX, mouseY, partialTicks);
      Position position = this.getPosition();
      GuiTextures.BACKGROUND.draw(graphics, mouseX, mouseY, position.x, position.y, 80, 30);
      DrawerHelper.drawStringSized(graphics, "Amount", position.x + 3, position.y + 3, 4210752, false, 1.0F, false);
      GuiTextures.DISPLAY.draw(graphics, mouseX, mouseY, position.x + 3, position.y + 11, 65, 14);
   }

   public TextFieldWidget getAmountText() {
      return this.amountText;
   }
}
