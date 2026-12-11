package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.gui.terminal.ChaosSystemFace;
import com.dishanhai.gt_shanhai.client.gui.terminal.ChaosSystemGlyphs;
import com.mojang.blaze3d.font.GlyphProvider;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.List;

@Mixin(value=FontSet.class, remap=false)
public abstract class ChaosScopedFontSetMixin {
    @Shadow(aliases={"f_95052_"},remap=false) @Final private ResourceLocation name;
    @Shadow(aliases={"f_95055_"},remap=false) @Final private List<GlyphProvider> providers;

    // Bind after vanilla enumerates the pack whitelist: do not ask Java2D about 1.1M code points on reload.
    @Inject(method={"reload(Ljava/util/List;)V","m_95071_(Ljava/util/List;)V"},at=@At("RETURN"),remap=false,require=0)
    private void gtsh$attachChaosFace(List<GlyphProvider> loaded, CallbackInfo ci) {
        if (ChaosSystemFace.ID.equals(name) && ChaosSystemFace.platformRequested()) {
            providers.add(0,new ChaosSystemGlyphs());
            ChaosSystemFace.attached();
        }
    }
}
