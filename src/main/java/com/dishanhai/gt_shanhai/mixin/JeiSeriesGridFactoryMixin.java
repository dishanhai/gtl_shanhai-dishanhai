package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.jei.series.SeriesJeiPlatform;
import mezz.jei.api.helpers.IColorHelper;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.common.config.IClientConfig;
import mezz.jei.common.config.IClientToggleState;
import mezz.jei.common.config.IIngredientFilterConfig;
import mezz.jei.common.config.IIngredientGridConfig;
import mezz.jei.common.input.IInternalKeyMappings;
import mezz.jei.common.network.IConnectionToServer;
import mezz.jei.gui.overlay.ingredients.IngredientGrid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.function.Supplier;

@Mixin(value = IngredientGrid.class, remap = false)
public abstract class JeiSeriesGridFactoryMixin implements SeriesJeiPlatform.GridFactory {
    @Unique private Supplier<IngredientGrid> gtShanhai$seriesGridFactory;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void gtShanhai$captureGridDependencies(IIngredientManager manager, IIngredientGridConfig gridConfig,
                                                  IIngredientFilterConfig filterConfig, IClientConfig clientConfig,
                                                  IClientToggleState toggle, IConnectionToServer connection,
                                                  IInternalKeyMappings keys, IColorHelper colors,
                                                  boolean searchable, CallbackInfo ci) {
        gtShanhai$seriesGridFactory = () -> new IngredientGrid(manager, gridConfig, filterConfig, clientConfig,
                toggle, connection, keys, colors, searchable);
    }

    @Override
    public IngredientGrid gtShanhai$createSeriesGrid() { return gtShanhai$seriesGridFactory.get(); }
}
