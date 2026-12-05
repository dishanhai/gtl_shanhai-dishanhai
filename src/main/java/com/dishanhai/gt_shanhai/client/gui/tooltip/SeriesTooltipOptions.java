// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui.tooltip;

import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.sh_better_ui.client.gui.scaled.ThemeEffects;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.network.chat.Component;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.Locale;

public final class SeriesTooltipOptions {
    private static final String TEXT = "gt_shanhai.tooltip.series.config.";
    public enum Quality { OFF, STATIC, LIGHT, FULL, THREE_DIMENSIONAL, ADAPTIVE }

    private final ForgeConfigSpec.EnumValue<Quality> quality;
    private final ForgeConfigSpec.IntValue width;
    private final ForgeConfigSpec.DoubleValue intensity, opacity;
    private final ForgeConfigSpec.BooleanValue proxy, entrance, reduced, frame, compactJade, animateJei,
            defaultDetails, compactCompatibility;

    public SeriesTooltipOptions(ForgeConfigSpec.Builder builder) {
        builder.push("series");
        quality = builder.defineEnum("quality", Quality.LIGHT);
        width = builder.defineInRange("maximumWidth", 290, 100, 440);
        intensity = builder.defineInRange("backgroundIntensity", 0.55, 0, 1);
        opacity = builder.defineInRange("backgroundOpacity", 0.95, 0.65, 1);
        proxy = builder.define("deviceProxy", true);
        entrance = builder.define("entranceAnimation", true);
        reduced = builder.define("reducedMotion", false);
        frame = builder.define("borderEffects", true);
        compactJade = builder.define("compactJade", true);
        animateJei = builder.define("animateJei", true);
        defaultDetails = builder.define("defaultDetails", false);
        compactCompatibility = builder.define("compactCompatibility", true);
        builder.pop();
    }

    public record Settings(Quality quality, int width, float intensity, float opacity, boolean proxy,
                           boolean entrance, boolean reduced, boolean frame, boolean compactJade, boolean animateJei,
                           boolean defaultDetails, boolean compactCompatibility) {
        public boolean themed() { return quality != Quality.OFF; }
        public boolean animated(boolean jei) {
            return quality.ordinal() >= Quality.LIGHT.ordinal() && !reduced && (!jei || animateJei);
        }
    }

    public Settings settings() {
        var paint = ThemeEffects.settings();
        var preferences = UiPreferences.fromSettings(paint);
        boolean motion = !preferences.reducedMotion() && ShanhaiUiClientConfig.tooltipAnimation();
        if (!ShanhaiUiClientConfig.SPEC.isLoaded()) {
            return new Settings(Quality.LIGHT, 290, .55f, .95f, true, true, !motion, true, true, true, false, true);
        }
        Quality requested = quality.get();
        Quality effective = requested != Quality.OFF && paint.dynamicTheme().lowPerformance() ? Quality.STATIC : requested;
        return new Settings(effective, width.get(), intensity.get().floatValue(), opacity.get().floatValue(),
                proxy.get(), entrance.get(), !motion || reduced.get(), frame.get(), compactJade.get(), animateJei.get(),
                defaultDetails.get(), compactCompatibility.get());
    }

    public void addOptions(ConfigBuilder builder, ConfigEntryBuilder entries) {
        var category = builder.getOrCreateCategory(Component.translatable(TEXT + "category"));
        category.addEntry(entries.startEnumSelector(Component.translatable(TEXT + "quality"), Quality.class, quality.get())
                .setDefaultValue(quality.getDefault())
                .setEnumNameProvider(value -> Component.translatable(TEXT + "quality." + value.name().toLowerCase(Locale.ROOT)))
                .setSaveConsumer(value -> { quality.set(value); ShanhaiUiClientConfig.SPEC.save(); }).build());
        category.addEntry(entries.startIntSlider(Component.translatable(TEXT + "maximumWidth"), width.get(), 100, 440)
                .setDefaultValue(width.getDefault())
                .setSaveConsumer(value -> { width.set(value); ShanhaiUiClientConfig.SPEC.save(); }).build());
        percent(category, entries, "backgroundIntensity", intensity, 0);
        percent(category, entries, "backgroundOpacity", opacity, 65);
        toggle(category, entries, "deviceProxy", proxy);
        toggle(category, entries, "entranceAnimation", entrance);
        toggle(category, entries, "reducedMotion", reduced);
        toggle(category, entries, "borderEffects", frame);
        toggle(category, entries, "compactJade", compactJade);
        toggle(category, entries, "animateJei", animateJei);
        toggle(category, entries, "defaultDetails", defaultDetails);
        toggle(category, entries, "compactCompatibility", compactCompatibility);
    }

    private static void percent(ConfigCategory category, ConfigEntryBuilder entries, String key,
                                ForgeConfigSpec.DoubleValue value, int minimum) {
        category.addEntry(entries.startIntSlider(Component.translatable(TEXT + key), percentage(value.get()), minimum, 100)
                .setDefaultValue(percentage(value.getDefault()))
                .setSaveConsumer(amount -> { value.set(amount / 100.0); ShanhaiUiClientConfig.SPEC.save(); }).build());
    }

    private static int percentage(double value) { return (int) Math.round(value * 100); }

    private static void toggle(ConfigCategory category, ConfigEntryBuilder entries, String key, ForgeConfigSpec.BooleanValue value) {
        category.addEntry(entries.startBooleanToggle(Component.translatable(TEXT + key), value.get())
                .setDefaultValue(value.getDefault())
                .setSaveConsumer(enabled -> { value.set(enabled); ShanhaiUiClientConfig.SPEC.save(); }).build());
    }
}
