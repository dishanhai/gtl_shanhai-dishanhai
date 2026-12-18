package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.branding.BrandAtlasScreen
import com.dishanhai.gt_shanhai.client.branding.brandText
import com.dishanhai.gt_shanhai.client.guide.GuideResources
import com.dishanhai.gt_shanhai.client.guide.GuideStructureScreen
import com.dishanhai.gt_shanhai.client.loading.SponsorWallScreen
import com.dishanhai.gt_shanhai.client.gui.starlifter.CivilizationArchives
import com.dishanhai.gt_shanhai.client.gui.starlifter.EngineeringTooltip
import com.dishanhai.gt_shanhai.client.gui.starlifter.StellarEngineeringArt
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry.Brand
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog.Certification
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog.Product
import com.dishanhai.gt_shanhai.common.machine.starlifter.EngineeringRecognition.Event
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig as Config
import com.dishanhai.sh_better_ui.kernel.api.search.FacetedSearch
import com.dishanhai.sh_better_ui.kernel.api.search.FacetedSearch.Facet
import com.dishanhai.uge.ContextKey
import com.dishanhai.uge.GuideDestination
import com.dishanhai.uge.GuideDocument
import com.dishanhai.uge.GuideId
import com.dishanhai.uge.GuideRelation
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import net.minecraft.util.FormattedCharSequence
import net.minecraftforge.registries.ForgeRegistries
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.sin
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchivePane.Action
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchivePane.Block
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarEngineeringArchive.Page

internal class ArchivePages(private val screen: StellarEngineeringArchive) {
    private val font get() = screen.archiveFont
    private val main get() = screen.main
    private val index get() = screen.index
    private data class EventLayout(val expanded: Boolean, val block: Block)
    private val events = mutableMapOf<Long, EventLayout>()
    private val graphStart = D.now()
    private var eventWidth = -1
    private var eventScale = 0f
    private val departments = BrandRegistry.departments()
    private var sortByName = false
    private enum class CatalogView { LIST, COMPACT, CARD, ENGINEERING }
    private var catalogView = CatalogView.LIST
    private enum class GroupView { ORGANIZATION, PREREQUISITES, PRODUCTS }
    private var groupView = GroupView.ORGANIZATION
    private var recordRange: Long? = null
    private var productFilters = emptySet<Facet>()
    private var groupFilters = emptySet<Facet>()
    private var recordFilters = emptySet<Facet>()
    private var civilizationFilters = emptySet<Facet>()
    private var previewedRecord: Long? = null
    private var searchedRecord: Long? = null
    private val civilizationScale = CivilizationVisuals.Selection()
    private val civilizationEntities = CivilizationVisuals.Selection()

    fun clearEventLayouts() = events.clear()
    fun revealRecord(sequence: Long) {
        searchedRecord = sequence
        previewedRecord = null
    }

    fun clearRecordLocation() {
        searchedRecord = null
        previewedRecord = null
    }

    fun main(): List<Block> = when (screen.page) {
        Page.HOME -> screen.landingPage(false)
        Page.PERSONAL -> screen.landingPage(true)
        Page.KNOWLEDGE -> screen.guide.body()
        Page.GROUP -> group()
        Page.PRODUCTS -> product()
        Page.RECORDS -> records()
        Page.CIVILIZATION -> civilization()
    }

    fun index(): List<Block> = when (screen.page) {
        Page.KNOWLEDGE -> screen.guide.index()
        Page.PRODUCTS -> productIndex()
        Page.RECORDS -> recordIndex()
        Page.CIVILIZATION -> civilizationIndex()
        Page.GROUP, Page.HOME, Page.PERSONAL -> emptyList()
    }

    private fun group(): List<Block> = buildList {
        val w = main.contentWidth
        val selected = screen.brand
        add(heading("group-heading", D.ui("organization_map"), D.code(BrandRegistry.GROUP.en), w, D.BLUE, display = true))
        val labels = GroupView.entries.map { D.ui("group_view.${it.name.lowercase(Locale.ROOT)}") }
        val viewWidth = minOf(w / labels.size, labels.maxOf { (font.width(it) * main.textScale).roundToInt() } + 32)
        val viewLabels = labels.map { wrap(it, viewWidth - 12, main.textScale) }
        val step = lineHeight(main.textScale) + 2
        val tabHeight = viewLabels.maxOf { it.size } * step + 12
        val views = GroupView.entries.mapIndexed { i, view ->
            Action("group-view-$view", labels[i], i * viewWidth, 0, viewWidth, tabHeight) {
                groupView = view
                screen.refresh()
            }
        }
        add(Block("group-views", tabHeight + 10, views) { g, x, y, mx, my, now ->
            g.fill(x, y + tabHeight - 1, x + w, y + tabHeight, D.LINE)
            for ((i, tab) in views.withIndex()) {
                val active = GroupView.entries[i] == groupView
                main.hover(tab, g, x, y, mx, my, now, D.BLUE, active, drawLabel = false, flatChrome = true)
                val left = x + tab.left
                val top = y + (tabHeight - viewLabels[i].size * step) / 2 + if (main.isActionPressed(tab)) 1 else 0
                drawLines(g, viewLabels[i], left + 6, top, step, if (active) D.BLUE else D.BODY, main.textScale)
                if (active) g.fill(left, y + tabHeight - 2, left + tab.width, y + tabHeight, D.BLUE)
            }
        })
        if (groupView == GroupView.ORGANIZATION) {
            addAll(organizationTopology(selected, w))
        } else {
            for (brand in listOf(BrandRegistry.GROUP) + departments) {
                add(control(main, "department:${brand.id}", brand.affiliation(), selected == brand) { screen.selectBrand(brand) })
            }
        }
        add(heading("department", selected.label(), D.code(selected.en), w, selected.inkArgb()))
        add(paragraph("responsibility", if (selected == BrandRegistry.GROUP) D.text("organization.uug.history")
            else D.ui("department." + selected.id), w))
        val library = GuideResources.library
        when (groupView) {
            GroupView.ORGANIZATION -> Unit
            GroupView.PREREQUISITES -> {
                val dossiers = if (selected == BrandRegistry.GROUP) library.documents.values.filter(GuideDocument::publiclyReadable)
                    else library.documentsForDepartment(GuideId("gt_shanhai", selected.id))
                val relations = dossiers.sortedBy { it.title }.flatMap { document ->
                    library.relatedDestinations(document.id, GuideRelation.PREREQUISITE).mapNotNull { destination ->
                        library.preview(destination)?.let { Triple(document, destination, it.title) }
                    }
                }
                val archives = EngineeringCatalog.archivesUsingTechnology(selected.id).mapNotNull { archive ->
                    val destination = GuideDestination(GuideId.parse(archive.document))
                    library.preview(destination)?.let { Triple(archive.id, destination, it.title) }
                }
                add(heading("department-prerequisites", D.ui("group_view.prerequisites"), null, w, D.BLUE))
                if (relations.isEmpty() && archives.isEmpty()) add(paragraph("no-department-documents", D.ui("no_results"), w))
                for ((document, destination, title) in relations) {
                    add(control(main, "prerequisite-source:${document.id}:$destination", D.code(document.title)) {
                        screen.openGuideDocument(document.id)
                    })
                    add(control(main, "prerequisite:${document.id}:$destination", D.code(title), inset = 16) {
                        screen.openGuideDocument(destination.document, destination.anchor.orEmpty())
                    })
                }
                for ((number, destination, title) in archives) {
                    add(control(main, number, Component.literal("$title · $number")) {
                        screen.openGuideDocument(destination.document)
                    })
                }
            }
            GroupView.PRODUCTS -> {
                val related = screen.products.filter { selected == BrandRegistry.GROUP || selected in productDepartments(it) }
                val archives = when (selected) {
                    BrandRegistry.GROUP -> EngineeringCatalog.archives()
                    BrandRegistry.HEAVY_INDUSTRIES -> EngineeringCatalog.archivesMadeBy(EngineeringCatalog.HEAVY_INDUSTRIES)
                    else -> emptyList()
                }.mapNotNull { archive ->
                    val destination = GuideDestination(GuideId.parse(archive.document))
                    library.preview(destination)?.let { Triple(archive.id, destination, it.title) }
                }
                add(heading("department-products", D.ui("related_equipment"), null, w))
                val entries = productEntries(related)
                val model = ArchiveFacets(entries, entries, { productFacet(it, related) }, card = ::productPreview)
                addAll(filterRows(main, model, groupFilters) { groupFilters = it; screen.refresh() })
                val visible = model.search.results(groupFilters)
                if (visible.isEmpty() && archives.isEmpty()) add(paragraph("no-department-products", D.ui("no_results"), w))
                addAll(links(main, visible, "department-links"))
                for ((number, destination, title) in archives) {
                    add(control(main, number, Component.literal("$title · $number")) {
                        screen.openGuideDocument(destination.document)
                    })
                }
            }
        }
        val key = when (selected) {
            BrandRegistry.GROUP -> "org_group"
            BrandRegistry.HEAVY_INDUSTRIES -> "org_heavy_industries"
            BrandRegistry.IMAGINATION -> "realization"
            BrandRegistry.STELLAR -> "device_harvester"
            BrandRegistry.RESOURCES -> "reserve"
            BrandRegistry.ORBITAL -> "device_anchor"
            else -> "era_infinity"
        }
        if (screen.hasEntry(key)) add(control(main, "civilization-link", D.ui("civilization_reference")) { screen.openCivilization(key) })
        if (selected == BrandRegistry.GROUP) {
            add(control(main, "group-brand-atlas", brandText("atlas"), action = BrandAtlasScreen::open))
            add(control(main, "group-sponsor-wall", Component.translatable("gt_shanhai.sponsor.wall"),
                action = SponsorWallScreen::open))
            val declaration = library.documents[HumanisticDeclarationOpening.DOCUMENT]?.takeIf { it.publiclyReadable }
            if (declaration != null) add(control(main, "group-humanistic-declaration", Component.literal(declaration.title)) {
                screen.openGuideDocument(declaration.id)
            })
            if (screen.returningVisitor && Config.humanisticPrompts()) add(paragraph("group-return",
                EngineeringRecognition.inline(Event.NEXUS_RETURN), w, D.MUTED))
            add(control(main, "group-end-exploration", Component.translatable("gt_shanhai.humanistic.end_exploration"),
                action = screen::endExploration))
        }
    }

    private fun organizationTopology(selected: Brand, w: Int): List<Block> = buildList {
        val wide = w >= 590 * screen.interfaceScale
        val graphWidth = if (wide) (w * .62f).roundToInt() else w
        val center = graphWidth / 2
        val coreWidth = (graphWidth / 5).coerceIn(44, 88)
        val gap = (graphWidth / 12).coerceIn(14, 70)
        val branchWidth = center - coreWidth / 2 - gap
        val side = minOf(28, branchWidth / 3)
        val textWidth = branchWidth - side - 14
        val scale = main.textScale
        val caption = scaleFor(D.CAPTION_SIZE)
        val stacked = textWidth < 56 * screen.interfaceScale
        val colors = departments.map { it.inkArgb() }
        val codes = departments.map { D.fitLabel(font, D.code(it.code), textWidth, caption) }
        val labels = departments.map { wrap(it.label(), if (stacked) branchWidth - 10 else textWidth, scale) }
        val step = lineHeight(scale) + 2
        val line = if (stacked) side + 2 else lineHeight(caption) + 3
        val branchHeight = maxOf(38, line + labels.maxOf { it.size } * step + 12)
        val pitch = branchHeight + (graphWidth / 24).coerceIn(8, 24)
        val rows = (departments.size + 1) / 2
        val motto = D.text("organization.uug.motto")
        val statementWidth = w - graphWidth - 22
        val titleScale = scaleFor(D.headingSize(4))
        val titleStep = lineHeight(titleScale) + 3
        val textStep = lineHeight(scale) + D.TEXT_LEADING
        val title = if (wide) wrap(motto, statementWidth, titleScale) else emptyList()
        val statements = listOf(D.text("archive.statement.1"), D.text("archive.statement.2"))
        val copy = if (wide) statements.map { wrap(it, statementWidth, scale) } else emptyList()
        val copyHeight = title.size * titleStep + 10 + copy.sumOf { it.size * textStep + 8 }
        val graphHeight = maxOf(rows * pitch, copyHeight + 12)
        val core = Action("group-core", BrandRegistry.GROUP.affiliation(), center - coreWidth / 2,
            (graphHeight - coreWidth) / 2, coreWidth, coreWidth) { screen.selectBrand(BrandRegistry.GROUP) }
            .also { it.tooltip = true }
        val nodes = departments.mapIndexed { i, brand ->
            val left = if (i < rows) 0 else graphWidth - branchWidth
            val top = (graphHeight - (rows - 1) * pitch - branchHeight) / 2 + i % rows * pitch
            val label = if (stacked) brand.affiliation() else brand.label()
            Action(brand.id, label, left, top, branchWidth, branchHeight) { screen.selectBrand(brand) }
                .also { it.tooltip = stacked }
        }
        add(Block("topology", graphHeight + 8, nodes.take(rows) + core + nodes.drop(rows)) { g, x, y, mx, my, now ->
            val reduced = screen.reducedMotion()
            val centerY = y + graphHeight / 2
            // Keep each connector in GUI fills. A retained vertex consumer is invalid after a GUI flush.
            for ((i, action) in nodes.withIndex()) {
                val brand = departments[i]
                val ink = colors[i]
                val active = selected == brand
                val left = x + action.left
                val top = y + action.top
                val mid = top + branchHeight / 2
                val reveal = if (reduced) 1f else ((now - graphStart - 100 - i * 35) / 400f).coerceIn(.2f, 1f)
                val from = x + core.left + if (i < rows) 0 else core.width
                val end = left + if (i < rows) action.width else 0
                val bend = (from + end) / 2
                val stroke = D.alpha(ink, reveal * if (active) .95f else .34f + .43f * action.focus.value())
                g.fill(minOf(from, bend), centerY, maxOf(from, bend) + 1, centerY + 1, stroke)
                if (mid != centerY) g.fill(bend, minOf(centerY, mid), bend + 1, maxOf(centerY, mid), stroke)
                g.fill(minOf(bend, end), mid, maxOf(bend, end) + 1, mid + 1, stroke)
                g.fill(end - 1, mid - 1, end + 2, mid + 2, ink)
                main.hover(action, g, x, y, mx, my, now, ink, active, drawLabel = false, flatChrome = true)
                val dy = if (main.isActionPressed(action)) 1 else 0
                val textY = mid - (line + labels[i].size * step) / 2 + dy
                val iconY = if (stacked) textY.toFloat() else mid - side / 2f + dy
                val codeY = if (stacked) textY + (side - lineHeight(caption)) / 2 else textY
                BrandClient.drawAnimated(g, brand, left + 5f, iconY, side.toFloat(), reveal, reveal)
                D.label(g, font, codes[i], left + side + 9, codeY, ink, caption)
                drawLines(g, labels[i], if (stacked) left + 5 else left + side + 9, textY + line, step, D.TEXT, scale)
            }
            val groupSelected = selected == BrandRegistry.GROUP
            main.hover(core, g, x, y, mx, my, now, D.CYAN, groupSelected, drawLabel = false, flatChrome = true)
            val progress = if (reduced) 1f else ((now - graphStart) / 800f).coerceIn(0f, 1f)
            val breathe = if (reduced) 0f else sin((now % 4400L) * (2 * Math.PI / 4400)).toFloat()
            val inset = if (main.isActionPressed(core)) 6f else 3f
            BrandClient.drawAnimated(g, BrandRegistry.GROUP, x + core.left + inset, y + core.top + inset,
                coreWidth - inset * 2f, progress, .96f + .04f * breathe)
            if (wide) {
                val left = x + graphWidth + 22
                var top = y + (graphHeight - copyHeight) / 2
                g.fill(left - 11, top, left - 10, top + copyHeight - 8, D.LINE)
                drawLines(g, title, left, top, titleStep, D.GOLD, titleScale)
                top += title.size * titleStep + 10
                for (lines in copy) {
                    drawLines(g, lines, left, top, textStep, D.BODY, scale)
                    top += lines.size * textStep + 8
                }
            }
        })
        if (!wide) {
            add(heading("manifesto", motto, null, w, D.GOLD))
            statements.forEachIndexed { i, text -> add(paragraph("manifesto-${i + 1}", text, w)) }
        }
    }

    private fun productDepartments(product: Product): Set<Brand> = buildSet {
        BrandRegistry.forMachine(product.itemKey)?.let(::add)
        if (product.manufacturer == EngineeringCatalog.HEAVY_INDUSTRIES) add(BrandRegistry.HEAVY_INDUSTRIES)
    }

    private fun productName(product: Product): Component = ForgeRegistries.ITEMS.getValue(product.itemKey)
        ?.let { Component.translatable(it.descriptionId) } ?: D.code(product.model)

    private fun productEntries(products: List<Product>): List<FacetedSearch.Entry<Product>> {
        val favorites = Config.productFavorites().toSet()
        val recent = Config.productHistory().toSet()
        return products.map { product -> FacetedSearch.Entry(product, buildSet {
            EngineeringCatalog.organization(product.manufacturer).parent?.let { add(Facet("group", it)) }
            productDepartments(product).forEach { add(Facet("department", it.id)) }
            add(Facet("product_category", product.category))
            add(Facet("grade", product.technicalGrade.toString()))
            add(Facet("product", product.model))
            add(Facet("license", product.license))
            add(Facet("revision", product.revisionCode))
            if (product.item in favorites) add(Facet("collection", "favorites"))
            if (product.item in recent) add(Facet("collection", "recent"))
        }) }
    }

    private fun productFacet(key: Facet, products: List<Product>): ArchiveFacets.Candidate = when (key.dimension()) {
        "department" -> {
            val brand = BrandRegistry.find(key.value()) ?: BrandRegistry.GROUP
            ArchiveFacets.Candidate(brand.label().copy().append("  ${brand.code}"), D.ui("department.${brand.id}"),
                brand.inkArgb()) { g, x, y -> BrandClient.draw(g, brand, x.toFloat(), y.toFloat(), 17f) }
        }
        "group" -> ArchiveFacets.Candidate(Component.translatable(EngineeringCatalog.organization(key.value()).textKey),
            D.code(key.value()), D.CYAN) { g, x, y -> BrandClient.draw(g, BrandRegistry.GROUP, x.toFloat(), y.toFloat(), 17f) }
        "product_category" -> {
            val sample = products.firstOrNull { it.category == key.value() }
            val stack = sample?.let { ForgeRegistries.ITEMS.getValue(it.itemKey)?.defaultInstance }
            ArchiveFacets.Candidate(D.text("category.${key.value()}"), sample?.let(::productName),
                icon = stack?.let { item -> { g, x, y -> g.renderItem(item, x, y) } })
        }
        "license" -> ArchiveFacets.Candidate(D.text("license.${key.value()}"))
        "collection" -> ArchiveFacets.Candidate(Component.translatable("gt_shanhai.ukn.product.${key.value()}"))
        else -> ArchiveFacets.Candidate(D.code(key.value()))
    }

    private fun productPreview(product: Product) = ArchiveFacets.Card(
        productName(product), product.model,
        EngineeringTooltip.classification(product), D.text("category.${product.category}"),
        D.text("license.${product.license}"),
        { screen.openProduct(product) }
    )

    private fun <T : Any> filterRows(pane: ArchivePane, model: ArchiveFacets<T>, selected: Set<Facet>,
                               apply: (Set<Facet>) -> Unit): List<Block> = buildList {
        if (model.isEmpty && selected.isEmpty()) return@buildList
        add(control(pane, "filters", ArchiveFacets.text("open", selected.size), selected.isNotEmpty(), icon = "ukn_layers") {
            model.open(selected, apply)
        })
        for (facet in selected) add(control(pane, facet, ArchiveFacets.text("remove", model.describe(facet).name), true) {
            apply(selected - facet)
        })
        if (selected.isNotEmpty()) add(control(pane, "filters-reset", ArchiveFacets.text("clear")) { apply(emptySet()) })
    }

    private fun productIndex(): List<Block> = buildList {
        val w = index.contentWidth
        val query = screen.queries[Page.PRODUCTS.ordinal].trim().lowercase(Locale.ROOT)
        val recent = Config.productHistory()
        val entries = productEntries(screen.products)
        val names = screen.products.associate { it.itemKey to productName(it) }
        val queried = entries.filter { entry ->
            val it = entry.value()
            query.isEmpty() || it.model.lowercase(Locale.ROOT).contains(query) ||
                names.getValue(it.itemKey).string.lowercase(Locale.ROOT).contains(query) || it.itemKey.path.lowercase(Locale.ROOT).contains(query)
        }
        val model = ArchiveFacets(entries, queried, { productFacet(it, screen.products) },
            query.split(' ').filter { it.isNotBlank() }, ::productPreview)
        addAll(filterRows(index, model, productFilters) { productFilters = it; screen.refreshIndex() })
        val sort = Component.translatable("gt_shanhai.ukn.product.sort." + if (sortByName) "name" else "code")
        fun viewLabel(view: CatalogView) = Component.translatable("gt_shanhai.ukn.product.view.${view.name.lowercase(Locale.ROOT)}")
        add(control(index, "catalog-view", viewLabel(catalogView), icon = "ukn_contents") {
            screen.openViewMenu(ArchiveFacets.text("view"), CatalogView.entries.map { view ->
                viewLabel(view) to { catalogView = view; screen.refreshIndex() }
            })
        })
        add(control(index, "catalog-sort", sort, sortByName, icon = "ukn_top") {
            sortByName = !sortByName
            index.jump(0.0)
            screen.refreshIndex()
        })
        val matches = model.search.results(productFilters)
        val visible = when {
            sortByName -> {
                val collator = java.text.Collator.getInstance(Locale.forLanguageTag(
                    Minecraft.getInstance().languageManager.selected.replace('_', '-')))
                matches.sortedWith(compareBy(collator) { names.getValue(it.itemKey).string })
            }
            Facet("collection", "recent") in productFilters -> matches.sortedBy { recent.indexOf(it.item).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE }
            else -> matches.sortedBy { it.model }
        }
        if (visible.isEmpty()) add(paragraph("no-products", D.ui("no_results"), w))
        val engineering = catalogView == CatalogView.ENGINEERING
        val card = catalogView == CatalogView.CARD
        val scale = index.textScale
        val caption = scaleFor(D.CAPTION_SIZE)
        val step = lineHeight(caption) + 2
        val nameHeight = lineHeight(scale) + 3
        val inset = 26
        val textWidth = w - inset - 5
        val pad = if (card) 8 else 4
        for (product in visible) {
            val name = names.getValue(product.itemKey)
            val stack = ForgeRegistries.ITEMS.getValue(product.itemKey)?.defaultInstance
            val code = D.code(product.model)
            val title = D.fitLabel(font, if (engineering) code else name, textWidth, scale)
            val details = buildList {
                add(if (engineering) name else code)
                if (catalogView != CatalogView.COMPACT) {
                    val dept = productDepartments(product).joinToString("/") { it.code }
                    val grade = D.text("category.${product.category}").string + " · " + product.technicalGrade
                    val metadata = if (dept.isBlank()) grade else "$dept · $grade"
                    add(D.code(if (dept.isNotBlank() && font.width(metadata) * caption > textWidth) "$dept\n$grade" else metadata))
                }
                if (engineering || card) add(D.text("license.${product.license}"))
            }
            val labels = details.mapIndexed { i, detail ->
                if (i == 0) listOf(D.fitLabel(font, detail, textWidth, caption)) else wrap(detail, textWidth, caption)
            }
            val rowHeight = pad * 2 + nameHeight + step * labels.sumOf { it.size }
            val action = Action(product.model, name, 0, 0, w, rowHeight) { screen.openProduct(product) }.also {
                it.hint = (if (engineering) code else name).copy().apply {
                    details.forEach { detail -> append("\n").append(detail) }
                }
            }
            val selected = product == screen.product
            val ink = if (product == screen.controller) D.GOLD else screen.accent()
            add(Block(product.model, rowHeight + 2, listOf(action)) { g, x, y, mx, my, now ->
                if (card) g.fill(x, y, x + w, y + rowHeight, D.WELL)
                index.hover(action, g, x, y, mx, my, now, ink, selected, drawLabel = false, flatChrome = true)
                if (selected) g.fill(x, y + 2, x + 2, y + rowHeight - 2, ink)
                val top = y + pad + if (index.isActionPressed(action)) 1 else 0
                if (stack != null) g.renderItem(stack, x + 5, top + 1)
                D.label(g, font, title, x + inset, top, if (selected) ink else D.TEXT, scale)
                var lineTop = top + nameHeight
                for ((i, lines) in labels.withIndex()) {
                    val color = when (i) { 0 -> D.BODY; 2 -> D.GOLD; else -> D.MUTED }
                    drawLines(g, lines, x + inset, lineTop, step, color, caption)
                    lineTop += step * lines.size
                }
            })
        }
    }

    private fun product(): List<Block> = buildList {
        val p = screen.product ?: run {
            add(paragraph("product-empty", D.ui("no_results"), main.contentWidth))
            return@buildList
        }
        val w = main.contentWidth
        val item = ForgeRegistries.ITEMS.getValue(p.itemKey)
        val name = productName(p)
        val emblem = BrandRegistry.markForMachine(p.itemKey) ?: BrandRegistry.HEAVY_INDUSTRIES
        val titleScale = scaleFor(D.headingSize(if (w < 210) 3 else 2))
        val titleStep = lineHeight(titleScale) + 4
        val nameLines = wrap(name, w - 26, titleScale)
        val codeScale = scaleFor(D.CAPTION_SIZE)
        val codeStep = lineHeight(codeScale) + 3
        val codeLines = wrap(EngineeringTooltip.plate(p), w, codeScale)
        val codeTop = maxOf(24, 3 + nameLines.size * titleStep)
        val rule = codeTop + codeLines.size * codeStep + 4
        add(Block("product-plate", rule + 6, emptyList()) { g, x, y, _, _, _ ->
            BrandClient.draw(g, emblem, (x + w - 21).toFloat(), y + 1f, 20f)
            drawLines(g, nameLines, x, y + 2, titleStep, D.TEXT, titleScale)
            drawLines(g, codeLines, x, y + codeTop, codeStep, D.GOLD, codeScale)
            g.fill(x, y + rule, x + w, y + rule + 1, D.LINE)
        })
        val key = p.itemKey.toString()
        val favorites = Config.productFavorites()
        val favorited = key in favorites
        add(control(main, "product-favorite", Component.translatable("gt_shanhai.ukn.product.favorite." +
            if (favorited) "remove" else "add"), favorited, icon = "ukn_favorites") {
            Config.setProductFavorites(if (favorited) favorites - key else (listOf(key) + favorites).take(128))
            Config.SPEC.save()
            screen.refresh()
        })
        val relations = EngineeringCatalog.productRelations(p)
        add(property("classification", "category", EngineeringTooltip.classification(p), w))
        add(property("manufacturer", "manufacturer", Component.translatable(relations.manufacturer.textKey), w))
        val series = Component.translatable(relations.series.textKey).append(" · ${relations.series.code}")
        if (relations.seriesDivision != relations.manufacturer) {
            series.append(" · ").append(Component.translatable(relations.seriesDivision.textKey))
        }
        add(property("series", "series", series, w))
        add(property("license", "license", D.text("license." + p.license), w))
        add(property("part-grade", "tier", D.code(p.technicalGrade.toString()), w))
        if (p == screen.controller) {
            add(heading("parameters", D.ui("parameters"), null, w))
            val spec = StarLifterStructure.specifications()
            add(property("dimension", "dimensions", D.code("${spec.front()} × ${spec.up()} × ${spec.right()}"), w))
            add(property("ring-count", "rings", D.code(StarLifterGeometry.RINGS.size.toString()), w))
            add(property("collection-count", "collectors", D.code(StarLifterGeometry.COLLECTOR_COUNT.toString()), w))
        }
        if (item != null && p != screen.controller) add(property("part-description", "registry", D.code(key), w))
        add(paragraph("product-description", Component.translatable(p.textKey), w))
        if (p != screen.controller) GuideStructureScreen.definition(key)?.let { definition ->
            add(control(main, "product-live-structure", Component.translatable("gt_shanhai.ukn.product.open_structure")) {
                GuideStructureScreen.open(definition)
            })
        }
        val library = GuideResources.library
        val id = GuideId(p.itemKey.namespace, p.itemKey.path)
        val dossiers = library.knowledge.candidates(listOf(ContextKey("item", id), ContextKey("block", id), ContextKey("machine", id)))
            .map { it.destination } + relations.archives.map { GuideDestination(GuideId.parse(it.document)) }
        val entries = dossiers.distinct().mapNotNull { destination ->
            library.preview(destination)?.title?.let { title ->
                Component.literal(title) to { screen.openGuideDocument(destination.document, destination.anchor.orEmpty()) }
            }
        }
        if (entries.isNotEmpty()) add(control(main, "product-dossier", Component.translatable("gt_shanhai.ukn.product.open_archive")) {
            if (entries.size == 1) entries.single().second()
            else screen.openViewMenu(Component.translatable("gt_shanhai.ukn.product.open_archive"), entries)
        })
        val related = relations.related.filter { it in screen.products }
        if (related.isNotEmpty()) {
            add(heading("dependencies", D.ui("related_equipment"), D.code(p.model), w))
            addAll(links(main, related,
                "product-links", true))
        }
        if (p.project == "star_lifter" && screen.hasEntry("device_harvester")) {
            add(control(main, "engineering-reference", D.ui("civilization_reference")) { screen.openCivilization("device_harvester") })
        }
    }

    private fun property(id: String, key: String, value: Component, w: Int): Block {
        val label = Component.translatable("gt_shanhai.ukn.product.field.$key")
        val scale = main.textScale
        val caption = scaleFor(D.CAPTION_SIZE)
        val stacked = w < 130 * screen.interfaceScale
        val column = if (stacked) 3 else minOf((94 * screen.interfaceScale).roundToInt(), w * 2 / 5)
        val labels = wrap(label, if (stacked) w - 6 else column - 5, caption)
        val content = wrap(value, w - column - 3, scale)
        val labelStep = lineHeight(caption) + 2
        val step = lineHeight(scale) + 2
        val valueTop = if (stacked) labels.size * labelStep + 2 else 0
        val h = maxOf(labels.size * labelStep, valueTop + content.size * step) + 7
        val action = Action(id, Component.translatable("gt_shanhai.ukn.copy_value"), 0, 0, w, h) {
            Minecraft.getInstance().keyboardHandler.clipboard = value.string
        }.also { it.tooltip = true }
        return Block(id, h, listOf(action)) { g, x, y, mx, my, now ->
            main.hover(action, g, x, y, mx, my, now, drawLabel = false, flatChrome = true)
            val top = y + 4 + if (main.isActionPressed(action)) 1 else 0
            drawLines(g, labels, x + 3, top, labelStep, D.MUTED, caption)
            drawLines(g, content, x + column, top + valueTop, step, D.TEXT, scale)
            g.fill(x, y + h - 1, x + w, y + h, D.alpha(D.LINE, .5f))
        }
    }

    private fun recordIndex(): List<Block> = buildList {
        add(heading("event-filters", D.ui("event_types"), null, index.contentWidth, D.GOLD))
        val (entries, queried) = recordEntries()
        val terms = screen.queries[Page.RECORDS.ordinal].trim().split(' ').filter { it.isNotBlank() }
        val model = ArchiveFacets(entries, queried, { facet ->
            ArchiveFacets.Candidate(if (facet.dimension() == "event") D.ui("event.${facet.value()}") else D.ui("important"))
        }, terms) { entry ->
            val kind = D.ui("event.${entry.kind.key}")
            ArchiveFacets.Card(kind, entry.sequence.toString(), entry.text,
                D.ui("world_tick", screen.displayNumber(entry.worldTick)), ArchiveFacets.text("local_record"), {
                    searchedRecord = null
                    previewedRecord = entry.sequence
                    screen.openedEvents.add(entry.sequence)
                    screen.follow = false
                    screen.focusRecord(entry.sequence)
                }, D.GOLD)
        }
        addAll(filterRows(index, model, recordFilters) { recordFilters = it; clearRecordLocation(); screen.refresh() })
        if (screen.hasRecordSource && screen.telemetry.ready) {
            add(heading("record-time", D.ui("record_time"), null, index.contentWidth, D.GOLD))
            for (duration in listOf(null, 1200L, 6000L)) {
                val label = recordRangeLabel(duration)
                add(control(index, "record-range:$duration", label, duration == recordRange) {
                    recordRange = duration
                    clearRecordLocation()
                    screen.refresh()
                    main.jump(0.0)
                })
            }
            val visible = model.search.results(recordFilters)
            if (visible.isNotEmpty()) {
                add(control(index, "latest", D.ui("latest")) { screen.focusRecord(visible.first().sequence) })
                add(control(index, "oldest", D.ui("oldest")) {
                    screen.follow = false
                    screen.focusRecord(visible.last().sequence)
                })
            }
        }
    }

    private fun recordEntries(): Pair<List<FacetedSearch.Entry<StellarOperatingHistory.Entry>>, List<FacetedSearch.Entry<StellarOperatingHistory.Entry>>> {
        val query = screen.queries[Page.RECORDS.ordinal].trim().lowercase(Locale.ROOT)
        val minimumTick = recordRange?.let { duration -> screen.events.firstOrNull()?.worldTick?.minus(duration) }
        val entries = screen.events.map { entry -> FacetedSearch.Entry(entry, buildSet {
            add(Facet("event", entry.kind.key))
            if (entry.kind.priority) add(Facet("priority", "important"))
        }) }
        return entries to entries.filter { row ->
            val entry = row.value()
            (minimumTick == null || entry.worldTick >= minimumTick) &&
                (query.isEmpty() || entry.text.string.lowercase(Locale.ROOT).contains(query) ||
                    entry.worldTick.toString().contains(query) || entry.kind.key.contains(query))
        }
    }

    private fun visibleEvents() = FacetedSearch(recordEntries().second).results(recordFilters)

    private fun recordStatus(w: Int, status: Component): List<Block> {
        val titleScale = scaleFor(D.headingSize(2))
        val titleStep = lineHeight(titleScale) + 4
        val scale = scaleFor(D.BODY_SIZE)
        val step = lineHeight(scale) + D.TEXT_LEADING
        val caption = main.textScale
        val subStep = lineHeight(caption) + 3
        val textWidth = minOf(w, (406 * screen.interfaceScale).roundToInt())
        val title = centered(D.text("archive.log"), textWidth, titleScale)
        val scope = centered(D.ui("observation_scope"), textWidth, caption)
        val lines = centered(status, textWidth, scale)
        val size = if (main.height < 180) 20 else 32
        val titleTop = size + 11
        val scopeTop = titleTop + title.size * titleStep + 2
        val heading = scopeTop + scope.size * subStep + 10
        val message = lines.size * step + 5
        val top = ((main.height - heading - message - 16) * .42f).roundToInt().coerceAtLeast(0)
        return listOf(
            Block("record-heading", top + heading, emptyList()) { g, x, y, _, _, _ ->
                val cx = x + w / 2
                val cy = y + top + size / 2
                val gap = size / 2 + 10
                val span = minOf(w / 2, gap + 39)
                g.fill(cx - span, cy, cx - gap, cy + 1, D.DIVIDER)
                g.fill(cx + gap, cy, cx + span, cy + 1, D.DIVIDER)
                StellarResearchVectors.icon(g, "ukn_history", cx - size / 2.0, (y + top).toDouble(), size.toDouble())
                drawCentered(g, title, cx, y + top + titleTop, titleStep, D.TEXT, titleScale)
                drawCentered(g, scope, cx, y + top + scopeTop, subStep, D.MUTED, caption)
            },
            Block("pending", message, emptyList()) { g, x, y, _, _, _ ->
                drawCentered(g, lines, x + w / 2, y, step, D.GOLD, scale)
            }
        )
    }

    private fun records(): List<Block> = buildList {
        val w = main.contentWidth
        val snapshot = screen.telemetry
        if (!screen.hasRecordSource || !snapshot.ready) {
            val status = if (screen.hasRecordSource) D.text("probe.pending") else D.ui("record_disconnected")
            addAll(recordStatus(w, status))
            return@buildList
        }
        add(heading("record-heading", D.text("archive.log"), D.ui("observation_scope"), w, D.GOLD, display = true))
        val milestones = screen.engineeringMilestones()
        if (milestones.isNotEmpty()) {
            add(paragraph("recognition-title", EngineeringRecognition.archiveTitle(), w, D.GOLD))
            milestones.forEach { milestone ->
                val event = milestone.event()
                val lines = EngineeringRecognition.lines(event)
                add(heading(event, lines[0], EngineeringRecognition.archiveTime(milestone.gameTick()), w, D.GOLD))
                add(paragraph("recognition-$event-thanks", lines[1], w))
                add(paragraph("recognition-$event-issuer", lines[2], w, D.MUTED))
                val document = GuideResources.library.documents[HumanisticDeclarationOpening.DOCUMENT]
                if (document?.publiclyReadable == true) {
                    document.headings.firstOrNull { it.anchor == event.chapter() }?.let { chapter ->
                        add(control(main, "recognition-$event-chapter", Component.literal(chapter.title)) {
                            screen.openGuideDocument(document.id, chapter.anchor)
                        })
                    }
                }
            }
        }
        add(metrics(w, snapshot))
        if (snapshot.legacy) add(paragraph("legacy", D.text(if (snapshot.omega) "archive.omega_legacy" else "archive.legacy"), w, D.GOLD))
        val advanced = snapshot.grants().filter { it == Certification.SPATIAL_CONTROL || it == Certification.SINGULARITY_CLASS ||
            it == Certification.OMEGA_CLASS }
        for (grant in advanced) add(paragraph(grant, StellarEngineering.certification(grant), w, D.CYAN))
        val visible = visibleEvents().mapTo(hashSetOf()) { it.sequence }
        val sequences = screen.events.mapTo(hashSetOf()) { it.sequence }
        val located = searchedRecord?.takeIf { it in sequences }
        val preview = previewedRecord?.takeIf { it in sequences }
        if (visible.isEmpty() && located == null && preview == null) add(paragraph("no-events",
            D.ui(if (screen.events.isEmpty()) "record_empty" else "no_results"), w))
        if (eventWidth != w || eventScale != main.textScale) {
            eventWidth = w
            eventScale = main.textScale
            events.clear()
        }
        events.keys.retainAll(sequences)
        for (entry in screen.events) {
            if (entry.sequence != located && entry.sequence != preview && entry.sequence !in visible) continue
            val expanded = entry.sequence in screen.openedEvents
            if (entry.sequence == located) {
                val outside = entry.sequence !in visible
                add(event(entry, w, expanded, if (outside) D.ui("record_search_outside", recordRangeLabel(),
                    ArchiveFacets.text("open", recordFilters.size), screen.queries[Page.RECORDS.ordinal].trim().ifEmpty { "—" })
                else D.ui("record_search_location")))
            } else {
                val existing = events[entry.sequence]
                if (existing != null && existing.expanded == expanded) add(existing.block)
                else {
                    val block = event(entry, w, expanded)
                    events[entry.sequence] = EventLayout(expanded, block)
                    add(block)
                }
            }
        }
    }

    private fun metrics(w: Int, s: StellarEngineeringArchive.Telemetry): Block {
        val columns = when {
            w >= 564 * screen.interfaceScale -> 6
            w >= 282 * screen.interfaceScale -> 3
            else -> 2
        }
        val cell = w / columns
        val scale = main.textScale
        val caption = scaleFor(D.CAPTION_SIZE)
        val step = lineHeight(caption) + 2
        val grants = s.grants()
        val titles = listOf("settled", "research", "operating", "structure", "verified", "authorized")
            .map { wrap(D.ui("metric.$it"), cell - 12, caption) }
        val summaries = listOf("", stage(s.stage), stage(s.operating), mark(Certification.STRUCTURE_CERTIFIED, grants),
            mark(Certification.ENGINEERING_VERIFIED, grants), mark(Certification.STELLAR_AUTHORIZED, grants))
            .map { D.fitLabel(font, D.code(it), cell - 12, scale) }
        val titleTop = 12 + lineHeight(scale)
        val row = titleTop + titles.maxOf { it.size } * step + 6
        val height = row * (titles.size / columns)
        var batches = screen.displayedBatches()
        fun count() = D.fitLabel(font, D.code(screen.displayNumber(batches)), cell - 12, scale)
        var formatted = count()
        return Block("metrics", height + 10, emptyList()) { g, x, y, _, _, _ ->
            val next = screen.displayedBatches()
            if (batches != next) {
                batches = next
                formatted = count()
            }
            g.fill(x, y, x + w, y + height, D.WELL)
            for (i in titles.indices) {
                val ax = x + (i % columns) * cell
                val ay = y + (i / columns) * row
                if (i % columns != 0) g.fill(ax, ay + 6, ax + 1, ay + row - 6, D.LINE)
                val value = if (i == 0) formatted else summaries[i]
                D.label(g, font, value, ax + 6, ay + 7, if (i >= 3) D.GOLD else D.CYAN, scale)
                drawLines(g, titles[i], ax + 6, ay + titleTop, step, D.BODY, caption)
            }
        }
    }

    private fun mark(certification: Certification, grants: Set<Certification>): String =
        D.ui(if (certification in grants) "confirmed" else "pending").string

    private fun stage(value: Int) = when { value < 0 -> "—"; value == 14 -> "Ω"; else -> "T$value" }

    private fun recordRangeLabel(duration: Long? = recordRange) = if (duration == null) D.ui("record_all_ticks")
        else D.ui("record_recent_ticks", screen.displayNumber(duration))

    private fun event(entry: StellarOperatingHistory.Entry, w: Int, expanded: Boolean, location: Component? = null): Block {
        val kind = D.ui("event." + entry.kind.key)
        val tick = D.ui("world_tick", screen.displayNumber(entry.worldTick))
        val ink = when {
            entry.kind == StellarOperatingHistory.Kind.FAULT -> D.ALERT
            entry.kind.priority -> D.GOLD
            else -> D.CYAN
        }
        val scale = main.textScale
        val caption = scaleFor(D.CAPTION_SIZE)
        val line = lineHeight(caption) + 3
        val step = lineHeight(scale) + D.TEXT_LEADING
        val available = w - 38
        val lines = if (expanded) wrap(entry.text, available, scale) else emptyList()
        val summary = if (expanded) null else D.fitLabel(font, entry.payload, available, scale)
        val locationLines = location?.let { wrap(it, available, caption) }.orEmpty()
        val labelTop = 6 + locationLines.size * line
        val tickWidth = ((font.width(tick) * caption).toInt() + 1).coerceAtMost(available)
        val stacked = tickWidth + font.width(kind) * scale + 10 > available
        val label = D.fitLabel(font, kind, if (stacked) available else available - tickWidth - 10, scale)
        val tickLabel = D.fitLabel(font, tick, tickWidth, caption)
        val tickTop = labelTop + if (stacked) step else 0
        val contentTop = labelTop + step + if (stacked) line else 0
        val h = contentTop + step * maxOf(lines.size, 1) + 6
        val action = Action(entry.sequence, entry.text, 0, 0, w, h - 2) {
            if (!screen.openedEvents.add(entry.sequence)) screen.openedEvents.remove(entry.sequence)
            screen.refresh()
        }
        return Block(entry.sequence, h, listOf(action)) { g, x, y, mx, my, now ->
            main.hover(action, g, x, y, mx, my, now, ink, expanded, drawLabel = false, flatChrome = true)
            val speed = if (screen.reducedMotion() || entry.sequence < screen.animationFloor) 1f
                else ((now - screen.animationStart) / 370f).coerceIn(.12f, 1f)
            val top = y + if (main.isActionPressed(action)) 1 else 0
            val mid = top + labelTop + lineHeight(scale) / 2
            g.fill(x + 7, y, x + 8, y + h, D.LINE)
            val art = StellarEngineeringArt.vector(g)
            art.diamond(x + 7.5f, mid.toFloat(), if (entry.kind.priority) 3.5f else 2.5f, D.alpha(ink, speed))
            val ax = x + w - 11f
            val dy = if (expanded) 2f else -2f
            art.line(ax - 3, mid + dy, ax, mid - dy, D.MUTED)
            art.line(ax, mid - dy, ax + 3, mid + dy, D.MUTED)
            val left = x + 17
            drawLines(g, locationLines, left, top + 5, line, D.GOLD, caption)
            D.label(g, font, label, left, top + labelTop, D.alpha(ink, speed), scale)
            D.label(g, font, tickLabel, if (stacked) left else left + available - tickWidth, top + tickTop, D.MUTED, caption)
            if (summary != null) D.label(g, font, summary, left, top + contentTop, D.TEXT, scale)
            else drawLines(g, lines, left, top + contentTop, step, D.TEXT, scale)
        }
    }

    private fun civilizationIndex(): List<Block> = buildList {
        add(heading("civilization-index", D.ui("chapters"), null, index.contentWidth, D.VIOLET))
        val entries = civilizationEntries()
        val model = ArchiveFacets(entries, entries, { facet ->
            val label = when (facet.dimension()) {
                "chapter" -> Component.translatable(screen.chapters.first { it.resource.toString() == facet.value() }.textKey)
                "research" -> Component.translatable(CivilizationArchives.TEXT + "status.${facet.value()}")
                "access" -> if (facet.value() == "public") Component.translatable(CivilizationArchives.TEXT + "status.public")
                    else Component.translatable(CivilizationArchives.TEXT + "gate.${facet.value()}")
                else -> D.code(facet.value())
            }
            ArchiveFacets.Candidate(label)
        }) { (chapter, entry) ->
            val permitted = screen.telemetry.admits(entry)
            val key = chapter.entryKey(entry)
            val gate = Component.translatable(CivilizationArchives.TEXT + "gate.${entry.gate.textKey}")
            ArchiveFacets.Card(
                if (permitted) Component.translatable(key) else D.code(entry.code), entry.code,
                if (permitted) Component.translatable("$key.body") else gate,
                Component.translatable(chapter.textKey),
                if (permitted) ArchiveFacets.text("readable") else ArchiveFacets.text("locked"),
                if (permitted) ({ screen.openChapter(chapter, entry.key, true) }) else null,
                if (permitted) D.VIOLET else D.GOLD
            )
        }
        addAll(filterRows(index, model, civilizationFilters) {
            civilizationFilters = it
            screen.chapterAnchor = null
            screen.refresh()
        })
        val matches = model.search.results(civilizationFilters).groupBy({ it.first }, { it.second })
        if (matches.isEmpty()) add(paragraph("no-chapters", D.ui("no_results"), index.contentWidth))
        for (candidate in screen.chapters) {
            val visible = matches[candidate] ?: continue
            val selected = candidate == screen.chapter
            add(control(index, candidate.resource, Component.translatable(candidate.textKey), selected) {
                screen.openChapter(candidate, fromIndex = true)
            })
            if (selected) for (entry in visible) {
                val title = if (screen.telemetry.admits(entry)) Component.translatable(candidate.entryKey(entry)) else D.code(entry.code)
                add(control(index, entry.key, title, inset = 16) { screen.openChapter(candidate, entry.key, true) })
            }
        }
    }

    private fun civilizationEntries() = screen.chapters.flatMap { chapter -> chapter.entries.map { entry ->
        FacetedSearch.Entry(chapter to entry, setOf(Facet("chapter", chapter.resource.toString()), Facet("source", chapter.resource.namespace),
            Facet("research", entry.status.textKey), Facet("access", entry.gate.textKey)))
    } }

    private fun civilization(): List<Block> = buildList {
        val w = main.contentWidth
        val c = screen.chapter ?: run {
            add(paragraph("no-civilization-entries", D.ui("no_results"), w))
            return@buildList
        }
        val theme = when (c.resource.path.substringAfterLast('/')) {
            "02_eras.json", "08_frontier.json" -> D.VIOLET
            "06_protocols.json", "07_engineering.json" -> D.GOLD
            "03_history.json", "05_organizations.json" -> D.CYAN
            else -> 0xff9bb7fe.toInt()
        }
        add(heading("chapter", Component.translatable(c.textKey), D.ui("reading_progress"), w, theme, display = true) { g, x, y ->
            g.fill(x, y, x + w, y + 2, D.LINE)
            g.fill(x, y, x + (w * main.progress).toInt(), y + 2, theme)
        })
        add(paragraph("legacy-context", Component.translatable(CivilizationArchives.TEXT + "legacy_context"), w, D.MUTED))
        val worldview = ArchiveGuidePage.WORLDVIEW_INDEX
        if (GuideResources.library.documents[worldview]?.publiclyReadable == true) {
            add(control(main, "mainline-archive", Component.translatable(CivilizationArchives.TEXT + "open_mainline")) {
                screen.openGuideDocument(worldview, "overview")
            })
        }
        val visual = when (c.resource.path.substringAfterLast('/')) {
            "01_overview.json" -> "scope"
            "02_eras.json", "03_history.json" -> "evolution"
            "04_theories.json" -> "theories"
            "05_organizations.json" -> "organizations"
            "06_protocols.json" -> "entities"
            "07_engineering.json", "08_frontier.json" -> "process"
            else -> null
        }
        val entries = if (civilizationFilters.isEmpty()) c.entries else {
            val matching = FacetedSearch(civilizationEntries()).results(civilizationFilters)
                .filter { it.first == c }.mapTo(hashSetOf()) { it.second.key }
            c.entries.filter { it.key in matching || it.key == screen.chapterAnchor }
        }
        if (entries.isEmpty()) add(paragraph("no-civilization-entries", D.ui("no_results"), w))
        val readable = entries.filter(screen.telemetry::admits)
        val eraChapter = c.resource.path.substringAfterLast('/') == "02_eras.json"
        val eras = if (eraChapter) entries.filter { it.key.startsWith("era_") } else emptyList()
        if (eras.isNotEmpty()) {
            add(heading("diagram-heading", D.ui("diagram.evolution"), null, w, theme))
            add(CivilizationVisuals.timeline(main, font, c, eras, screen.telemetry::admits))
        } else if (visual != null && !eraChapter) {
            val targets = when (visual) {
                "scope" -> listOf("civilization", "realization").filter { key -> readable.any { it.key == key } }
                "evolution" -> readable.map { it.key }.filter { it != "scale" }
                "entities" -> readable.map { it.key }
                else -> readable.take(8).map { it.key }
            }
            if (targets.isNotEmpty()) {
                if (targets.size > 1) add(heading("diagram-heading", D.ui("diagram.$visual"), null, w, theme))
                addAll(civilizationDiagram(c, targets, visual, theme))
            }
        }
        for (entry in entries) {
            val permitted = screen.telemetry.admits(entry)
            val key = c.entryKey(entry)
            val entryTheme = when (entry.key) {
                "era_atomic", "era_interstellar" -> D.CYAN
                "era_hypermatter", "era_miracle" -> D.GOLD
                "era_infinity" -> 0xffc6b3ff.toInt()
                else -> theme
            }
            if (!permitted) {
                add(heading(entry.key, D.code(entry.code), null, w, D.MUTED))
                add(paragraph("gate-" + entry.key, Component.translatable(CivilizationArchives.TEXT + "gate." + entry.gate.textKey), w))
                continue
            }
            add(heading(entry.key, Component.translatable(key), Component.translatable(CivilizationArchives.TEXT + "record",
                entry.code, Component.translatable(CivilizationArchives.TEXT + "status." + entry.status.textKey)), w, entryTheme))
            for ((i, para) in Component.translatable("$key.body").string.split("\n\n").withIndex()) {
                add(paragraph(entry.key + "-p" + i, D.code(para), w))
            }
            when (entry.key) {
                "scale" -> add(CivilizationVisuals.scale(main, font, listOf("planetary", "stellar_system", "galactic",
                    "galaxy_group", "universe", "multiverse", "superuniverse"), theme, civilizationScale))
                "civilization" -> {
                    add(heading("scope-levels", D.ui("diagram.scope"), null, w, theme))
                    add(CivilizationVisuals.scale(main, font, listOf("universe", "multiverse", "superuniverse"),
                        theme, civilizationScale))
                    add(heading("entity-relations", D.ui("diagram.entities"), null, w, theme))
                    add(CivilizationVisuals.relationships(main, font, theme, civilizationEntities))
                }
                "realization" -> {
                    add(heading("realization-flow", D.ui("diagram.realization"), null, w, theme))
                    add(sequence("realization-steps", listOf("description", "verification", "adaptation",
                        "isolated_experiment", "realization", "stability"), theme))
                }
            }
            if (entry.key == "device_harvester") {
                screen.controller?.let { product ->
                    add(control(main, "product-reference", D.code(product.model)) { screen.openProduct(product) })
                }
            }
            if (entry.key in listOf("civilization", "era_fantasia", "realization", "org_group")) {
                val reference = if (entry.key == "org_group") "org_heavy_industries" else if (entry.key == "realization") "tut" else "era_infinity"
                if (screen.hasEntry(reference)) add(control(main, "crossref-" + entry.key, D.ui("civilization_reference")) {
                    screen.openCivilization(reference)
                })
            }
        }
    }

    private fun civilizationDiagram(c: CivilizationArchives.Chapter, keys: List<String>, kind: String, ink: Int): List<Block> {
        val w = main.contentWidth
        val nodes = keys.mapNotNull { key -> c.entries.firstOrNull { it.key == key && screen.telemetry.admits(it) } }
        if (nodes.isEmpty()) return emptyList()
        if (nodes.size == 1) {
            val node = nodes.single()
            return listOf(control(main, "diagram-" + node.key, D.ui("diagram.$kind")) { main.jumpTo(node.key) })
        }
        val labels = nodes.map { Component.translatable(c.entryKey(it)) }
        val scale = main.textScale
        val columns = (w / (120 * screen.interfaceScale)).toInt().coerceIn(1, minOf(nodes.size, 4))
        val cell = w / columns
        val lines = labels.map { centered(it, cell - 24, scale) }
        val step = lineHeight(scale) + 3
        val rowHeight = lines.maxOf { it.size } * step + 24
        val linear = kind == "evolution" || kind == "process"
        val actions = nodes.mapIndexed { i, node ->
            val row = i / columns
            val column = if (linear && row % 2 == 1) columns - 1 - i % columns else i % columns
            Action("diagram-" + node.key, labels[i], column * cell + 7, row * rowHeight + 7, cell - 14, rowHeight - 14) {
                main.jumpTo(node.key)
            }
        }
        val height = ((nodes.size + columns - 1) / columns) * rowHeight
        return listOf(Block("diagram", height + 8, actions) { g, x, y, mx, my, now ->
            val art = StellarEngineeringArt.vector(g)
            val alpha = if (screen.reducedMotion()) .37f else (.38 + .07 * sin(now % 8000L * Math.PI / 4000)).toFloat()
            for (i in 1 until actions.size) {
                val a = actions[if (linear) i - 1 else (i - 1) / 2]
                val b = actions[i]
                art.line(x + a.left + a.width / 2f, y + a.top + a.height / 2f,
                    x + b.left + b.width / 2f, y + b.top + b.height / 2f, D.alpha(ink, alpha))
            }
            for ((i, action) in actions.withIndex()) {
                val left = x + action.left
                val top = y + action.top
                g.fill(left, top, left + action.width, top + action.height, D.HEADER)
                main.hover(action, g, x, y, mx, my, now, ink, drawLabel = false, flatChrome = true)
                val shift = if (main.isActionPressed(action)) 1 else 0
                val textTop = top + (action.height - lines[i].size * step) / 2 + shift + 1
                drawCentered(g, lines[i], left + action.width / 2, textTop, step, if (main.isActionFocused(action)) ink else D.TEXT, scale)
            }
        })
    }

    private fun sequence(id: String, keys: List<String>, ink: Int): Block {
        val w = main.contentWidth
        val columns = (w / (96 * screen.interfaceScale)).toInt().coerceIn(1, keys.size)
        val cell = w / columns
        val scale = main.textScale
        val lines = keys.map { centered(D.ui("flow.$it"), cell - 14, scale) }
        val step = lineHeight(scale) + 3
        val stride = 31 + lines.maxOf { it.size } * step
        val h = (keys.size + columns - 1) / columns * stride
        return Block(id, h + 9, emptyList()) { g, x, y, _, _, _ ->
            val art = StellarEngineeringArt.vector(g)
            val edge = D.alpha(ink, .5f)
            for (i in lines.indices) {
                val px = x + i % columns * cell + cell / 2f
                val py = y + i / columns * stride + 11f
                if (i % columns > 0) art.line(px - cell, py, px, py, edge)
                else if (i > 0) {
                    val right = x + columns * cell - 2f
                    art.line(right - cell / 2f + 2, py - stride, right, py - stride, edge)
                    art.line(right, py - stride, right, py - 7, edge)
                    art.line(right, py - 7, px, py - 7, edge)
                    art.line(px, py - 7, px, py, edge)
                }
                art.diamond(px, py, if (i == 0 || i == lines.lastIndex) 3.75f else 2.65f, ink)
            }
            // Text changes the active buffer, so finish every connector before drawing any label.
            for ((i, label) in lines.withIndex()) {
                drawCentered(g, label, x + i % columns * cell + cell / 2, y + i / columns * stride + 21, step, D.TEXT, scale)
            }
        }
    }

    private fun links(pane: ArchivePane, values: List<Product>, id: String, relationship: Boolean = false): List<Block> {
        val w = pane.contentWidth
        val columns = (w / (150 * screen.interfaceScale)).toInt().coerceIn(1, 5)
        val cell = w / columns
        val scale = pane.textScale
        val caption = scaleFor(D.CAPTION_SIZE)
        val codeTop = lineHeight(scale) + 8
        val height = codeTop + lineHeight(caption) + 6
        val offset = if (relationship) 7 else 0
        return values.chunked(columns).mapIndexed { row, links ->
            val names = links.map(::productName)
            val actions = links.mapIndexed { i, product ->
                val label = names[i].copy().append("  ·  ").append(product.model)
                Action(product.model, label, i * cell, offset, cell - 3, height) { screen.openProduct(product) }
                    .also { it.tooltip = true }
            }
            val titles = names.map { D.fitLabel(font, it, cell - 15, scale) }
            val codes = links.map { D.fitLabel(font, D.code(it.model), cell - 15, caption) }
            Block("$id-$row", height + offset + 3, actions) { g, x, y, mx, my, now ->
                if (relationship) {
                    val end = x + actions.last().left + 6
                    g.fill(x, y + 2, end + 1, y + 3, D.LINE)
                }
                for ((i, action) in actions.withIndex()) {
                    pane.hover(action, g, x, y, mx, my, now, drawLabel = false, flatChrome = true)
                    val left = x + action.left + 6
                    val top = y + action.top + if (pane.isActionPressed(action)) 1 else 0
                    if (relationship) g.fill(left, y + 2, left + 1, y + offset, D.CYAN)
                    D.label(g, font, titles[i], left, top + 5, D.TEXT, scale)
                    D.label(g, font, codes[i], left, top + codeTop, D.MUTED, caption)
                }
            }
        }
    }

    private fun control(pane: ArchivePane, id: Any, text: Component, selected: Boolean = false,
                        inset: Int = 0, icon: String? = null, action: () -> Unit): Block {
        val scale = pane.textScale
        val height = maxOf(D.CONTROL, lineHeight(scale) + 11)
        val iconSide = if (icon == null) 0 else lineHeight(scale) + 2
        val labelX = 7 + inset + if (iconSide > 0) iconSide + 5 else 0
        val link = pane === main && icon == null
        val width = pane.contentWidth - labelX - if (link) 16 else 6
        val fitted = D.fitLabel(font, text, width, scale)
        val item = Action(id, text, 0, 0, pane.contentWidth, height, action).also {
            it.tooltip = font.width(text) * scale > width
        }
        val end = labelX + (font.width(fitted) * scale).roundToInt() + 6
        return Block(id, height + 2, listOf(item)) { g, x, y, mx, my, now ->
            val ink = screen.accent()
            pane.hover(item, g, x, y, mx, my, now, ink, selected, drawLabel = false, flatChrome = true)
            val shift = if (pane.isActionPressed(item)) 1 else 0
            if (selected) g.fill(x, y + 3, x + 2, y + height - 3, ink)
            if (inset > 0) g.fill(x + inset / 2, y, x + inset / 2 + 1, y + height + 2, D.LINE)
            if (icon != null) StellarResearchVectors.icon(g, icon, x + 7.0, y + (height - iconSide) / 2.0 + shift, iconSide.toDouble())
            val color = when {
                selected || link || pane.isActionFocused(item) -> ink
                inset > 0 -> D.BODY
                else -> D.TEXT
            }
            D.label(g, font, fitted, x + labelX, y + (height - lineHeight(scale)) / 2 + shift, color, scale)
            if (link) {
                val ax = x + end.toFloat()
                val ay = y + height / 2f + shift
                val art = StellarEngineeringArt.vector(g)
                art.line(ax, ay - 2, ax + 2, ay, ink)
                art.line(ax + 2, ay, ax, ay + 2, ink)
            }
        }
    }

    private fun scaleFor(size: Float) = size * screen.interfaceScale / font.lineHeight
    private fun lineHeight(scale: Float) = (font.lineHeight * scale).roundToInt()
    private fun wrap(text: Component, w: Int, scale: Float) = font.split(text, (w / scale).toInt().coerceAtLeast(1))

    private fun drawLines(g: GuiGraphics, lines: List<FormattedCharSequence>, x: Int, y: Int, step: Int, ink: Int, scale: Float) {
        for ((i, line) in lines.withIndex()) D.label(g, font, line, x, y + i * step, ink, scale)
    }

    private fun centered(text: Component, width: Int, scale: Float) =
        wrap(text, width, scale).map { it to (font.width(it) * scale / 2).roundToInt() }

    private fun drawCentered(g: GuiGraphics, lines: List<Pair<FormattedCharSequence, Int>>, cx: Int, y: Int,
                             step: Int, ink: Int, scale: Float) {
        for ((i, line) in lines.withIndex()) D.label(g, font, line.first, cx - line.second, y + i * step, ink, scale)
    }

    private fun heading(id: Any, primary: Component, secondary: Component?, w: Int, ink: Int = D.CYAN,
                        display: Boolean = false, extra: ((GuiGraphics, Int, Int) -> Unit)? = null): Block {
        val scale = scaleFor(D.headingSize(if (display) 2 else 4))
        val small = scaleFor(D.CAPTION_SIZE)
        val lines = wrap(primary, w, scale)
        val caption = secondary?.let { wrap(it, w, small) }.orEmpty()
        val step = lineHeight(scale) + 4
        val subStep = lineHeight(small) + 3
        val top = if (display) 2 else 6
        val subTop = top + lines.size * step
        val bottom = subTop + caption.size * subStep
        return Block(id, bottom + if (extra == null) 7 else 12, emptyList()) { g, x, y, _, _, _ ->
            drawLines(g, lines, x, y + top, step, if (display) D.TEXT else ink, scale)
            drawLines(g, caption, x, y + subTop, subStep, if (display) ink else D.MUTED, small)
            extra?.invoke(g, x, y + bottom + 1)
        }
    }

    private fun paragraph(id: Any, text: Component, w: Int, ink: Int = D.BODY): Block {
        val scale = scaleFor(if (ink == D.MUTED) D.NAV_SIZE else D.BODY_SIZE)
        val step = lineHeight(scale) + D.TEXT_LEADING
        val lines = wrap(text, w, scale)
        return Block(id, lines.size * step + 8, emptyList()) { g, x, y, _, _, _ ->
            drawLines(g, lines, x, y + 2, step, ink, scale)
        }
    }

    private fun Brand.inkArgb(): Int = 0xff000000.toInt() or highlight
}
