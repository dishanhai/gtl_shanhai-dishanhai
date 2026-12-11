package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.gui.terminal.ChaosModernUiFace;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets="icyllis.modernui.mc.text.TextLayoutEngine",remap=false)
public abstract class ChaosModernUiLayoutMixin {
    @Inject(method="getFontCollection(Lnet/minecraft/resources/ResourceLocation;)Licyllis/modernui/graphics/text/FontCollection;",
            at=@At("HEAD"), cancellable=true, require=0, remap=false)
    private void gtsh$selectChaosFont(ResourceLocation id, CallbackInfoReturnable<Object> cir) {
        Object collection = ChaosModernUiFace.forAlias(id);
        if (collection != null) cir.setReturnValue(collection);
    }
}
