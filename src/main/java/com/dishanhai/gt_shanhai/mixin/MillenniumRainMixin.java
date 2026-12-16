package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumRainOcclusion;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LevelRenderer.class, remap = false)
abstract class MillenniumRainMixin {
    @Unique private final MillenniumRainOcclusion gtShanhai$rain = new MillenniumRainOcclusion();

    // Vanilla reaches this only after the dimension's own renderer and the precipitation check.
    @Inject(method = {"renderSnowAndRain", "m_109703_"}, at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;depthMask(Z)V", ordinal = 0),
            require = 0, remap = false)
    private void gtShanhai$prepareRain(LightTexture light, float partial, double x, double y, double z, CallbackInfo ci) {
        gtShanhai$rain.prepare(partial, x, y, z);
    }

    // Forge 1.20.1: first distance calculation is in RAIN, second in SNOW. Change only the
    // lower end of the rain quad (29), keeping terrain height (28) and the light sample (31).
    @ModifyVariable(method = {"renderSnowAndRain", "m_109703_"}, index = 29,
            at = @At(value = "INVOKE", target = "Ljava/lang/Math;sqrt(D)D", ordinal = 0),
            require = 0, remap = false)
    private int gtShanhai$clipRain(int bottom, @Local BlockPos.MutableBlockPos column, @Local(index = 30) int top) {
        return gtShanhai$rain.clip(column.getX(), column.getZ(), bottom, top);
    }
}
