// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.common.data;

import com.gregtechceu.gtceu.api.item.ComponentItem;
import com.gregtechceu.gtceu.api.registry.registrate.CompassNode;
import com.gregtechceu.gtceu.common.data.GTCompassSections;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.tterrag.registrate.builders.ItemBuilder;
import com.tterrag.registrate.util.entry.ItemEntry;
import com.shanhai.integration.ahatch.api.NetDataItemBehavior;
import com.shanhai.integration.ahatch.common.AHRegistration;

public class AHItems {
   public static ItemEntry<ComponentItem> TOOL_NET_DATA_STICK = ((ItemBuilder)((ItemBuilder)AHRegistration.registrate
            .item("net_data_stick", ComponentItem::create)
            .lang("Net Data Stick")
            .onRegister(GTItems.attach(new NetDataItemBehavior())))
         .onRegister(GTItems.compassNode(GTCompassSections.COMPONENTS, new CompassNode[0])))
      .register();

   public static void init() {
   }

   static {
      AHRegistration.registrate.creativeModeTab(() -> AHTabs.BASE_TAB);
   }
}
