package com.dishanhai.gt_shanhai.client.renderer.hostfx;

import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArStatus;
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuOperationState;
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuStatusDisplay;
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuHostGeometry;
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuMonitorWall;
import com.dishanhai.gt_shanhai.config.GuixuClientConfig.MonitorLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import static com.dishanhai.gt_shanhai.client.renderer.hostfx.HostFxGlassMonitor.Detail.*;
import static org.junit.jupiter.api.Assertions.*;

class GuixuIndustrialMonitorTest {
    @Test
    void distanceIsMeasuredFromTheClosestPointOnTheVisibleGlass() {
        float x = HostFxGlassArPanel.textPlaneX(0);
        assertEquals(3.0, HostFxGlassMonitor.distance(new float[]{x + 3, 12, 7}, 0), .001);
        assertEquals(5.0, HostFxGlassMonitor.distance(new float[]{x + 3, 12, HostFxGlassArPanel.WALL_Z1 + 4}, 0), .001);
    }

    @Test
    void rangeAndProjectedTextSizeHaveSeparateHysteresis() {
        assertEquals(FULL, HostFxGlassMonitor.detail(null, 7, 12, 48, true));
        assertEquals(FULL, HostFxGlassMonitor.detail(FULL, 8.5, 9, 48, true));
        assertEquals(SUMMARY, HostFxGlassMonitor.detail(SUMMARY, 8.5, 9, 48, true));
        assertEquals(STATUS, HostFxGlassMonitor.detail(SUMMARY, 17, 7, 48, true));
        assertEquals(STATUS, HostFxGlassMonitor.detail(FULL, 5, 2, 48, true));
        assertEquals(HIDDEN, HostFxGlassMonitor.detail(STATUS, 48.6, 2, 48, true));
        assertEquals(HIDDEN, HostFxGlassMonitor.detail(HIDDEN, 48.2, 2, 48, true));
        assertEquals(FULL, HostFxGlassMonitor.detail(HIDDEN, 47.4, 2, 48, false));
    }

    @Test
    void readingPausePreservesTheRemainingTimeAndIsLocalToOneObserver() {
        var reader = new HostFxGlassArTouch.Pages();
        var other = new HostFxGlassArTouch.Pages();
        long connectedAt = 13_215;
        reader.startAtOverview(connectedAt);
        other.startAtOverview(connectedAt);
        reader.cycleMillis(14_000, connectedAt, HostFxGlassMonitor.PAGE_COUNT);
        other.cycleMillis(14_000, connectedAt, HostFxGlassMonitor.PAGE_COUNT);
        reader.pause(true, connectedAt + 8_000);
        assertEquals(0, reader.page(connectedAt + 45_000, HostFxGlassMonitor.PAGE_COUNT));
        assertEquals(3, other.page(connectedAt + 45_000, HostFxGlassMonitor.PAGE_COUNT));
        reader.pause(false, connectedAt + 45_000);
        assertEquals(0, reader.page(connectedAt + 50_999, HostFxGlassMonitor.PAGE_COUNT));
        assertEquals(1, reader.page(connectedAt + 51_000, HostFxGlassMonitor.PAGE_COUNT));
        reader.step(-2, connectedAt + 51_000, HostFxGlassMonitor.PAGE_COUNT);
        assertEquals(4, reader.page(connectedAt + 90_000, HostFxGlassMonitor.PAGE_COUNT));
    }

    @Test
    void controlsOnlyExposeModulePagingOnTheProductionPage() {
        var button = HostFxGlassArTouch.button(1, 2);
        assertEquals(5, HostFxGlassArTouch.monitorButtonAt(button.u + .1F, button.v + .1F, true));
        assertEquals(-1, HostFxGlassArTouch.monitorButtonAt(button.u + .1F, button.v + .1F, false));
        assertEquals(HostFxGlassArTouch.OPEN_TERMINAL, HostFxGlassArTouch.monitorButtonAt(19.5F, 3.8F, true));
        assertEquals(HostFxGlassArTouch.OPEN_TERMINAL, HostFxGlassArTouch.monitorButtonAt(19.5F, 3.8F, false));
    }

    @Test
    void viewportHitUsesTheSameTransformFromBothSides() {
        for (var viewport : MonitorLayout.values()) {
            float y = HostFxGlassArPanel.viewportY(viewport) - 3.8F * viewport.heightScale;
            for (int face = 0; face < 2; face++) {
                int sign = face == 0 ? 1 : -1;
                float x = HostFxGlassArPanel.textPlaneX(face) + 2 * sign;
                float z = HostFxGlassArPanel.viewportZ(face, viewport) - 19.5F * viewport.widthScale * sign;
                var hit = HostFxGlassArTouch.raycast(x, y, z, -sign, 0, 0, 3, viewport);
                assertNotNull(hit, viewport.name());
                assertEquals(HostFxGlassArTouch.OPEN_TERMINAL, HostFxGlassArTouch.monitorButtonAt(hit.u(), hit.v(), true));
                assertNull(HostFxGlassArTouch.raycast(x, y, z, -sign, 0, 0, 1, viewport));
            }
        }
    }

    @Test
    void serverWallContainsOnlyTheActualStructureCellsOnAllFourFacings() {
        var host = new BlockPos(1_313, 190, 1_129);
        for (var facing : Direction.Plane.HORIZONTAL) {
            var center = GuixuHostGeometry.centerWorld(host, facing);
            var inside = new BlockPos(64, 21 - GuixuHostGeometry.RING_Y, 11);
            var outside = new BlockPos(64, 21 - GuixuHostGeometry.RING_Y, 12);
            assertTrue(GuixuMonitorWall.contains(host, facing, center.offset(GuixuHostGeometry.rotate(facing, inside))));
            assertFalse(GuixuMonitorWall.contains(host, facing, center.offset(GuixuHostGeometry.rotate(facing, outside))));
            assertFalse(GuixuMonitorWall.contains(host, facing, host));
        }
    }

    @Test
    void sharedStatusKeepsUnknownIdleAndVerifiedAlertsDistinct() {
        assertEquals("unknown", GuixuStatusDisplay.operationKey(true, GuixuArStatus.UNKNOWN));
        assertNull(GuixuStatusDisplay.alert(true, GuixuArStatus.UNKNOWN));
        var idle = GuixuArStatus.capture(GuixuOperationState.IDLE.ordinal(), 0, true, 0, null, 0, 0, 1, 2, 1);
        assertEquals("idle", GuixuStatusDisplay.operationKey(true, idle));
        assertEquals("disabled", GuixuStatusDisplay.operationKey(false, idle));
        assertEquals(4, GuixuStatusDisplay.installed(idle));
        assertNull(GuixuStatusDisplay.alert(true, idle));
        var blocked = GuixuArStatus.capture(GuixuOperationState.BLOCKED.ordinal(), 0, true, 0, null, 0, 0, 0, 0, 0);
        assertEquals(GuixuStatusDisplay.Alert.BLOCKED, GuixuStatusDisplay.alert(true, blocked));
        var locked = GuixuArStatus.capture(GuixuOperationState.IDLE.ordinal(), 0, false, 17, null, 0, 0, 0, 0, 0);
        assertEquals(GuixuStatusDisplay.Alert.LOCKED, GuixuStatusDisplay.alert(true, locked));
    }
}
