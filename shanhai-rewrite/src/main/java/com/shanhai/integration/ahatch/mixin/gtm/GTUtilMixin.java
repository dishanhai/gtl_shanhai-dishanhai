// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.mixin.gtm;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.utils.GTUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({GTUtil.class})
public class GTUtilMixin {
   @Inject(
      remap = false,
      method = {"getFloorTierByVoltage"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private static void getFloorTierByVoltage(long voltage, CallbackInfoReturnable<Byte> cir) {
      cir.setReturnValue((byte)Math.max(0, GTUtil.nearestLesserOrEqual(GTValues.V, voltage)));
   }
}
