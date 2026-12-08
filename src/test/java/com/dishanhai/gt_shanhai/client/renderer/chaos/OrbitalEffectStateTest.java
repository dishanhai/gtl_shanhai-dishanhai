// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity.VisualState;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalEffectState.Layer.DATA;
import static com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalEffectState.Layer.CORE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrbitalEffectStateTest {
    @Test
    void computationLoadLeavesThePoweredCosmicClockAndCoreSteady() {
        var state = new OrbitalEffectState();
        state.update(receipt(0, true), 100, false);
        float idleCore = state.get(CORE);
        state.update(receipt(100, true), 180, false);
        assertTrue(state.load() > .99f);
        assertEquals(idleCore, state.get(CORE));
        assertEquals(9, state.seconds(false));
    }

    @Test
    void aPausedOrRebasedClockRetainsPresentationAndLoad() {
        var state = new OrbitalEffectState();
        state.update(receipt(20, true), 240.8, true);
        state.update(receipt(100, true), 240.8, true);
        state.update(receipt(100, true), 240.5, true);
        assertEquals(.20f, state.load(), 1e-7);
        assertEquals(240.8 / 20, state.seconds(false), 1e-10);
        state.update(receipt(100, true), 230.8, true);
        assertEquals(.20f, state.load(), 1e-7);
        assertEquals(240.8 / 20, state.seconds(false), 1e-10);
        state.update(receipt(100, true), 232.8, true);
        assertTrue(state.load() > .20f && state.load() < 1);
        assertEquals(242.8 / 20, state.seconds(false), 1e-10);
        assertEquals(0, state.seconds(true));
    }

    @Test
    void aReversedRequestSettlesAndStopsTransportStrength() {
        var state = new OrbitalEffectState();
        state.update(receipt(20, true), 470, false);
        state.update(receipt(100, true), 478, false);
        float inFlight = state.load();
        assertTrue(inFlight > .20f && inFlight < 1);
        state.update(receipt(0, false), 479, false);
        assertTrue(state.load() > 0 && state.load() < inFlight);
        state.update(receipt(0, false), 580, false);
        assertTrue(state.load() < 1e-5 && state.get(DATA) < 1e-5);
    }

    private static VisualState receipt(int load, boolean energized) {
        return new VisualState(BlockPos.ZERO, 439661L, energized ? "stable" : "shutdown",
                true, energized ? 8 : 0, load, 0, 0, 0, 0, -1, 0x3f, 0xff, 0xffffff, -1, 0xf, 0,
                7, 0, energized, energized, false, true, null);
    }
}
