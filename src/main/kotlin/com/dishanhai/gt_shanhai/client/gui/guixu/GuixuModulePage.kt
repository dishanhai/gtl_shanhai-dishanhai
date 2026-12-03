// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui.guixu

import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMaterials.Type
import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMaterials.TypeStyle
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArchiveReadouts.text
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArStatus
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuHostGeometry
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuVisionCoreMachine
import com.lowdragmc.lowdraglib.gui.util.ClickData
import com.lowdragmc.lowdraglib.gui.widget.ComponentPanelWidget
import com.lowdragmc.lowdraglib.gui.widget.DraggableScrollableWidgetGroup
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import org.lwjgl.glfw.GLFW
import java.util.Locale
import java.util.function.Consumer
import java.util.function.Supplier

internal class GuixuModulePage(
    private val host: GuixuVisionCoreMachine, private val workbench: GuixuWorkbench,
    private val detail: ComponentPanelWidget, locate: Consumer<ClickData>
) : WidgetGroup(0, 0, 272, 144), GuixuWorkspacePage {
    internal enum class Filter { ALL, INSTALLED, WORKING, BLOCKED }
    private enum class State(val label: Component, val color: Int) {
        PENDING(text("workbench.pending"), GuixuMaterials.AUXILIARY),
        OFFLINE(text("locate.unloaded"), GuixuMaterials.AUXILIARY),
        EMPTY(text("workbench.module.empty"), GuixuMaterials.AUXILIARY),
        CONNECTED(text("slot.idle"), GuixuMaterials.TEXT),
        WORKING(text("slot.active"), GuixuMaterials.CYAN),
        BLOCKED(text("slot.blocked"), GuixuMaterials.ALERT)
    }

    private val slotLabels = Array(GuixuHostGeometry.SLOT_COUNT) { text("slot.local", it + 1) }
    private val data = GuixuTerminalData(host, localOnly = true)
    private val numericLabels = Array(slotLabels.size) { (it + 1).toString() }
    private val states = Array(slotLabels.size) { State.PENDING }
    private val filterLabels = Filter.entries.map { text("filter.${it.name.lowercase(Locale.ROOT)}") }
    private val filterButton = GuixuWidgetSkin.Control(0, 0, 20, 15, Supplier { filterLabels[workbench.moduleFilter.ordinal] },
        "ukn_layers", Type.CONTROL, Supplier { workbench.moduleFilter != Filter.ALL }) { click ->
        if (click.isRemote) {
            workbench.moduleFilter = Filter.entries[(workbench.moduleFilter.ordinal + 1) % Filter.entries.size]
            held = -1
        }
    }.apply { setClientSideWidget() }
    private val topology = GuixuWidgetSkin.Control(0, 0, 20, 15, Supplier { text("topology") },
        "ukn_mindmap", Type.CONTROL, Supplier { false }) { if (it.isRemote) workbench.showModuleTopology() }
        .apply { setClientSideWidget() }
    private val locateButton = GuixuWidgetSkin.Control(0, 0, 20, 15, Supplier { text("locate") },
        "ukn_structure", Type.CONTROL, Supplier { false }, locate)
    private val details = DraggableScrollableWidgetGroup(0, 0, 100, 80).apply {
        setYScrollBarWidth(4)
        setDraggable(false)
        setUseScissor(true)
        addWidget(detail)
    }
    private var matrixWidth = 128
    private var cell = 15
    private var held = -1
    private var keyboardMatrix = false
    private var sampleTick = Long.MIN_VALUE
    private var lastSelected = -1
    private var hoverSlot = -1
    private var hoverSince = 0L
    private val groups = listOf(text("workbench.module.ring"), text("workbench.module.upper"), text("workbench.module.lower"))

    init {
        addWidget(data)
        addWidget(details)
        addWidget(filterButton)
        addWidget(topology)
        addWidget(locateButton)
        arrange(272, 144)
    }

    override fun arrange(width: Int, height: Int) {
        setSize(width, height)
        matrixWidth = (width * .56).toInt().coerceIn(108, 204)
        cell = (matrixWidth - 8) / 8
        val right = matrixWidth + 4
        val detailWidth = width - right
        details.setSelfPosition(right, 17)
        details.setSize(detailWidth, height - 38)
        detail.setMaxWidthLimit(detailWidth - 12)
        filterButton.setSelfPosition(4, height - 19)
        filterButton.setSize(matrixWidth - 8, 15)
        locateButton.setSelfPosition(right, height - 19)
        locateButton.setSize(detailWidth - 23, 15)
        topology.setSelfPosition(width - 20, height - 19)
    }

    private fun refreshStates() {
        val world = host.level ?: return
        if (world.gameTime == sampleTick) return
        sampleTick = world.gameTime
        val status = GuixuArStatus.fromWire(host.hostArStatus())
        val mask = host.hostModuleMask()
        val loaded = data.loadedLocalSlots
        val reasons = host.hostModReason()
        for (i in states.indices) {
            states[i] = when {
                !status.known() || loaded == null -> State.PENDING
                !host.isHostFormedSync || loaded and (1L shl i) == 0L -> State.OFFLINE
                mask and (1L shl i) == 0L -> State.EMPTY
                status.enabled() && reasons[i] == GuixuVisionCoreMachine.REASON_WORKING -> State.WORKING
                reasons[i] >= GuixuVisionCoreMachine.REASON_NO_POWER -> State.BLOCKED
                else -> State.CONNECTED
            }
        }
    }

    private fun shown(i: Int) = when (workbench.moduleFilter) {
        Filter.ALL -> true
        Filter.INSTALLED -> states[i] in State.CONNECTED..State.BLOCKED
        Filter.WORKING -> states[i] == State.WORKING
        Filter.BLOCKED -> states[i] == State.BLOCKED
    }

    private fun slotX(i: Int) = positionX + 4 + i % 8 * cell
    private fun slotY(i: Int) = positionY + if (i < 16) 26 + i / 8 * 15 else 70

    private fun slotAt(x: Double, y: Double): Int {
        for (i in states.indices) {
            if (shown(i) && GuixuMaterials.contains(Type.RECESSED_SLOT, slotX(i), slotY(i), cell - 1, 14, x, y)) return i
        }
        return -1
    }

    override fun mouseClicked(x: Double, y: Double, button: Int): Boolean {
        keyboardMatrix = false
        if (button == 0) {
            held = slotAt(x, y)
            if (held >= 0) return true
        }
        return super.mouseClicked(x, y, button)
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        if (button != 0 || held < 0) return super.mouseReleased(x, y, button)
        val slot = held
        held = -1
        if (slotAt(x, y) == slot) {
            keyboardMatrix = true
            workbench.selectModule(slot)
            GuixuSound.SELECT.play()
        }
        return true
    }

    override fun keyPressed(key: Int, scan: Int, modifiers: Int): Boolean {
        val step = when (key) {
            GLFW.GLFW_KEY_LEFT -> -1
            GLFW.GLFW_KEY_RIGHT -> 1
            GLFW.GLFW_KEY_UP -> -8
            GLFW.GLFW_KEY_DOWN -> 8
            else -> return super.keyPressed(key, scan, modifiers)
        }
        if (widgets.any { it.isFocus }) return super.keyPressed(key, scan, modifiers)
        var candidate = workbench.selectedModule
        repeat(if (kotlin.math.abs(step) == 8) 3 else states.size) {
            candidate = Math.floorMod(candidate + step, states.size)
            if (shown(candidate)) {
                keyboardMatrix = true
                workbench.selectModule(candidate)
                return true
            }
        }
        return false
    }

    override fun drawInBackground(g: GuiGraphics, mx: Int, my: Int, partialTicks: Float) {
        refreshStates()
        val x = positionX
        val y = positionY
        val selected = workbench.selectedModule
        if (lastSelected != selected) {
            lastSelected = selected
            details.setScrollYOffset(0)
        }
        val hovered = slotAt(mx.toDouble(), my.toDouble())
        GuixuMaterials.draw(g, Type.SMOKED_CRYSTAL, x, y, matrixWidth, sizeHeight)
        GuixuMaterials.draw(g, Type.TELEMETRY, x + matrixWidth + 4, y, sizeWidth - matrixWidth - 4, sizeHeight)
        GuixuMaterials.label(g, text("workbench.modules"), x + 6, y + 4, matrixWidth - 12, TypeStyle.SECTION)
        GuixuMaterials.label(g, groups[0], x + 5, y + 15, matrixWidth - 10, TypeStyle.SUPPORT)
        GuixuMaterials.label(g, groups[1], x + 5, y + 58, matrixWidth / 2 - 8, TypeStyle.SUPPORT)
        GuixuMaterials.label(g, groups[2], slotX(20), y + 58, matrixWidth / 2 - 5, TypeStyle.SUPPORT)
        GuixuMaterials.label(g, slotLabels[selected], x + matrixWidth + 9, y + 5, sizeWidth - matrixWidth - 14, TypeStyle.SECTION)
        val font = Minecraft.getInstance().font
        for (i in states.indices) {
            val px = slotX(i)
            val py = slotY(i)
            val visible = shown(i)
            val active = visible && selected == i
            val state = states[i]
            GuixuMaterials.draw(g, if (active) Type.ACTIVE_CONTROL else Type.RECESSED_SLOT, px, py, cell - 1, 14,
                if (hovered == i) .72f else 0f, held == i, radius = GuixuMaterials.Geometry.SLOT)
            val digits = numericLabels[i]
            g.drawString(font, digits, px + (cell - 1 - font.width(digits)) / 2, py + 2,
                if (visible) GuixuMaterials.TEXT else GuixuMaterials.AUXILIARY, false)
            if (visible) drawState(g, state, px + (cell - 1) / 2, py + 10)
            if (active && keyboardMatrix && Minecraft.getInstance().lastInputType.isKeyboard)
                GuixuMaterials.draw(g, Type.FOCUS, px, py, cell - 1, 14, radius = GuixuMaterials.Geometry.SLOT)
        }
        super.drawInBackground(g, mx, my, partialTicks)
    }

    private fun drawState(g: GuiGraphics, state: State, x: Int, y: Int) {
        val color = state.color
        when (state) {
            State.PENDING -> g.fill(x, y + 1, x + 1, y + 2, color)
            State.OFFLINE -> g.hLine(x - 2, x + 2, y + 1, color)
            State.EMPTY -> g.renderOutline(x - 2, y, 5, 3, color)
            State.CONNECTED -> g.fill(x - 1, y, x + 2, y + 3, color)
            State.WORKING -> {
                g.fill(x - 2, y, x - 1, y + 3, color)
                g.hLine(x - 1, x + 2, y + 1, color)
            }
            State.BLOCKED -> {
                g.hLine(x - 1, x + 1, y, color)
                g.fill(x, y + 2, x + 1, y + 3, color)
            }
        }
    }

    override fun drawInForeground(g: GuiGraphics, mx: Int, my: Int, partialTicks: Float) {
        super.drawInForeground(g, mx, my, partialTicks)
        val slot = slotAt(mx.toDouble(), my.toDouble())
        val now = net.minecraft.Util.getMillis()
        if (hoverSlot != slot) {
            hoverSlot = slot
            hoverSince = now
        }
        if (slot < 0 || !GuixuMaterials.reducedControls() && now - hoverSince < 220) return
        val item = host.hostModMachineItems().getOrNull(slot)?.takeIf { it > 0 }?.let { Item.byId(it).description }
        gui?.modularUIGui?.setHoverTooltip(listOfNotNull(slotLabels[slot], states[slot].label, item),
            ItemStack.EMPTY, Minecraft.getInstance().font, null)
    }
}
