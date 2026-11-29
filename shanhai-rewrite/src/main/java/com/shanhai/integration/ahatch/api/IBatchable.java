// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api;

import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.gui.fancy.ConfiguratorPanel;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyConfigurator;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyConfiguratorButton.Toggle;
import com.gregtechceu.gtceu.api.machine.feature.IFancyUIMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

public interface IBatchable extends IMultiPart {
   default boolean isBatchEnable() {
      return false;
   }

   void setBatchEnable(boolean var1);

   default void attachConfigurators(ConfiguratorPanel configuratorPanel) {
      // 反编译原文是 `super.attachConfigurators(configuratorPanel)` —— 在 interface 里非法。
      // Java 只允许「直接父接口.super.方法()」：IBatchable 直接 extends IMultiPart（后者 extends
      // IFancyUIMachine，attachConfigurators 是 IFancyUIMachine 的 default 方法），
      // 所以必须写成 IMultiPart.super.xxx —— 编译出的 invokespecial 目标与原字节码一致。
      IMultiPart.super.attachConfigurators(configuratorPanel);
      configuratorPanel.attachConfigurators(
         new IFancyConfigurator[]{
            new Toggle(
                  GuiTextures.BUTTON_ALLOW_IMPORT_EXPORT.getSubTexture(0.0, 0.0, 1.0, 0.5),
                  GuiTextures.BUTTON_ALLOW_IMPORT_EXPORT.getSubTexture(0.0, 0.5, 1.0, 0.5),
                  this::isBatchEnable,
                  (clickData, pressed) -> this.setBatchEnable(pressed)
               )
               .setTooltipsSupplier(
                  pressed -> List.of(
                     Component.translatable("gtmadvancedhatch.gui.batch")
                        .setStyle(Style.EMPTY.withColor(ChatFormatting.YELLOW))
                        .append(Component.translatable(pressed ? "gtmadvancedhatch.gui.universe.yes" : "gtmadvancedhatch.gui.universe.no")),
                     Component.translatable("gtmadvancedhatch.gui.batch.info")
                  )
               )
         }
      );
   }
}
