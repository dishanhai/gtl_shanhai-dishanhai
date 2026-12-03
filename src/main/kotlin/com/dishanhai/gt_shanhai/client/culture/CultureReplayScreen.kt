package com.dishanhai.gt_shanhai.client.culture

import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraftforge.client.ForgeHooksClient

internal class CultureReplayScreen(title: Component, private val icon: String, private val animation: String) : Screen(title) {
    private var started = D.now()

    override fun init() {
        addRenderableWidget(D.button(font, width / 2 - 92, height - 28, 88, 19, CultureClient.text("replay")) {
            started = D.now()
        })
        addRenderableWidget(D.button(font, width / 2 + 4, height - 28, 88, 19, Component.translatable("gui.back"),
            action = ::onClose))
    }

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partial: Float) {
        g.fillGradient(0, 0, width, height, D.SPACE, D.HEADER)
        val side = (minOf(width, height) * .57).toInt()
        CultureArt.draw(g, (width - side) / 2, (height - side) / 2 - 8, side, (D.now() - started) / 1000.0, icon, animation)
        val name = font.plainSubstrByWidth(title.string, (width - 20).coerceAtLeast(0))
        g.drawCenteredString(font, name, width / 2, 12, D.TEXT)
        super.render(g, mouseX, mouseY, partial)
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        isDragging = false
        return focused?.mouseReleased(x, y, button) == true
    }

    override fun onClose() = ForgeHooksClient.popGuiLayer(minecraft)
    override fun isPauseScreen() = false
}
