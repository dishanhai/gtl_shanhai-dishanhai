package com.dishanhai.gt_shanhai.client.gui.starfall

import com.dishanhai.gt_shanhai.client.gui.millennium.drawResearchDust
import com.dishanhai.gt_shanhai.client.gui.millennium.plate
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Action
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearPulse
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.Notice
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.Phase
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea as Box
import com.dishanhai.gt_shanhai.network.StarfallNetwork
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractButton
import net.minecraft.client.gui.narration.NarratedElementType
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW.*

internal enum class Page(val id: String, val glyph: String) {
    MAP("map", "orbit"), RESEARCH("research", "observe"), RESULTS("results", "resources")
}

internal enum class Sheet { PROGRAM, SPECTRUM, QUOTE, FIRE, ABORT, ARCHIVE, RECEIPT, RECALL }

/** All input is attached to actual Screen children. The server owns progress, impacts and settlement. */
class StarfallScreen(initial: StarfallView) : Screen(ui("title")) {
    private val client get() = Minecraft.getInstance()
    private val connection = client.connection
    private val level = client.level
    private val letters = TerminalTypography()
    internal val draft = StarfallDraft(initial)
    internal val live get() = draft.view
    internal lateinit var layout: StarfallLayout
    internal var page = if (draft.impacted) Page.RESULTS else Page.MAP
    internal var sheet: Sheet? = null
    internal var inspected = false
    internal var system = initial.nodes().firstOrNull { it.known() }?.id() ?: 0
    internal var tech = 0
    internal var loot = initial.loot().firstOrNull { it.amount() > 0 }?.reward()?.ordinal ?: 0
    internal var hit = 0
    internal var impactAt = 0L
    internal var reportPage = 0
    internal var requestedFocus: String? = null
    private var closed = false
    private var stale = false
    private var waitingSince = 0L
    private var escape = false
    private var announced = false
    private val keys = linkedMapOf<String, Key>()
    private val art = ArrayList<StarfallCanvas.() -> Unit>()
    private var frame: StarfallCanvas? = null
    private var held: Held? = null
    private data class Held(val id: String, val box: Box, val key: Int, val sheet: Sheet?, val page: Page)

    override fun init() {
        held = null
        layout = StarfallLayout(width, height)
        rebuild()
    }

    override fun isPauseScreen() = false

    override fun removed() {
        if (!closed && client.connection === connection && connection != null)
            StarfallNetwork.send(live, StarfallOrder(Action.CLOSE, 0))
        closed = true
        held = null
        super.removed()
    }

    override fun tick() {
        if (closed) return
        if (client.level !== level || client.connection !== connection || client.player?.isAlive != true) {
            onClose()
            return
        }
        if (!client.isWindowActive || client.overlay != null) held = null
        if (!stale && draft.pending != null && Util.getMillis() - waitingSince > 10_000L) {
            stale = true
            triggerImmediateNarration(false)
        }
    }

    fun accept(view: StarfallView) {
        if (closed) return
        val before = live
        val request = draft.pending
        val reviewing = draft.recall != null
        if (!draft.accept(view)) return
        val reply = view.serial() > before.serial()
        if (reply || draft.pending == null && view.phase() != before.phase()) stale = false
        if (view.sector() != before.sector()) {
            inspected = false
            system = 0
            hit = 0
            sheet = null
        }
        if (reply && request?.action() == Action.PREVIEW && draft.quoted && page == Page.MAP && sheet == null) {
            open(Sheet.QUOTE)
        } else if ((sheet == Sheet.QUOTE || sheet == Sheet.FIRE) && !draft.quoted ||
            sheet == Sheet.FIRE && !draft.canFire) {
            dismiss()
            stale = true
        } else if (sheet == Sheet.ABORT && !draft.canCancel ||
            sheet == Sheet.ARCHIVE && (!draft.canArchive || view.revision() != before.revision()) ||
            sheet == Sheet.RECEIPT && page == Page.MAP && draft.activePlan == null) {
            dismiss()
        }
        if (reply && view.notice() == Notice.SURVEYED)
            view.nodes().firstOrNull { it.known() && before.nodes().none { old -> old.id() == it.id() && old.known() } }
                ?.let { system = it.id() }
        if (reply && view.notice() == Notice.STARTED) {
            inspected = false
            hit = 0
        }
        val crossed = before.pulseTick() < StarfallSpearPulse.IMPACT_TICK && draft.impacted
        if (view.receipt() != null && (view.receipt() != before.receipt() || crossed)) {
            if (page == Page.MAP && (sheet == null || sheet == Sheet.RECEIPT)) {
                sheet = null
                held = null
                go(Page.RESULTS)
            }
            impactAt = Util.getMillis()
            hit = 0
            loot = view.loot().firstOrNull { it.amount() > 0 }?.reward()?.ordinal ?: loot
        }
        if (reviewing && sheet == Sheet.RECALL && draft.recall == null) {
            held = null
            requestedFocus = "dismiss"
            announced = true
        }
        if (view.revision() != before.revision() || view.serial() != before.serial() ||
            view.remoteLocks() != before.remoteLocks()) held = null
        if (!::layout.isInitialized) return
        if (view == before) return
        rebuild()
        if (reply || view.phase() != before.phase() || view.blocked() != before.blocked() ||
            view.notice() != before.notice()) announced = true
    }

    internal fun send(action: Action, value: Int = 0) {
        val order = draft.request(action, value) ?: return
        sheet = null
        stale = false
        waitingSince = Util.getMillis()
        StarfallNetwork.send(live, order)
    }

    internal fun open(next: Sheet) {
        sheet = next
        reportPage = 0
        requestedFocus = "dismiss"
    }

    internal fun dismiss() {
        requestedFocus = when (sheet) {
            Sheet.QUOTE, Sheet.FIRE -> "preview"
            Sheet.ARCHIVE -> "archive"
            Sheet.PROGRAM -> "program"
            Sheet.SPECTRUM -> "spectrum"
            Sheet.ABORT -> "abort"
            Sheet.RECALL -> {
                draft.dismissRecall()
                "recall"
            }
            Sheet.RECEIPT -> "details"
            null -> null
        }
        sheet = null
    }

    internal fun go(next: Page) {
        page = next
        inspected = false
        requestedFocus = next.id
    }

    private fun back() {
        held = null
        when {
            sheet != null -> dismiss()
            layout.drawer && inspected -> inspected = false
            else -> return onClose()
        }
        rebuild()
        announced = true
    }

    private fun feedback(priority: Notice = draft.priorityNotice(page)): Component = when {
        stale && draft.pending != null -> ui("waiting")
        draft.pending != null -> ui("pending")
        !live.editable() -> ui("readonly")
        priority == Notice.CANCELLED -> ui("recall.done")
        page == Page.MAP && priority == Notice.STALE -> ui("recall.changed")
        priority != Notice.NONE -> tr(priority.key())
        live.phase() == Phase.TRANSIT && !draft.impacted &&
            (live.notice() == Notice.STARTED || live.notice() == Notice.RESUMED) -> ui("transit")
        stale -> ui("expired")
        live.notice() != Notice.NONE -> tr(live.notice().key())
        !live.formed() -> ui("unformed")
        !live.linked() -> ui("unlinked")
        else -> ui("keys")
    }

    override fun getNarrationMessage(): Component = title.copy().append(" · ").append(ui(page.id))
        .append(" · ").append(tr(live.phase().key())).append(" · ").append(feedback())
        .also { if (sheet != null) it.append(" · ").append(sheetNarration()) }

    internal fun paint(block: StarfallCanvas.() -> Unit) { art.add(block) }

    private inner class Key(val id: String, val b: Box, val region: Box, name: Component, val face: Face,
                            val glyph: String?, val selected: Boolean, val hint: Component?,
                            val sub: Component?, val invoke: () -> Unit) :
        AbstractButton(region.x, region.y, region.width, region.height, name) {

        override fun onPress() {
            if (!active || keys[id] !== this || closed) return
            invoke()
            if (!closed) {
                rebuild()
                announced = true
            }
        }

        override fun renderWidget(g: GuiGraphics, mx: Int, my: Int, dt: Float) {
            frame?.key(b, face, message, glyph, selected, active, isHovered,
                isFocused && (client.lastInputType.isKeyboard || sheet != null),
                held?.id == id && (if (held?.key == -1) isHovered else isFocused), hint, sub)
        }

        override fun updateWidgetNarration(output: NarrationElementOutput) {
            defaultButtonNarrationText(output)
            val details = Component.empty()
            if (selected) details.append(ui("selected")).append(" ")
            if (sub != null) details.append(sub).append(" ")
            if (hint != null) details.append(hint)
            if (selected || hint != null || sub != null) output.add(NarratedElementType.HINT, details)
        }
    }

    internal fun key(id: String, box: Box, label: Component, face: Face = Face.TOOL,
                     icon: String? = null, selected: Boolean = false, enabled: Boolean = true,
                     hint: Component? = null, sub: Component? = null, run: () -> Unit) {
        val key = Key(id, box, layout.project(box), label, face, icon, selected, hint, sub, run)
        key.active = enabled
        keys[id] = addRenderableWidget(key)
    }

    private fun rebuild() {
        val wanted = requestedFocus ?: (focused as? Key)?.id
        requestedFocus = null
        clearWidgets()
        keys.clear()
        art.clear()
        val d = layout
        if (sheet == null) paint {
            val p = d.nameplate
            icon("target", Box(p.x, p.y, 19, p.height), accent)
            val state = tr(live.phase().key())
            if (live.cooldown() > 0) state.append("  ").append(ui("ticks", quantity(live.cooldown())))
            val left = p.width * 56 / 100
            label(Box(p.x + 23, p.y, left - 24, p.height), title, text, Role.TITLE, 15)
            label(Box(p.x + left, p.y, p.width - left - 5, p.height), state,
                if (live.blocked() == Notice.NONE) accent else amber, Role.ACTION, 11, 2)
            rule(d.frame.x, d.body.y - 5, d.frame.width)
            rule(d.frame.x, d.feedback.y - 5, d.frame.width)
            val priority = draft.priorityNotice(page)
            val ink = when {
                stale || !live.editable() -> amber
                priority == Notice.CLAIMED || priority == Notice.LEARNED || priority == Notice.CANCELLED -> accent
                priority != Notice.NONE || !live.formed() || !live.linked() -> amber
                else -> muted
            }
            paragraph(d.feedback, feedback(priority), ink, 10, true)
        }
        if (sheet != null) buildSheet()
        else {
            for (tab in Page.entries) key(tab.id, d.tab(tab.ordinal), ui(tab.id), Face.TAB, tab.glyph,
                selected = tab == page) { go(tab) }
            key("close", d.close, ui("close"), Face.ICON, "close", hint = ui("close"), run = ::onClose)
            if (!d.drawer || inspected) paint { d.inspector.plate(g, plate, line) }
            when (page) {
                Page.MAP -> buildMap()
                Page.RESEARCH -> buildResearch()
                Page.RESULTS -> buildResults()
            }
        }
        val chosen = keys[wanted]?.takeIf { it.active }
            ?: if (sheet != null) keys["dismiss"] else null
        setFocused(chosen)
        if (keys[held?.id]?.active != true) held = null
    }

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        val d = layout
        val c = StarfallCanvas(g, font, letters, d, mouseX, mouseY)
        g.fillGradient(0, 0, width, height, c.deep, 0xff070b15.toInt())
        if (!c.high) drawResearchDust(g, if (sheet == null) .86f else .37f)
        g.pose().pushPose()
        frame = c
        try {
            g.pose().translate(d.ox, d.oy, 0f)
            g.pose().scale(d.scale, d.scale, 1f)
            for (draw in art) draw(c)
            super.render(g, mouseX, mouseY, partialTick)
        } finally {
            frame = null
            g.pose().popPose()
        }
        c.tooltip?.let { tip ->
            g.renderTooltip(font, font.split(letters.selectedFace(tip, Role.BODY), minOf(width - 28, 260)),
                mouseX, mouseY)
        }
        if (announced) {
            announced = false
            triggerImmediateNarration(false)
        }
    }

    private fun press(k: Key, code: Int) {
        if (held != null || !k.active) return
        setFocused(k)
        held = Held(k.id, k.region, code, sheet, page)
    }

    private fun release(code: Int, x: Double? = null, y: Double? = null): Boolean {
        val down = held?.takeIf { it.key == code } ?: return false
        held = null
        val k = keys[down.id] ?: return true
        if (!k.active || k.region != down.box || page != down.page || sheet != down.sheet ||
            client.screen !== this || !client.isWindowActive || client.overlay != null ||
            (if (x != null && y != null) !k.isMouseOver(x, y) else focused !== k)) return true
        k.playDownSound(client.soundManager)
        k.onPress()
        return true
    }

    override fun mouseClicked(x: Double, y: Double, button: Int): Boolean {
        if (button == GLFW_MOUSE_BUTTON_LEFT)
            keys.values.firstOrNull { it.active && it.isMouseOver(x, y) }?.let { press(it, -1) }
        return true
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        if (button == GLFW_MOUSE_BUTTON_LEFT) release(-1, x, y)
        return true
    }

    override fun keyPressed(key: Int, scanCode: Int, modifiers: Int): Boolean {
        if (key == GLFW_KEY_ESCAPE) {
            if (!escape) { escape = true; back() }
            return true
        }
        if (key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER || key == GLFW_KEY_SPACE) {
            (focused as? Key)?.let { press(it, key) }
            return true
        }
        held = null
        if (sheet == null && key in GLFW_KEY_1..GLFW_KEY_3 && modifiers == 0) {
            go(Page.entries[key - GLFW_KEY_1])
            rebuild()
            announced = true
            return true
        }
        return super.keyPressed(key, scanCode, modifiers)
    }

    override fun keyReleased(key: Int, scanCode: Int, modifiers: Int): Boolean {
        if (key == GLFW_KEY_ESCAPE) escape = false
        return key >= 0 && release(key) || super.keyReleased(key, scanCode, modifiers)
    }
}
