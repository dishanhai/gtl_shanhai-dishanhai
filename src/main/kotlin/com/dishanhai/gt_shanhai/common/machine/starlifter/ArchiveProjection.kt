package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.guide.ArchivePerformance
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterTerminalPreview
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog.Product
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig as Config
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterMotion
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ArchiveEffect
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ArchiveQuality
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.dishanhai.sh_better_ui.client.gui.layout.AlignmentGeometry.Rect
import com.dishanhai.sh_better_ui.client.visual.DynamicSvg
import com.dishanhai.sh_better_ui.client.visual.NativeItemViewport
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.network.chat.Component
import net.minecraftforge.registries.ForgeRegistries
import org.lwjgl.glfw.GLFW
import java.util.Locale
import kotlin.math.roundToInt

internal class ArchiveProjection(private val font: Font, private val controller: Product?,
                                 private val quality: () -> ArchiveQuality, private val reduced: () -> Boolean,
                                 private val accent: () -> Int) :
    AbstractWidget(0, 0, 0, 0, ArchiveDesign.ui("projection")) {
    var nexusClip: Rect? = null
    data class DisplayMode(val blueprint: Boolean = false, val section: Boolean = false)
    private val camera = StarLifterCamera(-.48f, .46f).also {
        val zoom = Config.knowledgeModelZoom().toFloat()
        if (zoom != 1f) it.setZoom(zoom, ArchiveDesign.now())
    }
    private val itemViewport = NativeItemViewport()
    private var zoomSaveDue = 0L
    private val perspective = Spring(Spring.STAGGER)
    private val explosion = Spring(Spring.STAGGER)
    private val emphasis = Spring(Spring.STAGGER)
    private val entrance = Spring(Spring.STAGGER, 1f)
    private val tracks = arrayOf(perspective, explosion, emphasis, entrance)
    private val viewport = Array(4) { Spring(Spring.SCROLL) }
    private var reserveWidth = 0f
    private var reserveHeight = 0f
    private var cameraBeforeDrag: StarLifterCamera.Pose? = null
    private var ringTicks = 160.0
    private var lastRender = 0L
    private var design = false
    private var section = false
    private val tierReveal = Spring(Spring.STAGGER, 1f)
    private val vectorTime = DynamicSvg.Playback()
    private val vectorBindings = mutableMapOf<String, Any>()
    private val ringBindings = StarLifterGeometry.RINGS.indices.map { ring -> (1..4).map { "ring.$ring.$it" } }
    private var boundTier = 0f
    private var boundIsolation = -2
    private var visual = StarLifterVisualState.IDLE
    private var vectorHit: VectorHit? = null
    private var vectorPress = false
    private var vectorHover: StarLifterTerminalPreview.GuidePart? = null
    private var vectorHoverX = Int.MIN_VALUE
    private var vectorHoverY = Int.MIN_VALUE
    private var vectorHoverAt = 0L
    private data class VectorHit(val scene: ArchiveEngineeringSvg.Scene, val time: Double,
                                 val x: Int, val y: Int, val width: Int, val height: Int)
    private var ring = -1
    var materialTier = 1
        private set
    private var isolate = false
    private var size = 0
    private var scan = 0L
    private var part = controller?.itemKey?.let(ForgeRegistries.ITEMS::getValue)?.defaultInstance
    private var readout: net.minecraft.network.chat.Component = ArchiveDesign.ui("model")
    private var current = controller
    var onGuidePart: ((StarLifterTerminalPreview.GuidePart) -> Boolean)? = null
    private var guidePart: StarLifterTerminalPreview.GuidePart? = null
    private var guideLabel: Component = Component.empty()
    private var guideHit = IntRange.EMPTY to IntRange.EMPTY

    fun annotate(part: StarLifterTerminalPreview.GuidePart, label: Component) {
        guidePart = part
        guideLabel = label
        selectRing(part.ring)
    }

    fun updateVisual(next: StarLifterVisualState?) {
        val state = next ?: StarLifterVisualState.IDLE
        if (visual == state) return
        if (next != null && next.engineeringTier != visual.engineeringTier) setMaterialTier(next.engineeringTier)
        visual = state
        val faultMask = state.ring.nodes()
        vectorBindings["stellar.running"] = state.extracting()
        vectorBindings["stellar.cool"] = state.spectrum.let { it == 3 || it == 4 || it == 6 }
        vectorBindings["stellar.warm"] = state.spectrum.let { it == 1 || it == 5 }
        for (node in 0 until StarLifterGeometry.COLLECTOR_COUNT) {
            vectorBindings["fault.$node"] = faultMask and (1 shl node) != 0
        }
    }

    fun select(product: Product) {
        if (current == product) return
        current = product
        part = ForgeRegistries.ITEMS.getValue(product.itemKey)?.defaultInstance
        readout = ArchiveDesign.ui(if (isController()) "model" else "item_model")
        entrance.snap(.2f)
        entrance.setTarget(1f, ArchiveDesign.now())
    }

    fun place(left: Int, top: Int, w: Int, h: Int, animate: Boolean = false) {
        val now = ArchiveDesign.now()
        val motion = animate && width > 0 && height > 0 && !reduced()
        val dimensions = intArrayOf(left, top, w, h.coerceAtLeast(1))
        viewport.forEachIndexed { i, track ->
            val target = dimensions[i].toFloat()
            if (motion) track.setTarget(target, now) else track.snap(target)
        }
        reserveWidth = maxOf(width, w).toFloat()
        reserveHeight = maxOf(height, h).toFloat()
        advanceBounds(now)
    }

    private fun advanceBounds(now: Long) {
        val snap = reduced()
        viewport.forEach { track ->
            if (snap) track.snap(track.target()) else if (!track.settled()) track.update(now)
        }
        x = viewport[0].value().roundToInt()
        y = viewport[1].value().roundToInt()
        width = viewport[2].value().roundToInt().coerceAtLeast(1)
        height = viewport[3].value().roundToInt().coerceAtLeast(1)
    }

    fun moving() = viewport.any { !it.settled() }

    fun isController() = controller != null && current == controller
    fun blueprintAvailable() = !ArchiveEngineeringSvg.unavailable
    fun isBlueprint() = design
    fun isSection() = design && section
    fun isPerspective() = perspective.target() == 1f
    fun isExploded() = explosion.target() == 1f
    fun displayMode() = DisplayMode(design, section)
    fun restoreDisplay(mode: DisplayMode) {
        if (design != mode.blueprint) showBlueprint(mode.blueprint)
        if (section != mode.section) toggleSection()
    }

    fun showBlueprint(enabled: Boolean) {
        design = enabled
        if (enabled) ArchiveEngineeringSvg.request()
        vectorTime.suspend()
    }
    fun toggleBlueprint() = showBlueprint(!design)
    fun toggleSection() {
        section = !section
        vectorHoverX = Int.MIN_VALUE
    }
    fun togglePerspective() = toggle(perspective)
    fun toggleExplosion() = toggle(explosion)
    fun toggleIsolate() { if (ring >= 0) isolate = !isolate }
    fun cycleRing() = selectRing(if (ring + 1 >= StarLifterGeometry.RINGS.size) -1 else ring + 1)
    fun cycleMaterial() {
        setMaterialTier(materialTier % 4 + 1)
    }

    private fun setMaterialTier(tier: Int) {
        materialTier = tier
        tierReveal.setTarget(tier.toFloat(), ArchiveDesign.now())
        ArchiveEngineeringSvg.request()
    }
    fun selectedRing() = ring
    fun isIsolated() = isolate
    fun scan() { scan = ArchiveDesign.now() }
    fun reset() {
        val now = ArchiveDesign.now()
        val zoomChanged = camera.targetZoom() != 1f
        camera.reset(now)
        if (zoomChanged) zoomSaveDue = now + ZOOM_SAVE_DELAY
        selectRing(-1)
    }

    fun suspendMotion() {
        lastRender = 0
        cancelDrag()
        saveZoom()
        StarLifterTerminalPreview.closeArchive()
    }

    fun drawCover(g: GuiGraphics, vector: Boolean, left: Int, top: Int, w: Int, h: Int, clipTop: Int, clipBottom: Int,
                  clip: Rect?) {
        if (h < 5 || w < 5 || clipBottom <= clipTop) return
        if (!vector && drawModel(g, left, top, w, h, -1f, -1f, compact = true)) return
        drawVector(g, left, top, w, h, clipTop, clipBottom, clip = clip)
    }

    private fun drawVector(g: GuiGraphics, left: Int, top: Int, w: Int, h: Int,
                           clipTop: Int, clipBottom: Int, interactive: Boolean = false, clip: Rect? = nexusClip) {
        val clipLeft = maxOf(left, clip?.x()?.toInt() ?: left)
        val clipRight = minOf(left + w, clip?.right()?.toInt() ?: Int.MAX_VALUE)
        val visibleTop = maxOf(clipTop, clip?.y()?.toInt() ?: clipTop)
        val visibleBottom = minOf(clipBottom, clip?.bottom()?.toInt() ?: Int.MAX_VALUE)
        if (clipRight <= clipLeft || visibleBottom <= visibleTop) return
        val scene = ArchiveEngineeringSvg.scene()
        // Compilation can report a missing native backend on the first visible frame.
        if (!interactive && scene == null && !blueprintAvailable() &&
            drawModel(g, left, top, w, h, -1f, -1f, compact = true)) return
        val cut = interactive && isSection()
        vectorBindings["view.assembly"] = !cut
        vectorBindings["view.section"] = cut
        val lowMotion = ArchiveDesign.reduced(ArchiveEffect.VECTOR)
        val now = ArchiveDesign.now()
        if (lowMotion) tierReveal.snap(tierReveal.target()) else tierReveal.update(now)
        val rank = tierReveal.value()
        val isolated = if (isolate) ring else -1
        if (rank != boundTier || isolated != boundIsolation) {
            boundTier = rank
            boundIsolation = isolated
            for (i in ringBindings.indices) {
                for ((tier, key) in ringBindings[i].withIndex()) {
                    val age = (rank - tier - .42f).coerceIn(0f, .58f) / .58f
                    vectorBindings[key] = when {
                        isolated >= 0 && isolated != i -> 0f
                        tier == 0 -> 1f
                        else -> age * age * (3 - 2 * age)
                    }
                }
            }
        }
        val time = vectorTime.sample(lowMotion || cut || !visual.extracting())
        if (scene != null && ArchivePerformance.measure(ArchivePerformance.Stage.SVG) {
            scene.vector.draw(g, time, left.toFloat(), top.toFloat(), w.toFloat(), h.toFloat(),
                clipLeft, visibleTop, clipRight, visibleBottom, vectorBindings)
        }) {
            if (interactive) vectorHit = VectorHit(scene, time, left, top, w, h)
        } else {
            val key = if (blueprintAvailable()) "gt_shanhai.ukn.projection.loading" else "gt_shanhai.ukn.connections.unavailable"
            ArchiveDesign.label(g, font, Component.translatable(key), left + 5,
                maxOf(clipTop, top + (h - 9) / 2), w - 10, ArchiveDesign.MUTED, .9f)
        }
    }

    private fun vectorPart(mx: Double, my: Double): StarLifterTerminalPreview.GuidePart? = vectorHit?.let { hit ->
        hit.scene.vector.hit(hit.time, hit.width.toDouble(), hit.height.toDouble(), mx - hit.x, my - hit.y,
            hit.scene.parts.keys, vectorBindings)?.let(hit.scene.parts::get)
    }

    private fun surfaceLabel(part: StarLifterTerminalPreview.GuidePart): Component =
        Component.translatable("block.gt_shanhai.star_lifter_" + part.surface.name.lowercase(Locale.ROOT))

    private fun drawModel(g: GuiGraphics, left: Int, top: Int, w: Int, h: Int,
                          mouseX: Float, mouseY: Float, compact: Boolean = false): Boolean {
        if (!StarLifterTerminalPreview.archiveReady()) return false
        val now = ArchiveDesign.now()
        val grade = quality()
        val modelMotion = !ArchiveDesign.reduced(ArchiveEffect.MODEL)
        if (modelMotion && grade != ArchiveQuality.LOW && lastRender != 0L && (visual.extracting() || !compact)) {
            ringTicks += (now - lastRender).coerceIn(0, 85) * .020
        }
        lastRender = now
        val cadence = if (grade == ArchiveQuality.MEDIUM) 2.0 else 1.0
        val phase = (ringTicks / cadence).toInt() * cadence
        val gameTick = if (!modelMotion || visual == StarLifterVisualState.IDLE) phase else
            Minecraft.getInstance().level?.gameTime?.toDouble() ?: phase
        val aspect = w.toFloat() / h
        val spread = if (compact) 0f else explosion.value()
        val mode = when {
            !modelMotion || compact || grade == ArchiveQuality.LOW || grade == ArchiveQuality.MEDIUM -> StarLifterMotion.MINIMAL
            grade == ArchiveQuality.MAX -> StarLifterMotion.FULL
            else -> StarLifterMotion.STANDARD
        }
        val view = StarLifterTerminalPreview.View(
            camera.yaw(), camera.pitch(), if (compact) 1f else camera.zoom(),
            if (compact) 0f else camera.panX(), if (compact) 0f else camera.panY(), 0f,
            phase, ring.coerceAtLeast(0), isolate && !compact, 0f, if (visual.extracting()) 1f else 0f, mode,
            visual, phase, gameTick, StarLifterTerminalPreview.fitSpan(aspect, 0f) * (1 + spread * .22f),
            .8f, 1f, 1f, .91f, emphasis.value(), 1f, 1 - perspective.value(), perspective.value(),
            null, materialTier, spread)
        ArchivePerformance.measure(ArchivePerformance.Stage.MODEL) {
            if (!compact && moving()) {
                StarLifterTerminalPreview.drawArchive(g, left.toFloat(), top.toFloat(), w.toFloat(), h.toFloat(), view, mouseX, mouseY,
                    reserveWidth, reserveHeight)
            } else StarLifterTerminalPreview.drawArchive(g, left.toFloat(), top.toFloat(), w.toFloat(), h.toFloat(), view, mouseX, mouseY)
        }
        return true
    }

    private fun zoom(delta: Double, x: Double, y: Double, now: Long) {
        val before = camera.targetZoom()
        camera.wheel(delta, x, y, now)
        if (before != camera.targetZoom()) zoomSaveDue = now + ZOOM_SAVE_DELAY
    }

    private fun saveZoom() {
        if (zoomSaveDue == 0L) return
        zoomSaveDue = 0L
        val zoom = camera.targetZoom()
        if (Config.knowledgeModelZoom().toFloat() != zoom) Config.knowledgeModelZoom(zoom.toString().toDouble())
    }

    private fun toggle(track: Spring) {
        track.setTarget(1 - track.target(), ArchiveDesign.now())
    }

    private fun selectRing(index: Int) {
        if (index != guidePart?.ring) guidePart = null
        ring = index
        if (ring < 0) isolate = false
        emphasis.setTarget(if (index < 0) 0f else 1f, ArchiveDesign.now())
    }

    fun inspector(pane: ArchivePane): List<ArchivePane.Block> = buildList {
        val title = Component.translatable("gt_shanhai.ukn.navigation.inspector")
        add(ArchivePane.Block("projection-inspector", 19, emptyList()) { g, x, y, _, _, _ ->
            ArchiveDesign.label(g, font, title, x + 2, y + 2, pane.contentWidth - 4, ArchiveDesign.GOLD)
        })
        for ((index, geometry) in StarLifterGeometry.RINGS.withIndex()) {
            val radius = geometry.radius() * StarLifterGeometry.DEFAULT_RADIUS
            val diameter = (radius * 20).roundToInt() / 10.0
            val label = Component.translatable("gt_shanhai.ukn.projection.ring", index + 1, diameter)
            val name = Component.translatable("gt_shanhai.ukn.projection.ring_name", index + 1)
            val measurement = Component.literal("Ø $diameter")
            val measurementWidth = font.width(measurement)
            val action = ArchivePane.Action("ring-$index", label, 0, 0, pane.contentWidth, 20) {
                selectRing(if (ring == index) -1 else index)
            }.also { it.tooltip = true }
            add(ArchivePane.Block(action.id, 23, listOf(action)) { g, x, y, mx, my, now ->
                pane.hover(action, g, x, y, mx, my, now, selected = ring == index, drawLabel = false)
                val edge = x + pane.contentWidth - measurementWidth - 5
                ArchiveDesign.label(g, font, name, x + 5, y + 6, edge - x - 9,
                    if (ring == index) ArchiveDesign.CYAN else ArchiveDesign.TEXT)
                ArchiveDesign.label(g, font, measurement, edge, y + 6, measurementWidth, ArchiveDesign.GOLD)
            })
        }
    }

    override fun renderWidget(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        val product = current ?: return
        val now = ArchiveDesign.now()
        if (moving()) advanceBounds(now)
        if (zoomSaveDue != 0L && now >= zoomSaveDue) saveZoom()
        guideHit = IntRange.EMPTY to IntRange.EMPTY
        vectorHit = null
        val reduced = ArchiveDesign.reduced(ArchiveEffect.MODEL)
        val viewportTop = y + 21
        val viewportHeight = (height - 42).coerceAtLeast(1)
        size = viewportHeight
        val viewportWidth = width - 4
        val ink = accent()
        ArchiveDesign.box(g, x, y, width, height, ArchiveDesign.WELL, if (isFocused) ink else ArchiveDesign.LINE)
        val title = when {
            !isController() || !design -> readout
            section -> Component.translatable("gt_shanhai.ukn.projection.section")
            else -> ArchiveDesign.ui("blueprint")
        }
        ArchiveDesign.label(g, font, title,
            x + 9, y + 8, width - 18, ink)
        if (viewportWidth <= 0 || viewportHeight <= 4) return
        g.fill(x + 8, viewportTop - 1, x + width - 8, viewportTop, ArchiveDesign.alpha(ink, .23f))
        for (track in tracks) {
            if (reduced) track.snap(track.target()) else track.update(now)
        }
        camera.advance(now, reduced)
        g.enableScissor(x + 2, viewportTop, x + width - 2, viewportTop + viewportHeight)
        try {
            val middleX = x + width / 2
            val middleY = viewportTop + viewportHeight / 2
            val grid = ArchiveDesign.alpha(ink, .11f)
            for (dx in x + (middleX - x) % 24..x + width step 24) {
                g.fill(dx, viewportTop, dx + 1, viewportTop + viewportHeight, grid)
            }
            for (dy in viewportTop + (middleY - viewportTop) % 24..viewportTop + viewportHeight step 24) {
                g.fill(x, dy, x + width, dy + 1, grid)
            }
            if (isController() && !design && drawModel(g, x + 2, viewportTop, viewportWidth, viewportHeight,
                    (mx - x - 2f) / viewportWidth, (my - viewportTop.toFloat()) / viewportHeight)) {
                guidePart?.takeIf { !isolate || it.ring == ring }?.let { part ->
                    StarLifterTerminalPreview.guideAnchor(part)?.let { point ->
                        val px = x + 2 + (point.x * viewportWidth).roundToInt()
                        val py = viewportTop + (point.y * viewportHeight).roundToInt()
                        val scale = point.z.coerceIn(.83f, 1.18f)
                        val labelWidth = ((font.width(guideLabel) + 12) * scale).roundToInt()
                            .coerceIn(12, viewportWidth.coerceAtLeast(12))
                        val left = (px + 12).coerceIn(x + 2, (x + width - labelWidth - 2).coerceAtLeast(x + 2))
                        val top = (py - 21).coerceIn(viewportTop, (viewportTop + viewportHeight - 18).coerceAtLeast(viewportTop))
                        val ink = ArchiveDesign.GOLD
                        ResearchInk(g).line(px.toDouble(), py.toDouble(), left.toDouble(), top + 9.0, ink, 1.0)
                        g.fill(px - 2, py - 2, px + 3, py + 3, ink)
                        ArchiveDesign.box(g, left, top, labelWidth, 17, ArchiveDesign.WELL, ink)
                        ArchiveDesign.label(g, font, guideLabel, left + 4, top + 4, labelWidth - 8, ink)
                        guideHit = (left until left + labelWidth) to (top until top + 17)
                    }
                }
            } else if (isController()) {
                drawVector(g, x + 2, viewportTop, viewportWidth, viewportHeight, viewportTop,
                    viewportTop + viewportHeight, interactive = true)
                if (mx !in x + 2 until x + width - 2 || my !in viewportTop until viewportTop + viewportHeight) {
                    vectorHover = null
                    vectorHoverX = Int.MIN_VALUE
                } else if (now >= vectorHoverAt && (mx != vectorHoverX || my != vectorHoverY)) {
                    vectorHover = vectorPart(mx.toDouble(), my.toDouble())
                    vectorHoverX = mx
                    vectorHoverY = my
                    vectorHoverAt = now + 80
                }
                if (vectorHover != null) g.renderOutline(mx - 3, my - 3, 7, 7, ArchiveDesign.GOLD)
            } else {
                part?.let { stack ->
                    ArchivePerformance.measure(ArchivePerformance.Stage.MODEL) {
                        itemViewport.draw(g, stack, NativeItemViewport.Camera(camera.yaw() + .48f, camera.pitch() - .46f,
                            camera.zoom(), camera.panX(), camera.panY()), x + 2, viewportTop, viewportWidth, viewportHeight)
                    }
                }
            }
            if (now - scan in 0..1000 && !reduced) {
                val beam = viewportTop + ((now - scan) / 1000f * viewportHeight).roundToInt()
                g.fillGradient(x + 2, (beam - 16).coerceAtLeast(viewportTop), x + width - 2, beam, 0, 0x3835cdd4)
                g.fill(x + 2, beam, x + width - 2, beam + 1, 0x8068d9dc.toInt())
            }
            if (entrance.value() < 1) {
                g.fill(x + 2, viewportTop, x + width - 2, viewportTop + viewportHeight,
                    ArchiveDesign.alpha(ArchiveDesign.WELL, 1 - entrance.value()))
            }
        } finally {
            g.disableScissor()
        }
        val hoveredPart = vectorHover.takeIf { design }
        val selectedPart = guidePart
        val bottomLabel = when {
            !isController() -> ArchiveDesign.code(product.model)
            hoveredPart != null -> surfaceLabel(hoveredPart)
            design && selectedPart != null -> if (guideLabel.string.isEmpty()) surfaceLabel(selectedPart) else guideLabel
            ring >= 0 -> ArchiveDesign.ui("selected_ring", ring + 1, (StarLifterGeometry.RINGS[ring].radius() *
                StarLifterGeometry.DEFAULT_RADIUS * 10).roundToInt() / 10.0)
            design -> StarLifterStructure.specifications().let { spec ->
                Component.translatable("gt_shanhai.star_lifter.dossier.dimensions", spec.front(), spec.up(), spec.right())
            }
            else -> ArchiveDesign.ui("projection_help")
        }
        ArchiveDesign.label(g, font, bottomLabel, x + 9, y + height - 14, width - 18, ArchiveDesign.MUTED)
    }

    override fun mouseClicked(mx: Double, my: Double, button: Int): Boolean {
        if (button == 0 && vectorHit?.let { mx >= it.x && mx < it.x + it.width && my >= it.y && my < it.y + it.height } == true) {
            vectorPress = true
            return true
        }
        if (isController() && design || button !in 0..2 || !insideModel(mx, my)) return false
        cameraBeforeDrag = camera.pose()
        camera.begin(button, ArchiveDesign.now())
        return true
    }

    override fun mouseDragged(mx: Double, my: Double, button: Int, dx: Double, dy: Double): Boolean {
        if (!camera.owns(button)) return false
        camera.drag(dx, dy, width, size.coerceAtLeast(1), ArchiveDesign.now())
        return true
    }

    override fun mouseReleased(mx: Double, my: Double, button: Int): Boolean {
        if (button == 0 && vectorPress) {
            vectorPress = false
            val hit = vectorPart(mx, my)
            if (hit == null) {
                guidePart = null
                selectRing(-1)
            } else {
                annotate(hit, Component.empty())
                onGuidePart?.invoke(hit)
            }
            return true
        }
        if (!camera.owns(button)) return false
        val click = camera.release(ArchiveDesign.now())
        cameraBeforeDrag = null
        if (click && isController() && insideModel(mx, my)) {
            val ux = ((mx - x - 2) / (width - 4)).toFloat()
            val uy = ((my - y - 21) / size).toFloat()
            val hit = if (mx.toInt() in guideHit.first && my.toInt() in guideHit.second) guidePart
                else StarLifterTerminalPreview.pickGuidePart(ux, uy)
            selectRing(hit?.ring ?: -1)
            hit?.let { onGuidePart?.invoke(it) }
        }
        return true
    }

    private fun insideModel(mx: Double, my: Double) = visible && mx >= x + 2 && mx < x + width - 2 &&
        my >= y + 21 && my < y + height - 21

    fun cancelDrag(): Boolean {
        if (vectorPress) {
            vectorPress = false
            return true
        }
        val pose = cameraBeforeDrag ?: return false
        val now = ArchiveDesign.now()
        cameraBeforeDrag = null
        camera.cancel(now)
        camera.restore(pose, now, true)
        return true
    }

    override fun mouseScrolled(mx: Double, my: Double, amount: Double): Boolean {
        if (isController() && design || !insideModel(mx, my)) return false
        zoom(amount, ((mx - x - 2) / (width - 4)) - .5, ((my - y - 21) / size.coerceAtLeast(1)) - .5, ArchiveDesign.now())
        return true
    }

    override fun keyPressed(key: Int, scan: Int, mods: Int): Boolean {
        if (!isFocused) return false
        if (isController() && design) {
            if (key !in ArchiveButton.ACTIVATE) return false
            val hit = guidePart
            if (hit == null || onGuidePart?.invoke(hit) != true) cycleRing()
            return true
        }
        val now = ArchiveDesign.now()
        when (key) {
            GLFW.GLFW_KEY_EQUAL, GLFW.GLFW_KEY_KP_ADD -> zoom(1.0, 0.0, 0.0, now)
            GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_KP_SUBTRACT -> zoom(-1.0, 0.0, 0.0, now)
            GLFW.GLFW_KEY_HOME -> reset()
            GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN -> {
                camera.begin(0, now)
                camera.drag(when (key) { GLFW.GLFW_KEY_LEFT -> -4.0; GLFW.GLFW_KEY_RIGHT -> 4.0; else -> 0.0 },
                    when (key) { GLFW.GLFW_KEY_UP -> -4.0; GLFW.GLFW_KEY_DOWN -> 4.0; else -> 0.0 }, width, height, now)
                camera.release(now + 91)
            }
            in ArchiveButton.ACTIVATE -> {
                if (!isController()) return false
                val hit = guidePart
                if (hit == null || onGuidePart?.invoke(hit) != true) cycleRing()
            }
            else -> return false
        }
        return true
    }

    override fun updateWidgetNarration(output: NarrationElementOutput) = defaultButtonNarrationText(output)

    fun close() {
        saveZoom()
        itemViewport.close()
        camera.close()
        StarLifterTerminalPreview.closeArchive()
    }

    private companion object {
        const val ZOOM_SAVE_DELAY = 600L
    }
}
