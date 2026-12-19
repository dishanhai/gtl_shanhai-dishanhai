package com.dishanhai.gt_shanhai.client.gui.terminal

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumFuel
import com.dishanhai.gt_shanhai.client.gui.millennium.compactCwu
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea as Box
import net.minecraft.nbt.CompoundTag
import java.math.BigInteger
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ProductionLayoutTest {
    private val layout = ProductionLayout

    @Test fun historyKeepsThePaidTickSeparateFromTheNextBatchRating() {
        val view = CompoundTag()
        val amount = BigInteger.TEN.pow(60).shiftLeft(1)
        assertNull(view.stellarPower("Current"))
        view.putLong("CurrentEU", 0)
        view.putString("CurrentWirelessEU", amount.toString())
        view.putLong("ActiveEU", 8_388_608)
        view.putString("ActiveWirelessEU", "0")
        assertEquals(amount, view.stellarPower("Current"))
        assertEquals("2E60 EU/t", powerText(view.stellarPower("Current")).string)
        assertEquals(8_388_608.toBigInteger(), view.stellarPower("Active"))
        view.putString("CurrentWirelessEU", "")
        assertEquals(BigInteger.ZERO, view.stellarPower("Current"))
        view.putString("CurrentWirelessEU", "-1")
        assertNull(view.stellarPower("Current"))
        view.putString("CurrentWirelessEU", "9".repeat(65))
        assertNull(view.stellarPower("Current"))
    }

    @Test fun plannerUsesCurrentTechnologyAndKeepsRodStockOutOfFluidUnits() {
        val view = CompoundTag()
        val first = MillenniumFuel.ALL.first()
        assertEquals(planText("unknown"), view.planCwu(first))
        view.putLong("ActiveCWU", 256)
        view.putLong("CurrentCwu", 0)
        view.putLong("GenerationCWU", 8_192)
        assertEquals(planText("reason.locked"), view.planCwu(null))
        view.putBoolean("Compute", true)
        assertEquals(compactCwu(8_192), view.planCwu(null))
        for (fuel in MillenniumFuel.ALL) {
            assertEquals(compactCwu(fuel.cwu(8_192)), view.planCwu(fuel), fuel.job())
        }
        view.putLong("GenerationCWU", Long.MAX_VALUE)
        assertEquals(compactCwu(Long.MAX_VALUE), view.planCwu(MillenniumFuel.ALL.last()))
        view.putLong("Fuel", 17)
        assertEquals("17 mB", view.fuelStock().string)
        view.putBoolean("FuelRod", true)
        assertEquals(planText("rodCount", count(17)), view.fuelStock())
        view.putLong("Fuel", -1)
        assertEquals(planText("unknown"), view.fuelStock())
    }

    @Test fun planGroupsReachEveryFuelWithoutCyclingThroughFusion() {
        val first = "gt_shanhai:millennium_generation/helium"
        val fusion = listOf("gt_shanhai:millennium_synthesis/fusion/gtceu/a", "gt_shanhai:millennium_synthesis/fusion/gtceu/b")
        assertEquals(first, stellarGroups.first().first())
        assertEquals(MillenniumFuel.ALL.map { it.id().toString() }, stellarGroups.take(4).flatten())
        assertEquals(listOf(7, 8, 5, 8, 2, 3), stellarGroups.map { it.size })
        for (extras in listOf(emptyList(), fusion)) {
            var current = first
            val expected = if (extras.isEmpty()) stellarGroups else stellarGroups + listOf(extras)
            for (group in expected) {
                for (id in group) {
                    assertEquals(id, current)
                    current = nextStellarRecipe(current, false, extras)
                }
                assertEquals(group.first(), current)
                current = nextStellarRecipe(current, true, extras)
            }
            assertEquals(first, current)
        }
        assertEquals(first, nextStellarRecipe(fusion.last(), false, emptyList()))
    }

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
        val readings = List(6) { layout.line(it,6,false,history=true) }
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
