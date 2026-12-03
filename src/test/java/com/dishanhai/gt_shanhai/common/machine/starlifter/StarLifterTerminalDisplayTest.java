package com.dishanhai.gt_shanhai.common.machine.starlifter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StarLifterTerminalDisplayTest {
    @Test
    void usesIndependentScreenRegionsAcrossCommonAspectRatios() {
        for (int[] size : new int[][] {{960, 540}, {720, 450}, {440, 330}, {1260, 540}, {1720, 480}, {320, 180}}) {
            var layout = StellarWorkbenchLayout.Companion.measure(size[0], size[1], false, true, 0);
            assertTrue(layout.getHeader().getX() > 0);
            assertTrue(layout.getHeader().getRight() < size[0]);
            assertTrue(layout.getNavigation().getBottom() <= layout.getWorkspace().getBottom());
            assertTrue(layout.getDock().getWidth() < layout.getHeader().getWidth() || size[0] < 440);
            assertEquals(size[0] / 2, layout.getDock().getX() + layout.getDock().getWidth() / 2, 1);
            assertTrue(layout.getNavigation().getRight() < layout.getWorkspace().getX());
            assertTrue(layout.getWorkspace().getWidth() > 0);
            assertTrue(layout.getWorkspace().getBottom() < layout.getDock().getY());
            assertTrue(layout.getDock().getBottom() <= size[1]);
            var inspector = layout.getInspector();
            assertNotNull(inspector);
            if (layout.getInspectorDrawer()) assertEquals(layout.getWorkspace().getRight(), inspector.getRight());
            else assertTrue(layout.getWorkspace().getRight() < inspector.getX());
        }
    }

    @Test
    void compactWidthKeepsModelSpaceWhenInspectorIsClosed() {
        var drawer = StellarWorkbenchLayout.Companion.measure(360, 240, false, true, 0);
        var closed = StellarWorkbenchLayout.Companion.measure(360, 240, false, false, 0);
        assertTrue(drawer.getInspectorDrawer());
        assertFalse(drawer.getLabels());
        assertEquals(drawer.getWorkspace(), closed.getWorkspace());
        assertNull(closed.getInspector());
    }

    @Test
    void expandedInventoryClaimsOnlyVerticalSpaceAboveDock() {
        var closed = StellarWorkbenchLayout.Companion.measure(720, 450, false, true, 0);
        var expanded = StellarWorkbenchLayout.Companion.measure(720, 450, false, true, 103);
        assertEquals(closed.getDock(), expanded.getDock());
        assertEquals(closed.getWorkspace().getWidth(), expanded.getWorkspace().getWidth());
        assertEquals(103, expanded.getInventory().getHeight());
        assertTrue(expanded.getWorkspace().getBottom() < expanded.getInventory().getY());
        assertTrue(expanded.getInventory().getBottom() < expanded.getDock().getY());
    }

    @Test
    void highGuiScaleKeepsCoordinatesWholeAndLimitsTheInventoryExtent() {
        var layout = StellarWorkbenchLayout.Companion.measure(320, 145, true, false, 200);
        assertFalse(layout.getLabels());
        assertTrue(layout.getWorkspace().getHeight() >= 0);
        assertTrue(layout.getInventory().getY() >= layout.getHeader().getBottom());
        assertTrue(layout.getInventory().getBottom() < layout.getDock().getY());
    }

    @Test
    void preferredInspectorWidthYieldsToWorkspaceMinimumAfterResize() {
        var wide = StellarWorkbenchLayout.Companion.measure(960, 540, true, true, 0,
                false, 28, 207, 370, 298, 260, 248, false);
        var narrow = StellarWorkbenchLayout.Companion.measure(499, 320, true, true, 0,
                false, 28, 207, 370, 298, 260, 248, false);
        assertEquals(370, wide.getInspector().getWidth());
        assertEquals(298, narrow.getWorkspace().getWidth());
        assertNotNull(narrow.getInspectorHandle());
        assertEquals(narrow.getWorkspace().getRight(), narrow.getInspectorHandle().getX());
        assertEquals(narrow.getInspector().getX(), narrow.getInspectorHandle().getRight());
    }

    @Test
    void observationDrawerLeavesWorkspaceGeometryAndImmersionReclaimsSides() {
        var closed = StellarWorkbenchLayout.Companion.measure(960, 540, false, true, 0);
        var overlay = StellarWorkbenchLayout.Companion.measure(960, 540, false, true, 93,
                false, 124, 220, 0, 264, 428, 248, true);
        var immersive = StellarWorkbenchLayout.Companion.measure(960, 540, true, true, 0, true);
        assertEquals(closed.getWorkspace(), overlay.getWorkspace());
        assertTrue(overlay.getInventory().getWidth() < overlay.getWorkspace().getWidth());
        assertEquals(0, immersive.getNavigation().getWidth());
        assertNull(immersive.getInspector());
        assertTrue(immersive.getWorkspace().getWidth() > closed.getWorkspace().getWidth());
    }
}
