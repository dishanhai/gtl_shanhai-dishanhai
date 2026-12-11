package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.gui.terminal.ChaosModernUiFace;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets="icyllis.modernui.mc.text.GlyphManager",remap=false)
public abstract class ChaosModernUiGlyphTraceMixin {
    @Inject(method="lookupGlyph(Licyllis/modernui/graphics/text/Font;II)Licyllis/modernui/mc/text/GLBakedGlyph;",
            at=@At("RETURN"), require=0, remap=false)
    private void gtsh$traceChaosGlyph(@Coerce Object face, int size, int glyph, CallbackInfoReturnable<Object> cir) {
        if (cir.getReturnValue() != null) ChaosModernUiFace.atlasGlyphReturned(face);
    }
}
