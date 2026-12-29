package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.integration.enhancedcore.EnhancedCorePatternBufferCompat;
import com.gregtechceu.gtceu.api.pattern.TraceabilityPredicate;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

/** 仅扩展旧版联合工厂的 X/Q 仓位，固定外壳位置始终沿用原有谓词。 */
@Pseudo
@Mixin(targets = "com.gtl.enhancedcore.common.structure.IntegratedFactoryStructure", remap = false)
public abstract class EnhancedCoreIntegratedFactoryStructureMixin {

    // 6.9.5 builds the shared X/Q predicate before binding any symbols. In 7.5.2
    // materialPorts already accepts the Stellar IO abilities. Its first requiredBlock
    // is the fixed A casing, which must never admit hatches or bypass port limits.
    @WrapOperation(method = "create", require = 0, expect = 0, remap = false,
            slice = @Slice(to = @At(value = "INVOKE", ordinal = 0,
                    target = "Lcom/gregtechceu/gtceu/api/pattern/FactoryBlockPattern;where(CLcom/gregtechceu/gtceu/api/pattern/TraceabilityPredicate;)Lcom/gregtechceu/gtceu/api/pattern/FactoryBlockPattern;")),
            at = @At(value = "INVOKE",
                    target = "Lcom/gtl/enhancedcore/common/registration/MachineRegistrationSupport;requiredBlock(Ljava/lang/String;)Lcom/gregtechceu/gtceu/api/pattern/TraceabilityPredicate;"))
    private static TraceabilityPredicate gtShanhai$patternBufferPredicate(String id,
                                                                         Operation<TraceabilityPredicate> original) {
        return "gtlcore:multi_functional_casing".equals(id)
                ? EnhancedCorePatternBufferCompat.patternBufferPredicate()
                : original.call(id);
    }
}
