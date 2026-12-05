package com.dishanhai.gt_shanhai.client.jei.series;

import net.minecraftforge.fml.loading.LoadingModList;

/** Safe to call during Forge discovery, before JEI classes are available. */
public final class SeriesJeiVersion {
    private static volatile Boolean compatible;

    private SeriesJeiVersion() {}

    public static boolean installed() {
        var loading = LoadingModList.get();
        return loading != null && loading.getModFileById("jei") != null;
    }

    public static boolean supported() {
        var cached = compatible;
        if (cached != null) return cached;
        var loading = LoadingModList.get();
        if (loading == null) return false;
        var jei = loading.getModFileById("jei");
        boolean supported = jei != null && jei.getMods().stream().anyMatch(mod ->
                mod.getModId().equals("jei") && mod.getVersion().toString().equals("15.49.0.200"));
        compatible = supported;
        return supported;
    }
}
