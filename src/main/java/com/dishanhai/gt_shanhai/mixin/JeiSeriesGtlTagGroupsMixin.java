package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.jei.series.SeriesGridSource;
import com.dishanhai.gt_shanhai.client.jei.series.SeriesJeiPlatform;
import mezz.jei.gui.overlay.elements.IElement;
import mezz.jei.gui.overlay.ingredients.IIngredientGridSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** Keep GTL's native source object and the tag overlays that use its identity. */
@Pseudo
@Mixin(targets = "org.gtlcore.gtlcore.integration.jei.grouping.TagGroupSource", remap = false)
public abstract class JeiSeriesGtlTagGroupsMixin implements SeriesJeiPlatform.GroupedSource {
    @Shadow private List<IElement<?>> input;
    @Unique private SeriesGridSource gtShanhai$escSource;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void gtShanhai$bindDirectory(IIngredientGridSource delegate, CallbackInfo ci) {
        gtShanhai$escSource = SeriesJeiPlatform.createSource(delegate, (IIngredientGridSource) (Object) this,
                () -> this.input = null);
    }

    @Inject(method = "getElements", at = @At("RETURN"), cancellable = true)
    private void gtShanhai$projectAfterTagGroups(CallbackInfoReturnable<List<IElement<?>>> cir) {
        if (gtShanhai$escSource != null) cir.setReturnValue(gtShanhai$escSource.project(cir.getReturnValue()));
    }

    @Inject(method = "tagOf", at = @At("HEAD"), cancellable = true)
    private void gtShanhai$reserveEngineeringMembers(IElement<?> element, CallbackInfoReturnable<String> cir) {
        if (gtShanhai$escSource != null && gtShanhai$escSource.reservesFromTagGrouping(element)) cir.setReturnValue(null);
    }

    @Override public SeriesGridSource gtShanhai$seriesSource() { return gtShanhai$escSource; }
}
