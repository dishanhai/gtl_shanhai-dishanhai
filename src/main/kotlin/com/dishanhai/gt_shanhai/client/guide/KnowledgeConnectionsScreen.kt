package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveButton
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraftforge.client.ForgeHooksClient
import org.lwjgl.glfw.GLFW

internal class KnowledgeConnectionsScreen(private val entries: List<Entry>, heading: Component = text("title"),
                                          private val menu: MenuAnchor? = null) : Screen(heading) {
    data class Entry(val title: String, val rows: List<Pair<Component, () -> Unit>>)
    data class MenuAnchor(val x: Int, val top: Int, val bottom: Int, val selected: Int? = null)
    private var entry = 0
    private var page = 0
    private var pageSize = 1
    private var menuLeft = 0
    private var menuTop = 0
    private var menuWidth = 0
    private var menuHeight = 0
    private val choices = mutableListOf<ArchiveButton>()
    private val menuRows = linkedMapOf<ArchiveButton, Int>()
    private val reveal = motion().layeredMotion(175, 150)
    private var closing = false
    private var offset = 0

    override fun init() {
        font = KnowledgeTypography.font
        val current = entries[entry]
        if (menu != null) {
            initMenu(current, menu)
            return
        }
        val w = (width - 20).coerceIn(90, 394)
        val x = (width - w) / 2
        pageSize = ((height - 95) / 22).coerceAtLeast(1)
        page = page.coerceAtMost((current.rows.size - 1).coerceAtLeast(0) / pageSize)
        current.rows.drop(page * pageSize).take(pageSize).forEachIndexed { i, (label, run) ->
            button(x, 49 + i * 22, w, 20, label) { onClose(); run() }
        }
        val step = w / 4
        val y = height - 29
        fun nav(i: Int, label: Component, active: Boolean = true, run: () -> Unit) {
            button(x + i * step, y, step - 3, 20, label, run).active = active
        }
        nav(0, Component.literal("‹"), page > 0) { page--; rebuildWidgets() }
        nav(1, Component.literal("›"), (page + 1) * pageSize < current.rows.size) { page++; rebuildWidgets() }
        if (entries.size > 1) nav(2, text("next")) { entry = (entry + 1) % entries.size; page = 0; rebuildWidgets() }
        nav(3, Component.translatable("gui.back")) { onClose() }
    }

    private fun initMenu(current: Entry, anchor: MenuAnchor) {
        choices.clear()
        menuRows.clear()
        val step = if (height < 200) 18 else 22
        val space = height - 12 - 23
        val capacity = (space / step).coerceIn(1, 10)
        pageSize = if (current.rows.size > capacity) ((space - 22) / step).coerceIn(1, 10) else capacity
        page = page.coerceAtMost((current.rows.size - 1).coerceAtLeast(0) / pageSize)
        val visible = current.rows.drop(page * pageSize).take(pageSize)
        val paginated = current.rows.size > pageSize
        val measured = maxOf(font.width(title), current.rows.maxOfOrNull { font.width(it.first) } ?: 0)
        menuWidth = (measured + 24).coerceIn(86, maxOf(86, minOf(width - 12, 260)))
        menuHeight = 23 + visible.size * step + if (paginated) 22 else 0
        menuLeft = anchor.x.coerceIn(6, (width - menuWidth - 6).coerceAtLeast(6))
        menuTop = (if (anchor.bottom + menuHeight + 6 <= height) anchor.bottom else anchor.top - menuHeight)
            .coerceIn(6, (height - menuHeight - 6).coerceAtLeast(6))
        for ((i, choice) in visible.withIndex()) {
            val (label, run) = choice
            val row = 19 + i * step
            val selected = anchor.selected == page * pageSize + i
            val widget = addRenderableWidget(ArchiveButton(font, menuLeft + 4, menuTop + row, menuWidth - 8,
                step - 1, label, { D.CYAN }, { selected }) {
                ForgeHooksClient.popGuiLayer(minecraft)
                run()
            })
            widget.flat = true
            if (font.width(label) > menuWidth - 22) widget.tooltip = Tooltip.create(label)
            choices += widget
            menuRows[widget] = row
        }
        if (paginated) {
            for ((delta, label) in listOf(-1 to "‹", 1 to "›")) {
                val left = if (delta < 0) menuLeft + 4 else menuLeft + menuWidth / 2 + 1
                val row = menuHeight - 23
                val widget = button(left, menuTop + row, menuWidth / 2 - 5, 19, Component.literal(label)) {
                    page += delta
                    rebuildWidgets()
                }
                widget.active =
                    if (delta < 0) page > 0 else (page + 1) * pageSize < current.rows.size
                menuRows[widget] = row
            }
        }
        (anchor.selected?.let { choices.getOrNull(it - page * pageSize) } ?: choices.firstOrNull())?.let(::setFocused)
        advanceMenu()
    }

    private fun button(x: Int, y: Int, w: Int, h: Int, label: Component, action: () -> Unit) =
        addRenderableWidget(D.button(font, x, y, w, h, label, action = action))

    private fun advanceMenu() {
        val now = D.now()
        val reduced = D.reduced()
        reveal.setShown(!closing, now, reduced)
        val progress = reveal.tick(now, ShanhaiUiClientConfig.knowledgeMotionSpeed() / 100.0, reduced)
        offset = ((1 - progress) * if (menuTop < menu!!.top) 8 else -8).toInt()
        menuRows.forEach { (widget, row) -> widget.y = menuTop + row + offset }
    }

    override fun render(g: GuiGraphics, x: Int, y: Int, partial: Float) {
        if (menu != null) {
            advanceMenu()
            val top = menuTop + offset
            val progress = reveal.progress()
            val bottom = top + (menuHeight * progress).toInt()
            if (bottom <= top) return
            g.enableScissor(menuLeft, top, menuLeft + menuWidth, bottom)
            try {
                D.box(g, menuLeft, top, menuWidth, menuHeight, D.HEADER, D.LINE, 5f)
                D.label(g, font, title, menuLeft + 8, top + 6, menuWidth - 16, D.CYAN)
                val hit = !closing && y in top until bottom
                super.render(g, if (hit) x else -1, if (hit) y else -1, partial)
            } finally {
                g.disableScissor()
            }
            return
        }
        g.fill(0, 0, width, height, 0xf40b1725.toInt())
        g.drawCenteredString(font, title, width / 2, 9, 0xffd0eaff.toInt())
        val text = Component.literal(entries[entry].title)
        font.split(text, (width - 20).coerceAtLeast(1)).take(2).forEachIndexed { i, line ->
            g.drawCenteredString(font, line, width / 2, 23 + i * 10, 0xffaac0d4.toInt())
        }
        super.render(g, x, y, partial)
    }

    override fun mouseClicked(x: Double, y: Double, button: Int): Boolean {
        if (closing) return true
        if (menu != null && (x < menuLeft || x >= menuLeft + menuWidth ||
                y < menuTop + offset || y >= menuTop + offset + menuHeight)) {
            onClose()
            return true
        }
        if (menu != null && y >= menuTop + offset + (menuHeight * reveal.progress()).toInt()) return true
        return super.mouseClicked(x, y, button)
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        isDragging = false
        return closing || focused?.mouseReleased(x, y, button) == true
    }

    override fun keyPressed(key: Int, scanCode: Int, modifiers: Int): Boolean {
        if (closing) return true
        if (menu == null || choices.isEmpty()) return super.keyPressed(key, scanCode, modifiers)
        val count = entries[entry].rows.size
        val start = page * pageSize
        val row = choices.indexOf(focused)
        val current = start + row.coerceAtLeast(0)
        val next = when (key) {
            GLFW.GLFW_KEY_UP -> if (row < 0) start + choices.lastIndex else (current - 1).mod(count)
            GLFW.GLFW_KEY_DOWN -> if (row < 0) start else (current + 1) % count
            GLFW.GLFW_KEY_HOME -> 0
            GLFW.GLFW_KEY_END -> count - 1
            GLFW.GLFW_KEY_PAGE_UP -> (current - pageSize).coerceAtLeast(0)
            GLFW.GLFW_KEY_PAGE_DOWN -> (current + pageSize).coerceAtMost(count - 1)
            else -> return super.keyPressed(key, scanCode, modifiers)
        }
        if (next / pageSize != page) {
            page = next / pageSize
            rebuildWidgets()
        }
        setFocused(choices[next % pageSize])
        return true
    }

    override fun tick() {
        if (closing) {
            reveal.tick(D.now(), ShanhaiUiClientConfig.knowledgeMotionSpeed() / 100.0, D.reduced())
            if (reveal.settled()) ForgeHooksClient.popGuiLayer(minecraft)
        }
    }

    override fun removed() = reveal.close()

    override fun onClose() {
        if (menu == null || D.reduced()) ForgeHooksClient.popGuiLayer(minecraft)
        else if (!closing) {
            closing = true
            reveal.setShown(false, D.now(), false)
        }
    }
    override fun isPauseScreen() = false

    companion object {
        fun text(key: String, vararg arguments: Any) = Component.translatable("gt_shanhai.ukn.connections.$key", *arguments)
    }
}
