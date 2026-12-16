package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.gui.primordial.OmegaDetail;
import com.lowdragmc.lowdraglib.networking.IHandlerContext;
import com.lowdragmc.lowdraglib.networking.s2c.SPacketUIWidgetUpdate;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** LDLib 1.0.33.b delivers only to the current container screen, not its full-screen children. */
@Mixin(value = SPacketUIWidgetUpdate.class, remap = false)
abstract class OmegaDetailUpdateMixin {
    @Inject(method = "execute", at = @At("TAIL"))
    private void shanhai$updateExistingHost(IHandlerContext context, CallbackInfo ci) {
        if (context.isClient() && Minecraft.getInstance().screen instanceof OmegaDetail detail) {
            detail.receive((SPacketUIWidgetUpdate) (Object) this);
        }
    }
}
