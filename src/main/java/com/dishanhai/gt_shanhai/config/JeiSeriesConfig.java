package com.dishanhai.gt_shanhai.config;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

public final class JeiSeriesConfig {
    public enum Layout { AUTO, DRAWER, INLINE }

    public enum Option {
        ENABLED(true), DEFAULT_COLLAPSED(true), SHOW_SERIES_COUNT(true), SHOW_SEARCH_MATCH_COUNT(true),
        SHOW_SERIES_TOOLTIP(true), ENABLE_SERIES_THEMES(true), ENABLE_CATEGORY_BAR(true),
        ENABLE_LOCAL_SEARCH(true), EXACT_MATCH_UNWRAP(true), CUSTOM_SORT(true),
        ENABLE_ANIMATIONS(true), REDUCED_MOTION(false), ENABLE_SOUNDS(false),
        ALLOW_MULTIPLE_EXPANDED(false), REMEMBER_EXPANDED_STATE(false), REMEMBER_CATEGORY(true),
        REMEMBER_SCROLL_POSITION(true), ENABLE_HOVER_AUTO_EXPAND(false), ENABLE_MODIFIER_CLICK_PIN(false),
        CLOSE_ON_OVERLAY_HIDE(true), CLOSE_ON_SCREEN_CHANGE(true);

        public final boolean defaultValue;
        private ForgeConfigSpec.BooleanValue value;

        Option(boolean defaultValue) { this.defaultValue = defaultValue; }

        public String id() { return name().toLowerCase(Locale.ROOT); }
        public boolean enabled() { return SPEC.isLoaded() ? value.get() : defaultValue; }
        public void set(boolean enabled) { if (SPEC.isLoaded()) value.set(enabled); }
    }

    public enum Override {
        DISABLED, UNTHEMED, OPEN, COLLAPSED;

        private ForgeConfigSpec.ConfigValue<List<? extends String>> value;

        public boolean contains(String id) { return SPEC.isLoaded() && value.get().contains(id); }

        public void set(String id, boolean set) {
            if (!SPEC.isLoaded()) return;
            var ids = new LinkedHashSet<String>(value.get());
            if (set) ids.add(id); else ids.remove(id);
            value.set(List.copyOf(ids));
        }
    }

    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.EnumValue<Layout> LAYOUT;
    public static final ForgeConfigSpec.DoubleValue ANIMATION_SPEED;
    public static final ForgeConfigSpec.DoubleValue SOUND_VOLUME;
    public static final ForgeConfigSpec.IntValue HOVER_DELAY;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> EXPANDED;

    static {
        var builder = new ForgeConfigSpec.Builder();
        builder.push("series");
        for (var option : Option.values()) option.value = builder.define(option.id(), option.defaultValue);
        LAYOUT = builder.defineEnum("layout_mode", Layout.AUTO);
        ANIMATION_SPEED = builder.defineInRange("animation_speed", 1.0, 0.25, 3.0);
        SOUND_VOLUME = builder.defineInRange("sound_volume", 0.3, 0.0, 1.0);
        HOVER_DELAY = builder.defineInRange("hover_expand_delay_ms", 450, 150, 2500);
        builder.push("state");
        EXPANDED = builder.defineListAllowEmpty(List.of("expanded"), List.of(), JeiSeriesConfig::validId);
        builder.pop();
        builder.push("overrides");
        for (var override : Override.values()) {
            override.value = builder.defineListAllowEmpty(List.of(override.name().toLowerCase(Locale.ROOT)),
                    List.of(), JeiSeriesConfig::validId);
        }
        builder.pop();
        builder.pop();
        SPEC = builder.build();
    }

    private JeiSeriesConfig() {}

    private static boolean validId(Object value) {
        return value instanceof String id && id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+");
    }

    public static boolean defaultOpen(String id) {
        return Override.OPEN.contains(id) ||
                (!Override.COLLAPSED.contains(id) && !Option.DEFAULT_COLLAPSED.enabled());
    }

    public static void reset(String id) {
        for (var override : Override.values()) override.set(id, false);
        save();
    }

    public static void save() {
        if (SPEC.isLoaded()) SPEC.save();
    }
}
