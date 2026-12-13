package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.renderer.preview.AstralPalette
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass

import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ArchiveEffect
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig as Config
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.materials
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.dishanhai.sh_better_ui.client.gui.scaled.UiTextField
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPageSlide
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds
import com.dishanhai.sh_better_ui.client.gui.layout.AlignmentGeometry.Rect
import com.dishanhai.sh_better_ui.client.visual.NativeRichTextBlock
import com.dishanhai.sh_better_ui.kernel.api.UiId
import com.dishanhai.sh_better_ui.kernel.api.layout.SmoothVerticalScroll
import com.dishanhai.sh_better_ui.kernel.api.layout.VerticalScroll
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichTextSelection
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichTextGraphemes
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichLayoutSnapshot
import com.ibm.icu.text.BreakIterator
import com.mojang.math.Axis
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.narration.NarratedElementType
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.sounds.SoundEvents
import net.minecraft.util.FormattedCharSequence
import net.minecraft.util.Mth
import org.lwjgl.glfw.GLFW
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Universe United design tokens and presentation adapters for native focus and UUK scrolling. */
internal object ArchiveDesign {
    const val SPACE = AstralPalette.DEEP_SPACE
    const val HEADER = AstralPalette.SPACE_ALLOY
    const val PANEL = 0xeb101a29.toInt()
    const val WELL = 0xa80a1320.toInt()
    const val LINE = 0xff27384b.toInt()
    const val DIVIDER = 0xff566f83.toInt()
    const val TEXT = AstralPalette.PRIMARY_TEXT
    const val BODY = AstralPalette.CIVILIZATION_SILVER
    const val MUTED = AstralPalette.MUTED_TEXT
    const val CYAN = 0xff71d7de.toInt()
    const val BLUE = AstralPalette.ORIGIN_BLUE
    const val TEAL = AstralPalette.SUCCESS
    const val GOLD = 0xffeac182.toInt()
    const val VIOLET = 0xffc3b1ef.toInt()
    const val ALERT = 0xfff3a392.toInt()
    const val GUTTER = 12
    const val LEADING = 13
    const val CONTROL = 20
    const val MOTION_MS = 220f
    const val BODY_SIZE = 13f
    const val NAV_SIZE = 11f
    const val TOC_SIZE = 11f
    const val CAPTION_SIZE = 10f
    const val COVER_SIZE = 25f
    const val TEXT_LEADING = 4
    fun headingSize(level: Int) = when (level) {
        1 -> 21f
        2 -> 18f
        3 -> 16f
        else -> 15f
    }

    fun text(key: String, vararg args: Any): Component =
        Component.translatable(EngineeringCatalog.TEXT + key, *args)

    fun ui(key: String, vararg args: Any): Component = text("workbench.$key", *args)
    fun code(value: String): Component = Component.literal(value)
    fun now(): Long = motion().nowMs()
    fun motionOff() = Config.knowledgeMotion() == Config.KnowledgeMotion.OFF || Config.knowledgeMotionSpeed() == 0
    fun reduced(): Boolean = motionOff() || Config.knowledgeMotion() == Config.KnowledgeMotion.REDUCED ||
        ArchiveEffect.REDUCED.enabled() || UiPreferences.configured().reducedMotion()
    fun reduced(effect: ArchiveEffect) = !effect.enabled() || reduced()
    fun motionDuration(base: Float) = base * 100f / Config.knowledgeMotionSpeed().coerceAtLeast(1)
    enum class Cue { ENTER, SELECT, FOCUS, COMPLETE }
    private var lastCue = 0L

    fun feedback(cue: Cue) {
        if (!ArchiveEffect.SOUND.enabled() || Config.engineeringVolume() <= 0f) return
        val time = now()
        if (time - lastCue in 0L..64L) return
        lastCue = time
        val pitch = when (cue) {
            Cue.ENTER -> 1.38f
            Cue.SELECT -> 1.12f
            Cue.FOCUS -> 1.52f
            Cue.COMPLETE -> 1.68f
        }
        Minecraft.getInstance().soundManager.play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME,
            pitch, Config.engineeringVolume() * .16f))
    }
    fun alpha(color: Int, amount: Float): Int =
        (color and 0xffffff) or (((color ushr 24) * amount.coerceIn(0f, 1f)).roundToInt() shl 24)

    fun box(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, fill: Int, edge: Int = 0, radius: Float = 4f) {
        materials().roundedRect(g, x.toFloat(), y.toFloat(), w.toFloat(), h.toFloat(), radius,
            if (edge == 0) 0f else .65f, edge, fill)
    }

    fun field(font: Font, x: Int, y: Int, w: Int, h: Int, label: Component, limit: Int = 96): UiTextField =
        UiTextField(font, Bounds(x, y, w, h), label, limit, UiPreferences.configured()).also {
            it.setHint(label)
            it.setAppearance(UiTextField.Appearance.QUIET)
            it.setRightClickClears(true)
        }

    fun button(font: Font, x: Int, y: Int, w: Int, h: Int, label: Component,
               icon: String? = null, action: () -> Unit): ArchiveButton =
        ArchiveButton(font, x, y, w, h, label, { CYAN }, action = action).also {
            it.flat = true
            it.icon = icon
            if (icon != null || font.width(label) > w - 14) it.tooltip = Tooltip.create(label)
        }

    fun fitLabel(font: Font, text: Component, width: Int, scale: Float = 1f): FormattedCharSequence {
        if (width <= 0) return FormattedCharSequence.EMPTY
        val available = (width / scale).toInt()
        if (font.width(text) <= available) return text.visualOrderText
        val ellipsis = font.width("…")
        if (available < ellipsis) return FormattedCharSequence.EMPTY
        return net.minecraft.locale.Language.getInstance().getVisualOrder(net.minecraft.network.chat.FormattedText.composite(
            font.substrByWidth(text, available - ellipsis), net.minecraft.network.chat.FormattedText.of("…")))
    }

    fun label(g: GuiGraphics, font: Font, text: Component, x: Int, y: Int, width: Int, color: Int = TEXT, scale: Float = 1f) {
        if (width <= 0 || color ushr 24 < 4) return
        label(g, font, fitLabel(font, text, width, scale), x, y, color, scale)
    }

    fun label(g: GuiGraphics, font: Font, text: FormattedCharSequence, x: Int, y: Int, color: Int, scale: Float = 1f) {
        if (text === FormattedCharSequence.EMPTY || color ushr 24 < 4) return
        if (scale == 1f) g.drawString(font, text, x, y, color, false)
        else {
            g.pose().pushPose()
            g.pose().translate(x.toFloat(), y.toFloat(), 0f)
            g.pose().scale(scale, scale, 1f)
            g.drawString(font, text, 0, 0, color, false)
            g.pose().popPose()
        }
    }

    fun control(g: GuiGraphics, font: Font, text: Component?, x: Int, y: Int, w: Int, h: Int,
                accent: Int, selected: Boolean, focused: Boolean, hover: Float, pressed: Boolean, enabled: Boolean,
                flat: Boolean = false, scale: Float = 1f, primary: Boolean = false) {
        val fill = when {
            !enabled -> 0x6018212a
            pressed -> alpha(accent, .24f)
            primary -> alpha(accent, .23f + .14f * hover)
            selected -> alpha(accent, if (flat) .08f + .08f * hover else .14f + .09f * hover)
            flat -> alpha(accent, .10f * hover)
            else -> alpha(accent, .04f + .11f * hover)
        }
        if (flat) {
            if (fill ushr 24 != 0) box(g, x, y, w, h, fill, radius = CONTROL_RADIUS)
        } else {
            val edge = when {
                !enabled -> alpha(LINE, .65f)
                primary || selected -> alpha(accent, .65f + .30f * hover)
                else -> LINE
            }
            box(g, x, y, w, h, fill, edge, CONTROL_RADIUS)
            if (hover > .02f && enabled && w > 12)
                g.fill(x + 5, y, x + 5 + ((w - 10) * .3f * hover).roundToInt(), y + 1, alpha(accent, hover))
        }
        if (focused) StellarSceneGlass.Geometry(x, y, w, h, CONTROL_RADIUS).outline(g, .5f, .85f, TEXT)
        if (text == null) return
        val color = if (!enabled) MUTED else if (selected) accent else TEXT
        val inset = if (w <= 34) ((w - (font.width(text) * scale).roundToInt()) / 2).coerceAtLeast(1) else 7
        label(g, font, text, x + inset + if (pressed) 1 else 0, y + ((h - 8 * scale) / 2).roundToInt(), w - 2 * inset, color, scale)
    }

    const val CONTROL_RADIUS = 4f
}

internal class ArchiveButton(
    private val font: Font, px: Int, py: Int, w: Int, h: Int, text: Component,
    private val accent: () -> Int, private val selected: () -> Boolean = { false }, private val action: () -> Unit
) : AbstractWidget(px, py, w, h, text) {
    fun interface Surface {
        fun draw(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, selected: Boolean, focused: Boolean,
                 hover: Float, pressed: Boolean, enabled: Boolean, primary: Boolean)
    }
    enum class Role { SECONDARY, PRIMARY }
    var role = Role.SECONDARY
    var flat = false
    var textScale = 1f
    var icon: String? = null
    var leadingIcon: String? = null
    var dropdown = false
    var visibleText: Component? = null
    var surface: Surface? = null
    var cornerRadius = ArchiveDesign.CONTROL_RADIUS
    var hitRegion: ((Double, Double) -> Boolean)? = null
    var reduceMotion: () -> Boolean = { false }
    private val hover = Spring(Spring.HOVER)
    private var pressed = false

    fun place(left: Int, top: Int, w: Int, h: Int) {
        x = left
        y = top
        width = w
        height = h
    }

    override fun renderWidget(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        val focused = isFocused && Minecraft.getInstance().lastInputType.isKeyboard
        val hovered = isMouseOver(mx.toDouble(), my.toDouble())
        val target = if ((hovered || focused) && active) 1f else 0f
        val now = ArchiveDesign.now()
        if (reduceMotion() || ArchiveDesign.reduced()) hover.snap(target)
        else {
            if (hover.target() != target) hover.setTarget(target, now)
            hover.update(now)
        }
        val glyph = icon?.takeIf(StellarResearchVectors::hasIcon)
        val down = pressed && hovered
        val primary = role == Role.PRIMARY
        val ink = accent()
        val leading = leadingIcon?.takeIf { width >= 45 && StellarResearchVectors.hasIcon(it) }
        val label = visibleText ?: message
        val caption = if (glyph == null && leading == null && !dropdown) label else null
        val customSurface = surface
        if (customSurface == null) ArchiveDesign.control(g, font, caption, x, y, width, height, ink, selected(), focused,
            hover.value(), down, active, flat && !primary, textScale, primary)
        else {
            customSurface.draw(g, x, y, width, height, selected(), focused, hover.value(), down, active, primary)
            if (caption != null) ArchiveDesign.label(g, font, caption, x + 6, y + ((height - 8 * textScale) / 2).roundToInt() + if (down) 1 else 0,
                width - 12, if (!active) ArchiveDesign.MUTED else if (selected()) ink else ArchiveDesign.TEXT, textScale)
        }
        if (dropdown) {
            val inkColor = if (active) ink else ArchiveDesign.MUTED
            val nudge = if (down) 1 else 0
            ArchiveDesign.label(g, font, label, x + 6 + nudge, y + ((height - 8 * textScale) / 2).roundToInt(),
                width - 22, inkColor, textScale)
            val center = x + width - 10 + nudge
            val mid = y + height / 2 - 1 + nudge
            for (row in 0..2) {
                g.fill(center - 3 + row, mid + row, center - 1 + row, mid + row + 1, inkColor)
                g.fill(center + 2 - row, mid + row, center + 4 - row, mid + row + 1, inkColor)
            }
        } else if (leading != null) {
            val nudge = if (down) 1 else 0
            val opacity = if (selected()) 255 else (175 + 80 * hover.value()).toInt()
            val size = 13.0 + hover.value()
            if (!StellarResearchVectors.iconPath(g, leading, x + 6.0 + nudge, y + (height - size) / 2, size, opacity, 1.0))
                StellarResearchVectors.icon(g, leading, x + 6.0 + nudge, y + (height - size) / 2, size)
            ArchiveDesign.label(g, font, label, x + 23 + nudge, y + ((height - 8 * textScale) / 2).roundToInt(),
                width - 29, if (selected()) ink else if (active) ArchiveDesign.TEXT else ArchiveDesign.MUTED, textScale)
        }
        if (customSurface == null && primary && active && !ArchiveDesign.reduced() && width > 22) {
            val streak = (width / 6).coerceIn(4, 22)
            val travel = width - streak - 10
            val start = x + 5 + (travel * (now % 2400L) / 2400L).toInt()
            val light = (.16 + .22 * kotlin.math.sin(Math.PI * (now % 2400L) / 2400.0)).toFloat()
            g.fill(start, y + height - 2, start + streak, y + height - 1, ArchiveDesign.alpha(ink, light))
        }
        if (glyph != null) {
            val animated = if (reduceMotion() || ArchiveDesign.reduced()) 0f else hover.value()
            val growth = when (glyph) {
                "ukn_close" -> -2f
                "ukn_workspace" -> 2.2f
                else -> 1f
            }
            val size = (minOf(width, height) * .70 + animated * growth - if (down) 1.1 else 0.0)
                .coerceIn(1.0, minOf(width, height).toDouble())
            val angle = when (glyph) {
                "ukn_history" -> -12f
                "ukn_settings" -> 6f
                else -> 0f
            } * animated
            val cx = x + width / 2f + animated + if (down) 1f else 0f
            val cy = y + height / 2f
            if (angle == 0f) StellarResearchVectors.icon(g, glyph, cx - size / 2, cy - size / 2, size)
            else {
                g.pose().pushPose()
                g.pose().translate(cx, cy, 0f)
                g.pose().mulPose(Axis.ZP.rotationDegrees(angle))
                StellarResearchVectors.icon(g, glyph, -size / 2, -size / 2, size)
                g.pose().popPose()
            }
        }
    }

    override fun isMouseOver(mx: Double, my: Double): Boolean {
        if (!active || !visible) return false
        hitRegion?.let { return it(mx, my) }
        return super.isMouseOver(mx, my) && StellarSceneGlass.Geometry(x, y, width, height, cornerRadius).contains(mx, my)
    }

    override fun mouseClicked(mx: Double, my: Double, button: Int): Boolean {
        if (button != 0 || !active || !visible || !isMouseOver(mx, my)) return false
        pressed = true
        return true
    }

    override fun mouseReleased(mx: Double, my: Double, button: Int): Boolean {
        if (!pressed || button != 0) return false
        pressed = false
        if (active && visible && isMouseOver(mx, my)) action()
        return true
    }

    override fun keyPressed(key: Int, scan: Int, flags: Int): Boolean {
        if (!active || !visible || !isFocused || key !in ACTIVATE) return false
        action()
        return true
    }

    override fun setFocused(focused: Boolean) {
        super.setFocused(focused)
        if (!focused) pressed = false
    }

    override fun updateWidgetNarration(output: NarrationElementOutput) = defaultButtonNarrationText(output)

    companion object {
        val ACTIVATE = setOf(GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE)
    }
}

internal class ArchivePane(private val font: Font, label: Component, private val accent: () -> Int,
                           private val flat: Boolean = false) :
    AbstractWidget(0, 0, 0, 0, label) {
    var backdrop: StellarSceneGlass? = null
    var material: NexusArchiveTheme.Material? = null
    var actionSurface: ArchiveButton.Surface? = null
    var surface: ((GuiGraphics, Int, Int, Int, Int) -> Unit)? = null
    var reduceMotion: () -> Boolean = { false }
    private fun reduced() = reduceMotion() || ArchiveDesign.reduced()
    class Action(val id: Any, val label: Component, val left: Int, val top: Int, val width: Int,
                 val height: Int, val run: () -> Unit) {
        var focus = Spring(Spring.HOVER)
        var tooltip = false
        var hint: Component? = null
        var context: (() -> Unit)? = null
        var trainingStep: String? = null
        var available: (() -> Boolean)? = null
        var cornerRadius = 0f
        fun isAvailable() = available?.invoke() != false
        fun contains(x: Double, y: Double) = if (cornerRadius > 0f)
            StellarSceneGlass.Geometry(left, top, width, height, cornerRadius).contains(x, y)
        else x >= left && x < left + width && y >= top && y < top + height
    }

    class TextArea(val id: Any, val content: NativeRichTextBlock, val left: Int, val tooltips: Map<UiId, Component>,
                        val scale: Float = 1f, val top: Int = 0) {
        val boundaries by lazy { intArrayOf(0) + RichTextGraphemes.ends(content.text()) }
    }
    private data class Caret(val area: TextArea, val position: RichTextSelection.Position)

    class Block(val id: Any?, val height: Int, val actions: List<Action>, val text: List<TextArea> = emptyList(),
                val draw: (GuiGraphics, Int, Int, Int, Int, Long) -> Unit) {
        var top = 0
        var left = 0
        var sticky = false
        var placement: Spring? = null
        var visualOffset = 0
    }

    private val scroll = VerticalScroll()
    private val smooth = SmoothVerticalScroll(scroll)
    private var blocks: List<Block> = emptyList()
    private var stickyBlock: Block? = null
    private var focusedAction: Action? = null
    private var pressedAction: Action? = null
    private val pageSlide = motion().pageSlide()
    private val panelReveal = motion().layeredMotion(180, 145)
    private var panelAnimating = false
    private var panelOpening = true
    private var panelFromRight = false
    private var panelClip = 0
    private var pageOffset = 0
    var nexusClip: Rect? = null
    var nexusOffset = 0
    private var selectionStart: Caret? = null
    private var selectionEnd: Caret? = null
    private var selecting = false
    private var selection = emptyMap<TextArea, RichTextSelection>()
    private var textBlocks = emptyList<Pair<Block, TextArea>>()
    private var textOrder = emptyMap<TextArea, Int>()
    private var selectionGeometry = emptyMap<TextArea, List<RichLayoutSnapshot.Rect>>()
    private var clickArea: TextArea? = null
    private var clickAt = 0L
    private var clickX = 0.0
    private var clickY = 0.0
    private var clickCount = 0
    private var autoScrollAt = 0L
    private var previousSelection: Pair<Caret?, Caret?>? = null
    val hasSelection get() = selection.isNotEmpty()
    val draggingSelection get() = selecting
    var selectionRevision = 0
        private set
    var onScroll: (() -> Unit)? = null
    var animateRows = false
    var overlay = false
    var textScale = 1f
    val offset: Double get() = scroll.offset()
    val progress: Float get() = if (scroll.maxOffset() <= 0) 1f else (offset / scroll.maxOffset()).toFloat()
    private val gutter get() = if (flat) 8 else ArchiveDesign.GUTTER
    val contentWidth: Int get() = (width - gutter * 2).coerceAtLeast(1)
    val contentLeft: Int get() = x + gutter
    private var anchorPositions = emptyMap<Any, Int>()
    private var keyboardActions = emptyList<Pair<Block, Action>>()

    fun place(left: Int, top: Int, w: Int, h: Int) {
        x = left
        y = top
        width = w
        height = h.coerceAtLeast(1)
    }

    fun revealPanel(open: Boolean, fromRight: Boolean, animate: Boolean = true) {
        val now = ArchiveDesign.now()
        panelFromRight = fromRight
        if (!panelAnimating) panelReveal.setShown(!open, now, true)
        panelOpening = open
        panelAnimating = true
        panelReveal.setShown(open, now, !animate || reduced())
        advancePanel(now)
    }

    private fun advancePanel(now: Long) {
        if (!panelAnimating) return
        val extent = panelReveal.tick(now, Config.knowledgeMotionSpeed() / 100.0, reduced())
        panelClip = (width * (1 - extent)).roundToInt().coerceIn(0, width)
        if (extent == (if (panelOpening) 1f else 0f)) panelAnimating = false
    }

    private fun panelLeft() = x + if (panelFromRight) panelClip else 0
    private fun panelRight() = x + width - if (panelFromRight) 0 else panelClip

    fun panelClosingAt(mx: Double, my: Double): Boolean = panelAnimating && !panelOpening &&
        mx >= panelLeft() && mx < panelRight() && my >= y && my < y + height

    fun renderClosingPanel(g: GuiGraphics, partial: Float) {
        if (panelAnimating && !panelOpening) renderWidget(g, -1, -1, partial)
    }

    override fun isMouseOver(mx: Double, my: Double): Boolean = (!panelAnimating || panelOpening) &&
        (!panelAnimating || mx >= panelLeft() && mx < panelRight()) && super.isMouseOver(mx, my)

    fun replace(next: List<Block>, keepAnchor: Boolean = true, pivot: Double? = null) {
        val relative = pivot ?: 0.0
        val anchor = if (keepAnchor) blocks.getOrNull(first((offset + relative).toInt())) else null
        val displacement = if (anchor == null) 0.0 else offset + relative - anchor.top
        val old = blocks.associateBy { it.id }
        val focusedId = focusedAction?.id
        val pressedId = pressedAction?.id
        focusedAction = null
        pressedAction = null
        val animate = animateRows && blocks.isNotEmpty() && !reduced()
        val now = if (animate) ArchiveDesign.now() else 0L
        var total = 8
        for (block in next) {
            val previous = old[block.id]
            val position = previous?.top ?: (total - 7)
            if (animate && block.id != null && (previous?.placement != null || position != total) &&
                (total + block.height >= offset && total <= offset + height || previous?.placement != null)) {
                val spring = previous?.placement ?: Spring(Spring.INDICATOR, position.toFloat())
                spring.setTarget(total.toFloat(), now)
                block.placement = spring
                block.visualOffset = (spring.value() - total).roundToInt().coerceIn(-8, 8)
            } else {
                block.placement = null
                block.visualOffset = 0
            }
            block.top = total
            total += block.height
            for (action in block.actions) {
                previous?.actions?.firstOrNull { it.id == action.id }?.let { action.focus = it.focus }
                if (action.id == focusedId) focusedAction = action
                if (action.id == pressedId) pressedAction = action
            }
        }
        scroll.resize(height.toDouble(), (total + ArchiveDesign.GUTTER).toDouble())
        blocks = next
        keyboardActions = next.flatMap { block -> block.actions.map { block to it } }
        textBlocks = next.flatMap { block -> block.text.map { block to it } }
        textOrder = textBlocks.mapIndexed { index, (_, area) -> area to index }.toMap()
        stickyBlock = next.firstOrNull(Block::sticky)
        anchorPositions = next.mapNotNull { block -> block.id?.let { it to block.top } }.toMap()
        if (selectionStart != null) {
            fun remap(caret: Caret?): Caret? {
                caret ?: return null
                val oldArea = caret.area
                val nextArea = textBlocks.singleOrNull { (_, area) -> area.id == oldArea.id }?.second ?: return null
                if (nextArea.content.text() != oldArea.content.text()) return null
                return nextArea.content.positionAt(oldArea.content.offsetOf(caret.position))?.let { Caret(nextArea, it) }
            }
            selectionStart = remap(selectionStart)
            selectionEnd = remap(selectionEnd)
            updateSelection()
        }
        val successor = if (anchor?.id == null) null else next.firstOrNull { it.id == anchor.id }
        if (successor != null && anchor != null) {
            val inBlock = if (pivot == null) displacement else
                (displacement / anchor.height.coerceAtLeast(1)).coerceIn(0.0, 1.0) * successor.height
            val target = successor.top + inBlock - relative
            if (target != offset) jump(target)
        }
        else if (!keepAnchor) jump(0.0)
        else smooth.synchronize()
    }

    fun transition(now: Long, direction: Int) {
        if (reduced() || !ArchiveEffect.PAGE.enabled()) return
        pageSlide.start(if (direction > 0) UiPageSlide.Direction.UP else UiPageSlide.Direction.DOWN,
            UiPageSlide.Motion.FLAT, 8, now, UiPreferences.configured())
    }

    fun jumpTo(id: Any, padding: Int = ArchiveDesign.GUTTER, immediate: Boolean = false): Boolean {
        val top = anchorPositions[id] ?: return false
        val reserved = stickyBlock?.takeIf { top > it.top }?.height ?: 0
        val target = (top - maxOf(padding, reserved)).toDouble()
        if (immediate) jump(target) else smooth.scrollTo(target, ArchiveDesign.now(), reduced())
        return true
    }

    fun isPast(id: Any): Boolean {
        val top = anchorPositions[id] ?: return false
        if (scroll.maxOffset() > 0 && offset >= scroll.maxOffset() - .5) return true
        val reserved = stickyBlock?.takeIf { top > it.top }?.height ?: 0
        return top <= offset + maxOf(ArchiveDesign.GUTTER, reserved) + 4
    }

    fun reveal(id: Any) {
        val top = anchorPositions[id] ?: return
        val block = blocks.getOrNull(first(top)) ?: return
        val target = when {
            top < offset -> top - 6.0
            top + block.height > offset + height -> top + block.height - height + 6.0
            else -> return
        }
        smooth.scrollTo(target, ArchiveDesign.now(), reduced())
    }

    fun jump(value: Double) {
        scroll.scrollTo(value)
        smooth.synchronize()
    }

    data class ReadingPosition(val pixels: Double, val block: String? = null, val textHash: Int? = null,
                               val character: Int = 0, val displacement: Double = 0.0, val progress: Float? = null)

    fun readingPosition(): ReadingPosition {
        val block = blocks.getOrNull(first(offset.toInt())) ?: return ReadingPosition(offset, progress = progress)
        val id = block.id as? String ?: return ReadingPosition(offset, progress = progress)
        val displacement = offset - block.top
        val area = block.text.firstOrNull() ?: return ReadingPosition(offset, id, displacement = displacement, progress = progress)
        val fragment = area.content.layout().lines().asSequence().flatMap { it.fragments().asSequence() }
            .firstOrNull { area.top + (it.bounds().y() + it.bounds().height()) * area.scale > displacement }
            ?: return ReadingPosition(offset, id, displacement = displacement, progress = progress)
        val position = RichTextSelection.Position(fragment.node().id(), fragment.textOffset())
        return ReadingPosition(offset, id, area.content.text().hashCode(), area.content.offsetOf(position),
            displacement - area.top - fragment.bounds().y() * area.scale, progress)
    }

    fun restoreReading(position: ReadingPosition) {
        // A short page also reports 100%. Only pin the end if the reader actually scrolled.
        if (position.pixels > 0.0 && position.progress == 1f) return jump(scroll.maxOffset())
        val candidate = position.block?.let { id -> blocks.firstOrNull { it.id == id } }
        if (position.textHash == null) {
            jump(if (candidate == null) position.pixels else candidate.top + position.displacement)
            return
        }
        fun matches(block: Block) = block.text.firstOrNull()?.content?.text()?.hashCode() == position.textHash
        val block = candidate?.takeIf(::matches) ?: blocks.singleOrNull(::matches)
        val area = block?.text?.firstOrNull()
        val caret = area?.content?.positionAt(position.character)
        val fragment = if (caret == null) null else area.content.layout().lines().asSequence()
            .flatMap { it.fragments().asSequence() }.firstOrNull {
                it.node().id() == caret.node() && caret.offset() in it.textOffset() until (it.textOffset() + it.text().length)
            }
        if (block != null && area != null && fragment != null) {
            jump(block.top + area.top + fragment.bounds().y() * area.scale + position.displacement)
        } else jump(position.pixels)
    }

    fun hover(action: Action, g: GuiGraphics, x: Int, y: Int, mx: Int, my: Int, now: Long,
              ink: Int = accent(), selected: Boolean = false, drawLabel: Boolean = true, flatChrome: Boolean = flat,
              enabled: Boolean = action.isAvailable()) {
        val focused = isFocused && focusedAction === action
        val hovered = isMouseOver(mx.toDouble(), my.toDouble()) && action.contains((mx - x).toDouble(), (my - y).toDouble())
        val target = if (enabled && (hovered || focused)) 1f else 0f
        if (reduced()) action.focus.snap(target)
        else {
            if (action.focus.target() != target) action.focus.setTarget(target, now)
            action.focus.update(now)
        }
        val left = x + action.left
        val top = y + action.top
        val pressed = pressedAction === action && hovered
        val customSurface = actionSurface
        if (customSurface == null) {
            ArchiveDesign.control(g, font, if (drawLabel) action.label else null, left, top,
                action.width, action.height, ink, selected, focused, action.focus.value(), pressed,
                enabled, flatChrome, textScale)
        } else {
            customSurface.draw(g, left, top, action.width, action.height, selected, focused, action.focus.value(),
                pressed, enabled, !flatChrome && selected)
            if (drawLabel) ArchiveDesign.label(g, font, action.label, left + 6,
                top + ((action.height - 8 * textScale) / 2).roundToInt() + if (pressed) 1 else 0,
                action.width - 12, if (!enabled) ArchiveDesign.MUTED else if (selected) ink else ArchiveDesign.TEXT, textScale)
        }
    }

    fun isActionFocused(action: Action) = isFocused && focusedAction === action
    fun focusedActionId(): Any? = focusedAction?.id

    fun restoreActionFocus(id: Any?) {
        focusedAction = if (id == null) null else keyboardActions.firstOrNull { (_, action) ->
            action.id == id && action.isAvailable()
        }?.second
    }

    fun isActionPressed(action: Action) = pressedAction === action
    fun selectionFor(area: TextArea): RichTextSelection? = selection[area]

    data class SelectedText(val id: Any, val offsets: IntRange, val rendered: String)

    fun selectedBlocks(): List<SelectedText> =
        selection.mapNotNull { (area, selected) ->
            val start = area.content.offsetOf(selected.anchor())
            val end = area.content.offsetOf(selected.focus())
            if (start == end) null else SelectedText(area.id, minOf(start, end) until maxOf(start, end), area.content.text())
        }

    fun clearSelection() {
        if (selection.isNotEmpty()) selectionRevision++
        selectionStart = null
        selectionEnd = null
        selecting = false
        selection = emptyMap()
        selectionGeometry = emptyMap()
        clickArea = null
        previousSelection = null
    }

    fun selectedText() = selection.mapNotNull { (area, range) -> area.content.copy(range).takeIf(String::isNotEmpty) }
        .joinToString("\n")

    fun selectedTooltip(): Component? = selection.entries.firstNotNullOfOrNull { (area, range) ->
        area.tooltips[range.anchor().node()] ?: area.tooltips[range.focus().node()]
    }

    fun copySelection(formatted: Boolean = false): Boolean {
        if (!hasSelection) return false
        val copy = if (formatted) {
            val rich = Component.empty()
            selection.entries.forEachIndexed { i, (area, range) ->
                if (i > 0) rich.append("\n")
                rich.append(area.content.copyFormatted(range))
            }
            Component.Serializer.toJson(rich)
        } else selectedText()
        Minecraft.getInstance().keyboardHandler.clipboard = copy
        return true
    }

    fun selectedBounds(): Bounds? {
        if (!hasSelection) return null
        val top = (offset - pageOffset).roundToInt()
        val clipTop = y + (pinned(top)?.height ?: 0).coerceAtMost(height)
        var left = x + width
        var upper = y + height
        var right = x
        var lower = clipTop
        for (i in first(top + clipTop - y) until blocks.size) {
            val block = blocks[i]
            if (block.top >= top + height) break
            for (area in block.text) for (rect in selectionGeometry[area].orEmpty()) {
                val bx = contentLeft + block.left + area.left
                val by = y + block.top - top + area.top
                val rx = maxOf(x, bx + (rect.x() * area.scale).roundToInt())
                val ry = maxOf(clipTop, by + (rect.y() * area.scale).roundToInt())
                val ex = minOf(x + width, bx + ceil((rect.x() + rect.width()) * area.scale).toInt())
                val ey = minOf(y + height, by + ceil((rect.y() + rect.height()) * area.scale).toInt())
                if (rx >= ex || ry >= ey) continue
                left = minOf(left, rx); upper = minOf(upper, ry)
                right = maxOf(right, ex); lower = maxOf(lower, ey)
            }
        }
        return if (right > left && lower > upper) Bounds(left, upper, right - left, lower - upper) else null
    }

    private fun updateSelection() {
        val first = selectionStart
        val last = selectionEnd
        val from = textOrder[first?.area]
        val to = textOrder[last?.area]
        if (first == null || last == null || from == null || to == null) {
            clearSelection()
            return
        }
        val (start, end) = if (from <= to) first to last else last to first
        val updated = buildMap {
            for (i in minOf(from, to)..maxOf(from, to)) {
                val area = textBlocks[i].second
                val a = if (area === start.area) start.position else area.content.firstCaret()
                val b = if (area === end.area) end.position else area.content.lastCaret()
                if (a != null && b != null && area.content.offsetOf(a) != area.content.offsetOf(b)) {
                    put(area, RichTextSelection(a, b))
                }
            }
        }
        if (updated != selection) selectionRevision++
        selection = updated
        selectionGeometry = selection.mapValues { (area, range) -> area.content.selectionBounds(range) }
            .filterValues { it.isNotEmpty() }
    }

    override fun renderWidget(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        val now = ArchiveDesign.now()
        advancePanel(now)
        if (!panelOpening && !panelAnimating || panelClip >= width) return
        // Submit preceding icons before installing a narrower scissor. Raised text and items in the
        // document must not write through the inspector when it floats over the reading column.
        if (material != null) g.flush()
        if (overlay) {
            g.pose().pushPose()
            g.pose().translate(0f, 0f, 170f)
        }
        if (panelClip > 0) g.enableScissor(panelLeft(), y, panelRight(), y + height)
        try {
            renderPane(g, mx, my, now)
        } finally {
            if (panelClip > 0) g.disableScissor()
            if (overlay) g.pose().popPose()
        }
    }

    private fun renderPane(g: GuiGraphics, mx: Int, my: Int, now: Long) {
        smooth.advance(now, reduced())
        if (selecting) {
            val elapsed = (now - autoScrollAt).coerceIn(0, 50)
            autoScrollAt = now
            val clipTop = y + (pinned((offset - pageOffset).roundToInt())?.height ?: 0).coerceAtMost(height - 1)
            val edge = my.coerceIn(clipTop, y + height - 1)
            if (my != edge) {
                jump(offset + (my - edge).coerceIn(-36, 36) * elapsed * .04)
                dragSelection(mx.toDouble(), edge.toDouble())
            }
        }
        val glass = backdrop
        val customSurface = surface
        val themedSurface = material
        if (overlay && themedSurface != null) {
            g.fill(x, y, x + width, y + height, ArchiveDesign.HEADER or 0xff000000.toInt())
            g.fill(x, y, x + 1, y + height, ArchiveDesign.DIVIDER)
        } else if (customSurface != null) {
            customSurface(g, x, y, width, height)
        } else if (themedSurface != null) {
            NexusArchiveTheme.surface(g, x, y, width, height, themedSurface, glass)
        } else if (glass != null) {
            glass.panel(g, x, y, width, height, StellarSceneGlass.Material.DENSE, 0f)
        } else if (flat) {
            g.fill(x, y, x + width, y + height, if (overlay) ArchiveDesign.HEADER else ArchiveDesign.alpha(ArchiveDesign.HEADER, .63f))
            if (overlay) g.fill(x, y, x + 1, y + height, ArchiveDesign.LINE)
        }
        else ArchiveDesign.box(g, x, y, width, height, if (overlay) ArchiveDesign.HEADER else ArchiveDesign.PANEL,
            if (overlay) ArchiveDesign.LINE else 0)
        pageOffset = nexusOffset + if (reduced() || !ArchiveEffect.PAGE.enabled()) 0
            else pageSlide.sample(now, UiPreferences.configured()).offsetY()
        val top = (offset - pageOffset).roundToInt()
        val pinned = pinned(top)
        val occupied = (pinned?.height ?: 0).coerceAtMost(height)
        if (occupied < height) {
            g.enableScissor(x, y + occupied, x + width, y + height)
            try {
                val pointerY = if (my in y until y + occupied) y - 1 else my
                val visibleTop = maxOf(occupied, (nexusClip?.y()?.toInt() ?: y) - y)
                val visibleBottom = minOf(height, (nexusClip?.bottom()?.toInt() ?: (y + height)) - y)
                for (i in first(top + visibleTop) until blocks.size) {
                    val block = blocks[i]
                    if (block.top >= top + visibleBottom) break
                    val slot = y + block.top - top
                    block.placement?.let { spring ->
                        if (reduced()) spring.snap(block.top.toFloat()) else spring.update(now)
                        block.visualOffset = (spring.value() - block.top).roundToInt().coerceIn(-8, 8)
                        if (spring.settled()) block.placement = null
                    }
                    if (block.visualOffset == 0) block.draw(g, contentLeft + block.left, slot, mx, pointerY, now)
                    else {
                        g.enableScissor(x, slot, x + width, slot + block.height)
                        try {
                            val rowPointer = if (pointerY in slot until slot + block.height) pointerY else y - 1
                            block.draw(g, contentLeft + block.left, slot + block.visualOffset, mx, rowPointer, now)
                        } finally {
                            g.disableScissor()
                        }
                    }
                }
            } finally {
                g.disableScissor()
            }
        }
        if (pinned != null) {
            g.enableScissor(x, y, x + width, y + occupied)
            try {
                g.fill(x, y, x + width - 7, y + pinned.height, ArchiveDesign.HEADER)
                pinned.draw(g, contentLeft + pinned.left, y, mx, my, now)
            } finally {
                g.disableScissor()
            }
        }
        if (scroll.maxOffset() > 0) {
            val thumb = y + scroll.thumbTop(height)
            val near = mx in (x + width - 7) until (x + width) && my in y until (y + height)
            val thickness = if (scroll.dragging()) 4 else if (near) 3 else 2
            val ink = ArchiveDesign.alpha(ArchiveDesign.MUTED, if (near || scroll.dragging()) .86f else .39f)
            g.fill(x + width - 2 - thickness, thumb, x + width - 2, thumb + scroll.thumbHeight(height), ink)
        }
        if (isFocused && focusedAction == null) g.fill(x + 1, y + 4, x + 2, y + height - 4, accent())
    }

    private fun first(top: Int): Int {
        var lo = 0
        var hi = blocks.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (blocks[mid].top + blocks[mid].height <= top) lo = mid + 1 else hi = mid
        }
        return lo
    }

    private fun actionAt(mx: Double, my: Double): Action? {
        if (!isMouseOver(mx, my)) return null
        val top = (offset - pageOffset).roundToInt()
        val pinned = pinned(top)
        if (pinned != null && my < y + pinned.height) {
            return pinned.actions.firstOrNull { it.contains(mx - contentLeft - pinned.left, my - y) && it.isAvailable() }
        }
        val localY = my - y + top
        val block = blocks.getOrNull(first(localY.toInt())) ?: return null
        return block.actions.firstOrNull {
            it.contains(mx - contentLeft - block.left, localY - block.top - block.visualOffset) && it.isAvailable()
        }
    }

    private fun visibleFocus() = focusedAction?.takeIf { focusedBounds() != null }

    fun focusedBounds() = focusedAction?.let { focus -> actionBounds { it === focus } }

    fun actionBounds(matches: (Action) -> Boolean): ResearchArea? {
        if (!visible || width <= 0 || height <= 0 || panelRight() <= panelLeft()) return null
        val top = (offset - pageOffset).roundToInt()
        val pinned = pinned(top)
        val first = first(top)
        val candidates = sequence {
            if (pinned != null) yield(pinned)
            for (index in first until blocks.size) {
                val block = blocks[index]
                if (block.top >= top + height) break
                if (block !== pinned) yield(block)
            }
        }
        val clip = ResearchArea(panelLeft().toDouble(), y.toDouble(), panelRight().toDouble(), (y + height).toDouble())
        return candidates.firstNotNullOfOrNull { block ->
            val row = if (block === pinned) y else y + block.top - top + block.visualOffset
            block.actions.asSequence().filter { matches(it) && it.isAvailable() }.firstNotNullOfOrNull { action ->
                val x = contentLeft + block.left + action.left
                val y = row + action.top
                val minY = if (block === pinned) clip.top else clip.top + (pinned?.height ?: 0)
                clip.copy(top = minY).intersect(ResearchArea(x.toDouble(), y.toDouble(),
                    (x + action.width).toDouble(), (y + action.height).toDouble()))
            }
        }
    }

    private fun localY(my: Double) = my - y + (offset - pageOffset).roundToInt()
    private fun pinned(top: Int) = stickyBlock?.takeIf { top >= it.top }

    private fun textAt(mx: Double, my: Double): Triple<TextArea, Double, Double>? {
        val localY = localY(my)
        val pinned = pinned((localY - my + y).roundToInt())
        if (pinned != null && my in y.toDouble()..<y + pinned.height.toDouble()) return null
        val block = blocks.getOrNull(first(localY.toInt())) ?: return null
        val area = block.text.firstOrNull { area ->
            val x = mx - contentLeft - block.left - area.left
            val y = localY - block.top - area.top
            y >= 0 && y < area.content.layout().height() * area.scale &&
                (block.text.size == 1 || x >= 0 && x < area.content.layout().width() * area.scale)
        } ?: return null
        return Triple(area, (mx - contentLeft - block.left - area.left) / area.scale, (localY - block.top - area.top) / area.scale)
    }

    private fun caretAt(mx: Double, my: Double): Caret? {
        val (area, x, y) = textAt(mx, my) ?: return null
        return area.content.caret(x, y)?.let { Caret(area, it) }
    }

    private fun fragmentAt(mx: Double, my: Double): Pair<TextArea, UiId>? {
        val (area, x, y) = textAt(mx, my) ?: return null
        val hit = area.content.layout().hitTest(x, y).orElse(null)
            ?: return null
        return area to hit.node().id()
    }

    fun hoverLabel(mx: Int, my: Int): Component? {
        if (isMouseOver(mx.toDouble(), my.toDouble())) {
            fragmentAt(mx.toDouble(), my.toDouble())?.let { (area, id) ->
                area.tooltips[id]?.let { return it }
                if (area.content.exactValue(id) != null) return Component.translatable("gt_shanhai.ukn.copy_value")
            }
        }
        val action = actionAt(mx.toDouble(), my.toDouble()) ?: return null
        return action.hint ?: action.label.takeIf { action.tooltip || font.width(it) * textScale > action.width - 13 }
    }

    override fun mouseClicked(mx: Double, my: Double, button: Int): Boolean {
        if (!isMouseOver(mx, my)) return false
        if (button == 1) {
            actionAt(mx, my)?.context?.let { it(); return true }
            val (area, id) = fragmentAt(mx, my) ?: return false
            val value = area.content.exactValue(id) ?: return false
            Minecraft.getInstance().keyboardHandler.clipboard = value
            return true
        }
        if (button != 0) return false
        if (mx >= x + width - 7 && scroll.maxOffset() > 0) {
            smooth.synchronize()
            if (scroll.beginDrag(my - y, height)) onScroll?.invoke()
            smooth.synchronize()
        } else {
            pressedAction = actionAt(mx, my)
            focusedAction = pressedAction
            val caret = caretAt(mx, my)
            if (caret == null) clearSelection()
            else {
                val now = ArchiveDesign.now()
                previousSelection = selectionStart to selectionEnd
                val extending = Screen.hasShiftDown() && selectionStart != null
                clickCount = if (!extending && clickArea === caret.area && now - clickAt <= 350 &&
                    kotlin.math.abs(mx - clickX) <= 4 && kotlin.math.abs(my - clickY) <= 4) clickCount % 3 + 1 else 1
                clickArea = caret.area; clickAt = now; clickX = mx; clickY = my
                if (!extending) selectionStart = caret
                selectionEnd = caret
                if (clickCount > 1) {
                    pressedAction = null
                    selectUnit(caret, clickCount == 3)
                } else if (extending) pressedAction = null
                selecting = true
                autoScrollAt = now
                updateSelection()
            }
        }
        return true
    }

    override fun mouseReleased(mx: Double, my: Double, button: Int): Boolean {
        if (button != 0) return false
        val old = pressedAction
        val grabbed = scroll.dragging()
        val wasSelecting = selecting
        selecting = false
        previousSelection = null
        pressedAction = null
        scroll.endDrag()
        if (old != null && old === actionAt(mx, my)) old.run()
        return grabbed || old != null || wasSelecting
    }

    override fun mouseDragged(mx: Double, my: Double, button: Int, dx: Double, dy: Double): Boolean {
        if (button != 0) return false
        if (scroll.dragging()) {
            if (scroll.dragTo(my - y, height)) onScroll?.invoke()
            smooth.synchronize()
            return true
        }
        if (!selecting) return false
        pressedAction = null
        dragSelection(mx, my)
        return true
    }

    private fun dragSelection(mx: Double, my: Double) {
        val clipTop = y + (pinned((offset - pageOffset).roundToInt())?.height ?: 0).coerceAtMost(height - 1)
        val edge = my.coerceIn(clipTop.toDouble(), (y + height - 1).toDouble())
        val localY = localY(edge)
        val caret = caretAt(mx, edge) ?: run {
            val before = textBlocks.lastOrNull { (block, area) ->
                block.top + area.top + area.content.layout().height() * area.scale <= localY
            }?.second
            val after = textBlocks.firstOrNull { (block, area) -> block.top + area.top > localY }?.second
            before?.content?.lastCaret()?.let { Caret(before, it) }
                ?: after?.content?.firstCaret()?.let { Caret(after, it) }
        } ?: return
        if (caret != selectionEnd) {
            selectionEnd = caret
            updateSelection()
        }
    }

    private fun selectUnit(caret: Caret, paragraph: Boolean) {
        val area = caret.area
        val block = area.content
        if (paragraph) {
            selectionStart = block.firstCaret()?.let { Caret(area, it) }
            selectionEnd = block.lastCaret()?.let { Caret(area, it) }
            return
        }
        val source = block.text()
        if (source.isEmpty()) return
        val language = Minecraft.getInstance().languageManager.selected.replace('_', '-')
        val words = BreakIterator.getWordInstance(Locale.forLanguageTag(language))
        words.setText(source)
        val offset = block.offsetOf(caret.position).coerceAtMost(source.lastIndex)
        val boundaries = area.boundaries
        val start = floorBoundary(boundaries, words.preceding(offset + 1).coerceAtLeast(0))
        val wordEnd = words.following(offset).takeIf { it != BreakIterator.DONE } ?: source.length
        val end = boundaries[boundaries.binarySearch(wordEnd).let { if (it >= 0) it else -it - 1 }]
        val from = block.positionAt(start) ?: return
        val to = block.positionAt(end) ?: return
        selectionStart = Caret(area, from)
        selectionEnd = Caret(area, to)
    }

    private fun floorBoundary(boundaries: IntArray, offset: Int): Int =
        boundaries[boundaries.binarySearch(offset).let { if (it >= 0) it else -it - 2 }]

    override fun mouseScrolled(mx: Double, my: Double, amount: Double): Boolean {
        if (!isMouseOver(mx, my) || scroll.maxOffset() <= 0) return false
        scrollBy(-amount * 36)
        return true
    }

    private fun scrollBy(amount: Double) {
        smooth.scrollBy(amount, ArchiveDesign.now(), reduced())
        onScroll?.invoke()
    }

    override fun keyPressed(key: Int, scan: Int, modifiers: Int): Boolean {
        if (!isFocused) return false
        if (key == GLFW.GLFW_KEY_MENU || key == GLFW.GLFW_KEY_F10 && Screen.hasShiftDown()) {
            visibleFocus()?.context?.let { it(); return true }
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && cancelDrag()) return true
        if (Screen.isSelectAll(key)) {
            val start = textBlocks.firstNotNullOfOrNull { (_, area) -> area.content.firstCaret()?.let { Caret(area, it) } } ?: return false
            val end = textBlocks.asReversed().firstNotNullOfOrNull { (_, area) -> area.content.lastCaret()?.let { Caret(area, it) } } ?: return false
            selectionStart = start
            selectionEnd = end
            updateSelection()
            return true
        }
        if (Screen.isCopy(key)) return copySelection()
        if (Screen.hasShiftDown() && (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT)) {
            val focus = selectionEnd
            if (focus != null) {
                val forward = key == GLFW.GLFW_KEY_RIGHT
                val area = focus.area
                val caret = area.content.offsetOf(focus.position)
                val boundary = area.boundaries.binarySearch(caret)
                val nextIndex = if (boundary >= 0) boundary + if (forward) 1 else -1
                    else -boundary - if (forward) 1 else 2
                val next = area.boundaries.getOrNull(nextIndex)
                val advanced = next?.let(area.content::positionAt)?.let { Caret(area, it) } ?: run {
                    val index = textOrder.getValue(area)
                    val candidates = if (forward) index + 1 until textBlocks.size else index - 1 downTo 0
                    candidates.firstNotNullOfOrNull { nextArea ->
                        val other = textBlocks[nextArea].second
                        val edge = if (forward) other.content.firstCaret() else other.content.lastCaret()
                        edge?.let { Caret(other, it) }
                    }
                }
                if (advanced != null) {
                    selectionEnd = advanced
                    updateSelection()
                    textBlocks.firstOrNull { it.second === advanced.area }?.first?.id?.let(::reveal)
                }
                return true
            }
        }
        if (Screen.hasShiftDown() && (key == GLFW.GLFW_KEY_HOME || key == GLFW.GLFW_KEY_END)) {
            val focus = selectionEnd ?: return false
            val position = focus.position
            val line = focus.area.content.layout().lines().firstOrNull { row ->
                row.fragments().any { it.node().id() == position.node() &&
                    position.offset() in it.textOffset()..(it.textOffset() + it.text().length) }
            } ?: return false
            val end = key == GLFW.GLFW_KEY_END
            val edge = if (end) line.fragments().lastOrNull() else line.fragments().firstOrNull()
            if (edge != null) {
                val next = RichTextSelection.Position(edge.node().id(), edge.textOffset() + if (end) edge.text().length else 0)
                selectionEnd = Caret(focus.area, next)
                updateSelection()
                return true
            }
        }
        when (key) {
            GLFW.GLFW_KEY_PAGE_UP, GLFW.GLFW_KEY_PAGE_DOWN -> {
                val step = ArchiveLayout.pageStep(height, stickyBlock?.height ?: 0)
                scrollBy(if (key == GLFW.GLFW_KEY_PAGE_UP) -step.toDouble() else step.toDouble())
            }
            GLFW.GLFW_KEY_HOME, GLFW.GLFW_KEY_END -> {
                jump(if (key == GLFW.GLFW_KEY_HOME) 0.0 else scroll.maxOffset())
                focusedAction = visibleFocus()
                onScroll?.invoke()
            }
            GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT -> {
                val direction = if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_LEFT) -1 else 1
                val actions = keyboardActions
                if (actions.isEmpty()) scrollBy(direction * 26.0)
                else {
                    val current = actions.indexOfFirst { it.second === focusedAction }
                    val indices = if (direction > 0) current + 1 until actions.size
                        else (if (current < 0) actions.lastIndex else current - 1) downTo 0
                    val index = indices.firstOrNull { actions[it].second.isAvailable() } ?: return true
                    val (block, action) = actions[index]
                    focusedAction = action
                    val pinned = pinned(offset.roundToInt())
                    if (block === pinned) return true
                    val row = block.top + action.top
                    val top = row - maxOf(5, stickyBlock?.takeIf { block.top > it.top }?.height ?: 0).toDouble()
                    val bottom = row + action.height + 5.0
                    when {
                        top < offset -> jump(top)
                        bottom > offset + height -> jump(bottom - height)
                    }
                    onScroll?.invoke()
                }
            }
            in ArchiveButton.ACTIVATE -> visibleFocus()?.run?.invoke() ?: return false
            else -> return false
        }
        return true
    }

    fun cancelDrag(): Boolean {
        if (selecting) {
            val old = previousSelection
            selectionStart = old?.first
            selectionEnd = old?.second
            selecting = false
            pressedAction = null
            previousSelection = null
            updateSelection()
            return true
        }
        if (!scroll.dragging()) return false
        scroll.cancelDrag()
        smooth.synchronize()
        return true
    }

    override fun updateWidgetNarration(output: NarrationElementOutput) {
        output.add(NarratedElementType.TITLE, visibleFocus()?.label ?: message)
    }
}
