package com.dishanhai.gt_shanhai.client.gui.primordial

import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity.GOLD
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity.text
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture
import com.lowdragmc.lowdraglib.gui.texture.ColorRectTexture
import com.lowdragmc.lowdraglib.gui.util.ClickData
import com.lowdragmc.lowdraglib.gui.widget.ButtonWidget
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.chat.Component
import java.util.function.Consumer
import java.util.function.IntSupplier
import java.util.function.Supplier

/** Native slots, scrolling text and actions stay in the LDLib menu. No second screen or client-side command path. */
class OmegaModulePage(
    private val status: Supplier<Connection>,
    private val pool: Supplier<Pool>
) : WidgetGroup(0, 0, 190, 125) {
    enum class Pool {
        UNKNOWN, NONE, SHARED, INDEPENDENT;
        val label: Component = text("module.pool." + name.lowercase())
    }

    enum class Connection {
        SYNC, UNFORMED, DISABLED, REQUIRES_HOST, LINKED, STANDALONE, OFFLINE;
        val label: Component = text("module." + name.lowercase())

        // Bits 0..2 describe the host. Zero in bits 3..4 means no confirmed option; 5..6 encode the batch pool.
        internal fun snapshot(choice: Int, pool: Pool): Int = ordinal or ((choice + 1) shl 3) or (pool.ordinal shl 5)

        companion object {
            internal fun of(snapshot: Int): Connection = entries.getOrNull(snapshot and 7) ?: SYNC
            internal fun choice(snapshot: Int): Int = ((snapshot shr 3) and 3) - 1
            internal fun pool(snapshot: Int) = Pool.entries[(snapshot shr 5) and 3]
        }
    }

    companion object {
        @JvmStatic fun track(): IGuiTexture = ColorRectTexture(0xff241f19.toInt())
        @JvmStatic fun thumb(): IGuiTexture = ColorRectTexture(OmegaSkin.EDGE)
        private const val READOUT = 81
        private const val RAIL_X = 132
        private const val RAIL_WIDTH = 54
        private val inventory = text("module.sockets")
        private val modes = text("module.routing")
        private val noSlot = text("module.no_slot")
        private val risk = text("module.permission")
        private val pending = text("module.pending")
        private val notSelected = text("module.undecided")
    }

    private class Port(val slot: SlotWidget, val label: Component)
    private val ports = ArrayList<Port>(3)
    private val fillLabels by lazy { Array(ports.size + 1) { "$it / ${ports.size}" } }
    private var selection: IntSupplier? = null
    private var options = emptyList<Component>()
    private var sent = -1
    private var reading = 0
    private var changedAt = Long.MIN_VALUE

    fun port(slot: SlotWidget, key: String) {
        slot.setId("omega_resource")
        slot.setHoverTooltips(
            text("module.port.$key").withStyle { it.withColor(GOLD) },
            text("module.port.$key.tip")
        )
        ports.add(Port(slot, text("module.$key")))
    }

    /** First paint is deliberately neutral until the server supplies both state and selected option. */
    fun choices(value: IntSupplier, vararg keys: String) {
        require(keys.size == 2 || keys.size == 3)
        selection = value
        options = keys.map { text("module.$it.selected") }
    }

    fun option(index: Int, key: String, action: Consumer<ClickData>, vararg tips: Component) {
        val triple = options.size == 3
        val w = if (triple) 16 else 24
        val x = RAIL_X + 2 + index * (if (triple) 17 else 26)
        val texture = Choice(index, text("module.$key"))
        addWidget(ButtonWidget(x, 75, w, 16, texture, action).setHoverTooltips(*tips))
    }

    override fun detectAndSendChanges() {
        super.detectAndSendChanges()
        val choice = selection?.asInt?.takeIf { it in options.indices } ?: -1
        val next = status.get().snapshot(choice, pool.get())
        if (next != sent) {
            sent = next
            writeUpdateInfo(READOUT) { it.writeByte(next) }
        }
    }

    override fun readUpdateInfo(id: Int, buffer: FriendlyByteBuf) {
        if (id != READOUT) return super.readUpdateInfo(id, buffer)
        val next = buffer.readUnsignedByte().toInt()
        if (reading != 0 && next != reading) changedAt = ShBetterUiApi.motion().nowMs()
        reading = next
    }

    private val selected: Int get() = Connection.choice(reading)

    override fun drawInBackground(g: GuiGraphics, mx: Int, my: Int, ticks: Float) {
        val x = positionX
        val y = positionY
        val rail = x + RAIL_X
        val state = Connection.of(reading)
        val accent = when (state) {
            Connection.UNFORMED, Connection.REQUIRES_HOST, Connection.OFFLINE -> OmegaSkin.WARNING
            Connection.DISABLED -> OmegaSkin.CRITICAL
            Connection.LINKED, Connection.STANDALONE -> OmegaSkin.ENERGY
            else -> OmegaSkin.SECONDARY
        }
        // Group hierarchy, not a separate rounded card for every reading.
        g.fill(x + 4, y + 5, x + 128, y + 121, 0xd5151210.toInt())
        g.fill(x + 4, y + 5, x + 128, y + 24, OmegaSkin.ELEVATED)
        g.fill(x + 4, y + 5, x + 6, y + 24, accent)
        OmegaConsole.fit(g, state.label, x + 10, y + 10, 114, accent)
        g.fill(rail, y + 5, rail + RAIL_WIDTH, y + 121, 0xec221d16.toInt())
        g.fill(rail + 3, y + 24, rail + RAIL_WIDTH - 3, y + 25, OmegaSkin.EDGE)
        if (changedAt != Long.MIN_VALUE && !UiPreferences.configured().reducedMotion()) {
            val age = ShBetterUiApi.motion().nowMs() - changedAt
            if (age in 0L until 230L) {
                val alpha = ((230L - age) * 255 / 230).toInt()
                g.fill(rail + 3, y + 24, rail + RAIL_WIDTH - 3, y + 25, (alpha shl 24) or GOLD)
            } else changedAt = Long.MIN_VALUE
        }
        val heading = when (options.size) { 3 -> modes; 2 -> risk; else -> inventory }
        OmegaConsole.fit(g, heading, rail + 4, y + 10, 46, OmegaConsole.GOLD)
        val poolY = if (options.isEmpty()) 46 else 26
        OmegaConsole.fit(g, Connection.pool(reading).label, rail + 3, y + poolY, 48, OmegaSkin.SECONDARY)
        if (options.isEmpty()) {
            var installed = 0
            for (port in ports) if (port.slot.handler?.item?.isEmpty == false) installed++
            val count = if (ports.any { it.slot.handler == null }) "…" else fillLabels[installed]
            g.drawString(Minecraft.getInstance().font, count, rail + 4, y + 28, OmegaConsole.WHITE, false)
            if (ports.size == 2) OmegaConsole.fit(g, noSlot, rail + 4, y + 100, 46, OmegaSkin.SECONDARY)
            // Mark occupation only: empty sockets need not be a fault.
            for ((i, port) in ports.withIndex()) {
                val left = rail + 4 + i * 16
                g.fill(left, y + 40, left + 13, y + 42, if (port.slot.handler?.item?.isEmpty != false) OmegaSkin.EDGE else OmegaConsole.GOLD)
            }
        } else {
            val caption = options.getOrNull(selected) ?: if (reading == 0 || options.size == 3) pending else notSelected
            OmegaConsole.fit(g, caption, rail + 3, y + 61, 48, OmegaConsole.WHITE)
        }
        for (port in ports) {
            val slot = port.slot
            val labelX = if (slot.selfPositionX >= 156) slot.positionX - 26 else slot.positionX + 20
            val hot = slot.isMouseOverElement(mx.toDouble(), my.toDouble())
            OmegaConsole.fit(g, port.label, labelX, slot.positionY + 5, 24,
                if (hot) OmegaConsole.GOLD else OmegaConsole.WHITE)
        }
        super.drawInBackground(g, mx, my, ticks)
    }

    /** Interpolated hover is not a receipt. Only the server-selected option gets a persistent underline. */
    private inner class Choice(private val index: Int, private val label: Component) : IGuiTexture {
        private var last = -1L
        private var level = 0f
        override fun draw(g: GuiGraphics, mx: Int, my: Int, x: Float, y: Float, w: Int, h: Int) {
            val left = x.toInt()
            val top = y.toInt()
            val focused = mx >= left && mx < left + w && my >= top && my < top + h
            val now = ShBetterUiApi.motion().nowMs()
            val dt = if (last < 0 || UiPreferences.configured().reducedMotion()) 1f
                else (now - last).coerceIn(0, 110) / 110f
            last = now
            level = (level + if (focused) dt else -dt).coerceIn(0f, 1f)
            val checked = index == selected
            val ink = if (checked) OmegaConsole.WHITE else OmegaConsole.GOLD
            val font = Minecraft.getInstance().font
            g.fill(left, top, left + w, top + h, if (checked) 0xff523d27.toInt() else 0xff1a1612.toInt())
            if (level > 0) g.fill(left, top, left + w, top + h, ((level * 55).toInt() shl 24) or 0xdfc18a)
            g.renderOutline(left, top, w, h, if (focused || checked) OmegaConsole.GOLD else 0xff98764b.toInt())
            if (checked) g.fill(left + 3, top + h - 3, left + w - 3, top + h - 2, ink)
            val dx = ((w - font.width(label)) / 2).coerceAtLeast(1)
            OmegaConsole.fit(g, label, left + dx, top + 4, w - dx - 1, ink)
        }
    }
}
