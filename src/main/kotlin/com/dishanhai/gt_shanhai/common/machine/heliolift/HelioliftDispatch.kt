package com.dishanhai.gt_shanhai.common.machine.heliolift

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftIndustrialTotals.add
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftIndustry.Job
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Station
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.*
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe.Family
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftTariff.Companion.PACK
import java.math.BigInteger

/** One server settlement. Select groups against one inventory snapshot, then reconcile actual receipts. */
internal class HelioliftDispatch private constructor(
    private val station: Station,
    private val mask: Int,
    private val link: HelioliftIndustrialLink,
    private val compute: HelioliftWork.Computation?,
    private val fence: Runnable
) {
    private val account = station.account
    private val state = station.industry
    private val tier = account.price.tier
    private val jobs = state.jobs()
    private val orders = state.plans.getValue(state.selected()).orders()
    private val counts = state.counts.getValue(state.selected())
    private val running = IntArray(orders.size)
    private val selected = ArrayList<Job>(jobs.size)
    private val bill = linkedMapOf<String, Long>()
    private val available = hashMapOf<String, Long>()
    private val samples = hashSetOf<String>()
    private val reserved = HashMap(state.outputs)
    private val stock = hashMapOf<String, Long>()
    private val registered = hashMapOf<String, Boolean>()
    private val unit = HelioliftEnergy.perSlot(tier, station.site.unified)
    private var paidLimit = 0
    private var computeLimit = 0
    private var slots = 0
    private var fresh = 0
    private var next = state.cursor
    private var resumed = 0
    private var touched = false
    private var shortage = ""
    private var partial: Map<String, Long>? = null

    private fun beforeMutation() {
        if (!touched) {
            fence.run()
            touched = true
        }
    }

    private fun blocked(reason: String): Boolean {
        if (shortage.isEmpty()) shortage = reason
        return false
    }

    private fun process() {
        if (mask == 0) { blocked("beam"); return }
        if (account.cap == 0) { blocked("cap"); return }
        if (compute == null) { blocked("cwu"); return }
        computeLimit = (compute.quote().coerceAtLeast(0) / CWU).coerceAtMost(account.cap.toLong()).toInt()
        if (computeLimit == 0) { blocked("cwu"); return }
        paidLimit = link.energy().max(BigInteger.ZERO).divide(unit).min(account.cap.toBigInteger()).toInt()
        if (paidLimit == 0) { blocked("energy"); return }

        // Even blocked jobs reserve their products and target counts. Their physical masks never move.
        val priority = ArrayList<Int>()
        val scheduling = ArrayList<Int>()
        for (offset in jobs.indices) {
            val index = (state.cursor + offset) % jobs.size
            val job = jobs[index]
            if (state.progress(job.first()) == 0) {
                if (state.mode() == Mode.RUN) {
                    if (orders[job.index()].policy() == Policy.PRIORITY) priority.add(index)
                    else scheduling.add(index)
                }
                continue
            }
            running[job.index()]++
            HelioliftIndustrialTotals.outputs(reserved, job.recipe(), 1)
            if (fits(job)) take(index)
        }
        resumed = selected.size
        // Re-rank after each selection. A co-product can reduce a different order's deficit.
        // A candidate is visited at most once, and stock is read once per distinct key.
        while (priority.isNotEmpty() && slots < minOf(paidLimit, computeLimit)) {
            val position = priority.indices.maxBy { i ->
                val job = jobs[priority[i]]
                deficit(orders[job.index()], job.recipe())
            }
            schedule(priority.removeAt(position))
        }
        for (index in scheduling) schedule(index)
        if (fresh == 0) partial?.let { acquire(it) }
        if (fresh > 0 && !acquire(bill)) {
            // A partial transfer is station-owned stock. It cannot stall already financed work.
            while (selected.size > resumed) slots -= selected.removeAt(selected.lastIndex).recipe().beams()
            fresh = 0
        }
        if (slots == 0) return
        val cost = unit * slots.toBigInteger()
        beforeMutation()
        if (!link.debit(cost)) { shortage = "energy"; return }
        if (!compute.commit(CWU * slots)) {
            link.refund(cost)
            shortage = "cwu"
            return
        }
        if (fresh > 0) {
            account.reserveIndustrial(state.started() + fresh)
            bill.forEach { (id, n) -> add(state.inputs, id, -n) }
            state.totals.packs += (bill[STABILIZER] ?: 0L).toInt()
        }
        state.totals.pay(slots, station.site.unified)
        selected.forEach(state::advance)
        state.cursor = next
        if (state.active() == 0 && (state.mode() == Mode.DRAIN || !state.canResume(account))) {
            state.pause()
            shortage = if (account.free == 0) "quota" else ""
        }
    }

    private fun schedule(index: Int) {
        val job = jobs[index]
        val recipe = job.recipe()
        val i = job.index()
        val order = orders[i]
        if (order.inventory()) {
            if (deficit(order, recipe) == 0L) return
        } else if (counts[i] + running[i] >= order.batches(recipe)) return
        if (fresh + recipe.beams() > account.free) { blocked("quota"); return }
        if (!fits(job) || !space(recipe) || !supply(recipe)) return
        HelioliftIndustrialTotals.outputs(reserved, recipe, 1)
        running[i]++
        take(index)
        fresh += recipe.beams()
    }

    private fun fits(job: Job): Boolean {
        val recipe = job.recipe()
        val after = slots + recipe.beams()
        return when {
            job.group().mask() and mask != job.group().mask() -> blocked("beam")
            after > account.cap -> blocked("cap")
            after > computeLimit -> blocked("cwu")
            after > paidLimit -> blocked("energy")
            !registered.getOrPut(recipe.id()) { recipe.outputs().all { link.registered(it.id(), it.fluid()) } } ->
                blocked("missing")
            else -> true
        }
    }

    private fun take(index: Int) {
        val job = jobs[index]
        selected.add(job)
        slots += job.recipe().beams()
        next = (index + 1) % jobs.size
    }

    private fun space(recipe: HelioliftRecipe): Boolean {
        val groups = HelioliftIndustry.capacity(recipe, account.unlocked, account.price.beams)
        for (product in recipe.outputs()) {
            if (reserved.getOrDefault(product.id(), 0L) > (groups - 1L) * product.amount()) return blocked("output")
        }
        return true
    }

    private fun deficit(order: Order, recipe: HelioliftRecipe): Long {
        val product = recipe.outputs()[order.product()]
        val key = product.id()
        val network = stock.getOrPut(key) { link.stock(key, product.fluid()) }
        if (network < 0) { blocked("stock"); return 0L }
        // Subtract in this order. A near-Long.MAX_VALUE stock plus reserved output must never wrap.
        val need = (order.target() - network).coerceAtLeast(0) - reserved.getOrDefault(key, 0L)
        return if (need <= 0) 0L else 1L + (need - 1) / product.amount()
    }

    private fun supply(recipe: HelioliftRecipe): Boolean {
        val extra = linkedMapOf(WATER to water(tier) * recipe.beams())
        val packs = (fresh + recipe.beams() + PACK - 1 - state.credit()) / PACK
        val more = packs - bill.getOrDefault(STABILIZER, 0L)
        if (more > 0) extra[STABILIZER] = more
        val calibrate = recipe.family() != Family.SEPARATION && recipe.id() !in state.totals.calibrations &&
            recipe.id() !in samples
        if (calibrate) {
            if (state.totals.coils == 0 && COIL !in bill) extra[COIL] = 1L
            if (recipe.family() == Family.RING && state.totals.rings == 0 && SYNC !in bill) extra[SYNC] = 1L
            extra[MATRIX] = 1L
            for (p in recipe.outputs()) extra[p.id()] = sample(p)
        }
        var short = false
        for ((key, n) in extra) {
            val need = n + bill.getOrDefault(key, 0L) - state.inputs.getOrDefault(key, 0L)
            if (need <= 0) continue
            val offered = available.getOrPut(key) {
                val fluid = HelioliftIndustry.MEDIA.getValue(key)
                if (link.registered(key, fluid)) link.available(key, fluid) else -1L
            }
            if (offered < need) {
                blocked(if (offered < 0) "input" else when (key) {
                    WATER -> "water"
                    STABILIZER -> "stabilizer"
                    COIL -> "coil"
                    MATRIX -> "matrix"
                    SYNC -> "sync"
                    else -> "sample"
                })
                if (offered <= 0) return false
                short = true
            }
        }
        if (short) {
            // Allow a network with a small AE energy buffer to finance even a full ring over several ticks.
            if (fresh == 0 && partial == null) partial = extra
            return false
        }
        if (calibrate) samples.add(recipe.id())
        HelioliftIndustrialTotals.merge(bill, extra)
        return true
    }

    private fun acquire(amounts: Map<String, Long>): Boolean {
        for ((key, total) in amounts) {
            val need = total - state.inputs.getOrDefault(key, 0L)
            if (need <= 0) continue
            val request = minOf(need, available.getValue(key), HelioliftLedger.LIMIT - state.received.getOrDefault(key, 0L))
            if (request <= 0) return blocked("input")
            beforeMutation()
            val n = link.extract(key, HelioliftIndustry.MEDIA.getValue(key), request)
            check(n in 0..request)
            add(state.received, key, n)
            add(state.inputs, key, n)
            if (n < need) return blocked("input")
        }
        return true
    }

    private fun deliver(goods: MutableMap<String, Long>, receipts: MutableMap<String, Long>) {
        for ((key, total) in goods.toMap()) {
            val fluid = HelioliftIndustry.MEDIA.getValue(key)
            if (!link.accepts(key, fluid, total)) { blocked("output"); continue }
            beforeMutation()
            val n = link.insert(key, fluid, total)
            check(n in 0..total)
            add(goods, key, -n)
            add(receipts, key, n)
            if (n < total) blocked("output")
        }
    }

    private fun settle(): Boolean {
        if (state.mode() != Mode.PAUSED) process()
        if (station.refund && state.mode() == Mode.PAUSED) deliver(state.inputs, state.returned)
        if (station.export) deliver(state.outputs, state.delivered)
        if (shortage.isEmpty() && !station.export && state.outputs.isNotEmpty()) shortage = "held"
        state.reason(shortage)
        return touched
    }

    companion object {
        @JvmStatic fun tick(station: Station, mask: Int, link: HelioliftIndustrialLink,
                            computation: HelioliftWork.Computation?, fence: Runnable): Boolean =
            HelioliftDispatch(station, mask, link, computation, fence).settle()
    }
}
