package com.dishanhai.gt_shanhai.client.gui.primordial

import com.dishanhai.gt_shanhai.client.gui.recipe.EngineeringRecipePass
import com.dishanhai.gt_shanhai.client.gui.recipe.RecipeSceneMotion
import com.dishanhai.gt_shanhai.client.gui.starlifter.EngineeringMarks
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity.text
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineMachine
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.gregtechceu.gtceu.api.gui.fancy.FancyMachineUIWidget
import com.gregtechceu.gtceu.api.gui.fancy.IFancyUIProvider
import com.gregtechceu.gtceu.api.gui.GuiTextures
import com.lowdragmc.lowdraglib.gui.texture.GuiTextureGroup
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture
import com.lowdragmc.lowdraglib.gui.texture.ResourceTexture
import com.lowdragmc.lowdraglib.gui.modular.ModularUIGuiContainer
import com.lowdragmc.lowdraglib.gui.widget.DraggableScrollableWidgetGroup
import com.lowdragmc.lowdraglib.gui.widget.ImageWidget
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget
import com.lowdragmc.lowdraglib.gui.widget.TankWidget
import com.lowdragmc.lowdraglib.gui.widget.Widget
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup
import com.lowdragmc.lowdraglib.gui.widget.PhantomSlotWidget
import com.lowdragmc.lowdraglib.jei.IngredientIO
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.world.item.ItemStack
import java.util.function.Supplier

/** Keeps the native LDLib menu, widget IDs and slot handlers. */
class OmegaFrame(machine: IFancyUIProvider) : FancyMachineUIWidget(machine, WIDTH, HEIGHT) {
    companion object {
        const val WIDTH = 246
        const val HEIGHT = 232

        @JvmStatic fun panelTexture(): IGuiTexture = OmegaSkin.panel

        @JvmStatic fun themeWidgets(widget: Widget) = OmegaSkin.themeWidgets(widget, true)

        @JvmStatic fun structureControl(label: Supplier<String>): IGuiTexture = OmegaSkin.structureControl(label)

        @JvmStatic fun owns(screen: Screen?): Boolean = screen is OmegaArchive || screen is OmegaDiagnostics ||
            screen is ModularUIGuiContainer && screen.modularUI.mainGroup.widgets.firstOrNull() is OmegaFrame

        @JvmStatic fun ownsWidget(widget: Widget): Boolean = widget.gui?.mainGroup?.widgets?.firstOrNull() is OmegaFrame
    }

    private val background by lazy { RecipeSceneMotion() }
    private val inventoryLabel by lazy { text("inventory") }
    internal val monitor = (machine as? PrimordialOmegaEngineMachine)
        ?.takeIf { PrimordialIdentity.ENGINE == it.definition.id }?.let(::OmegaMonitor)

    init {
        setBackground(IGuiTexture.EMPTY)
        sideTabsWidget.setTabTexture(OmegaSkin.panel)
        sideTabsWidget.setTabHoverTexture(OmegaSkin.highlight)
        sideTabsWidget.setTabPressedTexture(OmegaSkin.selected)
        configuratorPanel.setTexture(OmegaSkin.panel)
        monitor?.let(::addWidget)
    }

    internal fun openProtocols() {
        val index = sideTabsWidget.subTabs.indexOfFirst { it is OmegaProtocols }
        if (index >= 0) selectTab(index + 1)
    }

    internal fun openHome() = selectTab(0)

    private fun selectTab(index: Int) {
        // The native tab sends the navigation action as well as opening the client page.
        val center = OmegaDeck.TAB_PITCH / 2.0
        sideTabsWidget.mouseClicked(sideTabsWidget.positionX + center,
            sideTabsWidget.positionY + OmegaDeck.TAB_INSET + center + OmegaDeck.TAB_PITCH * index, 0)
    }

    override fun setupFancyUI(fancyUI: IFancyUIProvider, showInventory: Boolean) {
        super.setupFancyUI(fancyUI, showInventory)
        val embeddedHeader = fancyUI is OmegaProtocols || pageContainer.widgets.firstOrNull()?.id == OmegaConsole.ID
        titleBar.setVisible(!embeddedHeader).setActive(!embeddedHeader)
        if (isRemote) {
            playerInventory?.let(OmegaSkin::themeWidgets)
            OmegaSkin.themeWidgets(pageContainer)
            OmegaSkin.themeWidgets(configuratorPanel)
            if (!embeddedHeader) OmegaSkin.skinTitle(titleBar, fancyUI.title)
        }
    }

    override fun drawInBackground(g: GuiGraphics, mx: Int, my: Int, partialTicks: Float) {
        val x = positionX
        val y = positionY
        val page = pageContainer.widgets.firstOrNull()
        val modulePage = page is OmegaModulePage || page is OmegaMountPage
        if (modulePage) {
            // GTCEu centers the body, not its 16 GU title or the other mods' bottom-left controls.
            val titleY = maxOf(-16, -y)
            if (titleBar.selfPositionY != titleY) titleBar.setSelfPositionY(titleY)
        }
        if (modulePage || monitor != null) {
            val bottom = if (configuratorPanel.positionX < 72)
                minOf(sizeHeight - 4, Minecraft.getInstance().window.guiScaledHeight - y - 28)
            else sizeHeight - 4
            val cy = bottom - configuratorPanel.sizeHeight
            if (configuratorPanel.selfPositionY != cy) configuratorPanel.setSelfPositionY(cy)
            if (monitor != null) {
                // Six native controls fit above JEI at 320×240 if the two tabs move up 4 GU.
                val ty = OmegaDeck.tabsY(cy, sideTabsWidget.subTabs.size + 1)
                if (sideTabsWidget.selfPositionY != ty) sideTabsWidget.setSelfPositionY(ty)
            }
        }
        if (page?.id != OmegaConsole.ID) {
            val now = ShBetterUiApi.motion().nowMs()
            background.sample(now, OmegaConsole.SCENE, currentPage, UiPreferences.configured().reducedMotion(), 0f, 0f, 0f)
            EngineeringRecipePass.drawPrimordial(g, x, y, sizeWidth, sizeHeight, background, -.8f, .4f)
            g.renderOutline(x, y, sizeWidth, sizeHeight, OmegaSkin.EDGE)
        }
        super.drawInBackground(g, mx, my, partialTicks)
        if (page?.id != OmegaConsole.ID) drawInventoryHeader(g)
    }

    internal fun drawInventoryHeader(g: GuiGraphics) {
        val x = positionX
        val inventory = playerInventory
        if (inventory != null && inventory.isVisible) {
            val iy = inventory.positionY
            g.fill(x + 5, iy, x + sizeWidth - 5, iy + 1, OmegaSkin.EDGE)
            val space = inventory.positionX - x - 9
            if (Minecraft.getInstance().font.width(inventoryLabel) <= space) {
                OmegaConsole.fit(g, inventoryLabel, x + 7, iy + 7, space, OmegaConsole.GOLD)
            }
        }
    }
}

internal object OmegaSkin {
    const val EDGE = 0xff705a3b.toInt()
    const val FOUNDATION = 0xff181510.toInt()
    const val PANEL = 0xff221d16.toInt()
    const val ELEVATED = 0xff2d251b.toInt()
    const val SECONDARY = 0xffa49c8d.toInt()
    const val ENERGY = 0xff8edbfa.toInt()
    const val WARNING = 0xffdbac59.toInt()
    const val CRITICAL = 0xffc96954.toInt()
    private const val COPPER = 0xffb18a58.toInt()
    private const val ACTIVE = 0xff8bd7ff.toInt()
    private const val WELL = 0xff120f0d.toInt()
    private const val DARK = 0xff211910.toInt()
    val panel = face(false, false)
    val highlight = face(true, false)
    val selected = face(false, true)
    private val nativeSurfaces = setOf(GuiTextures.BACKGROUND.imageLocation, GuiTextures.BACKGROUND_INVERSE.imageLocation,
        GuiTextures.DISPLAY.imageLocation, GuiTextures.BUTTON.imageLocation, GuiTextures.VANILLA_BUTTON.imageLocation)

    private fun face(hover: Boolean, selected: Boolean) = object : IGuiTexture {
        override fun draw(g: GuiGraphics, mx: Int, my: Int, x: Float, y: Float, w: Int, h: Int) {
            OmegaConsole.surface(g, x.toInt(), y.toInt(), w, h, hover || selected)
            if (selected) g.fill(x.toInt() + 3, y.toInt() + h - 2, x.toInt() + w - 3, y.toInt() + h - 1, ACTIVE)
        }
    }

    fun label(label: net.minecraft.network.chat.Component, mark: EngineeringMarks? = null) = object : IGuiTexture {
        override fun draw(g: GuiGraphics, mx: Int, my: Int, x: Float, y: Float, w: Int, h: Int) {
            val inset = if (mark == null) 3 else 13
            mark?.draw(g, x + 2, y + (h - 10) / 2f, 10f, 1f, 1f)
            OmegaConsole.fit(g, label, x.toInt() + inset, y.toInt() + (h - 8) / 2, w - inset - 2, OmegaConsole.GOLD)
        }
    }

    fun structureControl(label: Supplier<String>): IGuiTexture = object : IGuiTexture {
        private var content = ""
        private var text = net.minecraft.network.chat.Component.empty()

        override fun draw(g: GuiGraphics, mx: Int, my: Int, x: Float, y: Float, w: Int, h: Int) {
            val next = label.get()
            if (next != content) {
                content = next
                text = net.minecraft.network.chat.Component.literal(next)
            }
            val hover = mx >= x && my >= y && mx < x + w && my < y + h
            faceFor(hover).draw(g, mx, my, x, y, w, h)
            val font = Minecraft.getInstance().font
            val scale = minOf(1f, (w - 4) / font.width(text).coerceAtLeast(1).toFloat())
            g.pose().pushPose()
            g.pose().translate(x + (w - font.width(text) * scale) / 2, y + (h - 8 * scale) / 2, 0f)
            g.pose().scale(scale, scale, 1f)
            g.drawString(font, text, 0, 0, OmegaConsole.GOLD, false)
            g.pose().popPose()
        }
    }

    private fun faceFor(hover: Boolean): IGuiTexture = if (hover) highlight else panel

    private fun recolor(texture: IGuiTexture?): IGuiTexture? = when (texture) {
        is ResourceTexture -> if (texture.imageLocation in nativeSurfaces) panel else texture
        is GuiTextureGroup -> {
            val themed = texture.textures.map { recolor(it) ?: it }
            if (themed.indices.any { themed[it] !== texture.textures[it] }) GuiTextureGroup(*themed.toTypedArray()) else texture
        }
        else -> texture
    }

    fun skinTitle(bar: WidgetGroup, title: net.minecraft.network.chat.Component) {
        val buttons = bar.widgets.firstOrNull() as? WidgetGroup ?: return
        buttons.setBackground(panel)
        buttons.widgets.forEachIndexed { i, button ->
            button.setBackground(panel, label(net.minecraft.network.chat.Component.literal(if (i == 0) "‹" else "+")))
            button.setHoverTexture(highlight, label(net.minecraft.network.chat.Component.literal(if (i == 0) "‹" else "+")))
        }
        val section = bar.widgets.getOrNull(1) as? WidgetGroup ?: return
        section.setBackground(panel)
        (section.widgets.getOrNull(1) as? com.lowdragmc.lowdraglib.gui.widget.ImageWidget)?.apply {
            setImage(label(title))
            setHoverTooltips(title)
        }
    }

    fun themeWidgets(widget: Widget, preview: Boolean = false) {
        when (widget) {
            is SlotWidget -> {
                widget.setDrawHoverOverlay(false)
                val mark = when {
                    widget.id == "omega_resource" -> Port.RESOURCE
                    widget.isPlayerHotBar -> Port.HOTBAR
                    widget.isPlayerContainer -> Port.INVENTORY
                    widget is PhantomSlotWidget -> Port.GHOST
                    preview -> Port.PREVIEW
                    widget.ingredientIO == IngredientIO.INPUT -> Port.INPUT
                    widget.ingredientIO == IngredientIO.OUTPUT -> Port.OUTPUT
                    else -> Port.NORMAL
                }
                skinSlot(widget, mark)
            }
            is TankWidget -> skinSlot(widget, Port.FLUID)
            else -> {
                val background = widget.backgroundTexture
                val themed = recolor(background)
                if (themed != null && themed !== background) widget.setBackground(themed)
                if (widget is ImageWidget) {
                    val original = widget.image
                    val image = recolor(original)
                    if (image != null && image !== original) widget.setImage(image)
                }
                if (widget is DraggableScrollableWidgetGroup && preview) {
                    widget.setXBarStyle(panel, highlight).setYBarStyle(panel, highlight)
                }
                if (widget is WidgetGroup) widget.widgets.forEach { themeWidgets(it, preview) }
            }
        }
    }

    private fun skinSlot(widget: Widget, port: Port) {
        if (widget.backgroundTexture is SlotFace) return
        widget.setBackground(SlotFace(widget, port)).setHoverTexture(IGuiTexture.EMPTY)
    }

    private enum class Port { NORMAL, INPUT, OUTPUT, FLUID, RESOURCE, INVENTORY, HOTBAR, GHOST, PREVIEW }

    private class SlotFace(private val widget: Widget, private val port: Port) : IGuiTexture {
        private var item = ItemStack.EMPTY
        private var count = 0
        private var changedAt = Long.MIN_VALUE
        private var ready = false

        override fun draw(g: GuiGraphics, mx: Int, my: Int, x: Float, y: Float, w: Int, h: Int) {
            val left = x.toInt()
            val top = y.toInt()
            val right = left + w
            val bottom = top + h
            val now = ShBetterUiApi.motion().nowMs()
            val stack = (widget as? SlotWidget)?.handler?.item ?: ItemStack.EMPTY
            if (count != stack.count || !ItemStack.isSameItemSameTags(stack, item)) {
                if (ready) changedAt = now
                item = stack.copy()
                count = stack.count
            }
            ready = true
            val hover = widget.isActive && widget.isMouseOverElement(mx.toDouble(), my.toDouble())
            val pressed = hover && Minecraft.getInstance().mouseHandler.isLeftPressed
            val pulse = !UiPreferences.configured().reducedMotion() && changedAt != Long.MIN_VALUE && now - changedAt < 210
            val edge = when {
                !widget.isActive -> 0xff514336.toInt()
                hover || pulse -> ACTIVE
                port == Port.NORMAL || port == Port.INVENTORY -> EDGE
                else -> COPPER
            }
            g.fill(left, top, right, bottom, if (pressed) DARK else WELL)
            g.fill(left + 1, top + 1, right - 1, top + 2, 0xff090807.toInt())
            g.renderOutline(left, top, w, h, edge)
            when (port) {
                Port.OUTPUT, Port.HOTBAR -> g.fill(right - 6, bottom - 2, right - 1, bottom - 1, edge)
                Port.INPUT, Port.INVENTORY, Port.PREVIEW -> g.fill(left + 1, top + 1, left + 6, top + 2, edge)
                Port.FLUID -> g.fill(left + 1, top + 3, left + 2, bottom - 3, edge)
                Port.RESOURCE, Port.GHOST -> {
                    g.fill(left + 1, top + 1, left + 5, top + 2, edge)
                    g.fill(right - 5, bottom - 2, right - 1, bottom - 1, edge)
                }
                Port.NORMAL -> Unit
            }
        }
    }
}
