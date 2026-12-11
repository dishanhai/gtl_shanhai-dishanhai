package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ChaosSceneRouteTest {
    @Test fun everyContentChangeRefreshesEvenWithinTheSameFrameInterval() {
        val route=ChaosSceneRoute()
        val area=WorkbenchArea(38,43,277,163)
        assertTrue(route.changed(false,false,area))
        assertFalse(route.changed(false,false,area.copy(width=190)))
        assertTrue(route.changed(false,true,area))
        assertFalse(route.changed(false,true,area))
        assertTrue(route.changed(false,true,area.copy(width=190)))
        assertTrue(route.changed(false,false,area))
        assertFalse(route.changed(false,false,area))
        assertTrue(route.changed(true,false,area))
        assertFalse(route.changed(true,false,area.copy(width=190)))
        assertTrue(route.changed(false,true,area))
    }
}
