// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api.adaptivenet;

import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyConfigurator;
import com.gregtechceu.gtceu.data.lang.LangHandler;
import com.hepdd.gtmthings.api.capability.IBindable;
import com.hepdd.gtmthings.utils.TeamUtil;
import com.lowdragmc.lowdraglib.gui.texture.GuiTextureGroup;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.widget.ButtonWidget;
import com.lowdragmc.lowdraglib.gui.widget.LabelWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import com.shanhai.integration.ahatch.common.data.MachinesConstants;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.player.Player;

public class BindUUIDFancyConfigurator implements IFancyConfigurator {
   IBindable bindable;

   public BindUUIDFancyConfigurator(IBindable bindable) {
      this.bindable = bindable;
   }

   public Component getTitle() {
      return Component.translatable("gtmadvancedhatch.gui.bind_uuid.title").setStyle(Style.EMPTY.withColor(ChatFormatting.YELLOW));
   }

   public IGuiTexture getIcon() {
      return new GuiTextureGroup(new IGuiTexture[]{GuiTextures.BUTTON_LOCK});
   }

   public Widget createConfigurator() {
      WidgetGroup group = new WidgetGroup(0, 0, 60, 50);
      group.addWidget(new LabelWidget(9, 8, "gtmadvancedhatch.gui.binduuid.title2"));
      group.addWidget(
         new ButtonWidget(group.getSize().width / 2 - 9, 20, 18, 18, GuiTextures.MAINTENANCE_BUTTON, data -> this.bindUUID(group.getGui().entityPlayer))
            .setHoverTooltips(new String[]{"gtmadvancedhatch.gui.binduuid.button.tooltip"})
      );
      return group;
   }

   private void bindUUID(Player player) {
      if (this.bindable.getUUID().equals(MachinesConstants.UUID_ZERO)) {
         this.bindable.setUUID(TeamUtil.getTeamUUID(player.getUUID()));
      } else {
         this.bindable.setUUID(MachinesConstants.UUID_ZERO);
      }
   }

   public List<Component> getTooltips() {
      ArrayList<Component> list = new ArrayList<>(IFancyConfigurator.super.getTooltips());
      list.addAll(Arrays.stream(LangHandler.getMultiLang("gtmadvancedhatch.gui.binduuid.tooltip").toArray(new MutableComponent[0])).toList());
      return list;
   }
}
