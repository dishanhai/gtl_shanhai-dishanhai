package com.dishanhai.gt_shanhai.client.jei.series;

import mezz.jei.gui.overlay.ingredients.IIngredientGridSource;
import mezz.jei.gui.overlay.ingredients.IngredientGrid;
import mezz.jei.gui.overlay.ingredients.IngredientGridWithNavigation;
import com.dishanhai.gt_shanhai.client.shop.ShopJeiProductGridSource;
import org.apache.logging.log4j.LogManager;

/** JEI 15.49.0.200 layout and slot ABI. */
public final class SeriesJeiPlatform {
    private static boolean failedToInitialize;

    private SeriesJeiPlatform() {}

    public static IIngredientGridSource project(IIngredientGridSource source) {
        SeriesGridSource series = createSource(source, null, null);
        return series == null ? new ShopJeiProductGridSource(source) : series;
    }

    public static SeriesGridSource createSource(IIngredientGridSource raw, IIngredientGridSource grouped,
                                                 Runnable invalidateGrouping) {
        if (!SeriesJeiVersion.supported() || failedToInitialize) return null;
        try {
            return new SeriesGridSource(raw, grouped, invalidateGrouping);
        } catch (RuntimeException | LinkageError failure) {
            failedToInitialize = true;
            LogManager.getLogger("gt_shanhai:jei_series").error("ESC skipped initialization for this client session", failure);
            return null;
        }
    }

    public static SeriesGridSource controller(IIngredientGridSource source) {
        if (source instanceof SeriesGridSource direct) return direct;
        return source instanceof GroupedSource grouped ? grouped.gtShanhai$seriesSource() : null;
    }

    public interface GroupedSource {
        SeriesGridSource gtShanhai$seriesSource();
    }

    public interface GridFactory {
        IngredientGrid gtShanhai$createSeriesGrid();
    }

    public interface PageGrid {
        IIngredientGridSource gtShanhai$source();
        IngredientGridWithNavigation gtShanhai$createSeriesDrawer(IIngredientGridSource source);
        IngredientGrid gtShanhai$ingredientGrid();
    }

    public interface Overlay {
        SeriesOverlay gtShanhai$seriesOverlay();
    }
}
