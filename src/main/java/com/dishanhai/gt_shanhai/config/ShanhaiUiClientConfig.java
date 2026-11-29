package com.dishanhai.gt_shanhai.config;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterBootTimeline;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;

/** 山海：本機 UI 外觀偏好。 */
public final class ShanhaiUiClientConfig {
    public static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.BooleanValue CLEAR_GLASS, STELLAR_GLASS;
    private static final ForgeConfigSpec.EnumValue<StarLifterMotion> STAR_LIFTER_MOTION;
    private static final ForgeConfigSpec.IntValue STAR_LIFTER_TOOLTIP_BOOT;
    private static final ForgeConfigSpec.EnumValue<StarLifterEntrance> STAR_LIFTER_ENTRANCE;
    private static final ForgeConfigSpec.EnumValue<StarLifterLight> STAR_LIFTER_LIGHT;
    private static final ForgeConfigSpec.EnumValue<StarLifterFxQuality> STAR_LIFTER_FX_QUALITY;
    private static final ForgeConfigSpec.BooleanValue MATERIAL_MOTION, MATERIAL_UPGRADE, MATERIAL_DISTORTION;
    private static final ForgeConfigSpec.DoubleValue MATERIAL_GLOW, MATERIAL_SPEED;
    private static final ForgeConfigSpec.EnumValue<StarLifterMaterialQuality> MATERIAL_QUALITY;
    private static final ForgeConfigSpec.BooleanValue STAR_LIFTER_INVENTORY;
    private static final ForgeConfigSpec.EnumValue<ResearchQuality> RESEARCH_QUALITY;
    private static final ForgeConfigSpec.DoubleValue RESEARCH_VOLUME, RESEARCH_MOTION, ENGINEERING_VOLUME;
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> RESEARCH_FAVORITES;

    public enum ResearchQuality {
        MINIMUM, LOW, MEDIUM, HIGH, ULTRA, AUTO;

        public static ResearchQuality current() { return RESEARCH_QUALITY.get(); }

        public void cycle() {
            RESEARCH_QUALITY.set(values()[(ordinal() + 1) % values().length]);
            SPEC.save();
        }
    }

    public enum ResearchEffect {
        BACKGROUND, STARS, LINKS, GLOW, REFRACTION, RIPPLE, SHADOW, NEBULA, PARALLAX, PROMOTION, LEGACY, PHOTOSPHERE, RINGS;

        private ForgeConfigSpec.BooleanValue value;

        public boolean enabled() { return value.get(); }

        public void toggle() {
            value.set(!enabled());
            SPEC.save();
        }
    }

    public static float researchVolume() { return RESEARCH_VOLUME.get().floatValue(); }
    public static float engineeringVolume() { return ENGINEERING_VOLUME.get().floatValue(); }

    public static void cycleEngineeringVolume() {
        ENGINEERING_VOLUME.set(nextQuarter(ENGINEERING_VOLUME.get()));
        SPEC.save();
    }
    public static float researchMotion() { return RESEARCH_MOTION.get().floatValue(); }
    public static List<String> researchFavorites() { return List.copyOf(RESEARCH_FAVORITES.get()); }

    public static void researchFavorites(List<String> favorites) {
        RESEARCH_FAVORITES.set(List.copyOf(favorites));
        SPEC.save();
    }

    public static void cycleResearchVolume() {
        RESEARCH_VOLUME.set(nextQuarter(RESEARCH_VOLUME.get()));
        SPEC.save();
    }

    public static void cycleResearchMotion() {
        RESEARCH_MOTION.set(nextQuarter(RESEARCH_MOTION.get()));
        SPEC.save();
    }

    private static double nextQuarter(double value) { return value >= 1 ? 0 : Math.min(1, value + .25); }

    public enum StarLifterMotion {
        FULL, STANDARD, MINIMAL, REDUCED;

        public static StarLifterMotion current() { return STAR_LIFTER_MOTION.get(); }

        public void cycle() {
            STAR_LIFTER_MOTION.set(values()[(ordinal() + 1) % values().length]);
            SPEC.save();
        }
    }

    public static int starLifterTooltipBoot() { return STAR_LIFTER_TOOLTIP_BOOT.get(); }

    public enum StarLifterEntrance {
        FIRST(StarLifterBootTimeline.DURATION), FULL(StarLifterBootTimeline.DURATION), QUICK(320), MINIMAL(145), OFF(0);

        public final int durationMs;

        StarLifterEntrance(int durationMs) { this.durationMs = durationMs; }

        public static StarLifterEntrance current() { return STAR_LIFTER_ENTRANCE.get(); }

        public void cycle() {
            STAR_LIFTER_ENTRANCE.set(values()[(ordinal() + 1) % values().length]);
            SPEC.save();
        }
    }

    public enum StarLifterLight {
        NORMAL(.55f), STRUCTURE(1.10f), NATURAL(0);

        public final float exposure;

        StarLifterLight(float exposure) { this.exposure = exposure; }

        public static StarLifterLight current() { return STAR_LIFTER_LIGHT.get(); }

        public void cycle() {
            STAR_LIFTER_LIGHT.set(values()[(ordinal() + 1) % values().length]);
            SPEC.save();
        }
    }
    public enum StarLifterVisual {
        PREVIEW, PREVIEW_MOTION, TERMINAL_MOTION, WORLD_STELLAR_EFFECT, WORLD_COLLECTORS, WORLD_DETAIL;

        private ForgeConfigSpec.BooleanValue value;

        public boolean enabled() { return value.get(); }

        public void toggle() {
            value.set(!enabled());
            SPEC.save();
        }
    }

    public enum StarLifterFxQuality {
        LOW, MEDIUM, HIGH, ULTRA, CINEMATIC, ADAPTIVE;

        public static StarLifterFxQuality current() { return STAR_LIFTER_FX_QUALITY.get(); }
    }

    public enum StarLifterMaterialQuality { OFF, LOW, MEDIUM, HIGH, ULTRA }

    public static boolean starLifterMaterialMotion() { return MATERIAL_MOTION.get(); }
    public static boolean starLifterMaterialUpgrade() { return MATERIAL_UPGRADE.get(); }
    public static boolean starLifterMaterialDistortion() { return MATERIAL_DISTORTION.get(); }
    public static float starLifterMaterialGlow() { return MATERIAL_GLOW.get().floatValue(); }
    public static float starLifterMaterialSpeed() { return MATERIAL_SPEED.get().floatValue(); }
    public static int starLifterMaterialQuality() { return MATERIAL_MOTION.get() ? MATERIAL_QUALITY.get().ordinal() : 0; }

    public enum StarLifterFx {
        CALIBRATION, CONTAINMENT, AXIAL_FLOW, PARTICLES, TRAILS, REFRACTION;

        private ForgeConfigSpec.BooleanValue value;

        public boolean enabled() { return value.get(); }
    }

    public enum StellarHudMode {
        ORIGINAL, MINIMAL, STANDARD, ENGINEERING;

        public static StellarHudMode current() { return STELLAR_HUD_MODE.get(); }
    }

    public enum StellarHudMotion {
        ULTRA, HIGH, STANDARD, PERFORMANCE, REDUCED, DISABLED;

        public static StellarHudMotion current() { return STELLAR_HUD_MOTION.get(); }
    }

    public enum StellarHudEffect {
        BRAND, ICONS, SCAN, GLOW, DIGITS;

        private ForgeConfigSpec.BooleanValue value;

        public boolean enabled() { return value.get(); }
    }

    public enum StellarBootEffect {
        ENABLED("enabled"), BRAND("brandIntro"), TEXT("terminalText"), DEVICE("deviceIdentification"),
        SCAN("structureScan"), MORPH("interfaceMorph"), MOTTO("brandMotto");

        private final String key;
        private ForgeConfigSpec.BooleanValue value;

        StellarBootEffect(String key) { this.key = key; }

        public boolean enabled() { return value.get(); }
    }

    private static final ForgeConfigSpec.EnumValue<StellarHudMode> STELLAR_HUD_MODE;
    private static final ForgeConfigSpec.EnumValue<StellarHudMotion> STELLAR_HUD_MOTION;
    private static final ForgeConfigSpec.DoubleValue STELLAR_HUD_BACKGROUND;
    private static final ForgeConfigSpec.DoubleValue STELLAR_HUD_MAX_WIDTH, STELLAR_HUD_MAX_HEIGHT;
    private static final ForgeConfigSpec.IntValue STELLAR_HUD_SUMMARY;
    private static final ForgeConfigSpec.BooleanValue STELLAR_HUD_BRAND_DETAILS, STELLAR_HUD_ADAPTIVE_MATERIAL,
            STELLAR_HUD_ADAPTIVE_MOTION;
    private static final ForgeConfigSpec.EnumValue<StellarHudMotion> STELLAR_BOOT_QUALITY;
    private static final ForgeConfigSpec.IntValue STELLAR_BOOT_COLD, STELLAR_BOOT_FAST, STELLAR_BOOT_WARM,
            STELLAR_BOOT_CACHE;

    public static StellarHudMotion stellarBootQuality() { return STELLAR_BOOT_QUALITY.get(); }
    public static int stellarBootCold() { return STELLAR_BOOT_COLD.get(); }
    public static int stellarBootFast() { return STELLAR_BOOT_FAST.get(); }
    public static int stellarBootWarm() { return STELLAR_BOOT_WARM.get(); }
    public static int stellarBootCache() { return STELLAR_BOOT_CACHE.get(); }

    public static float stellarHudBackground() { return STELLAR_HUD_BACKGROUND.get().floatValue(); }
    public static double stellarHudMaxWidth() { return STELLAR_HUD_MAX_WIDTH.get(); }
    public static double stellarHudMaxHeight() { return STELLAR_HUD_MAX_HEIGHT.get(); }
    public static int stellarHudSummary() { return STELLAR_HUD_SUMMARY.get(); }
    public static boolean stellarHudAdaptiveMaterial() { return STELLAR_HUD_ADAPTIVE_MATERIAL.get(); }
    public static boolean stellarHudAdaptiveMotion() { return STELLAR_HUD_ADAPTIVE_MOTION.get(); }

    public static boolean stellarHudBrandDetails() { return STELLAR_HUD_BRAND_DETAILS.get(); }

    static {
        var builder = new ForgeConfigSpec.Builder();
        CLEAR_GLASS = builder.define("clearGlass", false);
        STELLAR_GLASS = builder.define("stellarGlass", true);
        builder.push("starLifter");
        STAR_LIFTER_MOTION = builder.defineEnum("motionQuality", StarLifterMotion.STANDARD);
        STAR_LIFTER_TOOLTIP_BOOT = builder.defineInRange("tooltipBootMs", 310, 280, 340);
        STAR_LIFTER_ENTRANCE = builder.defineEnum("entrance", StarLifterEntrance.FIRST);
        STAR_LIFTER_LIGHT = builder.defineEnum("observationLight", StarLifterLight.NORMAL);
        STAR_LIFTER_INVENTORY = builder.define("inventoryExpanded", true);
        STAR_LIFTER_FX_QUALITY = builder.defineEnum("effectsQuality", StarLifterFxQuality.ADAPTIVE);
        builder.push("materials");
        MATERIAL_MOTION = builder.define("dynamic", true);
        MATERIAL_UPGRADE = builder.define("upgradeTransition", true);
        MATERIAL_DISTORTION = builder.define("spacetimeDistortion", true);
        MATERIAL_GLOW = builder.defineInRange("glowStrength", 1.0, 0.0, 2.0);
        MATERIAL_SPEED = builder.defineInRange("animationSpeed", 1.0, .25, 2.0);
        MATERIAL_QUALITY = builder.defineEnum("animationQuality", StarLifterMaterialQuality.HIGH);
        builder.pop();
        ENGINEERING_VOLUME = builder.defineInRange("engineeringVolume", 0.75, 0.0, 1.0);
        builder.push("research");
        RESEARCH_QUALITY = builder.defineEnum("quality", ResearchQuality.AUTO);
        RESEARCH_VOLUME = builder.defineInRange("volume", 0.65, 0.0, 1.0);
        RESEARCH_MOTION = builder.defineInRange("motion", 1.0, 0.0, 1.0);
        RESEARCH_FAVORITES = builder.defineListAllowEmpty(List.of("favorites"), List.of(),
                entry -> entry instanceof String id && !id.isBlank() && id.length() <= 64);
        for (var effect : ResearchEffect.values()) {
            effect.value = builder.define(effect.name().toLowerCase(java.util.Locale.ROOT), true);
        }
        builder.pop();
        for (var module : StarLifterFx.values()) {
            module.value = builder.define("effects." + module.name().toLowerCase(java.util.Locale.ROOT), true);
        }
        for (var option : StarLifterVisual.values()) {
            option.value = builder.define(option.name().toLowerCase(java.util.Locale.ROOT), true);
        }
        builder.push("jade");
        STELLAR_HUD_MODE = builder.comment("ORIGINAL restores regular Jade. ENGINEERING keeps the details open.")
                .defineEnum("mode", StellarHudMode.STANDARD);
        STELLAR_HUD_MOTION = builder.defineEnum("motion", StellarHudMotion.STANDARD);
        STELLAR_HUD_BACKGROUND = builder.defineInRange("backgroundOpacity", 0.92, 0.0, 1.0);
        STELLAR_HUD_MAX_WIDTH = builder.defineInRange("maxWidthRatio", 0.46, 0.25, 0.65);
        STELLAR_HUD_MAX_HEIGHT = builder.defineInRange("maxHeightRatio", 0.44, 0.30, 0.60);
        STELLAR_HUD_SUMMARY = builder.defineInRange("recipeSummaryEntries", 8, 6, 9);
        STELLAR_HUD_ADAPTIVE_MATERIAL = builder.define("adaptiveMaterial", true);
        STELLAR_HUD_ADAPTIVE_MOTION = builder.define("adaptiveMotion", true);
        STELLAR_HUD_BRAND_DETAILS = builder.define("brandDetails", true);
        for (var effect : StellarHudEffect.values()) {
            effect.value = builder.define(effect.name().toLowerCase(java.util.Locale.ROOT), true);
        }
        builder.push("boot");
        for (var effect : StellarBootEffect.values()) effect.value = builder.define(effect.key, true);
        STELLAR_BOOT_QUALITY = builder.comment("Maximum boot quality. Jade and UUK accessibility preferences also apply.")
                .defineEnum("quality", StellarHudMotion.ULTRA);
        STELLAR_BOOT_COLD = builder.defineInRange("coldBootMs", 720, 600, 800);
        STELLAR_BOOT_FAST = builder.defineInRange("fastBootMs", 320, 250, 400);
        STELLAR_BOOT_WARM = builder.defineInRange("warmBootMs", 100, 80, 120);
        STELLAR_BOOT_CACHE = builder.defineInRange("cacheMs", 1800, 200, 10000);
        builder.pop();
        builder.pop();
        builder.pop();
        SPEC = builder.build();
    }

    private ShanhaiUiClientConfig() {}

    public static boolean starLifterInventoryExpanded() { return STAR_LIFTER_INVENTORY.get(); }

    public static void setStarLifterInventoryExpanded(boolean expanded) {
        STAR_LIFTER_INVENTORY.set(expanded);
        SPEC.save();
    }

    public static boolean clearGlass() { return CLEAR_GLASS.get(); }
    public static void setClearGlass(boolean clear) { CLEAR_GLASS.set(clear); }

    /** 沿用既有設定鍵：true 為中性煙灰，false 為原深藍透明玻璃。 */
    public static boolean stellarGlass() { return STELLAR_GLASS.get(); }
    public static void setStellarGlass(boolean neutral) {
        STELLAR_GLASS.set(neutral);
        SPEC.save();
    }
}
