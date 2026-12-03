package com.dishanhai.gt_shanhai.client.gui.guixu

import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMaterials.Type
import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMaterials.TypeStyle
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.client.branding.BrandCollection
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArchiveReadouts.text
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuVisionCoreMachine
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuHostGeometry
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchVectors
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.gregtechceu.gtceu.api.gui.fancy.FancyMachineUIWidget
import com.gregtechceu.gtceu.api.gui.fancy.IFancyUIProvider
import com.gregtechceu.gtceu.api.machine.MetaMachine
import com.lowdragmc.lowdraglib.gui.modular.IUIHolder
import com.lowdragmc.lowdraglib.gui.modular.ModularUI
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget
import com.lowdragmc.lowdraglib.gui.widget.Widget
import com.lowdragmc.lowdraglib.misc.ItemStackTransfer
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.player.Player
import org.lwjgl.glfw.GLFW
import kotlin.math.roundToInt

/** Presents the existing Fancy providers in the same LDLib menu on both sides. */
class GuixuWorkbench(private val machine: MetaMachine, provider: IFancyUIProvider) :
    FancyMachineUIWidget(provider, 300, 240) {
    companion object {
        @JvmStatic fun <T> create(machine: T, player: Player): ModularUI
            where T : MetaMachine, T : IFancyUIProvider, T : IUIHolder = ModularUI(300, 240, machine, player)
                .widget(GuixuWorkbench(machine, machine))
    }

    private val archive = requireNotNull(EngineeringCatalog.builtinArchive(machine.definition.id))
    private val heading = machine.definition.item.description
    private val institute = BrandRegistry.GROUP.label().copy().append(" · ").append(BrandRegistry.IMAGINATION.label())
    private val code = Component.literal(archive.id)
    private var navigation = emptyList<IFancyUIProvider>()
    private var focusIndex = -1
    private var focusControl: GuixuWidgetSkin.Control? = null
    private var pressed = -1
    private var popupClick = false
    private var compactInventory = false
    private var inventoryHeight = 86
    private var requestedScreenWidth = 0
    private var requestedScreenHeight = 0
    private var railWidth = 30
    private var settingsWidth = 0
    private val inventoryMotion by lazy { ShBetterUiApi.motion().animation(Spring.PANEL, 86f) }
    private val indicator by lazy { ShBetterUiApi.motion().animation(Spring.INDICATOR) }
    private val renderControl = GuixuMaterials.Response()
    private var terminal: GuixuTerminal? = null
    private var openedAt = Long.MIN_VALUE
    private var openingCue = false
    private var pageShownAt = Long.MIN_VALUE
    private var tooltipControl = -1
    private var tooltipSince = 0L
    internal var moduleFilter = GuixuModulePage.Filter.ALL
    var selectedModule = 0
        private set

    fun overview(host: GuixuVisionCoreMachine, matter: ItemStackTransfer,
                 rewrite: ItemStackTransfer, mounts: ItemStackTransfer): Widget {
        val project = terminal ?: GuixuTerminal(host, matter, rewrite, mounts).also { terminal = it }
        return project.createMainPage(this)
    }

    fun machineControls(native: Widget): Widget = requireNotNull(terminal).machineControls(native)

    internal fun selectModule(slot: Int) {
        if (slot !in 0 until GuixuHostGeometry.SLOT_COUNT) return
        terminal?.selectLocalSlot(slot)
        if (slot == selectedModule) return
        selectedModule = slot
        writeClientAction(SELECT_MODULE_ACTION) { it.writeVarInt(slot) }
    }

    internal fun inspectModule(slot: Int) {
        if (busyInventory()) return
        selectModule(slot)
        choose(2)
    }

    internal fun showModuleTopology() {
        if (busyInventory()) return
        terminal?.selectLocalSlot(selectedModule)
        choose(0)
    }

    init {
        setBackground(IGuiTexture.EMPTY)
        titleBar.setVisible(false).setActive(false)
        sideTabsWidget.setVisible(false).setActive(false)
        configuratorPanel.setTexture(GuixuMaterials.texture(Type.FLOATING))
        playerInventory?.setSlotBackground(GuixuMaterials.texture(Type.RECESSED_SLOT))
    }

    override fun setupSideTabs(provider: IFancyUIProvider) {
        super.setupSideTabs(provider)
        navigation = listOfNotNull(sideTabsWidget.mainTab) + sideTabsWidget.subTabs
    }

    override fun setupFancyUI(provider: IFancyUIProvider, showInventory: Boolean) {
        super.setupFancyUI(provider, showInventory)
        titleBar.setVisible(false).setActive(false)
        sideTabsWidget.setVisible(false).setActive(false)
        GuixuWidgetSkin.apply(pageContainer)
        GuixuWidgetSkin.apply(configuratorPanel)
        playerInventory?.let(GuixuWidgetSkin::apply)
        focusControl = null
        if (isRemote) pageShownAt = ShBetterUiApi.motion().nowMs()
        layout()
    }

    override fun onScreenSizeUpdate(width: Int, height: Int) {
        super.onScreenSizeUpdate(width, height)
        requestedScreenWidth = width
        requestedScreenHeight = height
        if (currentPage != null) layout()
    }

    private fun layout() {
        val page = pageContainer.widgets.firstOrNull() ?: return
        railWidth = when {
            requestedScreenWidth >= 600 -> 88
            requestedScreenWidth >= 440 -> 70
            else -> 29
        }
        settingsWidth = if (configuratorPanel.sizeHeight > 0 && configuratorPanel.widgets.isNotEmpty()) 26 else 0
        val minimumContentWidth = 194
        val sideSpace = when (requestedScreenWidth) {
            in 1..399 -> 116 // Includes the frame padding and the browser's bottom-corner controls.
            in 400..439 -> 24
            else -> 100
        }
        val inventory = playerInventory
        val inventoryVisible = inventory?.isVisible == true
        val contentWidth = if (requestedScreenWidth == 0) 272 else
            (requestedScreenWidth - railWidth - settingsWidth - sideSpace).coerceIn(minimumContentWidth, 480)
        val contentBudget = if (requestedScreenHeight == 0) 144 else
            (requestedScreenHeight - 55 - if (inventoryVisible) inventoryHeight else 0).coerceIn(103, 248)
        if (page is GuixuWorkspacePage && (page.sizeWidth != contentWidth || page.sizeHeight != contentBudget)) {
            val measurement = if (isRemote) StarLifterProfile.begin("GuixuTerminal.Layout", false) else null
            measurement.use { page.arrange(contentWidth, contentBudget) }
        }
        val content = page.size
        val fullWidth = maxOf(minimumContentWidth, content.width) + railWidth + settingsWidth + 12
        val contentHeight = maxOf(content.height, 18 * navigation.size)
        pageContainer.setSelfPosition(railWidth + 7, 37)
        pageContainer.setSize(maxOf(172, content.width), contentHeight)
        page.setSelfPosition(0, 0)
        val inventoryTop = 42 + contentHeight
        if (inventoryVisible) {
            inventory.setSelfPosition(railWidth + 8 + (maxOf(minimumContentWidth, content.width) - minimumContentWidth) / 2,
                inventoryTop + inventoryHeight - 86)
            inventory.widgets.filterIsInstance<SlotWidget>().forEach { slot ->
                val visible = slot.isPlayerHotBar || !compactInventory && inventoryHeight >= 84
                slot.setVisible(visible).setActive(visible)
            }
        }
        val fullHeight = inventoryTop + if (inventoryVisible) inventoryHeight + 3 else 4
        if (sizeWidth != fullWidth || sizeHeight != fullHeight) setSize(fullWidth, fullHeight)
        if (isRemote && gui != null && (gui.width != fullWidth || gui.height != fullHeight)) gui.setSize(fullWidth, fullHeight)
        configuratorPanel.setSelfPosition(fullWidth - 29, 38)
        tooltipsPanel.setSelfPosition(fullWidth + 2, 36)
    }

    private fun busyInventory(): Boolean {
        val game = Minecraft.getInstance()
        val container = gui?.modularUIGui ?: return false
        return container.quickCrafting || container.draggingElement != null || game.player?.containerMenu?.carried?.isEmpty == false ||
            (GLFW.GLFW_MOUSE_BUTTON_LEFT..GLFW.GLFW_MOUSE_BUTTON_MIDDLE).any {
                GLFW.glfwGetMouseButton(game.window.window, it) == GLFW.GLFW_PRESS
            }
    }

    private fun choose(index: Int) {
        if (index !in navigation.indices || navigation[index] === currentPage) return
        writeClientAction(NAVIGATE_ACTION) { it.writeVarInt(index) }
        navigate(navigation[index])
        GuixuSound.SELECT.play()
    }

    override fun handleClientAction(id: Int, buffer: FriendlyByteBuf) {
        when (id) {
            NAVIGATE_ACTION -> navigation.getOrNull(buffer.readVarInt())?.let { navigate(it) }
            SELECT_MODULE_ACTION -> buffer.readVarInt().takeIf { it in 0 until GuixuHostGeometry.SLOT_COUNT }?.let { selectedModule = it }
            else -> super.handleClientAction(id, buffer)
        }
    }

    private fun controlAt(x: Double, y: Double): Int {
        val left = positionX
        val top = positionY
        fun hit(bx: Int, by: Int, w: Int) = GuixuMaterials.contains(Type.CONTROL, bx, by, w, 16, x, y)
        if (hit(left + sizeWidth - 25, top + 5, 20)) return BACK
        if (hit(left + sizeWidth - 47, top + 5, 20)) return AUDIO
        if (hit(left + sizeWidth - 69, top + 5, 20)) return PROFILE
        if (pageContainer.widgets.firstOrNull() is GuixuTerminal.Page && hit(left + sizeWidth - 91, top + 5, 20)) return JOURNAL
        if (playerInventory?.isVisible == true && hit(left + sizeWidth - 26, top + sizeHeight - 22, 20)) return INVENTORY
        for (i in navigation.indices) if (hit(left + 5, top + 38 + i * 18, railWidth - 5)) return i
        return -1
    }

    override fun mouseClicked(x: Double, y: Double, button: Int): Boolean {
        if (configuratorPanel.expanded != null) {
            popupClick = true
            if (!configuratorPanel.mouseClicked(x, y, button)) configuratorPanel.collapseTab()
            return true
        }
        if (button == 0) {
            val control = controlAt(x, y)
            if (control != -1) {
                pressed = control
                focusIndex = -1
                focusControl?.setFocus(false)
                focusControl = null
                return true
            }
        }
        focusIndex = -1
        focusControl = null
        return super.mouseClicked(x, y, button)
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        if (popupClick || configuratorPanel.expanded != null) {
            popupClick = false
            configuratorPanel.mouseReleased(x, y, button)
            return true
        }
        if (button != 0 || pressed == -1) return super.mouseReleased(x, y, button)
        val control = pressed
        pressed = -1
        if (controlAt(x, y) == control) activate(control)
        return true
    }

    private fun activate(control: Int) {
        val game = Minecraft.getInstance()
        when (control) {
            BACK -> {
                if (!busyInventory()) {
                    if (currentPage !== mainPage) choose(0) else game.player?.closeContainer()
                }
            }
            AUDIO -> ShanhaiUiClientConfig.cycleGuixuVolume()
            PROFILE -> ShanhaiUiClientConfig.cycleGuixuRenderProfile()
            JOURNAL -> (pageContainer.widgets.firstOrNull() as? GuixuTerminal.Page)?.openJournal()
            INVENTORY -> if (!busyInventory()) {
                compactInventory = !compactInventory
                inventoryMotion.animateTo(if (compactInventory) 27f else 86f, ShBetterUiApi.motion().nowMs())
                layout()
            }
            else -> if (!busyInventory()) choose(control)
        }
    }

    override fun keyPressed(key: Int, scan: Int, modifiers: Int): Boolean {
        if (configuratorPanel.expanded != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                configuratorPanel.collapseTab()
                focusControl?.setFocus(true)
            } else configuratorPanel.keyPressed(key, scan, modifiers)
            return true
        }
        if (key == GLFW.GLFW_KEY_TAB && configuratorPanel.expanded == null) {
            val visible = buildList {
                addAll(navigation.indices)
                if (pageContainer.widgets.firstOrNull() is GuixuTerminal.Page) add(JOURNAL)
                addAll(listOf(PROFILE, AUDIO, BACK))
                if (playerInventory?.isVisible == true) add(INVENTORY)
            }
            val buttons = pageContainer.getWidgetsByType(GuixuWidgetSkin.Control::class.java).filter { it.isVisible && it.isActive }
            val step = if (modifiers and GLFW.GLFW_MOD_SHIFT != 0) -1 else 1
            val widgetIndex = buttons.indexOfFirst { it.isFocus }
            val current = if (widgetIndex >= 0) visible.size + widgetIndex else visible.indexOf(focusIndex)
            val next = Math.floorMod((if (current == -1 && step < 0) 0 else current) + step, visible.size + buttons.size)
            buttons.getOrNull(widgetIndex)?.setFocus(false)
            focusIndex = visible.getOrNull(next) ?: -1
            focusControl = buttons.getOrNull(next - visible.size)
            focusControl?.setFocus(true)
            return true
        }
        if (focusIndex != -1 && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_SPACE)) {
            activate(focusIndex)
            return true
        }
        return super.keyPressed(key, scan, modifiers)
    }

    override fun mouseWheelMove(x: Double, y: Double, delta: Double): Boolean {
        if (configuratorPanel.expanded == null) return super.mouseWheelMove(x, y, delta)
        configuratorPanel.mouseWheelMove(x, y, delta)
        return true
    }

    override fun drawInBackground(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        val now = ShBetterUiApi.motion().nowMs()
        val reduced = GuixuMaterials.reducedControls()
        if (openedAt == Long.MIN_VALUE) {
            openedAt = now
            if (terminal != null && !reduced) GuixuSound.BOOT.play()
        }
        if (!openingCue && now - openedAt >= 420) {
            openingCue = true
            if (terminal != null && !reduced) GuixuSound.LOCK.play()
        }
        StarLifterProfile.begin("GuixuTerminal.TrayMotion", false).use {
            if (inventoryMotion.value() != inventoryMotion.target() && !busyInventory()) {
                val next = inventoryMotion.sample(now, reduced).roundToInt().coerceIn(27, 86)
                if (inventoryHeight != next) {
                    inventoryHeight = next
                    layout()
                }
            }
        }
        val x = positionX
        val y = positionY
        StarLifterProfile.begin("GuixuTerminal.Background", true).use {
            GuixuMaterials.terminalBackdrop(g, x, y, sizeWidth, sizeHeight)
        }
        GuixuMaterials.draw(g, Type.TITANIUM, x, y, sizeWidth, sizeHeight)
        g.hLine(x + 9, x + sizeWidth - 10, y + 32, GuixuMaterials.RULE)
        g.vLine(x + railWidth + 3, y + 38, y + sizeHeight - 9, GuixuMaterials.RULE)
        if (settingsWidth > 0) GuixuMaterials.draw(g, Type.FLOATING, x + sizeWidth - 30, y + 36,
            26, (configuratorPanel.sizeHeight + 4).coerceAtMost(sizeHeight - 40))
        val inventory = playerInventory
        if (inventory?.isVisible == true) GuixuMaterials.draw(g, Type.TELEMETRY, x + railWidth + 7,
            y + sizeHeight - inventoryHeight - 3, sizeWidth - railWidth - 12, inventoryHeight)
        StarLifterProfile.begin("GuixuTerminal.WidgetBackgrounds", false).use {
            GuixuMaterials.withWidgetPaints { super.drawInBackground(g, mx, my, partial) }
        }
        if (!reduced && pageShownAt != Long.MIN_VALUE && now - pageShownAt in 0L..139L) {
            val fade = (1f - (now - pageShownAt) / 140f) * .48f
            val alpha = (fade * 255).roundToInt() shl 24
            g.fill(pageContainer.positionX, pageContainer.positionY, pageContainer.positionX + pageContainer.sizeWidth,
                pageContainer.positionY + pageContainer.sizeHeight, (GuixuMaterials.SPACE and 0xffffff) or alpha)
        }
        BrandCollection.signature(g, BrandRegistry.markForMachine(machine.definition.id) ?: BrandRegistry.GUIXU,
            x + 6f, y + 9f, 11.5f)
        StarLifterProfile.begin("GuixuTerminal.HeaderText", false).use {
            GuixuMaterials.label(g, heading, x + 34, y + 8, sizeWidth - 130, TypeStyle.TITLE)
            val split = sizeWidth >= 360
            val instituteWidth = if (split) sizeWidth / 2 - 38 else sizeWidth - 113
            GuixuMaterials.label(g, institute, x + 34, y + 22, instituteWidth, TypeStyle.SUPPORT)
            terminal?.headerStatus()?.let {
                if (split) GuixuMaterials.label(g, it, x + sizeWidth / 2, y + 22, sizeWidth / 2 - 76, TypeStyle.SUPPORT)
                else if (railWidth > 45) GuixuMaterials.label(g, it, x + 8, y + 42 + navigation.size * 18, railWidth - 7, TypeStyle.SUPPORT)
            }
            GuixuMaterials.label(g, code, x + sizeWidth - 69, y + 23, 63, TypeStyle.CODE)
        }
        val hovered = controlAt(mx.toDouble(), my.toDouble())
        val selection = navigation.indexOf(currentPage)
        val target = (selection * 18).toFloat()
        if (indicator.target() != target) indicator.animateTo(target, now)
        val stripe = indicator.sample(now, reduced).roundToInt()
        for ((i, provider) in navigation.withIndex()) {
            val bx = x + 5
            val by = y + 38 + i * 18
            val glyph = listOf("ukn_workspace", "ukn_settings", "ukn_structure", "ukn_layers").getOrElse(i) { "ukn_document" }
            val w = railWidth - 5
            paintControl(g, i, bx, by, w, glyph, hovered, i == selection)
            if (railWidth > 40) GuixuMaterials.label(g, provider.title, bx + 18, by + 4, w - 21)
        }
        if (selection >= 0) g.vLine(x + 7, y + 42 + stripe, y + 49 + stripe, GuixuMaterials.CYAN)
        if (railWidth > 45) terminal?.deviceSummary()?.let { summary ->
            val first = y + sizeHeight - 10 - summary.size * 12
            if (first > y + 54 + navigation.size * 18) {
                g.hLine(x + 8, x + railWidth - 3, first - 5, GuixuMaterials.RULE)
                summary.forEachIndexed { i, line ->
                    GuixuMaterials.label(g, line, x + 8, first + i * 12, railWidth - 9, TypeStyle.SUPPORT)
                }
            }
        }
        paintControl(g, PROFILE, x + sizeWidth - 69, y + 5, 20, "ukn_settings", hovered)
        if (pageContainer.widgets.firstOrNull() is GuixuTerminal.Page)
            paintControl(g, JOURNAL, x + sizeWidth - 91, y + 5, 20, "ukn_history", hovered)
        paintControl(g, AUDIO, x + sizeWidth - 47, y + 5, 20, "ukn_demonstration", hovered)
        paintControl(g, BACK, x + sizeWidth - 25, y + 5, 20, "ukn_close", hovered)
        if (inventory?.isVisible == true) paintControl(g, INVENTORY, x + sizeWidth - 26, y + sizeHeight - 22,
            20, "ukn_contents", hovered, compactInventory)
    }

    private fun paintControl(g: GuiGraphics, code: Int, x: Int, y: Int, w: Int, glyph: String,
                             hovered: Int, selected: Boolean = false) {
        val hot = code == hovered
        val down = code == pressed && hot
        GuixuMaterials.draw(g, if (selected) Type.ACTIVE_CONTROL else Type.CONTROL, x, y, w, 16,
            if (code == PROFILE) renderControl.hover(hot) else if (hot) .85f else 0f, down)
        if (focusIndex == code) GuixuMaterials.draw(g, Type.FOCUS, x, y, w, 16)
        StellarResearchVectors.icon(g, glyph, (x + if (w > 30) 4 else (w - 11) / 2).toDouble(),
            (y + 2 + if (down) 1 else 0).toDouble(), 11.0)
    }

    override fun drawInForeground(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        super.drawInForeground(g, mx, my, partial)
        val control = controlAt(mx.toDouble(), my.toDouble())
        val now = ShBetterUiApi.motion().nowMs()
        if (control != tooltipControl) {
            tooltipControl = control
            tooltipSince = now
        }
        if (!GuixuMaterials.reducedControls() && now - tooltipSince < 280) return
        val tip = when (control) {
            BACK -> Component.translatable("gui.back")
            AUDIO -> text("audio.control").copy().append(" · ${(ShanhaiUiClientConfig.guixuVolume() * 100).toInt()}%")
            PROFILE -> text("workbench.profile.${GuixuMaterials.profile().name.lowercase(java.util.Locale.ROOT)}")
            JOURNAL -> text("event.title")
            INVENTORY -> text(if (compactInventory) "workbench.inventory.expand" else "workbench.inventory.compact")
            else -> navigation.getOrNull(control)?.title
        }
        if (tip != null) gui?.modularUIGui?.setHoverTooltip(listOf(tip), net.minecraft.world.item.ItemStack.EMPTY,
            Minecraft.getInstance().font, null)
    }
}

internal interface GuixuWorkspacePage {
    fun arrange(width: Int, height: Int)
}

private const val BACK = -2
private const val AUDIO = -3
private const val PROFILE = -4
private const val INVENTORY = -5
private const val JOURNAL = -6

// LDLib WidgetGroup uses client action 1 to dispatch packets to its children.
private const val NAVIGATE_ACTION = 0
private const val SELECT_MODULE_ACTION = 2
