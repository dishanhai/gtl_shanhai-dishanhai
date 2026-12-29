package com.dishanhai.gt_shanhai.client.gui.terminal

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumFuel
import com.dishanhai.gt_shanhai.client.gui.millennium.compactCwu
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea as Box
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.network.chat.Component
import java.math.BigInteger
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.lwjgl.glfw.GLFW.*

class ProductionLayoutTest {
    private val layout = ProductionLayout

    @Test fun heldActionsCannotCrossTheProductionDeskBoundary() {
        val input = ProductionInput()
        input.resume(true) { it == GLFW_KEY_ENTER || it == GLFW_KEY_P }
        assertTrue(input.repeat(GLFW_KEY_ENTER, true))
        assertTrue(input.repeat(GLFW_KEY_P, false))
        for (key in listOf(GLFW_KEY_ESCAPE, GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER, GLFW_KEY_SPACE)) {
            input.keyUp(key)
            assertFalse(input.repeat(key, true))
            assertTrue(input.repeat(key, true))
            assertTrue(input.repeat(key, false))
            input.keyUp(key)
            assertFalse(input.repeat(key, false))
        }
        input.resume(false) { false }
        assertFalse(input.repeat(GLFW_KEY_P, false))
        repeat(3) { assertFalse(input.repeat(GLFW_KEY_BACKSPACE, true)) }
    }

    @Test fun leavingAButtonCancelsThePressEvenWhenThePointerReturns() {
        val input = ProductionInput()
        for (outside in listOf(null, "cancel")) {
            input.pressed = "confirm"
            input.drag("confirm")
            assertEquals("confirm", input.pressed)
            input.drag(outside)
            input.drag("confirm")
            assertEquals("", input.pressed)
        }
    }

    @Test fun dispatchReviewTracksTheReceiverAcrossReorderingAndExpiresOnDisappearance() {
        val receivers = ListTag()
        val first = CompoundTag().apply { putString("Address", "A") }
        val second = CompoundTag().apply { putString("Address", "B") }
        receivers.add(first)
        receivers.add(second)
        val view = CompoundTag().apply { put("Consumers", receivers) }
        val command = CompoundTag().apply {
            putString("Action", "dispatch")
            putString("Address", "A")
        }
        val review = ProductionReview(command, Component.empty(), 0L, 0L)
        assertEquals(0, receivers.consumerIndex("A"))
        receivers.remove(first)
        receivers.add(first)
        assertEquals(1, receivers.consumerIndex("A"))
        review.check(view)
        assertFalse(review.stale)
        receivers.remove(first)
        assertEquals(-1, receivers.consumerIndex("A"))
        assertEquals(0, receivers.consumerIndex("B"))
        review.check(view)
        assertTrue(review.stale)
        receivers.add(first)
        review.check(view)
        assertTrue(review.stale)
    }

    @Test fun reviewRequiresBothServerRevisionsButIgnoresARegularTelemetryUpdate() {
        for (field in listOf("Revision", "Rules")) {
            val view = CompoundTag().apply {
                putLong("Revision", 3L)
                putLong("Rules", 7L)
            }
            val command = CompoundTag().apply { putString("Action", "start") }
            val review = ProductionReview(command, Component.empty(), 3L, 7L)
            view.putLong("Tick", 5L)
            review.check(view)
            assertFalse(review.stale)
            view.putLong(field, view.getLong(field) + 1)
            review.check(view)
            assertTrue(review.stale, field)
        }
    }

    @Test fun changedAllocationsAreReloadedWithoutLosingDraftValuesToUsageUpdates() {
        val row = CompoundTag().apply {
            putString("Address", "A")
            putLong("Reserve", 12L)
            putLong("Limit", 42L)
        }
        val receiver = ProductionReceiver(row)
        val draft = CompoundTag()
        receiver.load(draft)
        assertEquals(12L, draft.getLong("Reserve"))
        assertEquals(42L, draft.getLong("Limit"))
        draft.putLong("Reserve", 21L)
        row.putLong("Spent", 40L)
        assertTrue(receiver.matches(row))
        assertEquals(21L, draft.getLong("Reserve"))
        assertFalse(receiver.matches(row.copy().apply { putString("Address", "B") }))
        assertFalse(receiver.matches(row.copy().apply { putLong("Limit", 100L) }))
        row.putLong("Reserve", 33L)
        assertFalse(receiver.matches(row))
        ProductionReceiver(row).load(draft)
        assertEquals(33L, draft.getLong("Reserve"))
    }

    @Test fun doubleClickOnAnyReviewSourceCannotConfirmOrCancelTheNewReview() {
        for (action in listOf("add", "strategy", "start", "stop", "clear", "loop", "dispatch", "remove")) {
            val buttons = listOf(false, true).map { layout.reviewButton(it, true, action) }
            separate(buttons + layout.reviewParameters + layout.reviewNote)
            for (button in buttons) {
                if (action == "remove") {
                    for (size in 3..layout.capacity(true)) for (i in 0 until size)
                        assertFalse(button.overlaps(layout.line(i, size, true)))
                } else {
                    for (count in 1..4) for (i in 0 until count)
                        assertFalse(button.overlaps(layout.action(i, count)))
                }
            }
        }
        for (action in listOf("apply", "reset")) {
            assertEquals(layout.confirm, layout.reviewButton(true, false, action))
            assertEquals(layout.cancel, layout.reviewButton(false, false, action))
        }
    }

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
        view.putLong("CalculationCWU", Long.MAX_VALUE)
        view.putLong("PlasmaCWU", 65_536)
        assertEquals(compactCwu(Long.MAX_VALUE), view.planCwu(null))
        assertEquals(compactCwu(65_536), view.planCwu(first))
        val rod = MillenniumFuel.ALL.first { it.rod() }
        assertEquals(compactCwu(rod.cwu(8_192)), view.planCwu(rod))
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
        val groups = stellarPlanGroups(emptyList()) { true }
        assertEquals(first, groups.first().first())
        assertEquals(MillenniumFuel.ALL.map { it.id().toString() }, groups.take(4).flatten())
        assertEquals(listOf(7, 8, 5, 8, 2, 3), groups.map { it.size })
        for (extras in listOf(emptyList(), fusion)) {
            var current = first
            val expected = stellarPlanGroups(extras) { true }
            for (group in expected) {
                for (id in group) {
                    assertEquals(id, current)
                    current = nextStellarRecipe(current, false, expected)
                }
                assertEquals(group.first(), current)
                current = nextStellarRecipe(current, true, expected)
            }
            assertEquals(first, current)
        }
        assertEquals(first, nextStellarRecipe(fusion.last(), false, groups))
    }

    @Test fun missingFuelsCannotBeSelectedAndEmptyTiersAreSkipped() {
        val allowed = setOf("oxygen", "chaos")
        val groups = stellarPlanGroups(emptyList()) { it.job() in allowed }
        val oxygen = MillenniumFuel.find("oxygen")!!.id().toString()
        val chaos = MillenniumFuel.find("chaos")!!.id().toString()
        assertEquals(oxygen, nextStellarRecipe("", false, groups))
        assertEquals(oxygen, nextStellarRecipe(oxygen, false, groups))
        assertEquals(chaos, nextStellarRecipe(oxygen, true, groups))
        assertEquals(oxygen, nextStellarRecipe(MillenniumFuel.ALL.first().id().toString(), true, groups))
        assertTrue(stellarPlanGroups(emptyList()) { false }.flatten().none { id ->
            MillenniumFuel.ALL.any { it.id().toString() == id }
        })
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
            for (accept in listOf(false, true)) for (action in listOf("remove", "dispatch")) {
                val target = layout.reviewButton(accept, true, action)
                assertTrue(x + target.x * scale >= 0 && y + target.y * scale >= 0)
                assertTrue(x + target.right * scale <= w && y + target.bottom * scale <= h)
            }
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
