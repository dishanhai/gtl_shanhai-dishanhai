package com.dishanhai.gt_shanhai.client.culture

import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.guide.ArchivePerformance
import com.dishanhai.gt_shanhai.client.guide.GuideResources
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.common.culture.CultureNotice
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.config.CultureDisplayConfig
import com.dishanhai.uge.GuideId
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.toasts.Toast
import net.minecraft.network.chat.Component
import net.minecraft.util.FormattedCharSequence
import kotlin.math.roundToInt

internal object CultureArt {
    private val orbit = GuideId("gt_shanhai", "guide/shared/blueprints/culture_orbit.svg")
    private val archive = GuideId("gt_shanhai", "guide/shared/blueprints/culture_archive.svg")

    fun reduced() = D.reduced() || CultureDisplayConfig.get().motion() != CultureDisplayConfig.Motion.FULL

    fun draw(g: GuiGraphics, x: Int, y: Int, size: Int, seconds: Double, icon: String = "", animation: String = "orbit") =
        ArchivePerformance.measure(ArchivePerformance.Stage.SVG) {
            val path = icon.takeIf { it.endsWith(".svg") && ':' in it }
                ?.let {
                    try {
                        GuideId.parse(it)
                    } catch (_: IllegalArgumentException) {
                        null
                    }
                }
            val scene = GuideResources.vector(if (animation == "archive" || animation == "imagination") archive else orbit)
            val time = if (reduced()) 2.4 else seconds.coerceIn(0.0, 2.4)
            val rendered = scene?.draw(g, time, x.toFloat(), y.toFloat(), size.toFloat(), size.toFloat(),
                x, y, x + size, y + size, emptyMap<String, Any>()) == true
            val symbol = path?.let(GuideResources::vector)
            val inset = size / 4
            val side = size - 2 * inset
            if (symbol != null) symbol.draw(g, time, (x + inset).toFloat(), (y + inset).toFloat(), side.toFloat(), side.toFloat(),
                x, y, x + size, y + size, emptyMap<String, Any>())
            else if (!rendered) BrandClient.draw(g, BrandRegistry.GROUP, x.toFloat(), y.toFloat(), size.toFloat())
        }
}

internal class CultureToast(val notice: CultureNotice) {
    internal data class Layout(val x: Int, val y: Int, val width: Int, val bodyLines: Int, val header: Int, val slide: Int)

    companion object {
        private const val MARGIN = 8
        private const val SLIDE = 8
        private const val HEADER_HEIGHT = 32
        private const val MIN_WIDTH = 120
        private const val COMPACT_WIDTH = 80
        private const val MAX_WIDTH = 244
        private const val MAX_BODY_LINES = 5
        private const val COMPACT_BODY_LINES = 3
        private const val NATIVE_TOAST_WIDTH = 160
        private const val NATIVE_STACK_HEIGHT = 5 * Toast.SLOT_HEIGHT
        private const val HOTBAR_MARGIN = 24
        private const val WORLD_TOP_FRACTION = .56

        internal fun layout(guiWidth: Int, guiHeight: Int, lineHeight: Int, worldHud: Boolean): Layout? {
            val leftWidth = guiWidth - NATIVE_TOAST_WIDTH - 2 * MARGIN
            val worldTop = (guiHeight * WORLD_TOP_FRACTION).toInt()
            val compactHud = worldHud && worldTop < NATIVE_STACK_HEIGHT + MARGIN
            val preferredTop = when {
                compactHud -> guiHeight / 2 + 4
                worldHud -> worldTop
                else -> MARGIN
            }
            val belowStack = maxOf(preferredTop, NATIVE_STACK_HEIGHT + MARGIN)
            val bottomMargin = if (worldHud) HOTBAR_MARGIN else MARGIN
            val slide = if (compactHud) 0 else SLIDE
            val header = if (compactHud) 30 else HEADER_HEIGHT
            val textBottom = guiHeight - bottomMargin - slide - header
            val useLeftLane = preferredTop < belowStack && (leftWidth >= MIN_WIDTH || textBottom - belowStack < lineHeight)
            val top = if (useLeftLane) preferredTop else belowStack
            val width = minOf(MAX_WIDTH, if (useLeftLane) leftWidth else guiWidth - 2 * MARGIN)
            val lines = ((textBottom - top) / lineHeight).coerceAtMost(if (compactHud) COMPACT_BODY_LINES else MAX_BODY_LINES)
            if (width < (if (useLeftLane) COMPACT_WIDTH else MIN_WIDTH) || lines < 1) return null
            val x = if (worldHud && !useLeftLane) (guiWidth - width) / 2 else MARGIN
            return Layout(x, top, width, lines, header, slide)
        }
    }

    var dismissed = false
    var painted = false
        private set
    private var began = D.now()
    private var pausedAt: Long? = null
    private val duration = notice.durationTicks().coerceIn(20, 600) * 50L
    val finished get() = dismissed || (pausedAt ?: D.now()) - began >= duration
    private val font = Minecraft.getInstance().font
    private var lastWidth = 0
    private var body = emptyList<FormattedCharSequence>()
    private val ink = CultureCatalog.current.departments[notice.department()]?.color
        ?: if (notice.rarityRank() >= 2) D.GOLD else D.CYAN
    private val headline = EasterEggClient.component(notice.title())
    private val department = CultureCatalog.current.departments[notice.department()]?.name?.let(Component::translatable)
        ?: CultureClient.text("notification")
    private val marker = if (notice.preview()) CultureClient.text("preview").copy().append(" · ").append(department) else department

    fun pause(paused: Boolean) {
        val pausedSince = pausedAt
        if (paused && pausedSince == null) pausedAt = D.now()
        if (!paused && pausedSince != null) {
            began += D.now() - pausedSince
            pausedAt = null
        }
    }

    fun render(g: GuiGraphics, worldHud: Boolean, reserved: Layout? = null) {
        if (finished || pausedAt != null) return
        val layout = reserved ?: layout(g.guiWidth(), g.guiHeight(), font.lineHeight, worldHud) ?: return
        val elapsed = D.now() - began
        val motion = !CultureArt.reduced()
        val width = layout.width
        if (lastWidth != width) {
            lastWidth = width
            body = font.split(EasterEggClient.component(notice.content()), width - 43).take(MAX_BODY_LINES)
        }
        val lines = minOf(body.size, layout.bodyLines)
        val height = layout.header + lines * font.lineHeight
        val rise = if (motion) (1f - minOf(elapsed / 170f, (duration - elapsed) / 150f)).coerceIn(0f, 1f) else 0f
        val x = layout.x
        val y = layout.y + (layout.slide * rise).roundToInt()
        D.box(g, x, y, width, height, D.HEADER, D.LINE, 4f)
        g.fill(x, y + 4, x + 2, y + height - 4, ink)
        if (notice.rarityRank() >= 2) {
            CultureArt.draw(g, x + 7, y + 7, 21, elapsed / 1000.0, notice.icon(),
                if (notice.rarity() == "fantasy") "imagination" else notice.animation())
        }
        else BrandClient.draw(g, BrandRegistry.GROUP, x + 7f, y + 7f, 20f)
        D.label(g, font, marker, x + 34, y + 5, width - 42, ink)
        D.label(g, font, headline, x + 34, y + 16, width - 42)
        for (index in 0 until lines) {
            g.drawString(font, body[index], x + 34, y + 28 + index * font.lineHeight, D.BODY, false)
        }
        if (motion && notice.rarityRank() >= 2) {
            val sweep = ((width - 10) * (elapsed / 700f).coerceAtMost(1f)).roundToInt()
            g.fill(x + 4, y + height - 2, x + 4 + sweep, y + height - 1, D.alpha(ink, .55f))
        }
        painted = true
    }
}
