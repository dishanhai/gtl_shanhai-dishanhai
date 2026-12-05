// Author: dishanhai
package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerMachine;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.lowdragmc.lowdraglib.utils.BlockInfo;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Map;

@Mixin(targets = {"com.gregtechceu.gtceu.api.gui.widget.PatternPreviewWidget",
        "org.gtlcore.gtlcore.api.gui.PatternPreviewWidget"}, remap = false)
public abstract class OrbitalJeiPreviewMixin {
    @Shadow(remap = false) @Final private MultiblockMachineDefinition controllerDefinition;

    @Redirect(method = "initializePattern", at = @At(value = "INVOKE",
            target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object gtShanhai$omitOrbitalAir(Map<BlockPos, BlockInfo> blocks, Object key, Object info) {
        BlockInfo block = (BlockInfo) info;
        if (block.getBlockState().isAir()
                && controllerDefinition.getBlock() instanceof OrbitalControllerMachine.ControllerBlock) return null;
        return blocks.put((BlockPos) key, block);
    }
}
