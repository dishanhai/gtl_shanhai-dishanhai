// Author: dishanhai
package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

// GTLCore overwrites the GTCEu entry point at priority 1000. Inject into the merged method.
@Mixin(targets = {"com.gregtechceu.gtceu.client.renderer.MultiblockInWorldPreviewRenderer",
        "org.gtlcore.gtlcore.client.preview.WorldPreview"}, priority = 1100, remap = false)
public abstract class OrbitalWorldPreviewOrientationMixin {
    @Redirect(method = {
            "showPreview(Lnet/minecraft/core/BlockPos;Lcom/gregtechceu/gtceu/api/machine/multiblock/MultiblockControllerMachine;I)V",
            "show(Lnet/minecraft/core/BlockPos;Lcom/gregtechceu/gtceu/api/machine/multiblock/MultiblockControllerMachine;I)Z"
    }, at = @At(value = "INVOKE",
            target = "Lcom/gregtechceu/gtceu/api/machine/multiblock/MultiblockControllerMachine;getFrontFacing()Lnet/minecraft/core/Direction;"))
    private static Direction gtShanhai$worldFront(MultiblockControllerMachine controller) {
        return controller instanceof OrbitalControllerMachine ? Direction.NORTH : controller.getFrontFacing();
    }

    @Redirect(method = {
            "showPreview(Lnet/minecraft/core/BlockPos;Lcom/gregtechceu/gtceu/api/machine/multiblock/MultiblockControllerMachine;I)V",
            "show(Lnet/minecraft/core/BlockPos;Lcom/gregtechceu/gtceu/api/machine/multiblock/MultiblockControllerMachine;I)Z"
    }, at = @At(value = "INVOKE",
            target = "Lcom/gregtechceu/gtceu/api/machine/multiblock/MultiblockControllerMachine;getUpwardsFacing()Lnet/minecraft/core/Direction;"))
    private static Direction gtShanhai$worldUp(MultiblockControllerMachine controller) {
        return controller instanceof OrbitalControllerMachine ? Direction.NORTH : controller.getUpwardsFacing();
    }
}
