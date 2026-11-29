// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.common.data;

import com.gregtechceu.gtceu.common.data.GTCreativeModeTabs.RegistrateDisplayItemsGenerator;
import com.tterrag.registrate.util.entry.RegistryEntry;
import com.shanhai.integration.ahatch.GTMAdvancedHatch;
import com.shanhai.integration.ahatch.common.AHRegistration;
import net.minecraft.world.item.CreativeModeTab;

public class AHTabs {
   public static final RegistryEntry<CreativeModeTab> BASE_TAB = AHRegistration.registrate
      .defaultCreativeTab(
         "base_tab",
         builder -> builder.icon(() -> AHItems.TOOL_NET_DATA_STICK.asStack())
            .displayItems(new RegistrateDisplayItemsGenerator("base_tab", AHRegistration.registrate))
            .title(AHRegistration.registrate.addLang("itemGroup", GTMAdvancedHatch.id("base_tab"), "GTMAdvancedHatch"))
            .build()
      )
      .register();

   public static void init() {
   }
}
