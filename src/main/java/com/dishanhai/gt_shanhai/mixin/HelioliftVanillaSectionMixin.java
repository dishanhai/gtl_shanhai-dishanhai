// Author: dishanhai
package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.renderer.heliolift.HelioliftMaskTransition;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher.RenderChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RenderChunk.class, remap = false)
abstract class HelioliftVanillaSectionMixin {
    // Previous work has been cancelled. The new task has its region but has not started uploading yet.
    @Inject(method = {"createCompileTask", "m_200437_"}, at = @At("RETURN"), require = 0)
    private void gtShanhai$scheduled(CallbackInfoReturnable<?> cir) {
        HelioliftMaskTransition.scheduled((RenderChunk) (Object) this);
    }
}
