// Author: dishanhai
package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalWorldResolution;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Minecraft.class, remap = false)
public abstract class OrbitalWorldResolutionMinecraftMixin {
    @Inject(method = {"getMainRenderTarget()Lcom/mojang/blaze3d/pipeline/RenderTarget;",
            "m_91385_()Lcom/mojang/blaze3d/pipeline/RenderTarget;"}, at = @At("RETURN"),
            cancellable = true, remap = false)
    private void shanhai$worldTarget(CallbackInfoReturnable<RenderTarget> ci) {
        RenderTarget original = ci.getReturnValue();
        RenderTarget redirected = OrbitalWorldResolution.redirect(original);
        if (original != redirected) ci.setReturnValue(redirected);
    }
}
