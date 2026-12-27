package com.dishanhai.gt_shanhai.common.machine.heliolift

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftTariff.Companion.DURATION
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftTariff.Companion.PACK
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftTariff.Companion.SLOT_EU
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftTariff.Companion.UNIT
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftTariff.Companion.weight
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Limit
import net.minecraft.nbt.CompoundTag

/** A server-owned account. No ticking or independent inventory lives on the replaceable anchor. */
class HelioliftAccount(val price: HelioliftTariff, val grant: Int) {
    enum class Mode { PAUSED, UPGRADE, RUN, DRAIN }
    fun interface Compute { fun commit(exact: Long): Boolean }

    var mode = Mode.PAUSED
        private set
    var target = 0
        private set
    var cap = price.slots
        private set
    var paidConstruction = 0L
        private set
    val built get() = paidConstruction >= price.fabrication
    val unlocked get() = (maxOf(paidConstruction - price.fabrication, 0L) / SLOT_EU).toInt()
    val upgrading get() = target > unlocked
    var lastStep = 0L
        private set
    var started = 0
        private set
    // Rebuilt from the optional industrial ledger. Keep the original Control array byte-compatible.
    private var industrialStarts = 0
    val free get() = grant - started - industrialStarts
    fun reserveIndustrial(total: Int) {
        require(mode == Mode.PAUSED && active == 0 && !upgrading && total in industrialStarts..(grant - started))
        industrialStarts = total
    }
    val packs get() = (started + PACK - 1) / PACK
    val credit get() = packs * PACK - started

    private val received = LongArray(LiftSupply.entries.size)
    private val returned = LongArray(received.size)
    private val delivered = LongArray(LiftProduct.entries.size)
    private val work = IntArray(price.slots)
    // A job is identified by (project, generation, serial), never by its current beam mask.
    private val jobs = IntArray(price.slots)
    private val paid = LongArray(price.ranks)
    private val finished = IntArray(price.ranks)
    private val abandoned = IntArray(price.ranks)
    private val sunk = LongArray(price.ranks)
    private var resumeCursor = 0
    private var startBeam = 0
    val done get() = finished.sum()
    val lost get() = abandoned.sum()
    val active get() = started - done - lost
    val workAtRisk get() = work.sum()
    val productionTicks get() = paid.sum()
    val lostTicks get() = sunk.sum()
    val waterSpent get() = paid.indices.sumOf { paid[it] * weight(it) }
    val runningEu get() = waterSpent * UNIT
    val computationSpent get() = 4L * (paid.sum() - paid[0])
    private val selected = IntArray(price.slots)

    init {
        require(grant in 0..price.quota)
    }

    fun progress(slot: Int): Int = work[slot]
    fun jobNumber(slot: Int): Int = jobs[slot]
    internal fun paidAt(rank: Int) = paid[rank]
    fun exported(key: LiftProduct): Long = delivered[key.ordinal]
    fun pending(key: LiftProduct): Long = key.pieces.toLong() * done - exported(key)
    fun needsOutput(): Boolean = LiftProduct.entries.any { pending(it) > 0 }
    fun reserved(key: LiftProduct): Long = key.pieces.toLong() * active

    fun spent(key: LiftSupply): Long = when (key) {
        LiftSupply.EU -> paidConstruction + runningEu
        LiftSupply.WATER -> waterSpent
        else -> if (built) price.installation(key, unlocked) + (if (price.service(key)) packs else 0) else 0
    }

    fun imported(key: LiftSupply) = received[key.ordinal]
    fun refunded(key: LiftSupply) = returned[key.ordinal]
    fun balance(key: LiftSupply): Long = imported(key) - refunded(key) - spent(key)
    fun empty() = active == 0 && !needsOutput() && LiftSupply.entries.all { balance(it) == 0L }

    /** Never import speculative expansion materials. Leave room for at most two production waves of charges. */
    fun room(key: LiftSupply): Long {
        if (mode == Mode.PAUSED) return 0
        val build = mode == Mode.UPGRADE
        val limit = when (key) {
            // The last GT packet can exceed the residual bill. Never round the actual debit up.
            LiftSupply.EU -> price.power * 20
            LiftSupply.WATER -> if (build) 0L else price.waterRate * 20L
            else -> when {
                build -> price.installation(key, target) - (if (built) price.installation(key, unlocked) else 0L)
                mode == Mode.RUN && price.service(key) ->
                    minOf((price.slots * 2L + PACK - 1) / PACK, maxOf(0L, (free - credit + PACK - 1L) / PACK))
                else -> 0L
            }
        }
        return minOf(MAX_RECEIPTS - received[key.ordinal], maxOf(0L, limit - balance(key)))
    }

    fun deposit(key: LiftSupply, amount: Long) {
        require(amount > 0 && amount <= room(key))
        received[key.ordinal] += amount
    }

    fun refund(key: LiftSupply, amount: Long) {
        require(mode == Mode.PAUSED && amount > 0 && amount <= balance(key))
        returned[key.ordinal] += amount
    }

    fun deliver(key: LiftProduct, amount: Long) {
        require(amount > 0 && amount <= pending(key))
        delivered[key.ordinal] += amount
    }

    /** Target is the absolute slot count. Replaying a paid request cannot purchase another slot. */
    fun upgrade(to: Int): Boolean {
        if (mode != Mode.PAUSED || active != 0 || needsOutput() || free == 0) return false
        if (to <= unlocked || to > price.nextLimit(unlocked) || (upgrading && target != to)) return false
        target = to
        mode = Mode.UPGRADE
        return true
    }

    fun pause() { mode = Mode.PAUSED }

    fun start(drain: Boolean): Boolean {
        if (upgrading || unlocked == 0 || ((free == 0 || drain) && active == 0)) return false
        mode = if (drain) Mode.DRAIN else Mode.RUN
        return true
    }

    fun limit(value: Int) {
        require(value in 0..price.slots)
        cap = value
    }

    /** Must be explicitly confirmed outside this account. Costs and quota remain debited. */
    fun retire() {
        require(mode == Mode.PAUSED)
        for (i in work.indices) {
            if (work[i] == 0) continue
            val rank = i / price.beams
            sunk[rank] += work[i].toLong()
            abandoned[rank]++
            work[i] = 0
            jobs[i] = 0
        }
    }

    private fun chargeBuild(limits: MutableSet<Limit>?): Long {
        val next = if (built) unlocked + 1 else 0
        for (key in LiftSupply.entries) {
            if (key == LiftSupply.EU || key == LiftSupply.WATER) continue
            val required = price.installation(key, next) - (if (built) price.installation(key, unlocked) else 0)
            if (balance(key) < required) {
                limits?.add(Limit.BUILD_MATERIAL)
                return 0
            }
        }
        val draw = minOf(price.power, balance(LiftSupply.EU), price.powerBill(next) - paidConstruction)
        if (draw == 0L) limits?.add(Limit.EU)
        paidConstruction += draw
        if (unlocked == target) pause()
        return draw
    }

    /** Return actual EU spent. A failed computation reservation mutates no goods, work or credits. */
    fun tick(step: Long, mask: Int, available: Long, compute: Compute): Long =
        tickObserved(step, mask, available, null, compute)

    /** Collect only constraints encountered by this actual selection, never run a second simulation. */
    fun tickObserved(step: Long, mask: Int, available: Long, limits: MutableSet<Limit>?, compute: Compute): Long {
        require(mask in 0 until (1 shl price.beams) && available >= 0 && step in 1..MAX_RECEIPTS)
        if (step <= lastStep || mode == Mode.PAUSED) return 0
        if (mode == Mode.UPGRADE) {
            if (mask != (1 shl price.beams) - 1) {
                limits?.add(Limit.NEED_ALL_PATHS)
                return 0
            }
            val draw = chargeBuild(limits)
            if (draw > 0) lastStep = step
            return draw
        }
        if (mask == 0 || cap == 0) {
            limits?.add(if (mask == 0) Limit.NO_OPEN_PATH else Limit.CAP)
            return 0
        }
        val powerBudget = balance(LiftSupply.EU) / UNIT
        val waterBudget = balance(LiftSupply.WATER)
        val slots = unlocked
        val beams = price.beams
        var output = Int.MAX_VALUE
        for (product in LiftProduct.entries) {
            val left = 2L * price.slots * product.pieces - reserved(product) - pending(product)
            output = minOf(output, (left / product.pieces).toInt())
        }
        var portions = Long.MAX_VALUE
        for (key in LiftSupply.entries) if (price.service(key)) portions = minOf(portions, balance(key))
        val service = (credit + PACK * portions).coerceAtMost(price.quota.toLong()).toInt()
        val space = minOf(free, output, service)

        var count = 0
        var newStarts = 0
        var cw = 0L
        var spent = 0L
        var nextResume = resumeCursor
        var nextBeam = startBeam
        // Select existing work before considering free slots. Never relabel an expensive paid rank.
        for (pass in 0..1) {
            val fresh = pass == 1
            if (fresh && mode != Mode.RUN) break
            val probes = if (fresh) ((slots + beams - 1) / beams) * beams else slots
            for (index in 0 until probes) {
                val slot = if (fresh) index / beams * beams + (index + startBeam) % beams
                           else (resumeCursor + index) % slots
                if (slot >= slots || (work[slot] == 0) != fresh) continue
                val beam = slot % beams
                if (mask and (1 shl beam) == 0) {
                    if (!fresh) limits?.add(Limit.JOB_PATH)
                    continue
                }
                // Only report a cap or a full buffer if a real candidate was excluded.
                if (count == cap) {
                    limits?.add(Limit.CAP)
                    break
                }
                if (fresh && newStarts == space) {
                    if (space == free) limits?.add(Limit.QUOTA)
                    if (space == output) limits?.add(Limit.OUTPUT)
                    if (space == service) limits?.add(Limit.SERVICE)
                    break
                }
                val rank = slot / beams
                val price = weight(rank)
                val additional = if (rank == 0) 0L else 4L
                if (spent + price > powerBudget || spent + price > waterBudget || cw + additional > available) {
                    if (spent + price > powerBudget) limits?.add(Limit.EU)
                    if (spent + price > waterBudget) limits?.add(Limit.WATER)
                    if (cw + additional > available) limits?.add(Limit.CWU)
                    continue
                }
                selected[count++] = slot
                spent += price
                cw += additional
                if (fresh) {
                    newStarts++
                    nextBeam = (beam + 1) % beams
                } else nextResume = (slot + 1) % slots
            }
        }
        if (count == 0 || cw > 0 && !compute.commit(cw)) return 0
        lastStep = step
        resumeCursor = nextResume
        startBeam = nextBeam
        for (index in 0 until count) {
            val slot = selected[index]
            val rank = slot / beams
            if (work[slot] == 0) jobs[slot] = ++started
            paid[rank]++
            if (++work[slot] == DURATION) {
                work[slot] = 0
                jobs[slot] = 0
                finished[rank]++
            }
        }
        if (active == 0 && (mode == Mode.DRAIN || free == 0)) pause()
        return spent * UNIT
    }

    fun check() {
        require(paidConstruction in 0..price.powerBill(price.slots))
        require(started in 0..grant && free >= 0 && lastStep in 0..MAX_RECEIPTS)
        require(cap in 0..price.slots && target in unlocked..price.nextLimit(unlocked))
        require(if (upgrading) mode == Mode.UPGRADE || mode == Mode.PAUSED else mode != Mode.UPGRADE)
        require(unlocked > 0 || mode == Mode.UPGRADE || mode == Mode.PAUSED)
        require(upgrading || paidConstruction == 0L || paidConstruction == price.powerBill(unlocked))
        require(startBeam in 0 until price.beams && resumeCursor in 0 until maxOf(1, unlocked))
        require(work.indices.all { work[it] in 0 until DURATION && (it < unlocked || work[it] == 0) })
        val inFlight = HashSet<Int>()
        for (i in work.indices) {
            if (work[i] == 0) require(jobs[i] == 0)
            else require(jobs[i] in 1..started && inFlight.add(jobs[i]))
        }
        for (rank in paid.indices) {
            require(finished[rank] in 0..grant && abandoned[rank] in 0..grant)
            require(sunk[rank] in abandoned[rank].toLong()..abandoned[rank].toLong() * (DURATION - 1))
            val first = rank * price.beams
            val inProgress = (first until first + price.beams).sumOf { work[it] }
            require(paid[rank] == finished[rank].toLong() * DURATION + sunk[rank] + inProgress)
            require(first < unlocked || paid[rank] == 0L)
        }
        require(active == work.count { it > 0 } && (!upgrading || active == 0))
        require(started == done + lost + active && credit in 0 until PACK)
        require(mode != Mode.DRAIN || active > 0)
        require(mode != Mode.RUN || active > 0 || free > 0)
        require(!upgrading || (free > 0 && !needsOutput()))
        require(paidConstruction == 0L || target > 0)
        val minimumBuildSteps = (paidConstruction + price.power - 1) / price.power
        // A work step cannot also charge construction, or pay the same slot twice.
        val minimumWorkSteps = paid.indices.maxOf { rank ->
            val width = (unlocked - rank * price.beams).coerceIn(1, price.beams)
            (paid[rank] + width - 1) / width
        }
        require(lastStep >= minimumBuildSteps + minimumWorkSteps)
        for (key in LiftSupply.entries) {
            require(received[key.ordinal] in 0..MAX_RECEIPTS && returned[key.ordinal] in 0..received[key.ordinal])
            val limit = when (key) {
                LiftSupply.EU -> price.power * 20
                LiftSupply.WATER -> price.waterRate * 20L
                else -> {
                    val parts = if (upgrading) price.installation(key, target) -
                        (if (built) price.installation(key, unlocked) else 0L) else 0L
                    val refill = if (price.service(key) && unlocked > 0) (2L * price.slots + PACK - 1) / PACK else 0L
                    maxOf(parts, refill)
                }
            }
            require(balance(key) in 0..limit)
        }
        for (key in LiftProduct.entries) {
            require(exported(key) in 0..done.toLong() * key.pieces)
            require(pending(key) + reserved(key) <= 2L * price.slots * key.pieces)
        }
    }

    fun save(): CompoundTag {
        check()
        return CompoundTag().apply {
            putString("Mode", mode.name)
            putLongArray("Control", longArrayOf(grant.toLong(), target.toLong(), cap.toLong(), paidConstruction,
                lastStep, started.toLong(), resumeCursor.toLong(), startBeam.toLong()))
            putLongArray("Received", received.copyOf())
            putLongArray("Returned", returned.copyOf())
            putLongArray("Delivered", delivered.copyOf())
            putIntArray("Slots", work.copyOf())
            putIntArray("JobNumbers", jobs.copyOf())
            putLongArray("Paid", paid.copyOf())
            putIntArray("Finished", finished.copyOf())
            putIntArray("Abandoned", abandoned.copyOf())
            putLongArray("Sunk", sunk.copyOf())
        }
    }

    companion object {
        private const val MAX_RECEIPTS = 1L shl 60

        @JvmStatic @JvmOverloads
        fun load(price: HelioliftTariff, data: CompoundTag, industrial: Int = 0): HelioliftAccount {
            val header = data.getLongArray("Control")
            require(header.size == 8)
            val account = HelioliftAccount(price, Math.toIntExact(header[0]))
            fun ints(name: String, dest: IntArray) {
                val src = data.getIntArray(name)
                require(src.size == dest.size)
                src.copyInto(dest)
            }
            fun longs(name: String, dest: LongArray) {
                val src = data.getLongArray(name)
                require(src.size == dest.size)
                src.copyInto(dest)
            }
            account.apply {
                require(industrial in 0..grant)
                industrialStarts = industrial
                mode = Mode.valueOf(data.getString("Mode"))
                target = Math.toIntExact(header[1])
                cap = Math.toIntExact(header[2])
                paidConstruction = header[3]
                lastStep = header[4]
                started = Math.toIntExact(header[5])
                resumeCursor = Math.toIntExact(header[6])
                startBeam = Math.toIntExact(header[7])
                longs("Received", received)
                longs("Returned", returned)
                longs("Delivered", delivered)
                ints("Slots", work)
                ints("JobNumbers", jobs)
                longs("Paid", paid)
                ints("Finished", finished)
                ints("Abandoned", abandoned)
                longs("Sunk", sunk)
                check()
            }
            return account
        }
    }
}
