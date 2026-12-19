package com.dishanhai.gt_shanhai.client.gui.terminal

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumPulse
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ProductionMotionTest {
    @Test fun reversingDoesNotFlashAnUnrelatedTabOrRestartReadings() {
        val motion = ProductionMotion()
        val start = ProductionLayout.tab(0)
        val target = ProductionLayout.tab(3)
        motion.frame(start,"compose",1,0,false)
        motion.frame(target,"history",2,400,false)
        motion.frame(target,"history",2,500,false)
        val shown = motion.rail.lens
        assertTrue(shown.y in (start.y+1) until target.y)
        assertEquals(0f,motion.rail.weight(ProductionLayout.tab(1)))
        val sample = motion.sampleLight
        assertTrue(sample in 0.01f..0.99f)
        motion.frame(start,"compose",2,512,false)
        assertEquals(shown,motion.rail.lens)
        assertTrue(motion.sampleLight < sample)
        motion.frame(start,"review",2,800,false)
        assertEquals(start,motion.rail.lens)
        assertEquals(0f,motion.sampleLight)
    }

    @Test fun reviewAndPendingNeverLightAReceiptAndReducedMotionSettlesAllTracks() {
        val motion = ProductionMotion()
        val tab = ProductionLayout.tab(2)
        motion.frame(tab,"review",0,10,false)
        assertEquals(0f,motion.receipt("pending"))
        motion.frame(tab,"review",0,100,false)
        assertTrue(motion.sheen(0) > motion.sheen(8))
        assertEquals(1f,motion.receipt("rejected"))
        motion.frame(ProductionLayout.tab(0),"mine",1,115,true)
        assertEquals(0f,motion.receipt("accepted"))
        assertEquals(0f,motion.sampleLight)
        assertEquals(ProductionLayout.tab(0),motion.rail.lens)
        for (row in 0..8) assertEquals(0f,motion.sheen(row))
    }

    @Test fun bothPlotsResolveTheSameRealSampleAndRejectEmptyColumns() {
        for (n in 0..60) for (i in 0 until 60) for (y in listOf(200.0,239.9,245.0,284.9)) {
            val x = 560.0 - 5*i
            assertEquals(maxOf(-1,n-1-i), ProductionLayout.sampleAt(x,y,n))
        }
        for (y in listOf(199.0,242.0,285.0)) assertEquals(-1,ProductionLayout.sampleAt(560.0,y,60))
        for (x in listOf(258.0,563.0)) assertEquals(-1,ProductionLayout.sampleAt(x,255.0,60))
        val scale = ProductionLayout.scale(640,400)
        val left = (640 - 590 * scale) / 2
        assertEquals(57,ProductionLayout.sampleAt((585.75-left)/scale,220.0,60))
        assertEquals(56,ProductionLayout.sampleAt((585.0-left)/scale,220.0,60))
    }

    @Test fun researchTrailsFollowTheDirectionOfEachWaveWithoutLeadingIt() {
        for (grade in 3..6) {
            val wave = MillenniumPulse(grade,"x",.5)
            val step = if (grade==6) -.125 else .125
            assertEquals(0.0,wave.trail(.5,.5+step,96.0))
            assertEquals(1.0,wave.trail(.5,.5,96.0))
            assertEquals(.25,wave.trail(.5,.5-step,96.0))
            assertEquals(0.0,wave.trail(.5,.5-2*step,96.0))
        }
    }
}
