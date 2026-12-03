package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.branding.BrandAtlasScreen
import com.dishanhai.gt_shanhai.client.branding.brandText
import com.dishanhai.gt_shanhai.client.guide.GuideResources
import com.dishanhai.gt_shanhai.client.guide.GuideStructureScreen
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
import net.minecraftforge.registries.ForgeRegistries
import java.util.Locale
import kotlin.math.sin
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchivePane.Action
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchivePane.Block
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarEngineeringArchive.Page

internal class ArchivePages(private val screen: StellarEngineeringArchive) {
    private val font get() = screen.archiveFont
    private val main get() = screen.main
    private val index get() = screen.index
    private val events = mutableMapOf<Long, Block>()
    private val graphStart = D.now()
    private var eventWidth = -1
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
    private var previewedCivilization: String? = null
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
        add(heading("group-heading", D.ui("organization_map"), D.code(BrandRegistry.GROUP.en), w, D.BLUE))
        val viewWidth = w / GroupView.entries.size
        val views = GroupView.entries.mapIndexed { i, view ->
            Action("group-view-$view", D.ui("group_view.${view.name.lowercase(Locale.ROOT)}"),
                i * viewWidth, 0, viewWidth - 4, 24) {
                groupView = view
                screen.refresh()
            }
        }
        add(Block("group-views", 32, views) { g, x, y, mx, my, now ->
            for ((i, view) in views.withIndex()) main.hover(view, g, x, y, mx, my, now, D.BLUE,
                GroupView.entries[i] == groupView, flatChrome = true)
        })
        if (selected == BrandRegistry.GROUP) {
            add(control(main, "group-brand-atlas", brandText("atlas"), action = BrandAtlasScreen::open))
            val declaration = GuideResources.library.documents[HumanisticDeclarationOpening.DOCUMENT]
                ?.takeIf { it.publiclyReadable }
            if (declaration != null) add(control(main, "group-humanistic-declaration", Component.literal(declaration.title)) {
                screen.openGuideDocument(declaration.id)
            })
            if (screen.returningVisitor && Config.humanisticPrompts()) add(paragraph("group-return",
                EngineeringRecognition.inline(Event.NEXUS_RETURN), w, D.MUTED))
            add(control(main, "group-end-exploration", Component.translatable("gt_shanhai.humanistic.end_exploration"),
                action = screen::endExploration))
        }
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
                    add(control(main, "prerequisite:${document.id}:$destination", D.code("↳ $title")) {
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
    }

    private fun organizationTopology(selected: Brand, w: Int): List<Block> = buildList {
        val wide = w >= 540
        val graphWidth = if (wide) (w * .68).toInt() else w
        val graphHeight = if (wide) (main.height - 136).coerceIn(174, 304) else 142
        val branchHeight = if (wide) 36 else 28
        val coreWidth = if (wide) 84 else 52
        val branchWidth = ((graphWidth - coreWidth) / 2 - 19).coerceIn(25, 158)
        val center = graphWidth / 2
        val core = Action("group-core", BrandRegistry.GROUP.affiliation(), center - coreWidth / 2,
            graphHeight / 2 - coreWidth / 2, coreWidth, coreWidth) { screen.selectBrand(BrandRegistry.GROUP) }
        val nodes = departments.mapIndexed { i, brand ->
            val name = if (branchWidth >= 104) brand.affiliation() else D.code(brand.code)
            Action(brand.id, name, if (i < 3) 4 else graphWidth - branchWidth - 4,
                graphHeight * (i % 3 * 2 + 1) / 6 - branchHeight / 2, branchWidth, branchHeight) { screen.selectBrand(brand) }
        }
        val statements = if (!wide) emptyList() else listOf(D.text("archive.statement.1"), D.text("archive.statement.2"))
            .map { font.split(it, w - graphWidth - 25) }
        val motto = D.text("organization.uug.motto")
        add(Block("topology", graphHeight + 9, nodes.take(3) + core + nodes.drop(3)) { g, x, y, mx, my, now ->
            D.box(g, x, y, graphWidth, graphHeight, D.WELL)
            val art = StellarEngineeringArt.vector(g)
            val within = mx in x until x + graphWidth && my in y until y + graphHeight && !screen.reducedMotion()
            val gridX = if (within) ((mx - x - center) * 6f / graphWidth).toInt() else 0
            val gridY = if (within) ((my - y - graphHeight / 2) * 6f / graphHeight).toInt() else 0
            val grid = D.alpha(D.BLUE, .08f)
            for (u in x + 16 + gridX until x + graphWidth - 8 step 32) g.fill(u, y + 8, u + 1, y + graphHeight - 8, grid)
            for (v in y + 16 + gridY until y + graphHeight - 8 step 32) g.fill(x + 8, v, x + graphWidth - 8, v + 1, grid)
            for ((i, action) in nodes.withIndex()) {
                val brand = departments[i]
                val ink = brand.inkArgb()
                val reveal = if (screen.reducedMotion()) 1f else ((now - graphStart - 250 - i * 43) / 480f).coerceIn(0f, 1f)
                val fromX = x + center
                val fromY = y + graphHeight / 2
                val targetX = x + action.left + if (i < 3) action.width else 0
                val targetY = y + action.top + action.height / 2
                val hinge = (fromX + targetX) / 2f
                val strength = if (selected == brand) .90f else .22f + action.focus.value() * .50f
                art.line(fromX.toFloat(), fromY.toFloat(), hinge, fromY.toFloat(), D.alpha(ink, strength * reveal))
                art.line(hinge, fromY.toFloat(), hinge, fromY + (targetY - fromY) * reveal, D.alpha(ink, strength * reveal))
                art.line(hinge, targetY.toFloat(), hinge + (targetX - hinge) * reveal, targetY.toFloat(), D.alpha(ink, strength * reveal))
                art.diamond(targetX.toFloat(), targetY.toFloat(), if (selected == brand) 2.4f else 1.5f, D.alpha(ink, reveal))
            }
            for ((i, action) in nodes.withIndex()) {
                val brand = departments[i]
                val ink = brand.inkArgb()
                val ax = x + action.left
                val ay = y + action.top
                main.hover(action, g, x, y, mx, my, now, ink, selected == brand, false)
                val reveal = if (screen.reducedMotion()) 1f else ((now - graphStart - 300 - i * 48) / 420f).coerceIn(.2f, 1f)
                D.box(g, ax, ay, action.width, action.height, D.alpha(ink,
                    reveal * (.07f + .15f * action.focus.value() + (if (selected == brand) .12f else 0f) +
                        (if (main.isActionPressed(action)) .12f else 0f))),
                    if (main.isActionFocused(action) || selected == brand) D.alpha(ink, .82f) else 0)
                val side = minOf(23, action.width / 3)
                BrandClient.drawAnimated(g, brand, ax + 4f, ay + (action.height - side) / 2f, side.toFloat(), reveal, reveal)
                D.label(g, font, D.code(brand.code), ax + side + 7, ay + if (action.width >= 104) 5 else (action.height - 8) / 2,
                    action.width - side - 9, D.alpha(ink, reveal))
                if (action.width >= 104) D.label(g, font, brand.label(), ax + side + 7, ay + 17, action.width - side - 9, D.TEXT)
            }
            main.hover(core, g, x, y, mx, my, now, D.CYAN, selected == BrandRegistry.GROUP, false)
            D.box(g, x + core.left, y + core.top, core.width, core.height, D.HEADER,
                if (main.isActionFocused(core) || selected == BrandRegistry.GROUP) D.CYAN else D.LINE, 11f)
            val size = coreWidth - 11f
            val progress = if (screen.reducedMotion()) 1f else ((now - graphStart) / 800f).coerceIn(0f, 1f)
            val breathe = if (screen.reducedMotion()) 0f else sin((now % 4400L) * (2 * Math.PI / 4400)).toFloat()
            BrandClient.drawAnimated(g, BrandRegistry.GROUP, x + core.left + 5.5f, y + core.top + 5.5f,
                size, progress, .96f + .04f * breathe)
            if (wide) {
                val ax = x + graphWidth + 12
                val sw = w - graphWidth - 12
                g.fill(ax + 2, y + 16, ax + 3, y + graphHeight - 16, D.LINE)
                g.fill(ax + 12, y + 16, ax + 39, y + 18, D.GOLD)
                D.label(g, font, motto, ax + 12, y + 28, sw - 23, D.GOLD)
                var ry = y + 47
                for (lines in statements) {
                    for (line in lines) {
                        g.drawString(font, line, ax + 12, ry, D.BODY, false)
                        ry += D.LEADING
                    }
                    ry += 9
                }
            }
        })
        if (!wide) {
            add(heading("manifesto", motto, null, w, D.GOLD))
            add(paragraph("manifesto-1", D.text("archive.statement.1"), w))
            add(paragraph("manifesto-2", D.text("archive.statement.2"), w))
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
        add(control(pane, "filters", ArchiveFacets.text("open", selected.size), selected.isNotEmpty()) {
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
        val queried = entries.filter { entry ->
            val it = entry.value()
            query.isEmpty() || it.model.lowercase(Locale.ROOT).contains(query) ||
                productName(it).string.lowercase(Locale.ROOT).contains(query) || it.itemKey.path.lowercase(Locale.ROOT).contains(query)
        }
        val model = ArchiveFacets(entries, queried, { productFacet(it, screen.products) },
            query.split(' ').filter { it.isNotBlank() }, ::productPreview)
        addAll(filterRows(index, model, productFilters) { productFilters = it; screen.refreshIndex() })
        val sort = Component.translatable("gt_shanhai.ukn.product.sort." + if (sortByName) "name" else "code")
        fun viewLabel(view: CatalogView) = Component.translatable("gt_shanhai.ukn.product.view.${view.name.lowercase(Locale.ROOT)}")
        add(control(index, "catalog-view", viewLabel(catalogView)) {
            screen.openViewMenu(ArchiveFacets.text("view"), CatalogView.entries.map { view ->
                viewLabel(view) to { catalogView = view; screen.refreshIndex() }
            })
        })
        add(control(index, "catalog-sort", sort, sortByName) {
            sortByName = !sortByName
            index.jump(0.0)
            screen.refreshIndex()
        })
        val matches = model.search.results(productFilters)
        val visible = when {
            sortByName -> {
                val collator = java.text.Collator.getInstance(Locale.forLanguageTag(
                    Minecraft.getInstance().languageManager.selected.replace('_', '-')))
                matches.sortedWith(compareBy(collator) { productName(it).string })
            }
            Facet("collection", "recent") in productFilters -> matches.sortedBy { recent.indexOf(it.item).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE }
            else -> matches.sortedBy { it.model }
        }
        if (visible.isEmpty()) add(paragraph("no-products", D.ui("no_results"), w))
        for (product in visible) {
            val name = productName(product)
            val stack = ForgeRegistries.ITEMS.getValue(product.itemKey)?.defaultInstance
            val rowHeight = when (catalogView) { CatalogView.COMPACT -> 23; CatalogView.ENGINEERING -> 45; CatalogView.CARD -> 52; else -> 34 }
            val action = Action(product.model, name, 0, 0, w, rowHeight - 2) { screen.openProduct(product) }.also { it.tooltip = true }
            val selected = product == screen.product
            val dept = productDepartments(product).joinToString(" / ") { it.code }
            val descriptor = Component.literal(listOf(dept, D.text("category.${product.category}").string,
                product.technicalGrade.toString()).filter { it.isNotBlank() }.joinToString("  ·  "))
            add(Block(product.model, rowHeight, listOf(action)) { g, x, y, mx, my, now ->
                val ink = if (product == screen.controller) D.GOLD else D.CYAN
                if (catalogView == CatalogView.CARD) D.box(g, x, y, w, rowHeight - 2, D.WELL)
                index.hover(action, g, x, y, mx, my, now, ink, selected, drawLabel = false, flatChrome = true)
                if (selected) g.fill(x, y + 2, x + 1, y + rowHeight - 4, ink)
                if (stack != null) g.renderItem(stack, x + 4, y + 5)
                val engineering = catalogView == CatalogView.ENGINEERING
                D.label(g, font, if (engineering) D.code(product.model) else name, x + 25, y + 3, w - 29, if (selected) ink else D.TEXT)
                D.label(g, font, if (engineering) name else D.code(product.model), x + 25, y + 14, w - 29, D.MUTED, .87f)
                if (catalogView != CatalogView.COMPACT) D.label(g, font, descriptor, x + 25, y + 24, w - 29, D.MUTED, .85f)
                if (engineering || catalogView == CatalogView.CARD) D.label(g, font, D.text("license.${product.license}"),
                    x + 25, y + 35, w - 29, D.GOLD, .85f)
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
        val nameLines = font.split(name, (w * .75f).toInt().coerceAtLeast(1))
        add(Block("product-plate", 34 + D.LEADING * nameLines.size, emptyList()) { g, x, y, _, _, _ ->
            val emblem = BrandRegistry.markForMachine(p.itemKey) ?: BrandRegistry.HEAVY_INDUSTRIES
            BrandClient.draw(g, emblem, (x + w - 21).toFloat(), y + 1f, 20f)
            for ((i, line) in nameLines.withIndex()) g.drawString(font, line, x, y + 2 + D.LEADING * i, D.TEXT, false)
            D.label(g, font, EngineeringTooltip.plate(p), x, y + 7 + D.LEADING * nameLines.size, w, D.GOLD)
            g.fill(x, y + 25 + D.LEADING * nameLines.size, x + w, y + 26 + D.LEADING * nameLines.size, D.LINE)
        })
        val key = p.itemKey.toString()
        val favorites = Config.productFavorites()
        val favorited = key in favorites
        add(control(main, "product-favorite", Component.translatable("gt_shanhai.ukn.product.favorite." +
            if (favorited) "remove" else "add"), favorited) {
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
        val column = minOf(font.width(label) + 9, w * 2 / 5)
        val content = font.split(value, (w - column - 4).coerceAtLeast(1))
        val h = maxOf(17, content.size * 10 + 6)
        val action = Action(id, Component.translatable("gt_shanhai.ukn.copy_value"), 0, 0, w, h) {
            Minecraft.getInstance().keyboardHandler.clipboard = value.string
        }.also { it.tooltip = true }
        return Block(id, h, listOf(action)) { g, x, y, mx, my, now ->
            main.hover(action, g, x, y, mx, my, now, drawLabel = false, flatChrome = true)
            D.label(g, font, label, x + 2, y + 4, column - 3, D.MUTED, .9f)
            content.forEachIndexed { i, line -> g.drawString(font, line, x + column, y + 4 + 10 * i, D.TEXT, false) }
            g.fill(x, y + h - 1, x + w, y + h, D.alpha(D.LINE, .54f))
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
                    screen.refresh()
                    main.jumpTo(entry.sequence)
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
            val visible = visibleEvents()
            if (visible.isNotEmpty()) {
                add(control(index, "latest", D.ui("latest")) { main.jumpTo(visible.first().sequence) })
                add(control(index, "oldest", D.ui("oldest")) {
                    screen.follow = false
                    main.jumpTo(visible.last().sequence)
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

    private fun records(): List<Block> = buildList {
        val w = main.contentWidth
        val snapshot = screen.telemetry
        add(heading("record-heading", D.text("archive.log"), D.ui("observation_scope"), w, D.GOLD))
        if (!screen.hasRecordSource || !snapshot.ready) {
            val status = if (screen.hasRecordSource) D.text("probe.pending") else D.ui("record_disconnected")
            add(paragraph("pending", status, minOf(w, 320), D.GOLD))
            return@buildList
        }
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
        val located = searchedRecord?.takeIf { key -> screen.events.any { it.sequence == key } }
        val preview = previewedRecord?.takeIf { key -> screen.events.any { it.sequence == key } }
        if (visible.isEmpty() && located == null && preview == null) add(paragraph("no-events",
            D.ui(if (screen.events.isEmpty()) "record_empty" else "no_results"), w))
        if (eventWidth != w) {
            eventWidth = w
            events.clear()
        }
        events.keys.retainAll(screen.events.map { it.sequence }.toSet())
        for (entry in screen.events.filter { it.sequence == located || it.sequence == preview || it.sequence in visible }) {
            val expanded = entry.sequence in screen.openedEvents
            if (entry.sequence == located) {
                val outside = entry.sequence !in visible
                add(event(entry, w, expanded, if (outside) D.ui("record_search_outside", recordRangeLabel(),
                    ArchiveFacets.text("open", recordFilters.size), screen.queries[Page.RECORDS.ordinal].trim().ifEmpty { "—" })
                else D.ui("record_search_location")))
            } else {
                val existing = events[entry.sequence]
                if (existing != null && (existing.height > 37) == expanded) add(existing)
                else {
                    val block = event(entry, w, expanded)
                    events[entry.sequence] = block
                    add(block)
                }
            }
        }
    }

    private fun metrics(w: Int, s: StellarEngineeringArchive.Telemetry): Block {
        val columns = if (w >= 540) 6 else if (w >= 250) 3 else 2
        val cell = (w - 5 * (columns - 1)) / columns
        val grants = s.grants()
        val titles = listOf("settled", "research", "operating", "structure", "verified", "authorized")
            .map { font.split(D.ui("metric.$it"), (cell - 12).coerceAtLeast(1)) }
        val summaries = listOf("", stage(s.stage), stage(s.operating), mark(Certification.STRUCTURE_CERTIFIED, grants),
            mark(Certification.ENGINEERING_VERIFIED, grants), mark(Certification.STELLAR_AUTHORIZED, grants))
        val row = (titles.maxOf { it.size } * 11 + 30).coerceAtLeast(45)
        return Block("metrics", row * ((5 + columns) / columns) + 4, emptyList()) { g, x, y, _, _, _ ->
            for (i in titles.indices) {
                val ax = x + (i % columns) * (cell + 5)
                val ay = y + (i / columns) * row
                D.box(g, ax, ay, cell, row - 5, D.WELL)
                val value = if (i == 0) screen.displayNumber(screen.displayedBatches()) else summaries[i]
                D.label(g, font, D.code(value), ax + 6, ay + 8, cell - 12, if (i >= 3) D.GOLD else D.CYAN)
                for ((line, label) in titles[i].withIndex()) g.drawString(font, label, ax + 6, ay + 24 + 11 * line, D.BODY, false)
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
        val lines = if (expanded) font.split(entry.text, (w - 28).coerceAtLeast(1)) else emptyList()
        val locationLines = location?.let { font.split(it, (w - 28).coerceAtLeast(1)) }.orEmpty()
        val locationHeight = if (locationLines.isEmpty()) 0 else locationLines.size * D.LEADING + 3
        val h = locationHeight + if (expanded) 42 + lines.size * D.LEADING else 37
        val action = Action(entry.sequence, entry.text, 14, 0, w - 14, h - 4) {
            if (!screen.openedEvents.add(entry.sequence)) screen.openedEvents.remove(entry.sequence)
            screen.refresh()
        }
        return Block(entry.sequence, h, listOf(action)) { g, x, y, mx, my, now ->
            mainLine(main, action, g, x, y, mx, my, now, expanded, ink)
            val speed = if (screen.reducedMotion() || entry.sequence < screen.animationFloor) 1f
                else ((now - screen.animationStart) / 370f).coerceIn(.12f, 1f)
            val art = StellarEngineeringArt.vector(g)
            art.line(x + 4f, y.toFloat(), x + 4f, y + h.toFloat(), D.LINE)
            art.diamond(x + 4f, y + 12f, if (entry.kind.priority) 3f else 2f, D.alpha(ink, speed))
            val available = w - 28
            locationLines.forEachIndexed { i, line ->
                g.drawString(font, line, x + 21, y + 5 + i * D.LEADING, D.GOLD, false)
            }
            val tickWidth = minOf(font.width(tick) + 3, available / 2)
            val top = y + locationHeight
            D.label(g, font, kind, x + 21, top + 5, available - tickWidth, D.alpha(ink, speed))
            D.label(g, font, tick, x + w - tickWidth - 5, top + 5, tickWidth, D.MUTED)
            if (!expanded) D.label(g, font, entry.payload, x + 21, top + 18, available, D.TEXT)
            else for ((i, line) in lines.withIndex()) g.drawString(font, line, x + 21, top + 18 + i * D.LEADING, D.TEXT, false)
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
                if (permitted) ({
                    previewedCivilization = entry.key
                    screen.openChapter(chapter, entry.key, true)
                }) else null, if (permitted) D.VIOLET else D.GOLD
            )
        }
        addAll(filterRows(index, model, civilizationFilters) { civilizationFilters = it; previewedCivilization = null; screen.refresh() })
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
                add(control(index, entry.key, title) { screen.openChapter(candidate, entry.key, true) })
            }
        }
    }

    private fun civilizationEntries() = screen.chapters.flatMap { chapter -> chapter.entries.map { entry ->
        FacetedSearch.Entry(chapter to entry, setOf(Facet("chapter", chapter.resource.toString()), Facet("source", chapter.resource.namespace),
            Facet("research", entry.status.textKey), Facet("access", entry.gate.textKey)))
    } }

    private fun civilization(): List<Block> = buildList {
        val c = screen.chapter ?: return@buildList
        val w = main.contentWidth
        val theme = when (c.resource.path.substringAfterLast('/')) {
            "02_eras.json", "08_frontier.json" -> D.VIOLET
            "06_protocols.json", "07_engineering.json" -> D.GOLD
            "03_history.json", "05_organizations.json" -> D.CYAN
            else -> 0xff9bb7fe.toInt()
        }
        add(heading("chapter", Component.translatable(c.textKey), D.ui("reading_progress"), w, theme) { g, x, y ->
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
            c.entries.filter { it.key in matching || it.key == previewedCivilization }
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
            add(heading("diagram-heading", D.ui("diagram.$visual"), null, w, theme))
            if (targets.isNotEmpty()) addAll(civilizationDiagram(c, targets, visual, theme))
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
        val columns = (w / 86).coerceIn(1, 4)
        val nodes = keys.mapNotNull { key -> c.entries.firstOrNull { it.key == key && screen.telemetry.admits(it) } }
        if (nodes.isEmpty()) return emptyList()
        val cell = w / columns
        val rowHeight = 41
        val actions = nodes.mapIndexed { i, node ->
            Action("diagram-" + node.key, Component.translatable(c.entryKey(node)), i % columns * cell + 5,
                i / columns * rowHeight + 7, cell - 10, 28) { main.jumpTo(node.key) }
        }
        val h = ((nodes.size + columns - 1) / columns) * rowHeight + 3
        return listOf(Block("diagram", h + 8, actions) { g, x, y, mx, my, now ->
            D.box(g, x, y, w, h, D.WELL)
            val art = StellarEngineeringArt.vector(g)
            val alpha = if (screen.reducedMotion()) .37f else (.38 + .07 * sin(now % 8000L * Math.PI / 4000)).toFloat()
            for (i in actions.indices.drop(1)) {
                val a = actions[if (kind == "evolution" || kind == "process") i - 1 else (i - 1) / 2]
                val b = actions[i]
                art.line(x + a.left + a.width / 2f, y + a.top + 14f, x + b.left + b.width / 2f,
                    y + b.top + 14f, D.alpha(ink, alpha))
            }
            for (action in actions) {
                D.box(g, x + action.left, y + action.top, action.width, action.height, D.HEADER)
                main.hover(action, g, x, y, mx, my, now, ink)
            }
        })
    }

    private fun sequence(id: String, keys: List<String>, ink: Int): Block {
        val w = main.contentWidth
        val columns = minOf(keys.size, (w / 74).coerceAtLeast(1))
        val cell = w / columns
        val lines = keys.map { font.split(D.ui("flow.$it"), (cell - 12).coerceAtLeast(1)) }
        val stride = 30 + lines.maxOf { it.size } * 11
        val h = (keys.size + columns - 1) / columns * stride
        return Block(id, h + 9, emptyList()) { g, x, y, _, _, _ ->
            D.box(g, x, y, w, h, D.WELL)
            val art = StellarEngineeringArt.vector(g)
            for (i in lines.indices) {
                val px = x + i % columns * cell + cell / 2f
                val py = y + i / columns * stride + 11f
                if (i > 0) {
                    val previous = i - 1
                    val ox = x + previous % columns * cell + cell / 2f
                    val oy = y + previous / columns * stride + 11f
                    if (oy == py) art.line(ox, oy, px, py, D.alpha(ink, .5f))
                    else {
                        art.line(ox, oy, ox, oy + stride - 6, D.alpha(ink, .5f))
                        art.line(ox, oy + stride - 6, px, py - 6, D.alpha(ink, .5f))
                        art.line(px, py - 6, px, py, D.alpha(ink, .5f))
                    }
                }
                art.diamond(px, py, if (i == 0 || i == lines.lastIndex) 3.75f else 2.65f, ink)
                for ((index, line) in lines[i].withIndex()) {
                    g.drawString(font, line, (px - font.width(line) / 2).toInt(),
                        py.toInt() + 10 + index * 11, D.TEXT, false)
                }
            }
        }
    }

    private fun links(pane: ArchivePane, values: List<Product>, id: String, relationship: Boolean = false): List<Block> {
        val w = pane.contentWidth
        val columns = (w / 136).coerceIn(1, 5)
        val cell = w / columns
        return values.chunked(columns).mapIndexed { row, links ->
            val actions = links.mapIndexed { i, product ->
                val label = productName(product).copy().append("  ·  ").append(product.model)
                Action(product.model, label, i * cell + if (relationship) 2 else 0, if (relationship) 7 else 0, cell - 3, 30,
                    { screen.openProduct(product) }).also { it.tooltip = true }
            }
            Block("$id-$row", if (relationship) 41 else 34, actions) { g, x, y, mx, my, now ->
                if (relationship) {
                    val art = StellarEngineeringArt.vector(g)
                    for (action in actions) {
                        val mid = x + action.left + action.width / 2f
                        art.line(x + 4f, y + 3f, mid, y + 3f, D.LINE)
                        art.line(mid, y + 3f, mid, y + 8f, D.CYAN)
                    }
                }
                for ((i, action) in actions.withIndex()) {
                    pane.hover(action, g, x, y, mx, my, now, drawLabel = false)
                    val product = links[i]
                    val left = x + action.left + 6
                    val top = y + action.top
                    D.label(g, font, productName(product), left, top + 5, action.width - 12)
                    D.label(g, font, D.code(product.model), left, top + 17, action.width - 12, D.MUTED, .9f)
                }
            }
        }
    }

    private fun control(pane: ArchivePane, id: Any, text: Component, selected: Boolean = false, action: () -> Unit): Block {
        val item = Action(id, text, 0, 0, pane.contentWidth, D.CONTROL, action)
        return Block(id, D.CONTROL + 3, listOf(item)) { g, x, y, mx, my, now ->
            pane.hover(item, g, x, y, mx, my, now, selected = selected)
        }
    }

    private fun heading(id: Any, primary: Component, secondary: Component?, w: Int, ink: Int = D.CYAN,
                        extra: ((GuiGraphics, Int, Int) -> Unit)? = null): Block {
        val lines = font.split(primary, w)
        val caption = secondary?.let { font.split(it, w) }.orEmpty()
        val height = lines.size * 14 + caption.size * 11 + 11
        return Block(id, height, emptyList()) { g, x, y, _, _, _ ->
            var offset = y + 1
            for (line in lines) {
                g.drawString(font, line, x, offset, ink, false)
                offset += 14
            }
            for (line in caption) {
                g.drawString(font, line, x, offset, D.MUTED, false)
                offset += 11
            }
            extra?.invoke(g, x, offset + 1)
        }
    }

    private fun paragraph(id: Any, text: Component, w: Int, ink: Int = D.BODY): Block {
        val lines = font.split(text, w)
        return Block(id, lines.size * D.LEADING + 7, emptyList()) { g, x, y, _, _, _ ->
            for ((i, line) in lines.withIndex()) g.drawString(font, line, x, y + i * D.LEADING, ink, false)
        }
    }

    private fun mainLine(pane: ArchivePane, action: Action, g: GuiGraphics, x: Int, y: Int, mx: Int, my: Int,
                         now: Long, selected: Boolean, ink: Int) {
        pane.hover(action, g, x, y, mx, my, now, ink, selected, false)
        D.box(g, x + action.left, y + action.top, action.width, action.height,
            D.alpha(ink, .055f + action.focus.value() * .1f + (if (selected) .11f else 0f)
                + (if (pane.isActionPressed(action)) .12f else 0f)),
            if (pane.isActionFocused(action)) ink else 0)
    }

    private fun Brand.inkArgb(): Int = 0xff000000.toInt() or highlight
}
