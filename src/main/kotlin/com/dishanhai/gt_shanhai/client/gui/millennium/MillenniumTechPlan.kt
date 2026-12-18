package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech.Node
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
        val work = record.work()
        if (work.busy()) return record.access() == "write" && work.id() == workId &&
            work.node() == target && work.command() == action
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

internal fun MillenniumTech.missingTicks(node: Node): Long =
    maxOf(0L, (node.cost() - points()).coerceAtLeast(0L) * MillenniumTech.TICKS_PER_POINT - carry())

/** Follow unfinished dependencies before suggesting unrelated nodes; only one recommendation. */
internal fun MillenniumTech.suggestion(target: String): Node? {
    val candidates = linkedSetOf<Node>()
    fun visit(id: String) {
        val node = MillenniumTech.node(id) ?: return
        if (has(id) || !candidates.add(node)) return
        node.prerequisites().forEach(::visit)
    }
    visit(target)
    MillenniumTech.nodes().forEach { visit(it.id()) }
    return candidates.firstOrNull { status(it.id()) == "ready" }
        ?: candidates.firstOrNull { status(it.id()) == "short" }
        ?: candidates.firstOrNull { node -> node.prerequisites().all(::has) }
}

/** Per-node comparison intentionally excludes unrelated research and tuning. */
internal enum class MillenniumMetric(val key: String, val unit: String, val read: (MillenniumTech) -> Long) {
    HELIUM("helium", "fluid", { it.fuel("helium").toLong() }),
    OXYGEN("oxygen", "fluid", { it.fuel("oxygen").toLong() }),
    GENERATION("generation", "cwu", { it.cwu(false) }),
    SYNTHESIS("synthesis", "cwu", { it.cwu(true) }),
    DEUTERIUM("deuterium", "ticks", { it.duration("deuterium").toLong() }),
    TRITIUM("tritium", "ticks", { it.duration("tritium").toLong() }),
    PLASMA("plasma", "fluid", { it.fuel("deuterium").toLong() });

    companion object {
        fun effect(id: String): Triple<MillenniumMetric, Long, Long>? {
            val before = MillenniumTech.before(id)
            val after = before.research(id)
            val metric = entries.firstOrNull { it.read(before) != it.read(after) } ?: return null
            return Triple(metric, metric.read(before), metric.read(after))
        }
    }
}
