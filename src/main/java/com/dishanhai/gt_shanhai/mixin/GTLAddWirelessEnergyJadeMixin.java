package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.util.WirelessEnergyFormat;
import com.gregtechceu.gtceu.api.GTValues;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import java.math.BigInteger;

@Pseudo
@Mixin(targets = "com.gtladd.gtladditions.integration.jade.provider.WirelessEnergyNetworkTerminalProvider", remap = false)
abstract class GTLAddWirelessEnergyJadeMixin {
    @WrapOperation(method = "appendTooltip", at = @At(value = "INVOKE",
            target = "Lcom/gtladd/gtladditions/utils/CommonUtils;format2Double(D)Ljava/lang/String;"), require = 0)
    private String shanhai$formatBalance(double display, Operation<String> original,
                                         @Local(ordinal = 1) BigInteger magnitude) {
        return magnitude.bitLength() > 53 ? WirelessEnergyFormat.balance(magnitude) : original.call(display);
    }

    @WrapOperation(method = "appendTooltip", at = @At(value = "INVOKE",
            target = "Ljava/lang/String;format(Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/String;"), require = 0)
    private String shanhai$formatVoltageEquivalent(String pattern, Object[] arguments, Operation<String> original,
                                                   @Local(ordinal = 1) BigInteger magnitude, @Local(ordinal = 0) int tier) {
        if (arguments.length == 1 && arguments[0] instanceof Double narrowed && !Double.isFinite(narrowed)) {
            return WirelessEnergyFormat.balance(magnitude.divide(BigInteger.valueOf(GTValues.VEX[tier])));
        }
        return original.call(pattern, arguments);
    }
}
