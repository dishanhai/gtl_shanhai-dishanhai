package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

/** Short, original calculation-terminal cues, under the existing engineering volume preference. */
enum SpatialAudio {
    LINK("handshake",.46f), SAMPLE("sample",.32f), FAULT("fault",.45f);
    private final SoundEvent sound;
    private final float level;
    private long last=-1000;
    SpatialAudio(String id,float level){
        this.sound=SoundEvent.createVariableRangeEvent(new ResourceLocation("gt_shanhai","chaos_terminal."+id));
        this.level=level;
    }
    void play(){long now=Util.getMillis();float gain=ShanhaiUiClientConfig.engineeringVolume();
        if(gain<=0||now-last<150)return;
        last=now;Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound,1f,level*gain));
    }
}
