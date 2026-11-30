package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.materials
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation.BlendCurve.SMOOTHSTEP
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import net.minecraft.client.gui.GuiGraphics

/** The workspace owns input and action permissions. This class owns the shared visual transitions. */
internal class StellarResearchControls {
    enum class State(val actionable: Boolean, val plate: Int, val accent: Int, val opening: Float) {
        IDLE(true, 0xee15222d.toInt(), 0xff7295a5.toInt(), .1f),
        HOVER(true, 0xf1273d4a.toInt(), 0xffa7d8dd.toInt(), .6f),
        PRESSED(true, 0xff2d4956.toInt(), 0xffc7ebed.toInt(), .24f),
        FOCUSED(true, 0xf1233844.toInt(), 0xffdbeaf0.toInt(), .74f),
        SELECTED(true, 0xf4203543.toInt(), 0xff8ecad3.toInt(), .85f),
        DISABLED(false, 0xe6111a23.toInt(), 0xff73828d.toInt(), 0f),
        AVAILABLE(true, 0xf726434b.toInt(), 0xffa7d9d9.toInt(), .72f),
        PROCESSING(false, 0xf51a343f.toInt(), 0xff7ec5d6.toInt(), .64f),
        COMPLETED(false, 0xf12a302e.toInt(), 0xffdec18c.toInt(), 1f),
        FAILED(true, 0xf2392b2c.toInt(), 0xfff5aa91.toInt(), .4f)
    }

    private class Transition(initial: State, var seen: Int) {
        private val animation = motion().animation(Spring.PANEL, 1f)
        private var target = initial
        private var fromPlate = initial.plate
        private var fromAccent = initial.accent
        private var fromOpening = initial.opening
        var plate = initial.plate
            private set
        var accent = initial.accent
            private set
        var opening = initial.opening
            private set

        fun update(state: State, now: Long, still: Boolean, duration: Long) {
            var progress = animation.sample(now, still)
            if (target != state) {
                fromPlate = mix(fromPlate, target.plate, progress)
                fromAccent = mix(fromAccent, target.accent, progress)
                fromOpening += (target.opening - fromOpening) * progress
                target = state
                animation.snapTo(if (still) 1f else 0f)
                if (!still) animation.blendTo(1f, now, 0, duration, SMOOTHSTEP)
                progress = animation.value()
            }
            plate = mix(fromPlate, target.plate, progress)
            accent = mix(fromAccent, target.accent, progress)
            opening = fromOpening + (target.opening - fromOpening) * progress
        }

        fun close() = animation.close()
    }

    private val transitions = HashMap<String, Transition>()
    private var frame = 0
    private var now = 0L
    private var quality = 0
    private var still = false
    private var speed = 1f

    fun begin(now: Long, quality: Int, still: Boolean, speed: Float) {
        frame++
        this.now = now
        this.quality = quality
        this.still = still
        this.speed = speed
    }

    fun end() {
        transitions.values.removeIf {
            if (it.seen >= frame - 1) false else { it.close(); true }
        }
    }

    fun clear() {
        transitions.values.forEach(Transition::close)
        transitions.clear()
    }

    fun state(enabled: Boolean, marked: Boolean, hovered: Boolean, focused: Boolean, pressed: Boolean, status: State): State = when {
        status == State.PROCESSING || status == State.COMPLETED || status == State.FAILED -> status
        !enabled -> State.DISABLED
        pressed -> State.PRESSED
        focused -> State.FOCUSED
        hovered -> State.HOVER
        marked -> State.SELECTED
        else -> status
    }

    fun draw(g: GuiGraphics, id: String, x: Int, y: Int, width: Int, height: Int, state: State,
             focused: Boolean, pressed: Boolean, marked: Boolean, progress: Float?, quiet: Boolean): Int {
        val theme = materials().theme()
        val transition = transitions.getOrPut(id) { Transition(state, frame) }
        transition.seen = frame
        val reduced = still || quality == 0
        transition.update(state, now, reduced, ((if (pressed) 90 else 175) / speed.coerceAtLeast(.25f)).toLong())
        val accent = theme.accent(transition.accent)
        val right = x + width
        val bottom = y + height
        if (quiet) {
            if (state == State.HOVER || focused) g.fill(x, bottom - 1, right, bottom, accent)
            if (focused) g.fill(x, y + 1, x + 1, bottom - 1, accent)
            return 4
        }
        val plate = theme.controlFill(transition.plate, .08f)
        g.fill(x, y, right - 3, bottom, plate)
        g.fill(right - 3, y + 1, right - 1, bottom, plate)
        g.fill(right - 1, y + 3, right, bottom, plate)
        val border = theme.border(0xff374e5c.toInt())
        g.fill(x, y, right - 3, y + 1, border)
        g.fill(x, bottom - 1, right, bottom, border)
        if (state != State.IDLE && state != State.DISABLED || marked)
            g.fill(x, y + 1, x + 1, bottom - 1, accent)
        if (marked || focused) {
            val length = (width * if (focused) 1f else .22f + transition.opening * .40f).toInt()
            g.fill(x, bottom - 1, x + length, bottom, accent)
        }
        if (progress != null) {
            val end = x + 1 + ((width - 2) * progress.coerceIn(0f, 1f)).toInt()
            g.fill(x + 1, bottom - 3, end, bottom - 1, accent)
        }
        if (state == State.PROCESSING && !reduced) {
            val position = ((now % 940) * (width - 2) / 940).toInt()
            g.fill(x + 1 + position, bottom - 2, minOf(right - 1, x + position + 5), bottom - 1, accent)
        }
        val icon = icon(id, state)
        val size = minOf(height - 3, 12)
        if (width >= 14 && StellarResearchVectors.control(g, icon, x + 3.0 + if (pressed) 1 else 0,
                y + (height - size) * .5, size.toDouble(), accent, transition.opening.toDouble())) return size + 6
        return 4
    }

    private fun icon(id: String, state: State): String = when {
        state == State.PROCESSING -> "processing"
        state == State.COMPLETED -> "complete"
        state == State.FAILED -> "failed"
        id == "back" || id == "sheet_back" || id == "desk_back" || id == "desk_prev" -> "back"
        id == "desk_next" -> "forward"
        id == "desk_close" -> "cancel"
        id == "desk_navigation" || id == "desk_inspector" -> "panel"
        id == "sheet_plus" -> "plus"
        id == "sheet_minus" -> "minus"
        id == "sheet_fit" -> "locate"
        id == "sheet_play" || id == "sheet_simulate" || id == "detail_simulation" -> "execute"
        id == "sheet_pause" -> "pause"
        id == "sheet_replay" || id == "sheet_loop" -> "repeat"
        id == "sheet_step" -> "step"
        id == "sheet_map" -> "map"
        id == "sheet_settings" || id == "sheet_explode" -> "layers"
        id == "sheet_live" -> "switch"
        id == "execution_options" -> "settings"
        id == "immersive" || id == "document" || id == "sheet_fullscreen" -> "fullscreen"
        id.startsWith("view_") || id == "detail_cycle" -> "switch"
        id.startsWith("branch") || id == "path" || id == "detail_related" || id == "trace_prerequisites" -> "network"
        id in locate || id.startsWith("technology_") -> "locate"
        id.contains("filter") || id == "graph_scope" -> "filter"
        id.contains("favorite") -> "favorite"
        id.startsWith("remove_") -> "cancel"
        id.contains("queue") || id.startsWith("priority_") -> "queue"
        id.startsWith("research_") || id.startsWith("trace_play") -> "execute"
        id.startsWith("promote_") -> "promote"
        id.startsWith("condition_") || id == "detail_conditions" || id == "structure_certification" -> "gate"
        id == "detail_schematic" || id.startsWith("sheet_") -> "schematic"
        id == "detail_modifiers" || id == "detail_overview" -> "analysis"
        id == "detail_technical" || id == "detail_history" || id.contains("archive") || id == "details" -> "document"
        id == "zoom_in" -> "plus"
        id == "zoom_out" -> "minus"
        id.contains("settings") -> "settings"
        else -> "chevron"
    }

    companion object {
        private val locate = setOf("home", "fit", "next", "current_stage", "locate_prerequisite")

        fun mix(from: Int, to: Int, progress: Float): Int {
            if (progress >= 1f || from == to) return to
            if (progress <= 0f) return from
            var color = 0
            for (shift in 0..24 step 8) {
                val a = from ushr shift and 255
                val b = to ushr shift and 255
                color = color or ((a + ((b - a) * progress).toInt()) shl shift)
            }
            return color
        }
    }
}
