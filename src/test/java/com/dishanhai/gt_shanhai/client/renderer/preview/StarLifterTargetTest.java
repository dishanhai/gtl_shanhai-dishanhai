package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry.Surface;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterVisualState;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterMotion;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StarLifterTargetTest {
    @Test
    void workbenchKeepsThePhysicalViewportWhileBlurFollowsTheBackgroundBudget() {
        for (int budget : new int[]{480_000, 920_000, 1_440_000, 2_300_000}) {
            int scene = StarLifterTerminalPreview.sceneBudget(true, budget);
            assertEquals(1, StellarSceneGlass.pixelScale(2560, 1600, scene));
            assertEquals(1, StellarSceneGlass.pixelScale(3840, 2160, scene));
            assertEquals(.5, StellarSceneGlass.pixelScale(7680, 4320, scene));
            assertEquals(budget, StarLifterTerminalPreview.sceneBudget(false, budget));
        }
        var blur = StellarSceneGlass.blurSource(2560, 1600, 1_440_000);
        assertEquals(1517, blur.width());
        assertEquals(948, blur.height());
        var fallback = StellarSceneGlass.blurSource(1280, 800, 1_440_000);
        assertEquals(1280, fallback.width());
        assertEquals(800, fallback.height());
    }

    @Test
    void multisamplingStaysWithinTheOriginalSampleBudgetAndHardwareLimit() {
        assertEquals(0, StarLifterTerminalPreview.budgetedSamples(StarLifterMotion.STANDARD, 1_440_000, 4_096_000, 4));
        assertEquals(2, StarLifterTerminalPreview.budgetedSamples(StarLifterMotion.FULL, 2_300_000, 4_096_000, 4));
        assertEquals(4, StarLifterTerminalPreview.budgetedSamples(StarLifterMotion.FULL, 2_300_000, 2_073_600, 4));
        assertEquals(0, StarLifterTerminalPreview.budgetedSamples(StarLifterMotion.FULL, 2_300_000, 2_073_600, 1));
    }

    @Test
    void renderTargetKeepsNativeSizeUnderBudgetAndLimitsLargeDisplays() {
        assertEquals(1, StellarSceneGlass.pixelScale(640, 360, 480_000));
        for (int[] display : new int[][]{{3840, 2160}, {7680, 4320}, {2160, 3840}}) {
            double scale = StellarSceneGlass.pixelScale(display[0], display[1], 2_300_000);
            long width = (long) (display[0] * scale), height = (long) (display[1] * scale);
            assertTrue(width * height <= 2_300_000);
            assertEquals(display[0] / (double) display[1], width / (double) height, .003);
        }
    }

    @Test
    void frozenWorkbenchRetainsEveryVisualClockButReadsLiveState() {
        var still = new StarLifterTerminalPreview.View(0, 0, 1, 0, 0, 0, 10, -1, false, 1, 0,
                StarLifterMotion.MINIMAL, StarLifterVisualState.IDLE, 20, 30, 1, 1, 1, 0, 0, 0, 0, 0, 0);
        var state = new StarLifterVisualState(StarLifterVisualState.Mode.FAULT, 100, false);
        var live = new StarLifterTerminalPreview.View(0, 0, 1, 0, 0, 0, 110, -1, false, 1, 0,
                StarLifterMotion.MINIMAL, state, 120, 130, 1, 1, 1, 0, 0, 0, 0, 0, 0);
        var composed = live.workbench(0, 0, 1, 0, 0, 1, 1, 0, still, StarLifterMotion.MINIMAL);
        assertEquals(10, composed.ticks());
        assertEquals(20, composed.ringTicks());
        assertEquals(30, composed.gameTick());
        assertSame(state, composed.visual());
    }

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
