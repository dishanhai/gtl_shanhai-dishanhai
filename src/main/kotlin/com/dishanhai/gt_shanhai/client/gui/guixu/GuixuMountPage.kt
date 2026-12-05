// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui.guixu

import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMaterials.Type
import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMaterials.TypeStyle
import com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipCatalog
import com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltips
import com.dishanhai.gt_shanhai.common.heat.ShanhaiHeatGate
import com.dishanhai.gt_shanhai.common.heat.ShanhaiHeatGate.Requirement
import com.dishanhai.gt_shanhai.common.heat.ShanhaiHeatSources
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArchiveReadouts
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArchiveReadouts.text
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArStatus
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuVisionCoreMachine
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTypes
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup
import com.lowdragmc.lowdraglib.misc.ItemStackTransfer
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack

internal class GuixuMountPage(private val host: GuixuVisionCoreMachine, storage: ItemStackTransfer) :
    WidgetGroup(0, 0, 272, 144), GuixuWorkspacePage {
    private data class Reading(val status: Component, val detail: Component?, val warning: Boolean)

    private val titles = Array(GuixuArchiveReadouts.mountSlots) { text("workbench.mount.number", it + 1) }
    private val slots = Array(titles.size) { i -> SlotWidget(storage, i, 0, 0, true, true).apply {
        setHoverTooltips(text("slot.mount", i + 1))
    } }
    private val heading = text("workbench.mount.title")
    private val scope = text("workbench.mount.scope")
    private val rule = text("workbench.mount.rule", ShanhaiHeatGate.REQUIRED_COUNT)
    private val waiting = text("workbench.pending")
    private val empty = text("workbench.module.empty")
    private val installed = text("workbench.mount.installed")
    private val standby = text("workbench.mount.unformed")
    private val unqualified = text("workbench.mount.no_source")
    private val qualified = text("workbench.mount.source")
    private var contents: List<ShanhaiHeatGate.SlotContent>? = null
    private var ready = false
    private var available = false
    private val readings = Array(titles.size) { Reading(waiting, null, false) }
    private var cardWidth = 0
    private var cardHeight = 0

    init {
        slots.forEach(::addWidget)
        arrange(272, 144)
    }

    override fun arrange(width: Int, height: Int) {
        setSize(width, height)
        cardWidth = (width - 8) / slots.size
        cardHeight = (height - 52).coerceAtMost(88)
        slots.forEachIndexed { i, slot -> slot.setSelfPosition(i * (cardWidth + 4) + (cardWidth - 18) / 2, 36) }
    }

    private fun refresh() {
        val next = host.extraMountContents
        val known = GuixuArStatus.fromWire(host.hostArStatus()).known()
        val formed = host.isHostFormedSync
        if (next === contents && ready == known && available == formed) return
        ready = known
        available = formed
        contents = next
        next.forEachIndexed { i, slot ->
            val heat = slot.coilTemperature > 0 || slot.containmentTier > 0
            val temperature = Requirement.heatTemp(slot.coilTemperature)
            val tier = Requirement.scTier(slot.containmentTier)
            val qualifies = slot.allData ||
                slot.coilTemperature > 0 && ShanhaiHeatGate.slotSatisfies(temperature, slot) ||
                slot.containmentTier > 0 && ShanhaiHeatGate.slotSatisfies(tier, slot)
            readings[i] = when {
                !ready -> Reading(waiting, null, false)
                slot.count == 0 -> Reading(empty, null, false)
                !available -> Reading(standby, installed, true)
                slot.isBlank -> Reading(unqualified, installed, true)
                heat && !qualifies -> Reading(text("workbench.mount.short", slot.count, ShanhaiHeatGate.REQUIRED_COUNT), installed, true)
                else -> Reading(qualified, when {
                    slot.coilTemperature > 0 -> text("workbench.mount.temperature", slot.coilTemperature)
                    slot.containmentTier > 0 -> text("workbench.mount.tier", slot.containmentTier)
                    else -> installed
                }, false)
            }
        }
    }

    override fun drawInBackground(g: GuiGraphics, mx: Int, my: Int, partialTicks: Float) {
        refresh()
        val x = positionX
        val y = positionY
        val font = Minecraft.getInstance().font
        GuixuMaterials.label(g, heading, x + 5, y + 4, sizeWidth - 10, TypeStyle.SECTION)
        for (i in slots.indices) {
            val left = x + i * (cardWidth + 4)
            val reading = readings[i]
            GuixuMaterials.draw(g, Type.SMOKED_CRYSTAL, left, y + 18, cardWidth, cardHeight)
            GuixuMaterials.label(g, titles[i], left + 5, y + 23, cardWidth - 10, TypeStyle.SUPPORT)
            if (reading.warning) g.fill(left + 5, y + 57, left + 7, y + 65, GuixuMaterials.ALERT)
            GuixuMaterials.label(g, reading.status, left + 10, y + 57, cardWidth - 14)
            if (cardHeight >= 62) reading.detail?.let {
                GuixuMaterials.label(g, it, left + 5, y + 69, cardWidth - 10, TypeStyle.SUPPORT)
            }
        }
        val start = y + cardHeight + 24
        GuixuMaterials.label(g, scope, x + 5, start, sizeWidth - 10, TypeStyle.SUPPORT)
        val ruleLines = font.split(rule, sizeWidth - 10)
        ruleLines.forEachIndexed { i, line ->
            val top = start + 11 + i * 10
            if (top + 8 <= y + sizeHeight) g.drawString(font, line, x + 5, top, GuixuMaterials.MUTED, false)
        }
        super.drawInBackground(g, mx, my, partialTicks)
    }

    override fun drawInForeground(g: GuiGraphics, mx: Int, my: Int, partialTicks: Float) {
        super.drawInForeground(g, mx, my, partialTicks)
        val offset = mx - positionX
        if (offset !in 0 until sizeWidth) return
        val index = (offset / (cardWidth + 4)).coerceIn(slots.indices)
        val inCard = offset - index * (cardWidth + 4) in 0 until cardWidth
        val reading = readings[index]
        val font = Minecraft.getInstance().font
        if (inCard && my - positionY in 18 until 18 + cardHeight && Screen.hasShiftDown()) {
            val candidate = gui?.entityPlayer?.containerMenu?.carried ?: ItemStack.EMPTY
            val comparison = compareMount(host.getExtraMountStack(index), candidate)
            if (comparison.isNotEmpty()) {
                SeriesTooltips.component(g, font, comparison, mx, my, SeriesTooltipCatalog.GUIXU, TooltipTypes.VALUE)
                return
            }
        }
        if (slots[index].isMouseOverElement(mx.toDouble(), my.toDouble())) return
        val lines = when (my - positionY) {
            in 18 until 18 + cardHeight -> {
                if (!inCard) return
                val content = contents?.get(index)
                listOfNotNull(titles[index], reading.status, reading.detail,
                    if (content != null && (content.coilTemperature > 0 || content.containmentTier > 0))
                        text("industrial.compare.hint") else null)
            }
            in 18 + cardHeight until sizeHeight -> listOf(scope, rule)
            else -> return
        }
        SeriesTooltips.component(g, font, lines, mx, my, SeriesTooltipCatalog.GUIXU,
            if (reading.warning) TooltipTypes.DIAGNOSTIC else TooltipTypes.ACTION)
    }

    private fun compareMount(installed: ItemStack, candidate: ItemStack): List<Component> {
        if (candidate.isEmpty || installed.isEmpty) return emptyList()
        val from = ShanhaiHeatSources.slotContentOf(installed)
        val to = ShanhaiHeatSources.slotContentOf(candidate)
        val change = when {
            from.coilTemperature > 0 && to.coilTemperature > 0 ->
                text("industrial.compare.heat", from.coilTemperature, to.coilTemperature)
            from.containmentTier > 0 && to.containmentTier > 0 ->
                text("industrial.compare.tier", from.containmentTier, to.containmentTier)
            else -> return emptyList()
        }
        return listOf(text("industrial.compare.title", candidate.hoverName), change)
    }
}
