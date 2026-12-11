
package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ChaosArchiveChoreographyTest {
    private val raster=WorkbenchArea(38,43,277,165)
    private val overview=WorkbenchArea(38,43,277,122)
    private val withDrawer=WorkbenchArea(38,43,143,122)

    @Test fun paneTransitionKeepsRenderTargetAndInverseWithoutDistortion() {
        val move=ChaosArchiveChoreography()
        val a=move.present(raster,overview,0,false)!!
        assertEquals(a,move.present(raster,withDrawer,10,false))
        val mid=move.present(raster,withDrawer,115,false)!!
        val final=move.present(raster,withDrawer,375,false)!!
        assertSame(raster,a.raster)
        assertSame(raster,mid.raster)
        assertSame(raster,final.raster)
        assertTrue(a.scale>mid.scale && mid.scale>final.scale)
        assertTrue(a.screenX(.5f)>mid.screenX(.5f) && mid.screenX(.5f)>final.screenX(.5f))
        assertEquals(.38,mid.u(mid.screenX(.38f).toDouble()),.00001)
        assertEquals(.64,mid.v(mid.screenY(.64f).toDouble()),.00001)
        assertEquals(mid.raster.width.toDouble()/mid.raster.height,mid.width.toDouble()/mid.height,.00001)
        assertTrue(final.contains(final.screenX(.5f).toDouble(),final.screenY(.5f).toDouble()))
        assertFalse(final.contains(withDrawer.right+0.25,100.0))
        assertFalse(move.moving)
    }

    @Test fun rapidReverseContinuesAtCurrentPositionAndReduceMotionSnaps() {
        val move=ChaosArchiveChoreography()
        val initial=move.present(raster,overview,0,false)!!
        move.present(raster,withDrawer,10,false)
        val partial=move.present(raster,withDrawer,120,false)!!
        assertEquals(partial,move.present(raster,overview,121,false))
        assertTrue(move.moving)
        assertEquals(initial,move.present(raster,overview,500,false))
        assertEquals(withDrawer,move.present(raster,withDrawer,510,true)!!.clip)
        assertFalse(move.moving)
        assertNull(move.present(WorkbenchArea(0,0,0,0),overview,700,false))
    }

    @Test fun revealStartsReversesAndClosesButCanAlwaysSnap() {
        val drawer=ChaosArchiveChoreography.Drawer()
        assertEquals(0f,drawer.sample(true,0,false))
        val halfway=drawer.sample(true,130,false)
        assertEquals(.5f,halfway,.0001f)
        assertEquals(halfway,drawer.sample(false,131,false))
        assertTrue(drawer.sample(false,220,false) in 0f..halfway)
        assertEquals(0f,drawer.sample(false,395,false))
        assertEquals(1f,drawer.sample(true,400,true))
        assertEquals(0f,drawer.sample(false,401,true))
    }

    @Test fun trailIsOnlyForDifferentVisibleAnchorsAndDoesNotRepeat() {
        val marker=ChaosArchiveChoreography.Anchor()
        assertNull(marker.point("A",35,51,0,false))
        assertNull(marker.point("A",40,62,50,false))
        assertEquals(ChaosArchiveChoreography.Anchor.Trail(40,62,1f),marker.point("B",150,80,51,false))
        val trace=marker.point("B",150,80,126,false)!!
        assertTrue(trace.x in 41..149)
        assertTrue(trace.alpha<1f)
        assertNull(marker.point("B",150,80,277,false))
        marker.hide()
        assertNull(marker.point("C",60,70,290,false))
        assertNull(marker.point("D",152,80,310,true))
    }
}
