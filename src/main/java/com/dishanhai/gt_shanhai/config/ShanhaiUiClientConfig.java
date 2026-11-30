package com.dishanhai.gt_shanhai.config;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterBootTimeline;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;
import java.util.EnumMap;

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
    private static final ForgeConfigSpec.EnumValue<ArchiveQuality> ARCHIVE_QUALITY;
    private static final ForgeConfigSpec.IntValue KNOWLEDGE_HOLD;
    private static final ForgeConfigSpec.EnumValue<KnowledgeWorldKey> KNOWLEDGE_WORLD_KEY;
    private static final ForgeConfigSpec.EnumValue<KnowledgeHintMode> KNOWLEDGE_HINT_MODE;
    private static final ForgeConfigSpec.EnumValue<KnowledgeHintAnchor> KNOWLEDGE_HINT_ANCHOR;
    private static final ForgeConfigSpec.BooleanValue KNOWLEDGE_WORLD_ENABLED, KNOWLEDGE_JADE, KNOWLEDGE_COUNT,
            KNOWLEDGE_SOUND, KNOWLEDGE_BINDING_MIGRATED;
    private static final ForgeConfigSpec.IntValue KNOWLEDGE_HINT_X, KNOWLEDGE_HINT_Y, KNOWLEDGE_OPACITY, KNOWLEDGE_HINT_SCALE;
    private static final ForgeConfigSpec.IntValue KNOWLEDGE_READING_WIDTH, KNOWLEDGE_TEXT_SCALE, KNOWLEDGE_NAV_WIDTH,
            KNOWLEDGE_MOTION_SPEED;
    private static final ForgeConfigSpec.IntValue KNOWLEDGE_UI_SCALE, KNOWLEDGE_READING_ZOOM;
    private static final ForgeConfigSpec.IntValue KNOWLEDGE_LINE_SPACING, KNOWLEDGE_PARAGRAPH_SPACING;
    private static final ForgeConfigSpec.DoubleValue KNOWLEDGE_MODEL_ZOOM;
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> KNOWLEDGE_GRAPH_ZOOMS;
    private static final ForgeConfigSpec.EnumValue<KnowledgeLayout> KNOWLEDGE_LAYOUT;
    private static final ForgeConfigSpec.ConfigValue<String> KNOWLEDGE_COMPARISON;
    private static final ForgeConfigSpec.IntValue KNOWLEDGE_SPLIT_PERCENT;
    private static final ForgeConfigSpec.EnumValue<KnowledgeWidth> KNOWLEDGE_WIDTH;
    private static final ForgeConfigSpec.EnumValue<KnowledgeMotion> KNOWLEDGE_MOTION;
    private static final ForgeConfigSpec.EnumValue<NexusOpening> NEXUS_OPENING;
    private static final ForgeConfigSpec.IntValue NEXUS_VECTOR, NEXUS_BLUR, NEXUS_VOLUME;
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> NEXUS_ACCOUNTS;
    private record LayoutPanes(ForgeConfigSpec.IntValue navigation, ForgeConfigSpec.IntValue inspector) {}
    private static final EnumMap<KnowledgeLayout, LayoutPanes> LAYOUT_PANES = new EnumMap<>(KnowledgeLayout.class);
    private static final ForgeConfigSpec.BooleanValue KNOWLEDGE_CONTENTS, KNOWLEDGE_COMPACT;
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> KNOWLEDGE_FAVORITES, KNOWLEDGE_HISTORY,
            KNOWLEDGE_DEFAULTS, KNOWLEDGE_READING_OFFSETS;
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> PRODUCT_FAVORITES, PRODUCT_HISTORY;

    public enum KnowledgeWorldKey { BINDING, SHIFT_D, D }
    public enum KnowledgeHintMode { FULL, MINIMAL, HOLD_ONLY, HIDDEN }
    public enum KnowledgeHintAnchor { BOTTOM_RIGHT, BOTTOM_LEFT, TOP_SIDE, CUSTOM }
    public enum KnowledgeLayout { STANDARD, FOCUS, ENGINEERING, IMMERSIVE, COMPACT, SPLIT, FULLSCREEN }
    public enum KnowledgeWidth { AUTO, READING, STANDARD, WIDE, FULL_WIDTH }
    public enum KnowledgeMotion { OFF, REDUCED, BALANCED, IMMERSIVE }
    public enum NexusOpening { AUTO, FULL, QUICK, OFF }

    public static NexusOpening nexusOpening() { return NEXUS_OPENING.get(); }
    public static void setNexusOpening(NexusOpening value) { NEXUS_OPENING.set(value); }
    public static int nexusVector() { return NEXUS_VECTOR.get(); }
    public static void setNexusVector(int value) { NEXUS_VECTOR.set(value); }
    public static int nexusBlur() { return NEXUS_BLUR.get(); }
    public static void setNexusBlur(int value) { NEXUS_BLUR.set(value); }
    public static int nexusVolume() { return NEXUS_VOLUME.get(); }
    public static void setNexusVolume(int value) { NEXUS_VOLUME.set(value); }
    public static List<String> nexusAccounts() { return List.copyOf(NEXUS_ACCOUNTS.get()); }
    public static void setNexusAccounts(List<String> values) { NEXUS_ACCOUNTS.set(List.copyOf(values)); }

    public static final int DEFAULT_READING_ZOOM = 100;
    public static final int MIN_READING_ZOOM = 70;
    public static final int MAX_READING_ZOOM = 180;
    public static int knowledgeUiScale() { return KNOWLEDGE_UI_SCALE.get(); }
    public static void setKnowledgeUiScale(int percent) { KNOWLEDGE_UI_SCALE.set(percent); }
    public static int knowledgeReadingZoom() { return KNOWLEDGE_READING_ZOOM.get(); }
    public static void setKnowledgeReadingZoom(int percent) { KNOWLEDGE_READING_ZOOM.set(percent); }
    public static int knowledgeLineSpacing() { return KNOWLEDGE_LINE_SPACING.get(); }
    public static void setKnowledgeLineSpacing(int pixels) { KNOWLEDGE_LINE_SPACING.set(pixels); }
    public static int knowledgeParagraphSpacing() { return KNOWLEDGE_PARAGRAPH_SPACING.get(); }
    public static void setKnowledgeParagraphSpacing(int pixels) { KNOWLEDGE_PARAGRAPH_SPACING.set(pixels); }
    public static double knowledgeModelZoom() { return KNOWLEDGE_MODEL_ZOOM.get(); }
    public static void knowledgeModelZoom(double zoom) { KNOWLEDGE_MODEL_ZOOM.set(zoom); SPEC.save(); }
    public static List<String> knowledgeGraphZooms() { return List.copyOf(KNOWLEDGE_GRAPH_ZOOMS.get()); }
    public static void knowledgeGraphZooms(List<String> entries) { KNOWLEDGE_GRAPH_ZOOMS.set(List.copyOf(entries)); SPEC.save(); }
    public static KnowledgeLayout knowledgeLayout() { return KNOWLEDGE_LAYOUT.get(); }
    public static void setKnowledgeLayout(KnowledgeLayout value) { KNOWLEDGE_LAYOUT.set(value); }
    public static String knowledgeComparison() { return KNOWLEDGE_COMPARISON.get(); }
    public static void setKnowledgeComparison(String value) { KNOWLEDGE_COMPARISON.set(value); SPEC.save(); }
    public static int knowledgeSplitPercent() { return KNOWLEDGE_SPLIT_PERCENT.get(); }
    public static void setKnowledgeSplitPercent(int percent) { KNOWLEDGE_SPLIT_PERCENT.set(percent); SPEC.save(); }
    public static KnowledgeWidth knowledgeWidth() { return KNOWLEDGE_WIDTH.get(); }
    public static void setKnowledgeWidth(KnowledgeWidth value) { KNOWLEDGE_WIDTH.set(value); }
    public static int knowledgePane(KnowledgeLayout layout, boolean inspector) {
        var panes = LAYOUT_PANES.get(layout);
        return (inspector ? panes.inspector() : panes.navigation()).get();
    }
    public static void setKnowledgePane(KnowledgeLayout layout, boolean inspector, int width) {
        var panes = LAYOUT_PANES.get(layout);
        (inspector ? panes.inspector() : panes.navigation()).set(width);
    }

    public static int knowledgeHold() { return KNOWLEDGE_HOLD.get(); }
    public static void setKnowledgeHold(int millis) { KNOWLEDGE_HOLD.set(millis); }
    public static KnowledgeWorldKey knowledgeWorldKey() { return KNOWLEDGE_WORLD_KEY.get(); }
    public static void setKnowledgeWorldKey(KnowledgeWorldKey mode) { KNOWLEDGE_WORLD_KEY.set(mode); }
    public static KnowledgeHintMode knowledgeHintMode() { return KNOWLEDGE_HINT_MODE.get(); }
    public static void setKnowledgeHintMode(KnowledgeHintMode value) { KNOWLEDGE_HINT_MODE.set(value); }
    public static KnowledgeHintAnchor knowledgeHintAnchor() { return KNOWLEDGE_HINT_ANCHOR.get(); }
    public static void setKnowledgeHintAnchor(KnowledgeHintAnchor value) { KNOWLEDGE_HINT_ANCHOR.set(value); }
    public static boolean knowledgeWorldEnabled() { return KNOWLEDGE_WORLD_ENABLED.get(); }
    public static void setKnowledgeWorldEnabled(boolean enabled) { KNOWLEDGE_WORLD_ENABLED.set(enabled); }
    public static boolean knowledgeJade() { return KNOWLEDGE_JADE.get(); }
    public static void setKnowledgeJade(boolean enabled) { KNOWLEDGE_JADE.set(enabled); }
    public static boolean knowledgeCount() { return KNOWLEDGE_COUNT.get(); }
    public static void setKnowledgeCount(boolean enabled) { KNOWLEDGE_COUNT.set(enabled); }
    public static boolean knowledgeSound() { return KNOWLEDGE_SOUND.get(); }
    public static void setKnowledgeSound(boolean enabled) { KNOWLEDGE_SOUND.set(enabled); }
    public static int knowledgeHintX() { return KNOWLEDGE_HINT_X.get(); }
    public static void setKnowledgeHintX(int value) { KNOWLEDGE_HINT_X.set(value); }
    public static int knowledgeHintY() { return KNOWLEDGE_HINT_Y.get(); }
    public static void setKnowledgeHintY(int value) { KNOWLEDGE_HINT_Y.set(value); }
    public static int knowledgeOpacity() { return KNOWLEDGE_OPACITY.get(); }
    public static void setKnowledgeOpacity(int value) { KNOWLEDGE_OPACITY.set(value); }
    public static int knowledgeHintScale() { return KNOWLEDGE_HINT_SCALE.get(); }
    public static void setKnowledgeHintScale(int value) { KNOWLEDGE_HINT_SCALE.set(value); }
    public static int knowledgeReadingWidth() { return KNOWLEDGE_READING_WIDTH.get(); }
    public static void setKnowledgeReadingWidth(int value) { KNOWLEDGE_READING_WIDTH.set(value); }
    public static int knowledgeTextScale() { return KNOWLEDGE_TEXT_SCALE.get(); }
    public static void setKnowledgeTextScale(int value) { KNOWLEDGE_TEXT_SCALE.set(value); }
    public static int knowledgeNavWidth() { return KNOWLEDGE_NAV_WIDTH.get(); }
    public static void setKnowledgeNavWidth(int value) { KNOWLEDGE_NAV_WIDTH.set(value); }
    public static int knowledgeMotionSpeed() { return KNOWLEDGE_MOTION_SPEED.get(); }
    public static void setKnowledgeMotionSpeed(int value) { KNOWLEDGE_MOTION_SPEED.set(value); }
    public static KnowledgeMotion knowledgeMotion() { return KNOWLEDGE_MOTION.get(); }
    public static void setKnowledgeMotion(KnowledgeMotion value) { KNOWLEDGE_MOTION.set(value); }
    public static boolean knowledgeContents() { return KNOWLEDGE_CONTENTS.get(); }
    public static void setKnowledgeContents(boolean value) { KNOWLEDGE_CONTENTS.set(value); }
    public static boolean knowledgeCompact() { return KNOWLEDGE_COMPACT.get(); }
    public static void setKnowledgeCompact(boolean value) { KNOWLEDGE_COMPACT.set(value); }
    public static boolean knowledgeBindingMigrated() { return KNOWLEDGE_BINDING_MIGRATED.get(); }
    public static void finishKnowledgeBindingMigration() {
        KNOWLEDGE_WORLD_KEY.set(KnowledgeWorldKey.BINDING);
        KNOWLEDGE_BINDING_MIGRATED.set(true);
        SPEC.save();
    }
    public static List<String> knowledgeFavorites() { return List.copyOf(KNOWLEDGE_FAVORITES.get()); }
    public static List<String> productFavorites() { return List.copyOf(PRODUCT_FAVORITES.get()); }
    public static void setProductFavorites(List<String> values) { PRODUCT_FAVORITES.set(List.copyOf(values)); }
    public static List<String> productHistory() { return List.copyOf(PRODUCT_HISTORY.get()); }
    public static void setProductHistory(List<String> values) { PRODUCT_HISTORY.set(List.copyOf(values)); }
    public static List<String> knowledgeHistory() { return List.copyOf(KNOWLEDGE_HISTORY.get()); }
    public static List<String> knowledgeDefaults() { return List.copyOf(KNOWLEDGE_DEFAULTS.get()); }
    public static List<String> knowledgeReadingOffsets() { return List.copyOf(KNOWLEDGE_READING_OFFSETS.get()); }
    public static void knowledgeFavorites(List<String> entries) { KNOWLEDGE_FAVORITES.set(List.copyOf(entries)); SPEC.save(); }
    public static void knowledgeHistory(List<String> entries) { KNOWLEDGE_HISTORY.set(List.copyOf(entries)); SPEC.save(); }
    public static void knowledgeDefaults(List<String> entries) { KNOWLEDGE_DEFAULTS.set(List.copyOf(entries)); SPEC.save(); }
    public static void knowledgeReadingOffsets(List<String> entries) { KNOWLEDGE_READING_OFFSETS.set(List.copyOf(entries)); SPEC.save(); }

    public enum ArchiveQuality {
        LOW(0), MEDIUM(12), HIGH(24), MAX(60), AUTO(24);

        public final int rate;

        ArchiveQuality(int rate) { this.rate = rate; }

        public static ArchiveQuality current() { return ARCHIVE_QUALITY.get(); }
        public static void set(ArchiveQuality next) { ARCHIVE_QUALITY.set(next); }
        public void cycle() {
            ARCHIVE_QUALITY.set(values()[(ordinal() + 1) % values().length]);
            SPEC.save();
        }
    }

    public enum ArchiveEffect {
        SHADER, REDUCED, STARTUP, PAGE, MODEL, VECTOR, ENVIRONMENT, SOUND;

        private ForgeConfigSpec.BooleanValue value;
        public boolean enabled() { return value.get(); }
        public void toggle() {
            value.set(!enabled());
            SPEC.save();
        }
    }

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
        builder.push("knowledge");
        KNOWLEDGE_HOLD = builder.defineInRange("holdMillis", 450, 150, 2000);
        KNOWLEDGE_WORLD_KEY = builder.defineEnum("worldKey", KnowledgeWorldKey.BINDING);
        KNOWLEDGE_WORLD_ENABLED = builder.define("worldEnabled", true);
        KNOWLEDGE_JADE = builder.define("jade", true);
        KNOWLEDGE_COUNT = builder.define("showCount", true);
        KNOWLEDGE_SOUND = builder.define("completionSound", true);
        KNOWLEDGE_BINDING_MIGRATED = builder.define("bindingMigrated", false);
        KNOWLEDGE_HINT_MODE = builder.defineEnum("hintMode", KnowledgeHintMode.FULL);
        KNOWLEDGE_HINT_ANCHOR = builder.defineEnum("hintAnchor", KnowledgeHintAnchor.BOTTOM_RIGHT);
        KNOWLEDGE_HINT_X = builder.defineInRange("hintXPercent", 100, 0, 100);
        KNOWLEDGE_HINT_Y = builder.defineInRange("hintYPercent", 100, 0, 100);
        KNOWLEDGE_OPACITY = builder.defineInRange("hintOpacityPercent", 88, 30, 100);
        KNOWLEDGE_HINT_SCALE = builder.defineInRange("hintScalePercent", 100, 75, 150);
        KNOWLEDGE_READING_WIDTH = builder.defineInRange("readingWidth", 640, 300, 900);
        KNOWLEDGE_TEXT_SCALE = builder.defineInRange("textScalePercent", 100, 85, 160);
        KNOWLEDGE_NAV_WIDTH = builder.defineInRange("navigationWidth", 156, 100, 260);
        KNOWLEDGE_MOTION_SPEED = builder.defineInRange("motionSpeedPercent", 100, 0, 200);
        KNOWLEDGE_MOTION = builder.defineEnum("motion", KnowledgeMotion.BALANCED);
        NEXUS_OPENING = builder.defineEnum("nexusOpening", NexusOpening.AUTO);
        NEXUS_VECTOR = builder.defineInRange("nexusVectorPercent", 100, 0, 100);
        NEXUS_BLUR = builder.defineInRange("nexusBlurPercent", 25, 0, 100);
        NEXUS_VOLUME = builder.defineInRange("nexusVolumePercent", 45, 0, 100);
        NEXUS_ACCOUNTS = builder.defineListAllowEmpty(List.of("nexusAccounts"), List.of(), value -> value instanceof String);
        KNOWLEDGE_CONTENTS = builder.define("contentsOpen", true);
        KNOWLEDGE_COMPACT = builder.define("compactNavigation", false);
        KNOWLEDGE_UI_SCALE = builder.defineInRange("interfaceScalePercent", 100, 100, 150);
        KNOWLEDGE_READING_ZOOM = builder.defineInRange("readingZoomPercent", DEFAULT_READING_ZOOM, MIN_READING_ZOOM, MAX_READING_ZOOM);
        KNOWLEDGE_LINE_SPACING = builder.defineInRange("lineSpacing", 4, 0, 12);
        KNOWLEDGE_PARAGRAPH_SPACING = builder.defineInRange("paragraphSpacing", 8, 3, 24);
        KNOWLEDGE_MODEL_ZOOM = builder.defineInRange("modelZoom", 1.0, .62, 4.0);
        KNOWLEDGE_GRAPH_ZOOMS = builder.defineListAllowEmpty(List.of("graphZooms"), List.of(), value -> value instanceof String);
        KNOWLEDGE_LAYOUT = builder.defineEnum("workspaceLayout", KnowledgeLayout.STANDARD);
        KNOWLEDGE_COMPARISON = builder.define("comparisonDocument", "");
        KNOWLEDGE_SPLIT_PERCENT = builder.defineInRange("splitPercent", 50, 25, 75);
        KNOWLEDGE_WIDTH = builder.defineEnum("contentWidth", KnowledgeWidth.AUTO);
        builder.push("workspacePanes");
        for (var layout : KnowledgeLayout.values()) {
            builder.push(layout.name());
            LAYOUT_PANES.put(layout, new LayoutPanes(builder.defineInRange("navigation", 0, -360, 360),
                    builder.defineInRange("inspector", 0, -360, 360)));
            builder.pop();
        }
        builder.pop();
        KNOWLEDGE_FAVORITES = builder.defineListAllowEmpty(List.of("favorites"), List.of(), value -> value instanceof String);
        PRODUCT_FAVORITES = builder.defineListAllowEmpty(List.of("productFavorites"), List.of(), value -> value instanceof String);
        PRODUCT_HISTORY = builder.defineListAllowEmpty(List.of("productHistory"), List.of(), value -> value instanceof String);
        KNOWLEDGE_HISTORY = builder.defineListAllowEmpty(List.of("history"), List.of(), value -> value instanceof String);
        KNOWLEDGE_DEFAULTS = builder.defineListAllowEmpty(List.of("defaults"), List.of(), value -> value instanceof String);
        KNOWLEDGE_READING_OFFSETS = builder.defineListAllowEmpty(List.of("readingOffsets"), List.of(), value -> value instanceof String);
        builder.pop();
        CLEAR_GLASS = builder.define("clearGlass", false);
        STELLAR_GLASS = builder.define("stellarGlass", true);
        builder.push("starLifter");
        builder.push("archive");
        ARCHIVE_QUALITY = builder.defineEnum("quality", ArchiveQuality.AUTO);
        ArchiveEffect.SHADER.value = builder.define("shader", true);
        ArchiveEffect.REDUCED.value = builder.define("reducedMotion", false);
        ArchiveEffect.STARTUP.value = builder.define("startup", true);
        ArchiveEffect.PAGE.value = builder.define("pageMotion", true);
        ArchiveEffect.MODEL.value = builder.define("modelMotion", true);
        ArchiveEffect.VECTOR.value = builder.define("vectorMotion", true);
        ArchiveEffect.ENVIRONMENT.value = builder.define("environmentMotion", true);
        ArchiveEffect.SOUND.value = builder.define("interfaceSound", true);
        builder.pop();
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
