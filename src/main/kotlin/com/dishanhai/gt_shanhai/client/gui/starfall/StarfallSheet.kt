package com.dishanhai.gt_shanhai.client.gui.starfall

import com.dishanhai.gt_shanhai.client.gui.millennium.plate
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Action
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Program
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.Notice
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.Plan
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea as Box
import net.minecraft.network.chat.Component

private fun StarfallScreen.flightDetails() = page == Page.MAP && sheet == Sheet.RECEIPT
private fun StarfallScreen.sheetPlan() = when {
    flightDetails() -> draft.activePlan
    sheet == Sheet.RECEIPT -> live.receipt()
    else -> live.plan()
}
private fun StarfallScreen.caption() = when (sheet) {
    Sheet.PROGRAM -> ui("program")
    Sheet.SPECTRUM -> ui("spectra")
    Sheet.QUOTE -> ui("quote")
    Sheet.FIRE -> ui("fire")
    Sheet.ABORT -> ui("abort")
    Sheet.RECALL -> ui("recall")
    Sheet.ARCHIVE -> ui("archive")
    Sheet.RECEIPT -> ui(if (flightDetails()) "active" else "last")
    null -> Component.empty()
}

private fun StarfallScreen.warning() = when (sheet) {
    Sheet.ARCHIVE -> archiveHint()
    Sheet.ABORT -> ui("abort.info")
    Sheet.RECALL -> ui(if (draft.recall == null) "recall.changed" else "recall.info")
    Sheet.FIRE -> ui("fire.info")
    Sheet.QUOTE -> if (live.blocked() != Notice.NONE) tr(live.blocked().key()) else ui("quote.info")
    Sheet.RECEIPT -> ui(if (flightDetails()) "flight.info" else "receipt.info")
    Sheet.SPECTRUM -> ui("spectra.info")
    else -> ui("program.info")
}

internal fun StarfallScreen.sheetNarration(): Component {
    val text = caption().append(" · ").append(warning())
    if (sheet == Sheet.RECALL) draft.recall?.let { order ->
        text.append(" · ").append(ui("recall.systems", order.systems.size))
        for (id in order.systems) text.append(" · ").append(nodeId(order.sector, id))
    }
    if (sheet == Sheet.QUOTE || sheet == Sheet.FIRE || sheet == Sheet.RECEIPT) {
        val plan = sheetPlan() ?: return text
        text.append(" · ").append(tr(plan.program().key())).append(" · ").append(tr(plan.program().key() + ".desc"))
        text.append(" · ").append(ui("matter")).append(" ").append(quantity(plan.matter()))
        text.append(" · ").append(ui("spacetime")).append(" ").append(quantity(plan.spacetime())).append(" mB")
        text.append(" · ").append(ui("plasma")).append(" ").append(quantity(plan.plasma())).append(" mB")
        text.append(" · ").append(quantity(plan.energy())).append(" EU · ").append(quantity(plan.computation())).append(" CWU")
        for (h in plan.hits()) text.append(" · ").append(address(live.sector(), h.target())).append(" ")
            .append(h.outcome(sheet != Sheet.RECEIPT || flightDetails()))
    }
    return text
}

internal fun StarfallScreen.buildSheet() {
    val d = layout
    val brief = sheet == Sheet.ARCHIVE || sheet == Sheet.ABORT
    val body = if (brief) d.warningPrompt else d.prompt
    val actions = if (brief) d.warningDecision else d.decision
    val danger = sheet == Sheet.FIRE || sheet == Sheet.RECALL || brief
    val panel = if (brief) d.warningSheet else d.sheet
    paint {
        panel.plate(g, plate, if (danger) amber else line)
        val head = panel.inset(12).strip(0, 24)
        icon(if (danger) "warning" else "target", head.copy(width = 18), if (danger) amber else accent)
        label(head.copy(x = head.x + 25, width = head.width - 25), caption(),
            if (danger) amber else text, Role.TITLE, 16)
        rule(head.x, head.bottom + 3, head.width)
    }
    when (sheet) {
        Sheet.PROGRAM -> {
            key("dismiss", actions.column(0, 3), ui("back"), icon = "back", run = ::dismiss)
            paint { paragraph(actions.copy(x = actions.column(1, 3).x, width = actions.right - actions.column(1, 3).x),
                warning(), muted, 10, true) }
            Program.entries.forEach { program ->
                val required = draft.prerequisite(program)
                val kind = when {
                    program.planetary() -> "planet"
                    program.terminal() -> "terminal"
                    else -> "system"
                }
                key("program.${program.ordinal}", d.program(program.ordinal), tr(program.key()), Face.OPTION,
                    if (program.planetary()) "orbit" else if (program.terminal()) "warning" else "system",
                    selected = draft.program == program, enabled = draft.planning && required == null,
                    hint = tr(program.key() + ".desc"),
                    sub = if (required == null) ui(kind) else ui("requires", tr(required.key()))) {
                    draft.changeProgram(program)
                    dismiss()
                }
            }
        }
        Sheet.SPECTRUM -> {
            key("dismiss", actions.column(0, 3), ui("back"), icon = "back", run = ::dismiss)
            paint {
                paragraph(body.strip(0, 50), warning(), muted, 11, true)
                label(body.strip(180, 25), ui("spectrum", spectrum(live.spectrum())), text, Role.ACTION, 13, 1)
            }
            for (i in StarfallView.SPECTRA.indices) {
                val row = body.strip(64 + i / 4 * 51, 45)
                key("spectrum.$i", row.column(i % 4, if (i < 4) 4 else 3), ui("type", spectrum(i)),
                    selected = i == live.spectrum(), enabled = draft.planning) {
                    if (i == live.spectrum()) dismiss() else send(Action.SPECTRUM, i)
                }
            }
        }
        Sheet.RECALL -> {
            key("dismiss", actions.column(0, 2), ui("back"), icon = "back", run = ::dismiss)
            val order = draft.recall
            if (order == null) {
                paint { paragraph(body, ui("recall.changed"), amber, 13, true) }
                return
            }
            val systems = order.systems
            val names = systems.map { literal(nodeId(order.sector, it)) }
            paint {
                label(d.recallTitle, ui("recall.systems", names.size), text, Role.ACTION, 13)
                for ((index, name) in names.withIndex()) {
                    val slot = d.recallSystem(index, names.size)
                    val selected = systems[index] == order.system
                    slot.plate(g, deep, if (selected) amber else line)
                    label(slot.inset(4), name, if (selected) amber else text, Role.ACTION, 12, 1)
                }
                paragraph(d.recallWarning, ui("recall.info"), amber, 12, true)
            }
            key("confirm", actions.column(1, 2), ui("recall.confirm"), Face.DANGER) {
                if (order == draft.recall && system == order.system) send(Action.RECALL, order.mask)
            }
        }
        Sheet.ABORT, Sheet.ARCHIVE -> {
            val abort = sheet == Sheet.ABORT
            paint {
                val title = if (abort) live.plan()?.let { tr(it.program().key()) } ?: tr(live.phase().key())
                    else ui("sector", live.sector())
                label(body.strip(0, 20), title, text, Role.TITLE, 15)
                paragraph(body.strip(24, body.height - 44), warning(), amber, 12, true)
                label(body.strip(body.height - 16, 16),
                    if (abort) tr(live.phase().key()) else ui("points", quantity(live.points())), muted)
            }
            key("dismiss", actions.column(0, 2), ui("return"), icon = "back", run = ::dismiss)
            key("confirm", actions.column(1, 2), ui(if (abort) "abort.confirm" else "archive.confirm"),
                Face.DANGER, enabled = if (abort) draft.canCancel else draft.canArchive) {
                send(if (abort) Action.CANCEL else Action.ARCHIVE)
            }
        }
        Sheet.QUOTE, Sheet.FIRE, Sheet.RECEIPT -> {
            val p = sheetPlan()
            val compact = d.compact
            val quote = sheet == Sheet.QUOTE
            val report = sheet == Sheet.RECEIPT
            val n = (if (compact) 2 else 1) + if (report) 0 else 1
            key("dismiss", actions.column(if (danger) n - 1 else 0, n), ui(if (report || quote) "back" else "return"),
                icon = "back", run = ::dismiss)
            if (p == null) {
                paint { paragraph(body, ui("expired"), amber) }
                return
            }
            if (compact) key("switch.detail", actions.column(1, n),
                ui(if (reportPage == 0) "affected" else "cost")) { reportPage = 1 - reportPage }
            val forecast = !report || flightDetails()
            val heading = tr(p.program().key()).append(" · ").append(ui("impact.count", p.hits().size, p.range()))
            val effects = tr(p.program().key() + ".desc")
            val showWarning = danger || quote && live.blocked() != Notice.NONE
            val note = warning()
            val details = body.strip(if (danger) 54 else 25, body.height - if (danger) 104 else 75)
            val listArea = if (compact) details else details.column(1, 2, 9)
            val hits = p.hits().map { literal(address(live.sector(), it.target())) to it.outcome(forecast) }
            if (!compact || reportPage == 0) displayCosts(if (compact) details else details.column(0, 2, 9), p)
            paint {
                label(body.strip(0, 20), heading, text, Role.ACTION, 12)
                if (danger) paragraph(body.strip(20, 31), effects, text, 11, true)
                if (!compact || reportPage == 1) hitList(listArea, p, hits)
                rule(body.x, details.bottom + 5, body.width)
                paragraph(body.strip(body.height - 39, 38), note, if (showWarning) amber else muted, 11, true)
            }
            if (!report) {
                val last = !quote
                key("confirm", d.confirmation(last), ui(if (quote) "review" else "fire.confirm"),
                    if (last) Face.DANGER else Face.PRIMARY, enabled = draft.canFire,
                    hint = if (!draft.canFire) note else if (danger) null else effects) {
                    if (last) send(Action.FIRE) else {
                        open(Sheet.FIRE)
                        if (compact) reportPage = 1
                    }
                }
            }
        }
        null -> Unit
    }
}

private fun StarfallCanvas.hitList(b: Box, p: Plan, hits: List<Pair<Component, Component>>) {
    val area = b.strip(0, minOf(b.height, hits.size * 23))
    for ((index, hit) in hits.withIndex()) {
        val slot = area.row(index, hits.size, 0)
        if (index % 2 != 0) g.fill(slot.x, slot.y, slot.right, slot.bottom, 0x244f6786)
        val tone = if (p.hits()[index].intercepted()) amber else text
        pair(slot.copy(x = slot.x + 3, width = slot.width - 6), hit.first, hit.second, tone, 10)
    }
}
