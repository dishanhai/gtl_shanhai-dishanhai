package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftSurvey.Status
import com.dishanhai.gt_shanhai.client.gui.heliolift.StationPage.*
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass.Material
import net.minecraft.core.BlockPos
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier
import com.dishanhai.sh_better_ui.client.gui.scaled.RoundedCorners
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import org.joml.Vector3f
import java.util.Locale
import kotlin.math.roundToInt

internal fun label(key: String, vararg values: Any) = Component.translatable("gt_shanhai.heliolift.ui.$key", *values)
internal fun plain(value: Any) = Component.literal(value.toString())
internal fun number(value: Int) = String.format(Locale.ROOT, "%,d", value)
internal fun materialName(key: String) = Component.translatable("block.gt_shanhai.heliolift_$key")

internal val StationPage.symbol get() = when (this) {
    SITE -> "overview"
    PATHS -> "link"
    PLAN -> "layers"
    STARS -> "star"
    THEORY -> "knowledge"
}

internal fun channelId(index: Int) = (index + 1).toString().padStart(2, '0')

/** Operators see a blue selection, silver verified paths, violet gaps and warm faults. */
internal class HelioliftPalette(val contrast: Boolean) {
    val screen = if (contrast) 0xff000000.toInt() else 0xff171826.toInt()
    val text = if (contrast) -1 else 0xffeef3ff.toInt()
    val dim = if (contrast) 0xffecf2ff.toInt() else 0xffb3bfd8.toInt()
    val accent = if (contrast) 0xffe0edff.toInt() else 0xffb0ceff.toInt()
    val warning = if (contrast) 0xffffd1b8.toInt() else 0xffffaf7c.toInt()
    val pending = if (contrast) 0xffefe6ff.toInt() else 0xffd1bdff.toInt()
    val clear = if (contrast) -1 else 0xffd2ddf6.toInt()
    val edge = if (contrast) 0xffa5b0cc.toInt() else 0xff354363.toInt()
    val rim = if (contrast) 0xffd2defa.toInt() else 0x6591add8
    val chassis = if (contrast) 0xff030406.toInt() else 0xff121b2e.toInt()
    val face = if (contrast) 0xff0b101a.toInt() else 0xff161e31.toInt()
    val hot = if (contrast) 0xff111622.toInt() else 0xff253654.toInt()
    val recess = if (contrast) 0xff000000.toInt() else 0xff0c1120.toInt()
    val selected = if (contrast) 0xff0c1524.toInt() else 0xff243a61.toInt()
    val disabled = if (contrast) 0xffc7d4e8.toInt() else 0xff99a7c1.toInt()

    fun path(status: Status) = when (status) {
        Status.CLEAR -> clear
        Status.UNLOADED -> pending
        Status.LENS, Status.BLOCKED -> warning
    }
}

/** Short-lived per-frame drawing context. No reading, orbital state or hitbox is stored here. */
internal class HelioliftCanvas(
    val g: GuiGraphics, val font: Font, val letters: TerminalTypography, val d: HelioliftDesk,
    val mx: Int, val my: Int, prefs: UiPreferences, private val pulse: Float,
    private val glass: StellarSceneGlass
) {
    val palette = HelioliftPalette(prefs.highContrast())
    val reducedMotion = prefs.reducedMotion()
    val skyInk get() = palette.text
    val skyDim get() = palette.dim
    val skyAccent get() = palette.accent
    val skyAlert get() = palette.warning
    val skySelection get() = palette.accent
    private val dark = palette.recess
    var hover: Component? = null

    fun width(v: Component, size: Int, role: Role = Role.BODY) = letters.width(font, v, d.u(size), role)

    fun text(v: Component, x: Int, y: Int, room: Int, size: Int, color: Int, role: Role = Role.BODY) {
        if (room > 0 && letters.draw(g, font, v, x, y, room, d.u(size), color, role) &&
            mx in x until x + room && my in y until y + d.u(size + 2)) hover = v
    }

    fun center(v: Component, x: Int, y: Int, w: Int, h: Int, size: Int, color: Int, role: Role = Role.BODY) {
        // Numeric glyphs align to the right of their slot. Centre the slot itself, too.
        val span = minOf(w, width(v, size, role))
        text(v, x + (w - span) / 2, y + (h - d.u(size)) / 2 + 1, span, size, color, role)
    }

    fun box(x: Int, y: Int, w: Int, h: Int, radius: Int, fill: Int, outline: Int = 0) {
        if (w <= 0 || h <= 0) return
        RoundedCorners.draw(g, x.toFloat(), y.toFloat(), w.toFloat(), h.toFloat(), d.u(radius).toFloat(),
            if (outline == 0) 0f else if (palette.contrast) 1f else .65f, outline, fill)
    }

    fun glyph(name: String, x: Int, y: Int, size: Int, color: Int) =
        HelioliftGlyphs.draw(g, name, x, y, size, color)

    /** Same camera-independent scene and five-tap local frost used by the Star Harvester. */
    fun pane(x: Int, y: Int, w: Int, h: Int, radius: Int = 5, inset: Boolean = false) {
        if (w < 1 || h < 1 || x >= d.width || y >= d.height || x + w <= 0 || y + h <= 0) return
        val p = palette
        if (p.contrast || !glass.sceneAvailable()) {
            box(x, y, w, h, radius, if (inset) p.recess else p.screen, if (p.contrast) p.edge else p.rim)
            return
        }
        val shape = StellarSceneGlass.Geometry(x, y, w, h, d.u(radius).toFloat())
        glass.panel(g, shape, if (inset) Material.HELIOLIFT_INSET else Material.HELIOLIFT_GLASS, 0f,
            if (inset) .98f else 1f)
        HelioliftInstrument.frame(g, x, y, w, h, d.scale, inset, radius)
    }

    fun face(x: Int, y: Int, w: Int, h: Int, selected: Boolean, hot: Boolean, pressed: Boolean = false,
             socket: Boolean = false, mark: Boolean = selected) {
        val layer = if (socket) HelioliftInstrument.SOCKET else HelioliftInstrument.KEY
        if (!HelioliftInstrument.plate(g, x, y, w, h, d.scale, layer, palette.contrast, selected, hot, pressed)) {
            val fill = when {
                pressed -> palette.recess
                hot -> palette.hot
                selected -> palette.selected
                else -> palette.face
            }
            box(x, y, w, h, 2, fill, if (hot) palette.text else if (selected) palette.accent else palette.rim)
        }
        // A fixed notch distinguishes selection from pointer hover, even without the shader.
        if (mark) {
            val length = minOf(d.u(9), w / 3)
            val start = x + (w - length) / 2
            g.fill(start, y, start + length, y + d.u(2), palette.accent)
        }
    }

    fun rule(x: Int, y: Int, w: Int) {
        if (!HelioliftInstrument.plate(g, x, y, w, d.u(1), d.scale, HelioliftInstrument.RULE,
                palette.contrast, false, false, false)) g.fill(x, y, x + w, y + 1, palette.edge)
    }

    fun item(stack: ItemStack, x: Int, y: Int, side: Int) {
        g.pose().pushPose()
        try {
            g.pose().translate(x.toFloat(), y.toFloat(), 0f)
            val scale = side / 16f
            g.pose().scale(scale, scale, 1f)
            g.renderItem(stack, 0, 0)
        } finally {
            g.pose().popPose()
        }
    }

    fun parts(index: Int, count: Int) = with(d) {
        pane(margin, rackTop, navWidth, rackHeight)
        val at = plain(channelId(index) + " / " + count)
        val span = width(at, 8, Role.FIGURE) + u(1)
        val y = rackTop + pad
        text(label("parts"), margin + pad, y, navWidth - 3 * pad - span, 8, palette.text)
        text(at, margin + navWidth - pad - span, y, span, 8, palette.accent, Role.FIGURE)
    }

    fun lens(camera: HelioliftCamera, withRack: Boolean, blocks: Boolean) = with(d) {
        val p = palette
        val elevation = camera.elevationDelta(blocks)
        if (roomy || bridged) HelioliftInstrument.camera(g, viewportX, head, split - viewportX, dock - head, scale,
            p.contrast, false, camera, elevation)
        if (!hasDial(withRack)) return@with
        pane(margin, dialY, navWidth, dialHeight)
        val side = dialHeight - 2 * pad
        val dial = HelioliftInstrument.camera(g, margin + pad, dialY + pad, side, side, scale,
            p.contrast, true, camera, elevation)
        val left = margin + pad + if (dial) side + u(3) else 0
        val span = margin + navWidth - pad - left
        fun reading(key: String, offset: Float, y: Int) {
            val degrees = Math.toDegrees(offset.toDouble()).roundToInt()
            val value = plain((if (degrees > 0) "+" else "") + degrees + "°")
            text(label(key), left, y, span, 8, p.dim)
            text(value, left, y + u(9), span, 9, p.accent, Role.FIGURE)
        }
        reading("yaw", camera.yawOffset, dialY + pad)
        reading("pitch", elevation, dialY + pad + u(21))
        if (mx in margin until margin + navWidth && my in dialY until dialY + dialHeight)
            hover = label("orientation")
    }

    fun capWidth(v: Component) = width(v, d.rowSize, Role.LABEL) + d.u(4)

    fun cap(v: Component, icon: String, x: Int, y: Int, w: Int, h: Int) = with(d) {
        val side = minOf(u(10), h - u(2))
        val left = x + u(2)
        val offer = side + u(3)
        val inset = if (capWidth(v) + offer <= w &&
            glyph(icon, left, y + (h - side) / 2, side, palette.accent)) offer else 0
        text(v, left + inset, y + (h - u(rowSize)) / 2, w - inset - u(4), rowSize, palette.clear, Role.LABEL)
    }

    fun frame(page: StationPage, tier: Tier, anchor: BlockPos?, notice: ScanNotice?,
              paths: Component?, zoom: Float?, saved: Component?, actions: Int, editing: Boolean,
              unified: Boolean = false, showEmblem: Boolean = true) = with(d) {
        val p = palette
        pane(margin, margin, width - 2 * margin, headerHeight)
        pane(margin, railTop, navWidth, navHeight)
        if (actions > 0) pane(actionX(actions), height - margin - dockHeight, actions, dockHeight, 4)
        if (editing) pane(paneX, skyTop, paneWidth, skyBottom - skyTop)
        val size = if (narrow) 10 else 12
        val small = if (narrow) 8 else 9
        val mark = emblemSize
        val tx = margin + pad + mark + u(5)
        val top = emblemY(anchor != null)
        val end = titleEnd
        if (showEmblem) glyph("ring", emblemX, top, mark, p.accent)
        val heading = label("head." + page.key)
        text(heading, tx, top, end - tx, size, p.text, Role.TITLE)
        val identity = if (unified) label("tier.unified") else HelioliftArt.tier(tier)
        val subtitle = saved ?: if (narrow) identity else label("terminal")
        val splitAt = tx + width(heading, size, Role.TITLE) + u(6)
        val beside = splitAt + u(6) + width(subtitle, small) <= end
        if (beside) {
            g.fill(splitAt, top + u(1), splitAt + u(1), top + u(size - 1), p.edge)
            text(subtitle, splitAt + u(6), top + u(2), end - splitAt - u(6), small,
                if (saved == null) p.dim else p.accent)
        }
        if (!narrow) {
            val line = identity.copy().append("   /   ").append(label("instrument"))
            val confirmation = saved?.takeUnless { beside }
            val second = confirmation ?: line.takeIf { width(it, small) <= end - tx } ?: identity
            text(second, tx, top + u(size + 1), end - tx, small, if (confirmation != null) p.accent else p.dim)
        }
        if (!paired && anchor != null) {
            text(label("anchor").append("   ").append(anchor.toShortString()), tx,
                indexLine - u(11), end - tx, 8, p.dim)
        }

        if (notice != null && paths != null) {
            val (status, tone) = notice
            val h = u(when { short -> 12; narrow -> 13; else -> 16 })
            val sw = statusEnd - statusX
            val valueW = width(paths, small + 1, Role.FIGURE) + u(2)
            val term = label("paths")
            val termW = width(term, small)
            val showTerm = !paired || termW + valueW + u(16) < sw / 2
            val ss = if (narrow) 8 else 10
            val bx = statusEnd - valueW - u(3)
            val groupX = if (showTerm) bx - termW - u(6) else bx
            val inline = paired || statusX + h + u(16) + width(status, ss) <= groupX
            val sy = when {
                paired -> indexLine - h - u(3)
                inline -> margin + (headerHeight - h) / 2
                else -> indexY
            }
            val tint = when (tone) {
                ScanTone.FAULT -> p.warning
                ScanTone.PARTIAL -> p.pending
                ScanTone.SCANNING -> p.dim
                ScanTone.MATCHED -> p.accent
            }
            if (paired && narrow && !short) rule(statusX, sy - u(1), sw)
            glyph(if (tone == ScanTone.FAULT) "diagnostic" else "status_orbit",
                statusX + u(3), sy + u(2), h - u(4), tint)
            val textX = statusX + h + u(3)
            val textEnd = if (inline) groupX - u(6) else statusEnd - u(2)
            text(status, textX, sy + (h - u(ss)) / 2 + 1, textEnd - textX, ss, tint)
            val base = if (inline) sy + h / 2 else indexLine - u(9)
            val ax = if (inline) groupX else textX
            val valueX = if (inline) bx else minOf(bx, ax + termW + u(6))
            if (showTerm) text(term, ax, base - u(small) / 2 + 1, valueX - ax - u(3), small, p.dim)
            text(paths, valueX, base - u(small + 1) / 2 + 1, valueW, small + 1, p.text, Role.FIGURE)
        }
        if (zoom != null) {
            pane(toolX, toolY - u(1), toolWidth, toolSize + 2 * u(1), 4, true)
            val axis = toolStart(2) - u(3)
            g.fill(axis, toolY + u(3), axis + u(1), toolY + toolSize - u(3), p.edge)
            center(plain((zoom * 100).roundToInt().toString() + "%"), toolStart(3) - percentWidth,
                toolY, percentWidth, toolSize, if (narrow) 8 else 9, p.text, Role.FIGURE)
            if (mx in toolX until toolX + toolWidth && my in toolY until toolY + toolSize) hover = label("drag")
        } else text(label("diagram"), toolX, toolY + u(3),
            if (bridged) toolWidth else split - toolX - pad, 9, p.warning)
    }

    /** The reference lens has its own sky, so never sample the workbench's last glass capture here. */
    fun viewBar(title: Component, compactTitle: Component, zoom: Float) = with(d) {
        val p = palette
        box(viewBarX, margin, viewBarWidth, viewBarEnd - margin, 3, p.recess, if (p.contrast) p.edge else p.rim)
        val size = if (narrow) 8 else 9
        val left = viewBarX + pad * 2
        val y = indexY + (button - u(size)) / 2 + 1
        val name = if (width(title, size) <= viewTitleWidth) title else compactTitle
        text(name, left, y, viewTitleWidth, size, p.text)
        val hint = label("drag")
        val span = width(name, size) + pad * 2
        if (span + width(hint, size) <= viewTitleWidth) text(hint, left + span, y, viewTitleWidth - span, size, p.dim)
        if (mx in left until left + viewTitleWidth && my in indexY until indexY + button) hover = label("preview.keys")
        for (edge in intArrayOf(viewToolX(0) - pad, viewBackX - pad)) {
            g.fill(edge, indexY + u(3), edge + u(1), indexY + button - u(3), p.edge)
        }
        center(plain((zoom * 100).roundToInt().toString() + "%"), viewToolX(3) - percentWidth,
            indexY, percentWidth, button, size, p.dim, Role.FIGURE)
    }

    fun sourceKey(x: Int, y: Int, w: Int, h: Int, local: Boolean, hot: Boolean, down: Boolean, focus: Boolean,
                  industrial: Boolean = false) {
        val p = palette
        if (hot || down || focus) box(x, y, w, h, 3, if (down) p.recess else p.hot, if (focus) p.text else p.accent)
        else pane(x, y, w, h, 3)
        val size = d.rowSize
        val side = h - d.u(4)
        val available = w - side - d.u(10)
        val full = if (industrial) planText("title") else production(if (local) "source.local" else "source.production")
        val brief = if (industrial) planText("short") else production(if (local) "source.shortLocal" else "source.shortProduction")
        val name = when {
            width(full, size) <= available -> full
            width(brief, size) <= available -> brief
            else -> null
        }
        val markX = x + if (name == null) (w - side) / 2 else d.u(3)
        val mid = y + if (down) 1 else 0
        box(markX, y + (h - side) / 2, side, side, 2, p.recess, p.rim)
        center(plain(if (industrial) "I" else "P"), markX, mid, side, h, size, p.accent, Role.ACTION)
        if (name != null) center(name, markX + side + d.u(3), mid, available, h, size, p.text)
    }

    enum class Kind {
        DIRECTORY, TAB, TOOL, TOGGLE, TIER, PRIMARY, STEP, CLOSE, SKY, STYLE, MOTION, SAVE, CANCEL, LOCATE, PART,
        CHANNEL, CHECK, DRAWER, SOURCE, SECTION, ROW, VIEW, INDUSTRIAL
    }

    fun control(x: Int, y: Int, w: Int, h: Int, kind: Kind, icon: String?, caption: Component, fallback: Component?,
                enabled: Boolean, hot: Boolean, selected: Boolean, pressed: Boolean, focused: Boolean) = with(d) {
        val p = palette
        val tab = kind == Kind.TAB
        val directory = kind == Kind.DIRECTORY
        val primary = (kind == Kind.PRIMARY || kind == Kind.SAVE) && enabled
        val fixed = kind == Kind.CLOSE || kind == Kind.TOGGLE || kind == Kind.SKY || kind == Kind.LOCATE
        val down = selected && !directory
        when {
            primary -> box(x, y, w, h, 3, when {
                pressed -> p.accent
                hot -> -1
                else -> p.clear
            })
            !enabled && (kind == Kind.PRIMARY || kind == Kind.SAVE) -> box(x, y, w, h, 3, p.recess, p.rim)
            down || pressed || hot -> face(x, y, w, h, down, hot, pressed, mark = down && !tab)
            kind == Kind.TIER && !enabled -> box(x, y, w, h, 3, p.recess, if (p.contrast) p.edge else 0)
            kind == Kind.STYLE || kind == Kind.TIER || kind == Kind.MOTION || kind == Kind.SECTION ->
                pane(x, y, w, h, 3, true)
            kind == Kind.LOCATE -> pane(x, y, w, h, 3)
        }
        val color = when {
            primary -> p.recess
            !enabled -> p.disabled
            down || pressed -> p.text
            hot -> -1
            directory || tab || fixed -> p.dim
            else -> p.text
        }
        val mid = y + h / 2 + if (pressed) 1 else 0
        val size = when {
            h < u(15) || narrow -> 8
            tab && labelled -> 10
            kind == Kind.STYLE || kind == Kind.TIER || kind == Kind.MOTION || directory -> 9
            else -> 10
        }
        val hasText = caption.string.isNotEmpty()
        val role = if (primary || tab && down) Role.ACTION else Role.BODY
        val tw = if (hasText) width(caption, size, role) else 0
        val side = minOf(h - u(2), u(if (narrow || kind == Kind.STYLE) 11 else 13))
        val space = if (tw > 0) u(3) else 0
        val hasIcon = icon != null && (tw == 0 || side + space + tw + u(4) <= w)
        val block = tw + if (hasIcon) side + space else 0
        val start = if ((tab || directory) && labelled) x + u(3) else x + (w - block).coerceAtLeast(0) / 2
        val next = kind == Kind.STEP && icon == "next"
        val markX = if (next) start + block - side else start
        val iconInk = if (enabled && !primary && (down || hot)) p.accent else color
        val drawn = hasIcon && glyph(icon!!, markX, mid - side / 2, side, iconInk)
        if (hasText) {
            val tx = start + (if (drawn && !next) side + space else 0)
            text(caption, tx, mid - u(size) / 2 + 1, x + w - tx, size, color, role)
        } else if (!drawn && fallback != null) center(fallback, x, y, w, h, size, color)
        if (down && tab) {
            val length = .84f + .16f * pulse
            if (grid) {
                val half = (w * .30f * length).roundToInt()
                g.fill(x + w / 2 - half, y + h - u(2), x + w / 2 + half, y + h - u(1), p.accent)
            } else {
                val half = (h * .38f * length).roundToInt()
                g.fill(x, mid - half, x + u(1), mid + half, p.accent)
            }
        }
        if (focused) box(x, y, w, h, 3, 0, if (primary) p.recess else -1)
    }

    /** Anchor the leader at the projected block centre; reserve space for both ends before drawing. */
    fun pin(point: Vector3f, name: Component, status: Status): Pin? = with(d) {
        val x = point.x.roundToInt()
        val y = point.y.roundToInt()
        val r = u(4)
        val inset = viewportX + pad
        val color = palette.path(status)
        val available = split - inset - pad
        val size = if (narrow) 8 else 9
        if (x !in viewportX + r until split - r || y !in head + r until dock - r) {
            val off = label("outside")
            val wide = (width(off, size) + u(12)).coerceAtMost(available)
            val rows = letters.wrap(font, off, wide - u(10), u(size))
            val top = dock - u(6) - rows.size * u(size + 2)
            box(cx - wide / 2, top, wide, dock - top, 3, dark, palette.rim)
            rows.forEachIndexed { i, row ->
                letters.row(g, font, row, cx - wide / 2 + u(5), top + u(3) + i * u(size + 2), color, u(size))
            }
            return@with null
        }
        val back = point.z < 0f
        val note = if (back) name.copy().append(" · ").append(label("behind")) else name
        val wide = (width(note, size) + u(10)).coerceAtMost(available)
        val h = u(size + 6)
        val maxX = split - pad - wide
        val rightSpace = maxX - x
        val leftSpace = x - inset - wide
        val dir = if (x >= cx && rightSpace >= u(10) || leftSpace < u(10) && rightSpace > leftSpace) 1 else -1
        val reach = u(48).coerceAtMost(diameter / 4)
        val tx = (if (dir > 0) x + reach else x - reach - wide).coerceIn(inset, maxX)
        val ty = (if (y < cy) y - h - reach / 2 else y + reach / 2).coerceIn(head, dock - h)
        val endY = ty + h / 2
        val endX = if (dir > 0) tx else tx + wide
        val fault = status == Status.LENS || status == Status.BLOCKED
        g.enableScissor(viewportX, head, split, dock)
        try {
            if (!HelioliftLeader.draw(g, x, y, endX - dir * u(4), endY, endX, r, color, back, fault)) {
                val step = if (back) u(4) else 1
                for (py in minOf(y, endY) until maxOf(y, endY) step step) {
                    g.fill(x, py, x + 1, py + 1, color)
                }
                g.fill(minOf(x, endX), endY, maxOf(x, endX) + 1, endY + 1, color)
                box(x - r, y - r, 2 * r, 2 * r, 4, dark, color)
                glyph(if (fault) "close" else "locate", x - r, y - r, r * 2, color)
            }
            box(tx, ty, wide, h, 3, palette.recess, color)
            center(note, tx + u(2), ty, wide - u(4), h, size, color)
        } finally {
            g.disableScissor()
        }
        return@with Pin(x, y, r, tx, ty, wide, h).also { if (it.hit(mx.toDouble(), my.toDouble())) hover = note }
    }

    data class Pin(val x: Int, val y: Int, val r: Int, val tx: Int, val ty: Int, val w: Int, val h: Int) {
        fun hit(mx: Double, my: Double) =
            (mx >= tx && mx < tx + w && my >= ty && my < ty + h) ||
                (mx - x) * (mx - x) + (my - y) * (my - y) <= r * r
    }
}
