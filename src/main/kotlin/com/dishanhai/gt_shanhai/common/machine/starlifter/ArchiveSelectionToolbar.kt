// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig as Config
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import kotlin.math.roundToInt

internal class ArchiveSelectionToolbar(private val screen: StellarEngineeringArchive) {
    data class Action(val name: String, val icon: String, val available: () -> Boolean = { true }, val run: () -> Unit) {
        val label: Component get() = Component.translatable("gt_shanhai.ukn.selection.$name")
    }

    private val reveal = motion().layeredMotion(140, 90)
    private var bounds: Bounds? = null
    private var lastBounds: Bounds? = null
    private var visibleHeight = 0
    private var pressed: ArchiveButton? = null
    private var visibleButtons = emptyList<ArchiveButton>()
    private var actionMask = 0
    private val buttons by lazy {
        val actions = screen.selectionActions().filter { it.name in inlineActions }
        (actions + Action("more", "ukn_more", run = screen::openSelectionMenu)).map { action ->
            action to ArchiveDesign.button(screen.archiveFont, 0, 0, 20, 20, action.label, action.icon, action.run)
        }
    }

    fun render(graphics: GuiGraphics, mx: Int, my: Int, partial: Float, selection: Bounds?, now: Long) {
        val target = selection?.let {
            var available = 0
            var count = 0
            for (index in 0 until buttons.lastIndex) {
                if (!buttons[index].first.available()) continue
                available = available or (1 shl index)
                if (++count == 4) break
            }
            if (available != actionMask) {
                actionMask = available
                visibleButtons = buttons.mapIndexedNotNull { index, (_, button) ->
                    button.takeIf { index == buttons.lastIndex || available and (1 shl index) != 0 }
                }
            }
            place(it, screen.width, screen.height, visibleButtons.size)
        }
        val reduced = ArchiveDesign.reduced()
        reveal.setShown(target != null, now, reduced)
        val amount = reveal.tick(now, Config.knowledgeMotionSpeed() / 100.0, reduced)
        bounds = target
        if (target != null) lastBounds = target
        else {
            pressed?.setFocused(false)
            pressed = null
        }
        val frame = lastBounds ?: return
        if (amount <= 0f || visibleButtons.isEmpty()) return
        val left = frame.x()
        val top = frame.y()
        val width = frame.width()
        val height = frame.height()
        visibleHeight = (height * amount).roundToInt()
        val slot = (width - 4) / visibleButtons.size
        graphics.enableScissor(left, top, left + width, top + visibleHeight)
        try {
            ArchiveDesign.box(graphics, left, top, width, height, ArchiveDesign.HEADER, ArchiveDesign.LINE, 5f)
            val hovered = contains(mx.toDouble(), my.toDouble())
            visibleButtons.forEachIndexed { index, button ->
                button.x = left + 2 + index * slot
                button.y = top + 2
                button.width = slot
                button.render(graphics, if (hovered) mx else -1, if (hovered) my else -1, partial)
            }
        } finally {
            graphics.disableScissor()
        }
    }

    fun contains(x: Double, y: Double): Boolean = bounds?.let {
        x >= it.x() && x < it.x() + it.width() && y >= it.y() && y < it.y() + visibleHeight
    } == true

    fun trainingNoteBounds(): ResearchArea? {
        val frame = bounds ?: return null
        val control = buttons.firstOrNull { it.first.name == "note" }?.second ?: return null
        if (control !in visibleButtons || visibleHeight < 4) return null
        return ResearchArea(control.x.toDouble(), control.y.toDouble(), (control.x + control.width).toDouble(),
            minOf(control.y + control.height, frame.y() + visibleHeight).toDouble())
    }

    fun press(x: Double, y: Double, button: Int): Boolean {
        if (!contains(x, y)) return false
        pressed = visibleButtons.firstOrNull { it.mouseClicked(x, y, button) }
        return true
    }

    fun release(x: Double, y: Double, button: Int): Boolean {
        val widget = pressed ?: return false
        if (button != 0) return false
        pressed = null
        widget.mouseReleased(if (widget in visibleButtons && contains(x, y)) x else -1.0, y, button)
        return true
    }

    companion object {
        private val inlineActions = setOf("copy", "formatted", "highlight", "note", "with_source", "search")
        fun place(selection: Bounds, width: Int, height: Int, slots: Int): Bounds? {
            val margin = 4
            val gap = 4
            val w = minOf(width - 2 * margin, slots * 23 + 4)
            val h = 24
            if (w < slots * 15 || height < h + margin * 2) return null
            val left = selection.x()
            val top = selection.y()
            val right = left + selection.width()
            val bottom = top + selection.height()
            val centered = (left + (selection.width() - w) / 2).coerceIn(margin, width - w - margin)
            val sideY = (top + (selection.height() - h) / 2).coerceIn(margin, height - h - margin)
            return when {
                top - gap - h >= margin -> Bounds(centered, top - gap - h, w, h)
                bottom + gap + h <= height - margin -> Bounds(centered, bottom + gap, w, h)
                right + gap + w <= width - margin -> Bounds(right + gap, sideY, w, h)
                left - gap - w >= margin -> Bounds(left - gap - w, sideY, w, h)
                else -> null
            }
        }
    }
}
