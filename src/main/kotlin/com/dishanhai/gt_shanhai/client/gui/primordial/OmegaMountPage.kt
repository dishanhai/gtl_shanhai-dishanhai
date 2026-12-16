package com.dishanhai.gt_shanhai.client.gui.primordial

import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity.text
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget
import com.lowdragmc.lowdraglib.gui.widget.Widget
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import java.util.function.Function

/** The six original slot anchors are all inside 190×125. Nothing is clipped by a scroll viewport. */
class OmegaMountPage(heat: Boolean, required: Int, private val describe: Function<ItemStack, Component>) :
    WidgetGroup(0, 0, 190, 125) {

    private val intro = text("module.mounted")
    private val basic = text("module.mount.basics")
    private val thermal = if (heat) text("module.mount.thermal", required) else text("module.mount.no_heat")
    private val slots = ArrayList<SlotWidget>(6)
    private val fillLabels by lazy { Array(slots.size + 1) { "$it / ${slots.size}" } }

    init {
        // Long rules belong to the labelled header, not the empty socket beneath the mouse on tab change.
        val guide = object : Widget(3, 5, 184, 12) {}
        guide.setHoverTooltips(intro, basic, thermal, text("module.mount.core"),
            text("module.mount.effects"), text("module.mount.research"),
            text("module.mount.config", "gt_shanhai-common.toml → primordial_omega_engine"))
        addWidget(guide)
    }

    fun mount(slot: SlotWidget) {
        slot.setId("omega_resource")
        slot.setHoverTooltips(text("module.mount.slot", slots.size + 1), text("module.mount.tip"))
        slots.add(slot)
        addWidget(slot)
        addWidget(Details(slot, slots.size))
    }

    override fun drawInBackground(g: GuiGraphics, mx: Int, my: Int, ticks: Float) {
        val x = positionX
        val y = positionY
        g.fill(x + 3, y + 5, x + 187, y + 122, 0xed1a1612.toInt())
        g.fill(x + 3, y + 5, x + 187, y + 17, OmegaSkin.ELEVATED)
        OmegaConsole.fit(g, intro, x + 7, y + 7, 141, OmegaConsole.GOLD)
        val filled = slots.count { it.handler?.item?.isEmpty == false }
        g.drawString(net.minecraft.client.Minecraft.getInstance().font, if (slots.any { it.handler == null }) "…" else fillLabels[filled],
            x + 153, y + 7, OmegaConsole.WHITE, false)
        OmegaConsole.fit(g, basic, x + 7, y + 20, 176, OmegaConsole.WHITE)
        OmegaConsole.fit(g, thermal, x + 7, y + 30, 176, OmegaSkin.SECONDARY)
        super.drawInBackground(g, mx, my, ticks)
    }

    private inner class Details(private val slot: SlotWidget, number: Int) :
        Widget(slot.selfPositionX + 21, slot.selfPositionY - 2, 63, 22) {
        private val title = text("module.mount.slot", number)
        private var item: ItemStack? = null
        private var caption: Component = Component.empty()

        override fun drawInBackground(g: GuiGraphics, mx: Int, my: Int, ticks: Float) {
            val stack = slot.handler?.item ?: return
            val old = item
            if (old == null || !ItemStack.matches(old, stack)) {
                item = stack.copy()
                caption = describe.apply(stack)
                setHoverTooltips(title, caption)
            }
            val x = positionX
            val y = positionY
            g.fill(x - 22, y - 2, x + 60, y - 1, OmegaSkin.EDGE)
            OmegaConsole.fit(g, title, x, y + 1, sizeWidth, OmegaConsole.GOLD)
            OmegaConsole.fit(g, caption, x, y + 12, sizeWidth, if (stack.isEmpty) OmegaSkin.SECONDARY else OmegaConsole.WHITE)
        }
    }
}
