package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.uge.GuideBuild
import com.dishanhai.uge.GuideInspection
import net.minecraft.client.gui.GuiGraphics
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraftforge.client.ForgeHooksClient
import org.lwjgl.glfw.GLFW
import java.util.Locale

internal class KnowledgeInspectorScreen(private var query: String) : Screen(text("title")) {
    private var view = GuideInspection.View.DOCUMENT
    private var snapshot: GuideBuild? = null
    private var lines = emptyList<String>()
    private var scroll = 0
    private var maxScroll = 0

    override fun init() {
        font = KnowledgeTypography.font
        addRenderableWidget(D.field(font, 8, 21, (width - 166).coerceAtLeast(20), 19, text("query"), 512).also {
            it.value = query
            it.setOnChange { value -> query = value.trim() }
            it.setOnSubmit { refresh() }
        })
        addRenderableWidget(D.button(font, width - 154, 21, 70, 19, text("inspect")) { refresh() })
        addRenderableWidget(D.button(font, width - 80, 21, 72, 19, text("copy")) {
            minecraft?.keyboardHandler?.clipboard = lines.joinToString("\n")
        })
        val columns = if (width >= 420) 6 else 3
        val span = ((width - 16) / columns).coerceAtLeast(24)
        for ((index, tab) in GuideInspection.View.entries.withIndex()) {
            addRenderableWidget(D.button(font, 8 + index % columns * span, 44 + index / columns * 19,
                span - 3, 17, text(tab.name.lowercase(Locale.ROOT))) { view = tab; refresh() })
        }
        refresh()
    }

    private fun refresh(keepScroll: Boolean = false) {
        val build = GuideResources.latestBuild
        snapshot = build
        lines = build?.let { GuideInspection.inspect(it, GuideResources.compiler(), query, view) }.orEmpty()
        if (!keepScroll) scroll = 0
    }

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        if (snapshot !== GuideResources.latestBuild) refresh(true)
        g.fill(0, 0, width, height, 0xff0b1725.toInt())
        g.drawString(font, title, 8, 7, 0xffd0eaff.toInt())
        val top = if (width >= 420) 66 else 85
        val visible = ((height - top - 8) / 11).coerceAtLeast(0)
        maxScroll = (lines.size - visible).coerceAtLeast(0)
        scroll = scroll.coerceIn(0, maxScroll)
        g.enableScissor(8, top, (width - 8).coerceAtLeast(8), (height - 3).coerceAtLeast(top))
        try {
            if (lines.isEmpty()) g.drawString(font, text("empty"), 8, top, 0xffaac0d4.toInt())
            for ((i, line) in lines.drop(scroll).take(visible).withIndex()) {
                g.drawString(font, line, 8, top + i * 11, 0xffaac0d4.toInt(), false)
            }
        } finally { g.disableScissor() }
        super.render(g, mouseX, mouseY, partialTick)
    }

    override fun mouseScrolled(x: Double, y: Double, amount: Double): Boolean {
        scroll = (scroll - (amount * 3).toInt()).coerceIn(0, maxScroll)
        return true
    }

    override fun keyPressed(key: Int, scan: Int, mods: Int): Boolean {
        when (key) {
            GLFW.GLFW_KEY_PAGE_UP -> { scroll = (scroll - 15).coerceAtLeast(0); return true }
            GLFW.GLFW_KEY_PAGE_DOWN -> { scroll = (scroll + 15).coerceAtMost(maxScroll); return true }
        }
        return super.keyPressed(key, scan, mods)
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        isDragging = false
        return focused?.mouseReleased(x, y, button) == true
    }

    override fun onClose() = ForgeHooksClient.popGuiLayer(minecraft)
    override fun isPauseScreen() = false

    companion object {
        private fun text(key: String) = Component.translatable("gt_shanhai.ukn.inspector.$key")

        @JvmStatic fun open(query: String) {
            val client = net.minecraft.client.Minecraft.getInstance()
            client.tell { KnowledgeScreens.open(client, KnowledgeInspectorScreen(query)) }
        }
    }
}
