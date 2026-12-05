// Author: dishanhai
package com.dishanhai.gt_shanhai.config;

import net.minecraftforge.common.ForgeConfigSpec;

public final class OrbitalServerConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue ENERGY_PER_EXTRACTOR;
    public static final ForgeConfigSpec.IntValue BRANCHES_PER_SAMPLE;

    static {
        var builder = new ForgeConfigSpec.Builder();
        ENERGY_PER_EXTRACTOR = builder
                .comment("Maximum internal energy per connected extractor per second. Does not produce GT EU.")
                .defineInRange("energyPerExtractor", 12, 1, 16);
        BRANCHES_PER_SAMPLE = builder
                .comment("Branch demand contributed by each accepted sample per second.")
                .defineInRange("branchesPerSample", 4, 1, 16);
        SPEC = builder.build();
    }

    private OrbitalServerConfig() {}
}
