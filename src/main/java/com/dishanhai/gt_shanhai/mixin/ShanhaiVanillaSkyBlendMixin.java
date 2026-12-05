package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.renderer.VanillaSkyBlend;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LevelRenderer.class, remap = false)
public abstract class ShanhaiVanillaSkyBlendMixin {
    @Inject(method = {"renderSky", "m_202423_"},
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;blendFuncSeparate("
                    + "Lcom/mojang/blaze3d/platform/GlStateManager$SourceFactor;"
                    + "Lcom/mojang/blaze3d/platform/GlStateManager$DestFactor;"
                    + "Lcom/mojang/blaze3d/platform/GlStateManager$SourceFactor;"
                    + "Lcom/mojang/blaze3d/platform/GlStateManager$DestFactor;)V"),
            require = 0, remap = false)
    private void shanhai$prepareCelestialBlend(CallbackInfo ci) {
        VanillaSkyBlend.prepareCelestialSprites();
    }
}
