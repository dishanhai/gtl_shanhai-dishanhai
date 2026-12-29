package com.dishanhai.gt_shanhai.client.gui.starfall

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Action
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Program
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Target
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearPulse
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.Fate
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.Node
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.Notice
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.Phase
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.Plan
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea as Box
import net.minecraft.network.chat.Component

internal fun StarfallScreen.showDetails() {
    inspected = true
    requestedFocus = "drawer.back"
}

internal fun StarfallScreen.backKey(box: Box) =
    key("drawer.back", box, ui("back"), icon = "back") {
        inspected = false
        requestedFocus = when (page) {
            Page.MAP -> "node.$system"
            Page.RESEARCH -> "tech.$tech"
            Page.RESULTS -> "loot"
        }
    }

private fun Node.status(): Component {
    if (!known()) return ui("unseen")
    if (fate() != Fate.NORMAL) return tr(fate().key())
    val labels = buildList {
        if (locked()) add(ui("occupied"))
        if (crisis()) add(ui("crisis"))
        if (fleet()) add(ui("fleet"))
        if (sealed()) add(ui("sealed"))
        if (storm() > 0) add(ui("storm", storm()))
    }
    if (labels.isEmpty()) return ui("quiet")
    val line = Component.empty()
    labels.forEachIndexed { i, v -> if (i != 0) line.append(" · "); line.append(v) }
    return line
}

private fun Node.defense() = ui("defenses", rings(), intact(), planets())

private fun Node.crisisHelp(): Component {
    val seal = tr(Program.ISOLATE.key())
    val storm = tr(Program.STORM.key())
    val help = if (intact() > 0) ui("crisis.help", seal, tr(Program.SHIELD.key()), storm)
        else ui("crisis.system", seal, storm)
    if (fleet()) help.append(" ").append(ui("crisis.shock", tr(Program.SHOCK.key())))
    return help
}

internal fun StarfallScreen.archiveHint(): Component = when (live.archiveBlocked()) {
    Notice.NONE -> ui("archive.info")
    Notice.FINISH -> ui("archive.survey", StarfallOrder.SYSTEMS)
    Notice.BUSY -> ui("archive.busy")
    else -> tr(live.archiveBlocked().key())
}

internal fun StarfallScreen.buildMap() {
    val d = layout
    draft.activePlan?.let { return buildFlight(it) }
    val known = draft.surveyed
    val crisis = draft.surveyCrisis
    if (!d.drawer || !inspected) {
        paint {
            val bar = d.mapTitle
            label(bar.column(0, 2), ui("sector", live.sector()), text, Role.TITLE, 14)
            label(bar.column(1, 2), ui("surveyed", known, StarfallOrder.SYSTEMS), muted, Role.LABEL, 10, 2)
            StarfallSky.sector(g, d, live, system, draft.targets, time, high)
        }
        live.nodes().forEach { n ->
            val name = literal(nodeId(live.sector(), n.id()))
            val hint = name.copy().append(" · ").append(n.status())
            if (n.known()) hint.append("\n").append(n.defense())
            if (n.locked() && draft.remoteOrder(n.id()) != null) hint.append("\n").append(ui("recall.hint"))
            if (n == crisis) hint.append("\n").append(n.crisisHelp())
            key("node.${n.id()}", d.node(n.id()), name, Face.NODE, selected = n.id() == system, hint = hint) {
                system = n.id()
                if (d.drawer) showDetails()
            }
        }
        key("spectrum", d.tools.column(0, 2), ui("spectrum", spectrum(live.spectrum())), icon = "system",
            enabled = draft.planning, hint = ui("spectra.info")) { open(Sheet.SPECTRUM) }
        if (!draft.chartComplete) key("survey", d.tools.column(1, 2), ui("survey"), icon = "observe",
            enabled = draft.canSurvey,
            hint = if (crisis != null) crisis.crisisHelp()
                else if (draft.reserved) tr(Notice.BUSY.key())
                else ui("survey.info", quantity(StarfallView.EU), quantity(StarfallView.CWU))) {
            send(Action.SURVEY)
        } else key("archive", d.tools.column(1, 2), ui("archive"), icon = "data",
            enabled = draft.canArchive, hint = archiveHint()) {
            open(Sheet.ARCHIVE)
        }
    }
    if (!d.drawer || inspected) buildTarget()
    val action = d.actions
    val split = if (d.drawer) 3 else 2
    if (d.drawer) {
        if (inspected) backKey(action.column(0, split))
        else key("details", action.column(0, split), ui("inspect"), icon = "target", run = ::showDetails)
    }
    key("clear", action.column(split - 2, split), ui("clear"), enabled = draft.targets.isNotEmpty() && draft.planning) {
        draft.clear()
    }
    key("preview", action.column(split - 1, split), ui("preview"), Face.PRIMARY,
        enabled = draft.planning && draft.targets.isNotEmpty(),
        hint = if (draft.targets.isEmpty()) ui("choose") else null) { send(Action.PREVIEW) }
}

private fun StarfallScreen.buildTarget() {
    val n = live.nodes().firstOrNull { it.id() == system } ?: return
    val b = layout.inner
    val status = n.status()
    val program = draft.program
    val systemName = nodeId(live.sector(), n.id())
    val cap = ui("capacity", draft.targets.size, draft.limit)
    val chosen = draft.targets.joinToString(" · ") { address(live.sector(), it) }
    val picker = layout.targetPicker
    val selector = layout.targetRow
    val footer = layout.selectionTop
    val remote = draft.remoteOrder(n.id())
    val showRange = draft.spread && remote == null
    paint {
        label(b.strip(0, 21).column(0, 2), literal(systemName), text, Role.TITLE, 15)
        if (n.known()) label(b.strip(0, 21).column(1, 2), ui("type", spectrum(n.spectrum())), accent, Role.ACTION, 11, 2)
        if (n.known()) label(b.strip(23, 16), n.defense(), muted, Role.BODY, 11)
        else label(b.strip(23, 16), ui("survey.first"), muted, Role.LABEL, 10)
        label(b.strip(40, 15), status, if (n.crisis() || n.locked()) amber else lilac, Role.LABEL)
        rule(b.x, b.y + 58, b.width)
        pair(b.strip(picker - 17, 15), ui("program"), cap)
        val hintY = if (showRange) selector.bottom + 28 else selector.bottom + 5
        if (hintY < b.y + footer - 8) paragraph(Box(b.x, hintY, b.width, b.y + footer - hintY - 2),
            when {
                !n.known() -> ui("survey.first")
                remote != null -> ui("recall.hint")
                n.locked() -> ui("occupied")
                n.fate() != Fate.NORMAL -> ui("finished")
                n == draft.surveyCrisis && draft.targets.isEmpty() -> n.crisisHelp()
                !program.planetary() && Target(n.id(), -1) !in draft.targets && draft.targets.size < draft.limit &&
                    draft.planning && !draft.available(Target(n.id(), -1)) -> tr(StarfallView.Notice.UNAVAILABLE.key())
                draft.targets.size >= draft.limit -> ui("full")
                else -> tr(program.key() + ".desc")
            }, muted, 10, true)
        rule(b.x, b.y + footer, b.width)
        label(b.strip(footer + 3, 16), ui("selection"), muted, Role.LABEL)
        label(b.strip(footer + 20, 18), if (chosen.isEmpty()) ui("choose") else literal(chosen),
            if (chosen.isNotEmpty()) text else muted, Role.BODY, 11)
    }
    key("program", b.strip(picker, 26), tr(program.key()), icon = "parameters",
        enabled = draft.planning, hint = ui("switch", tr(program.key() + ".desc"))) { open(Sheet.PROGRAM) }
    if (remote != null) {
        key("recall", selector, ui("recall"), icon = "warning", hint = ui("recall.hint")) {
            if (system == remote.system && draft.reviewRecall(remote)) open(Sheet.RECALL)
        }
    } else if (n.known() && program.planetary()) {
        for (index in 0 until n.planets()) {
            val target = Target(n.id(), index)
            val tag = when {
                n.broken() and (1 shl index) != 0 -> "broken"
                n.protectedMask() and (1 shl index) != 0 -> "protected"
                n.fate() != Fate.NORMAL -> "finished"
                n.locked() -> "occupied"
                target in draft.targets -> "unlock"
                draft.targets.size >= draft.limit -> "full"
                else -> "lock"
            }
            key("planet.$index", selector.column(index, n.planets(), 3), literal("P${index + 1}"),
                selected = target in draft.targets, enabled = draft.available(target),
                hint = literal(address(live.sector(), target)).append(" · ").append(ui(tag))) { draft.toggle(target) }
        }
    } else {
        val t = Target(n.id(), -1)
        key("system", selector, ui(if (!n.known()) "unseen" else if (t in draft.targets) "unlock" else "lock.system"),
            icon = "target", selected = t in draft.targets, enabled = draft.available(t)) { draft.toggle(t) }
    }
    if (showRange) {
        val range = layout.rangeRow
        paint { label(range.copy(x = range.x + 28, width = range.width - 56),
            ui("range", draft.range, draft.maxRange), accent, Role.LABEL, 10, 1) }
        key("minus", range.copy(width = 24), literal("−"), enabled = draft.planning && draft.range > 0,
            hint = ui("range.less")) { draft.changeRange(draft.range - 1) }
        key("plus", range.copy(x = range.right - 24, width = 24), literal("+"),
            enabled = draft.planning && draft.range < draft.maxRange, hint = ui("range.more")) {
            draft.changeRange(draft.range + 1)
        }
    }
}

private fun StarfallScreen.buildFlight(plan: Plan) {
    val d = layout
    val phase = live.phase()
    val charging = phase == Phase.CHARGING || phase == Phase.PAUSED
    val progress = if (charging) live.charged() else live.pulseTick()
    val total = if (charging) plan.ticks() else StarfallSpearPulse.DURATION_TICKS
    val bar = if (d.drawer) d.body else d.map
    val image = bar.inset(6)
    paint {
        label(image.strip(0, 22), tr(plan.program().key()), text, Role.TITLE, 15)
        val area = image.strip(23, image.height - 81)
        StarfallSky.impact(g, area, plan.program(), null, 0.0, high, time)
        val y = image.height - 56
        pair(image.strip(y, 17), tr(phase.key()), ui("progress", quantity(progress), quantity(total)))
        rule(image.x, image.y + y + 20, image.width)
        val extent = (image.width.toLong() * progress / total.coerceAtLeast(1)).toInt().coerceIn(0, image.width)
        if (extent > 0) g.fill(image.x, image.y + y + 19, image.x + extent, image.y + y + 22, accent)
        paragraph(image.strip(y + 27, 29), ui(if (phase == Phase.TRANSIT) "transit" else "abort.hint"), muted, 10)
    }
    if (!d.drawer) displayCosts(d.inner, plan)
    key("details", d.flightDetails, ui("details"), hint = ui("active")) { open(Sheet.RECEIPT) }
    val pause = phase != Phase.PAUSED
    key("pause", d.flightPause, ui(if (pause) "pause" else "resume"), Face.PRIMARY,
        enabled = draft.editable && charging) { send(if (pause) Action.PAUSE else Action.RESUME) }
    key("abort", d.flightAbort, ui("abort"), enabled = draft.canCancel, hint = ui("abort.hint")) {
        open(Sheet.ABORT)
    }
}
