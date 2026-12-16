package com.dishanhai.gt_shanhai.client.gui.primordial

import com.dishanhai.gt_shanhai.client.gui.starlifter.EngineeringMarks
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity.text
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineMachine
import com.gregtechceu.gtceu.api.gui.fancy.FancyMachineUIWidget
import com.gregtechceu.gtceu.api.gui.fancy.IFancyUIProvider
import com.gregtechceu.gtceu.api.recipe.GTRecipeType
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture
import com.lowdragmc.lowdraglib.gui.util.ClickData
import com.lowdragmc.lowdraglib.gui.widget.ButtonWidget
import com.lowdragmc.lowdraglib.gui.widget.TextFieldWidget
import com.lowdragmc.lowdraglib.gui.widget.Widget
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component

internal enum class OmegaProtocol(val path: String, val number: String, val mark: EngineeringMarks) {
    HEAT("electric_furnace", "Ω-01", EngineeringMarks.OMEGA_HEAT),
    ASSEMBLY("assembler", "Ω-02", EngineeringMarks.OMEGA_ASSEMBLY),
    ALLOY("alloy_smelter", "Ω-03", EngineeringMarks.OMEGA_ALLOY),
    FORGE("forge_hammer", "Ω-04", EngineeringMarks.OMEGA_HAMMER),
    MILL("macerator", "Ω-05", EngineeringMarks.OMEGA_MACERATION);

    companion object {
        private val byPath = entries.associateBy { it.path }
        fun find(type: GTRecipeType) = byPath[type.registryName.path]
        fun name(type: GTRecipeType): Component = text("craft.${type.registryName.path}")
    }

    val description: Component get() = text("craft.$path.detail")

    fun draw(g: GuiGraphics, x: Int, y: Int, size: Int, enabled: Boolean, active: Boolean) {
        mark.draw(g, x.toFloat(), y.toFloat(), size.toFloat(), 1f, if (enabled || active) 1f else .62f)
        if (!active || UiPreferences.configured().reducedMotion()) return
        val phase = (ShBetterUiApi.motion().nowMs() % 1250) / 1250f
        val left = x + size / 4
        val center = x + size / 2
        val top = y + size / 4
        val travel = size / 2
        val dx = (phase * travel).toInt()
        val dy = ((1 - kotlin.math.abs(2 * phase - 1)) * travel).toInt()
        val ink = OmegaSkin.ENERGY
        when (this) {
            HEAT -> g.fill(left, top + travel - dy, left + travel, top + travel - dy + 1, ink)
            ASSEMBLY -> g.fill(left + dx, top + dy / 2, left + dx + 2, top + dy / 2 + 2, ink)
            ALLOY -> {
                g.fill(left + dx / 2, top + dx, left + dx / 2 + 1, top + dx + 2, ink)
                g.fill(left + travel - dx / 2, top + dx, left + travel - dx / 2 + 1, top + dx + 2, ink)
            }
            FORGE -> g.fill(center - 2, top + dy, center + 2, top + dy + 2, ink)
            MILL -> for (i in -1..1) g.fill(center + i * dx / 3, top + dx, center + i * dx / 3 + 1, top + dx + 1, ink)
        }
    }
}

/** Protocol cards keep the existing collection mutators as the server-side source of truth. */
class OmegaProtocols(private val engine: PrimordialOmegaEngineMachine) : IFancyUIProvider {
    private enum class Filter { ALL, ENABLED, DISABLED, RUNNING, BLOCKED }
    private var query = ""
    private var filter = Filter.ALL
    private val permission = listOf(text("deck.off"), text("deck.on"))
    private val pending = text("unknown")
    private val progress = OmegaDeck.Work.entries.map { text("deck.work.${it.name}") }
    private val stale = text("deck.stale")

    override fun getTitle(): Component = text("page.protocols")

    override fun getTabIcon(): IGuiTexture = object : IGuiTexture {
        override fun draw(g: GuiGraphics, mx: Int, my: Int, x: Float, y: Float, w: Int, h: Int) {
            EngineeringMarks.OMEGA_ASSEMBLY.draw(g, x, y, minOf(w, h).toFloat(), 1f, 1f)
        }
    }

    override fun createMainPage(widget: FancyMachineUIWidget): Widget {
        val types = engine.allSelectableRecipeTypes
        val frame = widget as OmegaFrame
        var undo: Pair<Set<String>, Set<String>>? = null
        var anchor = -1
        fun selection() = engine.selectedRecipeTypes.map { it.registryName.toString() }.toSet()
        fun change(action: () -> Unit) {
            val before = selection()
            action()
            val after = selection()
            if (before != after) undo = before to after
        }
        val cards = types.mapIndexed { index, type ->
            Card(type, frame, ::change) { click ->
                change {
                    if (click.button == 1) {
                        engine.selectOnlyRecipeType(type)
                    } else if (click.isShiftClick && anchor >= 0) {
                        val before = selection()
                        val range = (minOf(anchor, index)..maxOf(anchor, index)).map { types[it].registryName.toString() }
                        val next = if (engine.isRecipeTypeSelected(type)) before - range.toSet() else before + range
                        engine.restoreProtocolSelection(next, before)
                    } else {
                        engine.setRecipeTypeSelected(type, !engine.isRecipeTypeSelected(type))
                    }
                    anchor = index
                }
            }
        }
        var matches = 0
        var lastSelection: Set<String>? = null
        var lastActive: Set<String>? = null
        var lastBlocked: Set<String>? = null
        fun refresh() {
            var index = 0
            for (card in cards) {
                val match = card.matches(query, filter)
                card.setVisible(match).setActive(match)
                if (match) place(card, index++)
            }
            matches = index
        }
        val page = WidgetGroup(0, 0, OmegaConsole.WIDTH, OmegaConsole.HEIGHT)
        page.addWidget(object : Widget(0, 0, OmegaConsole.WIDTH, OmegaConsole.HEIGHT) {
            override fun updateScreen() {
                val selected = frame.monitor?.current?.admission
                val running = frame.monitor?.current?.active
                val blocked = frame.monitor?.current?.blocked
                if (lastSelection != selected || lastActive != running || lastBlocked != blocked) {
                    lastSelection = selected
                    lastActive = running
                    lastBlocked = blocked
                    refresh()
                }
            }

            override fun drawInBackground(g: GuiGraphics, mx: Int, my: Int, ticks: Float) {
                val x = positionX
                val y = positionY
                EngineeringMarks.OMEGA.draw(g, x + 4f, y + 1f, 18f, 1f, 1f)
                OmegaConsole.fit(g, title, x + 26, y + 5, 92, OmegaConsole.GOLD)
                if (frame.monitor?.stale == true) OmegaConsole.fit(g, stale, x + 120, y + 5, 64, OmegaSkin.WARNING)
                OmegaConsole.fit(g, text("protocol_results", matches, types.size), x + 179, y + 24, 55, OmegaSkin.SECONDARY)
                if (matches == 0) OmegaConsole.fit(g, text("protocol_empty"), x + 5, y + 64, 228, OmegaConsole.WHITE)
            }
        }.setClientSideWidget())
        page.addWidget(action(186, 2, 47, 14, text("terminal")) {
            if (it.isRemote) (widget as OmegaFrame).openHome()
        }.setClientSideWidget())
        page.addWidget(action(4, 40, 56, 14, text("select_all")) { if (!it.isRemote) change(engine::selectAllRecipeTypes) }
            .setHoverTooltips(text("select_all"), text("protocol_scope")))
        page.addWidget(action(63, 40, 68, 14, text("select_first")) { if (!it.isRemote) change(engine::selectFirstRecipeType) }
            .setHoverTooltips(text("select_first"), text("protocol_scope")))
        page.addWidget(action(134, 40, 48, 14, text("select_none")) { if (!it.isRemote) change(engine::selectNoRecipeTypes) }
            .setHoverTooltips(text("select_none"), text("protocol_scope")))
        page.addWidget(action(185, 40, 49, 14, text("protocol_undo")) {
            if (!it.isRemote) {
                undo?.let { (before, after) -> engine.restoreProtocolSelection(before, after) }
                undo = null
            }
        }.setHoverTooltips(text("protocol_undo"), text("protocol_undo.detail")))

        cards.forEachIndexed { index, card -> place(card, index); page.addWidget(card) }
        val search = object : TextFieldWidget(6, 20, 105, 16, null, { input ->
            query = input.trim()
            refresh()
        }) {
            override fun initWidget() {
                super.initWidget()
                textField?.setSuggestion(text("search_short").string)
            }

            override fun onTextChanged(newTextString: String) {
                super.onTextChanged(newTextString)
                textField?.setSuggestion(if (newTextString.isEmpty()) text("search_short").string else null)
            }
        }
        search.setCurrentString(query)
        page.addWidget(search.setBordered(false).setTextColor(OmegaConsole.WHITE).setBackground(OmegaSkin.panel)
            .setClientSideWidget().setHoverTooltips(text("protocol_search")))
        page.addWidget(action(112, 21, 14, 14, Component.literal("×")) {
            query = ""
            search.setCurrentString("")
            refresh()
        }.setClientSideWidget().setHoverTooltips(text("protocol_clear")))
        page.addWidget(object : ButtonWidget(129, 21, 47, 14, IGuiTexture.EMPTY, {
            filter = Filter.entries[(filter.ordinal + 1) % Filter.entries.size]
            refresh()
        }) {
            override fun drawInBackground(g: GuiGraphics, mx: Int, my: Int, ticks: Float) {
                OmegaConsole.surface(g, positionX, positionY, sizeWidth, sizeHeight, isMouseOverElement(mx.toDouble(), my.toDouble()))
                OmegaConsole.fit(g, text("filter.${filter.name}"), positionX + 3, positionY + 3, 42, OmegaConsole.GOLD)
            }
        }.setClientSideWidget().setHoverTooltips(text("protocol_filter")))
        if (widget.isRemote) refresh()
        return page
    }

    private fun place(card: Widget, index: Int) = card.setSelfPosition(4 + (index % 2) * 116, 57 + (index / 2) * 27)

    private inner class Card(private val type: GTRecipeType, private val frame: OmegaFrame,
                             change: (() -> Unit) -> Unit, toggleAction: (ClickData) -> Unit) : WidgetGroup(0, 0, 113, 25) {
        private val protocol = OmegaProtocol.find(type)
        private val name = OmegaProtocol.name(type)
        private val shortName = text("deck.card.${type.registryName.path}")
        private val description = protocol?.description ?: Component.literal(type.registryName.toString())
        private val serial = Component.literal(protocol?.number.orEmpty())
        private val toggle = ButtonWidget(0, 0, 81, 25, IGuiTexture.EMPTY) { click ->
            if (!click.isRemote) toggleAction(click)
        }.setHoverTooltips(name, serial, text("mode_action"), description, text("protocol_card_keys"))
        private val only = action(82, 0, 31, 12, text("select_only")) { if (!it.isRemote) change { engine.selectOnlyRecipeType(type) } }
        private val detail = action(82, 13, 31, 12, text("deck.view")) {
            val client = Minecraft.getInstance()
            client.setScreen(OmegaArchive(client.screen, engine.allSelectableRecipeTypes, ArchivePage.RECIPES,
                initialType = type, source = frame.monitor))
        }.setClientSideWidget().setHoverTooltips(name, text("protocol_detail"), description, Component.literal(type.registryName.toString()))

        init { addWidget(toggle); addWidget(only); addWidget(detail) }

        fun matches(query: String, filter: Filter): Boolean {
            val passes = when (filter) {
                Filter.ALL -> true
                Filter.ENABLED -> frame.monitor?.current?.enabled(type) == true
                Filter.DISABLED -> frame.monitor?.current?.enabled(type) == false
                Filter.RUNNING -> frame.monitor?.current?.running(type) == true
                Filter.BLOCKED -> frame.monitor?.current?.blocked(type) == true
            }
            return passes && (query.isEmpty() || name.string.contains(query, true)
                || type.registryName.toString().replace('_', ' ').contains(query.replace('_', ' '), true)
                || serial.string.contains(query, true) || description.string.contains(query, true))
        }

        override fun drawInBackground(g: GuiGraphics, mx: Int, my: Int, ticks: Float) {
            val x = positionX
            val y = positionY
            val live = frame.monitor?.current
            val selected = live?.enabled(type) == true
            val running = live?.running(type) == true
            val blocked = live?.blocked(type) == true
            OmegaConsole.surface(g, x, y, sizeWidth, sizeHeight, toggle.isMouseOverElement(mx.toDouble(), my.toDouble()))
            protocol?.draw(g, x + 3, y + 3, 18, selected, running)
            val work = OmegaDeck.work(running, blocked)
            val caption = if (Minecraft.getInstance().font.width(name) > 56) shortName else name
            OmegaConsole.fit(g, caption, x + 23, y + 3, 56, OmegaConsole.WHITE)
            OmegaConsole.fit(g, if (live?.admission == null) pending else permission[if (selected) 1 else 0], x + 23, y + 14, 19,
                if (selected) OmegaConsole.GOLD else OmegaSkin.SECONDARY)
            val status = if (work == OmegaDeck.Work.NONE) serial else progress[work.ordinal]
            OmegaConsole.fit(g, status, x + 44, y + 14, 36,
                if (blocked) OmegaSkin.CRITICAL else if (running) OmegaSkin.ENERGY else OmegaSkin.SECONDARY)
            super.drawInBackground(g, mx, my, ticks)
        }
    }

    private fun action(x: Int, y: Int, w: Int, h: Int, label: Component, clicked: (ClickData) -> Unit): Widget {
        val lettering = OmegaSkin.label(label)
        return ButtonWidget(x, y, w, h, IGuiTexture.EMPTY, clicked)
            .setButtonTexture(OmegaSkin.panel, lettering).setHoverTexture(OmegaSkin.highlight, lettering).setHoverTooltips(label)
    }
}
