package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import net.minecraft.network.chat.Component

internal val SkyStyle.symbol get() = when (this) {
    SkyStyle.AUTO -> "mode"
    SkyStyle.CLOUDS -> "star"
    SkyStyle.ARCS -> "ring"
    SkyStyle.GRID -> "orthographic"
    SkyStyle.BANDS -> "chart"
    SkyStyle.LIMB -> "status_orbit"
}

/** A draft belongs to this screen, not to one tab or one build of its widgets. */
internal class HelioliftSkyPicker(initial: HelioliftSkyPreferences) {
    var saved = initial
        private set
    var draft = initial
        private set
    var editing = false
        private set
    var failed = false
        private set
    var restoreInspector = true
        private set

    val dirty get() = saved != draft

    fun quiet(globalQuiet: Boolean) = globalQuiet || draft.reducedMotion

    fun open(inspecting: Boolean) {
        if (editing) return
        restoreInspector = inspecting
        editing = true
    }

    fun preview(page: StationPage, choice: SkyStyle) {
        if (editing) draft = draft.withStyle(page, choice)
    }

    fun cycle(page: StationPage, direction: Int) {
        val choices = SkyStyle.entries
        preview(page, choices[Math.floorMod(draft.style(page).ordinal + direction, choices.size)])
    }

    fun toggleMotion(globalQuiet: Boolean) {
        if (editing && !globalQuiet) draft = draft.copy(reducedMotion = !draft.reducedMotion)
    }

    fun cancel() {
        draft = saved
        editing = false
        failed = false
    }

    fun save(write: (HelioliftSkyPreferences) -> Boolean = { it.save() }): Boolean {
        if (!editing) return false
        failed = !write(draft)
        if (failed) return false
        saved = draft
        editing = false
        return true
    }

    fun motionLabel(globalQuiet: Boolean) = label(when {
        globalQuiet -> "sky.global"
        draft.reducedMotion -> "sky.still"
        else -> "sky.moving"
    })

    fun describe(page: StationPage): Component {
        val choice = draft.style(page)
        val name = label("sky." + choice.resolve(page).key)
        return if (choice == SkyStyle.AUTO) label("sky.follow", name) else name
    }

    fun draw(c: HelioliftCanvas, page: StationPage, layout: SkyPickerLayout, globalQuiet: Boolean): Component {
        val d = c.d
        val heading = label("sky.title", label("tab." + page.key))
        val size = if (c.width(heading, 13, Role.TITLE) + d.u(20) <= d.span) 13 else 11
        val mid = (d.skyTop + layout.top) / 2 + d.u(1)
        val icon = d.u(14)
        val inset = if (c.glyph("render", d.left, mid - icon / 2, icon, c.skyAccent)) d.u(18) else 0
        c.text(heading, d.left + inset, mid - d.u(size) / 2, d.span - inset, size, c.skyInk, Role.TITLE)
        val description = describe(page)
        val status = when {
            failed -> label("sky.failed")
            !HelioliftArt.hasSky() -> label("sky.unavailable")
            dirty -> label("sky.preview", description)
            else -> label("sky.current", description)
        }
        val color = if (failed || !HelioliftArt.hasSky()) c.skyAlert else if (dirty) c.skySelection else c.skyDim
        c.text(status, d.left, layout.noteY, d.span, 9, color, Role.LABEL)
        val hint = label("sky.hint")
        if (layout.showHint) c.text(hint, d.left, layout.noteY + d.u(13), d.span, 9, c.skyDim, Role.LABEL)
        return heading.append(". ").append(status).append(". ").append(motionLabel(globalQuiet)).append(". ").append(hint)
    }
}

/** Same coordinates for drawing, focus and mouse input, including a narrow moving inspector. */
internal class SkyPickerLayout(d: HelioliftDesk) {
    private val tight = d.skyBottom - d.skyTop < d.u(160)
    private val gap = d.u(if (tight) 2 else 4)
    val top = d.skyTop + d.u(if (tight) 20 else 25)
    val column = (d.span - gap) / 2
    val actionH = if (tight) d.u(15) else d.button
    val actionY = d.skyBottom - d.u(5) - actionH
    val motionY = actionY - actionH - gap
    private val space = motionY - top - 2 * gap
    val showHint = space >= d.u(112)
    val rowH = minOf(d.u(37), (space - d.u(if (showHint) 30 else 15)) / 3)
    val noteY = top + 3 * rowH + 2 * gap + d.u(if (tight) 3 else 4)

    fun x(i: Int) = (i % 2) * (column + gap)
    fun y(i: Int) = top + (i / 2) * (rowH + gap)
}
