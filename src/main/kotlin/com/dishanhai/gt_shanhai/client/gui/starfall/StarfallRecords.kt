package com.dishanhai.gt_shanhai.client.gui.starfall

import com.dishanhai.gt_shanhai.client.gui.millennium.plate
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Action
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.Hit
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.Plan
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.Research
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea as Box
import net.minecraft.Util
import net.minecraft.network.chat.Component

private fun Research.levelLabel() = ui("level", level(), tech().max())
private fun Research.title() = tr(tech().key())
private fun Research.description() = tr(tech().key() + ".desc")

internal fun StarfallScreen.buildResearch() {
    val d = layout
    val selected = live.research().getOrNull(tech) ?: return
    val complete = selected.level() >= selected.tech().max()
    val enough = live.points() >= selected.cost()
    if (!d.drawer || !inspected) {
        paint {
            label(d.mapTitle, ui("points", quantity(live.points())), text, Role.TITLE, 14)
            label(d.tools, ui("limits", live.planetLimit(), live.systemLimit()), muted, Role.BODY, 11, 1)
        }
        for ((idx, item) in live.research().withIndex()) {
            val glyph = when (item.tech()) {
                StarfallView.Tech.MAINTENANCE -> "settings"
                StarfallView.Tech.TARGETING -> "target"
                StarfallView.Tech.RANGE -> "orbit"
                StarfallView.Tech.TUNING -> "parameters"
                StarfallView.Tech.SUPERNOVA -> "system"
                StarfallView.Tech.SHROUD -> "s3"
            }
            key("tech.$idx", d.research(idx), item.title(), Face.OPTION, glyph, idx == tech,
                hint = item.description(), sub = item.levelLabel()) {
                tech = idx
                if (d.drawer) showDetails()
            }
        }
    }
    if (!d.drawer || inspected) {
        val b = d.inner
        paint {
            label(b.strip(0, 23), selected.title(), text, Role.TITLE, 15)
            label(b.strip(25, 15), selected.levelLabel(), lilac, Role.ACTION, 11)
            for (i in 0 until selected.tech().max()) {
                val band = b.strip(47, 4).column(i, selected.tech().max())
                g.fill(band.x, band.y, band.right, band.bottom, if (i < selected.level()) accent else line)
            }
            paragraph(b.strip(63, b.height - 158), selected.description())
            val foot = b.height - 89
            rule(b.x, b.y + foot, b.width)
            pair(b.strip(foot + 5, 19), ui("balance"), literal(quantity(live.points())))
            if (complete) label(b.strip(foot + 27, 23), ui("complete"), accent, Role.ACTION)
            else {
                pair(b.strip(foot + 26, 19), ui("price"), literal(quantity(selected.cost())),
                    if (!enough) amber else accent)
                val prediction = if (selected.prediction()) ui("prediction") else ui("no.extra")
                paragraph(b.strip(foot + 51, 38), prediction, muted, 10)
            }
        }
    }
    if (d.drawer && !inspected) {
        key("details", d.actions, ui("inspect"), Face.PRIMARY, run = ::showDetails)
        return
    }
    if (d.drawer) backKey(d.actions.column(0, 2))
    val area = if (d.drawer) d.actions.column(1, 2) else d.actions
    key("upgrade", area, ui(if (complete) "complete" else "upgrade"), Face.PRIMARY,
        enabled = draft.editable && !draft.reserved && enough && !complete,
        hint = when {
            complete -> null
            draft.reserved -> tr(StarfallView.Notice.BUSY.key())
            !enough -> tr(StarfallView.Notice.POINTS.key())
            else -> selected.description()
        }) {
        send(Action.RESEARCH, selected.tech().ordinal)
    }
}

internal fun Hit.outcome(forecast: Boolean): Component {
    val state = when {
        intercepted() -> ui(if (forecast) "expected.stop" else "stopped", ringsAfter())
        fate() != StarfallView.Fate.NORMAL -> tr(fate().key())
        else -> ui(if (forecast) "expected.hit" else "hit")
    }
    return if (reward() == null) state else state.append(" · ")
        .append(ui("batch", tr(reward().key()), quantity(amount())))
}

internal fun StarfallScreen.buildResults() {
    val d = layout
    val record = live.receipt()
    val hits = record?.hits().orEmpty()
    val r = hits.getOrNull(hit) ?: hits.firstOrNull()
    if (!d.drawer || !inspected) {
        paint {
            label(d.mapTitle, ui("last"), text, Role.TITLE, 14)
            if (record == null || r == null) {
                val sky = d.sky.inset(5)
                val size = minOf(sky.width, sky.height) / 3
                icon("orbit", Box(sky.x, sky.y + sky.height / 2 - size, sky.width, size), accent)
                label(sky.strip(sky.height / 2 + 3, 19), ui("empty"), muted, Role.BODY, 11, 1)
            } else {
                val sky = d.sky
                val elapsed = if (reduced || impactAt == 0L) 1.0 else (Util.getMillis() - impactAt) / 1550.0
                label(sky.strip(0, 18), literal(address(live.sector(), r.target())).append(" · ")
                    .append(tr(record.program().key())), accent, Role.ACTION, 12, 1)
                StarfallSky.impact(g, sky.strip(19, sky.height - 62), record.program(), r, elapsed, high, time)
                val outcome = r.outcome(false)
                label(sky.strip(sky.height - 42, 21), outcome, if (r.intercepted()) amber else text, Role.ACTION, 11, 1)
                label(sky.strip(sky.height - 20, 16), ui("hit.index", hit + 1, hits.size), muted, Role.LABEL, 10, 1)
            }
        }
        if (record != null && r != null) {
            key("previous", d.tools.column(0, 3), ui("previous"), enabled = hit > 0) {
                hit--; impactAt = Util.getMillis()
            }
            key("details", d.tools.column(1, 3), ui("details"), icon = "data") { open(Sheet.RECEIPT) }
            key("next", d.tools.column(2, 3), ui("next"), enabled = hit < hits.lastIndex) {
                hit++; impactAt = Util.getMillis()
            }
        }
    }
    if (d.drawer && !inspected) {
        key("loot", d.actions, ui("loot"), Face.PRIMARY, run = ::showDetails)
        return
    }
    val b = d.inner
    val current = live.loot().firstOrNull { it.reward().ordinal == loot } ?: return
    paint {
        label(b.strip(0, 22), ui("loot"), text, Role.TITLE, 14)
        val description = tr(current.reward().key() + ".tooltip")
        paragraph(b.strip(b.height - 48, 48), description, muted, 10, true)
    }
    val list = b.strip(28, b.height - 84)
    for ((index, entry) in live.loot().withIndex()) {
        val item = entry.reward()
        val slot = list.row(index, live.loot().size, 4)
        val amount = quantity(entry.amount())
        val countWidth = minOf(74, maxOf(41, amount.length * 7 + 3))
        key("reward.${item.ordinal}", slot.copy(width = slot.width - countWidth - 3), tr(item.key()),
            selected = item.ordinal == loot,
            hint = ui("batch", tr(item.key()), amount).append("\n").append(tr(item.key() + ".tooltip"))) {
            loot = item.ordinal
        }
        paint {
            val count = Box(slot.right - countWidth, slot.y, countWidth, slot.height)
            count.plate(g, deep)
            label(count.inset(3), literal(amount), if (entry.amount() > 0) accent else muted,
                Role.BODY, 11, 2)
        }
    }
    if (d.drawer) backKey(d.actions.column(0, 2))
    key("claim", if (d.drawer) d.actions.column(1, 2) else d.actions, ui("claim"), Face.PRIMARY, "resources",
        enabled = draft.editable && current.amount() > 0, hint = ui("claim.hint", tr(current.reward().key()))) {
        send(Action.CLAIM, current.reward().ordinal)
    }
}

internal fun StarfallScreen.displayCosts(area: Box, plan: Plan) {
    val rows = listOf(
        ui("matter") to quantity(plan.matter()),
        ui("spacetime") to "${quantity(plan.spacetime())} mB",
        ui("plasma") to "${quantity(plan.plasma())} mB",
        ui("power") to "${quantity(StarfallView.EU)} EU/t",
        ui("computation") to "${quantity(StarfallView.CWU)} CWU/t",
        ui("energy") to "${quantity(plan.energy())} EU",
        ui("compute.total") to "${quantity(plan.computation())} CWU",
        ui("charge") to ui("ticks", quantity(plan.ticks())),
        ui("cooldown") to ui("ticks", quantity(plan.cooldown()))
    )
    rows.forEachIndexed { index, (name, amount) ->
        val band = area.row(index, rows.size, 0)
        val value = if (amount is Component) amount else literal(amount)
        paint {
            if (index % 2 != 0) g.fill(band.x, band.y, band.right, band.bottom, 0x244f6786)
            pair(band.copy(x = band.x + 3, width = band.width - 6), name,
                value, if (index < 3) text else accent, 10)
        }
    }
}
