package com.dishanhai.gt_shanhai.client.gui.terminal

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea as Box
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ProductionLayoutTest {
    private val layout = ProductionLayout

    @Test fun oversizedValuesStayInvalidUntilCorrected() {
        fun enter(value: String) = value.fold("", ::planDigit)
        assertEquals("0",enter("000"))
        assertEquals("37",enter("00037"))
        assertEquals(Long.MAX_VALUE,enter(Long.MAX_VALUE.toString()).toLongOrNull())
        assertNull(enter("9223372036854775808").toLongOrNull())
        assertNull(enter("12345678901234567890").toLongOrNull())
        assertEquals(20,enter("9".repeat(80)).length)
    }

    private fun separate(boxes: List<Box>) {
        boxes.forEachIndexed { i, box ->
            assertTrue(box.width > 0 && box.height >= 20, box.toString())
            assertTrue(layout.content.contains(box), box.toString())
            for (other in boxes.take(i)) assertFalse(box.overlaps(other), "$box / $other")
        }
    }

    @Test fun jobAndMiningFormsKeepTheirSummaryAndActionsClear() {
        for (count in 2..7) for (actions in 1..2) {
            val fields = List(count) { layout.field(it,count) }
            val buttons = List(actions) { layout.action(it,actions) }
            separate(fields + Box(166,224,405,22) + buttons)
            assertEquals(layout.content.right,fields.last().right)
            assertEquals(layout.content.right,buttons.last().right)
        }
    }

    @Test fun aFinishedQueueRetainsAllFourActionsOnEveryPage() {
        for (count in 0..4) {
            val actions = List(count) { layout.action(it,count) }
            for (size in 1..layout.capacity(count>0))
                separate(List(size) { layout.line(it,size,count>0) } + actions)
        }
        separate(listOf(layout.confirm,layout.cancel))
        val readings = List(5) { layout.line(it,5,false,history=true) }
        separate(readings + Box(165,200,407,40) + Box(165,245,407,40))
    }

    @Test fun compactAndWideWindowsKeepEveryHitAreaInThePaintedViewport() {
        val targets = List(4) { layout.tab(it) } + listOf(layout.back,layout.previous,layout.next,layout.content)
        for ((w,h) in listOf(320 to 240, 427 to 240, 640 to 400, 854 to 480, 1280 to 720, 2560 to 1080)) {
            val scale = layout.scale(w,h)
            val x = (w - layout.WIDTH*scale)/2
            val y = (h - layout.HEIGHT*scale)/2
            for (target in targets) {
                assertTrue(x+target.x*scale >= 0 && x+target.right*scale <= w)
                assertTrue(y+target.y*scale >= 0 && y+target.bottom*scale <= h)
                val mx = x + (target.x+target.width*.5)*scale
                val my = y + (target.y+target.height*.5)*scale
                assertEquals(listOf(target),targets.filter { it.contains((mx-x)/scale,(my-y)/scale) })
            }
        }
    }
}
