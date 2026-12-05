package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.jei.series.SeriesJeiPlatform;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IScreenHelper;
import mezz.jei.common.config.IClientConfig;
import mezz.jei.common.config.IClientToggleState;
import mezz.jei.common.config.IIngredientGridConfig;
import mezz.jei.common.gui.elements.DrawableNineSliceTexture;
import mezz.jei.common.network.IConnectionToServer;
import mezz.jei.gui.overlay.ingredients.IIngredientGridSource;
import mezz.jei.gui.overlay.ingredients.IngredientGrid;
import mezz.jei.gui.overlay.ingredients.IngredientGridWithNavigation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.function.Function;

@Mixin(value = IngredientGridWithNavigation.class, remap = false)
public abstract class JeiSeriesPageGridMixin implements SeriesJeiPlatform.PageGrid {
    @Shadow @Final private IIngredientGridSource ingredientSource;
    @Shadow @Final private IngredientGrid ingredientGrid;
    @Unique private Function<IIngredientGridSource, IngredientGridWithNavigation> gtShanhai$drawerFactory;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void gtShanhai$captureDrawerDependencies(String name, IIngredientGridSource source,
            IngredientGrid grid, IClientToggleState toggle, IClientConfig client, IConnectionToServer connection,
            IIngredientGridConfig config, DrawableNineSliceTexture background, DrawableNineSliceTexture slots,
            IScreenHelper screens, IIngredientManager manager, CallbackInfo ci) {
        gtShanhai$drawerFactory = directory -> new IngredientGridWithNavigation("GTSH ESC",
                directory, ((SeriesJeiPlatform.GridFactory) grid).gtShanhai$createSeriesGrid(),
                toggle, client, connection, config, background, slots, screens, manager);
    }

    @Override public IIngredientGridSource gtShanhai$source() { return ingredientSource; }
    @Override public IngredientGrid gtShanhai$ingredientGrid() { return ingredientGrid; }
    @Override public IngredientGridWithNavigation gtShanhai$createSeriesDrawer(IIngredientGridSource source) {
        return gtShanhai$drawerFactory.apply(source);
    }
}
