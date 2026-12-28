// Author: dishanhai
package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.renderer.heliolift.HelioliftMaskTransition;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LevelRenderer.class, remap = false)
abstract class HelioliftVanillaFrustumMixin {
    @Inject(method = {"applyFrustum", "m_194354_"}, at = @At("RETURN"), require = 0)
    private void gtShanhai$frustumChanged(CallbackInfo ci) {
        HelioliftMaskTransition.frustumChanged();
    }
}
