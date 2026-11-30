package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.sh_better_ui.client.gui.scaled.UiTextField
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraftforge.client.ForgeHooksClient
import org.lwjgl.glfw.GLFW

internal abstract class KnowledgeComponentScreen(title: Component) : Screen(title) {
    protected abstract var full: Boolean

    protected fun toggleFullscreen() {
        full = !full
        rebuildWidgets()
    }

    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        if (keyCode == GLFW.GLFW_KEY_F && focused !is UiTextField) {
            toggleFullscreen()
            return true
        }
        return super.keyPressed(keyCode, scanCode, modifiers)
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        isDragging = false
        return focused?.mouseReleased(x, y, button) == true
    }

    override fun onClose() {
        if (full) toggleFullscreen() else ForgeHooksClient.popGuiLayer(minecraft)
    }

    override fun isPauseScreen() = false
}
