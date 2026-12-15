package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumControllerMachine
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalChrome.ConfiguratorAccess
import com.gregtechceu.gtceu.api.gui.GuiTextures
import com.gregtechceu.gtceu.api.gui.fancy.FancyMachineUIWidget
import com.gregtechceu.gtceu.api.gui.fancy.IFancyConfiguratorButton
import com.gregtechceu.gtceu.api.gui.fancy.IFancyUIProvider
import com.gregtechceu.gtceu.api.machine.MetaMachine
import com.gregtechceu.gtceu.api.machine.fancyconfigurator.CombinedDirectionalFancyConfigurator
import com.gregtechceu.gtceu.api.machine.fancyconfigurator.MachineModeFancyConfigurator
import com.lowdragmc.lowdraglib.gui.modular.ModularUIGuiContainer
import com.lowdragmc.lowdraglib.gui.texture.ResourceTexture
import com.lowdragmc.lowdraglib.gui.widget.ButtonWidget
import com.lowdragmc.lowdraglib.gui.widget.DraggableScrollableWidgetGroup
import com.lowdragmc.lowdraglib.gui.widget.Widget
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import net.minecraft.world.phys.Vec3

// This is a read fence, not a command receipt. Only compare the setting actually requested;
// the recipe may be idle, waiting, or finishing a paid batch from another mode.
internal fun millenniumReadback(
    status: String, age: Long, sample: MillenniumTelemetry.Snapshot?, received: Int, requested: Int,
    enabled: Boolean?, mode: Int?,
): String? {
    if (age > 9000) return null
    if (status != "pending" && status != "matched" && status != "mismatch") return status
    if (requested <= 0 || (enabled == null) == (mode == null)) return null
    if (sample == null || received < requested) return when {
        status != "pending" -> null
        age > 5000 -> "timeout"
        else -> "pending"
    }
    if (!sample.canControl()) return "unavailable"
    val same = enabled?.let { it == sample.enabled() } ?: (mode == sample.mode())
    return when {
        status == "matched" -> if (same) status else "changed"
        status == "mismatch" -> if (same) null else status
        same -> if (age > 5000) "timeout" else "matched"
        age > 5000 -> "mismatch"
        else -> "pending"
    }
}

// A setting and a job can legitimately differ. Only the control that requested a read may show its result.
internal fun millenniumFeedbackRow(enabled: Boolean?, mode: Int?) = when {
    enabled != null && mode == null -> "enable"
    mode != null && enabled == null -> "mode"
    else -> null
}

internal fun millenniumFeedbackVisible(page: MillenniumOpsPage, tab: Int, selection: String?, target: String) =
    when (page) {
        MillenniumOpsPage.OVERVIEW -> target == "enable"
        MillenniumOpsPage.CONTROL -> tab == 0 && (target == "enable" || target == "mode") && target == selection
        MillenniumOpsPage.JOB -> tab == 0 && target == "mode" && selection == target
        else -> false
    }

/** A projection of controls already attached to this open GT menu, not a second control channel. */
internal class MillenniumActions(
    private val machine: MillenniumControllerMachine,
    private val host: ModularUIGuiContainer,
) {
    private val widgets = host.modularUI.mainGroup.widgets
    private val feed = widgets.singleOrNull { it is MillenniumTelemetry } as? MillenniumTelemetry
    private val frame = widgets.singleOrNull { it is FancyMachineUIWidget } as? FancyMachineUIWidget
    private var open = false
    private var details = false
    private var sampleAt = 0L
    private var last: MillenniumTelemetry.Snapshot? = null
    private var subscription = 0
    private var openingFence = 0
    private var fence = 0
    private var requestAt = 0L
    var snapshot: MillenniumTelemetry.Snapshot? = null
        private set
    var stale = false
        private set
    var targetEnabled: Boolean? = null
        private set
    var targetMode: Int? = null
        private set
    var feedback: String? = null
        private set
    val pending get() = feedback == "pending"

    fun update(active: Boolean, detailed: Boolean) {
        val now = Util.getMillis()
        val client = Minecraft.getInstance()
        val player = client.player
        val attached = player != null && player.containerMenu === host.menu && host.modularUI.holder === machine &&
            host.modularUI.entityPlayer === player && !machine.isInValid && machine.level === client.level
        if (!attached) {
            open = false
            last = null
            snapshot = null
            stale = true
            feedback = null
            targetEnabled = null
            targetMode = null
            return
        }
        if (open != active || active && details != detailed) {
            subscription = feed?.subscribe(active, detailed) ?: 0
            if (!open) {
                sampleAt = now
                openingFence = subscription
            }
            open = active
            details = detailed
        }
        if (!active) {
            last = null
            snapshot = null
            stale = false
            return
        }
        val received = feed?.receivedFence() ?: 0
        val data = if (received < openingFence) null else feed?.received()
        if (data !== last) {
            last = data
            if (data != null) sampleAt = now
        }
        stale = now - sampleAt > 3000 || feed == null ||
            data == null && subscription > 0 && received == subscription
        snapshot = if (stale) null else data
        feedback?.let { status ->
            feedback = millenniumReadback(status, now - requestAt, snapshot, received,
                fence, targetEnabled, targetMode)
            if (feedback == null) {
                targetEnabled = null
                targetMode = null
            }
        }
    }

    private fun main() = frame?.takeIf {
        it.mainPage === machine && it.currentPage === machine && it.currentHomePage === machine
    }

    private fun controls(): FancyMachineUIWidget? {
        val client = Minecraft.getInstance()
        val player = client.player ?: return null
        val level = client.level ?: return null
        // A packet may revoke a displayed setting between paint and mouse/key release.
        val displayed = snapshot ?: return null
        val live = feed?.received() ?: return null
        if (!open || pending || !displayed.canControl() || !live.canControl() ||
            displayed.enabled() != live.enabled() || displayed.mode() != live.mode() ||
            Util.getMillis() - sampleAt > 3000 ||
            client.screen !== host || player.containerMenu !== host.menu || host.modularUI.holder !== machine ||
            host.modularUI.entityPlayer !== player || !host.menu.carried.isEmpty || host.draggingElement != null ||
            host.quickCrafting || host.quickCraftSlots.isNotEmpty() || host.lastFocus != null ||
            !player.mayBuild() || player.isSpectator || player.distanceToSqr(Vec3.atCenterOf(machine.pos)) > 64 ||
            machine.level !== level || machine.isInValid || !level.hasChunkAt(machine.pos) ||
            MetaMachine.getMachine(level, machine.pos) !== machine) return null
        return main()
    }

    private fun power(frame: FancyMachineUIWidget, expected: Boolean? = null): ButtonWidget? {
        val tab = frame.configuratorPanel.tabs.singleOrNull {
            val config = (it as? ConfiguratorAccess)?.`shanhai$terminalConfigurator`() as? IFancyConfiguratorButton.Toggle
            val icon = config?.icon as? ResourceTexture
            it.isActive && it.isVisible && icon != null && icon.imageLocation == GuiTextures.BUTTON_POWER.imageLocation &&
                (expected == null || (icon.offsetY > 0) == expected)
        } ?: return null
        return tab.widgets.singleOrNull() as? ButtonWidget
    }

    val hasSwitch get() = main()?.let { power(it) }?.let { it.isActive && it.isVisible } == true
    val hasModes get() = main()?.sideTabsWidget?.subTabs?.singleOrNull { it is MachineModeFancyConfigurator } != null
    val hasDirections get() = main()?.sideTabsWidget?.subTabs?.singleOrNull { it is CombinedDirectionalFancyConfigurator } != null

    private fun Widget.activate() = isActive && isVisible &&
        mouseClicked(position.x + sizeWidth * .5, position.y + sizeHeight * .5, 0)

    private fun unavailable(enabled: Boolean? = null, mode: Int? = null): Boolean {
        if (!pending) {
            requestAt = Util.getMillis()
            targetEnabled = enabled
            targetMode = mode
            feedback = "unavailable"
        }
        return false
    }

    private fun submitted(enabled: Boolean? = null, mode: Int? = null): Boolean {
        fence = feed?.subscribe(true, details) ?: return unavailable(enabled, mode)
        subscription = fence
        requestAt = Util.getMillis()
        targetEnabled = enabled
        targetMode = mode
        feedback = "pending"
        return true
    }

    fun setEnabled(value: Boolean): Boolean {
        val panel = controls() ?: return unavailable(enabled = value)
        val actual = snapshot?.enabled() ?: return unavailable(enabled = value)
        if (actual == value || actual != machine.isWorkingEnabled || power(panel, actual)?.activate() != true)
            return unavailable(enabled = value)
        return submitted(enabled = value)
    }

    // GT 1.4.4's vertical strip has a home tab followed by 24 GU cells. Verify identity before AND after clicking:
    // TabsWidget.mouseClicked returns false even for a successful native page switch.
    private fun FancyMachineUIWidget.select(target: IFancyUIProvider): Boolean {
        val tabs = sideTabsWidget
        val i = if (target === machine) 0 else tabs.subTabs.indexOfFirst { it === target } + 1
        val x = tabs.position.x + 12.0
        val y = tabs.position.y + 20.0 + 24 * i
        if (!tabs.isActive || !tabs.isVisible || tabs.getHoveredTab(x, y) !== target) return false
        tabs.mouseClicked(x, y, 0)
        return currentPage === target
    }

    fun setMode(value: Int): Boolean {
        val panel = controls() ?: return unavailable(mode = value)
        val modes = machine.recipeTypes
        if (value !in modes.indices || value == snapshot?.mode()) return unavailable(mode = value)
        val page = panel.sideTabsWidget.subTabs.singleOrNull { it is MachineModeFancyConfigurator } ?: return unavailable(mode = value)
        if (!panel.select(page)) return unavailable(mode = value)
        val group = panel.pageContainer.widgets.singleOrNull() as? WidgetGroup
        val buttons = group?.widgets?.filterIsInstance<ButtonWidget>()
        val dispatched = buttons != null && buttons.size == modes.size && buttons[value].activate()
        panel.select(machine)
        return if (dispatched) submitted(mode = value) else unavailable(mode = value)
    }

    fun openDirections(): Boolean {
        val panel = controls() ?: return unavailable()
        val tab = panel.sideTabsWidget.subTabs.singleOrNull { it is CombinedDirectionalFancyConfigurator }
            ?: return unavailable()
        return panel.select(tab) || unavailable()
    }

    fun openPort(pos: BlockPos): Boolean {
        val panel = controls() ?: return unavailable()
        val state = feed?.received() ?: return unavailable()
        val port = state.ports().singleOrNull { it.pos() == pos && it.accessible() } ?: return unavailable()
        if (snapshot?.ports()?.any { it.pos() == pos && it.id() == port.id() && it.accessible() } != true)
            return unavailable()
        val level = machine.level ?: return unavailable()
        if (!level.hasChunkAt(pos)) return unavailable()
        val actual = MetaMachine.getMachine(level, pos) ?: return unavailable()
        if (actual.isInValid || actual.definition.id != port.id() || pos !in machine.partPositions) return unavailable()

        // PageSwitcher groups by groupPositionWeight and retains encounter order within each group.
        // Refuse ties between different groups, stale menus, or reordered peers instead of guessing a target index.
        val pages = panel.allPages
        val nativeParts = pages.filterIsInstance<MetaMachine>().filterNot { it === machine }
        if (nativeParts.map { it.pos } != state.ports().map { it.pos() } || nativeParts.none { it === actual })
            return unavailable()
        val groups = pages.groupBy { it.pageGroupingData }
        val ordered = groups.entries.sortedBy { it.key?.groupPositionWeight() ?: -1 }
        if (ordered.map { it.key?.groupPositionWeight() ?: -1 }.distinct().size != ordered.size) return unavailable()
        val targets = ordered.flatMap { it.value }
        val index = targets.indexOfFirst { it === actual }
        val menu = panel.titleBar.getWidgetsByType(ButtonWidget::class.java).singleOrNull { it.isActive && it.isVisible }
        if (index < 0 || menu?.activate() != true || panel.currentPage !== panel.pageSwitcher) return unavailable()
        val grid = panel.pageContainer.getWidgetsByType(DraggableScrollableWidgetGroup::class.java).singleOrNull()
            ?: return unavailable()
        val buttons = grid.getWidgetsByType(ButtonWidget::class.java)
        if (buttons.size != targets.size) return unavailable()
        val target = buttons[index]
        if (!target.isVisible || target.position.y < grid.position.y ||
            target.position.y + target.sizeHeight > grid.position.y + grid.sizeHeight)
            grid.scrollYOffset += target.position.y - grid.position.y
        return target.activate() && panel.currentPage === actual || unavailable()
    }
}
