// Author: dishanhai
package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.renderer.heliolift.HelioliftBlockMask;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.chunk.RenderChunkRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = RenderChunkRegion.class, remap = false)
abstract class HelioliftChunkRegionMixin {
    @Unique private HelioliftBlockMask.View gtShanhai$heliolift;

    @Inject(method = "<init>", at = @At("RETURN"), require = 1)
    private void gtShanhai$captureRegion(CallbackInfo ci, @Local(argsOnly = true) Level level) {
        gtShanhai$heliolift = HelioliftBlockMask.snapshot(level);
    }

    @ModifyReturnValue(method = {"getBlockState", "m_8055_"}, at = @At("RETURN"), require = 1)
    private BlockState gtShanhai$meshRegion(BlockState state, BlockPos pos) {
        return gtShanhai$heliolift.mesh(state, pos.getX(), pos.getY(), pos.getZ());
    }
}
