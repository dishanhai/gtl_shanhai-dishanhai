package com.dishanhai.gt_shanhai.common.machine.heliolift

import net.minecraft.nbt.CompoundTag
import java.math.BigInteger

/** Compact retired projects without discarding their lifetime cost or turning it into a spendable balance. */
class HelioliftHistory {
    private val consumed = Array(LiftSupply.entries.size) { BigInteger.ZERO }
    // Bin 0 stopped before shell payment. Bin k+1 paid for the shell and exactly k slots.
    // A histogram keeps per-project rounding reproducible without keeping every old project.
    private var builds = LongArray(0)
    private var ranks = LongArray(0)
    var closed = 0L
        private set
    var paidTicks = 0L
        private set
    var lostTicks = 0L
        private set
    var computation = 0L
        private set
    var construction = BigInteger.ZERO
        private set

    fun spent(key: LiftSupply) = consumed[key.ordinal]

    fun append(a: HelioliftAccount) {
        require(a.mode == HelioliftAccount.Mode.PAUSED && a.empty())
        a.check()
        if (closed == 0L) {
            builds = LongArray(a.price.slots + 2)
            ranks = LongArray(a.price.ranks)
        }
        builds[if (a.built) a.unlocked + 1 else 0]++
        for (rank in ranks.indices) ranks[rank] += a.paidAt(rank)
        for (key in LiftSupply.entries) consumed[key.ordinal] += a.spent(key).toBigInteger()
        closed++
        construction += a.paidConstruction.toBigInteger()
        paidTicks += a.productionTicks
        lostTicks += a.lostTicks
        computation += a.computationSpent
    }

    fun save(): CompoundTag = CompoundTag().apply {
        putLong("Count", closed)
        putLong("Ticks", paidTicks)
        putLong("LostTicks", lostTicks)
        putLong("Computation", computation)
        putLongArray("Builds", builds.copyOf())
        putLongArray("Ranks", ranks.copyOf())
        putByteArray("Construction", construction.toByteArray())
        for (key in LiftSupply.entries) putByteArray(key.name, spent(key).toByteArray())
    }

    fun read(data: CompoundTag, price: HelioliftTariff, revision: Long, completed: Int, lost: Int, voided: Long) {
        fun number(key: String): BigInteger {
            val raw = data.getByteArray(key)
            require(raw.size in 1..16)
            return BigInteger(raw).also { require(it.signum() >= 0) }
        }
        closed = data.getLong("Count")
        paidTicks = data.getLong("Ticks")
        lostTicks = data.getLong("LostTicks")
        computation = data.getLong("Computation")
        construction = number("Construction")
        require(closed in 0..revision / 2)
        require(lostTicks in lost.toLong()..lost * (HelioliftTariff.DURATION - 1L))
        require(paidTicks == completed * HelioliftTariff.DURATION.toLong() + lostTicks)
        require(voided <= minOf(closed, (completed + lost).toLong()) * (HelioliftTariff.PACK - 1))
        builds = data.getLongArray("Builds").copyOf()
        ranks = data.getLongArray("Ranks").copyOf()
        require(builds.size == if (closed == 0L) 0 else price.slots + 2)
        require(ranks.size == if (closed == 0L) 0 else price.ranks)
        val maximumSlots = builds.indexOfLast { it > 0 } - 1
        require(ranks.indices.all { rank ->
            ranks[rank] in 0..paidTicks && (ranks[rank] == 0L || rank * price.beams < maximumSlots)
        })
        require(ranks.sum() == paidTicks)
        require(computation == 4L * (paidTicks - ranks.getOrElse(0) { 0L }))
        for (key in LiftSupply.entries) consumed[key.ordinal] = number(key.name)
        val water = spent(LiftSupply.WATER)
        require(water == ranks.indices.sumOf { ranks[it] * HelioliftTariff.weight(it) }.toBigInteger())
        require(spent(LiftSupply.EU) == construction + water * HelioliftTariff.UNIT.toBigInteger())
        val parts = installation(price)
        val packs = (completed + lost + voided) / HelioliftTariff.PACK
        for (key in LiftSupply.entries) {
            if (key == LiftSupply.EU || key == LiftSupply.WATER) continue
            val install = spent(key) - (if (price.service(key)) packs else 0L).toBigInteger()
            require(install == parts[key.ordinal])
        }
    }

    private fun installation(price: HelioliftTariff): Array<BigInteger> {
        var remaining = closed
        var minimum = BigInteger.ZERO
        var maximum = BigInteger.ZERO
        val parts = Array(consumed.size) { BigInteger.ZERO }
        for ((bin, count) in builds.withIndex()) {
            require(count in 0..remaining)
            if (count == 0L) continue
            remaining -= count
            val n = count.toBigInteger()
            val paid = if (bin == 0) 0L else price.powerBill(bin - 1)
            val ceiling = if (bin > price.slots) paid else price.powerBill(bin) - 1
            minimum += paid.toBigInteger() * n
            maximum += ceiling.toBigInteger() * n
            if (bin > 0) for (key in LiftSupply.entries)
                parts[key.ordinal] += price.installation(key, bin - 1).toBigInteger() * n
        }
        require(remaining == 0L && construction in minimum..maximum)
        return parts
    }
}
