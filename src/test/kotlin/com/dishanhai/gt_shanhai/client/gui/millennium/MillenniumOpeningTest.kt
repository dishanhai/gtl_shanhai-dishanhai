package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumOpening.Frame
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MillenniumOpeningTest {
    @Test
    fun groupProjectAndReadingsSettleBeforeTheLiveTerminalIsRevealed() {
        fun at(ms: Long) = Frame(640, 400, ms, null)
        val first = at(-50)
        assertEquals(first.cx, first.groupX)
        assertEquals(1f, first.cover)
        assertEquals(0f, first.mark)
        assertEquals(0f, first.title)
        assertEquals(0f, first.reading)

        val pair = at(1800)
        assertEquals(1f, pair.groupInk)
        assertEquals(1f, pair.mark)
        assertEquals(1f, pair.title)
        assertEquals(1f, pair.reading)
        assertTrue(pair.x - pair.groupX > pair.size)
        assertEquals(pair.cx * 2, pair.groupX + pair.x, .001f)
        val end = at(Long.MAX_VALUE)
        assertEquals(0f, end.cover + end.groupInk + end.title + end.reading + end.icon + end.mark)
    }

    @Test
    fun aStallOrResizeLandsAtTheVisibleEmblemAndKeepsTheSkipHintClear() {
        for ((w, h) in listOf(320 to 240, 480 to 270, 640 to 400, 960 to 540, 1920 to 1080)) {
            for (toast in listOf(null, WorkbenchArea(w - 160, 0, 160, 160))) {
                val layout = MillenniumLayout(w, h, toast)
                val f = Frame(w, h, 1640L, layout)
                assertTrue(f.groupX - f.side / 2 >= 0)
                assertTrue(f.x + f.side / 2 <= f.span)
                if (toast != null && toast.bottom >= f.cy - f.side * .5f) assertTrue(f.span <= toast.x)
                assertTrue(f.captionY > f.cy + f.side / 2)
                assertTrue(f.statusY + 16 < f.skipY)
                val target = layout.terminalEmblem
                val landing = Frame(w, h, 2710L, layout)
                assertTrue(layout.bar.contains(target))
                assertEquals(target.x.toFloat(), landing.x - landing.size * .5f, .001f)
                assertEquals(target.y.toFloat(), landing.y - landing.size * .5f, .001f)
                assertEquals(target.width.toFloat(), landing.size, .001f)
                assertEquals(1f, landing.icon)
            }
        }
    }

    @Test
    fun dissolveAndHandoffAreMonotonicAndNeverRevealTheStatusOverTheNewPage() {
        val a = MillenniumLayout(640, 400)
        var prior = Frame(640, 400, 0, a)
        for (t in 1L..MillenniumOpening.DURATION_MS) {
            val f = Frame(640, 400, t, a)
            assertTrue(f.cover <= prior.cover && f.transfer >= prior.transfer)
            assertTrue(f.x <= prior.x && f.y <= prior.y && f.size <= prior.size)
            if (f.cover < 1f) assertEquals(0f, f.reading)
            if (f.transfer > 0f && f.transfer < 1f) assertEquals(1f, f.mark + f.icon, .001f)
            prior = f
        }
        assertEquals(0f, prior.cover)
        assertEquals(1f, prior.transfer)
    }
}
