package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.gui.terminal.ChaosModernUiFace;
import java.lang.invoke.MethodHandles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="icyllis.modernui.mc.text.TextLayoutEngine",remap=false)
public abstract class ChaosModernUiLayoutMixin {
    @Inject(method="applyResources(Licyllis/modernui/mc/text/TextLayoutEngine$LoadResults;)V",
            at=@At("RETURN"), require=0, remap=false)
    private void gtsh$bindChaosFont(CallbackInfo ci) {
        // This call is woven into the actual engine class, so lookup is of that class.
        ChaosModernUiFace.resourcesApplied(this, MethodHandles.lookup());
    }
}
