package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.common.machine.part.StellarPatternBufferAdmission;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import org.gtlcore.gtlcore.api.pattern.PatternRetryController;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MultiblockControllerMachine.class, remap = false)
public abstract class StellarPatternBufferLoadMixin {

    @Inject(method = "onLoad", at = @At("RETURN"))
    private void shanhai$recheckSavedStructure(CallbackInfo ci) {
        var controller = (MultiblockControllerMachine) (Object) this;
        if (!(controller.getLevel() instanceof ServerLevel level) || !controller.isFormed()
                || !StellarPatternBufferAdmission.appliesTo(controller)) return;

        var retry = (PatternRetryController) controller;
        var server = level.getServer();
        server.tell(new TickTask(server.getTickCount(), () -> {
            // Controllers with their own formation lifecycle unregister from GTL on load.
            if (controller.getLevel() == level && retry.gtlcore$getPatternRetryState().isActive()) {
                retry.gtlcore$onStructureBlockChanged(false);
            }
        }));
    }
}
