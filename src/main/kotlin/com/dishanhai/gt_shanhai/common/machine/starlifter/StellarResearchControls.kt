package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.materials
import com.dishanhai.sh_better_ui.kernel.api.MicroInteractionEngine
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
        FAILED(true, 0xf2392b2c.toInt(), 0xfff5aa91.toInt(), .4f);

        val style = MicroInteractionEngine.Style(plate, accent, opening)
    }

    data class Feedback(val emphasis: Float, val press: Float, val activation: Float)

    private val engine = MicroInteractionEngine<String>()
    private var now = 0L
    private var quality = 0
    private var still = false
    private var speed = 1f

    fun begin(now: Long, quality: Int, still: Boolean, speed: Float) {
        this.now = now
        this.quality = quality
        this.still = still
        this.speed = speed
        engine.beginFrame(now, still || quality == 0)
    }

    fun end() = engine.endFrame()

    fun clear() = engine.close()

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
             focused: Boolean, pressed: Boolean, marked: Boolean, progress: Float?, quiet: Boolean,
             glass: StellarSceneGlass? = null): Int {
        val theme = materials().theme()
        val reduced = still || quality == 0
        val transition = animate(id, state, pressed)
        val accent = theme.accent(transition.accent())
        val right = x + width
        val bottom = y + height
        if (quiet) {
            if (state == State.HOVER || focused) g.fill(x, bottom - 1, right, bottom, accent)
            if (focused) g.fill(x, y + 1, x + 1, bottom - 1, accent)
            return 4
        }
        if (glass != null) {
            val material = StellarSceneGlass.Material.CLEAR
            val shape = StellarSceneGlass.geometry(x, y, width, height, material)
            glass.panel(g, shape, material, emphasis(transition))
            if (marked) shape.border(g, .75f, accent)
            if (focused && net.minecraft.client.Minecraft.getInstance().lastInputType.isKeyboard)
                shape.outline(g, .5f, .85f, accent)
        } else {
            val plate = theme.controlFill(transition.fill(), .08f)
            g.fill(x, y, right - 3, bottom, plate)
            g.fill(right - 3, y + 1, right - 1, bottom, plate)
            g.fill(right - 1, y + 3, right, bottom, plate)
            val border = theme.border(0xff374e5c.toInt())
            g.fill(x, y, right - 3, y + 1, border)
            g.fill(x, bottom - 1, right, bottom, border)
            if (state != State.IDLE && state != State.DISABLED || marked)
                g.fill(x, y + 1, x + 1, bottom - 1, accent)
            if (marked || focused) {
                val length = (width * if (focused) 1f else .22f + transition.emphasis() * .40f).toInt()
                g.fill(x, bottom - 1, x + length, bottom, accent)
            }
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
                y + (height - size) * .5, size.toDouble(), accent, transition.emphasis().toDouble())) return size + 6
        return 4
    }

    fun feedback(id: String, state: State, pressed: Boolean): Feedback {
        val transition = animate(id, state, pressed)
        return Feedback(emphasis(transition), transition.press(), transition.emphasis())
    }

    private fun emphasis(transition: MicroInteractionEngine.Control) =
        transition.emphasis() * .55f - .06f - .20f * transition.press()

    private fun animate(id: String, state: State, pressed: Boolean): MicroInteractionEngine.Control {
        val duration = if (pressed) 55 else if (state == State.HOVER) 140 else 205
        return engine.sample(id, state.style, pressed, (duration / speed.coerceAtLeast(.25f)).toLong())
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

        fun mix(from: Int, to: Int, progress: Float) = MicroInteractionEngine.mixArgb(from, to, progress)
    }
}
