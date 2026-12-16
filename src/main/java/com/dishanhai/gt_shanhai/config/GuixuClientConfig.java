package com.dishanhai.gt_shanhai.config;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.EnumMap;
import java.util.Locale;

/** 山海：歸墟動態特效及黑洞的客戶端設定；不依賴來源重寫模組的其他功能。 */
public final class GuixuClientConfig {
    public static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.BooleanValue ENABLED, HIDE_BLOCKS, BH_ENABLED, BH_FALLBACK;
    private static final ForgeConfigSpec.ConfigValue<String> BH_CENTER;
    private static final ForgeConfigSpec.DoubleValue BH_SCALE, BH_STRENGTH;
    private static final EnumMap<KerrRenderConfig.Parameter, ForgeConfigSpec.DoubleValue> KERR =
            new EnumMap<>(KerrRenderConfig.Parameter.class);
    private static final ForgeConfigSpec.EnumValue<KerrRenderConfig.Quality> KERR_QUALITY;
    private static final ForgeConfigSpec.EnumValue<KerrRenderConfig.Background> KERR_BACKGROUND;
    private static final ForgeConfigSpec.BooleanValue KERR_REVERSE_DISK, HORIZON_OPTICS;
    private static final ForgeConfigSpec.BooleanValue RAY_TRACING, HDR_SAMPLING, HIGH_RESOLUTION_SAMPLING;
    private static final ForgeConfigSpec.BooleanValue DISPLAY_ADAPTIVE, DISPLAY_CYCLE;
    private static final ForgeConfigSpec.IntValue DISPLAY_DISTANCE, DISPLAY_CYCLE_SECONDS;
    private static final ForgeConfigSpec.DoubleValue DISPLAY_OPACITY, DISPLAY_BRIGHTNESS;
    private static final ForgeConfigSpec.EnumValue<MonitorLayout> DISPLAY_LAYOUT;

    public enum MonitorLayout {
        WIDE(1, 1), COMPACT(.8F, .8F), PANORAMIC(1, .84F);

        public final float widthScale;
        public final float heightScale;

        MonitorLayout(float widthScale, float heightScale) {
            this.widthScale = widthScale;
            this.heightScale = heightScale;
        }
    }
    static {
        var builder = new ForgeConfigSpec.Builder();
        builder.push("hostfx");
        ENABLED = builder.comment("归墟视界枢核动态特效").define("enabled", true);
        HIDE_BLOCKS = builder.comment("动态特效启用时暂藏客户端静态方块，失效时还原").define("hideRealBlocks", true);
        builder.pop().push("debug");
        BH_ENABLED = builder.define("blackhole_enabled", true);
        BH_CENTER = builder.comment("独立预览黑洞的世界座标 x y z；空字串停用预览").define("blackhole_center", "");
        BH_SCALE = builder.defineInRange("blackhole_scale", 1.0D, 0.05D, 8.0D);
        BH_STRENGTH = builder.defineInRange("blackhole_strength", 1.0D, 0.0D, 2.0D);
        BH_FALLBACK = builder.define("blackhole_fallback_texture", true);
        builder.pop().push("kerr");
        for (var parameter : KerrRenderConfig.Parameter.values()) {
            KERR.put(parameter, builder.defineInRange(parameter.name().toLowerCase(Locale.ROOT),
                    parameter.initial, parameter.min, parameter.max));
        }
        KERR_QUALITY = builder.defineEnum("quality", KerrRenderConfig.Quality.ADAPTIVE);
        KERR_BACKGROUND = builder.defineEnum("background", KerrRenderConfig.Background.WORLD);
        KERR_REVERSE_DISK = builder.define("reverse_disk", false);
        HORIZON_OPTICS = builder.comment("Use single-pass, volumetric black holes and hypothetical white-hole outflows.",
                        "Original optics, legacy host styles and numerical diagnostics remain available.")
                .define("horizon_optics", false);
        var effects = KerrRenderConfig.Effects.DEFAULT;
        RAY_TRACING = builder.comment("Enable numerical light tracing for Guixu black holes, white holes and archive previews.")
                .define("ray_tracing", effects.rayTracing());
        HDR_SAMPLING = builder.comment("Enable bloom pyramid and white-hole exposure metering. Requires ray_tracing.")
                .define("hdr_sampling", effects.hdrSampling());
        HIGH_RESOLUTION_SAMPLING = builder.comment("Enable high-resolution trace/detail sampling and larger archive previews.")
                .define("high_resolution_sampling", effects.highResolutionSampling());
        builder.pop().push("monitor");
        DISPLAY_ADAPTIVE = builder.define("adaptiveLod", true);
        DISPLAY_DISTANCE = builder.defineInRange("distance", 48, 8, 128);
        DISPLAY_OPACITY = builder.defineInRange("opacity", 0.72, 0.2, 0.95);
        DISPLAY_BRIGHTNESS = builder.defineInRange("brightness", 1.0, 0.6, 1.0);
        DISPLAY_CYCLE = builder.define("autoCycle", true);
        DISPLAY_CYCLE_SECONDS = builder.defineInRange("cycleSeconds", 14, 5, 120);
        DISPLAY_LAYOUT = builder.comment("Projection viewport within the observation wall.")
                .defineEnum("layout", MonitorLayout.WIDE);
        builder.pop();
        SPEC = builder.build();
    }
    private GuixuClientConfig() {}
    public static boolean hostFxEnabled() { return ENABLED.get(); }
    public static boolean hostFxHideRealBlocks() { return HIDE_BLOCKS.get(); }
    public static boolean blackholeEnabled() { return BH_ENABLED.get(); }
    public static boolean blackholeFallbackTexture() { return BH_FALLBACK.get(); }
    public static String blackholeCenter() { return BH_CENTER.get(); }
    public static double blackholeScale() { return BH_SCALE.get(); }
    public static double blackholeStrength() { return BH_STRENGTH.get(); }
    public static double kerr(KerrRenderConfig.Parameter parameter) {
        return SPEC.isLoaded() ? KERR.get(parameter).get() : parameter.initial;
    }
    public static KerrRenderConfig.Quality kerrQuality() {
        return SPEC.isLoaded() ? KERR_QUALITY.get() : KerrRenderConfig.Quality.ADAPTIVE;
    }
    public static KerrRenderConfig.Background kerrBackground() {
        return SPEC.isLoaded() ? KERR_BACKGROUND.get() : KerrRenderConfig.Background.WORLD;
    }
    public static KerrRenderConfig.Effects opticsEffects() {
        return SPEC.isLoaded() ? new KerrRenderConfig.Effects(RAY_TRACING.get(), HDR_SAMPLING.get(), HIGH_RESOLUTION_SAMPLING.get())
                : KerrRenderConfig.Effects.DEFAULT;
    }
    public static boolean kerrReverseDisk() { return SPEC.isLoaded() && KERR_REVERSE_DISK.get(); }
    public static boolean horizonOptics() { return SPEC.isLoaded() && HORIZON_OPTICS.get(); }
    public static void setHorizonOptics(boolean enabled) {
        HORIZON_OPTICS.set(enabled);
        SPEC.save();
    }
    public static boolean displayAdaptive() { return !SPEC.isLoaded() || DISPLAY_ADAPTIVE.get(); }
    public static int displayDistance() { return SPEC.isLoaded() ? DISPLAY_DISTANCE.get() : 48; }
    public static double displayOpacity() { return SPEC.isLoaded() ? DISPLAY_OPACITY.get() : 0.72; }
    public static double displayBrightness() { return SPEC.isLoaded() ? DISPLAY_BRIGHTNESS.get() : 1.0; }
    public static boolean displayCycle() { return !SPEC.isLoaded() || DISPLAY_CYCLE.get(); }
    public static long displayCycleMillis() { return 1000L * (SPEC.isLoaded() ? DISPLAY_CYCLE_SECONDS.get() : 14); }
    public static MonitorLayout displayLayout() { return SPEC.isLoaded() ? DISPLAY_LAYOUT.get() : MonitorLayout.WIDE; }
}
