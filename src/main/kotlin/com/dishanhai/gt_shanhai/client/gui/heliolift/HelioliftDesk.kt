package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Beam
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier
import net.minecraft.core.BlockPos
import kotlin.math.roundToInt

/** The source mod's stage-five budget with spectral scaling. Never converted to items or EU. */
internal enum class ReferenceStar(val tier: Tier, val minerals: Int, val upkeep: String, val color: Int) {
    M(Tier.STANDARD, 1000, "75", 0xffef886a.toInt()),
    K(Tier.STANDARD, 1500, "112.5", 0xffffac72.toInt()),
    G(Tier.STANDARD, 2000, "150", 0xffffd790.toInt()),
    F(Tier.STANDARD, 2500, "187.5", 0xfffff0cc.toInt()),
    A(Tier.AB, 3000, "225", 0xffddf6ff.toInt()),
    B(Tier.AB, 5000, "375", 0xff94d1ff.toInt()),
    O(Tier.O, 10000, "750", 0xff9faeff.toInt());

    companion object {
        fun representative(tier: Tier) = when (tier) {
            Tier.STANDARD -> G
            Tier.AB -> B
            Tier.O -> O
        }
    }
}

/** Stable scene ids for heliolift_sky, independent of the mode key arrangement. */
internal enum class StationPage(val key: String, val sky: Int) {
    SITE("site", 0), PATHS("paths", 1), PLAN("plan", 2), STARS("stars", 3), THEORY("theory", 4);

    fun illustration(tier: Tier, selected: ReferenceStar) =
        if (this == STARS) selected else ReferenceStar.representative(tier)
}

/** A single closed turn drives the existing model and the background, even after a dropped frame. */
internal fun helioliftPhase(millis: Long, reducedMotion: Boolean) =
    if (reducedMotion) 0f else (millis % 18000L) * .00034906585f

// Bright dividers lose the boundary of a pale fill. Keep the unfilled track dark in both themes.
internal fun meterTrack(highContrast: Boolean) =
    if (highContrast) 0xff202e42.toInt() else 0xff334258.toInt()

internal fun List<HelioliftSurvey.Channel>.firstFault() = indexOfFirst {
    it.status() == HelioliftSurvey.Status.LENS || it.status() == HelioliftSurvey.Status.BLOCKED
}

/** Unloaded cells are not evidence of damage. Keep the blueprint's original channel numbers. */
internal fun firstDiagnostic(channels: List<HelioliftSurvey.Channel>): Int {
    val fault = channels.firstFault()
    if (fault >= 0) return fault
    return channels.indexOfFirst { it.status() == HelioliftSurvey.Status.UNLOADED }.coerceAtLeast(0)
}

/** Both lenses are checked before the first air cell. Nothing beyond a failed check is inferred. */
internal data class BeamTrace(val clear: Int, val fault: Int? = null, val end: Int? = null)

internal fun traceBeam(beam: Beam, center: BlockPos, channel: HelioliftSurvey.Channel): BeamTrace {
    if (channel.status() == HelioliftSurvey.Status.CLEAR) return BeamTrace(beam.path().size)
    val cell = channel.issue()?.subtract(center) ?: return BeamTrace(0)
    if (cell == beam.source()) return BeamTrace(0, end = 0)
    if (cell == beam.sink()) return BeamTrace(0, end = 1)
    val index = beam.path().indexOf(cell)
    return if (index < 0) BeamTrace(0) else BeamTrace(index, fault = index)
}

/** All measurements are GUI units. The camera, glass clips and input use this same moving split. */
internal class HelioliftDesk @JvmOverloads constructor(val width: Int, val height: Int, private val slim: Boolean = false) {
    val scale = minOf(width / 660f, height / 368f).coerceIn(1f, 1.65f)
    fun u(n: Int) = (n * scale).roundToInt()
    val narrow = width < u(430) || height < u(245)
    val short = height < u(214)
    val paired = width < u(560) || height < u(300)
    val roomy = !paired
    val compact = paired
    val margin = u(if (narrow) 5 else 10)
    val gap = u(if (short) 4 else if (narrow) 5 else 8)
    val pad = u(4)
    val button = u(if (narrow) 16 else if (paired) 17 else 19)
    val indexY = margin + u(3)
    val headerHeight = u(when {
        short -> 31
        narrow -> 36
        paired -> 44
        else -> 37
    })
    val indexLine = margin + headerHeight
    val emblemSize = u(if (short) 10 else if (narrow) 13 else 16)
    val emblemX = margin + pad + u(1)
    fun emblemY(anchored: Boolean) = margin + if (roomy && !anchored) (headerHeight - u(22)) / 2
        else u(if (short) 2 else 3)
    val railTop = indexLine + gap
    val closeX = width - margin - pad - button
    val toggleX = closeX - button - u(3)
    val skyX = toggleX - button - u(3)
    val statusX = if (paired) margin + pad else skyX - u(5) - ((width - margin * 2) * .39f).roundToInt()
    val statusEnd = if (paired) closeX + button else skyX - u(5)
    val tierY = if (paired) indexLine - button - u(2) else margin + (headerHeight - button) / 2
    val headerButtonY = if (roomy) tierY else indexY
    fun tierStart(index: Int): Int {
        val space = minOf(statusEnd - statusX, u(192))
        val first = (space * .386f).roundToInt()
        return statusX + if (index == 0) 0 else first + (space - first) * (index - 1) / 2
    }

    // Wide consoles use labels. On medium screens the same five buttons take two columns.
    // A single icon rail saves the model on the minimum 320 × 174 canvas.
    val grid = paired && !narrow && !slim
    val labelled = roomy && !slim
    val navWidth = u(when {
        labelled -> 94
        grid -> 48
        narrow -> 23
        else -> 28
    })
    val modeHeight = u(if (grid) 20 else if (narrow) 15 else 18)
    private val pitch = modeHeight + u(if (narrow) 1 else 2)
    val directoryHeight = if (grid) modeHeight else u(if (narrow) 14 else 15)
    private val keyOffset = if (grid) 0 else directoryHeight + u(if (narrow) 1 else 2)
    private val navPad = u(if (narrow) 2 else 3)
    val navHeight = 2 * navPad + keyOffset + (if (grid) 3 else 5) * pitch - (pitch - modeHeight)
    fun modeX(i: Int) = margin + navPad + if (grid) (i % 2) * (modeHeight + u(2)) else 0
    fun modeY(i: Int) = railTop + navPad + keyOffset + (if (grid) i / 2 else i) * pitch
    val modeWidth = if (grid) modeHeight else navWidth - 2 * navPad
    val directoryX = if (grid) modeX(5) else margin + navPad
    val directoryY = if (grid) modeY(5) else railTop + navPad
    var viewportX = margin + navWidth + gap
        private set

    private val fraction = when {
        narrow -> .42f
        paired -> .315f
        else -> .25f
    }
    val paneWidth = ((width - 2 * margin) * fraction).roundToInt().coerceIn(u(156), u(232))
    private val panel = paneWidth + margin + gap
    val panelX = width - panel
    var split = panelX
        private set
    val paneX get() = split + gap
    val left get() = paneX + pad
    val span = paneWidth - 2 * pad
    val right get() = left + span

    val toolSize = u(if (narrow) 15 else 17)
    val toolStep = toolSize + u(1)
    val percentWidth = u(if (narrow) 23 else 27)
    val toolWidth = 2 * u(1) + 4 * toolStep + u(4) + percentWidth + toolSize
    // On a two-line header the status or tier occupies the lower row, leaving the
    // upper row free for the camera tools. A short header keeps a separate strip.
    private val bridgeStart = (if (paired) skyX else statusX) - gap - toolWidth
    val bridged = !narrow && bridgeStart >= maxOf(viewportX + u(3), margin + u(134))
    val toolX = if (bridged) bridgeStart else viewportX + u(3)
    val toolY = when {
        !bridged -> railTop + u(3)
        paired -> indexY
        else -> margin + (headerHeight - toolSize) / 2
    }
    val titleEnd = (if (bridged) toolX else if (paired) skyX else statusX) - u(5)
    fun toolStart(i: Int) = toolX + u(1) + i * toolStep +
        (if (i >= 2) u(4) else 0) + (if (i >= 3) percentWidth else 0)
    // Only the top edge is reserved while the camera controls are visible. The lens never resizes.
    val viewBarWidth = minOf(width - margin * 2, u(484))
    val viewBarX = (width - viewBarWidth) / 2
    val viewBackX = viewBarX + viewBarWidth - pad - button
    fun viewToolX(i: Int) = viewBackX - pad * 2 - button - (3 - i) * (button + u(1)) -
        if (i < 3) percentWidth else 0
    fun viewX(i: Int) = viewToolX(0) - pad * 2 - button - (3 - i) * (button + u(1))
    val viewTitleWidth = viewX(0) - viewBarX - 3 * pad
    val viewBarEnd = indexY + button + u(3)
    fun viewBarAt(x: Double, y: Double) = x >= viewBarX && x < viewBarX + viewBarWidth &&
        y >= margin && y < viewBarEnd
    val head = if (bridged) railTop else toolY + toolSize + u(4)
    val dockHeight = u(if (short) 20 else if (narrow) 22 else 24)
    val dock = height - margin - dockHeight - gap
    val actionY = dock + gap + u(3)
    val actionHeight = dockHeight - u(6)
    val cx get() = (viewportX + split) / 2
    val cy get() = (head + dock) / 2
    val diameter get() = (minOf(split - viewportX, dock - head) - u(4)).coerceAtLeast(4)
    val skyDiameter get() = minOf((split - viewportX) * .998f, (dock - head) * 1.012f).coerceAtLeast(4f)

    val body = railTop + pad
    val foot = dock
    // Leave all other pages and the compact controls reachable without opening a popover.
    val rackTop = railTop + navHeight + gap
    private val rackGap = u(1)
    val slot = (navWidth - 2 * pad - 3 * rackGap) / 4
    private val rackSpan = 4 * slot + 3 * rackGap
    val rackHeight = 2 * pad + u(13) + rackSpan
    val hasRack = labelled && rackTop + rackHeight <= foot
    fun partX(index: Int) = margin + (navWidth - rackSpan) / 2 + index % 4 * (slot + rackGap)
    fun partY(index: Int) = rackTop + pad + u(13) + index / 4 * (slot + rackGap)
    val dialHeight = u(48)
    val dialY = foot - dialHeight
    fun hasDial(withRack: Boolean) = labelled && dialY >= if (withRack) rackTop + rackHeight + gap else rackTop
    val skyTop = railTop
    val skyBottom = height - margin
    val rowSize = if (narrow) 8 else 9
    val rowGap = if (compact) 4 else 6
    val channelGap = u(1)
    val paneGap = u(if (roomy && foot - railTop >= u(240)) 8 else 4)
    val siteRail = if (narrow) u(14) else u(12) + paneGap
    val meterHeight = if (narrow) u(31) else u(33) + paneGap
    private val bankHeight = button + pad + paneGap
    val pinMeter = foot - body - siteRail - bankHeight - meterHeight - paneGap >= u(40)
    fun channelTop(page: StationPage) = if (page == StationPage.SITE) body + siteRail else body
    fun channelEnd(page: StationPage) = channelTop(page) + bankHeight
    fun detailTop(page: StationPage) = when (page) {
        StationPage.SITE -> channelEnd(page) + if (pinMeter) meterHeight + paneGap else 0
        StationPage.PATHS -> channelEnd(page)
        else -> body
    }
    fun pageStep(page: StationPage) = minOf(u(52), (foot - detailTop(page) - u(20)).coerceAtLeast(1))

    // Whole lines ensure that a scrolled-off control has no residual mouse target in the clip.
    fun productionTop(page: StationPage) = channelEnd(page) + button + pad
    val productionPitch = u(rowSize + rowGap)
    fun productionRows(page: StationPage) = ((foot - pad - productionTop(page)) / productionPitch).coerceAtLeast(1)
    fun productionY(page: StationPage, line: Int) = productionTop(page) + line * productionPitch
    fun productionStep(page: StationPage) = (productionRows(page) - 1).coerceAtLeast(1)

    /** Keep the selected row and as much of its expanded text as fits in the actual line budget. */
    fun productionOffset(page: StationPage, offset: Int, limit: Int, line: Int, end: Int = line + 1): Int {
        val capacity = productionRows(page)
        val top = offset.coerceIn(0, limit)
        val start = if (line in top until top + capacity) top else (line - 1).coerceIn(0, limit)
        return maxOf(start, minOf(line, end - capacity)).coerceAtMost(limit)
    }

    fun sourceWidth(actions: Int) = ((width - actions) / 2 - margin - gap).coerceIn(0, u(if (narrow) 63 else 76))

    fun actionX(actions: Int): Int {
        val middle = (width - actions) / 2
        if (!roomy) return middle
        val limit = margin + gap + sourceWidth(actions)
        // The drawer can slide, but a pressed action must not move away from the pointer.
        return ((viewportX + panelX - actions) / 2).coerceIn(minOf(limit, middle), maxOf(width - actions - limit, middle))
    }

    val spectrumPitch = ((foot - body - u(45)) / ReferenceStar.entries.size).coerceIn(u(11), u(22))
    fun reveal(star: ReferenceStar): Int =
        (u(13) + (star.ordinal + 1) * spectrumPitch - (foot - body)).coerceAtLeast(0)

    fun positionInspector(open: Float) {
        split = width - (panel * open.coerceIn(0f, 1f)).roundToInt()
    }

    private var movingModel: HelioliftDesk? = null

    /** Keep the open drawer's native target while sliding. Only the optical frame moves.
     * Picking, projected pins and the block view all use its translated coordinates. */
    fun modelViewport(): HelioliftDesk? {
        val edge = if (split == width) width else panelX
        if (edge - viewportX < 4 || dock - head < 4) return null
        if (edge == split) return this
        val model = movingModel ?: HelioliftDesk(width, height, slim).also { movingModel = it }
        val shift = cx - (viewportX + panelX) / 2
        model.viewportX = viewportX + shift
        model.split = panelX + shift
        return model
    }

    fun inScene(x: Double, y: Double) = x >= viewportX && x < split && y >= head && y < dock
    fun inReadout(x: Double, y: Double) = x >= split && x < width && y >= body && y < foot
    fun cameraArea(x: Double, y: Double) = inScene(x, y)

    fun channelStart(index: Int, count: Int) = left + (span + channelGap) * index / count
    fun channelAt(page: StationPage, count: Int, x: Double, y: Double): Int? {
        if (page != StationPage.SITE && page != StationPage.PATHS) return null
        if (!inReadout(x, y) || x < left || x >= right || count <= 0) return null
        val offset = y - channelTop(page)
        if (offset < 0 || offset >= button) return null
        val index = ((x.toInt() - left + 1) * count - 1) / (span + channelGap)
        return index.takeIf { x < channelStart(it + 1, count) - channelGap }
    }

    fun starAt(x: Double, y: Double, scroll: Int): ReferenceStar? {
        if (!inReadout(x, y) || x < left || x >= right) return null
        val row = y.toInt() - body + scroll - u(13)
        return if (row < 0) null else ReferenceStar.entries.getOrNull(row / spectrumPitch)
    }

}

internal class HelioliftCamera {
    var yaw = START
        private set
    var pitch = ELEVATION
        private set
    val yawOffset get() = Math.IEEEremainder((yaw - START).toDouble(), TURN.toDouble()).toFloat()
    val pitchOffset get() = pitch - ELEVATION

    // The optical lens reaches its lower travel stop slightly before the block inspection camera.
    fun elevationDelta(blocks: Boolean): Float {
        if (blocks) return pitchOffset
        val base = HelioliftLens.View.OVERVIEW.pitch
        return ((base + pitchOffset).coerceIn(-1.54, 1.54) - base).toFloat()
    }

    var zoom = 1f
        private set
    private var homeYaw = START
    private var homePitch = pitch
    var dragging = false
        private set

    fun reset() {
        yaw = START
        pitch = ELEVATION
        zoom = 1f
        dragging = false
    }

    fun begin() {
        homeYaw = yaw
        homePitch = pitch
        dragging = true
    }

    fun turn(dx: Float, dy: Float) {
        if (!dx.isFinite() || !dy.isFinite()) return
        yaw = (yaw + dx) % TURN
        pitch = (pitch + dy).coerceIn(-1.54f, 1.54f)
    }

    fun end(cancel: Boolean) {
        if (dragging && cancel) {
            yaw = homeYaw
            pitch = homePitch
        }
        dragging = false
    }

    fun canZoomIn() = zoom < MAX_ZOOM
    fun canZoomOut() = zoom > MIN_ZOOM

    fun magnify(step: Double) {
        if (!dragging && step.isFinite()) zoom = (zoom + step.toFloat() * .12f).coerceIn(MIN_ZOOM, MAX_ZOOM)
    }

    private companion object {
        const val START = -.39f
        const val ELEVATION = .52f
        const val TURN = 6.2831855f
        const val MIN_ZOOM = .68f
        const val MAX_ZOOM = 2.35f
    }
}
