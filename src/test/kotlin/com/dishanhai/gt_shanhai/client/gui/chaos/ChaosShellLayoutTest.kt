package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ChaosShellLayoutTest {
    @Test fun allEightPagesFitAtNativeGuiSizesAndStayOutsideTheDock() {
        for (w in listOf(320, 360, 440, 560, 720, 960)) for (h in 240..520) {
            val layout = ChaosShellLayout.solve(w,h,false,false,125)
            val nav = layout.navigation
            val rail = ChaosShellLayout.rail(nav,8,layout.labels)
            assertEquals(8, rail.rows)
            assertTrue(rail.step >= 24 && nav.width-2 >= 24)
            assertTrue(rail.rows*rail.step + rail.heading*3 + rail.gap*2 + rail.padding*2 <= nav.height)
            assertFalse(nav.overlaps(layout.dock))
            assertFalse(nav.overlaps(layout.header))
            assertFalse(nav.overlaps(layout.workspace))
        }
    }

    @Test fun overviewReadingsStayVisibleBesideOrBelowTheSameInteractiveModel() {
        for (w in 320..1024 step 7) for (h in 240..612 step 9) {
            val layout = ChaosShellLayout.solve(w,h,false,false,135)
            val area = layout.workspace
            val o = ChaosShellLayout.overview(area)
            for (b in listOf(o.scene,o.readings,o.inspector)) {
                assertTrue(b.x >= area.x && b.y >= area.y && b.right <= area.right && b.bottom <= area.bottom)
                assertTrue(b.width >= 150 && b.height >= 58)
                assertFalse(b.overlaps(layout.dock))
            }
            assertFalse(o.scene.overlaps(o.readings))
            assertFalse(o.inspector.overlaps(o.readings))
            assertEquals(!o.sideBySide, o.inspector.overlaps(o.scene))
            if (w >= 720 && h >= 450) assertTrue(o.sideBySide)
            if (w == 320) assertEquals(o.scene,o.inspector)
        }
    }

    @Test fun compactRailFallsBackToScrollingOnlyBelowTheSupportedHeight() {
        val short = ChaosShellLayout.solve(320,204,false,false,100)
        assertTrue(ChaosShellLayout.rail(short.navigation,8,false).rows in 1..7)
        val full = ChaosShellLayout.solve(720,450,false,true,100)
        assertEquals(0, ChaosShellLayout.rail(full.navigation,8,true).rows)
    }

    @Test fun referenceWideAndNarrowHaveSeparateStableOperationAndIdentityAnchors() {
        for((w,h) in listOf(720 to 450,320 to 240)) {
            val open=ChaosShellLayout.solve(w,h,true,false,104)
            val closed=ChaosShellLayout.solve(w,h,false,false,104)
            assertEquals(if(w==720) WorkbenchArea(8,8,152,28) else WorkbenchArea(6,6,132,28),open.header)
            assertEquals(if(w==720) 120 else 38,open.dock.x)
            assertEquals(if(w==720) 44 else 40,open.navigation.y)
            assertEquals(closed.dock,open.dock)
            assertFalse(open.inspector!!.overlaps(open.dock))
            assertEquals(w==320,open.inspectorDrawer)
        }
    }
    @Test fun solverUsesRealContentAndKeepsAllWorkingSurfacesWithinGuiSpace(){
        for(w in 200..940 step 9) for(h in 156..610 step 13) for(show in listOf(false,true)) {
            val a=ChaosShellLayout.solve(w,h,show,false,143)
            for(b in listOfNotNull(a.header,a.dock,a.workspace,a.navigation,a.inspector)) {
                assertTrue(b.x>=0 && b.y>=0 && b.right<=w && b.bottom<=h && b.width>=0 && b.height>=0)
            }
            assertTrue(ChaosShellLayout.leadWidth(a.dock,a.labels)>=96)
            assertFalse(a.dock.overlaps(a.navigation))
        }
    }
    @Test fun nativeNoticeOnlyExcludesOverlayAndFullObservationKeepsWholeViewport(){
        val n=WorkbenchArea(160,0,160,96)
        val a=ChaosShellLayout.solve(320,240,true,false,104)
        assertFalse(ChaosShellLayout.avoid(a.inspector!!,n).overlaps(n))
        assertFalse(a.dock.overlaps(n))
        val f=ChaosShellLayout.solve(320,240,true,true,104)
        assertEquals(WorkbenchArea(0,0,320,240),f.workspace)
        assertEquals(0,f.navigation.width);assertNull(f.inspector)
    }
    @Test fun tallNativeToastMovesOnlyTheTransientSurfaceBesideIt() {
        val work=ChaosShellLayout.solve(320,240,true,false,104)
        val toast=WorkbenchArea(160,0,160,197)
        val safe=ChaosShellLayout.avoid(work.inspector!!,toast)
        assertTrue(safe.width>=96 && safe.height>=54)
        assertFalse(safe.overlaps(toast))
        assertFalse(safe.overlaps(work.dock))
        assertEquals(38,work.dock.x)
    }
    @Test fun referenceWideArchiveKeepsTheSameIndexAndPaperWithOrWithoutEvidence() {
        for(nav in 104..144) {
            val reading=ChaosShellLayout.solve(720,450,false,false,nav,archive=true)
            val evidence=ChaosShellLayout.solve(720,450,true,false,nav,archive=true)
            val index=ChaosShellLayout.archiveIndex(reading)!!
            assertEquals(reading.workspace,evidence.workspace)
            assertEquals(index,ChaosShellLayout.archiveIndex(evidence))
            assertEquals(reading.dock,evidence.dock)
            assertTrue(reading.workspace.right-index.right-8>=250)
            assertTrue(evidence.inspector!!.width>=150)
            assertFalse(evidence.inspector.overlaps(reading.workspace))
            assertFalse(evidence.inspectorDrawer)
        }
    }

    @Test fun archiveIndexChangesOnlyAtViewportBreakpointsNotWhenTogglingEvidence() {
        for(w in 200..940 step 9) for(h in 156..610 step 13) {
            val closed=ChaosShellLayout.solve(w,h,false,false,144,archive=true)
            val open=ChaosShellLayout.solve(w,h,true,false,144,archive=true)
            assertEquals(closed.workspace,open.workspace)
            assertEquals(ChaosShellLayout.archiveIndex(closed),ChaosShellLayout.archiveIndex(open))
            assertFalse(open.inspector!!.overlaps(open.dock))
            ChaosShellLayout.archiveIndex(open)?.let { index ->
                assertFalse(index.overlaps(open.inspector))
            }
        }
        val narrow=ChaosShellLayout.solve(320,240,true,false,104,archive=true)
        assertNull(ChaosShellLayout.archiveIndex(narrow))
        assertTrue(narrow.inspectorDrawer)
    }
}
