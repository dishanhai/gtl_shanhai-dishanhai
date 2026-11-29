// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.common;

import com.gregtechceu.gtceu.api.registry.registrate.GTRegistrate;
import net.minecraft.resources.ResourceKey;

public class AHRegistration {
   public static GTRegistrate registrate = GTRegistrate.create("gtmadvancedhatch");

   private AHRegistration() {
   }

   static {
      registrate.defaultCreativeTab((ResourceKey)null);
   }
}
