package com.dishanhai.uge.neoforge

import com.dishanhai.uge.GuideInspection
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import java.util.Locale

internal class NeoInspectionScreen(private val parent: Screen?, private val query: String) :
    Screen(Component.translatable("gt_shanhai.ukn.inspector.title")) {
    private var view = GuideInspection.View.DOCUMENT
    private var rows = emptyList<String>()
    private var scroll = 0

    override fun init() {
        val span = ((width - 12) / 6).coerceAtLeast(18)
        for ((index, tab) in GuideInspection.View.entries.withIndex()) {
            val label = Component.translatable("gt_shanhai.ukn.inspector.${tab.name.lowercase(Locale.ROOT)}")
            addRenderableWidget(Button.builder(label) { view = tab; refresh() }.bounds(6 + index * span, 24, span - 2, 19).build())
        }
        refresh()
    }

    private fun refresh() {
        val resources = GuideNeoForge.Resources
        rows = resources.build?.let { GuideInspection.inspect(it, resources.compiler, query, view) }.orEmpty()
        scroll = 0
    }

    override fun render(g: GuiGraphics, x: Int, y: Int, partial: Float) {
        g.fill(0, 0, width, height, 0xff0b1725.toInt())
        g.drawString(font, title, 6, 8, 0xffd0eaff.toInt())
        for ((index, row) in rows.drop(scroll).take(((height - 48) / 11).coerceAtLeast(0)).withIndex()) {
            g.drawString(font, font.plainSubstrByWidth(row, (width - 12).coerceAtLeast(1)), 6,
                48 + index * 11, 0xffd0eaff.toInt(), false)
        }
        super.render(g, x, y, partial)
    }

    override fun mouseScrolled(x: Double, y: Double, horizontal: Double, vertical: Double): Boolean {
        scroll = (scroll - (vertical * 3).toInt()).coerceIn(0, (rows.size - 1).coerceAtLeast(0))
        return true
    }

    override fun onClose() { minecraft?.setScreen(parent) }
    override fun isPauseScreen() = false
}
