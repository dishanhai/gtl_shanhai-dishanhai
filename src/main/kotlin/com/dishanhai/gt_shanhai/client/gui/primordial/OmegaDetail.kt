package com.dishanhai.gt_shanhai.client.gui.primordial

import com.lowdragmc.lowdraglib.gui.modular.ModularUIGuiContainer
import com.lowdragmc.lowdraglib.networking.s2c.SPacketUIWidgetUpdate
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component

/**
 * A full-screen child of an existing host menu. There is no second menu or subscription.
 * Standalone blueprint previews have no source, even when opened from another container.
 */
internal sealed class OmegaDetail(
    private val origin: Screen?,
    private val source: OmegaMonitor?,
    title: Component,
) : Screen(title) {
    // JEI's blueprint preview does not own a menu. Return only to the same viewing session.
    private val previewMenu = if (source == null) Minecraft.getInstance().player?.containerMenu else null

    private fun liveParent(): ModularUIGuiContainer? {
        val client = minecraft ?: return null
        val player = client.player ?: return null
        val root = origin as? ModularUIGuiContainer ?: return null
        val serverView = source ?: return null
        if (client.screen !== this || player.containerMenu !== root.menu || root.modularUI.entityPlayer !== player) return null
        if (root.modularUI.modularUIGui !== root || root.modularUI.modularUIContainer !== root.menu) return null
        val frame = root.modularUI.mainGroup.widgets.firstOrNull() as? OmegaFrame ?: return null
        if (frame.monitor !== serverView || !serverView.owns(client.level ?: return null)) return null
        return root
    }

    fun receive(packet: SPacketUIWidgetUpdate) {
        val root = liveParent() ?: return
        if (root.menu.containerId == packet.windowId) root.handleWidgetUpdate(packet)
    }

    private fun parentIfCurrent(): Screen? {
        if (source != null) return liveParent()
        return origin?.takeIf { previewMenu != null && minecraft?.player?.containerMenu === previewMenu }
    }

    protected open fun departingTo(parent: Screen) = Unit

    override fun tick() {
        super.tick()
        if (source != null && minecraft?.screen === this && liveParent() == null) onClose()
    }

    override fun isPauseScreen() = false

    final override fun onClose() {
        val client = minecraft ?: return
        if (client.screen !== this) return
        val parent = parentIfCurrent()
        val player = client.player
        // Esc can arrive before tick notices the host was replaced. Close only our exact menu.
        if (source != null && parent == null && player != null &&
            player.containerMenu === (origin as? ModularUIGuiContainer)?.menu) {
            player.closeContainer()
            return
        }
        if (parent != null) departingTo(parent)
        client.setScreen(parent)
    }
}
