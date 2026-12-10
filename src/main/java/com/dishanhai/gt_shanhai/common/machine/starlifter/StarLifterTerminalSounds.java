package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.Util;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

/** Client-only terminal feedback. The sounds are local and are never broadcast in the world. */
public enum StarLifterTerminalSounds {
    NAVIGATE("navigate", .48f), OPEN("open", .45f), CLOSE("close", .45f),
    ADJUST("adjust", .43f), FOCUS("focus", .46f),
    ENABLE("enable", .48f), DISABLE("disable", .48f),
    SUBMIT("submit", .45f), SUCCESS("success", .60f), REJECT("reject", .55f),
    BOOT("boot", .54f),
    TREE_ENTER("research.enter", .60f), TREE_EXIT("research.exit", .48f),
    TREE_FOCUS("research.focus", .34f), TREE_SELECT("research.select", .49f),
    TREE_LOCKED("research.locked", .49f), TREE_BACK("research.back", .43f),
    TREE_ZOOM("research.zoom", .36f), TREE_CENTER("research.center", .46f),
    TREE_ROUTE("research.route", .49f), TREE_GATE("research.gate", .52f),
    TREE_SUBMIT("research.submit", .48f), TREE_COMPUTE("research.compute", .46f),
    TREE_CANCEL("research.cancel", .43f), TREE_UNLOCK("research.unlock", .65f),
    TREE_BREAKTHROUGH("research.breakthrough", .65f),
    TREE_UPGRADE("research.upgrade", .60f), TREE_LEGACY("research.legacy", .59f);

    private final SoundEvent sound;
    private final float volume;
    private long playedAt = -1000;

    StarLifterTerminalSounds(String name, float volume) {
        sound = SoundEvent.createVariableRangeEvent(new ResourceLocation(GTDishanhaiMod.MOD_ID, "star_lifter.ui." + name));
        this.volume = volume;
    }

    static StarLifterTerminalSounds toggle(boolean enabled) {
        return enabled ? ENABLE : DISABLE;
    }

    public void play() {
        float gain = ShanhaiUiClientConfig.engineeringVolume();
        long time = Util.getMillis();
        if (gain > 0 && time - playedAt >= 90) {
            playedAt = time;
            Minecraft.getInstance().getSoundManager().play(instance());
        }
    }

    SimpleSoundInstance instance() {
        return SimpleSoundInstance.forUI(sound, 1f, volume * ShanhaiUiClientConfig.engineeringVolume());
    }

    void research(float pitch) {
        startResearch(pitch);
    }

    @org.jetbrains.annotations.Nullable
    SimpleSoundInstance startResearch(float pitch) {
        float gain = ShanhaiUiClientConfig.researchVolume();
        if (gain <= 0) return null;
        var instance = SimpleSoundInstance.forUI(sound, pitch, volume * gain);
        Minecraft.getInstance().getSoundManager().play(instance);
        return instance;
    }
}
