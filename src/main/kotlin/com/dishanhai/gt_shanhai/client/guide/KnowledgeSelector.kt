package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.client.guide.KnowledgeAccess.text
import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveButton
import com.dishanhai.gt_shanhai.common.machine.starlifter.NexusSource
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig as Config
import com.dishanhai.uge.KnowledgeIndex
import net.minecraft.client.gui.GuiGraphics
import com.dishanhai.sh_better_ui.client.gui.scaled.UiTextField
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.screens.Screen
import net.minecraft.locale.Language
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraftforge.client.ForgeHooksClient
import net.minecraftforge.registries.ForgeRegistries
import org.lwjgl.glfw.GLFW
import kotlin.math.roundToInt

internal class KnowledgeSelector(
    private val target: GuideContextApi.Target,
    private val entries: List<KnowledgeIndex>,
    private val worldRoot: Boolean = false
) : Screen(text("selector.title")) {
    private enum class Filter { ALL, FAVORITES, HISTORY }

    private var filter = Filter.ALL
    private var query = ""
    private var page = 0
    private var pageSize = 1
    private var visible = emptyList<KnowledgeIndex>()
    private var previews = emptyList<Component>()
    private val rows = mutableListOf<ArchiveButton>()
    private var x = 0
    private var y = 0
    private var w = 0
    private var h = 0
    private var search: UiTextField? = null
    private val reveal = motion().layeredMotion(180, 90)
    private var shown = 0f
    private var library = GuideResources.library
    private val personalWorkspace = NexusPersonalWorkspace.current()
    private var personalRevision = -1L
    private val icon = target.keys.firstOrNull { it.type == "item" || it.type == "block" }?.let { key ->
        val id = ResourceLocation(key.target.namespace, key.target.path)
        (if (key.type == "item") ForgeRegistries.ITEMS.getValue(id) else ForgeRegistries.BLOCKS.getValue(id)?.asItem())
            ?.defaultInstance?.takeUnless { it.isEmpty }
    }

    override fun init() {
        font = KnowledgeTypography.font
        val compact = entries.size <= 5
        w = (width - 16).coerceAtMost(if (compact) 410 else 620)
        h = (height - 12).coerceAtMost(if (compact) 94 + entries.size * ROW else 430)
        x = (width - w) / 2
        y = (height - h) / 2
        pageSize = ((h - 91) / ROW).coerceIn(1, 9)
        search = addRenderableWidget(D.field(font, x + 9, y + 34, w - 18, 17, text("selector.search")).also {
            it.value = query
            it.setOnChange { value ->
                query = value
                page = 0
                updateRows()
            }
        })
        val categoryWidth = (w - 22) / Filter.entries.size
        Filter.entries.forEachIndexed { index, category ->
            addRenderableWidget(flat(x + 9 + index * categoryWidth, y + 54, categoryWidth - 2,
                text("selector.${category.name.lowercase(java.util.Locale.ROOT)}"), height = 17, selected = { filter == category }) {
                filter = category
                page = 0
                updateRows()
            })
        }
        val bottom = y + h - 19
        addRenderableWidget(flat(x + 9, bottom, 20, Component.literal("‹"), height = 16) { changePage(-1) })
        addRenderableWidget(flat(x + 32, bottom, 20, Component.literal("›"), height = 16) { changePage(1) })
        addRenderableWidget(flat(x + w - 63, bottom, 54, Component.translatable("gui.back"), height = 16, action = ::onClose))
        updateRows()
    }

    private fun updateRows() {
        rows.forEach(::removeWidget)
        rows.clear()
        library = GuideResources.library
        personalRevision = personalWorkspace.revision()
        val data = personalWorkspace.state()
        val history = data.recent
        val favorites = data.favorites
        var matches = entries.filter { entry ->
            val key = entry.destination.toString()
            library.canOpen(entry.destination) && when (filter) {
                Filter.ALL -> true
                Filter.FAVORITES -> key in favorites
                Filter.HISTORY -> key in history
            }
        }.filter { entry ->
            query.isBlank() || listOf(title(entry).string, category(entry).string,
                library.documents[entry.destination.document]?.title.orEmpty(), entry.destination.toString())
                .any { it.contains(query.trim(), ignoreCase = true) }
        }
        val primary = KnowledgeAccess.defaultEntry(target)
        if (filter == Filter.HISTORY) matches = matches.sortedBy { history.indexOf(it.destination.toString()) }
        if (filter == Filter.ALL && primary != null) matches = matches.sortedBy { it.destination.toString() != primary }
        page = page.coerceIn(0, ((matches.size - 1) / pageSize).coerceAtLeast(0))
        visible = matches.drop(page * pageSize).take(pageSize)
        previews = visible.map { entry ->
            val excerpt = library.preview(entry.destination)?.excerpt?.replace(Regex("\\s+"), " ")?.trim()
                ?.takeIf(String::isNotEmpty)?.take(140)
            category(entry).copy().apply { if (excerpt != null) append("  ·  ").append(excerpt) }
        }
        visible.forEachIndexed { index, entry ->
            val top = rowTop(index)
            val key = entry.destination.toString()
            val visited = key in history
            val doc = library.documents.getValue(entry.destination.document)
            val info = Component.empty().append(category(entry)).append(" · ").append(title(entry))
            val brand = doc.metadata["department"]?.toString()?.substringAfter(':')?.let(BrandRegistry::find)
            if (brand != null) info.append("\n").append(brand.label())
            library.preview(entry.destination)?.excerpt?.takeIf(String::isNotBlank)?.let {
                info.append("\n").append(it.take(140))
            }
            listOf("knowledge_level", "subtitle").mapNotNull { doc.metadata[it] as? String }
                .forEach { info.append("\n").append(it) }
            info.append("\n").append(text(if (visited) "selector.read" else "selector.unread"))
            val row = flat(x + 9, top, w - 66, Component.literal("${index + 1}  ").append(title(entry)), height = 17) { pick(entry) }
            row.tooltip = Tooltip.create(info)
            rows += addRenderableWidget(row)
            rows += addRenderableWidget(flat(x + w - 53, top, 20, Component.literal(if (key in favorites) "★" else "☆")) {
                personalWorkspace.toggleFavorite(key)
                updateRows()
            }.also { it.tooltip = Tooltip.create(text("selector.favorite")) })
            rows += addRenderableWidget(flat(x + w - 30, top, 20, Component.literal(if (key == primary) "✓" else "·")) {
                KnowledgeAccess.setDefault(target, entry.destination)
                updateRows()
            }.also { it.tooltip = Tooltip.create(text("selector.default")) })
        }
    }

    private fun flat(left: Int, top: Int, width: Int, label: Component, height: Int = 20,
                     selected: () -> Boolean = { false }, action: () -> Unit) =
        ArchiveButton(font, left, top, width, height, label, { D.CYAN }, selected, action).also { it.flat = true }

    override fun tick() {
        if (GuideResources.library !== library || personalRevision != personalWorkspace.revision()) updateRows()
    }

    private fun title(entry: KnowledgeIndex): Component {
        val doc = GuideResources.library.documents[entry.destination.document] ?: return Component.literal(entry.destination.toString())
        val anchor = entry.destination.anchor ?: return Component.literal(doc.title)
        return Component.literal(doc.headings.firstOrNull { it.anchor == anchor }?.title ?: doc.graphs[anchor]?.title ?: anchor)
    }

    private fun category(entry: KnowledgeIndex): Component {
        val key = "gt_shanhai.ukn.category.${entry.category}"
        return if (Language.getInstance().has(key)) Component.translatable(key) else Component.literal(entry.category)
    }

    private fun changePage(delta: Int) {
        page += delta
        updateRows()
    }

    private fun pick(entry: KnowledgeIndex) {
        if (!GuideResources.library.canOpen(entry.destination)) return
        val slot = visible.indexOf(entry)
        val source = if (slot >= 0 && width > 0 && height > 0)
            NexusSource((x + w / 2f) / width, (rowTop(slot) + 8f) / height) else null
        if (!worldRoot) onClose()
        KnowledgeAccess.openDirect(entry.destination, replaceRoot = worldRoot, source = source)
    }

    override fun render(graphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        val now = D.now()
        val reduced = D.reduced() || Config.nexusOpening() == Config.NexusOpening.OFF
        reveal.setShown(true, now, reduced)
        shown = reveal.tick(now, Config.knowledgeMotionSpeed() / 100.0, reduced)
        graphics.fill(0, 0, width, height, D.alpha(0x9805070d.toInt(), shown))
        if (shown <= 0f) return
        val bottom = visibleBottom()
        graphics.enableScissor(x, y, x + w, bottom)
        try {
        D.box(graphics, x, y, w, h, D.HEADER, D.LINE, 6f)
        graphics.fill(x + 9, y + 71, x + w - 9, y + 72, D.LINE)
        if (icon != null) graphics.renderItem(icon, x + 9, y + 11)
        else BrandClient.draw(graphics, BrandRegistry.GROUP, x + 9f, y + 11f, 16f)
        graphics.drawString(font, title, x + 32, y + 8, D.TEXT, false)
        val description = text("selector.result", target.name, entries.size)
        graphics.drawString(font, Language.getInstance().getVisualOrder(font.substrByWidth(description, w - 41)),
            x + 32, y + 21, D.MUTED, false)
        if (visible.isEmpty()) graphics.drawString(font, text("selector.empty"), x + 11, y + 77, 0xffaac0d4.toInt(), false)
        previews.forEachIndexed { i, preview -> D.label(graphics, font, preview, x + 12, rowTop(i) + 19, w - 24, D.MUTED) }
        graphics.drawString(font, text("selector.page", page + 1), x + 60, y + h - 15, 0xffaac0d4.toInt(), false)
        val hover = mouseY < bottom
        super.render(graphics, if (hover) mouseX else -1, if (hover) mouseY else -1, partialTick)
        } finally {
            graphics.disableScissor()
        }
    }

    private fun visibleBottom() = y + (h * shown).roundToInt()
    private fun rowTop(index: Int) = y + 73 + index * ROW

    override fun mouseClicked(x: Double, y: Double, button: Int) =
        y >= visibleBottom() || super.mouseClicked(x, y, button)

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        isDragging = false
        return focused?.mouseReleased(x, y, button) ?: false
    }

    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        if (search?.isFocused != true) {
            if (keyCode in GLFW.GLFW_KEY_1..GLFW.GLFW_KEY_9) {
                val slot = keyCode - GLFW.GLFW_KEY_1
                if (rowTop(slot) + 8 < visibleBottom()) visible.getOrNull(slot)?.let { pick(it); return true }
            }
            if (keyCode == GLFW.GLFW_KEY_PAGE_UP || keyCode == GLFW.GLFW_KEY_PAGE_DOWN) {
                changePage(if (keyCode == GLFW.GLFW_KEY_PAGE_UP) -1 else 1)
                return true
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers)
    }

    override fun onClose() = ForgeHooksClient.popGuiLayer(minecraft)
    override fun removed() = reveal.close()
    override fun isPauseScreen() = false

    companion object {
        private const val ROW = 34
    }
}
