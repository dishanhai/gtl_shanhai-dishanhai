package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftControllerMachine;
import com.dishanhai.gt_shanhai.integration.gtlcore.PatternPreviewSearchGuard;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.pattern.BlockPattern;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** GTLCore JEI preview compatibility for pattern searches and controller focus. */
@Mixin(targets = "org.gtlcore.gtlcore.api.gui.PatternPreviewWidget", remap = false)
public abstract class GTLCorePatternPreviewCompatibilityMixin {

    @Redirect(method = "loadControllerFormed", at = @At(value = "INVOKE",
            target = "Lcom/gregtechceu/gtceu/api/pattern/BlockPattern;checkPatternAt(Lcom/gregtechceu/gtceu/api/pattern/MultiblockState;Z)Z"),
            remap = false)
    private boolean gtShanhai$guardExpensivePreviewSearch(BlockPattern pattern, MultiblockState state,
                                                           boolean savePredicate) {
        if (PatternPreviewSearchGuard.shouldSkip(pattern.aisleRepetitions)) {
            return false;
        }
        return pattern.checkPatternAt(state, savePredicate);
    }

    // The console faces the east landing. GT's north-facing coordinate system stays fixed.
    @Redirect(method = "focusController()V", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lcom/gregtechceu/gtceu/api/machine/multiblock/MultiblockControllerMachine;getFrontFacing()Lnet/minecraft/core/Direction;"),
            require = 0, expect = 0, remap = false)
    private Direction gtShanhai$focusControllerFacing(MultiblockControllerMachine controller) {
        return controller instanceof HelioliftControllerMachine ? Direction.EAST : controller.getFrontFacing();
    }
}
