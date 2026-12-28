// Author: dishanhai
package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.renderer.heliolift.HelioliftBlockMask;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Also covers global block entities and already compiled GT machine parts pending a rebuild. */
@Mixin(value = BlockEntityRenderDispatcher.class, remap = false)
abstract class HelioliftBlockEntityMixin {
    @Inject(method = {"render", "m_112267_"}, at = @At("HEAD"), cancellable = true, require = 1)
    private void gtShanhai$maskWorldEntity(BlockEntity entity, float partial, PoseStack stack,
                                            MultiBufferSource buffers, CallbackInfo ci) {
        if (HelioliftBlockMask.snapshot(entity.getLevel()).hidden(entity.getBlockPos(), entity.getBlockState()))
            ci.cancel();
    }
}
