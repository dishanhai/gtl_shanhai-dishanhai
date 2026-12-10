package com.dishanhai.gt_shanhai.mixin;

import appeng.client.gui.me.crafting.CraftingCPUScreen;
import appeng.menu.me.crafting.CraftingStatus;
import com.dishanhai.gt_shanhai.client.PatternSourceClientCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CraftingCPUScreen.class, remap = false)
public abstract class CraftingCPUScreenPatternSourceMixin {
    @Shadow private CraftingStatus status;

    @Inject(method = "updateBeforeRender", at = @At("TAIL"), remap = false)
    private void gtShanhai$requestPatternSources(CallbackInfo ci) {
        // Use AE2's merged live view; a missing reply can retry even without a new status delta.
        if (status != null) {
            PatternSourceClientCache.poll((CraftingCPUScreen<?>) (Object) this, status.getEntries());
        }
    }
}
