// Author: dishanhai
package com.dishanhai.gt_shanhai.config;

import net.minecraftforge.common.ForgeConfigSpec;

public final class OrbitalClientConfig {
    public enum Quality {
        OFF(4), VERY_LOW(4), LOW(3), MEDIUM(2), HIGH(1), VERY_HIGH(0), ADAPTIVE(1), OFFSCREEN(0);

        public final int detail;

        Quality(int detail) { this.detail = detail; }
    }

    public enum MechanicalView { NORMAL, SOLID, ALBEDO, NORMALS, DEPTH, WIREFRAME }

    public static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.EnumValue<Quality> QUALITY;
    private static final ForgeConfigSpec.EnumValue<MechanicalView> MECHANICAL_VIEW;
    private static final ForgeConfigSpec.BooleanValue STARTUP_MOTION;
    private static final ForgeConfigSpec.BooleanValue HDR, BLOOM;
    private static final ForgeConfigSpec.BooleanValue KINETIC, FIELDS;
    private static final ForgeConfigSpec.DoubleValue AUDIO;

    static {
        var builder = new ForgeConfigSpec.Builder();
        QUALITY = builder.defineEnum("quality", Quality.MEDIUM);
        STARTUP_MOTION = builder.define("startupMotion", true);
        HDR = builder.define("hdr", false);
        BLOOM = builder.define("bloom", false);
        KINETIC = builder.define("kineticAssemblies", true);
        FIELDS = builder.define("energyFields", true);
        MECHANICAL_VIEW = builder.defineEnum("mechanicalView", MechanicalView.NORMAL);
        AUDIO = builder.defineInRange("spatialAudio", .65, 0, 1);
        SPEC = builder.build();
    }

    private OrbitalClientConfig() {}

    public static Quality quality() { return SPEC.isLoaded() ? QUALITY.get() : Quality.MEDIUM; }
    public static boolean startupMotion() { return !SPEC.isLoaded() || STARTUP_MOTION.get(); }
    public static boolean hdr() { return SPEC.isLoaded() && HDR.get(); }
    public static boolean bloom() { return SPEC.isLoaded() && BLOOM.get(); }
    public static MechanicalView mechanicalView() { return SPEC.isLoaded() ? MECHANICAL_VIEW.get() : MechanicalView.NORMAL; }
    public static boolean kinetic() { return !SPEC.isLoaded() || KINETIC.get(); }
    public static boolean fields() { return !SPEC.isLoaded() || FIELDS.get(); }
    public static float spatialAudio() { return SPEC.isLoaded() ? AUDIO.get().floatValue() : .65f; }
}
