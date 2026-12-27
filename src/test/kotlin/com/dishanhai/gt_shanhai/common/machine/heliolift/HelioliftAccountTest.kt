package com.dishanhai.gt_shanhai.common.machine.heliolift

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier
import com.dishanhai.gt_shanhai.common.machine.heliolift.LiftSupply.*
import net.minecraft.nbt.CompoundTag
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.util.Random

/** Exercise the actual paid transitions, including charging the shell. Never seed unlocked production in code. */
class HelioliftAccountTest {
    companion object {
        private val fixtures = HashMap<Pair<Tier, Int>, CompoundTag>()
        private val yes = HelioliftAccount.Compute { true }

        private fun HelioliftAccount.fill() {
            for (key in LiftSupply.entries) room(key).takeIf { it > 0 }?.let { deposit(key, it) }
        }

        private fun HelioliftAccount.pay(target: Int) {
            assertTrue(upgrade(target))
            val mask = (1 shl price.beams) - 1
            while (mode == Mode.UPGRADE) {
                fill()
                repeat(20) {
                    if (mode == Mode.UPGRADE) {
                        val before = paidConstruction
                        val charge = tick(lastStep + 1, mask, 0, yes)
                        check(charge > 0 && charge <= price.power && paidConstruction == charge + before)
                    }
                }
            }
            check()
            assertEquals(price.powerBill(target), paidConstruction)
            assertEquals(target, unlocked)
        }

        private fun ready(tier: Tier, count: Int = HelioliftTariff.of(tier).slots): HelioliftAccount {
            val price = HelioliftTariff.of(tier)
            val record = fixtures.getOrPut(tier to count) {
                val a = HelioliftAccount(price, price.quota)
                while (a.unlocked < count) a.pay(minOf(price.nextLimit(a.unlocked), count))
                if (a.balance(EU) > 0) a.refund(EU, a.balance(EU))
                a.save()
            }
            return HelioliftAccount.load(price, record)
        }

        private fun HelioliftAccount.advance(mask: Int = (1 shl price.beams) - 1, cwu: Long = 352): Long {
            fill()
            return tick(lastStep + 1, mask, cwu, yes)
        }
    }

    @ParameterizedTest @EnumSource(Tier::class)
    fun pricingAndPhysicalTierLimits(tier: Tier) {
        val p = HelioliftTariff.of(tier)
        val i = tier.ordinal
        assertEquals(listOf(43_200, 172_800, 691_200)[i], p.quota)
        assertEquals(listOf(15_728_640L, 71_303_168L, 335_544_320L)[i], p.power)
        assertEquals(listOf(30, 136, 640)[i], p.waterRate)
        assertEquals(listOf(2_117_389_516_800L, 7_721_095_004_160L, 29_627_116_421_120L)[i], p.powerBill(p.slots))
        assertEquals(listOf(5958L, 9684L, 10588L)[i], p.shellCost(COPPER))
        assertEquals(listOf(1971L, 3032L, 4184L)[i], p.shellCost(GLASS))
        assertEquals(p.layout.size() * 144L, p.shellCost(POLYETHYLENE))
        assertEquals(p.layout.size().toLong(), p.shellCost(TITANIUM))
        assertEquals(64, p.fingerprint.length)
        val rare = listOf(PLATINUM, MONAZITE, BASTNASITE, SCHEELITE)
        assertEquals(listOf(listOf(96L, 0L, 0L, 0L), listOf(384L, 192L, 192L, 0L),
            listOf(1536L, 768L, 768L, 384L))[i], rare.map { p.installation(it, p.slots) })
        val a = ready(tier)
        assertFalse(a.upgrade(p.slots + 1))
        assertFalse(a.upgrade(p.slots))
        for (key in LiftSupply.entries) {
            assertEquals(if (key == EU) p.powerBill(p.slots) else p.installation(key, p.slots), a.spent(key))
            assertEquals(0L, a.balance(key))
        }
    }

    @Test fun partialConstructionAndTheLastEuAreNotFree() {
        val p = HelioliftTariff.of(Tier.O)
        var a = HelioliftAccount(p, 1)
        assertFalse(a.upgrade(9))
        assertTrue(a.upgrade(1))
        assertFalse(a.start(false))
        for (key in LiftSupply.entries) if (key != GLASS && a.room(key) > 0) a.deposit(key, a.room(key))
        assertEquals(0L, a.tick(1, 255, 0, yes))
        a.deposit(GLASS, a.room(GLASS))
        assertEquals(0L, a.tick(1, 254, 0, yes))
        val due = p.powerBill(1)
        while (a.paidConstruction < due - 1) {
            val amount = minOf(due - 1 - a.imported(EU), a.room(EU))
            if (amount > 0) a.deposit(EU, amount)
            assertTrue(a.tick(a.lastStep + 1, 255, 0, yes) > 0)
        }
        a.pause()
        assertEquals(0, a.unlocked)
        assertFalse(a.upgrade(2))
        a = HelioliftAccount.load(p, a.save())
        assertTrue(a.upgrade(1))
        assertEquals(0L, a.tick(a.lastStep + 1, 255, 0, yes))
        a.deposit(EU, 1)
        assertEquals(1L, a.tick(a.lastStep + 1, 255, 0, yes))
        assertEquals(1, a.unlocked)
        assertEquals(12L, a.spent(PLATINUM))
        assertFalse(a.upgrade(1))
        assertTrue(a.start(false))
        a.advance()
        assertEquals(1, a.active)
        a.pause()
        assertFalse(a.upgrade(2))
        assertTrue(a.start(true))
        repeat(239) { a.advance() }
        assertEquals(0, a.jobNumber(0))
        assertEquals(1, a.done)
        assertEquals(0, a.free)
        assertEquals(59, a.credit)
        assertFalse(a.start(false))
        a.check()
    }

    @Test fun everySlotPaysItsOwnPartsAndTheAggregateRoundingTelescopes() {
        val a = ready(Tier.O, 8)
        assertFalse(a.upgrade(25))
        for (n in 9..96) {
            a.pay(n)
            assertEquals(4L * n, a.spent(SENSOR))
            assertEquals(2L * n, a.spent(FIELD))
            assertEquals(16L * n, a.spent(PUMP))
            assertEquals(32L * n, a.spent(PIPE))
            assertEquals((maxOf(n - 24, 0) * 16L + 2) / 3, a.spent(SCHEELITE))
            assertFalse(a.upgrade(n))
        }
    }

    @ParameterizedTest @EnumSource(Tier::class)
    fun everyMaskAndIntermediateCalibration(tier: Tier) {
        val p = HelioliftTariff.of(tier)
        for (ranks in listOf(1, 3, 12).filter { it <= p.ranks }) {
            val slots = p.beams * ranks
            for (mask in 0 until (1 shl p.beams)) {
                val a = ready(tier, slots)
                assertTrue(a.start(false))
                val beams = mask.countOneBits()
                val water = beams * when (ranks) { 1 -> 5L; 3 -> 17L; else -> 80L }
                assertEquals(water * 524_288L, a.advance(mask))
                assertEquals(beams * ranks, a.active)
                assertEquals(4L * (ranks - 1) * beams, a.computationSpent)
                for (slot in 0 until slots) assertEquals((mask shr (slot % p.beams)) and 1, a.progress(slot))
                a.check()
            }
            val a = ready(tier, slots)
            assertTrue(a.start(false))
            repeat(1200) { tick ->
                a.advance()
                assertEquals((tick + 1) / 240 * slots, a.done)
                for (key in LiftProduct.entries) if (a.pending(key) > 0) a.deliver(key, a.pending(key))
            }
            assertEquals(slots * 640L, LiftProduct.entries.sumOf { a.exported(it) })
            a.check()
        }
    }

    @ParameterizedTest @EnumSource(Tier::class)
    fun obstructionAt239AndReloadDoesNotReplayOrReprice(tier: Tier) {
        var a = ready(tier)
        val p = a.price
        val mask = (1 shl p.beams) - 1
        assertTrue(a.start(false))
        repeat(239) { a.advance() }
        val jobs = IntArray(p.slots, a::jobNumber)
        assertEquals((1..p.slots).toSet(), jobs.toSet())
        val before = a.save()
        val first = a.lastStep
        for (s in 1..30) assertEquals(0L, a.tick(first + s, 0, 352, yes))
        assertEquals(before, a.save())
        assertEquals(0, a.done)
        assertEquals(p.power * 239, a.runningEu)
        a.tick(first + 31, mask xor 1, 352, yes)
        assertEquals(p.slots - p.ranks, a.done)
        assertEquals(p.ranks, a.active)
        if (tier == Tier.O) {
            assertEquals(80_488_693_760L, a.runningEu)
            assertEquals(84_436L, a.computationSpent)
        }
        a = HelioliftAccount.load(p, a.save())
        for (slot in 0 until p.slots)
            assertEquals(if (slot % p.beams == 0) jobs[slot] else 0, a.jobNumber(slot))
        assertEquals(0L, a.tick(first + 31, 1, 352, yes))
        assertEquals(0L, a.tick(first + 30, 1, 352, yes))
        a.tick(first + 32, 1, 352, yes)
        assertEquals(p.slots, a.done)
        assertEquals(p.power * 240, a.runningEu)
        assertEquals(p.waterRate * 240L, a.waterSpent)
        assertEquals((p.slots - p.beams) * 960L, a.computationSpent)
        assertEquals(p.quota - p.slots, a.free)
        assertEquals((p.slots + 59) / 60, a.packs)
        for (key in LiftProduct.entries) assertEquals(p.slots * key.pieces.toLong(), a.pending(key))
        a.check()
    }

    @ParameterizedTest @EnumSource(Tier::class)
    fun budgetBoundariesAndExactComputeCommit(tier: Tier) {
        val p = HelioliftTariff.of(tier)
        for (n in 1..p.slots) {
            val water = 5L * minOf(n, p.beams) + 6L * (n - p.beams).coerceIn(0, 2 * p.beams) +
                7L * maxOf(0, n - 3 * p.beams)
            val cwu = 4L * maxOf(0, n - p.beams)
            for (shortage in 0..(if (cwu > 0) 3 else 2)) {
                val a = ready(tier)
                a.limit(n)
                a.start(false)
                a.deposit(WATER, water - if (shortage == 1) 1 else 0)
                a.deposit(EU, water * 524_288L - if (shortage == 2) 1 else 0)
                for (key in LiftSupply.entries) if (p.service(key)) a.deposit(key, a.room(key))
                var committed = 0L
                a.tick(a.lastStep + 1, (1 shl p.beams) - 1, cwu - if (shortage == 3) 1 else 0) {
                    committed = it
                    true
                }
                assertEquals(if (shortage == 0) n else n - 1, a.active)
                assertEquals(a.computationSpent, committed)
                assertEquals(a.waterSpent * 524_288L, a.runningEu)
                a.check()
            }
        }
    }

    @Test fun exactReservationRequiredAndResumeCursorDoesNotStarveExpensiveSlots() {
        val a = ready(Tier.O)
        a.start(false)
        a.fill()
        val before = a.save()
        assertEquals(0L, a.tick(a.lastStep + 1, 255, 352) { false })
        assertEquals(before, a.save())
        assertEquals(335_544_320L, a.advance())
        a.limit(1)
        repeat(96) { a.advance(cwu = 4) }
        for (i in 0 until 96) assertEquals(2, a.progress(i))
        a.limit(96)
        repeat(238) { a.advance(cwu = 0) }
        assertEquals(8, a.done)
        for (i in 8 until 96) assertEquals(2, a.progress(i))
        a.check()
    }

    @Test fun finiteCreditBlockedOutputAndPartialReceipts() {
        val a = ready(Tier.O)
        a.start(false)
        a.deposit(EU, a.price.power)
        a.deposit(WATER, 640)
        for (key in LiftSupply.entries) if (a.price.service(key) && key != MONAZITE) a.deposit(key, 1)
        assertEquals(0L, a.tick(a.lastStep + 1, 255, 352, yes))
        assertEquals(0, a.started)
        a.deposit(MONAZITE, 1)
        a.tick(a.lastStep + 1, 255, 352, yes)
        assertEquals(60, a.active)
        assertEquals(0, a.credit)
        assertEquals(1L + 1536, a.spent(PLATINUM))
        val b = ready(Tier.O)
        b.start(false)
        repeat(480) { b.advance() }
        assertEquals(192, b.done)
        assertEquals(0L, b.advance())
        b.deliver(LiftProduct.IRON, 32)
        b.deliver(LiftProduct.NICKEL, 48)
        b.deliver(LiftProduct.COPPER, 16)
        assertEquals(0L, b.advance())
        b.deliver(LiftProduct.IRON, 32)
        assertTrue(b.advance() > 0)
        assertEquals(1, b.active)
        b.pause()
        b.retire()
        assertEquals(1L, b.lostTicks)
        assertEquals(1, b.lost)
        assertEquals(193, b.started)
        assertFalse(b.empty())
        for (key in LiftSupply.entries) if (b.balance(key) > 0) b.refund(key, b.balance(key))
        for (key in LiftProduct.entries) b.deliver(key, b.pending(key))
        assertTrue(b.empty())
        b.check()
    }

    @ParameterizedTest @EnumSource(Tier::class)
    fun mixedTransactionsAndRestores(tier: Tier) {
        val rng = Random(0x484c4c31L + tier.ordinal)
        var a = ready(tier)
        val p = a.price
        a.start(false)
        repeat(3000) { n ->
            if (rng.nextInt(37) == 0) a.pause()
            if (rng.nextInt(7) == 0) a.start(false)
            if (rng.nextInt(150) == 0 && a.mode == Mode.PAUSED) a.retire()
            if (rng.nextInt(15) == 0) a.limit(rng.nextInt(p.slots + 1))
            val mask = rng.nextInt(1 shl p.beams)
            val before = IntArray(p.slots) { a.progress(it) }
            val paid = a.runningEu
            val cost = a.advance(mask, rng.nextLong(353))
            assertEquals(cost, a.runningEu - paid)
            for (slot in 0 until p.slots) {
                val now = a.progress(slot)
                if (now != before[slot]) {
                    assertTrue((mask and (1 shl (slot % p.beams))) != 0)
                    assertEquals((before[slot] + 1) % 240, now)
                }
            }
            if (n % 13 == 0) {
                val key = LiftProduct.entries.random(kotlin.random.Random(n))
                val max = a.pending(key)
                if (max > 0) a.deliver(key, 1 + rng.nextLong(max))
            }
            if (n % 73 == 0) a = HelioliftAccount.load(p, a.save())
            assertEquals(a.grant, a.free + a.done + a.lost + a.active)
            assertEquals(a.packs * 60, a.credit + a.started)
            assertEquals(a.productionTicks, 240L * a.done + a.workAtRisk + a.lostTicks)
            for (key in LiftSupply.entries) assertEquals(a.imported(key), a.balance(key) + a.spent(key) + a.refunded(key))
            a.check()
        }
    }

    @Test fun archivedBillsKeepPartialBuildAndPerProjectRounding() {
        val p = HelioliftTariff.of(Tier.O)
        val h = HelioliftHistory()
        val partial = HelioliftAccount(p, p.quota)
        assertTrue(partial.upgrade(1))
        assertEquals(p.power, partial.advance())
        partial.pause()
        for (k in LiftSupply.entries) if (partial.balance(k) > 0) partial.refund(k, partial.balance(k))
        h.append(partial)
        for (slots in 25..26) {
            val a = ready(Tier.O, slots)
            assertTrue(a.start(false))
            a.advance()
            a.pause()
            a.retire()
            for (k in LiftSupply.entries) if (a.balance(k) > 0) a.refund(k, a.balance(k))
            h.append(a)
        }
        fun restore(tag: CompoundTag) = HelioliftHistory().apply { read(tag, p, 18, 0, 51, 69L) }
        val copy = restore(h.save())
        assertEquals(h.save(), copy.save())
        assertEquals(6L + 11L + 2L, copy.spent(SCHEELITE).longValueExact())
        assertEquals(p.powerBill(25) + p.powerBill(26) + p.power, copy.construction.longValueExact())
        val faults = listOf<CompoundTag.() -> Unit>(
            { putByteArray("SCHEELITE", byteArrayOf(18)) },
            { putByteArray("PLATINUM", byteArrayOf(2)) },
            { getLongArray("Builds")[0] = Long.MAX_VALUE },
            { getLongArray("Builds")[26]--; getLongArray("Builds")[27]++ },
            { getLongArray("Ranks")[3]--; getLongArray("Ranks")[2]++ },
            { putLongArray("Ranks", LongArray(1)) },
            { putByteArray("Construction", byteArrayOf(0)); putByteArray("EU", getByteArray("WATER").let {
                (java.math.BigInteger(it) * HelioliftTariff.UNIT.toBigInteger()).toByteArray()
            }) }
        )
        for (fault in faults) assertThrows(IllegalArgumentException::class.java) { restore(h.save().apply(fault)) }
    }

    @Test fun damagedAccountCannotBeLaunderedIntoFreshCredit() {
        val a = ready(Tier.AB)
        a.start(false)
        a.advance()
        val faults = listOf<CompoundTag.() -> Unit>(
            { remove("Received") }, { putIntArray("Slots", IntArray(1)) }, { putDouble("Control", 0.0) },
            { getLongArray("Control")[5] = 0 }, { getLongArray("Paid")[0] = Long.MAX_VALUE },
            { getLongArray("Received")[EU.ordinal] = -1 }, { getLongArray("Delivered")[1] = 1 },
            { getIntArray("Slots")[0] = 240 }, { getIntArray("Abandoned")[0] = -1 },
            { getIntArray("JobNumbers")[0] = 0 }, { getIntArray("JobNumbers")[1] = getIntArray("JobNumbers")[0] },
            { getLongArray("Control")[4] = (a.paidConstruction + a.price.power - 1) / a.price.power },
            { putString("Mode", "UNKNOWN") }, { getLongArray("Control")[2] = 97 }
        )
        for (fault in faults) {
            assertThrows(RuntimeException::class.java) { HelioliftAccount.load(a.price, a.save().apply(fault)) }
        }
        assertThrows(IllegalArgumentException::class.java) { a.deposit(EU, -1) }
        assertThrows(IllegalArgumentException::class.java) { a.tick(1, 256, 0, yes) }
    }
}
