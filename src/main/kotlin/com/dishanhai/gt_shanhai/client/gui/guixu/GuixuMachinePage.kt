// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui.guixu

import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMaterials.Type
import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMaterials.TypeStyle
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArchiveReadouts.text
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArStatus
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuContainmentField
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuOperationState
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuTelemetryFormat
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuVisionCoreMachine
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture
import com.lowdragmc.lowdraglib.gui.widget.ComponentPanelWidget
import com.lowdragmc.lowdraglib.gui.widget.DraggableScrollableWidgetGroup
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget
import com.lowdragmc.lowdraglib.gui.widget.Widget
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import java.util.Locale
import java.math.BigInteger
import java.util.function.Supplier

/** Keeps the native diagnostics and configurators as the transport for machine operations. */
internal class GuixuMachinePage(private val host: GuixuVisionCoreMachine, private val native: Widget) :
    WidgetGroup(0, 0, 272, 144), GuixuWorkspacePage {
    private val nativeChildren = (native as? WidgetGroup)?.widgets.orEmpty()
    private val slots = nativeChildren.filterIsInstance<SlotWidget>()
    private val report = nativeChildren.filterIsInstance<DraggableScrollableWidgetGroup>().firstOrNull()
    private val slotLabels = listOf("slot.yield", "workbench.control.thread", "slot.rewrite").map { text(it) }
    private var detailed = false
    private val diagnostics = GuixuWidgetSkin.Control(0, 0, 20, 15,
        Supplier { text("workbench.control.diagnostics") }, "ukn_layers", Type.CONTROL, Supplier { detailed }) {
        if (it.isRemote) {
            detailed = !detailed
            report?.setVisible(detailed)?.setActive(detailed)
        }
    }.apply {
        setClientSideWidget()
        setVisible(report != null).setActive(report != null)
    }
    private val data = GuixuTerminalData(host)
    private val summary = GuixuTelemetryWidget(host, data).apply { expanded = true }
    private val fieldNames = GuixuContainmentField.Status.entries.map { it.name.lowercase(Locale.ROOT) }
    private val operationNames = GuixuOperationState.entries.map { it.name.lowercase(Locale.ROOT) }
    private val keys = listOf("certification", "mode", "operation", "connections", "field", "energy_in", "energy_out")
        .map { text("workbench.control.$it") }
    private val pending = text("workbench.pending")
    private var snapshotWire: LongArray? = null
    private var previousFormed = false
    private var known = false
    private var readings: List<Component> = List(keys.size) { pending }
    private var energyTick = Long.MIN_VALUE
    private var energyReadings = listOf(pending, pending)
    private var leftWidth = 0

    init {
        native.setBackground(IGuiTexture.EMPTY)
        report?.setVisible(false)
        addWidget(data)
        addWidget(native)
        addWidget(summary)
        addWidget(diagnostics)
        arrange(272, 144)
    }

    override fun arrange(width: Int, height: Int) {
        setSize(width, height)
        val rightWidth = if (width >= 350) (width / 3).coerceAtLeast(108) else 0
        leftWidth = width - rightWidth - if (rightWidth > 0) 5 else 0
        native.setSelfPosition(0, 0)
        native.setSize(leftWidth, height)
        val slotRow = 83
        slots.forEachIndexed { i, slot -> slot.setSelfPosition(6 + i * (leftWidth - 12) / slots.size, slotRow) }
        report?.let {
            val reportTop = if (height >= 133) 106 else 17
            val reportBottom = if (height >= 133) height - 2 else slotRow - 2
            it.setSelfPosition(0, reportTop)
            it.setSize(leftWidth, reportBottom - reportTop)
            it.getWidgetsByType(ComponentPanelWidget::class.java).forEach { panel -> panel.setMaxWidthLimit(leftWidth - 16) }
        }
        diagnostics.setSelfPosition(leftWidth - 25, 2)
        summary.setSelfPosition(leftWidth + 5, 0)
        summary.setSize(rightWidth.coerceAtLeast(1), height)
        summary.setVisible(rightWidth > 0).setActive(rightWidth > 0)
    }

    private fun energy(): List<Component> {
        val tick = host.level?.gameTime ?: return energyReadings
        if (tick == energyTick) return energyReadings
        energyTick = tick
        val flags = host.hostEnergyDisplayFlags()
        energyReadings = listOf(
            energyValue(host.hostInputStoredBig(), host.hostInputCapacityBig(), flags and 15),
            energyValue(host.hostOutputStoredBig(), host.hostOutputCapacityBig(), flags ushr 4 and 15)
        )
        return energyReadings
    }

    private fun energyValue(stored: BigInteger?, capacity: BigInteger?, flags: Int): Component = when {
        !known -> pending
        flags and GuixuVisionCoreMachine.DISPLAY_ABSENT != 0 -> text("workbench.control.energy_absent")
        stored == null || capacity == null -> text("workbench.control.energy_unknown")
        else -> {
            val limit = if (flags and GuixuVisionCoreMachine.DISPLAY_INFINITE != 0) text("unlimited")
                else Component.literal(GuixuTelemetryFormat.number(capacity))
            text("workbench.control.energy_value", GuixuTelemetryFormat.number(stored), limit)
        }
    }

    private fun refresh() {
        val wire = host.hostArStatus()
        val formed = host.isHostFormedSync
        if (previousFormed == formed && snapshotWire?.contentEquals(wire) == true) return
        snapshotWire = wire.copyOf()
        previousFormed = formed
        val state = GuixuArStatus.fromWire(wire)
        known = state.known()
        readings = if (!state.known()) List(keys.size) { pending } else listOf(
            text(if (formed) "formed" else "unformed"),
            text("workbench.control.parallel"),
            if (!formed || !state.enabled()) text("operation.disabled") else
                operationNames.getOrNull(state.operation())?.let { text("operation.$it") } ?: pending,
            if (formed) Component.literal((state.localModules() + state.remoteModules() + state.echoModules()).toString())
                else text("unformed"),
            if (formed) {
                if (state.containment() == -1) text("field_state.absent")
                else fieldNames.getOrNull(state.containment())?.let { text("field_state.$it") } ?: pending
            } else text("unformed")
        )
    }

    override fun drawInBackground(g: GuiGraphics, mx: Int, my: Int, partialTicks: Float) {
        val x = positionX
        val y = positionY
        refresh()
        val allReadings = readings + energy()
        GuixuMaterials.draw(g, Type.SMOKED_CRYSTAL, x, y, leftWidth, minOf(102, sizeHeight))
        GuixuMaterials.label(g, text("workbench.machine"), x + 8, y + 6, leftWidth - 35, TypeStyle.SECTION)
        val labelWidth = (leftWidth * .42).toInt()
        keys.forEachIndexed { i, key ->
            val row = y + 16 + 9 * i
            GuixuMaterials.label(g, key, x + 8, row, labelWidth - 8, TypeStyle.SUPPORT)
            GuixuMaterials.label(g, allReadings[i], x + labelWidth + 2, row, leftWidth - labelWidth - 9)
        }
        slots.forEachIndexed { i, slot ->
            val label = slotLabels.getOrNull(i) ?: return@forEachIndexed
            GuixuMaterials.label(g, label, slot.positionX + 20, slot.positionY + 5,
                (leftWidth - 12) / slots.size - 23, TypeStyle.SUPPORT)
        }
        super.drawInBackground(g, mx, my, partialTicks)
    }

    override fun drawInForeground(g: GuiGraphics, mx: Int, my: Int, partialTicks: Float) {
        super.drawInForeground(g, mx, my, partialTicks)
        if ((!detailed || sizeHeight >= 133) && mx in positionX until positionX + leftWidth &&
            my in positionY + 16 until positionY + 16 + keys.size * 9) {
            val row = (my - positionY - 16) / 9
            val level = if (row < readings.size) readings[row] else energy()[row - readings.size]
            gui?.modularUIGui?.setHoverTooltip(listOf(keys[row], level),
                net.minecraft.world.item.ItemStack.EMPTY, Minecraft.getInstance().font, null)
        }
    }
}
