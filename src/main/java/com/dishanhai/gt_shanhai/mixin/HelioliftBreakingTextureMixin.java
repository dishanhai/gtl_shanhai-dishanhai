// Author: dishanhai
package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.renderer.heliolift.HelioliftBlockMask;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BlockRenderDispatcher.class, remap = false)
abstract class HelioliftBreakingTextureMixin {
    @Inject(method = "renderBreakingTexture(Lnet/minecraft/world/level/block/state/BlockState;" +
            "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/BlockAndTintGetter;" +
            "Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;" +
            "Lnet/minecraftforge/client/model/data/ModelData;)V", at = @At("HEAD"), cancellable = true, require = 1)
    private void gtShanhai$maskCracks(BlockState state, BlockPos pos, BlockAndTintGetter level, PoseStack stack,
                                      VertexConsumer vertices, ModelData data, CallbackInfo ci) {
        if (HelioliftBlockMask.snapshot(level).hidden(pos, state)) ci.cancel();
    }
}
