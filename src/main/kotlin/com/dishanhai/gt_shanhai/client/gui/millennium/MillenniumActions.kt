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
import java.util.UUID

// This is a read fence, not a command receipt. Only compare the setting actually requested;
// the recipe may be idle, waiting, or finishing a paid batch from another mode.
internal fun millenniumReadback(
    status: String, age: Long, sample: MillenniumTelemetry.Snapshot?, received: Int, requested: Int,
    enabled: Boolean?, mode: Int?, bindingRejected: Boolean = false,
): String? {
    if (age !in 0L..9000L) return null
    if (status != "pending" && status != "matched" && status != "mismatch") return status
    if (requested <= 0 || (enabled == null) == (mode == null) || mode != null && mode !in 0..1) return null
    if (sample == null || received < requested) return when {
        status != "pending" -> null
        age > 5000 -> "timeout"
        bindingRejected && received >= requested -> "unavailable"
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

// A prior write is not evidence for an unsubmitted proposal. Only mask its presentation;
// never retire a dispatch fence, change the readback or hide an outstanding request.
internal fun millenniumReceiptForHeader(status: String?, reviewing: Boolean) =
    status?.takeIf { !reviewing || it == "pending" }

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

// The first click only previews a target. External mode changes or lost control invalidate that preview.
internal fun millenniumModeStage(reviewed: Int?, current: Int, controlsAvailable: Boolean) = when {
    !controlsAvailable || current !in 0..1 -> "unavailable"
    reviewed == 1 - current -> "confirm"
    else -> "review"
}

// Starting work remains a direct permission change. Only revocation asks for a second action.
internal fun MillenniumTelemetry.Snapshot.millenniumSwitchStage(reviewedMode: Int?, available: Boolean) = when {
    !available || !canControl() || unloaded() || phase() == "pending" -> "unavailable"
    !enabled() -> "enable"
    reviewedMode == mode() -> "confirm"
    else -> "review"
}

// A repeated or older world tick cannot refresh the age of the last accepted sample.
// A null packet revokes the binding; never retain a previously authorized snapshot in that case.
internal fun MillenniumTelemetry.Snapshot?.millenniumAccepts(
    incoming: MillenniumTelemetry.Snapshot?, lastTick: Long = this?.tick() ?: Long.MIN_VALUE,
) = incoming == null || incoming === this || incoming.tick() > lastTick

// The latest GT sample may have changed after the frame that armed the control.
// A different tick alone is not a different target; a changed setting or lost permission is.
internal fun MillenniumTelemetry.Snapshot.millenniumControlCurrent(
    live: MillenniumTelemetry.Snapshot?, age: Long,
) = live != null && age in 0L..3000L && canControl() && live.canControl() &&
    millenniumAccepts(live) && formed() == live.formed() && !unloaded() && !live.unloaded() &&
    phase() != "pending" && live.phase() != "pending" &&
    enabled() == live.enabled() && mode() == live.mode()

// A hatch can be replaced or reconfigured without moving. Position alone cannot authorize a click.
internal fun MillenniumTelemetry.Snapshot.millenniumPortTarget(
    live: MillenniumTelemetry.Snapshot?, pos: BlockPos,
): MillenniumTelemetry.Port? {
    if (!formed() || live == null || !millenniumControlCurrent(live, 0)) return null
    val displayed = ports().singleOrNull { it.pos() == pos } ?: return null
    val target = live.ports().singleOrNull { it.pos() == pos } ?: return null
    return target.takeIf {
        displayed.accessible() && it.accessible() && displayed.id() == it.id() &&
            displayed.facing() == it.facing() && displayed.tier() == it.tier() &&
            displayed.roles().toSet() == it.roles().toSet()
    }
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
    private var lastTick = Long.MIN_VALUE
    private var subscription = 0
    private var openingFence = 0
    private var fence = 0
    private var requestAt = 0L
    private var dispatching = false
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

    private fun clearFeedback() {
        feedback = null
        targetEnabled = null
        targetMode = null
        fence = 0
    }

    fun update(active: Boolean, detailed: Boolean) {
        val now = Util.getMillis()
        val client = Minecraft.getInstance()
        val player = client.player
        val attached = player != null && player.containerMenu === host.menu && host.modularUI.holder === machine &&
            host.modularUI.entityPlayer === player && !machine.isInValid && machine.level === client.level
        if (!attached) {
            open = false
            lastTick = Long.MIN_VALUE
            snapshot = null
            stale = true
            clearFeedback()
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
            lastTick = Long.MIN_VALUE
            snapshot = null
            stale = false
            // A chamber or direction editor owns its own page. Resume with a fresh subscription.
            clearFeedback()
            return
        }
        val received = feed?.receivedFence() ?: 0
        val incoming = if (received < openingFence) null else feed?.received()
        // A rejected binding has no tick. Forget its contents but retain this menu's last
        // accepted tick so an equal or older sample cannot restore the revoked selection.
        val rejected = incoming == null && subscription > 0 && received == subscription
        val ordered = snapshot.millenniumAccepts(incoming, lastTick)
        val data = if (ordered) incoming else snapshot
        if (data != null && data !== snapshot) {
            lastTick = data.tick()
            sampleAt = now
        }
        stale = now - sampleAt !in 0L..3000L || feed == null ||
            data == null && subscription > 0 && received == subscription
        snapshot = if (stale) null else data
        feedback?.let { status ->
            // A stale packet cannot lend its newer subscription number to an older displayed value.
            if (ordered || stale || now - requestAt > 5000) {
                feedback = millenniumReadback(status, now - requestAt, snapshot.takeIf { ordered }, received,
                    fence, targetEnabled, targetMode, rejected)
            }
            if (feedback == null) clearFeedback()
        }
    }

    private fun main() = frame?.takeIf {
        it.mainPage === machine && it.currentPage === machine && it.currentHomePage === machine
    }

    val atController get() = main() != null
    val transferring get() = !host.menu.carried.isEmpty || host.draggingElement != null || host.quickCrafting

    /** Keep a carried stack in its current editor until the player puts it down. */
    fun switchingEditor(x: Double, y: Double): Boolean {
        val panel = frame ?: return false
        return transferring && (panel.currentPage === panel.pageSwitcher ||
            panel.sideTabsWidget.getHoveredTab(x, y) != null ||
            panel.titleBar.getWidgetsByType(ButtonWidget::class.java).any {
                it.isActive && it.isVisible && it.isMouseOverElement(x, y)
            })
    }

    private fun controls(research: Boolean = false): FancyMachineUIWidget? {
        val client = Minecraft.getInstance()
        val player = client.player ?: return null
        val level = client.level ?: return null
        // A packet may revoke a displayed setting between paint and mouse/key release.
        val displayed = snapshot ?: return null
        val live = feed?.received()
        val age = Util.getMillis() - sampleAt
        // Binding and pausing have their own server rules; a stopped construction is not a stale menu.
        val valid = if (research) live != null && age in 0L..3000L && displayed.canControl() &&
            live.canControl() && displayed.millenniumAccepts(live, lastTick)
        else displayed.millenniumControlCurrent(live, age)
        if (!open || pending || dispatching || !valid ||
            client.screen !== host || player.containerMenu !== host.menu || host.modularUI.holder !== machine ||
            host.modularUI.entityPlayer !== player || transferring || host.lastFocus?.gui === host.modularUI ||
            !player.isAlive || !player.mayBuild() || player.isSpectator || player.distanceToSqr(Vec3.atCenterOf(machine.pos)) > 64 ||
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

    private fun readyPanel() = main()?.takeIf { snapshot?.run { !unloaded() && phase() != "pending" } == true }
    val hasSwitch get() = readyPanel()?.let { power(it) }?.let { it.isActive && it.isVisible } == true
    val hasModes get() = readyPanel()?.sideTabsWidget?.subTabs?.singleOrNull { it is MachineModeFancyConfigurator } != null
    val hasDirections get() = readyPanel()?.sideTabsWidget?.subTabs?.singleOrNull { it is CombinedDirectionalFancyConfigurator } != null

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

    // Block re-entry while GT is handling the native click as well as during the later readback.
    // Never replace an outstanding request with feedback from a repeated click.
    private inline fun submit(enabled: Boolean? = null, mode: Int? = null,
                              click: (FancyMachineUIWidget) -> Boolean): Boolean {
        if (dispatching || pending) return false
        val panel = controls() ?: return unavailable(enabled, mode)
        dispatching = true
        try {
            val sent = click(panel)
            if (!open) return false
            if (!sent) return unavailable(enabled, mode)
            fence = feed?.subscribe(true, details) ?: return unavailable(enabled, mode)
            subscription = fence
            requestAt = Util.getMillis()
            targetEnabled = enabled
            targetMode = mode
            feedback = "pending"
            return true
        } finally {
            dispatching = false
        }
    }

    fun setEnabled(value: Boolean): Boolean = submit(enabled = value) { panel ->
        val actual = snapshot?.enabled() ?: return@submit false
        actual != value && actual == machine.isWorkingEnabled && power(panel, actual)?.activate() == true
    }

    val constructionReply get() = feed?.buildReply()
    val constructionSubscription get() = subscription

    fun construction(action: Int, stage: Int, plan: UUID? = null): Boolean {
        val live = feed?.received() ?: return false
        return controls(research = true) != null && live.research().access() == "write" &&
            feed.received() === live && feed.requestBuild(action, stage, plan)
    }

    fun submitMining(order: MiningOrder): Int {
        val current = feed ?: return 0
        val sample = current.received() ?: return 0
        if (controls(research = true) == null || current.received() !== sample ||
            !order.allowed(sample)) return 0
        return current.submitMining(order.action, order.value, order.revision)
    }

    fun submitResearch(proposal: MillenniumProposal): Int {
        val current = feed ?: return 0
        val sample = current.received() ?: return 0
        if (controls(research = true) == null || current.received() !== sample ||
            !proposal.available(sample) || !proposal.valid(sample.research())) return 0
        return current.submit(proposal.action, proposal.target, proposal.revision)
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

    fun setMode(value: Int): Boolean = submit(mode = value) { panel ->
        val modes = machine.recipeTypes
        if (value !in modes.indices || value == snapshot?.mode()) return@submit false
        val page = panel.sideTabsWidget.subTabs.singleOrNull { it is MachineModeFancyConfigurator } ?: return@submit false
        if (!panel.select(page)) return@submit false
        try {
            val group = panel.pageContainer.widgets.singleOrNull() as? WidgetGroup
            val buttons = group?.widgets?.filterIsInstance<ButtonWidget>()
            buttons != null && buttons.size == modes.size && buttons[value].activate()
        } finally {
            if (open && panel.currentPage === page) panel.select(machine)
        }
    }

    fun openDirections(): Boolean {
        val panel = controls() ?: return unavailable()
        val tab = panel.sideTabsWidget.subTabs.singleOrNull { it is CombinedDirectionalFancyConfigurator }
            ?: return unavailable()
        return panel.select(tab) || unavailable()
    }

    fun openPort(pos: BlockPos, verify: (MillenniumTelemetry.Snapshot) -> Boolean): Boolean {
        val panel = controls() ?: return unavailable()
        val state = feed?.received() ?: return unavailable()
        val port = snapshot?.millenniumPortTarget(state, pos) ?: return unavailable()
        // The same hatch can still be present after the reviewed recipe or its input was removed.
        if (!verify(state)) return unavailable()
        val level = machine.level ?: return unavailable()
        val player = Minecraft.getInstance().player ?: return unavailable()
        if (!level.hasChunkAt(pos) || player.distanceToSqr(Vec3.atCenterOf(pos)) > 64) return unavailable()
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
        // GT's page switcher has already replaced the main page. Recover the current context on failure.
        fun restore(): Boolean {
            // GT disables the side strip on the switcher. The title's sole active
            // control is Back, which also reinstates those tabs on both sides.
            if (open && panel.currentPage === panel.pageSwitcher)
                panel.titleBar.getWidgetsByType(ButtonWidget::class.java)
                    .singleOrNull { it.isActive && it.isVisible }?.activate()
            return unavailable()
        }
        val grid = panel.pageContainer.getWidgetsByType(DraggableScrollableWidgetGroup::class.java).singleOrNull()
            ?: return restore()
        val buttons = grid.getWidgetsByType(ButtonWidget::class.java)
        if (buttons.size != targets.size) return restore()
        val target = buttons[index]
        if (!target.isVisible || target.position.y < grid.position.y ||
            target.position.y + target.sizeHeight > grid.position.y + grid.sizeHeight)
            grid.scrollYOffset += target.position.y - grid.position.y
        return target.activate() && panel.currentPage === actual || restore()
    }
}
