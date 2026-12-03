package com.dishanhai.gt_shanhai.client.gui.guixu

import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveButton
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi
import com.dishanhai.sh_better_ui.client.glass.GlassBlur
import com.dishanhai.sh_better_ui.client.glass.GuiRect
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.dishanhai.sh_better_ui.client.gui.scaled.ThemeEffects
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component

/** Guixu's semantic materials use the same painter and theme overrides as UUK smoke glass. */
object GuixuMaterials {
    const val SPACE = GuixuIndustrialPalette.VOID
    const val GLASS = GuixuIndustrialPalette.GLASS
    const val TEXT = GuixuIndustrialPalette.TEXT
    const val MUTED = GuixuIndustrialPalette.SECONDARY
    const val AUXILIARY = GuixuIndustrialPalette.TERTIARY
    const val CYAN = GuixuIndustrialPalette.INTERACTIVE
    const val GOLD = GuixuIndustrialPalette.GRAVITY
    const val VIOLET = GuixuIndustrialPalette.HORIZON
    const val ALERT = GuixuIndustrialPalette.ERROR
    const val RULE = 0x655e758a
    private const val EDGE = 0x80556c80.toInt()

    object Geometry {
        const val MICRO = 3f
        const val SLOT = 4f
        const val CONTROL = 6f
        const val PANEL = 8f
        const val WINDOW = 12f
        const val GAP = 4
        const val INSET = 8
    }

    enum class Type(val fill: Int, val edge: Int, val radius: Float) {
        DEEP_SPACE(SPACE, 0, 0f),
        TITANIUM(0xb8172434.toInt(), EDGE, Geometry.WINDOW),
        SMOKED_CRYSTAL(0x77223245, 0, Geometry.PANEL),
        RECESSED_SLOT(GuixuIndustrialPalette.RECESSED, EDGE, Geometry.SLOT),
        CONTROL(0xe51c2b3d.toInt(), EDGE, Geometry.CONTROL),
        ACTIVE_CONTROL(0xee244457.toInt(), CYAN, Geometry.CONTROL),
        TELEMETRY(0x99213042.toInt(), 0, Geometry.PANEL),
        ARCHIVE(0xc4282640.toInt(), EDGE, Geometry.PANEL),
        FLOATING(0xf3172232.toInt(), EDGE, Geometry.PANEL),
        DISABLED(0xcc141d2a.toInt(), 0xff2c3a4b.toInt(), Geometry.CONTROL),
        WARNING(0xff3b2831.toInt(), ALERT, Geometry.CONTROL),
        FOCUS(0, CYAN, Geometry.CONTROL)
    }

    enum class TypeStyle(val ink: Int, val scale: Float = 1f) {
        TITLE(TEXT), SECTION(CYAN), VALUE(TEXT), BODY(TEXT), SUPPORT(MUTED), CODE(AUXILIARY), ARCHIVE(VIOLET)
    }

    private val defaultTheme = ThemeEffects.Material("", "", "", "", 1f)
    private fun theme() = ShBetterUiApi.materials().themedProfile("smokeGlass", defaultTheme)
    private fun contrast() = UiPreferences.configured().highContrast()
    fun reduced() = ArchiveDesign.reduced()
    fun reducedControls() = reduced() || !profile().animatesControls()

    private class Paints(val palette: ThemeEffects.Material, val highContrast: Boolean) {
        val fills = Type.entries.map {
            if (it == Type.FOCUS) 0 else if (highContrast) 0xff000000.toInt() else palette.fill(it.fill)
        }
        val borders = Type.entries.map {
            when {
                it.edge == 0 -> 0
                highContrast -> TEXT
                it.edge == EDGE -> palette.edge(EDGE)
                else -> palette.accent(it.edge)
            }
        }
    }

    private var cachedPaints: Paints? = null
    private var widgetPaints: Paints? = null

    internal fun withWidgetPaints(draw: () -> Unit) {
        val previous = widgetPaints
        val palette = theme()
        val highContrast = contrast()
        widgetPaints = cachedPaints?.takeIf { it.palette == palette && it.highContrast == highContrast }
            ?: Paints(palette, highContrast).also { cachedPaints = it }
        try {
            draw()
        } finally {
            widgetPaints = previous
        }
    }

    fun draw(g: GuiGraphics, type: Type, x: Int, y: Int, w: Int, h: Int,
             hover: Float = 0f, down: Boolean = false, radius: Float = type.radius, edge: Int = type.edge,
             fillOverride: Int? = null) {
        if (w <= 0 || h <= 0) return
        val paints = widgetPaints
        val palette = paints?.palette ?: theme()
        val highContrast = paints?.highContrast ?: contrast()
        val base = if (fillOverride == null && paints != null) paints.fills[type.ordinal]
            else if (type == Type.FOCUS) 0 else if (highContrast) 0xff000000.toInt() else palette.fill(fillOverride ?: type.fill)
        val accent = if (type == Type.ARCHIVE) VIOLET else CYAN
        val border = when {
            paints != null && edge == type.edge && hover == 0f -> paints.borders[type.ordinal]
            edge == 0 -> 0
            highContrast -> TEXT
            edge == EDGE && hover > 0f -> ShBetterUiApi.motion().lerpColor(palette.edge(edge), palette.accent(accent), hover * .62f)
            edge == EDGE -> palette.edge(edge)
            else -> palette.accent(edge)
        }
        val fill = if (highContrast || !down && hover == 0f) base else ShBetterUiApi.motion().lerpColor(base,
            if (down) SPACE else palette.accent(accent), if (down) .30f else hover * .13f)
        if (radius == 0f) g.fill(x, y, x + w, y + h, fill)
        else ShBetterUiApi.materials().roundedRect(g, x.toFloat(), y.toFloat(), w.toFloat(), h.toFloat(), radius,
            if (border == 0) 0f else .8f, border, fill)
        if (!highContrast && w > 14 && h > 7 && (hover > .015f || down)) {
            val pad = radius.toInt() + 2
            g.hLine(x + pad, x + w - pad, y + if (down) 2 else 1,
                ArchiveDesign.alpha(if (down) SPACE else palette.accent(accent), if (down) .72f else .24f * hover))
        }
    }

    fun label(g: GuiGraphics, text: Component, x: Int, y: Int, width: Int, style: TypeStyle = TypeStyle.BODY) {
        if (width <= 0) return
        val palette = widgetPaints?.palette ?: theme()
        val color = if (widgetPaints?.highContrast ?: contrast()) -1 else if (style.ink == CYAN || style.ink == VIOLET) palette.accent(style.ink)
            else palette.text(style.ink)
        val font = Minecraft.getInstance().font
        if (font.width(text) <= width) {
            g.drawString(font, text, x, y, color, false)
        } else {
            val ellipsis = "…"
            val lastWidth = font.width(ellipsis)
            if (width < lastWidth) return
            val head = font.substrByWidth(text, width - lastWidth)
            g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(head), x, y, color, false)
            g.drawString(font, ellipsis, x + font.width(head), y, color, false)
        }
    }

    /** Places decimal glyphs in equal-width cells while keeping the item renderer at its native scale. */
    fun number(g: GuiGraphics, value: String, right: Int, y: Int): Int {
        val font = Minecraft.getInstance().font
        val cell = font.width("0")
        var x = right
        for (i in value.indices.reversed()) {
            val glyph = value[i].toString()
            x -= cell
            g.drawString(font, glyph, x + (cell - font.width(glyph)) / 2, y, if (contrast()) -1 else TEXT, false)
        }
        return x
    }

    fun contains(type: Type, x: Int, y: Int, w: Int, h: Int, mx: Double, my: Double): Boolean =
        StellarSceneGlass.Geometry(x, y, w, h, type.radius).contains(mx, my)

    fun profile() = com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.guixuRenderProfile()
    private val sparseBackdrop = mapOf("detail" to 0)

    private fun drawEnvironment(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, still: Boolean = false) {
        val profile = profile()
        if (contrast() || !profile.hasBackdrop() || w <= 0 || h <= 0) return
        val phase = if (profile.animatesBackdrop() && !still && !reduced()) (ShBetterUiApi.motion().nowMs() / 100L % 200L) / 10.0 else 0.0
        GuixuVisual.draw(g, GuixuVisual.environment, phase, x, y, w, h,
            if (profile == com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.GuixuRenderProfile.LOW) sparseBackdrop else emptyMap())
    }

    internal fun skin(button: ArchiveButton, material: Type = Type.CONTROL): ArchiveButton = button.apply {
        cornerRadius = material.radius
        reduceMotion = ::reducedControls
        surface = ArchiveButton.Surface { g, x, y, w, h, selected, focused, hover, down, enabled, primary ->
            val type = when {
                !enabled -> Type.DISABLED
                (primary || selected) && material != Type.ARCHIVE -> Type.ACTIVE_CONTROL
                else -> material
            }
            val highlight = if (profile().animatesControls()) hover else if (hover > .5f) 1f else 0f
            draw(g, type, x, y, w, h, highlight, down, material.radius)
            if (focused) draw(g, Type.FOCUS, x, y, w, h, radius = material.radius)
        }
    }

    fun backdrop(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, backdropBlur: Boolean = false,
                 environment: Boolean = true, still: Boolean = false) {
        if (backdropBlur && profile().animatesBackdrop() && !contrast()) {
            GlassBlur.backdrop(g, GuiRect(x.toFloat(), y.toFloat(), w.toFloat(), h.toFloat()), .35f)
            g.fill(x, y, x + w, y + h, ArchiveDesign.alpha(SPACE, .91f))
        } else draw(g, Type.DEEP_SPACE, x, y, w, h)
        if (environment) drawEnvironment(g, x, y, w, h, still)
    }

    internal fun terminalBackdrop(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int) {
        val profile = profile()
        if (profile.animatesBackdrop() && !contrast()) {
            GlassBlur.backdrop(g, GuiRect(x.toFloat(), y.toFloat(), w.toFloat(), h.toFloat()), .32f)
        }
        val dim = if (contrast()) SPACE else ArchiveDesign.alpha(SPACE, .40f)
        draw(g, Type.DEEP_SPACE, x, y, w, h, radius = Geometry.WINDOW, edge = 0, fillOverride = dim)
        drawEnvironment(g, x + 5, y + 5, w - 10, h - 10)
    }

    @JvmStatic fun texture(type: Type): IGuiTexture = textures.getValue(type)

    private val textures: Map<Type, IGuiTexture> = Type.entries.associateWith { type ->
        object : IGuiTexture {
            override fun draw(g: GuiGraphics, mx: Int, my: Int, x: Float, y: Float, w: Int, h: Int) {
                draw(g, type, x.toInt(), y.toInt(), w, h)
            }
        }
    }

    internal class Response {
        private val motion by lazy { ShBetterUiApi.motion().animation(Spring.HOVER) }
        fun hover(active: Boolean): Float {
            val target = if (active) 1f else 0f
            if (reduced() || !profile().animatesControls()) return target
            val now = ShBetterUiApi.motion().nowMs()
            if (motion.target() != target) motion.animateTo(target, now)
            return motion.sample(now).coerceIn(0f, 1f)
        }
    }
}
