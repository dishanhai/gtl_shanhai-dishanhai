package com.dishanhai.gt_shanhai.common.machine.starlifter;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StellarResearchTerminalTest {
    @Test
    void engineeringPlateFitsItsOwnViewportAtEachGuiSize() {
        var sizes = List.of(new int[]{320, 180}, new int[]{225, 155}, new int[]{480, 270}, new int[]{640, 360},
                new int[]{960, 540}, new int[]{1920, 1080}, new int[]{1280, 360}, new int[]{260, 360});
        var camera = new StellarResearchCamera();
        camera.restore(new StellarResearchCamera.Pose(0, 0, 1));
        for (var size : sizes) {
            for (var fullscreen : List.of(false, true)) {
                var layout = new StellarEngineeringWorkspaceLayout(size[0], size[1], true, true, .39, fullscreen);
                var viewport = layout.getCenter();
                var view = new StellarSchematicView(viewport);
                var plate = view.plate(camera);
                assertTrue(plate.getLeft() > viewport.getLeft());
                assertTrue(plate.getRight() < viewport.getRight());
                assertTrue(plate.getTop() > viewport.getTop());
                assertTrue(plate.getBottom() < viewport.getBottom());
                assertEquals(viewport.getBottom(), layout.getFooter().getTop());
                assertEquals(55, camera.worldX(view.getCameraSpace(), view.localX(view.x(camera, 55))), 1e-9);
                assertEquals(-25, camera.worldY(view.getCameraSpace(), view.localY(view.y(camera, -25))), 1e-9);
            }
        }
    }

    @Test
    void diagramCameraRetainsNormalizedPositionAcrossDockingAndMagnifiesAtPointer() {
        var camera = new StellarResearchCamera();
        camera.restore(new StellarResearchCamera.Pose(23, -18, 1.25));
        var dock = new StellarSchematicView(new ResearchArea(52, 44, 388, 266));
        var fullscreen = new StellarSchematicView(new ResearchArea(4, 34, 800, 420));
        assertEquals(23, camera.worldX(fullscreen.getCameraSpace(), fullscreen.localX(402)), 1e-9);
        var x = dock.localX(256);
        var y = dock.localY(96);
        var previousX = camera.worldX(dock.getCameraSpace(), x);
        var previousY = camera.worldY(dock.getCameraSpace(), y);
        camera.zoom(dock.getCameraSpace(), x, y, 2, true, .30);
        assertEquals(previousX, camera.worldX(dock.getCameraSpace(), x), 1e-9);
        assertEquals(previousY, camera.worldY(dock.getCameraSpace(), y), 1e-9);
    }

    @Test
    void simulationSeekPauseStepAndSuspendPreserveTheLocalTimeline() {
        var playback = new StellarSchematicPlayback();
        playback.replay(5);
        playback.sample(1000, 5);
        playback.sample(1180, 5);
        assertEquals(.18, playback.getTime(), 1e-9);
        playback.toggle(5);
        playback.sample(1300, 5);
        playback.sample(1450, 5);
        assertEquals(.18, playback.getTime(), 1e-9);
        playback.step(5);
        assertEquals(1.25, playback.getTime(), 1e-9);
        playback.seek(4.9, 5);
        playback.toggle(5);
        playback.setLooping(true);
        playback.sample(2000, 5);
        assertFalse(playback.sample(2200, 5));
        assertEquals(.1, playback.getTime(), 1e-9);
        playback.suspend();
        assertFalse(playback.sample(4000, 5));
        assertEquals(.1, playback.getTime(), 1e-9);
        playback.seek(4.9, 5);
        playback.setLooping(false);
        playback.sample(5000, 5);
        assertTrue(playback.sample(5200, 5));
        assertFalse(playback.getPlaying());
        assertEquals(5, playback.getTime());
    }

    @Test
    void progressAndDifferencesRetainIntegerPrecisionAtTheParallelLimit() {
        var maximum = BigInteger.valueOf(Long.MAX_VALUE);
        var numbers = StellarResearchTerminalNumbers.INSTANCE;
        assertEquals("9,223,372,036,854,775,807", numbers.display(maximum, StellarResearchTerminalNumbers.Notation.EXACT));
        assertEquals("9.223e18", numbers.display(maximum, StellarResearchTerminalNumbers.Notation.SCIENTIFIC));
        assertEquals("-42.123e6", numbers.display(new BigInteger("-42123456"), StellarResearchTerminalNumbers.Notation.ENGINEERING));
        assertEquals(maximum.subtract(BigInteger.ONE),
                StellarResearchTerminalNumbers.INSTANCE.interpolate(BigInteger.ZERO, maximum, Long.MAX_VALUE - 1, Long.MAX_VALUE));
        assertEquals(999, StellarResearchTerminalNumbers.INSTANCE.permille(maximum.subtract(BigInteger.ONE), maximum));
        assertEquals(1000, StellarResearchTerminalNumbers.INSTANCE.permille(maximum, maximum));
        assertEquals(BigInteger.ONE, StellarResearchTerminalNumbers.INSTANCE.deficit(maximum.subtract(BigInteger.ONE), maximum));
        assertEquals(BigInteger.ZERO, StellarResearchTerminalNumbers.INSTANCE.deficit(maximum, BigInteger.ZERO));
        assertEquals(new BigDecimal("2.00"), StellarResearchTerminalNumbers.INSTANCE.ratio(BigDecimal.ONE, BigDecimal.valueOf(2)));
    }

    @Test
    void inspectorRetainsReadingRoomWhenTheWindowGrows() {
        int previousTop = 6;
        int previousHeight = 0;
        for (int screenHeight = 122; screenHeight <= 320; screenHeight++) {
            int top = StellarResearchTerminalLayout.inspectorTop(screenHeight, 64);
            int paneHeight = screenHeight - 29 - top;
            var panel = new StellarResearchTerminalLayout(6, top, 214, paneHeight, false);
            int bodyHeight = panel.getBodyBottom() - panel.getBodyTop();
            assertTrue(top - previousTop <= 1);
            assertTrue(paneHeight >= previousHeight);
            assertTrue(bodyHeight >= Math.min(64, paneHeight - 85));
            assertTrue(panel.getBodyBottom() < panel.getAccountingY());
            previousTop = top;
            previousHeight = paneHeight;
        }
    }

    @Test
    void narrowLayoutLeavesScrollableContentAndKeepsExecutionInsideThePane() {
        var compact = new StellarResearchTerminalLayout(6, 68, 142, 114, false);
        assertTrue(compact.getBodyBottom() > compact.getBodyTop());
        assertTrue(compact.getPrimaryY() + 14 <= 68 + 114);
        assertFalse(compact.getExpandedActions());
        var large = new StellarResearchTerminalLayout(6, 6, 480, 280, true);
        assertTrue(large.getExpandedActions());
        assertTrue(large.getBodyBottom() > large.getBodyTop());
        assertEquals(480 - 12, large.getWidth());
        for (var size : List.of(new int[]{112, 86}, new int[]{158, 125}, new int[]{182, 189}, new int[]{480, 280})) {
            var pane = new StellarResearchTerminalLayout(6, 6, size[0], size[1], false);
            assertTrue(pane.getBodyTop() < pane.getBodyBottom(), "visible body");
            assertTrue(pane.getBodyBottom() <= pane.getAccountingY(), "scrollable content must stop before execution");
            assertTrue(pane.getPrimaryY() + 14 <= 6 + size[1], "actions stay inside the panel");
        }
    }

    @Test
    void operationalStatesKeepDisabledControlsOutOfActivation() {
        var states = StellarResearchControls.State.class;
        assertFalse(StellarResearchControls.State.PROCESSING.getActionable());
        assertFalse(StellarResearchControls.State.DISABLED.getActionable());
        assertTrue(StellarResearchControls.State.FAILED.getActionable());
        assertFalse(StellarResearchControls.State.COMPLETED.getActionable());
        assertEquals(10, states.getEnumConstants().length);
    }

    @Test
    void actualAndTheoreticalCapacityUseOneScaleAndKeepServerPrecision() {
        var forecast = new CompoundTag();
        forecast.put("before", snapshot(Long.MAX_VALUE - 1, Long.MAX_VALUE / 2));
        forecast.put("after", snapshot(Long.MAX_VALUE, Long.MAX_VALUE / 2));
        var metrics = StellarResearchComparison.INSTANCE.prediction(forecast).getMetrics();
        var theoretical = metrics.stream().filter(metric -> metric.getKey().equals("theoretical")).findFirst().orElseThrow();
        var effective = metrics.stream().filter(metric -> metric.getKey().equals("actual")).findFirst().orElseThrow();
        assertEquals("9,223,372,036,854,775,806", theoretical.getBefore().getString());
        assertEquals("9,223,372,036,854,775,807", theoretical.getAfter().getString());
        assertTrue(theoretical.getChanged());
        assertEquals(1.0f, theoretical.getAfterBar());
        assertFalse(effective.getChanged());
        assertEquals(.5f, effective.getAfterBar(), .00001f);
    }

    private static CompoundTag snapshot(long theoretical, long actual) {
        var tag = new CompoundTag();
        tag.putLong("theoretical", theoretical);
        tag.putLong("actual", actual);
        tag.putLong("duration", 20);
        for (var key : List.of("energyPerJob", "items", "fluids", "research", "extracted", "transfer", "researchCredit")) {
            tag.putString(key, "0");
        }
        tag.putString("limit", "input");
        return tag;
    }
}
