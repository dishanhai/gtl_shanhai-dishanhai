package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumFuel
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech.Node
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Job
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Research
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Snapshot
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWork

internal fun MillenniumWork.command(): String? = when (state()) {
    "running", "offline" -> "pause"
    "paused", "material", "blocked" -> "resume"
    else -> null
}

/** The last known node status is not a live eligibility statement. */
internal fun Research?.techIssue(stale: Boolean): String? = when {
    stale -> "stale"
    this == null -> "refresh"
    access() == "damaged" -> "damaged"
    else -> null
}

/** One preview and one request at most, both scoped to this menu. Income never changes a quote. */
internal data class MillenniumProposal(val action: String, val target: String, val revision: Long, val workId: Long = 0) {
    fun available(sample: Snapshot) = action != "research" && action != "resume" ||
        sample.formed() && sample.enabled() && !sample.unloaded()

    fun valid(record: Research): Boolean {
        val tech = record.current()
        if (tech.revision() != revision) return false
        if (revision >= Long.MAX_VALUE - 1 && (action == "pause" || action == "research")) return false
        val work = record.work()
        if (work.busy()) return record.access() == "write" && work.id() == workId &&
            work.node() == target && (work.command() == action || work.state() == "material" && action == "pause")
        return when (action) {
            "bind" -> record.access() == "bind" && target.isEmpty()
            "research" -> record.access() == "write" && tech.status(target) == "ready"
            "tune" -> record.access() == "write" && tech.tune(target) !== tech
            else -> false
        }
    }
}

internal class MillenniumTechPlan {
    var quote: MillenniumProposal? = null
        private set
    var submitted: MillenniumProposal? = null
        private set
    var result = ""
        private set
    private var request = 0
    private var sentAt = 0L
    private var observedTick = 0L
    private var message: String? = null
    var pending = false
        private set
    val tracking get() = request > 0 || message != null

    /** Each outcome is announced once, even across a suspended or hidden frame. */
    fun takeMessage(): String? = message.also { message = null }

    private fun report(code: String, key: String = if (code == "success") code else "receipt.$code") {
        if (result == code) return
        result = code
        message = key
    }

    fun review(proposal: MillenniumProposal, record: Research) {
        if (!pending && proposal.valid(record)) {
            // A fresh review retires the previous request, including any delayed response.
            request = 0
            submitted = null
            quote = proposal
            result = ""
            message = null
        }
    }

    fun cancel() { quote = null }

    fun confirm(tick: Long, now: Long, send: (MillenniumProposal) -> Int) {
        val proposal = quote ?: return
        quote = null
        submitted = proposal
        request = send(proposal)
        pending = request > 0
        observedTick = tick
        sentAt = now
        if (!pending) report("unsent")
    }

    fun update(sample: Snapshot?, now: Long) {
        val record = sample?.research()
        val open = quote
        if (open != null && (sample == null || record == null || !open.valid(record) || !open.available(sample))) {
            val reason = record.techIssue(stale = record == null)
                ?: record?.access()?.takeIf { it == "read" || it == "unbound" }
                ?: "receipt.offline".takeIf { sample != null && !open.available(sample) }
            report("stale", reason ?: "receipt.stale")
            quote = null
        }
        if (request <= 0) return
        if (record != null && record.request() == request && record.result().isNotEmpty()) {
            report(record.result())
            // Admission releases the controls, but this same request carries the final receipt.
            if (record.result() != "accepted") request = 0
            pending = false
        } else if (pending && now - sentAt > 5_000L) {
            // A fresh archive permits a new review. Keep listening for the original receipt
            // until that review actually starts, even when the user has returned to Control.
            report("timeout")
            if (sample != null && sample.tick() > observedTick) pending = false
        }
    }
}

internal fun MillenniumTech.missingUnits(node: Node): Long =
    maxOf(0L, (node.cost() - points()).coerceAtLeast(0L) * MillenniumTech.UNITS_PER_POINT - carry())

/** Only offer the frontier. A completed sibling never substitutes for a missing prerequisite. */
internal fun MillenniumTech.suggestion(target: String, branch: Char = '*', cycle: Boolean = false): Node? {
    val nodes = MillenniumTech.nodes()
    val path = MillenniumTech.before(target).mask() or (MillenniumTech.node(target)?.bit() ?: 0)
    val start = if (cycle) nodes.indexOfFirst { it.id() == target } + 1 else 0
    var best: Node? = null
    var score = Int.MAX_VALUE
    for (i in nodes.indices) {
        val node = nodes[(start + i) % nodes.size]
        val id = node.id()
        if (branch != '*' && id[0] != branch) continue
        val priority = when (status(id)) {
            "ready" -> 0
            "short" -> 1
            "locked" -> if (node.prerequisites().all(::has)) 2 else continue
            else -> continue
        }
        // Keep an inspected dependency first, but allow repeated presses to cycle ready studies.
        val onPath = node.bit() and path != 0 && !(cycle && id == target && priority == 0)
        val rank = 2 * priority + if (onPath) 0 else 1
        if (rank < score) {
            best = node
            score = rank
            if (rank == 0) break
        }
    }
    return best
}

internal fun MillenniumTech.branchFocus(branch: Char, working: String?): String =
    working?.takeIf { it.firstOrNull() == branch }
        ?: suggestion(branch + "6", branch)?.id() ?: branch + if (has("x")) "6" else "4"

// The mB comparison excludes single-use rods and the two individual recovery studies.
internal val generalFuels = MillenniumFuel.ALL.filterNot { it.rod() || it.job() == "helium" || it.job() == "oxygen" }
    .groupBy { it.tier() }

internal fun MillenniumTech.tierAmount(tier: Int, batch: Job? = null): Long {
    val fuels = generalFuels.getValue(tier)
    if (batch != null && batch.mode() == 0 && batch.duration() > 0 && batch.progress() in 0..batch.duration()
        && MillenniumFuel.find(batch.id()) in fuels) {
        batch.millenniumPaidFuel()?.let { return it.amount() }
    }
    return fuel(fuels.first().job()).toLong()
}

/** Per-node comparison intentionally excludes unrelated research and tuning. */
internal enum class MillenniumMetric(val key: String, val unit: String, val read: (MillenniumTech) -> Long) {
    HELIUM("helium", "fluid", { it.fuel("helium").toLong() }),
    OXYGEN("oxygen", "fluid", { it.fuel("oxygen").toLong() }),
    GENERATION("generation", "cwu", { it.cwu(false) }),
    SYNTHESIS("synthesis", "cwu", { it.cwu(true) }),
    DEUTERIUM("deuterium", "ticks", { it.duration("deuterium").toLong() }),
    TRITIUM("tritium", "ticks", { it.duration("tritium").toLong() }),
    PLASMA("plasma", "fluid", { it.fuel("deuterium").toLong() }),
    CHAOS("chaos", "fluid", { it.fuel("chaos").toLong() });

    /** The paid recipe can predate the current rules. Only its own debit and duration override ratings. */
    fun readActive(tech: MillenniumTech, job: Job?): Long {
        if (job == null || job.duration() <= 0 || job.progress() !in 0..job.duration() || job.id().namespace != "gt_shanhai")
            return read(tech)
        val path = job.id().path
        val paid = when (this) {
            HELIUM, OXYGEN, CHAOS -> if (job.mode() == 0 && path == "millennium_generation/$key")
                job.millenniumPaidFuel()?.amount() else null
            DEUTERIUM, TRITIUM -> if (job.mode() == 1 && path == "millennium_synthesis/$key")
                job.duration().toLong() else null
            PLASMA -> if (job.mode() == 1 && (path == "millennium_synthesis/deuterium" ||
                path == "millennium_synthesis/tritium")) job.millenniumPaidFuel()?.amount() else null
            GENERATION, SYNTHESIS -> null
        }
        return paid ?: read(tech)
    }

    companion object {
        /** Reflect the inspected fork, or the only researched fork, even if it was taken out of order. */
        fun overview(branch: Char, selected: String, tech: MillenniumTech): MillenniumMetric? {
            if (branch !in "gcs") return null
            if (selected[0] == branch && selected.last() in "56") {
                if (branch == 'g') return CHAOS
                if (branch == 's') return PLASMA
            }
            val second = if (selected[0] == branch && selected.last() in "23") selected.last() == '3'
                else tech.has(branch + "3") && !tech.has(branch + "2")
            return when (branch) {
                'g' -> if (second) OXYGEN else HELIUM
                'c' -> if (second) SYNTHESIS else GENERATION
                else -> if (second) TRITIUM else DEUTERIUM
            }
        }

        fun effect(id: String): Triple<MillenniumMetric, Long, Long>? {
            val before = MillenniumTech.before(id)
            val after = before.research(id)
            val metric = entries.firstOrNull { it.read(before) != it.read(after) } ?: return null
            return Triple(metric, metric.read(before), metric.read(after))
        }
    }
}
