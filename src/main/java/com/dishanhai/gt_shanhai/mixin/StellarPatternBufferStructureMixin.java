package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.common.machine.part.StellarPatternBufferAdmission;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.gregtechceu.gtceu.api.pattern.BlockPattern;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = BlockPattern.class, remap = false)
public abstract class StellarPatternBufferStructureMixin {

    @WrapMethod(method = "checkPatternAt(Lcom/gregtechceu/gtceu/api/pattern/MultiblockState;Z)Z")
    private boolean shanhai$checkPatternBuffers(MultiblockState state, boolean savePredicate,
                                               Operation<Boolean> original) {
        var previousError = state.error;
        if (!original.call(state, savePredicate)) return false;
        if (!(state.world instanceof ServerLevel level)) return true;
        return StellarPatternBufferAdmission.check(level, state, previousError);
    }
}
