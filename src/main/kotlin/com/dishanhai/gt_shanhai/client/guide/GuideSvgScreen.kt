package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign
import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMaterials
import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMaterials.Type
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ArchiveEffect
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.dishanhai.sh_better_ui.client.gui.scaled.UiSlider
import com.dishanhai.sh_better_ui.client.visual.DynamicSvg
import com.dishanhai.uge.ContextKey
import com.dishanhai.uge.GuideId
import com.dishanhai.uge.ResourceReference
import com.dishanhai.uge.SemanticObjectRef
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.EditBox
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
                              private val bindings: () -> Map<String, Any>, private val origin: Origin?,
                              private val select: (String) -> Unit, private val related: (String) -> Unit,
                              private val overlay: Overlay? = null, private val guixuTitle: Component? = null,
                              private val aside: ((GuiGraphics, Int, Int, Int, Int) -> Unit)? = null) :
    Screen(guixuTitle ?: KnowledgeConnectionsScreen.text("blueprint")), GuideContextApi.HoverTarget {
    internal fun sourceId(): GuideId = state.source
    internal val isGuixu get() = guixuTitle != null

    class State(val source: GuideId) {
        val playback = DynamicSvg.Playback()
        var zoom = 1.0
        var panX = 0.0
        var panY = 0.0
        var selected: String? = null
        internal var rate = 1.0

        internal fun resetView() { zoom = 1.0; panX = 0.0; panY = 0.0 }

        internal fun fit(x: Int, y: Int, width: Int, height: Int, aspect: Double): Drawing {
            val w = minOf(width.toDouble(), height * aspect) * zoom
            val h = w / aspect
            return Drawing(x + (width - w) / 2 + panX, y + (height - h) / 2 + panY, w, h)
        }

        internal fun zoomAt(x: Double, y: Double, delta: Double) {
            val previous = zoom
            zoom = (previous * 1.15.pow(delta)).coerceIn(.35, 8.0)
            val ratio = 1 - zoom / previous
            panX += (x - panX) * ratio
            panY += (y - panY) * ratio
        }
    }
    internal data class Drawing(val x: Double, val y: Double, val width: Double, val height: Double)
    internal data class Origin(val drawing: Drawing, val clip: Bounds, val width: Int, val height: Int)
    internal data class Overlay(val label: (String) -> String, val visible: (String) -> Boolean,
                                val filter: () -> Component, val cycle: () -> Unit,
                                val locate: (String) -> Unit,
                                val inspect: ((String) -> Unit)? = null,
                                val canInspect: (String) -> Boolean = { false },
                                val searchPrompt: Component? = null)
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
    private var nextButton: ArchiveButton? = null
    private var locateButton: ArchiveButton? = null
    private var values = bindings()
    private var search: EditBox? = null
    private var searchText = ""
    private var searchMatches: Set<String>? = null
    private var searchMask = emptyMap<String, Any>()
    private var unfilteredValues = values
    private var filteredValues = values
    private val viewBottom get() = height - (if (timeline == null) 38 else 60) - if (overlay == null) 0 else 11
    private val asideWidth get() = if (aside != null && width >= 440) (width / 4).coerceIn(110, 182) else 0
    private val viewRight get() = width - 10 - if (asideWidth > 0) asideWidth + 8 else 0
    private val reveal = motion().layeredMotion(235, 180)
    private var closing = false
    private var closeQueued = false
    private var painted: Drawing? = null
    private var viewport: Bounds? = null
    private var paintedValues = values
    private val source get() = origin?.takeIf { it.width == width && it.height == height }

    override fun tick() {
        values = bindings()
        val needle = searchText.trim()
        val matches = if (needle.isEmpty()) null else labels.keys.filterTo(mutableSetOf()) {
            overlay?.visible?.invoke(it) != false && (it.contains(needle, ignoreCase = true)
                || label(it).orEmpty().contains(needle, ignoreCase = true))
        }
        val searchChanged = matches != searchMatches
        if (searchChanged) {
            searchMatches = matches
            searchMask = if (matches == null) emptyMap() else labels.keys.associate { "$it.visible" to if (it in matches) 1 else 0 }
        }
        if (searchChanged || unfilteredValues !== values) {
            unfilteredValues = values
            filteredValues = if (searchMask.isEmpty()) values else values + searchMask
        }
        if (state.selected?.let(::isVisible) == false) {
            state.selected = null
            refreshRelatedButton()
        }
        locateButton?.active = state.selected in labels
        nextButton?.active = labels.keys.any(::isVisible)
    }

    override fun init() {
        font = KnowledgeTypography.font
        cancelPan()
        finishScrub(cancel = true)
        drawing = GuideResources.vector(state.source)
        val cells = 6
        val cell = ((width - 20) / cells).coerceAtLeast(4)
        val y = height - 26
        fun control(column: Int, label: Component, run: () -> Unit): ArchiveButton =
            addRenderableWidget(themed(ArchiveDesign.button(font, 10 + cell * column, y, cell - 3, 18, label,
                listOf("ukn_demonstration", "ukn_step", "ukn_workspace", "ukn_structure", "ukn_document", "ukn_close")[column], run)))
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
        control(2, vector("fit"), state::resetView)
        nextButton = control(3, vector("next_part")) {
            val parts = labels.keys.filter(::isVisible)
            if (parts.isNotEmpty()) choose(parts[(parts.indexOf(state.selected) + 1) % parts.size])
        }.also { it.active = labels.keys.any(::isVisible) }
        relatedButton = control(4, KnowledgeConnectionsScreen.text("title")) {
            state.selected?.let { id ->
                val inspect = overlay?.inspect?.takeIf { overlay.canInspect(id) }
                if (inspect != null) inspect(id) else related(id)
            }
        }
        refreshRelatedButton()
        control(5, Component.translatable("gui.back")) { onClose() }
        locateButton = null
        search = null
        overlay?.let { options ->
            val span = (width / if (options.searchPrompt == null) 3 else 4).coerceAtMost(128)
            fun cycle() {
                options.cycle()
                tick()
            }
            addRenderableWidget(themed(ArchiveDesign.button(font, 10, 5, span, 17, options.filter()) {
                cycle()
                filterButton?.message = options.filter()
            })).also { filterButton = it }
            locateButton = addRenderableWidget(themed(ArchiveDesign.button(font, width - span - 10, 5, span, 17,
                Component.translatable("gt_shanhai.guixu.archive.locate")) { state.selected?.let(options.locate) }))
                .also { it.active = state.selected in labels }
            options.searchPrompt?.let { prompt ->
                val left = span + 16
                search = addRenderableWidget(EditBox(font, left, 5, (width - 2 * left).coerceAtLeast(1), 17, prompt)).apply {
                    setMaxLength(64)
                    setHint(prompt)
                    value = searchText
                    setResponder { searchText = it; tick() }
                }
            }
        }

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
            addRenderableWidget(themed(ArchiveDesign.button(font, width - 10 - speedWidth, timelineY, speedWidth, 18, speedLabel()) {
                state.rate = SPEEDS[(SPEEDS.indexOf(state.rate) + 1) % SPEEDS.size]
                playback.setRate(state.rate)
                speed?.message = speedLabel()
            })).also { speed = it }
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
    private var filterButton: ArchiveButton? = null
    private fun themed(button: ArchiveButton) = if (isGuixu) GuixuMaterials.skin(button) else button
    private fun isVisible(id: String) = overlay?.visible?.invoke(id) != false && searchMatches?.contains(id) != false
    private fun label(id: String) = overlay?.label?.invoke(id) ?: labels[id]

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
        val viewWidth = (viewRight - 10).coerceAtLeast(1)
        val viewHeight = (viewBottom - VIEW_TOP).coerceAtLeast(1)
        return state.fit(10, VIEW_TOP, viewWidth, viewHeight, image.aspectRatio())
    }

    private fun inside(x: Double, y: Double): Boolean {
        val clip = viewport
        return if (clip == null) x >= 10 && x < viewRight && y >= VIEW_TOP && y < viewBottom
            else x >= clip.x() && x < clip.right() && y >= clip.y() && y < clip.bottom()
    }

    private fun hit(x: Double, y: Double): String? {
        if (closing || !inside(x, y)) return null
        val box = painted ?: return null
        val scene = drawing ?: return null
        return scene.hit(time, box.width, box.height, x - box.x, y - box.y, searchMatches ?: labels.keys, paintedValues)
            ?.takeIf(::isVisible)
    }

    private fun choose(id: String) {
        state.selected = id
        refreshRelatedButton()
        locateButton?.active = true
        select(id)
    }

    private fun refreshRelatedButton() {
        val id = state.selected
        relatedButton?.apply {
            active = id in labels
            message = if (id != null && overlay?.inspect != null && overlay.canInspect(id))
                Component.translatable("gt_shanhai.guixu.archive.workbench.modules")
            else KnowledgeConnectionsScreen.text("title")
        }
    }

    override fun hoveredKnowledge(x: Int, y: Int): GuideContextApi.Target? {
        if (drag?.moved == true || scrub != null) return null
        val id = hit(x.toDouble(), y.toDouble()) ?: return null
        return GuideContextApi.Target(Component.literal(label(id).orEmpty().substringBefore('\n')),
            setOf(ContextKey("svg", state.source)), id, GuideContextApi.Type.GUIDE_COMPONENT,
            SemanticObjectRef(ResourceReference.Type.SVG, state.source, id))
    }

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partial: Float) {
        val latest = GuideResources.vector(state.source)
        if (latest !== drawing) rebuildWidgets()
        val motionOff = source == null || ArchiveDesign.reduced(ArchiveEffect.VECTOR)
        val now = ArchiveDesign.now()
        reveal.setShown(!closing, now, motionOff)
        val progress = reveal.tick(now, ShanhaiUiClientConfig.knowledgeMotionSpeed() / 100.0, motionOff)
        if (closing && progress <= 0f) {
            val client = minecraft
            if (!closeQueued && client != null && client.screen === this) {
                closeQueued = true
                client.tell { if (client.screen === this) ForgeHooksClient.popGuiLayer(client) }
            }
            return
        }
        if (guixuTitle == null) {
            g.fillGradient(0, 0, width, height, ArchiveDesign.alpha(ArchiveDesign.HEADER, progress),
                ArchiveDesign.alpha(ArchiveDesign.SPACE, progress))
        } else {
            GuixuMaterials.backdrop(g, 0, 0, width, height, backdropBlur = true)
            GuixuMaterials.draw(g, Type.TITANIUM, 6, 3, width - 12, 22)
            GuixuMaterials.draw(g, Type.SMOKED_CRYSTAL, 7, VIEW_TOP - 2, viewRight - 4, viewBottom - VIEW_TOP + 4)
            GuixuMaterials.draw(g, Type.SMOKED_CRYSTAL, 6, viewBottom, width - 12, height - viewBottom - 4)
            if (asideWidth > 0) aside?.invoke(g, viewRight + 8, VIEW_TOP - 2, asideWidth, viewBottom - VIEW_TOP + 4)
        }
        if (progress > .1f && search == null && (overlay == null || guixuTitle != null)) {
            val available = if (overlay == null) width - 24 else width - 2 * (width / 3).coerceAtMost(128) - 28
            ArchiveDesign.label(g, font, title, (width - minOf(available, font.width(title))) / 2, 9,
                available, if (guixuTitle == null) ArchiveDesign.TEXT else GuixuMaterials.TEXT)
        }
        val end = dimensions()
        val targetClip = Bounds(10, VIEW_TOP, viewRight - 10, viewBottom - VIEW_TOP)
        val start = source?.takeIf { progress < 1f }
        fun mix(from: Double, to: Double) = from + (to - from) * progress
        val box = if (start == null || end == null) end else Drawing(
            mix(start.drawing.x, end.x), mix(start.drawing.y, end.y),
            mix(start.drawing.width, end.width), mix(start.drawing.height, end.height)
        )
        val clip = if (start == null) targetClip else Bounds(
            mix(start.clip.x().toDouble(), targetClip.x().toDouble()).roundToInt(),
            mix(start.clip.y().toDouble(), targetClip.y().toDouble()).roundToInt(),
            mix(start.clip.width().toDouble(), targetClip.width().toDouble()).roundToInt(),
            mix(start.clip.height().toDouble(), targetClip.height().toDouble()).roundToInt()
        )
        painted = box
        viewport = clip
        val scene = drawing
        time = if (scene?.animated() == true) state.playback.sample(ArchiveDesign.reduced(ArchiveEffect.VECTOR) ||
            guixuTitle != null && !GuixuMaterials.profile().animatesControls()) else 0.0
        updateTimeline()
        paintedValues = filteredValues
        if (start != null) paintedValues = paintedValues + mapOf(
            "ukn.enter_structure" to reveal.layer(0.0, .52),
            "ukn.enter_details" to reveal.layer(.16, .79),
            "ukn.enter_notes" to reveal.layer(.45, 1.0)
        )
        val hovered = hit(mouseX.toDouble(), mouseY.toDouble())
        val display = if (isGuixu && hovered != null && hovered.startsWith("slot-") && hovered != state.selected)
            paintedValues + ("$hovered.selected" to 1) + ("$hovered.trace" to (paintedValues["$hovered.linked"] ?: 0))
            else paintedValues
        val rendered = box != null && scene != null && scene.draw(g, time, box.x.toFloat(), box.y.toFloat(),
            box.width.toFloat(), box.height.toFloat(), clip.x(), clip.y(), clip.right(), clip.bottom(), display)
        if (!rendered) g.drawCenteredString(font, KnowledgeConnectionsScreen.text("unavailable"),
            width / 2, height / 2, ArchiveDesign.GOLD)
        else if (searchMatches?.isEmpty() == true) g.drawCenteredString(font,
            Component.translatable("gt_shanhai.guixu.archive.industrial.search_empty"),
            (10 + viewRight) / 2, (VIEW_TOP + viewBottom) / 2, ArchiveDesign.TEXT)
        val subject = hovered ?: state.selected
        subject?.let(::label)?.let {
            val first = it.substringBefore('\n')
            ArchiveDesign.label(g, font, Component.literal(first), 12, viewBottom + 2,
                width - 24, if (hovered == state.selected) ArchiveDesign.GOLD else ArchiveDesign.CYAN)
            if (overlay != null && first.length < it.length) {
                ArchiveDesign.label(g, font, Component.literal(it.substringAfter('\n')), 12,
                    viewBottom + font.lineHeight + 3, width - 24, ArchiveDesign.TEXT)
            }
        }
        if (guixuTitle == null) g.fill(10, viewBottom - 1, width - 10, viewBottom, ArchiveDesign.LINE)
        super.render(g, if (closing) -1 else mouseX, if (closing) -1 else mouseY, partial)
    }

    override fun mouseClicked(x: Double, y: Double, button: Int): Boolean {
        if (closing) return true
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
        if (closing) return true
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
        state.zoomAt(x - (10 + viewRight) * .5, y - (VIEW_TOP + viewBottom) * .5, delta)
    }

    override fun keyPressed(key: Int, scan: Int, modifiers: Int): Boolean {
        if (closing) return true
        val field = search
        if (field != null && key == GLFW.GLFW_KEY_F && hasControlDown()) {
            setFocused(field)
            field.moveCursorToEnd()
            field.setHighlightPos(0)
            return true
        }
        if (field != null && focused === field) {
            if (key == GLFW.GLFW_KEY_ESCAPE && field.value.isNotEmpty()) {
                field.value = ""
                return true
            }
            return super.keyPressed(key, scan, modifiers)
        }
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
        reveal.close()
        finishScrub(cancel = true)
        cancelPan()
        state.playback.suspend()
    }

    override fun onClose() {
        if (source == null || ArchiveDesign.reduced(ArchiveEffect.VECTOR)) {
            ForgeHooksClient.popGuiLayer(minecraft)
        } else if (!closing) {
            cancelPan()
            finishScrub(cancel = true)
            closing = true
            reveal.setShown(false, ArchiveDesign.now(), false)
        }
    }
    override fun isPauseScreen() = false

    private fun vector(key: String, vararg parameters: Any) =
        Component.translatable("gt_shanhai.ukn.vector.$key", *parameters)

    companion object {
        private const val VIEW_TOP = 22
        private const val TIMELINE_DIVISIONS = 1000
        private val SPEEDS = listOf(.5, 1.0, 1.5, 2.0)

    }
}
