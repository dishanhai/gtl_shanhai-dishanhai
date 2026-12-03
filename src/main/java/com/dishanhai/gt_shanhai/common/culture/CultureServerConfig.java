package com.dishanhai.gt_shanhai.common.culture;

import net.minecraftforge.common.ForgeConfigSpec;

public final class CultureServerConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue ENABLED;
    public static final ForgeConfigSpec.BooleanValue ENTITY_EVENTS;
    public static final ForgeConfigSpec.BooleanValue EMPLOYEE_CARE;
    public static final ForgeConfigSpec.BooleanValue HIDDEN_INTERACTIONS;
    public static final ForgeConfigSpec.BooleanValue ADMIN_DIAGNOSTICS;
    public static final ForgeConfigSpec.DoubleValue PROBABILITY_MULTIPLIER;
    public static final ForgeConfigSpec.IntValue MINIMUM_INTERVAL_TICKS;

    static {
        var config = new ForgeConfigSpec.Builder();
        ENABLED = config.define("enabled", true);
        ENTITY_EVENTS = config.define("entityEvents", true);
        EMPLOYEE_CARE = config.define("employeeCare", true);
        HIDDEN_INTERACTIONS = config.define("hiddenInteractions", true);
        ADMIN_DIAGNOSTICS = config.define("adminDiagnostics", true);
        PROBABILITY_MULTIPLIER = config.defineInRange("probabilityMultiplier", 1.0, 0.0, 10.0);
        MINIMUM_INTERVAL_TICKS = config.defineInRange("minimumIntervalTicks", 20, 1, 1200);
        SPEC = config.build();
    }

    private CultureServerConfig() {}
}
