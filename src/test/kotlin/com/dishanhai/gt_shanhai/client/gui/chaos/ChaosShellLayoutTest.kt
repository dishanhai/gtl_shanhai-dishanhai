package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ChaosShellLayoutTest {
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
}
