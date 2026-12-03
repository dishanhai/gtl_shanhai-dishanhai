package com.dishanhai.gt_shanhai.client.gui.guixu

import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArchiveReadouts.text
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign
import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMaterials.Type
import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMaterials.TypeStyle
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraftforge.client.ForgeHooksClient

internal class GuixuJournalScreen(private val data: GuixuTerminalData, private val diagnostics: () -> Unit) :
    Screen(text("event.title")) {
    private var offset = 0
    private var observed = -1L
    private var rows = emptyList<List<net.minecraft.util.FormattedCharSequence>>()
    private var cachedHistory = data.history

    override fun init() {
        observed = -1
        addRenderableWidget(GuixuMaterials.skin(ArchiveDesign.button(font, 8, height - 25, 68, 18,
            Component.translatable("gui.back"), "ukn_close", ::onClose)))
        addRenderableWidget(GuixuMaterials.skin(ArchiveDesign.button(font, 80, height - 25, 106, 18,
            text("event.diagnostics"), action = diagnostics)))
    }

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTicks: Float) {
        val history = data.history
        if (history !== cachedHistory || observed != width.toLong()) {
            cachedHistory = history
            observed = width.toLong()
            rows = history.orEmpty().map { font.split(it.label(), (width - 38).coerceAtLeast(1)) }
        }
        GuixuMaterials.backdrop(g, 0, 0, width, height, backdropBlur = true)
        GuixuMaterials.draw(g, Type.TITANIUM, 7, 5, width - 14, 21)
        GuixuMaterials.draw(g, Type.TELEMETRY, 7, 29, width - 14, height - 59)
        GuixuMaterials.label(g, title, 14, 10, width - 28, TypeStyle.TITLE)
        g.enableScissor(11, 34, width - 11, height - 35)
        try {
            if (rows.isEmpty()) g.drawString(font, text(if (history == null) "synchronizing" else "event.empty"),
                15, 36, GuixuVisual.TEXT, false)
            offset = offset.coerceIn(0, maxOffset())
            var y = 36 - offset
            for (row in rows) {
                for (line in row) {
                    if (y in (34 - font.lineHeight)..(height - 34)) g.drawString(font, line, 15, y, GuixuVisual.TEXT, false)
                    y += font.lineHeight
                }
                y += 5
            }
        } finally {
            g.disableScissor()
        }
        super.render(g, mouseX, mouseY, partialTicks)
    }

    private fun maxOffset() = (rows.sumOf { it.size * font.lineHeight + 5 } - height + 71).coerceAtLeast(0)

    override fun mouseScrolled(x: Double, y: Double, delta: Double): Boolean {
        if (x < 7 || x >= width - 7 || y < 29 || y >= height - 30) return false
        offset = (offset - (delta * 25).toInt()).coerceIn(0, maxOffset())
        return true
    }

    override fun isPauseScreen() = false
    override fun onClose() { minecraft?.let(ForgeHooksClient::popGuiLayer) }
}
