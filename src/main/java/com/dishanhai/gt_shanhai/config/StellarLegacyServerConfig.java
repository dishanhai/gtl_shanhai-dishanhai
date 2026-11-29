package com.dishanhai.gt_shanhai.config;

import net.minecraftforge.common.ForgeConfigSpec;

public final class StellarLegacyServerConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue INTERVAL_SECONDS;
    public static final ForgeConfigSpec.IntValue CHANCE_PER_MILLION;

    static {
        var settings = new ForgeConfigSpec.Builder();
        INTERVAL_SECONDS = settings.defineInRange("intervalSeconds", 60, 1, 3600);
        CHANCE_PER_MILLION = settings.defineInRange("chancePerMillion", 5000, 0, 1000000);
        SPEC = settings.build();
    }

    private StellarLegacyServerConfig() {}
}
