package com.dishanhai.gt_shanhai.client.config;

import com.dishanhai.gt_shanhai.client.jei.series.SeriesKeys;
import com.dishanhai.gt_shanhai.config.JeiSeriesConfig;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import me.shedaniel.clothconfig2.api.Modifier;
import me.shedaniel.clothconfig2.api.ModifierKeyCode;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.settings.KeyModifier;

import java.util.Locale;
import java.util.Optional;

final class JeiSeriesOptions {
    private static final String TEXT = "gt_shanhai.jei.series.";
    private JeiSeriesOptions() {}

    static void add(ConfigBuilder builder, ConfigEntryBuilder entries) {
        var category = builder.getOrCreateCategory(Component.translatable(TEXT + "settings"));
        for (var option : JeiSeriesConfig.Option.values()) {
            category.addEntry(entries.startBooleanToggle(Component.translatable(TEXT + "option." + option.id()), option.enabled())
                    .setDefaultValue(option.defaultValue).setSaveConsumer(value -> {
                        option.set(value);
                        JeiSeriesConfig.save();
                    }).build());
        }
        category.addEntry(entries.startEnumSelector(Component.translatable(TEXT + "layout"), JeiSeriesConfig.Layout.class,
                        JeiSeriesConfig.LAYOUT.get())
                .setDefaultValue(JeiSeriesConfig.Layout.AUTO)
                .setEnumNameProvider(mode -> Component.translatable(TEXT + "layout." + mode.name().toLowerCase(Locale.ROOT)))
                .setSaveConsumer(mode -> { JeiSeriesConfig.LAYOUT.set(mode); JeiSeriesConfig.save(); }).build());
        category.addEntry(entries.startIntSlider(Component.translatable(TEXT + "animation_speed"),
                        (int) (JeiSeriesConfig.ANIMATION_SPEED.get() * 100), 25, 300)
                .setDefaultValue(100).setSaveConsumer(value -> {
                    JeiSeriesConfig.ANIMATION_SPEED.set(value / 100.0);
                    JeiSeriesConfig.save();
                }).build());
        category.addEntry(entries.startIntSlider(Component.translatable(TEXT + "sound_volume"),
                        (int) (JeiSeriesConfig.SOUND_VOLUME.get() * 100), 0, 100)
                .setDefaultValue(30).setSaveConsumer(value -> {
                    JeiSeriesConfig.SOUND_VOLUME.set(value / 100.0);
                    JeiSeriesConfig.save();
                }).build());
        category.addEntry(entries.startIntSlider(Component.translatable(TEXT + "hover_delay"),
                        JeiSeriesConfig.HOVER_DELAY.get(), 150, 2500)
                .setDefaultValue(450).setSaveConsumer(value -> {
                    JeiSeriesConfig.HOVER_DELAY.set(value);
                    JeiSeriesConfig.save();
                }).build());
        var bindings = entries.startSubCategory(Component.translatable(TEXT + "key_settings"));
        for (var operation : SeriesKeys.values()) {
            var key = operation.mapping;
            var current = key.getKeyModifier();
            var modifier = Modifier.of(current == KeyModifier.CONTROL, current == KeyModifier.ALT, current == KeyModifier.SHIFT);
            bindings.add(entries.startModifierKeyCodeField(Component.translatable(key.getName()),
                            ModifierKeyCode.of(key.getKey(), modifier))
                    .setAllowModifiers(true).setAllowMouse(true).setModifierDefaultValue(ModifierKeyCode::unknown)
                    .setModifierErrorSupplier(binding -> {
                        var m = binding.getModifier();
                        int modifiers = (m.hasAlt() ? 1 : 0) + (m.hasControl() ? 1 : 0) + (m.hasShift() ? 1 : 0);
                        if (modifiers > 1) return Optional.of(Component.translatable(TEXT + "one_modifier"));
                        return operation.hardConflicts(binding.getKeyCode(), forge(m)).stream().findFirst();
                    })
                    .setModifierTooltipSupplier(binding -> {
                        var conflicts = operation.conflicts(binding.getKeyCode(), forge(binding.getModifier()));
                        return conflicts.isEmpty() ? Optional.empty() : Optional.of(conflicts.toArray(Component[]::new));
                    })
                    .setModifierSaveConsumer(binding -> operation.set(binding.getKeyCode(), forge(binding.getModifier())))
                    .build());
        }
        category.addEntry(bindings.build());
    }

    private static KeyModifier forge(Modifier modifier) {
        if (modifier.hasAlt()) return KeyModifier.ALT;
        if (modifier.hasControl()) return KeyModifier.CONTROL;
        if (modifier.hasShift()) return KeyModifier.SHIFT;
        return KeyModifier.NONE;
    }
}
