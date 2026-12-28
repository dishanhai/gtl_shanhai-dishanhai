// Author: dishanhai
package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.renderer.heliolift.HelioliftBlockMask;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Embeddium 0.3.31 reuses a WorldSlice per worker. Both meshing and adjacent reads use its XYZ overload. */
@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.world.WorldSlice", remap = false)
abstract class HelioliftEmbeddiumSliceMixin {
    @Shadow @Final public ClientLevel world;
    @Unique private HelioliftBlockMask.View gtShanhai$heliolift;

    @Inject(method = "copyData", at = @At("RETURN"), require = 1)
    private void gtShanhai$captureSlice(CallbackInfo ci) {
        gtShanhai$heliolift = HelioliftBlockMask.snapshot(world);
    }

    @Inject(method = "reset", at = @At("HEAD"), require = 0)
    private void gtShanhai$releaseSlice(CallbackInfo ci) {
        gtShanhai$heliolift = null;
    }

    @ModifyReturnValue(method = "getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;",
            at = @At("RETURN"), require = 1)
    private BlockState gtShanhai$meshSlice(BlockState state, int x, int y, int z) {
        return gtShanhai$heliolift == null ? state : gtShanhai$heliolift.mesh(state, x, y, z);
    }
}
