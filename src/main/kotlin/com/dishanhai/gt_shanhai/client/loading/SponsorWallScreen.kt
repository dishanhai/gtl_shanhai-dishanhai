// Author: dishanhai
package com.dishanhai.gt_shanhai.client.loading

import com.dishanhai.gt_shanhai.client.astral.AstralBackdrop
import com.dishanhai.gt_shanhai.client.guide.KnowledgeScreens
import com.dishanhai.gt_shanhai.client.loading.SponsorCredits.Credit
import com.dishanhai.gt_shanhai.client.loading.SponsorWallModel.Tab
import com.dishanhai.gt_shanhai.client.renderer.preview.AstralScene
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveButton
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.util.FormattedCharSequence
import net.minecraftforge.client.ForgeHooksClient
import org.lwjgl.glfw.GLFW
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun creditText(key: String, vararg args: Any) =
    Component.translatable("gt_shanhai.sponsor.$key", *args)

class SponsorWallScreen(private val parent: Screen?) : Screen(creditText("wall")) {
    companion object {
        @JvmStatic fun open() {
            val client = Minecraft.getInstance()
            KnowledgeScreens.open(client, SponsorWallScreen(client.screen))
        }
        private val clock = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())
    }

    private val sky = AstralBackdrop()
    private val illustrations = SponsorWallArt()
    private var printClock = 0L
    private var letterSide = 0
    private val roster = SponsorRoster.INSTANCE
    private var credits = roster.current()
    private var state = roster.state()
    private var tab = Tab.STARS
    private var query = ""
    private var selected: Credit? = null
    private var savedPage = 0
    private var savedIndex = 0
    private var page = SponsorWallModel.Page(0, 1, 0)
    private var rows = emptyList<SponsorWallModel.Row>()
    private var paragraphs = emptyList<Component>()
    private var lines = emptyList<FormattedCharSequence>()
    private val entries = mutableListOf<ArchiveButton>()
    private lateinit var previous: ArchiveButton
    private lateinit var next: ArchiveButton
    private lateinit var refresh: ArchiveButton
    private var span = 0
    private var left = 0
    private var top = 0
    private var bottom = 0

    override fun init() {
        entries.clear()
        span = (width - 20).coerceIn(80, 740)
        left = (width - span) / 2
        top = if (selected != null || tab == Tab.ABOUT) 52 else 78
        bottom = height - 34
        val col = span / Tab.entries.size
        for ((i, item) in Tab.entries.withIndex()) {
            val label = creditText(item.key)
            addRenderableWidget(ArchiveButton(font, left + i * col, 26, col - 2, 19, label, { D.GOLD },
                { tab == item && selected == null }) {
                tab = item
                selected = null
                page = page.copy(requested = 0)
                rebuildWidgets()
            }.also {
                it.visibleText = Component.empty()
                it.reduceMotion = ShanhaiLoadingPreferences::reduceMotion
                if (font.width(label) > col - 30) it.tooltip = Tooltip.create(label)
                it.surface = ArchiveButton.Surface { g, x, y, w, h, active, focus, hover, pressed, enabled, _ ->
                    D.control(g, font, null, x, y, w, h, D.GOLD, active, focus, hover, pressed, enabled)
                    val dy = if (pressed) 1 else 0
                    val room = w - 29
                    val iconOnly = room < 24
                    val start = x + if (iconOnly) w / 2 else 13 + (room - font.width(label)).coerceAtLeast(0) / 2
                    illustrations.icon(g, i, start, y + h / 2 + dy, 17, printClock)
                    if (!iconOnly) D.label(g, font, label, start + 11, y + 5 + dy, room, if (active) D.GOLD else D.TEXT)
                }
            })
        }
        refresh = addRenderableWidget(D.button(font, left + span - 65, 4, 65, 18, creditText("refresh")) {
            roster.refreshNow()
        })
        if (selected == null && tab != Tab.ABOUT) {
            addRenderableWidget(D.field(font, left, 51, span * 2 / 3, 19, creditText("search"), 128).also {
                it.value = query
                it.setOnChange { value ->
                    query = value
                    update(0)
                }
            })
        }
        val nav = (span / 4).coerceAtMost(90)
        previous = addRenderableWidget(D.button(font, left, height - 25, nav, 19, creditText("previous")) { move(-1) })
        next = addRenderableWidget(D.button(font, left + nav * 2, height - 25, nav, 19, creditText("next")) { move(1) })
        val back = addRenderableWidget(D.button(font, left + span - nav, height - 25, nav, 19, Component.translatable("gui.back")) {
            onClose()
        })
        update(page.index)
        if (selected != null) setInitialFocus(back)
    }

    private fun update(request: Int) {
        rows = if (tab == Tab.ABOUT || selected != null) emptyList()
            else SponsorWallModel.rows(credits, query, tab == Tab.HISTORY)
        paragraphs = when {
            selected != null -> detail(checkNotNull(selected))
            tab == Tab.ABOUT -> listOf("public", "voluntary", "privacy", "source").map { creditText(it) }
            rows.isNotEmpty() -> emptyList()
            credits.isEmpty() -> listOf(creditText(if (state == "offline") "enable" else "state.$state"), creditText("public"))
            tab == Tab.HISTORY && credits.any { it.name().contains(query.trim(), ignoreCase = true) } ->
                listOf(creditText("no_records"))
            else -> listOf(creditText("no_match"))
        }
        letterSide = if (paragraphs.isNotEmpty() && span >= 325 && bottom - top >= 108)
            minOf(span / 3, bottom - top - 18, 200) else 0
        lines = paragraphs.flatMap { font.split(it, span - 24 - letterSide) }
        display(request)
    }

    private fun display(request: Int) {
        val oldFocus = entries.indexOfFirst { it.isFocused }
        entries.forEach { removeWidget(it) }
        entries.clear()
        val stars = tab == Tab.STARS
        val grid = SponsorWallModel.Grid(span, (bottom - top - if (stars) 22 else 0).coerceAtLeast(1), stars)
        page = if (lines.isEmpty()) SponsorWallModel.Page(rows.size, grid.capacity, request)
            else SponsorWallModel.Page(lines.size, ((bottom - top - 10) / 15).coerceAtLeast(1), request)
        previous.active = page.index > 0
        next.active = page.index < page.last
        if (lines.isNotEmpty()) return
        val usedRows = (page.end - page.start + grid.columns - 1) / grid.columns
        val offset = if (stars) (grid.rows - usedRows) * (grid.height / grid.rows) / 2 else 0
        for (i in page.start until page.end) {
            val cell = grid.cell(i - page.start)
            val row = rows[i]
            val credit = row.credit
            val date = row.date
            val caption = Component.literal(credit.name())
            if (date != null) caption.append("    ").append(day(date))
            else if (tab == Tab.LIST) summary(credit)?.let { caption.append("    ").append(it) }
            val art = SponsorMeteor.motif(credit)
            val ink = if (credit.effect().isEmpty()) D.GOLD else art.paper or 0xff000000.toInt()
            val button = ArchiveButton(font, left + cell.x, top + offset + cell.y, cell.width, cell.height, caption, { ink }) {
                selected = credit
                savedPage = page.index
                savedIndex = i - page.start
                page = page.copy(requested = 0)
                rebuildWidgets()
            }
            val description = creditText("history").append(" · ").append(caption)
            if (date != null) description.append("\n").append(creditText(row.thanksKey))
            button.tooltip = Tooltip.create(description)
            button.visibleText = caption
            button.message = description
            button.reduceMotion = { ShanhaiLoadingPreferences.reduceMotion() }
            if (tab == Tab.STARS) {
                val note = summary(credit)
                button.visibleText = Component.empty()
                button.surface = ArchiveButton.Surface { g, x, y, w, h, _, focus, hover, pressed, _, _ ->
                    star(g, x, y, w, h, ink, caption, art, note, focus, hover, pressed)
                }
            }
            entries.add(addRenderableWidget(button))
        }
        if (oldFocus >= 0 && entries.isNotEmpty()) setInitialFocus(entries[oldFocus.coerceAtMost(entries.lastIndex)])
    }

    private fun day(date: String) = creditText("date", date.ifEmpty { creditText("undated").string })

    private fun summary(credit: Credit): Component? {
        val tiers = credit.tiers().joinToString(" / ") { it.label() ?: creditText("tier." + it.key()).string }
        return when {
            credit.amount().isBlank() -> tiers.takeIf { it.isNotBlank() }?.let { Component.literal(it) }
            tiers.isEmpty() -> creditText("amount", credit.amount())
            else -> creditText("summary", tiers, credit.amount())
        }
    }

    private fun detail(credit: Credit): List<Component> = buildList {
        add(creditText("history").append("  ·  ").append(credit.name()))
        summary(credit)?.let { add(it) }
        if (credit.records().isEmpty()) {
            add(creditText("thanks"))
            if (credit.dates().isNotBlank()) add(day(credit.dates()))
            add(creditText("no_records"))
        } else for (index in credit.records().indices.reversed()) {
            val entry = SponsorWallModel.Row(credit, index)
            add(day(credit.records()[index]).append("  ·  ").append(creditText(entry.thanksKey)))
        }
    }

    private fun move(delta: Int) {
        val target = page.index + delta
        if (target in 0..page.last) display(target)
    }

    override fun tick() {
        val snapshot = roster.current()
        val oldState = state
        state = roster.state()
        if (snapshot !== credits || (snapshot.isEmpty() && state != oldState)) {
            credits = snapshot
            if (selected?.let { it !in credits } == true) {
                selected = null
                rebuildWidgets()
            } else update(page.index)
        }
        refresh.active = state != "loading" && state != "offline" && state != "cooldown"
    }

    private fun status(): Component {
        val state = creditText("state." + roster.state())
        roster.updatedAt()?.let { state.append(" · ").append(clock.format(it)) }
        return state
    }

    override fun render(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        val reduced = D.reduced() || ShanhaiLoadingPreferences.reduceMotion()
        val now = D.now()
        printClock = if (reduced) 0L else now
        sky.draw(g, width, height, AstralScene.UNITED, now, reduced, .4f)
        val contrast = UiPreferences.configured().highContrast()
        D.box(g, left - 5, 1, span + 10, 46, if (contrast) D.SPACE else D.WELL)
        D.box(g, left - 5, bottom - 2, span + 10, 33, if (contrast) D.SPACE else D.WELL)
        val titleWidth = minOf(span / 3, (font.width(title) * 1.2f).toInt() + 9)
        D.label(g, font, title, left + 3, 8, titleWidth - 4, D.GOLD, 1.15f)
        val state = status()
        D.label(g, font, state, left + titleWidth + 4, 9, span - titleWidth - 74, D.TEXT)
        if (mx in left + titleWidth until left + span - 65 && my in 2..22) g.renderTooltip(font, state, mx, my)
        if (top == 78 && (credits.isNotEmpty() || this.state == "empty")) {
            val count = creditText("count", credits.size)
            D.label(g, font, count, left + span * 2 / 3 + 7, 56, span / 3 - 7, D.TEXT)
        }
        if (lines.isNotEmpty()) {
            D.box(g, left, top, span, bottom - top, if (contrast) D.SPACE else D.PANEL, D.DIVIDER)
            val startY = top + maxOf(7, (bottom - top - (page.end - page.start) * 15) / 2)
            for (i in page.start until page.end) D.label(g, font, lines[i], left + 12,
                startY + (i - page.start) * 15, if (i == 0) D.GOLD else D.TEXT)
            if (letterSide > 0) illustrations.letter(g, left + span - 8 - letterSide / 2,
                (top + bottom) / 2, letterSide, printClock)
        }
        if (tab == Tab.STARS && entries.isNotEmpty()) {
            val thanks = creditText("public")
            val room = minOf(span, font.width(thanks))
            D.label(g, font, thanks, left + (span - room) / 2, bottom - 17, room, D.GOLD)
        }
        val number = creditText("page", page.index + 1, page.last + 1)
        val nav = previous.width
        D.label(g, font, number, left + nav + ((nav - font.width(number)) / 2).coerceAtLeast(0),
            height - 20, nav, D.TEXT)
        super.render(g, mx, my, partial)
    }

    private fun star(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, ink: Int, text: Component,
                     art: SponsorIllustration, note: Component?, focus: Boolean, hover: Float, pressed: Boolean) {
        val high = UiPreferences.configured().highContrast()
        D.box(g, x, y, w, h, when {
            high -> D.SPACE
            pressed -> D.HEADER
            else -> D.alpha(D.PANEL, .62f + .3f * hover)
        }, if (focus) D.TEXT else D.alpha(ink, .32f + hover * .6f), h / 2f)
        val cy = y + h / 2 + if (pressed) 1 else 0
        art.badge(g, x + 19, cy, if (printClock == 0L) 0L else printClock + x * 3L + y * 5L)
        D.label(g, font, text, x + 38, cy - if (note == null) 4 else 10, w - 47, D.TEXT)
        if (note != null) D.label(g, font, note, x + 38, cy + 3, w - 47, ink, .85f)
    }

    override fun getNarrationMessage(): Component = title.copy().append(". ").append(creditText(tab.key))
        .append(". ").append(status()).append(". ").append(creditText("page", page.index + 1, page.last + 1))
        .also { message -> paragraphs.forEach { message.append(". ").append(it) } }

    override fun keyPressed(key: Int, scan: Int, flags: Int): Boolean = when (key) {
        GLFW.GLFW_KEY_PAGE_UP -> { move(-1); true }
        GLFW.GLFW_KEY_PAGE_DOWN -> { move(1); true }
        else -> super.keyPressed(key, scan, flags)
    }

    override fun mouseScrolled(x: Double, y: Double, delta: Double): Boolean {
        if (delta != 0.0) move(if (delta > 0) -1 else 1)
        return true
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        isDragging = false
        return focused?.mouseReleased(x, y, button) == true
    }

    override fun onClose() {
        if (selected != null) {
            selected = null
            rebuildWidgets()
            display(savedPage)
            entries.getOrNull(savedIndex)?.let { setInitialFocus(it) }
        } else if (parent != null) ForgeHooksClient.popGuiLayer(minecraft)
        else minecraft?.setScreen(null)
    }

    override fun removed() {
        sky.close()
        illustrations.close()
        SponsorIllustration.release()
    }
    override fun isPauseScreen() = false
}
