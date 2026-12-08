// Author: dishanhai
package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalWorldResolution;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.OutlineBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;

@Mixin(value = LevelRenderer.class, remap = false)
public abstract class OrbitalWorldResolutionLevelRendererMixin {
    @Group(name = "orbitalWorldViewport", min = 1)
    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;bindWrite(Z)V", remap = false), require = 0, remap = false)
    private void shanhai$restoreViewportNamed(RenderTarget target, boolean viewport, Operation<Void> original) {
        original.call(target, viewport || OrbitalWorldResolution.isScaledTarget(target));
    }

    @Group(name = "orbitalWorldViewport", min = 1)
    @WrapOperation(method = "m_109599_", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;m_83947_(Z)V", remap = false), require = 0, remap = false)
    private void shanhai$restoreViewportSrg(RenderTarget target, boolean viewport, Operation<Void> original) {
        original.call(target, viewport || OrbitalWorldResolution.isScaledTarget(target));
    }

    @Group(name = "orbitalOutlineViewport", min = 1, max = 1)
    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/OutlineBufferSource;endOutlineBatch()V", remap = false), require = 0, remap = false)
    private void shanhai$drawNativeOutlineNamed(OutlineBufferSource outline, Operation<Void> original) {
        shanhai$drawNativeOutline(outline, original);
    }

    @Group(name = "orbitalOutlineViewport", min = 1, max = 1)
    @WrapOperation(method = "m_109599_", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/OutlineBufferSource;m_109928_()V", remap = false), require = 0, remap = false)
    private void shanhai$drawNativeOutlineSrg(OutlineBufferSource outline, Operation<Void> original) {
        shanhai$drawNativeOutline(outline, original);
    }

    private void shanhai$drawNativeOutline(OutlineBufferSource outline, Operation<Void> original) {
        boolean nativeViewport = OrbitalWorldResolution.useOutlineViewport(((LevelRenderer) (Object) this).entityTarget());
        try {
            original.call(outline);
        } finally {
            if (nativeViewport) OrbitalWorldResolution.restoreWorldViewport();
        }
    }
}
