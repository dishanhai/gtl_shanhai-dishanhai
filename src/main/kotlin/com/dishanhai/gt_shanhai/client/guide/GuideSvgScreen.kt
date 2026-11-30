package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ArchiveEffect
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.dishanhai.sh_better_ui.client.gui.scaled.UiSlider
import com.dishanhai.sh_better_ui.client.visual.DynamicSvg
import com.dishanhai.uge.ContextKey
import com.dishanhai.uge.GuideId
import com.dishanhai.uge.ResourceReference
import com.dishanhai.uge.SemanticObjectRef
import net.minecraft.client.gui.GuiGraphics
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveButton
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraftforge.client.ForgeHooksClient
import org.lwjgl.glfw.GLFW
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt

internal class GuideSvgScreen(private val state: State, private val labels: Map<String, String>,
                              private val bindings: () -> Map<String, Any>,
                              private val select: (String) -> Unit, private val related: (String) -> Unit) :
    Screen(KnowledgeConnectionsScreen.text("blueprint")), GuideContextApi.HoverTarget {
    class State(val source: GuideId) {
        val playback = DynamicSvg.Playback()
        var zoom = 1.0
        var panX = 0.0
        var panY = 0.0
        var selected: String? = null
        internal var rate = 1.0
    }
    private data class Drawing(val x: Double, val y: Double, val width: Double, val height: Double)
    private data class Drag(val x: Double, val y: Double, val panX: Double, val panY: Double, var moved: Boolean = false)
    private data class Scrub(val before: Double, val playing: Boolean)
    private var drawing: DynamicSvg? = null
    private var time = 0.0
    private var drag: Drag? = null
    private var scrub: Scrub? = null
    private var timeline: UiSlider? = null
    private var timelineStart = 0.0
    private var timelineSpan = 1.0
    private var playButton: ArchiveButton? = null
    private var relatedButton: ArchiveButton? = null
    private var values = bindings()
    private val viewBottom get() = height - if (timeline == null) 38 else 60

    override fun tick() { values = bindings() }

    override fun init() {
        cancelPan()
        finishScrub(cancel = true)
        drawing = GuideResources.vector(state.source)
        val cells = 6
        val cell = ((width - 20) / cells).coerceAtLeast(4)
        val y = height - 26
        fun control(column: Int, label: Component, run: () -> Unit): ArchiveButton =
            addRenderableWidget(ArchiveDesign.button(font, 10 + cell * column, y, cell - 3, 18, label,
                listOf("ukn_demonstration", "ukn_step", "ukn_workspace", "ukn_structure", "ukn_document", "ukn_close")[column], run))
        val scene = drawing
        val motion = scene?.animated() == true
        val playback = state.playback
        playback.setRate(state.rate)
        playButton = control(0, vector("play")) {
            playback.setPlaying(!playback.playing())
            refreshPlayButton()
        }
        refreshPlayButton()
        control(1, vector("step")) {
            val currentTime = playback.sample(true)
            playback.setPlaying(false)
            playback.seek(currentTime + 1.0 / 30)
            refreshPlayButton()
        }.active = motion
        control(2, vector("fit")) { state.zoom = 1.0; state.panX = 0.0; state.panY = 0.0 }
        control(3, vector("next_part")) {
            val parts = labels.keys.toList()
            choose(parts[(parts.indexOf(state.selected) + 1) % parts.size])
        }.also { it.active = labels.isNotEmpty() }
        relatedButton = control(4, KnowledgeConnectionsScreen.text("title")) { state.selected?.let(related) }
        relatedButton?.active = state.selected in labels
        control(5, Component.translatable("gui.back")) { onClose() }

        timeline = null
        if (scene != null && motion && width >= 112 && height >= 108) {
            val speedWidth = (width / 5).coerceIn(44, 112)
            val timelineWidth = width - 24 - speedWidth
            val timelineY = height - 48
            val language = minecraft?.languageManager?.selected?.replace('_', '-') ?: "en-US"
            val timeFormat = NumberFormat.getNumberInstance(Locale.forLanguageTag(language)).apply {
                maximumFractionDigits = 2
            }
            timelineSpan = scene.duration().takeIf(Double::isFinite)?.coerceAtLeast(1.0) ?: 1.0
            time = playback.sample(true)
            timelineStart = floor(time / timelineSpan) * timelineSpan
            timeline = addRenderableWidget(UiSlider(Bounds(10, timelineY, timelineWidth, 18), 0, TIMELINE_DIVISIONS, 1,
                timelinePosition(), UiPreferences.configured(), { position ->
                    vector("timeline", timeFormat.format(timelineTime(position)), timeFormat.format(timelineStart + timelineSpan))
                }, { position -> playback.seek(timelineTime(position)) }))
            fun speedLabel() = vector("speed", timeFormat.format(state.rate))
            addRenderableWidget(ArchiveDesign.button(font, width - 10 - speedWidth, timelineY, speedWidth, 18, speedLabel()) {
                state.rate = SPEEDS[(SPEEDS.indexOf(state.rate) + 1) % SPEEDS.size]
                playback.setRate(state.rate)
                speed?.message = speedLabel()
            }).also { speed = it }
        }
    }

    private fun refreshPlayButton() {
        val motion = drawing?.animated() == true && !ArchiveDesign.reduced(ArchiveEffect.VECTOR)
        playButton?.apply {
            active = motion
            message = vector(if (motion && state.playback.playing()) "pause" else "play")
            icon = if (motion && state.playback.playing()) "ukn_pause" else "ukn_demonstration"
            tooltip = net.minecraft.client.gui.components.Tooltip.create(message)
        }
    }

    private var speed: ArchiveButton? = null

    private fun timelineTime(position: Int) = timelineStart + position.toDouble() / TIMELINE_DIVISIONS * timelineSpan
    private fun timelinePosition() = ((time - timelineStart) / timelineSpan * TIMELINE_DIVISIONS).roundToInt()
        .coerceIn(0, TIMELINE_DIVISIONS)

    private fun updateTimeline() {
        val slider = timeline ?: return
        if (scrub != null) return
        val changed = time < timelineStart || time > timelineStart + timelineSpan
        if (changed) timelineStart = floor(time / timelineSpan) * timelineSpan
        slider.setValue(timelinePosition())
        if (changed) slider.refreshLabel()
    }

    private fun dimensions(): Drawing? {
        val image = drawing ?: return null
        val viewWidth = (width - 20).coerceAtLeast(1)
        val viewHeight = (viewBottom - VIEW_TOP).coerceAtLeast(1)
        val aspect = image.aspectRatio()
        val w = minOf(viewWidth.toDouble(), viewHeight * aspect) * state.zoom
        val h = w / aspect
        return Drawing(10 + (viewWidth - w) / 2 + state.panX, VIEW_TOP + (viewHeight - h) / 2 + state.panY, w, h)
    }

    private fun inside(x: Double, y: Double) = x >= 10 && x < width - 10 && y >= VIEW_TOP && y < viewBottom

    private fun hit(x: Double, y: Double): String? {
        if (!inside(x, y)) return null
        val box = dimensions() ?: return null
        val scene = GuideResources.vector(state.source)?.takeIf { it === drawing } ?: return null
        return scene.hit(time, box.width, box.height, x - box.x, y - box.y, labels.keys, values)
    }

    private fun choose(id: String) {
        state.selected = id
        relatedButton?.active = true
        select(id)
    }

    override fun hoveredKnowledge(x: Int, y: Int): GuideContextApi.Target? {
        if (drag?.moved == true || scrub != null) return null
        val id = hit(x.toDouble(), y.toDouble()) ?: return null
        return GuideContextApi.Target(Component.literal(labels.getValue(id).substringBefore('\n')),
            setOf(ContextKey("svg", state.source)), id, GuideContextApi.Type.GUIDE_COMPONENT,
            SemanticObjectRef(ResourceReference.Type.SVG, state.source, id))
    }

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partial: Float) {
        val latest = GuideResources.vector(state.source)
        if (latest !== drawing) rebuildWidgets()
        g.fillGradient(0, 0, width, height, ArchiveDesign.HEADER, ArchiveDesign.SPACE)
        g.drawCenteredString(font, title, width / 2, 8, ArchiveDesign.TEXT)
        val box = dimensions()
        val scene = drawing
        time = if (scene?.animated() == true) state.playback.sample(ArchiveDesign.reduced(ArchiveEffect.VECTOR)) else 0.0
        updateTimeline()
        val rendered = box != null && scene != null && scene.draw(g, time, box.x.toFloat(), box.y.toFloat(),
            box.width.toFloat(), box.height.toFloat(), 10, VIEW_TOP, width - 10, viewBottom, values)
        if (!rendered) g.drawCenteredString(font, KnowledgeConnectionsScreen.text("unavailable"),
            width / 2, height / 2, ArchiveDesign.GOLD)
        val hovered = hit(mouseX.toDouble(), mouseY.toDouble())
        val subject = hovered ?: state.selected
        subject?.let(labels::get)?.let {
            ArchiveDesign.label(g, font, Component.literal(it.substringBefore('\n')), 12, viewBottom + 2,
                width - 24, if (hovered == state.selected) ArchiveDesign.GOLD else ArchiveDesign.CYAN)
        }
        g.fill(10, viewBottom - 1, width - 10, viewBottom, ArchiveDesign.LINE)
        super.render(g, mouseX, mouseY, partial)
    }

    override fun mouseClicked(x: Double, y: Double, button: Int): Boolean {
        if (button != 0) return super.mouseClicked(x, y, button)
        if (timeline?.isMouseOver(x, y) == true) {
            val playback = state.playback
            scrub = Scrub(playback.sample(true), playback.playing())
            playback.setPlaying(false)
            refreshPlayButton()
            if (super.mouseClicked(x, y, button)) return true
            finishScrub(cancel = true)
            return false
        }
        if (inside(x, y)) {
            setFocused(null)
            drag = Drag(x, y, state.panX, state.panY)
            return true
        }
        return super.mouseClicked(x, y, button)
    }

    override fun mouseDragged(x: Double, y: Double, button: Int, dx: Double, dy: Double): Boolean {
        val start = drag ?: return super.mouseDragged(x, y, button, dx, dy)
        if (button != 0) return false
        start.moved = start.moved || hypot(x - start.x, y - start.y) >= 3
        if (start.moved) {
            state.panX = start.panX + x - start.x
            state.panY = start.panY + y - start.y
        }
        return true
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        if (button != 0) return super.mouseReleased(x, y, button)
        if (scrub != null) {
            timeline?.mouseReleased(x, y, button)
            finishScrub(cancel = false)
            return true
        }
        val start = drag ?: run {
            isDragging = false
            return focused?.mouseReleased(x, y, button) == true
        }
        drag = null
        if (!start.moved && hypot(x - start.x, y - start.y) < 3) {
            hit(x, y)?.let(::choose)
        }
        return true
    }

    override fun mouseScrolled(x: Double, y: Double, delta: Double): Boolean {
        if (drag != null || scrub != null) return true
        if (timeline?.isMouseOver(x, y) == true) {
            val playback = state.playback
            playback.seek(playback.sample(true) - delta * timelineSpan)
            return true
        }
        if (!inside(x, y)) return super.mouseScrolled(x, y, delta)
        zoomAt(x, y, delta)
        return true
    }

    private fun zoomAt(x: Double, y: Double, delta: Double) {
        val old = state.zoom
        state.zoom = (old * 1.15.pow(delta)).coerceIn(.35, 8.0)
        val ratio = state.zoom / old
        state.panX += (x - width * .5 - state.panX) * (1 - ratio)
        state.panY += (y - (VIEW_TOP + viewBottom) * .5 - state.panY) * (1 - ratio)
    }

    override fun keyPressed(key: Int, scan: Int, modifiers: Int): Boolean {
        if (key == GLFW.GLFW_KEY_ESCAPE && scrub != null) {
            finishScrub(cancel = true)
            return true
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && cancelPan()) return true
        if (drag != null || scrub != null) return true
        if (focused === timeline && timeline != null) {
            if (key == GLFW.GLFW_KEY_HOME || key == GLFW.GLFW_KEY_END) {
                state.playback.seek(if (key == GLFW.GLFW_KEY_HOME) 0.0 else timelineStart + timelineSpan)
                return true
            }
        }
        if (drawing != null && hasControlDown()) {
            when (key) {
                GLFW.GLFW_KEY_LEFT -> state.panX += 16.0
                GLFW.GLFW_KEY_RIGHT -> state.panX -= 16.0
                GLFW.GLFW_KEY_UP -> state.panY += 16.0
                GLFW.GLFW_KEY_DOWN -> state.panY -= 16.0
                GLFW.GLFW_KEY_EQUAL, GLFW.GLFW_KEY_KP_ADD -> zoomAt(width * .5, (VIEW_TOP + viewBottom) * .5, 1.0)
                GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_KP_SUBTRACT -> zoomAt(width * .5, (VIEW_TOP + viewBottom) * .5, -1.0)
                else -> return super.keyPressed(key, scan, modifiers)
            }
            return true
        }
        return super.keyPressed(key, scan, modifiers)
    }

    private fun finishScrub(cancel: Boolean) {
        val edit = scrub ?: return
        scrub = null
        isDragging = false
        if (cancel) state.playback.seek(edit.before)
        state.playback.setPlaying(edit.playing)
        refreshPlayButton()
    }

    private fun cancelPan(): Boolean {
        val start = drag ?: return false
        state.panX = start.panX
        state.panY = start.panY
        drag = null
        return true
    }

    override fun removed() {
        finishScrub(cancel = true)
        cancelPan()
        state.playback.suspend()
    }

    override fun onClose() = ForgeHooksClient.popGuiLayer(minecraft)
    override fun isPauseScreen() = false

    private fun vector(key: String, vararg parameters: Any) =
        Component.translatable("gt_shanhai.ukn.vector.$key", *parameters)

    companion object {
        private const val VIEW_TOP = 22
        private const val TIMELINE_DIVISIONS = 1000
        private val SPEEDS = listOf(.5, 1.0, 1.5, 2.0)

    }
}
