package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.ShanhaiRingHelper;
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumScaffold;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ClientLevel.class, remap = false)
public abstract class ShanhaiRingServerUpdateMixin {
    @Inject(method = {"setServerVerifiedBlockState", "m_233653_"}, at = @At("HEAD"), require = 1, remap = false)
    private void shanhai$forgetMaskedRingCell(BlockPos pos, BlockState state, int flags, CallbackInfo ci) {
        var level = (ClientLevel) (Object) this;
        ShanhaiRingHelper.forgetServerUpdatedCell(level, pos);
        MillenniumScaffold.blockChanged(level, pos);
    }
}
