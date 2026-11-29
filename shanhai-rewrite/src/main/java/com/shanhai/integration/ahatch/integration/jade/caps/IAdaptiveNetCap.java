// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.integration.jade.caps;

import java.util.UUID;

public interface IAdaptiveNetCap {
   default boolean isAutoRebind() {
      return false;
   }

   default boolean isSlaveTerminal() {
      return false;
   }

   UUID getUUID();

   String getName();

   long getFrequency();
}
