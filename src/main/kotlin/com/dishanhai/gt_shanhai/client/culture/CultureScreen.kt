package com.dishanhai.gt_shanhai.client.culture

import com.dishanhai.gt_shanhai.client.astral.AstralBackdrop
import com.dishanhai.gt_shanhai.client.culture.CultureClient.text
import com.dishanhai.gt_shanhai.client.guide.KnowledgeAccess
import com.dishanhai.gt_shanhai.client.guide.ArchivePerformance
import com.dishanhai.gt_shanhai.client.guide.KnowledgeScreens
import com.dishanhai.gt_shanhai.client.renderer.preview.AstralScene
import com.dishanhai.gt_shanhai.common.culture.CultureNotice
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveButton
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchivePane
import com.dishanhai.gt_shanhai.config.CultureDisplayConfig
import com.dishanhai.sh_better_ui.client.visual.NativeRichTextBlock
import com.dishanhai.sh_better_ui.client.visual.RichTextComponents
import com.dishanhai.sh_better_ui.kernel.api.UiId
import com.dishanhai.uge.GuideDestination
import com.dishanhai.uge.GuideId
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraftforge.client.ForgeHooksClient

internal class CultureScreen(private val initialSection: String = "slogans") : Screen(text("title")) {
    private data class Record(val id: ResourceLocation, val title: Component, val body: Component,
                              val provenance: Component, val color: Int, val icon: String, val notice: CultureNotice? = null)

    private val tabs = listOf("slogans", "departments", "announcements", "handbook", "archives", "achievements", "history",
        "hidden_research", "care", "civilization")
    private var section = initialSection
    private var search = ""
    private var selected: ResourceLocation? = null
    private var category: String? = null
    private var left = 0
    private var span = 0
    private var tabRows = 0
    private var renderedRevision = -1L
    private var renderedCatalog: CultureCatalog.Data? = null
    private var replayStarted = 0L
    private var replayIcon = ""
    private lateinit var pane: ArchivePane
    private lateinit var replay: ArchiveButton
    private lateinit var unfold: ArchiveButton
    private lateinit var filter: ArchiveButton
    private var opened: Record? = null
    private val backdrop = AstralBackdrop()

    override fun init() {
        if (section == "announcements") CultureClient.readAnnouncements()
        val columns = if (width >= 290) 5 else 4
        val top = if (height < 220) 21 else 26
        span = (width - 12).coerceAtMost(730)
        left = (width - span) / 2
        val column = span / columns
        tabRows = (tabs.size + columns - 1) / columns
        for ((index, tab) in tabs.withIndex()) {
            val button = ArchiveButton(font, left + (index % columns) * column, top + index / columns * 17,
                column - 2, 16, text(tab), { D.CYAN }, { section == tab }) {
                section = tab
                if (section == "announcements") CultureClient.readAnnouncements()
                selected = null
                category = null
                update(false)
            }
            button.flat = true
            button.tooltip = net.minecraft.client.gui.components.Tooltip.create(text(tab))
            addRenderableWidget(button)
        }
        val fieldY = top + 2 + tabRows * 17
        addRenderableWidget(D.field(font, left, fieldY, span - 56, 17, text("search")).also {
            it.value = search
            it.setOnChange { query ->
                search = query
                selected = null
                update(false)
            }
        })
        filter = control(left + span - 54, fieldY, 54, text("filter")) {
            val types = categories()
            category = types.getOrNull((types.indexOf(category) + 1) % types.size)
            selected = null
            update(false)
        }
        pane = ArchivePane(font, text("records"), { D.CYAN }).also {
            it.place(left, fieldY + 20, span, height - fieldY - 63)
            addRenderableWidget(it)
        }
        val footer = height - 39
        val action = span / 4
        unfold = control(left, footer, action, text("back")) {
            selected = null
            replayStarted = 0
            update(false)
        }
        replay = control(left + action, footer, action, text("replay")) {
            opened?.let { record ->
                if (CultureArt.reduced() || !CultureDisplayConfig.get().fullscreen()) {
                    replayIcon = record.icon
                    replayStarted = D.now()
                } else {
                    val animation = record.notice?.let { if (it.rarity() == "fantasy") "imagination" else it.animation() }
                        ?: "archive"
                    minecraft?.let { KnowledgeScreens.open(it, CultureReplayScreen(record.title, record.icon, animation)) }
                }
                record.notice?.let(CultureClient::play)
            }
        }
        control(left + action * 2, footer, action, text("declaration")) {
            KnowledgeAccess.open(GuideDestination(GuideId("gt_shanhai", "humanistic_declaration"), null))
        }
        control(left + action * 3, footer, action, text("dismiss"), CultureClient::dismiss)
        val options = CultureDisplayConfig.get()
        toggle(left, height - 20, action * 2, "toggle_care", options::carePreference, options::toggleCare)
        toggle(left + action * 2, height - 20, action, "toggle_sound", options::sounds, options::toggleSounds)
        control(left + action * 3, height - 20, action, text("close"), ::onClose)
        update(false)
    }

    private fun control(x: Int, y: Int, width: Int, label: Component, action: () -> Unit) =
        addRenderableWidget(D.button(font, x, y, (width - 2).coerceAtLeast(1), 17, label, action = action))

    private fun toggle(x: Int, y: Int, width: Int, key: String, selected: () -> Boolean, change: () -> Unit) {
        val button = ArchiveButton(font, x, y, (width - 2).coerceAtLeast(1), 17, text(key), { D.CYAN }, selected, change)
        button.flat = true
        addRenderableWidget(button)
    }

    private fun allowed() = (CultureCatalog.current.sections[section].orEmpty() +
        CultureClient.unlockedDefinitions(section)).distinctBy(CultureCatalog.Entry::id).filter { entry ->
        (entry.requiresArchive == null || CultureClient.hasArchive(entry.requiresArchive)) && when (section) {
            "archives" -> CultureClient.hasArchive(entry.id)
            "achievements" -> CultureClient.hasAchievement(entry.id)
            "announcements" -> CultureDisplayConfig.get().announcements()
            else -> true
        }
    }

    private fun categories(): List<String?> = listOf(null) + allowed().map { it.category }.filter(String::isNotBlank).distinct()

    private fun records(): List<Record> = if (section == "history") CultureClient.history().map { notice ->
        val department = CultureCatalog.current.departments[notice.department()]
        val info = Component.empty().append(text("first_seen", notice.firstTick())).append(" · ").append(text("count", notice.count()))
        val body = EasterEggClient.component(notice.content())
        Record(notice.id(), EasterEggClient.component(notice.title()), body, info, department?.color ?: D.GOLD,
            notice.icon(), notice)
    } else allowed().filter { category == null || it.category == category }.map { entry ->
        val department = CultureCatalog.current.departments[entry.department]
        val source = entry.signature.ifEmpty { department?.name.orEmpty() }
        Record(entry.id, EasterEggClient.component(entry.title), EasterEggClient.component(entry.content),
            if (source.isBlank()) Component.empty() else Component.translatable(source), department?.color ?: D.CYAN, entry.icon)
    }

    private fun update(keepAnchor: Boolean) {
        renderedRevision = CultureClient.revision
        renderedCatalog = CultureCatalog.current
        val rows = records()
        val entry = rows.firstOrNull { it.id == selected }
        opened = entry
        filter.active = categories().size > 1
        filter.message = category?.let { text("category.$it") } ?: text("filter")
        replay.active = entry != null && CultureDisplayConfig.get().replay()
        unfold.active = entry != null
        val query = search.trim()
        pane.replace(if (entry != null) document(entry)
        else rows.filter { query.isEmpty() || listOf(it.title, it.body, it.provenance).any { value ->
            value.string.contains(query, ignoreCase = true)
        } }.map { row ->
            val action = ArchivePane.Action(row.id, row.title, 0, 0, pane.contentWidth, 23) {
                selected = row.id
                if (section == "handbook") CultureClient.localInteraction(row.id.path)
                update(false)
            }
            ArchivePane.Block(row.id, 26, listOf(action)) { g, x, y, _, _, _ ->
                g.fill(x, y + 4, x + 2, y + 18, row.color)
                D.label(g, font, row.title, x + 7, y + 7, pane.contentWidth - 14, D.TEXT)
                g.fill(x, y + 24, x + pane.contentWidth, y + 25, D.LINE)
            }
        }.ifEmpty {
            listOf(ArchivePane.Block("empty", 20, emptyList()) { g, x, y, _, _, _ ->
                D.label(g, font, text("empty"), x, y + 5, pane.contentWidth, D.MUTED)
            })
        }, keepAnchor)
    }

    private fun document(record: Record): List<ArchivePane.Block> {
        val compact = height < 220
        val art = if (compact) 26 else 40
        val header = ArchivePane.Block(record.id, if (compact) 34 else 56, emptyList()) { g, x, y, _, _, _ ->
            CultureArt.draw(g, x, y + 1, art, 1.2, record.icon)
            D.label(g, font, record.title, x + art + 7, y + 4, pane.contentWidth - art - 7, D.TEXT, 1.18f)
            D.label(g, font, record.provenance, x + art + 7, y + if (compact) 17 else 27, pane.contentWidth - art - 7, record.color)
        }
        return listOf(header) + record.body.string.split('\n').filter(String::isNotBlank).mapIndexed { index, paragraph ->
            val id = record.id to index
            val content = NativeRichTextBlock.prepare(
                RichTextComponents.resolve(UiId("gt_shanhai", "culture/reading"), Component.literal(paragraph)),
                font, pane.contentWidth, D.TEXT_LEADING)
            val area = ArchivePane.TextArea(id, content, 0, emptyMap())
            ArchivePane.Block(id, content.layout().height() + 8, emptyList(), listOf(area)) { g, x, y, _, _, _ ->
                area.content.draw(g, x, y, D.BODY, pane.selectionFor(area), D.LINE)
            }
        }
    }

    override fun tick() {
        if (renderedRevision != CultureClient.revision || renderedCatalog !== CultureCatalog.current) update(true)
    }

    override fun render(g: GuiGraphics, mx: Int, my: Int, partial: Float) =
        ArchivePerformance.measure(ArchivePerformance.Stage.FRAME_CPU) {
        renderCollection(g, mx, my, partial)
    }

    private fun renderCollection(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        val now = D.now()
        val scene = when (section) {
            "history", "archives", "achievements" -> AstralScene.MEMORIAL
            "civilization" -> AstralScene.UNION
            "hidden_research" -> AstralScene.IMAGINARY
            else -> AstralScene.UNITED
        }
        backdrop.draw(g, width, height, scene, now, D.reduced(), .58f)
        val elapsed = now - replayStarted
        if (replayStarted != 0L && elapsed < 2400) {
            CultureArt.draw(g, left + span - 22, 3, 20, elapsed / 1000.0, replayIcon)
        }
        D.label(g, font, title, left, 8, span, D.TEXT, 1.25f)
        super.render(g, mx, my, partial)
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        isDragging = false
        return focused?.mouseReleased(x, y, button) == true
    }

    override fun onClose() = ForgeHooksClient.popGuiLayer(minecraft)
    override fun removed() = backdrop.close()
    override fun isPauseScreen() = false
}
