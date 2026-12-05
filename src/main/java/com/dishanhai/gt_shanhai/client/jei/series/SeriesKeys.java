package com.dishanhai.gt_shanhai.client.jei.series;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public enum SeriesKeys {
    ToggleHovered("hover"), CloseCurrent("drawer"), CloseAll("drawer"), Pin("hover_or_drawer"),
    ToggleMode("overlay"), PreviousSeries("focused"), NextSeries("focused"),
    PreviousCategory("focused"), NextCategory("focused"), FocusSearch("drawer");

    public final String context;
    public final KeyMapping mapping;
    public static final String CATEGORY = "key.categories.gtsh.jei_series";
    private static final SeriesKeys[] ALL = values();

    SeriesKeys(String context) {
        this.context = context;
        mapping = new KeyMapping("key.gtsh.jei_series." + name().toLowerCase(Locale.ROOT),
                KeyConflictContext.GUI, KeyModifier.NONE, InputConstants.UNKNOWN, "key.categories.gtsh.jei_series");
    }

    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent event) {
        for (var operation : ALL) event.register(operation.mapping);
    }

    public Component label() {
        return mapping.isUnbound() ? Component.translatable(SeriesRegistry.TEXT + "unbound")
                : mapping.getTranslatedKeyMessage();
    }

    public static SeriesKeys matchKey(int key, int scan) { return match(InputConstants.getKey(key, scan)); }
    public static SeriesKeys matchMouse(int button) { return match(InputConstants.Type.MOUSE.getOrCreate(button)); }

    private static SeriesKeys match(InputConstants.Key key) {
        if (InputConstants.UNKNOWN.equals(key)) return null;
        for (var operation : ALL) if (operation.mapping.isActiveAndMatches(key)) return operation;
        return null;
    }

    public void set(InputConstants.Key key, KeyModifier modifier) {
        mapping.setKeyModifierAndCode(modifier, key);
        KeyMapping.resetMapping();
        Minecraft.getInstance().options.save();
    }

    public List<Component> conflicts(InputConstants.Key key, KeyModifier modifier) {
        return conflicts(key, modifier, false);
    }

    public List<Component> hardConflicts(InputConstants.Key key, KeyModifier modifier) {
        return conflicts(key, modifier, true);
    }

    private List<Component> conflicts(InputConstants.Key key, KeyModifier modifier, boolean hardOnly) {
        var result = new ArrayList<Component>();
        if (InputConstants.UNKNOWN.equals(key)) return result;
        for (var other : Minecraft.getInstance().options.keyMappings) {
            if (other == mapping || !other.getKey().equals(key) || other.getKeyModifier() != modifier) continue;
            var own = operationFor(other);
            boolean hard = own != null || other.getKeyConflictContext() != KeyConflictContext.IN_GAME;
            if (hardOnly && !hard) continue;
            Component otherContext = own == null ? Component.translatable(other.getCategory())
                    : Component.translatable(SeriesRegistry.TEXT + "context." + own.context);
            result.add(Component.translatable(SeriesRegistry.TEXT + (hard ? "hard_conflict" : "soft_conflict"),
                    Component.translatable(other.getName()), otherContext));
        }
        return result;
    }

    private static SeriesKeys operationFor(KeyMapping mapping) {
        for (var operation : ALL) if (operation.mapping == mapping) return operation;
        return null;
    }
}
