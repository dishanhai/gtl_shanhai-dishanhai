package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.client.guide.KnowledgeAccess.text
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveButton
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveEngineeringSvg
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarCaptureSandbox
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarCaptureSandbox.Action
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarCaptureSandbox.Stage
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ArchiveEffect
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.network.chat.Component
import java.text.NumberFormat
import java.util.Locale

internal class CaptureDemonstrationScreen(private val state: State) : KnowledgeComponentScreen(text("capture.title")) {
    class State(val sandbox: StellarCaptureSandbox, var full: Boolean = false, var speed: Int = 1)

    override var full: Boolean
        get() = state.full
        set(value) { state.full = value }
    private val sandbox get() = state.sandbox
    private var playing = false
    private var faults = false
    private var current: ArchiveButton? = null
    private var controls = emptyMap<Action, ArchiveButton>()
    private var play: ArchiveButton? = null
    private var undo: ArchiveButton? = null
    private var speed: ArchiveButton? = null
    private var x = 0
    private var y = 0
    private var w = 0
    private var h = 0
    private var viewportWidth = 0
    private var viewportBottom = 0
    private val bindings = mutableMapOf<String, Any>("view.assembly" to true)
    private val number = NumberFormat.getIntegerInstance()

    override fun init() {
        font = KnowledgeTypography.font
        ArchiveEngineeringSvg.request()
        w = (width - if (full) 12 else 22).coerceAtMost(if (full) width else 582)
        h = (height - if (full) 12 else 16).coerceAtMost(if (full) height else 304)
        x = (width - w) / 2
        y = (height - h) / 2
        val inspector = if (w >= 340) (w / 3).coerceIn(112, 182) else 0
        viewportWidth = w - inspector - if (inspector > 0) 23 else 20
        viewportBottom = y + h - if (inspector == 0) 91 else 58
        val right = x + w - 9
        fun button(left: Int, top: Int, span: Int, label: Component, icon: String? = null,
                   action: () -> Unit) = addRenderableWidget(D.button(font, left, top, span, 19, label, icon, action))
        button(right - 20, y + 5, 20, Component.translatable("gui.back"), "ukn_close", ::onClose)
        button(right - 43, y + 5, 20, text(if (full) "graph.window" else "graph.fullscreen"),
            "ukn_fullscreen", ::toggleFullscreen)
        button(right - 66, y + 5, 20, text("capture.reset"), "ukn_reset") {
            playing = false
            sandbox.reset()
            updateButtons()
        }
        val controlX = if (inspector == 0) x + 10 else x + 14 + viewportWidth
        val controlY = if (inspector == 0) viewportBottom + 13 else y + 91
        val controlWidth = if (inspector == 0) w - 20 else inspector
        val trigger = text("capture.experiments")
        button(controlX + controlWidth - 22, controlY, 22, trigger, "ukn_more") {
            faults = !faults
            updateButtons()
        }
        current = button(controlX, controlY, controlWidth - 25, actionLabel(Action.INSPECT)) {
            primary()?.let(::perform)
        }
        val cell = (controlWidth - 3) / 2
        controls = listOf(Action.LOWER, Action.RAISE, Action.POWER, Action.OUTPUT).mapIndexed { i, action ->
            action to button(controlX + i % 2 * (cell + 3), controlY + 21, cell, actionLabel(action)) { perform(action) }
        }.toMap()
        val footer = y + h - 23
        play = button(x + 9, footer, 22, text("capture.play"), "ukn_demonstration") {
            if (playing) playing = false
            else if (sandbox.accepts(Action.STEP)) playing = true
            updateButtons()
        }
        button(x + 34, footer, 22, actionLabel(Action.STEP), "ukn_step") {
            playing = false
            perform(Action.STEP)
        }.also { controls = controls + (Action.STEP to it) }
        undo = button(x + 59, footer, 22, text("capture.undo"), "ukn_history") {
            playing = false
            sandbox.undo()
            updateButtons()
        }
        speed = button(right - 32, footer, 32, Component.literal("${state.speed}×")) {
            state.speed = if (state.speed == 4) 1 else state.speed * 2
            updateButtons()
        }
        updateButtons()
    }

    private fun primary(): Action? = when (sandbox.state.stage) {
        Stage.INSPECT -> Action.INSPECT
        Stage.STRUCTURE -> Action.FORM
        Stage.CONFIGURE -> Action.START
        Stage.POWER -> Action.POWER
        Stage.OUTPUT -> if (sandbox.state.routeOpen) Action.STEP else Action.OUTPUT
        Stage.READY, Stage.WORKING -> Action.RUN
        else -> null
    }

    private fun actionLabel(action: Action): Component = when (action) {
        Action.POWER -> text(if (sandbox.state.powered) "capture.disconnect_power" else "capture.connect_power")
        Action.OUTPUT -> text(if (sandbox.state.routeOpen) "capture.block_output" else "capture.open_output")
        else -> text("capture.action.${action.name.lowercase(Locale.ROOT)}")
    }

    private fun cue() = text("capture.stage.${sandbox.state.stage.name.lowercase(Locale.ROOT)}")

    private fun perform(action: Action) {
        if (action == Action.RUN) playing = true
        else if (sandbox.execute(action)) D.feedback(D.Cue.SELECT)
        updateButtons()
    }

    private fun updateButtons() {
        val stage = sandbox.state.stage
        val primary = primary()
        current?.apply {
            active = primary != null && !(primary == Action.RUN && playing)
            message = primary?.let(::actionLabel) ?: text("capture.status")
            tooltip = Tooltip.create(if (active) message else cue())
        }
        controls.forEach { (action, button) ->
            button.visible = when (action) {
                Action.LOWER, Action.RAISE -> !faults && stage == Stage.CONFIGURE
                Action.POWER, Action.OUTPUT -> faults
                else -> true
            }
            button.active = sandbox.accepts(action)
            button.message = actionLabel(action)
            button.tooltip = Tooltip.create(if (button.active) button.message else cue())
        }
        undo?.active = sandbox.canUndo
        play?.apply {
            active = playing || sandbox.accepts(Action.STEP)
            message = text(if (playing) "capture.pause" else "capture.play")
            icon = if (playing) "ukn_pause" else "ukn_demonstration"
            tooltip = Tooltip.create(if (active) message else cue())
        }
        speed?.message = Component.literal("${state.speed}×")
    }

    override fun tick() {
        if (!playing) return
        for (step in 0 until state.speed) {
            if (!sandbox.execute(Action.STEP) || sandbox.state.stage != Stage.WORKING) {
                playing = false
                if (sandbox.state.stage == Stage.COMPLETE) D.feedback(D.Cue.COMPLETE)
                break
            }
        }
        updateButtons()
    }

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        g.fill(0, 0, width, height, D.alpha(D.SPACE, .87f))
        D.box(g, x, y, w, h, D.HEADER, D.LINE, 6f)
        D.label(g, font, title, x + 10, y + 10, w - 84, D.TEXT, 1.12f)
        D.label(g, font, text("capture.mode"), x + 10, y + 26, w - 20, D.GOLD, .88f)
        val sample = sandbox.state
        val viewTop = y + 40
        val vx = x + 10
        val sceneHeight = (viewportBottom - viewTop).coerceAtLeast(1)
        D.box(g, vx, viewTop, viewportWidth, sceneHeight, D.WELL, D.LINE)
        bindings["stellar.running"] = sample.stage == Stage.WORKING
        val time = if (D.reduced(ArchiveEffect.VECTOR)) 0.0 else sample.progress / 20.0
        if (ArchiveEngineeringSvg.scene()?.vector?.draw(g, time, vx.toFloat(), viewTop.toFloat(), viewportWidth.toFloat(),
                sceneHeight.toFloat(), vx, viewTop, vx + viewportWidth, viewportBottom, bindings) != true) {
            D.label(g, font, text(if (ArchiveEngineeringSvg.unavailable) "connections.unavailable" else "projection.loading"),
                vx + 7, viewTop + sceneHeight / 2, viewportWidth - 14, D.MUTED)
        }
        val side = w >= 340
        val labelX = if (side) vx + viewportWidth + 8 else vx
        val captionWidth = if (side) x + w - labelX - 9 else viewportWidth
        val captionTop = if (side) viewTop + 4 else viewportBottom + 2
        val emphasis = when (sample.stage) {
            Stage.POWER, Stage.OUTPUT, Stage.RESERVE -> D.ALERT
            else -> D.CYAN
        }
        font.split(cue(), captionWidth.coerceAtLeast(1)).take(if (side) 3 else 1).forEachIndexed { i, line ->
            g.drawString(font, line, labelX, captionTop + i * 10, emphasis, false)
        }
        val reserve = text("capture.reserve", number.format(sample.reserve), number.format(sandbox.capacity), sample.parallel)
        D.label(g, font, reserve, vx, y + h - 45, w - 20, D.TEXT, .9f)
        val progress = text("capture.progress", number.format(sample.progress), number.format(sandbox.duration))
        val meterX = x + 94
        val meterWidth = (w - 142).coerceAtLeast(1)
        D.label(g, font, progress, meterX, y + h - 30, meterWidth, D.MUTED, .85f)
        val filled = (meterWidth.toLong() * sample.progress / sandbox.duration).toInt()
        D.box(g, meterX, y + h - 16, meterWidth, 4, D.LINE)
        if (filled > 0) D.box(g, meterX, y + h - 16, filled, 4, D.CYAN)
        super.render(g, mouseX, mouseY, partialTick)
    }
}
