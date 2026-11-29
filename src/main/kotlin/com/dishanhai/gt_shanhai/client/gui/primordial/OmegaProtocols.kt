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
}

/** Protocol cards keep the existing collection mutators as the server-side source of truth. */
class OmegaProtocols(private val engine: PrimordialOmegaEngineMachine) : IFancyUIProvider {
    override fun getTitle(): Component = text("page.protocols")

    override fun getTabIcon(): IGuiTexture = object : IGuiTexture {
        override fun draw(g: GuiGraphics, mx: Int, my: Int, x: Float, y: Float, w: Int, h: Int) {
            EngineeringMarks.OMEGA_ASSEMBLY.draw(g, x, y, minOf(w, h).toFloat(), 1f, 1f)
        }
    }

    override fun createMainPage(widget: FancyMachineUIWidget): Widget {
        val types = engine.allSelectableRecipeTypes
        val page = WidgetGroup(0, 0, OmegaConsole.WIDTH, OmegaConsole.HEIGHT)
        page.addWidget(object : Widget(0, 0, OmegaConsole.WIDTH, OmegaConsole.HEIGHT) {
            override fun drawInBackground(g: GuiGraphics, mx: Int, my: Int, ticks: Float) {
                val x = positionX
                val y = positionY
                EngineeringMarks.OMEGA.draw(g, x + 4f, y + 1f, 18f, 1f, 1f)
                OmegaConsole.fit(g, title, x + 26, y + 5, 160, OmegaConsole.GOLD)
                OmegaConsole.fit(g, text("protocol_count", types.count(engine::isRecipeTypeSelected), types.size),
                    x + 130, y + 24, 104, OmegaConsole.WHITE)
            }
        }.setClientSideWidget())
        page.addWidget(action(186, 2, 47, 14, text("terminal")) {
            if (it.isRemote) (widget as OmegaFrame).openHome()
        }.setClientSideWidget())
        page.addWidget(action(4, 40, 56, 14, text("select_all")) { if (!it.isRemote) engine.selectAllRecipeTypes() })
        page.addWidget(action(63, 40, 68, 14, text("select_first")) { if (!it.isRemote) engine.selectFirstRecipeType() })
        page.addWidget(action(134, 40, 48, 14, text("select_none")) { if (!it.isRemote) engine.selectNoRecipeTypes() })

        val cards = types.mapIndexed { i, type -> Card(type).also { place(it, i); page.addWidget(it) } }
        val search = object : TextFieldWidget(6, 20, 119, 16, null, { query ->
            var index = 0
            for (card in cards) {
                val match = card.matches(query.trim())
                card.setVisible(match).setActive(match)
                if (match) place(card, index++)
            }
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
        page.addWidget(search.setBordered(false).setTextColor(OmegaConsole.WHITE).setBackground(OmegaSkin.panel)
            .setClientSideWidget().setHoverTooltips(text("protocol_search")))
        return page
    }

    private fun place(card: Widget, index: Int) = card.setSelfPosition(4 + (index % 2) * 116, 57 + (index / 2) * 27)

    private inner class Card(private val type: GTRecipeType) : WidgetGroup(0, 0, 113, 25) {
        private val protocol = OmegaProtocol.find(type)
        private val name = OmegaProtocol.name(type)
        private val description = protocol?.description ?: Component.literal(type.registryName.toString())
        private val serial = Component.literal(protocol?.number.orEmpty())
        private val toggle = ButtonWidget(0, 0, 81, 25, IGuiTexture.EMPTY) { click ->
            if (!click.isRemote) engine.setRecipeTypeSelected(type, !engine.isRecipeTypeSelected(type))
        }.setHoverTooltips(name, serial, text("mode_action"), description)
        private val only = action(83, 2, 28, 13, text("select_only")) { if (!it.isRemote) engine.selectOnlyRecipeType(type) }

        init { addWidget(toggle); addWidget(only) }

        fun matches(query: String) = query.isEmpty() || name.string.contains(query, true)
            || type.registryName.toString().contains(query, true) || serial.string.contains(query, true)
            || description.string.contains(query, true)

        override fun drawInBackground(g: GuiGraphics, mx: Int, my: Int, ticks: Float) {
            val x = positionX
            val y = positionY
            val selected = engine.isRecipeTypeSelected(type)
            OmegaConsole.surface(g, x, y, sizeWidth, sizeHeight, selected || toggle.isMouseOverElement(mx.toDouble(), my.toDouble()))
            protocol?.mark?.draw(g, x + 3f, y + 3f, 18f, 1f, if (selected) 1f else .64f)
            OmegaConsole.fit(g, name, x + 23, y + 3, 56, OmegaConsole.WHITE)
            OmegaConsole.fit(g, serial, x + 23, y + 14, 45, OmegaConsole.GOLD)
            g.fill(x + 72, y + 15, x + 77, y + 20, if (selected) 0xff8bd7ff.toInt() else OmegaSkin.EDGE)
            super.drawInBackground(g, mx, my, ticks)
        }
    }

    private fun action(x: Int, y: Int, w: Int, h: Int, label: Component, clicked: (ClickData) -> Unit): Widget {
        val lettering = OmegaSkin.label(label)
        return ButtonWidget(x, y, w, h, IGuiTexture.EMPTY, clicked)
            .setButtonTexture(OmegaSkin.panel, lettering).setHoverTexture(OmegaSkin.highlight, lettering).setHoverTooltips(label)
    }
}
