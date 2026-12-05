// Author: dishanhai
package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.client.renderer.MultiblockInWorldPreviewRenderer;
import com.lowdragmc.lowdraglib.utils.BlockInfo;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Map;

@Mixin(value = MultiblockInWorldPreviewRenderer.class, priority = 1100, remap = false)
public abstract class OrbitalGtWorldPreviewMixin {
    @Redirect(method = "showPreview", at = @At(value = "INVOKE",
            target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"))
    private static Object gtShanhai$omitOrbitalAir(Map<BlockPos, BlockInfo> blocks, Object key, Object info,
                                                  BlockPos pos, MultiblockControllerMachine controller, int ticks) {
        BlockInfo block = (BlockInfo) info;
        if (controller instanceof OrbitalControllerMachine && block.getBlockState().isAir()) return null;
        return blocks.put((BlockPos) key, block);
    }
}
