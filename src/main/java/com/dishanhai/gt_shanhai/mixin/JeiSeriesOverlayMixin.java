package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.jei.series.SeriesGridSource;
import com.dishanhai.gt_shanhai.client.jei.series.SeriesJeiPlatform;
import com.dishanhai.gt_shanhai.client.jei.series.SeriesOverlay;
import mezz.jei.api.runtime.IScreenHelper;
import mezz.jei.common.config.IClientConfig;
import mezz.jei.common.config.IClientToggleState;
import mezz.jei.common.config.IIngredientGridConfig;
import mezz.jei.common.input.IInternalKeyMappings;
import mezz.jei.common.util.ImmutablePoint2i;
import mezz.jei.common.util.ImmutableRect2i;
import mezz.jei.gui.input.IClickableIngredientInternal;
import mezz.jei.gui.input.IDragHandler;
import mezz.jei.gui.input.IDraggableIngredientInternal;
import mezz.jei.gui.input.IUserInputHandler;
import mezz.jei.gui.input.handlers.CombinedDragHandler;
import mezz.jei.gui.input.handlers.CombinedInputHandler;
import mezz.jei.gui.input.handlers.ProxyDragHandler;
import mezz.jei.gui.input.handlers.ProxyInputHandler;
import mezz.jei.gui.input.handlers.NullDragHandler;
import mezz.jei.gui.input.handlers.NullInputHandler;
import mezz.jei.gui.overlay.IngredientListOverlay;
import mezz.jei.gui.overlay.ScreenPropertiesCache;
import mezz.jei.gui.overlay.bookmarks.history.LookupHistoryOverlay;
import mezz.jei.gui.overlay.ingredients.IIngredientGridSource;
import mezz.jei.gui.overlay.ingredients.IngredientGridWithNavigation;
import mezz.jei.gui.filter.IFilterTextSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;
import java.util.stream.Stream;

@Mixin(value = IngredientListOverlay.class, remap = false)
public abstract class JeiSeriesOverlayMixin implements SeriesJeiPlatform.Overlay {
    @Shadow @Final private ScreenPropertiesCache screenPropertiesCache;
    @Shadow protected abstract void onScreenPropertiesChanged();
    @Shadow public abstract boolean isListDisplayed();
    @Unique private SeriesOverlay gtShanhai$esc;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void gtShanhai$attachSeries(IIngredientGridSource source, IFilterTextSource filter, IScreenHelper screens,
            IngredientGridWithNavigation contents, LookupHistoryOverlay history, IIngredientGridConfig gridConfig,
            IClientConfig clientConfig, IClientToggleState toggles, IInternalKeyMappings keys, CallbackInfo ci) {
        SeriesGridSource series = SeriesJeiPlatform.controller(((SeriesJeiPlatform.PageGrid) contents).gtShanhai$source());
        if (series != null) {
            gtShanhai$esc = new SeriesOverlay((IngredientListOverlay) (Object) this, contents, series,
                    screenPropertiesCache, this::onScreenPropertiesChanged, keys);
        }
    }

    @Override public SeriesOverlay gtShanhai$seriesOverlay() { return gtShanhai$esc; }

    @Redirect(method = "updateBounds", at = @At(value = "INVOKE", target =
            "Lmezz/jei/gui/overlay/ingredients/IngredientGridWithNavigation;updateBounds(Lmezz/jei/common/util/ImmutableRect2i;Ljava/util/Set;Lmezz/jei/common/util/ImmutablePoint2i;)V"))
    private void gtShanhai$layoutSeries(IngredientGridWithNavigation grid, ImmutableRect2i area,
                                       Set<ImmutableRect2i> exclusions, ImmutablePoint2i mouseExclusion) {
        if (gtShanhai$esc == null) grid.updateBounds(area, exclusions, mouseExclusion);
        else gtShanhai$esc.layout(area, exclusions, mouseExclusion);
    }

    @Inject(method = "drawScreen", at = @At("TAIL"))
    private void gtShanhai$drawSeries(Minecraft minecraft, GuiGraphics graphics, int x, int y, float partial, CallbackInfo ci) {
        if (gtShanhai$esc != null && isListDisplayed()) gtShanhai$esc.draw(graphics, x, y, partial);
    }

    @Inject(method = "drawTooltips", at = @At("TAIL"))
    private void gtShanhai$seriesTooltips(Minecraft minecraft, GuiGraphics graphics, int x, int y, CallbackInfo ci) {
        if (gtShanhai$esc != null && isListDisplayed()) gtShanhai$esc.drawTooltips(graphics, x, y);
    }

    @Inject(method = "drawOnForeground", at = @At("TAIL"))
    private void gtShanhai$seriesForeground(GuiGraphics graphics, int x, int y, CallbackInfo ci) {
        if (gtShanhai$esc != null && isListDisplayed() && gtShanhai$esc.getDrawer() != null)
            gtShanhai$esc.getDrawer().drawOnForeground(graphics, x, y);
    }

    @Inject(method = "handleTick", at = @At("TAIL"))
    private void gtShanhai$tickSeries(CallbackInfo ci) {
        if (gtShanhai$esc != null) gtShanhai$esc.tick();
    }

    @Inject(method = "createInputHandler", at = @At("RETURN"), cancellable = true)
    private void gtShanhai$drawerInput(CallbackInfoReturnable<IUserInputHandler> cir) {
        if (gtShanhai$esc == null) return;
        var drawer = new ProxyInputHandler(() -> isListDisplayed() ? gtShanhai$esc.getDrawerInput() : NullInputHandler.INSTANCE);
        cir.setReturnValue(new CombinedInputHandler("GTSH ESC", cir.getReturnValue(), drawer));
    }

    @Inject(method = "createDragHandler", at = @At("RETURN"), cancellable = true)
    private void gtShanhai$drawerDrag(CallbackInfoReturnable<IDragHandler> cir) {
        if (gtShanhai$esc == null) return;
        var drawer = new ProxyDragHandler(() -> isListDisplayed() ? gtShanhai$esc.getDrawerDrag() : NullDragHandler.INSTANCE);
        cir.setReturnValue(new CombinedDragHandler(cir.getReturnValue(), drawer));
    }

    @Inject(method = "getIngredientUnderMouse(DD)Ljava/util/stream/Stream;", at = @At("RETURN"), cancellable = true)
    private void gtShanhai$drawerIngredient(double x, double y, CallbackInfoReturnable<Stream<IClickableIngredientInternal<?>>> cir) {
        if (gtShanhai$esc != null && isListDisplayed() && gtShanhai$esc.getDrawer() != null)
            cir.setReturnValue(Stream.concat(cir.getReturnValue(), gtShanhai$esc.getDrawer().getIngredientUnderMouse(x, y)));
    }

    @Inject(method = "getDraggableIngredientUnderMouse", at = @At("RETURN"), cancellable = true)
    private void gtShanhai$drawerIngredientDrag(double x, double y, CallbackInfoReturnable<Stream<IDraggableIngredientInternal<?>>> cir) {
        if (gtShanhai$esc != null && isListDisplayed() && gtShanhai$esc.getDrawer() != null)
            cir.setReturnValue(Stream.concat(cir.getReturnValue(), gtShanhai$esc.getDrawer().getDraggableIngredientUnderMouse(x, y)));
    }
}
