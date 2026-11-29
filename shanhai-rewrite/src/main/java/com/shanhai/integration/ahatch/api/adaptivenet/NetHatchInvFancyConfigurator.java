// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api.adaptivenet;

import com.gregtechceu.gtceu.api.gui.fancy.IFancyConfigurator;
import com.gregtechceu.gtceu.data.lang.LangHandler;
import com.lowdragmc.lowdraglib.gui.texture.GuiTextureGroup;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.texture.ResourceTexture;
import com.lowdragmc.lowdraglib.gui.widget.LabelWidget;
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import com.lowdragmc.lowdraglib.misc.ItemStackTransfer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

public class NetHatchInvFancyConfigurator implements IFancyConfigurator {
   final ItemStackTransfer netEnergyOutputSlot;
   final ItemStackTransfer netEnergyInputSlot;
   final ItemStackTransfer netLaserOutputSlot;
   final ItemStackTransfer netLaserInputSlot;

   public NetHatchInvFancyConfigurator(
      ItemStackTransfer netEnergyOutputSlot, ItemStackTransfer netEnergyInputSlot, ItemStackTransfer netLaserOutputSlot, ItemStackTransfer netLaserInputSlot
   ) {
      this.netEnergyOutputSlot = netEnergyOutputSlot;
      this.netEnergyInputSlot = netEnergyInputSlot;
      this.netLaserOutputSlot = netLaserOutputSlot;
      this.netLaserInputSlot = netLaserInputSlot;
   }

   public Component getTitle() {
      return Component.translatable("gtmadvancedhatch.gui.adaptive.title").setStyle(Style.EMPTY.withColor(ChatFormatting.YELLOW));
   }

   public IGuiTexture getIcon() {
      return new GuiTextureGroup(new IGuiTexture[]{new ResourceTexture("gtceu:textures/gui/widget/energy_bar_overlay.png")});
   }

   public Widget createConfigurator() {
      WidgetGroup group = new WidgetGroup(0, 0, 84, 50);
      group.addWidget(new LabelWidget(9, 8, "gtmadvancedhatch.gui.adaptive.title2"));
      group.addWidget(new SlotWidget(this.netEnergyOutputSlot, 0, 5, 20, true, true));
      group.addWidget(new SlotWidget(this.netEnergyInputSlot, 0, 23, 20, true, true));
      group.addWidget(new SlotWidget(this.netLaserOutputSlot, 0, 41, 20, true, true));
      group.addWidget(new SlotWidget(this.netLaserInputSlot, 0, 59, 20, true, true));
      return group;
   }

   public List<Component> getTooltips() {
      ArrayList<Component> list = new ArrayList<>(IFancyConfigurator.super.getTooltips());
      list.addAll(Arrays.stream(LangHandler.getMultiLang("gtmadvancedhatch.gui.adaptive_slot.tooltip").toArray(new MutableComponent[0])).toList());
      return list;
   }
}
