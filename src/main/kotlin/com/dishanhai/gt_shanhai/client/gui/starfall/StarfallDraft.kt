package com.dishanhai.gt_shanhai.client.gui.starfall

import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Action
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Program
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Target
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearPulse
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.Notice
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.Phase
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.Tech

/** Confirmation always names the group and snapshot the operator actually inspected. */
internal data class RemoteStrike(val system: Int, val mask: Int, val sector: Int, val session: Long,
                                 val revision: Long, val serial: Long) {
    val systems get() = (0 until StarfallOrder.SYSTEMS).filter { mask and (1 shl it) != 0 }
}

/** Client intentions only. A quote is never inferred from an arbitrary IDLE snapshot. */
internal class StarfallDraft(initial: StarfallView) {
    var view = initial
        private set
    var program = Program.CRACK
        private set
    var range = 0
        private set
    private val selection = linkedSetOf<Target>()
    val targets: Set<Target> get() = selection
    var pending: StarfallOrder? = null
        private set
    var recall: RemoteStrike? = null
        private set
    private var replyPage: Page? = null
    private var quotedRevision: Long? = null
    val quoted get() = quotedRevision == view.revision() && view.phase() == Phase.IDLE && view.notice() == Notice.PREVIEW &&
        view.plan()?.let { it.program() == program && it.range() == range && it.targets() == selection.toList() } == true
    val canFire get() = quoted && view.formed() && view.linked() && view.blocked() == Notice.NONE && editable
    val editable get() = view.editable() && pending == null
    val planning get() = editable && view.phase() == Phase.IDLE
    val reserved get() = view.nodes().any { it.locked() }
    val surveyed get() = view.nodes().count { it.known() }
    val chartComplete get() = surveyed == StarfallOrder.SYSTEMS
    val surveyCrisis get() = if (chartComplete) null else view.nodes().firstOrNull { it.id() == 0 && it.crisis() }
    val canSurvey get() = planning && !chartComplete && surveyCrisis == null && !reserved
    // Another spear may be cooling after all its targets have already been released.
    val canArchive get() = planning && view.archiveBlocked() == Notice.NONE
    val impacted get() = view.phase() == Phase.TRANSIT && view.pulseTick() >= StarfallSpearPulse.IMPACT_TICK &&
        view.receipt() != null && view.receipt() == view.plan()
    val activePlan get() = when (view.phase()) {
        Phase.CHARGING, Phase.PAUSED, Phase.PULSE -> view.plan()
        Phase.TRANSIT -> if (impacted) null else view.plan()
        else -> null
    }
    val canCancel get() = editable && when (view.phase()) {
        Phase.CHARGING, Phase.PAUSED -> true
        Phase.PULSE -> view.pulseTick() < StarfallSpearPulse.GATE_TICK
        else -> false
    }
    val limit get() = if (program.planetary()) view.planetLimit() else view.systemLimit()
    val spread get() = !program.planetary() && !program.terminal()
    val maxRange get() = if (spread) view.research().firstOrNull { it.tech() == Tech.RANGE }?.level() ?: 0 else 0

    /** Job supply and the last acknowledged user action are independent server readings. */
    fun priorityNotice(page: Page): Notice =
        if (pending == null && replyPage == page && view.notice() != Notice.NONE) view.notice() else view.blocked()

    /** Only the server can offer an order. A local lock alone never grants a recall. */
    fun remoteOrder(system: Int): RemoteStrike? {
        if (!planning || system !in 0 until StarfallOrder.SYSTEMS) return null
        val locks = view.remoteLocks()
        val mask = locks.singleOrNull { it and (1 shl system) != 0 } ?: return null
        if (mask !in 1 until (1 shl StarfallOrder.SYSTEMS) || locks.count { it and mask != 0 } != 1) return null
        val order = RemoteStrike(system, mask, view.sector(), view.session(), view.revision(), view.serial())
        return order.takeIf { it.systems.all { id ->
            view.nodes().any { node -> node.id() == id && node.known() && node.locked() }
        } }
    }

    fun reviewRecall(order: RemoteStrike): Boolean {
        if (recall != null || remoteOrder(order.system) != order) return false
        recall = order
        return true
    }

    fun dismissRecall() { recall = null }

    fun prerequisite(p: Program): Tech? {
        val tech = when (p) {
            Program.STRANGE -> Tech.SUPERNOVA
            Program.SACRIFICE -> Tech.SHROUD
            else -> return null
        }
        return tech.takeUnless { view.research().any { r -> r.tech() == tech && r.level() > 0 } }
    }

    fun changeProgram(next: Program) {
        if (!planning || next == program || prerequisite(next) != null) return
        if (program.planetary() != next.planetary()) selection.clear()
        program = next
        selection.removeAll { !selectable(it) }
        range = minOf(range, maxRange)
        quotedRevision = null
    }

    fun changeRange(next: Int) {
        if (!planning || next !in 0..maxRange || range == next) return
        range = next
        quotedRevision = null
    }

    fun clear() {
        dismissRecall()
        quotedRevision = null
        selection.clear()
    }

    private fun selectable(target: Target): Boolean {
        val node = view.nodes().firstOrNull { it.id() == target.system() } ?: return false
        if (!target.valid() || !node.known() || node.locked() || node.fate() != StarfallView.Fate.NORMAL) return false
        if (!program.planetary()) return target.planet() == -1 && when (program) {
            Program.ISOLATE -> !node.sealed()
            Program.SHOCK -> node.fleet()
            else -> true
        }
        val p = target.planet()
        return p in 0 until node.planets() && ((node.broken() or node.protectedMask()) and (1 shl p)) == 0
    }

    fun available(target: Target) = planning && (target in selection ||
        selection.size < limit && selectable(target))

    fun toggle(target: Target) {
        if (!available(target)) return
        if (!selection.remove(target)) selection.add(target)
        quotedRevision = null
    }

    fun request(action: Action, value: Int = 0): StarfallOrder? {
        if (!editable || recall != null && action != Action.RECALL) return null
        when (action) {
            Action.RECALL -> {
                val reviewed = recall ?: return null
                if (value != reviewed.mask || remoteOrder(reviewed.system) != reviewed) return null
                dismissRecall()
            }
            Action.SURVEY -> if (!canSurvey) return null
            Action.ARCHIVE -> if (!canArchive) return null
            Action.PREVIEW -> if (!planning || selection.isEmpty() || selection.size > limit ||
                selection.any { !selectable(it) }) return null
            Action.FIRE -> if (!canFire) return null
            Action.PAUSE -> if (view.phase() != Phase.CHARGING) return null
            Action.RESUME -> if (view.phase() != Phase.PAUSED) return null
            Action.CANCEL -> if (!canCancel) return null
            Action.CLOSE -> return null
            else -> Unit
        }
        val next = if (action == Action.PREVIEW || action == Action.FIRE)
            StarfallOrder(action, value, program, range, selection.toList()) else StarfallOrder(action, value)
        pending = next
        quotedRevision = null
        return next
    }

    /** Unsolicited snapshots update the readings but cannot settle a pending command. */
    fun accept(next: StarfallView): Boolean {
        val old = view
        if (next.session() != old.session() || next.console() != old.console() ||
            next.serial() < old.serial() || next.revision() < old.revision()) return false
        val response = pending?.takeIf { next.serial() > old.serial() }
        if (next.serial() != old.serial() || next.notice() != old.notice() || next.sector() != old.sector()) {
            replyPage = when (response?.action()) {
                Action.CLAIM -> Page.RESULTS
                Action.RESEARCH -> Page.RESEARCH
                Action.RECALL -> Page.MAP
                else -> null
            }
        }
        view = next
        if (response != null) pending = null
        recall = recall?.takeIf { remoteOrder(it.system) == it }
        if (next.sector() != old.sector() || next.phase() != Phase.IDLE) clear()
        else {
            if (selection.removeAll { !selectable(it) }) quotedRevision = null
            range = minOf(range, maxRange)
            if (next.plan() != old.plan() || next.revision() != old.revision() ||
                next.notice() != Notice.PREVIEW || !next.editable())
                quotedRevision = null
            if (response?.action() == Action.PREVIEW && next.plan() != null &&
                next.notice() == Notice.PREVIEW && next.editable()) quotedRevision = next.revision()
        }
        return true
    }
}
