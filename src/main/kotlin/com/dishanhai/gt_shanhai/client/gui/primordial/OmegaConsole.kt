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
        controls.addWidget(hotspot(4, 1, 150, 22, text("knowledge_entry"), PrimordialIdentity.affiliation()) {
            openGuide("overview")
        })
        controls.addWidget(hotspot(4, 27, 92, 73, text("page.diagnostics"), text("diagnostics.core"), action = panel::openDiagnostics))
        controls.addWidget(slot(195, 80, thread, "thread_slot"))
        controls.addWidget(slot(216, 80, matter, "matter_slot"))

        engine.allSelectableRecipeTypes.forEachIndexed { index, type ->
            val protocol = OmegaProtocol.find(type)
            val name = OmegaProtocol.name(type)
            controls.addWidget(object : ButtonWidget(4 + 46 * index, 103, 44, 15, IGuiTexture.EMPTY, { click ->
                if (!click.isRemote) engine.setRecipeTypeSelected(type, !engine.isRecipeTypeSelected(type))
            }) {
                override fun drawInBackground(g: GuiGraphics, mx: Int, my: Int, ticks: Float) {
                    val selected = engine.isRecipeTypeSelected(type)
                    val active = panel.reading()?.running(type) == true
                    val blocked = panel.reading()?.blocked(type) == true
                    val hovered = isMouseOverElement(mx.toDouble(), my.toDouble())
                    surface(g, positionX, positionY, sizeWidth, sizeHeight, hovered)
                    protocol?.draw(g, positionX + 2, positionY + 1, 12, selected, active)
                    fit(g, name, positionX + 15, positionY + 3, 27, if (selected) WHITE else OmegaSkin.SECONDARY)
                    g.fill(positionX + 15, positionY + 12, positionX + 40, positionY + 13,
                        if (blocked) OmegaSkin.CRITICAL else if (active) OmegaSkin.ENERGY else if (selected) GOLD else OmegaSkin.EDGE)
                }
            }.setHoverTooltips(name, text("mode_action")))
        }

        controls.addWidget(localButton(4, 122, 44, "nav_protocols") { panel.frame()?.openProtocols() })
        ArchivePage.entries.forEachIndexed { index, page ->
            controls.addWidget(localButton(50 + index * 46, 122, 44, "page.${page.key}") { panel.open(page) })
        }
        controls.addWidget(localButton(188, 122, 46, "page.diagnostics", panel::openDiagnostics))
        return controls
    }

    private fun slot(x: Int, y: Int, storage: ItemStackTransfer, key: String): SlotWidget =
        SlotWidget(storage, 0, x, y, true, true).apply {
            setId("omega_resource")
            setHoverTooltips(text(key), text("$key.detail"))
        }

    private fun hotspot(x: Int, y: Int, w: Int, h: Int, vararg tips: Component, action: () -> Unit): Widget =
        ButtonWidget(x, y, w, h, IGuiTexture.EMPTY) { click ->
            if (click.isRemote) {
                OmegaSound.NAVIGATE.play()
                action()
            }
        }
            .setClientSideWidget().setHoverTooltips(*tips)

    private fun localButton(x: Int, y: Int, width: Int, key: String, action: () -> Unit): Widget {
        val title = text(key)
        val lettering = OmegaSkin.label(title)
        return ButtonWidget(x, y, width, 15, IGuiTexture.EMPTY) { click ->
            if (click.isRemote) {
                OmegaSound.NAVIGATE.play()
                action()
            }
        }
            .setButtonTexture(OmegaSkin.panel, lettering).setHoverTexture(OmegaSkin.highlight, lettering)
            .setClientSideWidget().setHoverTooltips(title)
    }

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
        private val institute = text("institute")
        private val syncing = OmegaMonitor.Reading(net.minecraft.nbt.CompoundTag())
        private val brand = BrandRegistry.IMAGINATION
        private var shown: OmegaMonitor.Reading? = null
        private var metrics = emptyList<Component>()
        private var ports: Component = text("metric.ports_unknown")
        private val changes = LongArray(4) { Long.MIN_VALUE }
        private var openedAt = -1L
        private var hover = -2

        fun frame() = gui?.mainGroup?.widgets?.firstOrNull() as? OmegaFrame
        fun reading() = frame()?.monitor?.current

        fun open(page: ArchivePage) {
            val mc = Minecraft.getInstance()
            mc.setScreen(OmegaArchive(mc.screen, engine.allSelectableRecipeTypes, page, brand))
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

        override fun drawInBackground(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTicks: Float) {
            val x = positionX
            val y = positionY
            val now = ShBetterUiApi.motion().nowMs()
            val reduced = UiPreferences.configured().reducedMotion()
            val localX = mouseX - x
            val localY = mouseY - y
            val nextHover = if (localX in 4..233 && localY in 103..137) {
                (localX - 4) / 46 + if (localY >= 122) 5 else 0
            } else -1
            if (hover >= -1 && nextHover >= 0 && nextHover != hover) OmegaSound.HOVER.play()
            hover = nextHover
            val live = reading() ?: syncing
            if (shown !== live) {
                val next = listOf(Component.literal(live.parallelDisplay),
                    if (live.state == "syncing") text("unknown") else text("metric.running", live.running),
                    display(live.power), if (live.balanceBits > 0) live.balanceLabel() else display(live.balance))
                if (shown != null) for (i in next.indices) if (next[i] != metrics[i]) changes[i] = now
                metrics = next
                ports = if (live.data.getBoolean("formed")) text("metric.ports",
                    live.data.getInt("itemsIn"), live.data.getInt("itemsOut"), live.data.getInt("fluidsIn"),
                    live.data.getInt("fluidsOut")) else text("metric.ports_unknown")
                shown = live
            }
            if (openedAt < 0) openedAt = now
            val reveal = if (reduced) 1.0 else UiLayeredMotion.window((now - openedAt) / 420.0, 0.0, 1.0)
            frame()?.let {
                val left = it.positionX
                val top = it.positionY
                g.fill(left, top, left + it.sizeWidth, top + it.sizeHeight, OmegaSkin.FOUNDATION)
                val rail = (it.sizeWidth * reveal).toInt()
                g.fill(left, top, left + rail, top + 1, OmegaSkin.EDGE)
                g.fill(left + it.sizeWidth - rail, top + it.sizeHeight - 1, left + it.sizeWidth,
                    top + it.sizeHeight, OmegaSkin.EDGE)
            }
            BrandClient.draw(g, brand, x + 5f, y + 1f, 21f)
            fit(g, title, x + 30, y + 2, 121, GOLD)
            fit(g, institute, x + 30, y + 14, 121, OmegaSkin.SECONDARY)
            fit(g, live.status, x + 156, y + 2, 78, statusColor(live.state))
            fit(g, code, x + 156, y + 14, 78, GOLD)
            g.fill(x + 4, y + 24, x + WIDTH - 4, y + 25, OmegaSkin.EDGE)

            g.fill(x + 4, y + 27, x + 96, y + 101, PANEL)
            core.draw(g, x + 4, y + 28, 92, 72, now, reduced, live)
            for (i in metrics.indices) {
                val mx = x + 100 + i % 2 * 68
                val my = y + 28 + i / 2 * 24
                surface(g, mx, my, 65, 22, false)
                fit(g, metricLabels[i], mx + 3, my + 2, 59, OmegaSkin.SECONDARY)
                val flash = !reduced && changes[i] != Long.MIN_VALUE && now - changes[i] < 220
                fit(g, metrics[i], mx + 3, my + 12, 59, if (flash) OmegaSkin.ENERGY else WHITE)
            }

            fit(g, ports, x + 101, y + 79, 91, OmegaSkin.SECONDARY)
            fit(g, live.threads, x + 101, y + 91, 91, WHITE)
            fit(g, portThread, x + 195, y + 73, 19, GOLD)
            fit(g, portMatter, x + 217, y + 73, 19, GOLD)
        }

        private companion object {
            val metricLabels = listOf("parallel", "jobs", "power", "balance").map { text("metric.$it") }
            val portThread = text("metric.thread_slot")
            val portMatter = text("metric.matter_slot")
        }
    }
}

internal enum class ArchivePage(val key: String, val mark: EngineeringMarks) {
    RECIPES("recipes", EngineeringMarks.OMEGA_ARCHIVE),
    STRUCTURE("structure", EngineeringMarks.OMEGA_BLUEPRINT),
    THEORY("theory", EngineeringMarks.OMEGA_THEORY)
}
