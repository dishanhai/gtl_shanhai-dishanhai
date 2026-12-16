package com.dishanhai.gt_shanhai.client.gui.primordial

import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.gui.starlifter.EngineeringMarks
import com.dishanhai.gt_shanhai.client.guide.KnowledgeAccess
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity
import com.dishanhai.gt_shanhai.common.machine.primordial.OmegaPrecision
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity.text
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineMachine
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.dishanhai.sh_better_ui.client.gui.scaled.UiLayeredMotion
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.dishanhai.uge.GuideDestination
import com.dishanhai.uge.GuideId
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture
import com.lowdragmc.lowdraglib.gui.widget.ButtonWidget
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget
import com.lowdragmc.lowdraglib.gui.widget.Widget
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup
import com.lowdragmc.lowdraglib.misc.ItemStackTransfer
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW

object OmegaConsole {
    internal const val ID = "omega_terminal"
    internal const val WIDTH = OmegaFrame.WIDTH - 8
    internal const val HEIGHT = OmegaFrame.HEIGHT - 94
    internal const val SCENE = 4
    internal const val PANEL = OmegaSkin.PANEL
    internal const val BLACK = OmegaSkin.FOUNDATION
    internal const val GOLD = 0xffdfc18a.toInt()
    internal const val WHITE = 0xffdfe8ee.toInt()
    private val guide = GuideId("gt_shanhai", "primordial_omega_engine")

    internal fun openGuide(anchor: String) = KnowledgeAccess.open(GuideDestination(guide, anchor))

    @JvmStatic
    fun create(engine: PrimordialOmegaEngineMachine, thread: ItemStackTransfer, matter: ItemStackTransfer): Widget {
        val controls = WidgetGroup(0, 0, WIDTH, HEIGHT)
        controls.setId(ID)
        val panel = Console(engine)
        controls.addWidget(panel)
        controls.addWidget(hotspot(OmegaDeck.identity) { openGuide("overview") }
            .setHoverTooltips(text("knowledge_entry"), PrimordialIdentity.affiliation()))
        controls.addWidget(hotspot(OmegaDeck.core, panel::openDiagnostics))
        controls.addWidget(slot(OmegaDeck.sockets[0], thread, "thread_slot"))
        controls.addWidget(slot(OmegaDeck.sockets[1], matter, "matter_slot"))

        // Keep native widget order and server selection semantics. Inline hints avoid a tooltip
        // covering the next row when the pointer spawns at the centre of the inventory.
        engine.allSelectableRecipeTypes.take(OmegaDeck.switches.size).forEachIndexed { index, type ->
            val area = OmegaDeck.switches[index]
            controls.addWidget(ButtonWidget(area.x, area.y, area.width, area.height, IGuiTexture.EMPTY) { click ->
                if (!click.isRemote) engine.setRecipeTypeSelected(type, !engine.isRecipeTypeSelected(type))
            })
        }

        controls.addWidget(hotspot(OmegaDeck.links.first()) { panel.frame()?.openProtocols() })
        ArchivePage.entries.forEachIndexed { index, page ->
            controls.addWidget(hotspot(OmegaDeck.links[index + 1]) { panel.open(page) })
        }
        controls.addWidget(hotspot(OmegaDeck.links.last(), panel::openDiagnostics))
        return controls
    }

    private fun slot(area: OmegaDeck.Area, storage: ItemStackTransfer, key: String): SlotWidget =
        SlotWidget(storage, 0, area.x, area.y, true, true).apply {
            setId("omega_resource")
            setHoverTooltips(text(key), text("$key.detail"))
        }

    private fun hotspot(area: OmegaDeck.Area, action: () -> Unit): Widget =
        ButtonWidget(area.x, area.y, area.width, area.height, IGuiTexture.EMPTY) { click ->
            if (click.isRemote) {
                OmegaSound.NAVIGATE.play()
                action()
            }
        }.setClientSideWidget()

    internal fun surface(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, active: Boolean) {
        if (w < 2 || h < 2) return
        g.fill(x, y, x + w, y + h, if (active) OmegaSkin.ELEVATED else PANEL)
        g.fill(x, y, x + w, y + 1, if (active) GOLD else OmegaSkin.EDGE)
    }

    internal fun fit(g: GuiGraphics, label: Component, x: Int, y: Int, width: Int, color: Int) {
        val font = Minecraft.getInstance().font
        if (font.width(label) <= width) g.drawString(font, label, x, y, color, false)
        else if (width >= font.width("…")) g.drawString(font,
            font.substrByWidth(label, width - font.width("…")).string + "…", x, y, color, false)
    }

    internal fun statusColor(state: String): Int = when (state) {
        "running", "loaded" -> OmegaSkin.ENERGY
        "unformed", "fault", "blocked" -> OmegaSkin.CRITICAL
        "low_power", "low_resources", "waiting" -> OmegaSkin.WARNING
        else -> OmegaSkin.SECONDARY
    }

    private class Console(private val engine: PrimordialOmegaEngineMachine) : Widget(0, 0, WIDTH, HEIGHT) {
        private val core = OmegaCore()
        private val title = engine.definition.item.description
        private val code = Component.literal(PrimordialIdentity.ARCHIVE)
        private val institute = text("deck.institute")
        private val syncing = OmegaMonitor.Reading(net.minecraft.nbt.CompoundTag())
        private val brand = BrandRegistry.IMAGINATION
        private var shown: OmegaMonitor.Reading? = null
        private var metrics = emptyList<Component>()
        private var ports: Component = text("metric.ports_unknown")
        private val types = engine.allSelectableRecipeTypes
        private val protocols = types.map { OmegaProtocol.find(it) }
        private val labels = types.map { text("deck.${it.registryName.path}") }
        private val enable = types.map { text("deck.enable", OmegaProtocol.name(it)) }
        private val disable = types.map { text("deck.disable", OmegaProtocol.name(it)) }
        private val navigation = listOf("protocols", "recipes", "structure", "theory", "diagnostics")
            .map { text("deck.nav.$it") }
        private val hoverMotion by lazy { Array(OmegaDeck.controls.size + 1) { Spring(Spring.HOVER) } }
        private var configured: Component = text("unknown")
        private var enabled: Component = text("unknown")
        private var blocked: Component? = null
        private val changes = LongArray(4) { Long.MIN_VALUE }
        private var openedAt = -1L
        private var hover = -2
        private var spawnX = 0
        private var spawnY = 0
        private var stillAtSpawn = true

        fun frame() = gui?.mainGroup?.widgets?.firstOrNull() as? OmegaFrame
        fun reading() = frame()?.monitor?.current

        fun open(page: ArchivePage) {
            val mc = Minecraft.getInstance()
            mc.setScreen(OmegaArchive(mc.screen, engine.allSelectableRecipeTypes, page, brand, source = frame()?.monitor))
        }

        fun openDiagnostics() {
            val monitor = frame()?.monitor ?: return
            val mc = Minecraft.getInstance()
            mc.setScreen(OmegaDiagnostics(mc.screen, monitor))
        }

        override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
            if (modifiers == GLFW.GLFW_MOD_ALT && keyCode in GLFW.GLFW_KEY_1..GLFW.GLFW_KEY_3) {
                open(ArchivePage.entries[keyCode - GLFW.GLFW_KEY_1])
                return true
            }
            return super.keyPressed(keyCode, scanCode, modifiers)
        }

        private fun display(value: OmegaPrecision): Component {
            val font = Minecraft.getInstance().font
            for (digits in 4 downTo 2) {
                val line = value.compact(digits)
                if (font.width(line) <= 59) return Component.literal(line)
            }
            return Component.literal(value.format(OmegaPrecision.Mode.SCIENTIFIC, 2))
        }

        private fun drawControls(g: GuiGraphics, live: OmegaMonitor.Reading, now: Long, reduced: Boolean,
                                 overCore: Boolean) {
            fun highlight(index: Int, active: Boolean, x: Int, y: Int, w: Int) {
                val spring = hoverMotion[index]
                val target = if (active) 1f else 0f
                if (reduced) spring.snap(target)
                else {
                    if (spring.target() != target) spring.setTarget(target, now)
                    spring.update(now)
                }
                val span = (spring.value().coerceIn(0f, 1f) * w).toInt()
                if (span > 0) g.fill(x, y, x + span, y + 1, GOLD)
            }

            val face = OmegaDeck.core
            val buttonX = positionX + face.x
            val buttonY = positionY + face.bottom - 14
            g.fill(buttonX, buttonY, buttonX + face.width, buttonY + 14, if (overCore) GOLD else OmegaSkin.ELEVATED)
            fit(g, inspect, buttonX + 5, buttonY + 3, face.width - 10, if (overCore) BLACK else GOLD)
            highlight(OmegaDeck.controls.size, overCore, buttonX, buttonY, face.width)

            for ((index, area) in OmegaDeck.switches.withIndex()) {
                if (index >= types.size) break
                val x = positionX + area.x
                val y = positionY + area.y
                val type = types[index]
                val selected = live.enabled(type) == true
                val active = live.running(type)
                val blocked = live.blocked(type)
                g.fill(x, y, x + area.width, y + area.height, if (hover == index || selected) OmegaSkin.ELEVATED else PANEL)
                highlight(index, hover == index, x, y, area.width)
                protocols[index]?.draw(g, x + 2, y + 1, 10, selected, active)
                fit(g, labels[index], x + 14, y + 2, 26, if (selected) WHITE else OmegaSkin.SECONDARY)
                // Switch position = admission. Blue bar = running. Red stop = output blocked.
                // Paid work can still be running after its protocol is turned off.
                g.fill(x + 2, y + 12, x + 12, y + 14, OmegaSkin.EDGE)
                val latch = x + if (selected) 8 else 2
                if (live.admission != null) g.fill(latch, y + 11, latch + 4, y + 15, if (selected) GOLD else OmegaSkin.SECONDARY)
                if (active) g.fill(x + 14, y + 12, x + 39, y + 14, OmegaSkin.ENERGY)
                if (blocked) {
                    g.fill(x + 41, y + 3, x + 43, y + 8, OmegaSkin.CRITICAL)
                    g.fill(x + 41, y + 10, x + 43, y + 12, OmegaSkin.CRITICAL)
                }
            }
            val priority = when {
                live.blocked.isNotEmpty() || live.state in alertStates -> 4
                live.state == "unformed" -> 2
                else -> 0
            }
            for ((index, area) in OmegaDeck.links.withIndex()) {
                val x = positionX + area.x
                val y = positionY + area.y
                val link = OmegaDeck.switches.size + index
                val primary = index == priority
                val hot = hover == link
                if (primary || hot) g.fill(x, y, x + area.width, y + area.height, if (primary) GOLD else OmegaSkin.ELEVATED)
                highlight(link, hot, x, y, area.width)
                val ink = if (primary) BLACK else if (hot) WHITE else GOLD
                fit(g, navigation[index], x + 3, y + 4, area.width - 9, ink)
                g.drawString(Minecraft.getInstance().font, "›", x + area.width - 6, y + 4, ink, false)
            }
        }

        override fun drawInBackground(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTicks: Float) {
            val x = positionX
            val y = positionY
            val now = ShBetterUiApi.motion().nowMs()
            val reduced = UiPreferences.configured().reducedMotion()
            val localX = mouseX - x
            val localY = mouseY - y
            // Minecraft initially centres the pointer on a process. Do not suggest disabling it
            // until the cursor actually moves. Hit testing and the first click are always live.
            if (hover == -2) { spawnX = localX; spawnY = localY }
            if (spawnX != localX || spawnY != localY) stillAtSpawn = false
            val nextHover = if (stillAtSpawn) -1 else OmegaDeck.hovered(localX, localY).let {
                if (it in types.size until OmegaDeck.switches.size) -1 else it
            }
            if (hover >= -1 && nextHover >= 0 && nextHover != hover) OmegaSound.HOVER.play()
            hover = nextHover
            val live = reading() ?: syncing
            if (shown !== live) {
                val next = listOf(Component.literal(live.parallelDisplay),
                    if (live.state == "syncing") text("unknown") else text("metric.running", live.running),
                    display(live.power), if (live.balanceBits > 0) text("deck.bits", live.balanceBits) else display(live.balance))
                if (shown != null) for (i in next.indices) if (next[i] != metrics[i]) changes[i] = now
                metrics = next
                ports = if (live.data.getBoolean("formed")) text("metric.ports",
                    live.data.getInt("itemsIn"), live.data.getInt("itemsOut"), live.data.getInt("fluidsIn"),
                    live.data.getInt("fluidsOut")) else text("metric.ports_unknown")
                configured = if (live.state == "syncing") live.threads else text("deck.configured", live.configured)
                enabled = if (live.admission == null) text("unknown") else text("deck.enabled", live.admission.size, types.size)
                blocked = live.blocked.takeIf { it.isNotEmpty() }?.let { text("deck.blocked", it.size) }
                shown = live
            }
            if (openedAt < 0) openedAt = now
            val reveal = if (reduced) 1.0 else UiLayeredMotion.window((now - openedAt) / 420.0, 0.0, 1.0)
            frame()?.let {
                val left = it.positionX
                val top = it.positionY
                g.fill(left, top, left + it.sizeWidth, top + it.sizeHeight, OmegaSkin.FOUNDATION)
                // The native configurator may float over the inventory; draw its heading underneath.
                it.drawInventoryHeader(g)
                val rail = (it.sizeWidth * reveal).toInt()
                g.fill(left, top, left + rail, top + 1, OmegaSkin.EDGE)
                g.fill(left + it.sizeWidth - rail, top + it.sizeHeight - 1, left + it.sizeWidth,
                    top + it.sizeHeight, OmegaSkin.EDGE)
            }
            BrandClient.draw(g, brand, x + 5f, y + 1f, 21f)
            fit(g, title, x + 30, y + 2, 121, GOLD)
            fit(g, institute, x + 30, y + 14, 119, OmegaSkin.SECONDARY)
            val stale = frame()?.monitor?.stale == true
            fit(g, if (stale) staleLabel else live.status, x + 152, y + 2, 82,
                if (stale) OmegaSkin.WARNING else statusColor(live.state))
            fit(g, blocked ?: code, x + 152, y + 14, 82, if (blocked == null) GOLD else OmegaSkin.CRITICAL)
            g.fill(x + 4, y + 24, x + WIDTH - 4, y + 25, OmegaSkin.EDGE)

            val face = OmegaDeck.core
            g.fill(x + face.x, y + face.y, x + face.right, y + face.bottom, PANEL)
            core.draw(g, x + face.x, y + face.y, face.width, face.height - 14, now, reduced || stale, live)
            for ((i, area) in OmegaDeck.readings.withIndex()) {
                val mx = x + area.x
                val my = y + area.y
                fit(g, if (i == 3 && live.balanceBits > 0) balanceSize else metricLabels[i], mx + 1, my, area.width - 2, OmegaSkin.SECONDARY)
                val flash = !reduced && changes[i] != Long.MIN_VALUE && now - changes[i] < 220
                fit(g, metrics[i], mx + 1, my + 10, area.width - 2, if (flash) OmegaSkin.ENERGY else WHITE)
            }
            val details = OmegaDeck.details
            val hint = when {
                hover in types.indices && stale -> staleLabel
                hover in types.indices -> when (live.enabled(types[hover])) {
                    true -> disable[hover]
                    false -> enable[hover]
                    null -> enabled
                }
                hover >= OmegaDeck.switches.size -> routeHints[hover - OmegaDeck.switches.size]
                else -> enabled
            }
            fit(g, hint, x + details.x + 1, y + details.y, details.width - 1, if (hover >= 0) GOLD else WHITE)
            fit(g, ports, x + details.x + 1, y + details.y + 11, details.width - 1, OmegaSkin.SECONDARY)
            fit(g, configured, x + details.x + 1, y + details.y + 22, details.width - 1, WHITE)
            for ((index, label) in OmegaDeck.socketLabels.withIndex()) {
                fit(g, portNames[index], x + label.x, y + label.y, label.width, GOLD)
            }
            drawControls(g, live, now, reduced, face.contains(localX, localY))
        }

        private companion object {
            val metricLabels = listOf("parallel", "jobs", "power", "balance").map { text("metric.$it") }
            val portNames = listOf(text("metric.thread_slot"), text("metric.matter_slot"))
            val inspect = text("deck.inspect")
            val staleLabel = text("deck.stale")
            val balanceSize = text("deck.balance_size")
            val routeHints = listOf("page.protocols", "page.recipes", "page.structure", "page.theory", "page.diagnostics").map { text(it) }
            val alertStates = setOf("fault", "blocked", "low_power", "low_resources", "waiting")
        }
    }
}

internal enum class ArchivePage(val key: String, val mark: EngineeringMarks) {
    RECIPES("recipes", EngineeringMarks.OMEGA_ARCHIVE),
    STRUCTURE("structure", EngineeringMarks.OMEGA_BLUEPRINT),
    THEORY("theory", EngineeringMarks.OMEGA_THEORY)
}
