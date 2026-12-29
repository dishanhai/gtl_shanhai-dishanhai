package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Research
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Snapshot
import com.dishanhai.gt_shanhai.common.machine.millennium.PulseLedger
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.contents.TranslatableContents
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class MillenniumMiningPlanTest {
    private val buy = MiningOrder("chart:5", "buyChart", 5, 3)
    private val plan = MillenniumMiningPlan()
    private val state = CompoundTag().apply {
        putLong("Revision", 3)
        putString("Status", "off")
    }
    private var requests = 0
    private fun click(order: MiningOrder = buy, confirm: Boolean = false) =
        plan.act(order, confirm, 110, 0) { ++requests }

    private fun snapshot(owner: Boolean = true, control: Boolean = true,
                         tech: MillenniumTech = MillenniumTech.before("c5")): Snapshot {
        return Snapshot(115, true, true, "working", 0, control, null, emptyList(),
            8192L, 131072L, 8388608L, null, null, false, emptyList(), false, true,
            Research(tech, tech, if (owner) "write" else "read", 0, ""), state)
    }

    private fun page(owner: Boolean = true, now: Long = 250, busy: Boolean = false, control: Boolean = true) =
        MillenniumMiningPage(snapshot(owner, control), plan, busy, now) { order, confirm -> click(order, confirm) }

    private fun translated(value: Component) = value.contents as TranslatableContents

    @Test fun independentMiningAndCollectionSheetsShareOneReadOnlySnapshot() {
        state.putString("Balance", "300")
        state.putInt("Slots", 2)
        state.putInt("Charts", 1 shl 12)
        val before = state.copy()
        val workbench = page()
        val mine = workbench.rows(false)
        val atlas = workbench.rows(true)
        assertEquals("pulse.enable", mine.first().key)
        assertNotNull(mine.first().action)
        assertEquals("pulse.account", atlas.first().key)
        assertNull(atlas.first().action)
        assertEquals(PulseLedger.CHARTS, atlas.count { it.key.startsWith("pulse.chart:") })
        assertEquals("pulse.chart:12", atlas.first { it.key.startsWith("pulse.chart:") }.key)
        assertEquals(mine.map { it.key }, workbench.rows(false).map { it.key })
        for (key in listOf("pulse.tier", "pulse.strategy")) {
            val entry = mine.single { it.key == key }
            assertNull(entry.action)
            assertNull(entry.miningOrder)
            assertTrue(entry.extra.isNotEmpty())
        }
        assertEquals(before, state)
        assertEquals(0, requests)
    }

    @Test fun choicesSelectAbsoluteTargetsAndWaitForTheMatchingReply() {
        state.putInt("Slots", 4)
        state.putInt("MaxTier", 2)
        for (tier in listOf(false, true)) {
            val field = if (tier) "Tier" else "Strategy"
            val key = if (tier) "tier" else "strategy"
            state.putInt(field, 1)
            for (index in 0..2) {
                val entry = page().choice(tier, index)
                assertEquals("pulse.$key:$index", entry.key)
                assertEquals("gt_shanhai.millennium.ui.pulse.$key.$index", translated(entry.name).key)
                assertEquals(translated(entry.name).key, translated(entry.value).key)
                assertEquals(MiningOrder(entry.key, key, index, 3), entry.miningOrder)
                assertEquals(index == 1, entry.action == null)
                assertNull(entry.denied)
            }
        }
        val choice = page().choice(false, 0)
        choice.action!!.second()
        assertEquals(choice.miningOrder, plan.submitted)
        assertEquals(1, requests)
        assertEquals(1, state.getInt("Strategy"))
        assertNull(page().choice(true, 2).action)
        state.putInt("Request", 1)
        state.putString("Result", "ok")
        state.putInt("Strategy", 0)
        state.putLong("Revision", 4)
        val updated = page()
        assertNull(updated.choice(false, 0).action)
        updated.choice(true, 0).action!!.second()
        assertEquals(MiningOrder("pulse.tier:0", "tier", 0, 4), plan.submitted)
        assertEquals(2, requests)
    }

    @Test fun choicesRejectLockedTiersReadOnlyBusyAndStaleData() {
        fun requirement(index: Int): String {
            val entry = page().choice(true, index)
            assertNull(entry.action)
            return translated(translated(entry.denied!!).args.single() as Component).key
        }
        assertTrue(requirement(0).endsWith(".node.c1"))
        assertNull(page().choice(false, 2).action)
        state.putInt("Slots", 1)
        assertTrue(requirement(1).endsWith(".node.c4"))
        assertTrue(requirement(2).endsWith(".node.c6"))
        state.putInt("Slots", 2)
        state.putInt("MaxTier", 1)
        val order = page().choice(true, 1).miningOrder!!
        assertTrue(order.allowed(snapshot()))
        assertFalse(order.allowed(snapshot(owner = false)))
        assertFalse(order.allowed(snapshot(control = false)))
        for (view in listOf(page(false), page(control = false), page(busy = true))) {
            assertNull(view.choice(true, 1).action)
            assertNotNull(view.choice(false, 2).denied)
        }
        state.putLong("Revision", 4)
        assertFalse(order.allowed(snapshot()))
        state.putString("Status", "damaged")
        assertNull(page().choice(false, 2).action)
        state.remove("Status")
        assertEquals("pulse.empty", page().rows(false).single().key)
        assertNull(page().choice(false, 2).action)
        state.putString("Status", "off")
        state.remove("Revision")
        assertNull(page().choice(true, 1).action)
        assertEquals(0, requests)
    }

    @Test fun miningRowsUseOnlyReportedChargesAndRespectOwnership() {
        state.putString("Status", "running")
        state.putInt("Slots", 2)
        state.putInt("MaxTier", 1)
        state.putInt("Tier", 1)
        state.putInt("Strategy", 2)
        state.putInt("Cell", 3)
        state.putLong("Cwu", 16384)
        state.putLong("Eu", 1048576)
        state.putInt("Hashes", 4)
        state.putInt("Enhanced0", 1280)
        val rows = page().rows(false).associateBy { it.key }
        fun reading(key: String) = (rows.getValue("pulse." + key).value.contents as TranslatableContents).args.single().toString()
        assertEquals("16,384", reading("compute"))
        assertEquals("1,048,576", reading("power"))
        assertEquals("4", reading("rate"))
        assertEquals(.8f, rows.getValue("pulse.0").fill)
        assertEquals("gt_shanhai.millennium.ui.pulse.tier.1", translated(rows.getValue("pulse.tier").value).key)
        assertEquals("gt_shanhai.millennium.ui.pulse.strategy.2", translated(rows.getValue("pulse.strategy").value).key)
        for (atlas in listOf(true, false)) assertNull(page(false).rows(atlas).single().action)
    }

    @Test fun chartActionsRequireCollectionFundsAndFreshConfirmation() {
        state.putString("Balance", "299")
        state.putInt("Charts", (1 shl 5) or (1 shl 6))
        state.putInt("Projection", -1)
        fun chart(id: Int) = page().rows(true).single { it.key == "pulse.chart:" + id }
        assertNull(chart(3).action)
        assertNull(chart(5).action)
        state.putString("Balance", "300")
        assertNotNull(chart(6).action)
        chart(5).action!!.second()
        assertEquals("buyChart", plan.review?.action)
        assertEquals(5, plan.review?.value)
        assertEquals("300", translated(chart(5).value).args.single())
        assertTrue(chart(5).warn)
        assertTrue(translated(chart(5).extra.first()).key.endsWith(".confirm_cost"))
        assertNull(chart(6).action)
        assertEquals(0, requests)
        chart(5).action!!.second()
        assertEquals(1, requests)
        assertNull(chart(5).action)
        assertTrue(plan.pending)
        assertEquals("300", state.getString("Balance"))
        assertEquals(0, state.getInt("Projections"))
        assertEquals("gt_shanhai.millennium.ui.pulse.receipt.pending",
            (page().heading(true).contents as TranslatableContents).key)
        state.putInt("Request", 1)
        state.putString("Result", "ok")
        state.putString("Balance", "0")
        state.putLong("Revision", 4)
        state.putInt("Projections", 1 shl 5)
        state.putInt("Projection", 5)
        assertEquals("project", chart(5).miningOrder?.action)
        assertEquals(-1, chart(5).miningOrder?.value)
        assertEquals("gt_shanhai.millennium.ui.pulse.receipt.ok",
            (page().heading(true).contents as TranslatableContents).key)
        assertEquals("gt_shanhai.millennium.ui.pulse.receipt.ok",
            (chart(5).extra.first().contents as TranslatableContents).key)
        assertFalse(plan.showFeedback(4250))
        val expired = page(now = 4250)
        assertEquals("gt_shanhai.millennium.ui.pulse.holdings",
            (expired.heading(true).contents as TranslatableContents).key)
        assertEquals("gt_shanhai.millennium.ui.pulse.sequence",
            (expired.rows(true).single { it.key == "pulse.chart:5" }.extra.first().contents as TranslatableContents).key)
    }

    @Test fun cosmeticPricesAndPreviousConfirmationFollowTheServerSnapshot() {
        state.putInt("Charts", 3)
        state.putInt("Projections", 3)
        fun entry(key: String) = page().rows(true).single { it.key == "pulse.$key" }
        for ((key, price) in listOf("ring" to 1200, "core" to 6000, "rotate" to 12000)) {
            state.putString("Balance", (price - 1).toString())
            assertNull(entry(key).action)
            state.putString("Balance", price.toString())
            assertEquals(grouped(price.toLong()), translated(entry(key).value).args.single())
            assertNotNull(entry(key).action)
        }
        state.putInt("Projections", 1)
        assertNull(entry("rotate").action)
        entry("ring").action!!.second()
        val previous = entry("ring").action!!.second
        state.putLong("Revision", 4)
        assertFalse(entry("ring").warn)
        assertEquals("stale", plan.feedback)
        previous()
        assertEquals(0, requests)
        assertEquals("12000", state.getString("Balance"))
    }

    @Test fun anEnabledControllerCanOptOutAfterAnotherOneSpendsTheLastCharge() {
        state.putString("Balance", "24")
        state.putInt("AutoBatches", 0)
        state.putBoolean("Auto", true)
        fun row() = page().rows(true).single { it.key == "pulse.auto" }

        val active = row()
        assertEquals("gt_shanhai.millennium.ui.pulse.on", translated(active.value).key)
        assertEquals(MiningOrder("pulse.auto", "auto", 0, 3), active.miningOrder)
        assertTrue(active.extra.any { translated(it).key.endsWith(".remaining") && translated(it).args.single() == 0 })
        active.action!!.second()
        assertNull(plan.review)
        assertEquals(active.miningOrder, plan.submitted)

        state.putInt("Request", 1)
        state.putString("Result", "ok")
        state.putLong("Revision", 4)
        state.putBoolean("Auto", false)
        assertEquals("buyAuto", row().miningOrder?.action)
        state.putInt("AutoBatches", PulseLedger.AUTO_BATCHES)
        state.putLong("Revision", 5)
        assertEquals("gt_shanhai.millennium.ui.pulse.off", translated(row().value).key)
        assertEquals(1, row().miningOrder?.value)
    }

    @Test fun sharedChargesCannotEnableTuningOnAControllerMissingResearchX() {
        state.putString("Balance", "24")
        state.putInt("AutoBatches", PulseLedger.AUTO_BATCHES)
        fun row() = MillenniumMiningPage(snapshot(tech = MillenniumTech.empty()), plan, false, 250) { _, _ -> }
            .rows(true).single { it.key == "pulse.auto" }
        val locked = row()
        assertNull(locked.action)
        assertTrue(translated(translated(locked.denied!!).args.single() as Component).key.endsWith(".node.x"))
        state.putBoolean("Auto", true)
        assertEquals(0, row().miningOrder?.value)
        assertNotNull(row().action)
    }

    @Test fun staleOrCanceledReviewNeverChargesAnotherChart() {
        click()
        click()
        assertEquals(buy, plan.review)
        click(buy.copy(value = 6), true)
        assertEquals(0, requests)
        plan.cancel()
        click(confirm = true)
        assertEquals(0, requests)
        click()
        state.putLong("Revision", 4)
        plan.update(state, true, 111, 100)
        assertNull(plan.review)
        assertEquals("stale", plan.feedback)
        click(confirm = true)
        assertEquals(0, requests)
    }

    @Test fun onlyMatchingServerReceiptCompletesAPurchase() {
        click()
        click(confirm = true)
        click(confirm = true)
        assertEquals(1, requests)
        assertTrue(plan.pending)
        state.putString("Balance", "10000")
        state.putString("Result", "ok")
        state.putInt("Request", 2)
        plan.update(state, true, 111, 100)
        assertTrue(plan.pending)
        assertEquals("pending", plan.feedback)
        plan.update(state, true, 111, 5001)
        assertFalse(plan.pending)
        assertEquals("timeout", plan.feedback)
        state.putInt("Request", 1)
        state.putString("Result", "funds")
        plan.update(state, true, 112, 5300)
        assertEquals("funds", plan.feedback)
        click()
        plan.update(state, false, 113, 5500)
        assertNull(plan.review)
        assertEquals("denied", plan.feedback)
    }

    @Test fun enableRequiresReviewButPausingIsImmediate() {
        val start = MiningOrder("mining", "enable", 1, 3)
        click(start)
        assertEquals(start, plan.review)
        plan.cancel()
        click(start.copy(value = 0))
        assertNull(plan.review)
        assertTrue(plan.pending)
        assertEquals(1, requests)
        state.putInt("Request", 1)
        state.putString("Result", "ok")
        plan.update(state, true, 111, 20)
        assertEquals("ok", plan.feedback)
        assertFalse(plan.pending)
    }

    @Test fun powerLimitsRoundTripAndChartSequenceIsStable() {
        val limits = listOf(0) + (17..29).map { 1 shl it }
        for ((lo, hi) in limits.zipWithNext()) {
            assertEquals(hi, miningLimit(lo.toLong(), true))
            assertEquals(lo, miningLimit(hi.toLong(), false))
        }
        assertEquals(limits.last(), miningLimit(limits.last().toLong(), true))
        assertEquals(0, miningLimit(0, false))
        assertEquals(524288, miningLimit(500000, true))
        assertEquals(262144, miningLimit(500000, false))
        for (i in 0 until 27) {
            val digits = miningColors(i)
            assertTrue(digits.all { it in 0..2 })
            assertEquals(i, digits.fold(0) { code, digit -> code * 3 + digit })
        }
    }
}
