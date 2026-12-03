package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterVisualState;
import org.junit.jupiter.api.Test;

import static com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterVisualState.Mode.*;
import static org.junit.jupiter.api.Assertions.*;

class StarLifterAudioTest {
    @Test
    void playsOneCuePerOperatingTransition() {
        assertEquals("star_lifter.first_ignition", cue(IDLE, RUNNING));
        var used = new StarLifterVisualState(RUNNING, 5, false).update(IDLE, 7, false, 1024);
        assertEquals("star_lifter.ignition", StarLifterAudio.transition(
                used, new StarLifterVisualState(HIGH_LOAD, 10, true)).getLocation().getPath());
        assertEquals("star_lifter.overload_enter", cue(RUNNING, OVERLOAD));
        assertEquals("star_lifter.stabilized", cue(OVERLOAD, RUNNING));
        assertNull(cue(OVERLOAD, OVERLOAD));
        assertEquals("star_lifter.shutdown", cue(HIGH_LOAD, IDLE));
        assertEquals("star_lifter.fault", cue(RUNNING, FAULT));
        assertEquals("star_lifter.fault", cue(IDLE, FAULT));
        assertNull(cue(RUNNING, HIGH_LOAD));
        assertNull(cue(HIGH_LOAD, RUNNING));
        assertNull(cue(FAULT, FAULT));
        assertNull(cue(FAULT, IDLE));
    }

    @Test
    void playsShutdownWhenThePlayerDisablesAnOperatingController() {
        assertEquals("star_lifter.shutdown", cue(HIGH_LOAD, DORMANT));
        assertNull(cue(IDLE, DORMANT));
    }

    @Test
    void aDepletedStarStillHasAnAmbientBedAndGrowsLouderWithReserve() {
        float depleted = StarLifterAudio.stellarVolume(0);
        float half = StarLifterAudio.stellarVolume(.5f);
        float full = StarLifterAudio.stellarVolume(1);
        assertTrue(depleted > 0 && depleted < half && half < full);
        assertTrue(full < .5f);
    }

    private static String cue(StarLifterVisualState.Mode before, StarLifterVisualState.Mode after) {
        var sound = StarLifterAudio.transition(new StarLifterVisualState(before, 5, false),
                new StarLifterVisualState(after, 10, true));
        return sound == null ? null : sound.getLocation().getPath();
    }
}
