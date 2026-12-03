package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry.Surface;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterVisualState;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterMotion;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StarLifterTargetTest {
    @Test
    void starOnlyFramePicksThePhotosphereWithoutReturningARing() {
        var view = new StarLifterTerminalPreview.View(0, 0, 1, 0, 0, 0, 0, -1, false, 1, 0,
                StarLifterMotion.MINIMAL, StarLifterVisualState.IDLE, 0, 0, 1, 1, 1, 0, 0, 0, 0, 0, 0);
        var forward = new Vector3f(0, 0, -1);
        var target = StarLifterRingPicking.target(new Vector3f(0, 0, 3), forward, view, .5f);
        assertNotNull(target);
        assertEquals(-1, target.ring());
        assertEquals(Surface.STELLAR, target.surface());
        assertEquals(2.5f, target.distance(), 1e-6f);
        assertNull(StarLifterRingPicking.target(new Vector3f(.6f, 0, 3), forward, view, .5f));
        assertNull(StarLifterRingPicking.hit(new Vector3f(0, 0, 3), forward, view, .5f));
    }
}
