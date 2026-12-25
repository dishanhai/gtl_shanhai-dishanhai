package com.dishanhai.gt_shanhai.config;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterBootTimeline;
import com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipOptions;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTypes.Density;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;
import java.util.EnumMap;

/** 山海：本機 UI 外觀偏好。 */
public final class ShanhaiUiClientConfig {
    public static final ForgeConfigSpec SPEC;
    public static final SeriesTooltipOptions SERIES_TOOLTIP;
    private static final ForgeConfigSpec.BooleanValue THIRD_PARTY_TOOLTIPS, TOOLTIP_ANIMATION;
    private static final ForgeConfigSpec.EnumValue<Density> TOOLTIP_DENSITY;
    private static final ForgeConfigSpec.BooleanValue CLEAR_GLASS, STELLAR_GLASS;
    private static final ForgeConfigSpec.IntValue MILLENNIUM_SKY;
    public static final int ASTERIA_DEFAULT_SKY = 10, ASTERIA_SKIES = 12;
    private static final ForgeConfigSpec.IntValue ASTERIA_SKY;
    private static final ForgeConfigSpec.BooleanValue MILLENNIUM_DENSE, MILLENNIUM_DETAILS;
    private static final ForgeConfigSpec.EnumValue<StarLifterMotion> STAR_LIFTER_MOTION;
    private static final ForgeConfigSpec.IntValue STAR_LIFTER_TOOLTIP_BOOT;
    private static final ForgeConfigSpec.EnumValue<StarLifterEntrance> STAR_LIFTER_ENTRANCE;
    private static final ForgeConfigSpec.EnumValue<StarLifterLight> STAR_LIFTER_LIGHT;
    private static final ForgeConfigSpec.EnumValue<StarLifterFxQuality> STAR_LIFTER_FX_QUALITY;
    private static final ForgeConfigSpec.EnumValue<StellarBackgroundQuality> STELLAR_BACKGROUND_QUALITY;
    private static final ForgeConfigSpec.BooleanValue STELLAR_BACKGROUND_REDUCED;
    private static final ForgeConfigSpec.BooleanValue MATERIAL_MOTION, MATERIAL_UPGRADE, MATERIAL_DISTORTION;
    private static final ForgeConfigSpec.DoubleValue MATERIAL_GLOW, MATERIAL_SPEED;
    private static final ForgeConfigSpec.EnumValue<StarLifterMaterialQuality> MATERIAL_QUALITY;
    private static final ForgeConfigSpec.BooleanValue STAR_LIFTER_INVENTORY, STAR_LIFTER_WORKBENCH_INVENTORY;
    private static final ForgeConfigSpec.EnumValue<WorkbenchMode> WORKBENCH_MODE;
    private static final ForgeConfigSpec.EnumValue<WorkbenchNavigation> WORKBENCH_NAVIGATION;
    private static final ForgeConfigSpec.IntValue WORKBENCH_INSPECTOR_WIDTH;
    private static final ForgeConfigSpec.ConfigValue<String> WORKBENCH_PAGE_LAYOUTS;
    private static final ForgeConfigSpec.EnumValue<ResearchQuality> RESEARCH_QUALITY;
    private static final ForgeConfigSpec.DoubleValue RESEARCH_VOLUME, RESEARCH_MOTION, ENGINEERING_VOLUME, GUIXU_VOLUME;
    private static final ForgeConfigSpec.EnumValue<GuixuRenderProfile> GUIXU_RENDER_PROFILE;
    private static final ForgeConfigSpec.BooleanValue GUIXU_MEMORIAL_MUTED, GUIXU_MEMORIAL_BACKDROP;
    private static final ForgeConfigSpec.IntValue GUIXU_MEMORIAL_TEXT_SCALE;
    private static final ForgeConfigSpec.DoubleValue GUIXU_MEMORIAL_LINES, GUIXU_MEMORIAL_LIGHT, GUIXU_MEMORIAL_HALO,
            GUIXU_MEMORIAL_MUSIC, GUIXU_MEMORIAL_EFFECTS;
    private static final ForgeConfigSpec.EnumValue<GuixuMemorialQuality> GUIXU_MEMORIAL_QUALITY;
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
    private static final ForgeConfigSpec.BooleanValue DECLARATION_AUTOPLAY;
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> DECLARATION_VISITS;
    private record LayoutPanes(ForgeConfigSpec.IntValue navigation, ForgeConfigSpec.IntValue inspector) {}
    private static final EnumMap<KnowledgeLayout, LayoutPanes> LAYOUT_PANES = new EnumMap<>(KnowledgeLayout.class);
    private static final ForgeConfigSpec.BooleanValue KNOWLEDGE_CONTENTS, KNOWLEDGE_COMPACT;
    private static final ForgeConfigSpec.BooleanValue HUMANISTIC_PROMPTS;
    static final CultureDisplayConfig CULTURE;
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> KNOWLEDGE_FAVORITES, KNOWLEDGE_HISTORY,
            KNOWLEDGE_DEFAULTS, KNOWLEDGE_READING_OFFSETS;
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> PRODUCT_FAVORITES, PRODUCT_HISTORY;

    public static boolean thirdPartyTooltips() { return SPEC.isLoaded() && THIRD_PARTY_TOOLTIPS.get(); }
    public static boolean tooltipAnimation() { return !SPEC.isLoaded() || TOOLTIP_ANIMATION.get(); }
    public static Density tooltipDensity() { return SPEC.isLoaded() ? TOOLTIP_DENSITY.get() : Density.ENGINEERING; }

    public enum KnowledgeWorldKey { BINDING, SHIFT_D, D }
    public enum KnowledgeHintMode { FULL, MINIMAL, HOLD_ONLY, HIDDEN }
    public enum KnowledgeHintAnchor { BOTTOM_RIGHT, BOTTOM_LEFT, TOP_SIDE, CUSTOM }
    public enum KnowledgeLayout { STANDARD, FOCUS, ENGINEERING, IMMERSIVE, COMPACT, SPLIT, FULLSCREEN }
    public enum KnowledgeWidth { AUTO, READING, STANDARD, WIDE, FULL_WIDTH }
    public enum KnowledgeMotion { OFF, REDUCED, BALANCED, IMMERSIVE }
    public enum NexusOpening { AUTO, FULL, QUICK, OFF }
    public enum GuixuMemorialQuality { LOW, MEDIUM, HIGH, AUTO, STATIC }

    public enum GuixuRenderProfile {
        FULL(true, true, true), BALANCED(true, false, true), LOW(true, false, true), PERFORMANCE(false, false, true),
        LOW_MOTION(true, false, false);

        private final boolean backdrop, animateBackdrop, animateControls;

        GuixuRenderProfile(boolean backdrop, boolean animateBackdrop, boolean animateControls) {
            this.backdrop = backdrop;
            this.animateBackdrop = animateBackdrop;
            this.animateControls = animateControls;
        }

        public boolean hasBackdrop() { return backdrop; }
        public boolean animatesBackdrop() { return animateBackdrop; }
        public boolean animatesControls() { return animateControls; }
    }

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
    public static boolean declarationAutoplay() { return !SPEC.isLoaded() || DECLARATION_AUTOPLAY.get(); }
    public static void setDeclarationAutoplay(boolean value) {
        DECLARATION_AUTOPLAY.set(value);
        SPEC.save();
    }
    public static boolean recordDeclarationFirstVisit(String account) {
        if (!SPEC.isLoaded()) return false;
        var visits = DECLARATION_VISITS.get();
        if (visits.contains(account)) return false;
        var updated = new java.util.ArrayList<String>(visits.size() + 1);
        updated.add(account);
        updated.addAll(visits);
        DECLARATION_VISITS.set(List.copyOf(updated));
        SPEC.save();
        return true;
    }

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
    public static boolean humanisticPrompts() { return !SPEC.isLoaded() || HUMANISTIC_PROMPTS.get(); }
    public static void setHumanisticPrompts(boolean value) { HUMANISTIC_PROMPTS.set(value); }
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

    public static void setEngineeringVolume(double volume) {
        ENGINEERING_VOLUME.set(Math.clamp(volume, 0, 1));
        SPEC.save();
    }
    public static float guixuVolume() { return GUIXU_VOLUME.get().floatValue(); }
    public static GuixuRenderProfile guixuRenderProfile() { return GUIXU_RENDER_PROFILE.get(); }

    public static void cycleGuixuRenderProfile() {
        var profiles = GuixuRenderProfile.values();
        GUIXU_RENDER_PROFILE.set(profiles[(guixuRenderProfile().ordinal() + 1) % profiles.length]);
        SPEC.save();
    }
    public static boolean guixuMemorialMuted() { return SPEC.isLoaded() && GUIXU_MEMORIAL_MUTED.get(); }
    public static void setGuixuMemorialMuted(boolean value) {
        GUIXU_MEMORIAL_MUTED.set(value);
        SPEC.save();
    }
    public static boolean guixuMemorialBackdrop() { return !SPEC.isLoaded() || GUIXU_MEMORIAL_BACKDROP.get(); }
    public static void setGuixuMemorialBackdrop(boolean value) {
        GUIXU_MEMORIAL_BACKDROP.set(value);
        SPEC.save();
    }
    public static int guixuMemorialTextScale() { return SPEC.isLoaded() ? GUIXU_MEMORIAL_TEXT_SCALE.get() : 100; }
    public static void setGuixuMemorialTextScale(int percent) {
        GUIXU_MEMORIAL_TEXT_SCALE.set(percent);
        SPEC.save();
    }
    public static GuixuMemorialQuality guixuMemorialQuality() {
        return SPEC.isLoaded() ? GUIXU_MEMORIAL_QUALITY.get() : GuixuMemorialQuality.AUTO;
    }
    public static void setGuixuMemorialQuality(GuixuMemorialQuality quality) {
        GUIXU_MEMORIAL_QUALITY.set(quality);
        SPEC.save();
    }
    public static double guixuMemorialLineSpacing() { return SPEC.isLoaded() ? GUIXU_MEMORIAL_LINES.get() : 1.7; }
    public static double guixuMemorialLight() { return SPEC.isLoaded() ? GUIXU_MEMORIAL_LIGHT.get() : 1; }
    public static double guixuMemorialHalo() { return SPEC.isLoaded() ? GUIXU_MEMORIAL_HALO.get() : 1; }
    public static double guixuMemorialMusic() { return SPEC.isLoaded() ? GUIXU_MEMORIAL_MUSIC.get() : 1; }
    public static double guixuMemorialEffects() { return SPEC.isLoaded() ? GUIXU_MEMORIAL_EFFECTS.get() : .5; }
    public static void cycleGuixuMemorialLineSpacing() {
        double current = GUIXU_MEMORIAL_LINES.get();
        GUIXU_MEMORIAL_LINES.set(current >= 1.85 ? 1.55 : Math.min(1.85, current + .15));
        SPEC.save();
    }
    public static void cycleGuixuMemorialLight() { cycleMemorialVolume(GUIXU_MEMORIAL_LIGHT); }
    public static void cycleGuixuMemorialHalo() { cycleMemorialVolume(GUIXU_MEMORIAL_HALO); }
    public static void cycleGuixuMemorialMusic() { cycleMemorialVolume(GUIXU_MEMORIAL_MUSIC); }
    public static void cycleGuixuMemorialEffects() { cycleMemorialVolume(GUIXU_MEMORIAL_EFFECTS); }

    private static void cycleMemorialVolume(ForgeConfigSpec.DoubleValue setting) {
        setting.set(nextQuarter(setting.get()));
        SPEC.save();
    }
    public static void cycleGuixuVolume() {
        GUIXU_VOLUME.set(nextQuarter(GUIXU_VOLUME.get()));
        SPEC.save();
    }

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

    public enum WorkbenchEffect {
        VECTOR_MOTION(true), POINTER_REFLECTION(true), BUTTON_ELASTICITY(true), SCENE_RESPONSE(true),
        GLASS_REFRACTION(true), HIGH_CONTRAST(false);

        private final boolean initial;
        private ForgeConfigSpec.BooleanValue value;

        WorkbenchEffect(boolean initial) { this.initial = initial; }

        public boolean enabled() { return value.get(); }

        public void toggle() {
            value.set(!enabled());
            SPEC.save();
        }
    }

    public enum StellarBackgroundQuality {
        MINIMAL, LOW, MEDIUM, HIGH, ULTRA, ADAPTIVE;

        public static StellarBackgroundQuality current() { return STELLAR_BACKGROUND_QUALITY.get(); }

        public static void set(StellarBackgroundQuality quality) {
            STELLAR_BACKGROUND_QUALITY.set(quality);
            SPEC.save();
        }
    }

    public static boolean stellarBackgroundReducedMotion() { return STELLAR_BACKGROUND_REDUCED.get(); }

    public enum WorkbenchMode {
        STANDARD, IMMERSIVE, PROFESSIONAL;

        public static WorkbenchMode current() { return WORKBENCH_MODE.get(); }

        public void save() {
            WORKBENCH_MODE.set(this);
            SPEC.save();
        }
    }

    public enum WorkbenchNavigation {
        AUTO, EXPANDED, COMPACT;

        public static WorkbenchNavigation current() { return WORKBENCH_NAVIGATION.get(); }

        public void save() {
            WORKBENCH_NAVIGATION.set(this);
            SPEC.save();
        }
    }

    public enum StellarSceneOption {
        BLUR(0, 50, 100, 150), DENSITY(75, 100, 125), ZOOM(75, 100, 125, 150),
        STELLAR_SIZE(55, 75, 100), FRAME_CAP(0, 20, 30, 60), BLOOM(0, 1),
        BRIGHTNESS(30, 60, 80, 100, 125), RING_FRAMING(0, 25, 50, 75, 100),
        ANIMATION(0, 25, 50, 75, 100), INVENTORY_DENSITY(80, 100, 125, 150);

        private final int[] choices;
        private ForgeConfigSpec.IntValue value;
        private Integer preview;

        StellarSceneOption(int... choices) { this.choices = choices; }

        public int current() { return preview == null ? value.get() : preview; }
        public int minimum() { return choices[0]; }
        public int maximum() { return choices[choices.length - 1]; }

        public void preview(int selected) { preview = selected; }
        public void cancelPreview() { preview = null; }

        public void save(int selected) {
            cancelPreview();
            value.set(selected);
            SPEC.save();
        }

        public void cycle() {
            int current = current();
            for (int choice : choices) {
                if (choice > current) {
                    value.set(choice);
                    SPEC.save();
                    return;
                }
            }
            value.set(choices[0]);
            SPEC.save();
        }

        private void define(ForgeConfigSpec.Builder builder, String key, int initial) {
            value = builder.defineInRange(key, initial, choices[0], choices[choices.length - 1]);
        }
    }

    public static void setStellarBackgroundReducedMotion(boolean reduced) {
        STELLAR_BACKGROUND_REDUCED.set(reduced);
        SPEC.save();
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

        public void toggle() {
            value.set(!enabled());
            SPEC.save();
        }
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
        builder.push("tooltip");
        THIRD_PARTY_TOOLTIPS = builder.define("styleThirdParty", false);
        TOOLTIP_ANIMATION = builder.define("animation", true);
        TOOLTIP_DENSITY = builder.defineEnum("maximumDensity", Density.ENGINEERING);
        SERIES_TOOLTIP = new SeriesTooltipOptions(builder);
        builder.pop();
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
        DECLARATION_AUTOPLAY = builder.define("declarationAutoplay", true);
        DECLARATION_VISITS = builder.defineListAllowEmpty(List.of("declarationVisits"), List.of(), value -> value instanceof String);
        KNOWLEDGE_CONTENTS = builder.define("contentsOpen", true);
        KNOWLEDGE_COMPACT = builder.define("compactNavigation", false);
        HUMANISTIC_PROMPTS = builder.define("humanisticPrompts", true);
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
        MILLENNIUM_SKY = builder.defineInRange("millenniumSky", MillenniumSkies.AUTO, 0, MillenniumSkies.LAST);
        ASTERIA_SKY = builder.defineInRange("asteriaSky", ASTERIA_DEFAULT_SKY, 1, ASTERIA_SKIES);
        MILLENNIUM_DENSE = builder.define("millenniumDense", false);
        MILLENNIUM_DETAILS = builder.define("millenniumDetails", true);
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
        STAR_LIFTER_WORKBENCH_INVENTORY = builder.define("workbenchInventoryPinned", false);
        WORKBENCH_MODE = builder.defineEnum("workbenchMode", WorkbenchMode.STANDARD);
        WORKBENCH_NAVIGATION = builder.defineEnum("workbenchNavigation", WorkbenchNavigation.AUTO);
        WORKBENCH_INSPECTOR_WIDTH = builder.defineInRange("workbenchInspectorWidth", 0, 0, 520);
        WORKBENCH_PAGE_LAYOUTS = builder.define("workbenchPageLayouts", "");
        STAR_LIFTER_FX_QUALITY = builder.defineEnum("effectsQuality", StarLifterFxQuality.ADAPTIVE);
        builder.push("background");
        STELLAR_BACKGROUND_QUALITY = builder.defineEnum("quality", StellarBackgroundQuality.ADAPTIVE);
        STELLAR_BACKGROUND_REDUCED = builder.define("reducedMotion", false);
        for (var option : WorkbenchEffect.values()) {
            option.value = builder.define("workbench." + option.name().toLowerCase(java.util.Locale.ROOT), option.initial);
        }
        StellarSceneOption.BLUR.define(builder, "glassBlur", 100);
        StellarSceneOption.DENSITY.define(builder, "glassDensity", 100);
        StellarSceneOption.ZOOM.define(builder, "sceneZoom", 100);
        StellarSceneOption.STELLAR_SIZE.define(builder, "stellarSize", 100);
        StellarSceneOption.FRAME_CAP.define(builder, "sceneFps", 0);
        StellarSceneOption.BLOOM.define(builder, "sceneBloom", 1);
        StellarSceneOption.BRIGHTNESS.define(builder, "sceneBrightness", 100);
        StellarSceneOption.RING_FRAMING.define(builder, "sceneRingFraming", 50);
        StellarSceneOption.ANIMATION.define(builder, "sceneAnimation", 100);
        StellarSceneOption.INVENTORY_DENSITY.define(builder, "inventoryGlassDensity", 100);
        builder.pop();
        builder.push("materials");
        MATERIAL_MOTION = builder.define("dynamic", true);
        MATERIAL_UPGRADE = builder.define("upgradeTransition", true);
        MATERIAL_DISTORTION = builder.define("spacetimeDistortion", true);
        MATERIAL_GLOW = builder.defineInRange("glowStrength", 1.0, 0.0, 2.0);
        MATERIAL_SPEED = builder.defineInRange("animationSpeed", 1.0, .25, 2.0);
        MATERIAL_QUALITY = builder.defineEnum("animationQuality", StarLifterMaterialQuality.HIGH);
        builder.pop();
        ENGINEERING_VOLUME = builder.defineInRange("engineeringVolume", 0.75, 0.0, 1.0);
        GUIXU_VOLUME = builder.defineInRange("guixuVolume", 0.75, 0.0, 1.0);
        GUIXU_RENDER_PROFILE = builder.defineEnum("guixuRenderProfile", GuixuRenderProfile.BALANCED);
        GUIXU_MEMORIAL_MUTED = builder.define("guixuMemorialMuted", false);
        GUIXU_MEMORIAL_BACKDROP = builder.define("guixuMemorialBackdrop", true);
        GUIXU_MEMORIAL_TEXT_SCALE = builder.defineInRange("guixuMemorialTextScalePercent", 100, 85, 135);
        GUIXU_MEMORIAL_QUALITY = builder.defineEnum("guixuMemorialQuality", GuixuMemorialQuality.AUTO);
        GUIXU_MEMORIAL_LINES = builder.defineInRange("guixuMemorialLineSpacing", 1.7, 1.55, 1.85);
        GUIXU_MEMORIAL_LIGHT = builder.defineInRange("guixuMemorialBackgroundLight", 1.0, 0.0, 1.0);
        GUIXU_MEMORIAL_HALO = builder.defineInRange("guixuMemorialHalo", 1.0, 0.0, 1.0);
        GUIXU_MEMORIAL_MUSIC = builder.defineInRange("guixuMemorialMusicVolume", 1.0, 0.0, 1.0);
        GUIXU_MEMORIAL_EFFECTS = builder.defineInRange("guixuMemorialEffectsVolume", 0.5, 0.0, 1.0);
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
        CULTURE = new CultureDisplayConfig(builder);
        SPEC = builder.build();
    }

    private ShanhaiUiClientConfig() {}

    public static boolean starLifterInventoryExpanded() { return STAR_LIFTER_INVENTORY.get(); }

    public static boolean starLifterWorkbenchInventoryPinned() { return STAR_LIFTER_WORKBENCH_INVENTORY.get(); }
    public static int workbenchInspectorWidth() { return WORKBENCH_INSPECTOR_WIDTH.get(); }
    public static String workbenchPageLayouts() { return WORKBENCH_PAGE_LAYOUTS.get(); }

    public static void saveWorkbenchInspectorWidth(int width) {
        WORKBENCH_INSPECTOR_WIDTH.set(width);
        SPEC.save();
    }

    public static void saveWorkbenchPageLayouts(String layouts) {
        WORKBENCH_PAGE_LAYOUTS.set(layouts);
        SPEC.save();
    }

    public static void setStarLifterWorkbenchInventoryPinned(boolean pinned) {
        STAR_LIFTER_WORKBENCH_INVENTORY.set(pinned);
        SPEC.save();
    }

    public static void applyStarLifterWorkbenchPreset(int level) {
        STAR_LIFTER_FX_QUALITY.set(switch (level) {
            case 0 -> StarLifterFxQuality.LOW;
            case 1 -> StarLifterFxQuality.MEDIUM;
            case 2 -> StarLifterFxQuality.HIGH;
            case 3 -> StarLifterFxQuality.ULTRA;
            default -> StarLifterFxQuality.ADAPTIVE;
        });
        STELLAR_BACKGROUND_QUALITY.set(switch (level) {
            case 0 -> StellarBackgroundQuality.LOW;
            case 1 -> StellarBackgroundQuality.MEDIUM;
            case 2 -> StellarBackgroundQuality.HIGH;
            case 3 -> StellarBackgroundQuality.ULTRA;
            default -> StellarBackgroundQuality.ADAPTIVE;
        });
        if (level < 4) {
            STAR_LIFTER_MOTION.set(level == 0 ? StarLifterMotion.MINIMAL : level == 3 ? StarLifterMotion.FULL : StarLifterMotion.STANDARD);
            MATERIAL_QUALITY.set(StarLifterMaterialQuality.values()[level + 1]);
            StellarSceneOption.BLUR.value.set(level == 0 ? 50 : level == 3 ? 150 : 100);
            StellarSceneOption.BLOOM.value.set(level == 0 ? 0 : 1);
            StellarSceneOption.FRAME_CAP.value.set(level == 0 ? 30 : 0);
        }
        SPEC.save();
    }

    public static void resetStarLifterWorkbenchSettings(int group) {
        switch (group) {
            case 0 -> {
                reset(STAR_LIFTER_ENTRANCE);
                reset(STAR_LIFTER_WORKBENCH_INVENTORY);
                reset(WORKBENCH_MODE);
                reset(WORKBENCH_NAVIGATION);
                reset(WORKBENCH_INSPECTOR_WIDTH);
                reset(WORKBENCH_PAGE_LAYOUTS);
            }
            case 1 -> { reset(StarLifterVisual.PREVIEW.value); reset(StarLifterVisual.PREVIEW_MOTION.value); reset(STAR_LIFTER_LIGHT); }
            case 2 -> {
                reset(StarLifterVisual.WORLD_STELLAR_EFFECT.value);
                reset(StarLifterVisual.WORLD_COLLECTORS.value);
                reset(StarLifterVisual.WORLD_DETAIL.value);
            }
            case 3 -> { for (var option : StarLifterFx.values()) reset(option.value); }
            case 4 -> {
                reset(STELLAR_BACKGROUND_QUALITY);
                reset(STELLAR_BACKGROUND_REDUCED);
                for (var option : StellarSceneOption.values()) reset(option.value);
            }
            case 5 -> {
                reset(STAR_LIFTER_MOTION);
                reset(StarLifterVisual.TERMINAL_MOTION.value);
                for (var option : WorkbenchEffect.values()) reset(option.value);
            }
            case 6 -> reset(ENGINEERING_VOLUME);
            case 7 -> { reset(STAR_LIFTER_FX_QUALITY); reset(MATERIAL_QUALITY); }
            default -> throw new IllegalArgumentException("Unknown Star Lifter workbench settings group: " + group);
        }
        SPEC.save();
    }

    private static <T> void reset(ForgeConfigSpec.ConfigValue<T> setting) { setting.set(setting.getDefault()); }

    public static void setStarLifterInventoryExpanded(boolean expanded) {
        STAR_LIFTER_INVENTORY.set(expanded);
        SPEC.save();
    }

    public static boolean clearGlass() { return CLEAR_GLASS.get(); }
    public static void setClearGlass(boolean clear) { CLEAR_GLASS.set(clear); }

    /** Stable stored IDs. The picker and Auto share one ordered list of drawable skies. */
    public static final class MillenniumSkies {
        public static final int AUTO = 7;
        public static final int DARK = 2;
        // Preserve saved indices, including 2 (off) and 7 (automatic).
        public static final int LAST = 11;
        public static final List<Integer> THEMES = List.of(0, 1, 3, 4, 5, 6, 8, 9, 10, LAST);

        private MillenniumSkies() {}

        public static int next(int mode) {
            if (mode == AUTO) return THEMES.get(0);
            int index = THEMES.indexOf(mode);
            if (index < 0) return AUTO;
            return index + 1 < THEMES.size() ? THEMES.get(index + 1) : DARK;
        }
    }

    public static int millenniumSky() { return SPEC.isLoaded() ? MILLENNIUM_SKY.get() : MillenniumSkies.AUTO; }
    public static int asteriaSky() { return SPEC.isLoaded() ? ASTERIA_SKY.get() : ASTERIA_DEFAULT_SKY; }
    public static void setAsteriaSky(int sky) {
        // UI labels, persisted values and shader slots all use the same one-based ID.
        if (!SPEC.isLoaded() || sky < 1 || sky > ASTERIA_SKIES || ASTERIA_SKY.get() == sky) return;
        ASTERIA_SKY.set(sky);
        SPEC.save();
    }
    public static boolean millenniumDense() { return SPEC.isLoaded() && MILLENNIUM_DENSE.get(); }
    public static boolean millenniumDetails() { return !SPEC.isLoaded() || MILLENNIUM_DETAILS.get(); }
    public static void setMillenniumDense(boolean dense) {
        if (!SPEC.isLoaded()) return;
        MILLENNIUM_DENSE.set(dense);
        SPEC.save();
    }
    public static void setMillenniumDetails(boolean show) {
        if (!SPEC.isLoaded()) return;
        MILLENNIUM_DETAILS.set(show);
        SPEC.save();
    }
    public static int nextMillenniumSky() {
        return MillenniumSkies.next(millenniumSky());
    }
    public static void cycleMillenniumSky() {
        if (!SPEC.isLoaded()) return;
        MILLENNIUM_SKY.set(nextMillenniumSky());
        SPEC.save();
    }

    /** 沿用既有設定鍵：true 為中性煙灰，false 為原深藍透明玻璃。 */
    public static boolean stellarGlass() { return STELLAR_GLASS.get(); }
    public static void setStellarGlass(boolean neutral) {
        STELLAR_GLASS.set(neutral);
        SPEC.save();
    }
}
