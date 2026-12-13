package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.personnel.PersonnelTraining
import com.dishanhai.gt_shanhai.common.personnel.TrainingRuntime

import appeng.api.stacks.AEFluidKey
import com.gregtechceu.gtceu.api.recipe.GTRecipe
import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.guide.GuideResources
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog
import com.dishanhai.gt_shanhai.client.guide.ArchivePerformance
import com.dishanhai.gt_shanhai.client.guide.GuideNoteEditor
import com.dishanhai.gt_shanhai.client.guide.GuidePrivateNotes
import com.dishanhai.gt_shanhai.client.guide.GuideNotebookScreen
import com.dishanhai.gt_shanhai.client.guide.NexusPersonalWorkspace
import com.dishanhai.gt_shanhai.client.guide.GuideRevisionScreen
import com.dishanhai.gt_shanhai.client.guide.GuideSvgScreen
import com.dishanhai.gt_shanhai.client.guide.KnowledgeConnectionsScreen
import com.dishanhai.gt_shanhai.client.guide.KnowledgeGraphScreen
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds
import com.dishanhai.sh_better_ui.client.visual.NativeRichTextBlock
import com.dishanhai.sh_better_ui.client.visual.RichTextComponents
import com.dishanhai.sh_better_ui.kernel.api.UiId
import com.dishanhai.sh_better_ui.kernel.api.search.FacetedSearch
import com.dishanhai.sh_better_ui.kernel.api.search.FacetedSearch.Facet
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichTextContext
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichTextGraphemes
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichStyle
import com.dishanhai.sh_better_ui.kernel.api.richtext.TextRun
import com.dishanhai.uge.*
import net.minecraft.ChatFormatting
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.ConfirmLinkScreen
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.util.FormattedCharSequence
import net.minecraftforge.client.ForgeHooksClient
import net.minecraftforge.registries.ForgeRegistries
import com.dishanhai.gt_shanhai.client.guide.GuideContextApi
import com.dishanhai.gt_shanhai.client.guide.KnowledgeSelector
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig as Config
import java.util.Locale
import java.text.Normalizer
import java.util.concurrent.CompletableFuture
import kotlin.math.ceil
import kotlin.math.roundToInt
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchivePane.Action
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchivePane.Block
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.KnowledgeWidth

internal fun GuideLibrary.readingTitle(destination: GuideDestination): Component {
    val doc = documents.getValue(destination.document)
    val section = destination.anchor?.let { preview(destination)?.title ?: doc.graphs[it]?.title ?: it }
    return Component.literal(if (section.isNullOrBlank() || section == doc.title) doc.title else "$section  ·  ${doc.title}")
}

/** UGE presentation for the UKN reading tab. Existing engineering views remain native widgets. */
internal class ArchiveGuidePage(private val screen: StellarEngineeringArchive, initial: GuideDestination,
                                private val comparePane: ArchivePane? = null) {
    private val reader get() = comparePane ?: screen.main
    enum class ListMode { TREE, FAVORITES, HISTORY }
    var listMode = ListMode.TREE
    private val collapsed = mutableSetOf<String>()
    private val branchMotion = mutableMapOf<String, Spring>()
    private var currentHeading: String? = null
    private var coverHeight = 1
    val coverCollapse get() = ArchiveLayout.collapse(reader.offset, coverHeight)
    private val viewIndicator = Spring(Spring.INDICATOR)
    private val viewIndicatorWidth = Spring(Spring.INDICATOR)
    private val selectedView = mutableMapOf<GuideId, String>()
    private var indicatorDocument: GuideId? = null
    private var library = GuideResources.library
    private var sourceBuild = GuideResources.latestBuild
    private var selected = initial.document
    // The two readers may have the same dossier open at different chapters.
    private val graphViews = mutableMapOf<GuideDestination, KnowledgeGraphScreen.State>()
    private val vectorViews = mutableMapOf<GuideId, GuideSvgScreen.State>()
    val graphSubjects = mutableMapOf<GuideId, String>().apply {
        initial.anchor?.let { put(initial.document, it) }
    }
    private var readings = screen.guideReadings()
    private val font get() = screen.archiveFont
    private val readingScale get() = Config.knowledgeTextScale() * Config.knowledgeReadingZoom() / 10000f
    val document get() = library.documents[selected]
    var query = ""
        private set
    private var searchScope: GuideId? = null
    private val personalWorkspace = NexusPersonalWorkspace.current()
    private var personalRevision = -1L
    private data class SearchHit(val result: GuideLibrary.Result, val note: GuideNote? = null) {
        val key: Any = note?.id ?: (result.id to result.anchor)
    }
    private var results = emptyList<SearchHit>()
    private var facetResultIds = emptySet<GuideId>()
    private var knownNotes = GuidePrivateNotes.all(personalWorkspace)
    private var notesLoading = GuidePrivateNotes.loading(personalWorkspace)
    private var visibleHits = emptyList<SearchHit>()
    private var commandHits = emptyList<StellarEngineeringArchive.WorkspaceHit>()
    private var activeHit: Any? = null
    private var pendingHitNarration: Any? = null
    private var searchAt: Long? = null
    private var searchTask: CompletableFuture<*>? = null
    private var searching = false
    private var generation = 0
    private var staticWidth = -1
    private var highContrast = UiPreferences.configured().highContrast()
    private var materialBlocks: List<Block>? = null
    private var recipeBlocks: Pair<GTRecipe?, List<Block>>? = null
    private var footnoteReturn: Pair<GuideId, Double>? = null
    private data class NoteTarget(val node: GuideNode, val section: String?, val prefix: String = "")
    private val noteTargets = mutableMapOf<Any, NoteTarget>()
    private val noteLocations = mutableMapOf<String, Any>()
    private val expandedNotes = mutableSetOf<Any>()
    private val expandedMetadata = mutableSetOf<GuideId>()
    private val expandedSections = mutableSetOf<Pair<GuideId, String>>()
    private var personalMarks = emptyMap<GuideId, GuideNote>()
    private var reassociating: GuideNote? = null
    private var lastAnchorRevision = -1
    private var lastAnchorRanges = emptyList<GuideTextAnchor>()
    private var lastAnchorValid = false
    private data class Prepared(val content: GuideRichContent, val width: Int, val leading: Int, val align: NativeRichTextBlock.Align,
                                val font: net.minecraft.client.gui.Font, val locale: Locale, val block: NativeRichTextBlock)
    private val measured = mutableMapOf<Any, Prepared>()

    private fun prepare(id: Any, content: GuideRichContent, width: Int, align: NativeRichTextBlock.Align,
                        locale: Locale, leading: Int = D.TEXT_LEADING): NativeRichTextBlock {
        val cached = measured[id]
        if (cached != null && cached.content == content && cached.width == width && cached.leading == leading && cached.align == align &&
            cached.font === font && cached.locale == locale) {
            ArchivePerformance.cache(true)
            return cached.block
        }
        ArchivePerformance.cache(false)
        val block = ArchivePerformance.measure(ArchivePerformance.Stage.TEXT_LAYOUT) {
            NativeRichTextBlock.prepare(content.document, RichTextContext(locale, content.values, TEXT_THEME), font, width, align, leading)
        }
        measured[id] = Prepared(content, width, leading, align, font, locale, block)
        return block
    }

    fun vectorView(id: GuideId) = vectorViews.getOrPut(id) { GuideSvgScreen.State(id) }

    fun graphView(document: GuideId, graph: GraphDocument): KnowledgeGraphScreen.State {
        val destination = GuideDestination(document, graph.id)
        val previous = graphViews[destination]
        if (previous?.graph == graph) return previous
        return KnowledgeGraphScreen.State(graph).also {
            if (previous != null) it.restore(previous)
            graphViews[destination] = it
        }
    }

    fun select(id: GuideId, anchor: String? = null): Boolean {
        if (!library.canOpen(GuideDestination(id))) return false
        if (selected != id) {
            currentHeading = null
            measured.clear()
            reader.clearSelection()
            collapsed.remove(library.documents[id]?.metadata?.get("department")?.toString().orEmpty())
        }
        selected = id
        if (anchor != null && document?.headings?.any { it.anchor == anchor } == true) graphSubjects[id] = anchor
        return true
    }

    fun openAdvanced(anchor: String): Boolean {
        val doc = document ?: return false
        doc.graphs[anchor]?.let { screen.openGraph(doc.id, it, this); return true }
        fun find(nodes: List<GuideNode>): GuideNode? = nodes.firstNotNullOfOrNull { node ->
            if (node.component?.toString() == "uge:interactive-demo" && argument(node, "id") == anchor) node
            else find(node.children)
        }
        val demo = find(doc.body) ?: return false
        if (argument(demo, "scenario") != "gt_shanhai:stellar_capture") return false
        val recipe = registeredRecipe() ?: return false
        screen.openCapture(GuideDestination(doc.id, anchor), recipe.duration)
        return true
    }

    fun search(text: String, documentScope: GuideId? = null) {
        if (query == text && searchScope == documentScope) return
        searchScope = documentScope
        updateSearch(text)
    }

    private fun updateSearch(text: String) {
        searchTask?.cancel(false)
        query = text
        generation++
        results = emptyList()
        facetResultIds = emptySet()
        visibleHits = emptyList()
        commandHits = emptyList()
        activeHit = null
        pendingHitNarration = null
        val workspaceOnly = searchScope == null && screen.commandSearch && screen.workspaceScope(text) != null
        searchAt = if (text.isBlank() || workspaceOnly) null else Util.getMillis() + 125
        searching = searchAt != null
    }

    fun searchKey(direction: Int): Boolean {
        val keys = visibleHits.map { it.key } + commandHits.map { it.key }
        if (keys.isEmpty()) return searching
        val index = keys.indexOf(activeHit)
        if (direction == 0) {
            val selected = index.coerceAtLeast(0)
            val key = keys[selected]
            // The wheel can move a result out of view while the text field keeps keyboard focus.
            if (screen.guideIndex.actionBounds { it.id == key } == null) {
                activeHit = key
                pendingHitNarration = key
                screen.guideIndex.jumpTo(key, immediate = true)
                return true
            }
            if (selected < visibleHits.size) openHit(visibleHits[selected])
            else commandHits[selected - visibleHits.size].open()
        }
        else {
            val next = if (index < 0 && direction < 0) keys.lastIndex else (index + direction).coerceIn(0, keys.lastIndex)
            val key = keys[next]
            if (activeHit != key) {
                activeHit = key
                pendingHitNarration = key
            }
            screen.guideIndex.reveal(key)
        }
        return true
    }

    // Wait for the selected title to scroll into view. Its action label excludes private note previews.
    private fun narrateHit(pane: ArchivePane, action: Action, titleY: Int) {
        if (pendingHitNarration != action.id || !screen.commandSearch || pane !== screen.guideIndex ||
            titleY !in pane.y until pane.y + pane.height) return
        pendingHitNarration = null
        val client = Minecraft.getInstance()
        if (client.screen === screen) client.narrator.sayNow(action.label)
    }

    private fun openHit(hit: SearchHit) {
        val target = screen.searchComparison ?: this
        val result = hit.result
        if (hit.note != null) target.jumpNote(hit.note) else {
            val searched = query.isNotBlank()
            target.navigate(result.id, result.anchor)
            if (searched && target.document?.id == result.id && result.id.toString() == TrainingRuntime.KNOWLEDGE_DOCUMENT) {
                PersonnelTraining.observe("knowledge_search")
            }
        }
    }

    private fun searchNotes(snapshot: GuideLibrary, notes: List<GuideNote>, text: String, documentScope: GuideId?): List<SearchHit> {
        fun normalize(value: String) = Normalizer.normalize(value, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        val terms = normalize(text).trim().split(whitespace).filter(String::isNotBlank)
        return notes.asSequence().sortedByDescending { it.modifiedAt }.mapNotNull { note ->
            val id = GuideId.parse(note.document)
            if (documentScope != null && id != documentScope) return@mapNotNull null
            val doc = snapshot.documents[id]?.takeIf(GuideDocument::publiclyReadable) ?: return@mapNotNull null
            val excerpt = listOf(note.body, note.excerpt, note.reference.orEmpty(), note.tags.orEmpty().joinToString(" "),
                note.bodyMarks.orEmpty().mapNotNull { it.explanation }.joinToString(" ")).filter(String::isNotBlank)
            val fields = normalize(excerpt.joinToString(" ") + " " + doc.title + " " + note.document)
            if (!terms.all { it in fields }) return@mapNotNull null
            val hit = excerpt.firstOrNull { entry -> terms.any { it in normalize(entry) } }.orEmpty()
                .ifBlank { excerpt.firstOrNull().orEmpty() }
            val anchor = note.anchor.orEmpty()
            val title = doc.headings.firstOrNull { it.anchor == anchor }?.title ?: doc.title
            SearchHit(GuideLibrary.Result(id, anchor, title, searchExcerpt(hit, terms)), note)
        }.toList()
    }

    fun close() {
        generation++
        searchTask?.cancel(false)
        searchTask = null
        searchAt = null
    }

    fun rememberQuery() {
        val value = query.trim()
        if (value.isEmpty()) return
        personalWorkspace.edit { it.copy(queries = (listOf(value) + it.queries.filterNot(value::equals)).take(8)) }
    }

    fun poll(visible: Boolean): Boolean {
        val build = GuideResources.latestBuild
        val reloaded = sourceBuild !== build
        if (reloaded) {
            sourceBuild = build
            library = GuideResources.library
            measured.clear()
            navigation = navigationGroups()
            materialBlocks = null
            recipeBlocks = null
        }
        if (!visible) {
            if (reloaded) updateSearch(query)
            return reloaded
        }
        val nextRevision = personalWorkspace.revision()
        val personalListChanged = personalRevision != nextRevision &&
            (listMode != ListMode.TREE || screen.commandSearch && query.isBlank())
        personalRevision = nextRevision
        val notes = GuidePrivateNotes.all(personalWorkspace)
        val loading = GuidePrivateNotes.loading(personalWorkspace)
        val documentDataChanged = reloaded || notes !== knownNotes || notesLoading != loading
        knownNotes = notes
        notesLoading = loading
        if (documentDataChanged && query.isNotBlank()) updateSearch(query)
        if (comparePane == null && (documentDataChanged || personalListChanged)) screen.refreshGuideIndex()
        val latest = screen.guideReadings()
        val recipeChanged = recipeBlocks?.let { it.first !== registeredRecipe() } ?: false
        val contrast = UiPreferences.configured().highContrast()
        if (latest != readings || documentDataChanged || recipeChanged || contrast != highContrast) {
            readings = latest
            highContrast = contrast
            refreshBody()
            if (documentDataChanged) screen.refreshGuideContents()
        }
        val due = searchAt
        if (due != null && Util.getMillis() >= due) {
            searchAt = null
            val ticket = generation
            val snapshot = library
            val text = query
            val documentScope = searchScope
            val allowed = documentScope?.let(::setOf) ?: if (filters.isEmpty()) null else {
                facets()
                FacetedSearch(facetEntries).results(filters).mapTo(hashSetOf()) { it.id }
            }
            val client = Minecraft.getInstance()
            val task = CompletableFuture.supplyAsync({
                val notesMatched = searchNotes(snapshot, notes, text, documentScope)
                val personal = notesMatched.asSequence()
                    .filter { allowed == null || it.result.id in allowed }.take(12).toList()
                val exact = snapshot.searchExact(text, 30 - personal.size, allowed)
                fun combine(public: List<GuideLibrary.Result>): List<SearchHit> {
                    val hits = public.asSequence().distinctBy { it.id to it.anchor }
                        .take(30 - personal.size).map { SearchHit(it) }.toList()
                    return hits.take(3) + personal + hits.drop(3)
                }
                val early = combine(exact)
                if (early.isNotEmpty()) client.execute {
                    if (ticket == generation && searching && comparePane == null) {
                        results = early
                        screen.refreshGuideIndex()
                    }
                }
                val registered = EngineeringCatalog.archiveByNumber(Normalizer.normalize(text.trim(), Normalizer.Form.NFKC))
                    ?.let { GuideDestination(GuideId.parse(it.document)) }
                val public = snapshot.searchPublic(text, 30 - personal.size, allowed, registered)
                val hits = combine(public.hits)
                val documents = public.matchingDocuments.filterTo(mutableSetOf()) { documentScope == null || it == documentScope }
                notesMatched.mapTo(documents) { it.result.id }
                hits to documents
            }, Util.backgroundExecutor())
            searchTask = task
            task.whenCompleteAsync({ matches, error ->
                if (ticket == generation) {
                    val unchanged = error == null && documentScope != null && results.isNotEmpty() && results == matches.first
                    if (error == null) {
                        results = matches.first
                        facetResultIds = matches.second
                    }
                    searching = false
                    if (comparePane == null && !unchanged) {
                        screen.refreshGuideIndex()
                        activeHit?.let(screen.guideIndex::reveal)
                    }
                }
            }, client)
        }
        return reloaded
    }

    private fun navigationGroups() = library.documents.values.asSequence().filter(GuideDocument::publiclyReadable)
        .sortedBy { it.title }.groupBy { it.metadata["department"]?.toString().orEmpty() }

    private var navigation = navigationGroups()
    private var filters = emptySet<Facet>()
    private val whitespace = Regex("\\s+")
    private data class FacetInputs(val library: GuideLibrary, val favorites: List<String>, val notes: List<GuideNote>)
    private var facetInputs: FacetInputs? = null
    private var facetHits: List<SearchHit>? = null
    private var facetDocuments: Set<GuideId> = emptySet()
    private var facetEntries = emptyList<FacetedSearch.Entry<GuideDocument>>()
    private var facetModel: ArchiveFacets<GuideDocument>? = null

    private fun facets(): ArchiveFacets<GuideDocument> {
        val inputs = FacetInputs(library, personalWorkspace.state().favorites, GuidePrivateNotes.all(personalWorkspace))
        if (inputs != facetInputs) {
            facetInputs = inputs
            val favorites = inputs.favorites.mapTo(hashSetOf()) { it.substringBefore('#') }
            val annotated = inputs.notes.mapTo(hashSetOf()) { it.document }
            facetEntries = navigation.values.flatten().map { doc ->
                FacetedSearch.Entry(doc, ArchiveFacets.documentFacets(doc) + setOf(
                    Facet("favorite", if (doc.id.toString() in favorites) "yes" else "no"),
                    Facet("private_note", if (doc.id.toString() in annotated) "yes" else "no")))
            }
            facetModel = null
        }
        val hits = results.takeIf { query.isNotBlank() }
        if (facetHits === hits && facetDocuments === facetResultIds) facetModel?.let { return it }
        facetHits = hits
        facetDocuments = facetResultIds
        val queried = if (hits == null) facetEntries else {
            val ids = results.mapTo(facetResultIds.toHashSet()) { it.result.id }
            facetEntries.filter { it.value().id in ids }
        }
        val terms = query.trim().split(whitespace).filter { it.isNotEmpty() }
        val hitsByDocument = results.filter { it.note == null }.groupBy { it.result.id }
        return ArchiveFacets(facetEntries, queried, { ArchiveFacets.describeDocument(it) }, terms) { doc ->
            val hit = hitsByDocument[doc.id]?.firstOrNull()?.result
            val excerpt = hit?.excerpt?.takeIf { it.isNotBlank() }
                ?: (doc.metadata["summary"] as? String)?.takeIf { it.isNotBlank() }
                ?: (doc.metadata["subtitle"] as? String)?.takeIf { it.isNotBlank() }
                ?: library.preview(GuideDestination(doc.id, null))?.excerpt?.takeIf { it.isNotBlank() }
                ?: doc.body.asSequence().filter { it.kind == GuideKind.PARAGRAPH }
                    .map(GuideNode::plainText).firstOrNull { it.isNotBlank() }?.take(190).orEmpty()
            val department = doc.metadata["department"]?.toString()?.substringAfter(':')?.let(BrandRegistry::find)
            val number = (doc.metadata["archive"] as? String)?.takeIf { it.isNotBlank() } ?: doc.id.toString()
            ArchiveFacets.Card(Component.literal(doc.title), number, Component.literal(excerpt),
                department?.label() ?: text("document"), ArchiveFacets.text("public_access"),
                { navigate(doc.id, hit?.anchor.orEmpty()) })
        }
            .also { facetModel = it }
    }

    private fun applyFilters(next: Set<Facet>) {
        filters = next
        if (query.isNotBlank()) updateSearch(query)
        screen.refreshGuideIndex()
    }

    fun index(): List<Block> = buildList {
        val pane = screen.guideIndex
        val documentScope = searchScope
        val facets = if (documentScope == null) facets() else null
        val visible = facets?.search?.results(filters)?.mapTo(hashSetOf()) { it.id } ?: setOfNotNull(documentScope)
        if (documentScope == null && !screen.commandSearch && query.isBlank()) add(navigationRow(pane, "notebook", text("notes.workspace"),
            0, icon = "ukn_document", run = ::openNotebook))
        if (documentScope == null && !screen.commandSearch && query.isBlank() && listMode == ListMode.TREE) {
            val declaration = library.documents[HumanisticDeclarationOpening.DOCUMENT]?.takeIf { it.publiclyReadable }
            if (declaration != null) add(navigationRow(pane, "humanistic-declaration", Component.literal(declaration.title),
                0, icon = "ukn_document") { navigate(declaration.id, "") })
            val history = library.documents[WORLDVIEW_INDEX]?.takeIf { it.publiclyReadable }
            if (history != null) add(navigationRow(pane, "worldview-index", Component.literal(history.title),
                0, icon = "ukn_document") { navigate(history.id, "") })
        }
        if (facets != null) {
            if (!facets.isEmpty || filters.isNotEmpty()) add(navigationRow(pane, "facets", ArchiveFacets.text("open", filters.size),
                0, { filters.isNotEmpty() }, "ukn_settings") {
                facets.open(filters, ::applyFilters)
            })
            for (facet in filters) add(navigationRow(pane, facet, ArchiveFacets.text("remove", facets.describe(facet).name), 0) {
                applyFilters(filters - facet)
            })
            if (filters.isNotEmpty()) add(navigationRow(pane, "facets-reset", ArchiveFacets.text("clear"), 0) {
                applyFilters(emptySet())
            })
        }
        val controls = size
        if (query.isNotBlank()) {
            commandHits = if (documentScope == null && screen.commandSearch) screen.workspaceHits(query) else emptyList()
            val scope = if (documentScope == null && screen.commandSearch) screen.workspaceScope(query) else null
            visibleHits = if (scope == null) results.filter { it.result.id in visible } else emptyList()
            val terms = query.trim().split(whitespace)
            for (hit in visibleHits) {
                val result = hit.result
                val doc = library.documents.getValue(result.id)
                val department = doc.metadata["department"]?.toString()?.substringAfter(':')?.let(BrandRegistry::find)
                val graph = hit.note == null && result.anchor in doc.graphs
                val (icon, kind) = when {
                    hit.note != null -> "ukn_note" to text("notes.type.${hit.note.kind.name.lowercase(Locale.ROOT)}")
                    graph -> "ukn_mindmap" to text("navigation.graph")
                    result.anchor.isNotEmpty() -> "ukn_document" to text("navigation.section")
                    else -> "ukn_document" to text("document")
                }
                val source = when {
                    documentScope != null -> kind.string
                    result.anchor.isEmpty() && hit.note == null -> department?.label()?.string ?: kind.string
                    result.title == doc.title -> kind.string
                    else -> doc.title
                }
                val context = listOfNotNull(kind.string, department?.label()?.string,
                    doc.metadata["knowledge_level"]?.toString(), doc.metadata["archive"]?.toString(),
                    doc.title.takeUnless { it == result.title }, result.id.toString()).distinct().joinToString("  ·  ")
                add(searchRow(pane, hit.key, icon,
                    result.title, source, result.excerpt, context, terms) { openHit(hit) })
            }
            for (hit in commandHits) {
                val source = hit.route.label().string
                add(searchRow(pane, hit.key, hit.icon, hit.label.string, source, hit.summary.string,
                    source, terms, hit.open))
            }
            if (visibleHits.isEmpty() && commandHits.isEmpty()) {
                val pending = searching && scope == null
                add(paragraph("query-status", if (pending) text("searching") else D.ui("no_results"), pane.contentWidth))
                if (pending) repeat(3) { row ->
                    add(Block("query-pending:$row", 28, emptyList()) { g, x, y, _, _, _ ->
                        val span = pane.contentWidth
                        D.box(g, x + 2, y + 3, span * (7 - row) / 10, 7, D.LINE, radius = 2f)
                        D.box(g, x + 2, y + 15, span * (9 - row) / 10, 5, D.WELL, radius = 2f)
                    })
                }
            }
        } else if (documentScope != null) {
            val headings = library.documents[documentScope]?.headings.orEmpty()
            val firstLevel = headings.minOfOrNull { it.level } ?: 1
            visibleHits = headings.mapNotNull { heading ->
                val result = library.preview(GuideDestination(documentScope, heading.anchor)) ?: return@mapNotNull null
                val hit = SearchHit(result)
                add(navigationRow(pane, hit.key, Component.literal(heading.title), heading.level - firstLevel,
                    { activeHit == hit.key }, chapter = true) { openHit(hit) })
                hit
            }
            if (visibleHits.isEmpty()) add(paragraph("search-current-document", text("workspace.find_in_archive"),
                pane.contentWidth, ink = D.MUTED))
        } else if (screen.commandSearch) {
            val personal = personalWorkspace.state()
            add(paragraph("search-help", text("navigation.search_filters"), pane.contentWidth, ink = D.MUTED, gap = 12))
            if (personal.queries.isNotEmpty()) add(paragraph("search-history", text("navigation.search_history"), pane.contentWidth, ink = D.GOLD))
            for (entry in personal.queries) {
                add(navigationRow(pane, "query:$entry", Component.literal(entry), 0) {
                    screen.setGuideQuery(entry)
                })
            }
            val recent = personalWorkspace.recent().asSequence().filter(library::canOpen).take(7).toList()
            if (recent.isNotEmpty()) add(paragraph("recent", text("selector.history"), pane.contentWidth, ink = D.GOLD))
            for (dest in recent) {
                add(navigationRow(pane, dest, library.readingTitle(dest), 0) { navigate(dest.document, dest.anchor.orEmpty()) })
            }
        } else if (listMode != ListMode.TREE) {
            val favorites = listMode == ListMode.FAVORITES
            val entries = personalWorkspace.state().let { if (favorites) it.favorites.asReversed() else it.recent }
            val mode = if (favorites) "favorites" else "history"
            add(navigationRow(pane, "tree", Component.literal("‹  ").append(text("selector.$mode")), 0) {
                listMode = ListMode.TREE
                screen.refreshGuideIndex()
            })
            for (raw in entries) {
                val id = runCatching { GuideId.parse(raw.substringBefore('#')) }.getOrNull() ?: continue
                val anchor = raw.substringAfter('#', "")
                val doc = library.documents[id]?.takeIf { id in visible && (anchor.isEmpty() || it.hasAnchor(anchor)) } ?: continue
                val title = doc.headings.firstOrNull { it.anchor == anchor }?.title ?: doc.graphs[anchor]?.title ?: doc.title
                add(navigationRow(pane, raw, Component.literal(title), 1) { navigate(id, anchor) })
            }
            if (size == controls + 1) add(paragraph(null, text("navigation.empty"), pane.contentWidth, ink = D.MUTED))
        } else {
            for ((key, docs) in navigation) {
                val matches = docs.filter { it.id in visible }
                if (matches.isEmpty()) continue
                val expanded = key !in collapsed
                val department = BrandRegistry.find(key.substringAfter(':')) ?: BrandRegistry.GROUP
                val motion = branchMotion.getOrPut(key) { Spring(Spring.INDICATOR, if (expanded) 1f else 0f) }
                val target = if (expanded) 1f else 0f
                if (motion.target() != target) motion.setTarget(target, D.now())
                add(navigationRow(pane, "department:$key", department.label(), 0, branch = motion, count = matches.size) {
                    if (!collapsed.add(key)) collapsed.remove(key)
                    screen.refreshGuideIndex()
                })
                if (!expanded) continue
                for (doc in matches) {
                    val row = navigationRow(pane, doc.id, Component.literal(doc.title), 1, { doc.id == selected }) {
                        navigate(doc.id, "")
                    }
                    row.actions.single().context = { openDocumentMenu(doc) }
                    add(row)
                }
            }
            if (visible.isEmpty()) add(paragraph(null, D.ui("no_results"), pane.contentWidth, ink = D.MUTED))
        }
    }

    private fun openDocumentMenu(doc: GuideDocument) {
        val target = GuideDestination(doc.id, null)
        val favorite = target.toString() in personalWorkspace.state().favorites
        screen.openViewMenu(Component.literal(doc.title), listOf(
            text("document") to { navigate(doc.id, "") },
            text("navigation.compare") to { screen.openComparedDocument(doc.id) },
            text(if (favorite) "selector.remove_favorite" else "selector.add_favorite") to {
                personalWorkspace.toggleFavorite(target.toString())
                screen.refreshGuideIndex()
            }))
    }

    private fun searchRow(pane: ArchivePane, key: Any, icon: String, title: String, source: String, excerpt: String,
                          context: String, terms: List<String>, open: () -> Unit): Block {
        val width = pane.contentWidth
        val scale = pane.textScale
        val line = ceil(font.lineHeight * scale).toInt()
        val top = maxOf(12, line)
        val short = pane.height < 180
        val margin = if (short) 4 else 6
        val indent = 21
        val span = width - indent - 5
        val side = minOf(ceil(font.width(source) * scale).toInt(), span / 3)
        val label = highlight(title, terms)
        val heading = D.fitLabel(font, label, span - side - 6, scale)
        val origin = D.fitLabel(font, highlight(source, terms), side, scale)
        val summary = excerpt.trim().replace(whitespace, " ")
        val preview = if (summary.isEmpty()) null else D.fitLabel(font,
            highlight(summary, terms, (span / scale).toInt()), span, scale)
        val second = margin + top + 2
        val height = if (preview == null) margin * 2 + top else second + line + margin
        val description = if (title == source) label else label.copy().append("  ·  ").append(source)
        val action = Action(key, description, 0, 0, width, height, open).also {
            it.hint = label.copy().append("\n").append(highlight(context, terms)).apply {
                if (summary.isNotEmpty() && font.width(summary) * scale > span) append("\n").append(highlight(summary, terms))
            }
        }
        return Block(key, height, listOf(action)) { g, x, y, mx, my, now ->
            val active = activeHit == key
            pane.hover(action, g, x, y, mx, my, now, ink = D.CYAN, selected = active, drawLabel = false, flatChrome = true)
            if (active) g.fill(x, y + 3, x + 2, y + height - 3, D.CYAN)
            val textTop = y + margin + if (pane.isActionPressed(action)) 1 else 0
            val baseline = textTop + (top - line) / 2
            if (active) narrateHit(pane, action, baseline + line / 2)
            StellarResearchVectors.icon(g, icon, x + 5.0, textTop + (top - 12) / 2.0, 12.0)
            D.label(g, font, heading, x + indent, baseline, D.TEXT, scale)
            D.label(g, font, origin, x + width - 5 - side, baseline, D.MUTED, scale)
            if (preview != null) D.label(g, font, preview, x + indent, textTop + top + 2, D.BODY, scale)
            g.fill(x + indent, y + height - 1, x + width - 5, y + height, D.LINE)
        }
    }

    private fun highlight(source: String, terms: List<String>, width: Int? = null): Component {
        val matches = guideSearchMatches(source, terms)
        if (matches.isEmpty()) return Component.literal(source)
        val output = Component.empty()
        var end = 0
        val first = matches.first()
        if (width != null && first.first > 0 && font.width(source.substring(0, first.last + 1)) > width) {
            val before = font.plainSubstrByWidth(source.substring(0, first.first), width / 3, true)
            end = RichTextGraphemes.ends(source).first { it >= first.first - before.length }
            output.append("…")
        }
        for (hit in matches) {
            output.append(source.substring(end, hit.first))
            end = hit.last + 1
            output.append(Component.literal(source.substring(hit.first, end)).withStyle(ChatFormatting.AQUA))
        }
        return output.append(source.substring(end))
    }

    private val collapsedInspector = mutableSetOf("notes", "related", "metadata")

    fun contents(): List<Block> = buildList {
        val doc = document ?: return@buildList
        val pane = screen.contents
        fun group(id: String, key: String, body: () -> Unit) {
            val expanded = id !in collapsedInspector
            val actionId = "inspector:$id"
            val spring = branchMotion.getOrPut(actionId) { Spring(Spring.INDICATOR, if (expanded) 1f else 0f) }
            val target = if (expanded) 1f else 0f
            if (spring.target() != target) spring.setTarget(target, D.now())
            add(navigationRow(pane, actionId, text(key), 0, branch = spring) {
                if (!collapsedInspector.add(id)) collapsedInspector.remove(id)
                screen.refreshGuideContents()
            })
            if (expanded) body()
        }
        val firstLevel = doc.headings.minOfOrNull { it.level } ?: 1
        add(paragraph("toc", text("navigation.contents"), pane.contentWidth, inset = 4, ink = D.MUTED, gap = 6))
        for (heading in doc.headings) {
            if (heading.level > 4) continue
            add(navigationRow(pane, heading.anchor, Component.literal(heading.title),
                heading.level - firstLevel, { heading.anchor == currentHeading }, chapter = true) {
                screen.jumpGuideHeading(heading.anchor)
            })
        }
        group("notes", "notes.title") {
            add(navigationRow(pane, "notebook", text("notes.workspace"), 0, icon = "ukn_document", run = ::openNotebook))
            val notes = GuidePrivateNotes.forDocument(doc.id.toString(), personalWorkspace)
            if (GuidePrivateNotes.loading(personalWorkspace)) {
                val span = pane.contentWidth
                add(Block("notes-pending", D.CONTROL * 2, emptyList()) { g, x, y, _, _, _ ->
                    g.fill(x + 5, y + 7, x + span * 3 / 5, y + 13, D.LINE)
                    g.fill(x + 5, y + 7 + D.CONTROL, x + span * 4 / 5, y + 13 + D.CONTROL, D.LINE)
                })
            }
            if (notes.isNotEmpty()) {
                val selection = reader.selectedBlocks().mapTo(hashSetOf()) { it.id }
                val current = notes.any { noteLocations[it.id] in selection }
                add(paragraph("private", text(if (current) "navigation.selected_notes" else "notes.title"), pane.contentWidth, ink = D.GOLD))
                for (note in notes.sortedByDescending { noteLocations[it.id] in selection }) {
                    val body = note.body.ifBlank { note.excerpt }.lineSequence().firstOrNull().orEmpty()
                    val label = if (noteLocations[note.id] == null) text("notes.orphan").copy().append(" · $body")
                        else Component.literal(body)
                    val row = navigationRow(pane, "private:${note.id}", label, 0, icon = "ukn_note") {
                        if (!screen.revealGuideAnnotation(noteLocations[note.id] ?: note.id)) editNote(note, true)
                    }
                    row.actions.single().context = { editNote(note, noteLocations[note.id] == null) }
                    add(row)
                }
            }
        }
        val backlinks = library.backlinks(SemanticObjectRef(ResourceReference.Type.DOCUMENT, doc.id))
            .map { it.source }.distinct().filter { it.document != doc.id && library.canOpen(it) }
        val related = library.relationsFrom(doc.id).filter { library.canOpen(it.destination) }.distinctBy { it.destination }
        if (backlinks.isNotEmpty() || related.isNotEmpty()) group("related", "navigation.related") {
            if (backlinks.isNotEmpty()) add(paragraph("backlinks", text("connections.backlinks"), pane.contentWidth, ink = D.MUTED))
            for (dest in backlinks) {
                val label = library.documents.getValue(dest.document).title
                add(navigationRow(pane, dest, Component.literal(label), 0) { navigate(dest.document, dest.anchor.orEmpty()) })
            }
            for ((dependency, entries) in related.groupBy { it.kind == GuideRelation.PREREQUISITE }) {
                add(paragraph("related:$dependency", text(if (dependency) "navigation.dependencies" else "navigation.related"),
                    pane.contentWidth, ink = D.MUTED))
                for (entry in entries) {
                    val dest = entry.destination
                    val title = library.preview(dest)?.title ?: library.documents.getValue(dest.document).title
                    add(navigationRow(pane, "related:$dest", Component.literal(title), 0, icon = "ukn_document") {
                        navigate(dest.document, dest.anchor.orEmpty())
                    })
                }
            }
        }
        if (doc.graphs.isNotEmpty()) {
            add(paragraph("graphs", text("navigation.graphs"), pane.contentWidth, ink = D.MUTED))
            for (graph in doc.graphs.values) {
                add(navigationRow(pane, "graph:${graph.id}", Component.literal(graph.title), 0, icon = "ukn_mindmap") {
                    screen.openGraph(doc.id, graph, this@ArchiveGuidePage)
                })
            }
        }
        GuideResources.previousVersion(doc.id)?.let { previous ->
            add(navigationRow(pane, "revision", GuideRevisionScreen.text("title"), 0, icon = "ukn_history") {
                ForgeHooksClient.pushGuiLayer(Minecraft.getInstance(), GuideRevisionScreen(previous, doc))
            })
        }
        group("metadata", "navigation.metadata") {
            add(paragraph(null, Component.literal(doc.id.toString()), pane.contentWidth))
            for (entry in ArchiveFacets.documentFacets(doc)) {
                val label = ArchiveFacets.describeDocument(entry).name
                add(paragraph("metadata:$entry", ArchiveFacets.text("dimension.${entry.dimension()}").copy()
                    .append("  ·  ").append(label), pane.contentWidth, ink = D.MUTED))
            }
        }
    }

    fun trackSection(reveal: Boolean = false) {
        val active = document?.let { doc ->
            doc.headings.lastOrNull {
                it.level <= 4 && reader.isPast(HumanisticDeclarationOpening.readingAnchor(doc.id, it.anchor))
            }?.anchor
        }
        if (active == currentHeading && !reveal) return
        currentHeading = active
        if (active != null && (reveal || !screen.contents.isFocused)) screen.contents.reveal(active)
    }

    fun navigate(id: GuideId, anchor: String) {
        if (comparePane == null) screen.openGuideDocument(id, anchor) else screen.openComparedDocument(id, anchor)
        if (anchor.isNotEmpty() && document?.id == id) openAdvanced(anchor)
    }

    fun isTrainingDocument() = document?.id?.toString() == TrainingRuntime.KNOWLEDGE_DOCUMENT

    fun trainingAction(step: String): ResearchArea? {
        if (!isTrainingDocument()) return null
        return reader.actionBounds { it.trainingStep == step }
    }

    private fun navigationLines(label: Component, width: Int, limit: Int): List<FormattedCharSequence>? {
        val lines = font.split(label, width)
        if (lines.size !in 2..limit) return null
        val lastWidth = font.width(lines.last())
        if (lastWidth * 3 >= width) return lines
        // Keep the font's own line breaks and never make the row taller to fix a short last line.
        val balanced = font.split(label, (width * 3 / 4).coerceAtLeast(1))
        return if (balanced.size == lines.size && font.width(balanced.last()) > lastWidth) balanced else lines
    }

    private fun navigationRow(pane: ArchivePane, id: Any, label: Component, depth: Int,
                              selected: () -> Boolean = { false }, icon: String? = null,
                              branch: Spring? = null, count: Int? = null, chapter: Boolean = false, run: () -> Unit): Block {
        val width = pane.contentWidth
        val scale = pane.textScale
        val lineHeight = ceil(font.lineHeight * scale).toInt()
        val indent = (depth * 7).coerceAtMost(width / 5)
        val start = indent + when {
            chapter -> 14
            icon != null -> 20
            branch != null -> 16
            else -> 6
        }
        val suffix = count?.toString()
        val countWidth = if (suffix == null) 0 else ceil(font.width(suffix) * scale).toInt() + 6
        val countText = suffix?.let { D.fitLabel(font, Component.literal(it), countWidth - 6, scale) }
        val available = width - start - countWidth - 4
        val overflow = font.width(label) * scale > available
        val fullLines = if (overflow && branch == null && pane.height >= 160 && available > 0) {
            navigationLines(label, (available / scale).toInt().coerceAtLeast(1), if (chapter) 3 else 2)
        } else null
        val lines = fullLines ?: listOf(D.fitLabel(font, label, available, scale))
        val textHeight = lineHeight + (lines.size - 1) * (lineHeight + 2)
        val rowHeight = maxOf(textHeight + 6, 18) + if (branch != null) 3 else 0
        val description = if (suffix == null) label else label.copy().append("  $suffix")
        val action = Action(id, description, 0, 0, width, rowHeight, run).also {
            it.tooltip = overflow && fullLines == null
        }
        val ink = if (chapter) D.GOLD else D.CYAN
        return Block(id, rowHeight, listOf(action)) { g, x, y, mx, my, now ->
            val active = selected()
            pane.hover(action, g, x, y, mx, my, now, ink = ink, selected = active && !chapter,
                drawLabel = false, flatChrome = true)
            val middle = y + rowHeight / 2
            if (active && chapter) narrateHit(pane, action, middle)
            val textY = y + (rowHeight - textHeight) / 2 + if (pane.isActionPressed(action)) 1 else 0
            if (chapter || depth > 0) {
                g.fill(x + 4, y, x + 5, y + rowHeight, D.LINE)
                if (chapter && active) {
                    g.fill(x + 3, middle - 4, x + 6, middle + 4, ink)
                    g.fill(x + 6, middle - 1, x + 11, middle + 1, ink)
                } else if (chapter) {
                    g.fill(x + 4, middle, x + if (depth == 0) 10 else 7, middle + 1, D.DIVIDER)
                }
            }
            if (active && !chapter) g.fill(x + 2, y + 3, x + 5, y + rowHeight - 3, ink)
            if (icon != null) StellarResearchVectors.icon(g, icon, x + indent + 5.0, middle - 6.0, 12.0)
            if (branch != null) {
                if (screen.reducedMotion()) branch.snap(branch.target()) else branch.update(now)
                StellarResearchVectors.control(g, "archive_branch", x + 2.0, middle - 5.0,
                    10.0, D.MUTED, branch.value().toDouble())
            }
            val textInk = if (active) ink else if (depth > 0) D.BODY else D.TEXT
            for (i in lines.indices) D.label(g, font, lines[i], x + start, textY + i * (lineHeight + 2), textInk, scale)
            if (countText != null) D.label(g, font, countText, x + width - countWidth + 2, textY, D.MUTED, scale)
        }
    }

    fun body(): List<Block> {
        if (GuideResources.latestBuild == null) {
            val span = reader.contentWidth
            return listOf(Block("nexus-pending", 153, emptyList()) { g, x, y, _, _, _ ->
                g.fill(x, y + 9, x + span / 2, y + 28, D.LINE)
                g.fill(x, y + 38, x + span * 2 / 5, y + 46, D.LINE)
                for (line in 0..5) {
                    val top = y + 67 + line * 13
                    g.fill(x, top, x + if (line == 2 || line == 5) span * 2 / 3 else span, top + 6, D.LINE)
                }
            })
        }
        val doc = document?.takeIf(GuideDocument::publiclyReadable)
            ?: return listOf(paragraph(null, text("missing", selected.toString()), reader.contentWidth))
        val fullWidth = reader.contentWidth
        val authoredMargins = doc.body.asSequence().flatMap(::walk)
            .filter { it.component == GuideCompiler.ANNOTATION && argument(it, "placement") == "margin" }
            .groupBy { argument(it, "target").removePrefix("#").ifBlank { null } }
        val notes = GuidePrivateNotes.forDocument(doc.id.toString(), personalWorkspace)
        personalMarks = notes.associateBy(::privateMark)
        val noteNodes = mutableMapOf<Any, MutableList<GuideNote>>()
        val noteRanges = java.util.IdentityHashMap<GuideNode, MutableList<Pair<IntRange, GuideNote>>>()
        fun visualMarks(node: GuideNode, prefix: String = "") = noteRanges[node].orEmpty().map { (range, note) ->
            ArchiveTextMarks.Mark((range.first + prefix.length)..(range.last + prefix.length),
                note.appearance ?: if (note.kind == GuideNoteType.MARKER) GuideMarkStyle.EDGE else GuideMarkStyle.UNDERLINE,
                note.color ?: GuideNoteColor.GOLD, note.modifiedAt)
        }
        val unresolved = arrayListOf<GuideNote>()
        val placed = hashSetOf<Any>()
        val texts = arrayListOf<Pair<GuideNode, String?>>()
        var heading: String? = null
        for (node in doc.body.asSequence().flatMap(::walk)) {
            if (node.kind == GuideKind.HEADING) heading = node.target
            if (node.kind in prose || node.kind == GuideKind.CELL) texts += node to heading
        }
        val byBlock = texts.groupBy { it.first.annotationBlockId() }
        for (note in notes) {
            val ranges = note.ranges.orEmpty()
            if (ranges.isNotEmpty()) {
                val resolved = ranges.mapNotNull { anchor ->
                    fun locate(candidates: List<Pair<GuideNode, String?>>, exact: Boolean) = candidates.mapNotNull { (node, _) ->
                        anchor.resolve(node.plainText(), exact)?.let { node to it }
                    }
                    val identified = byBlock[anchor.block].orEmpty()
                    if (anchor.block.startsWith("id:")) {
                        val (node, _) = identified.singleOrNull() ?: return@mapNotNull null
                        anchor.resolveInStableBlock(node.plainText())?.let { node to it }
                    } else {
                        val preferred = identified.filter { it.second == anchor.section }
                        val matches = locate(preferred, preferred.size == 1).ifEmpty {
                            locate(identified, identified.size == 1)
                        }.ifEmpty { locate(texts, false) }
                        matches.singleOrNull()
                    }
                }
                if (resolved.size != ranges.size) unresolved += note
                else {
                    for ((node, span) in resolved) noteRanges.getOrPut(node, ::arrayListOf) += span to note
                    if (note.kind == GuideNoteType.NOTE) noteNodes.getOrPut(resolved.first().first, ::arrayListOf) += note
                }
                continue
            }
            val key = when {
                note.quote != null || note.node != null -> {
                    val candidates = texts.filter { (node, section) -> when {
                        note.node != null -> node.stableId() == note.node
                        else -> section == note.anchor
                    } && (note.quote == null || note.quote.resolve(node.plainText()) != null) }
                    if (candidates.isNotEmpty()) candidates.singleOrNull()?.first
                    else note.quote?.let { quote ->
                        if (quote.before.isEmpty() && quote.after.isEmpty()) null
                        else texts.singleOrNull { (node, _) -> quote.resolve(node.plainText(), requireContext = true) != null }?.first
                    }
                }
                note.anchor != null && doc.hasAnchor(note.anchor) -> note.anchor
                note.anchor == null -> doc.id
                else -> null
            }
            if (key == null) unresolved += note else {
                noteNodes.getOrPut(key, ::arrayListOf) += note
                if (key is GuideNode) note.quote?.resolve(key.plainText())?.let {
                    noteRanges.getOrPut(key, ::arrayListOf) += it to note
                }
            }
        }
        val marginWidth = if (!screen.focusedReader && fullWidth >= maxOf(490, (400 * readingScale).roundToInt() + 151) &&
            (authoredMargins.isNotEmpty() || noteNodes.isNotEmpty())) 151 else 0
        fun width(policy: KnowledgeWidth) =
            ArchiveLayout.contentWidth(fullWidth - marginWidth, Config.knowledgeWidth(), policy,
                Config.knowledgeReadingWidth(), readingScale)
        val w = width(KnowledgeWidth.READING)
        val dataWidth = width(KnowledgeWidth.WIDE)
        val coverWidth = width(KnowledgeWidth.FULL_WIDTH)
        val leading = Config.knowledgeLineSpacing()
        val theme = DEFAULT_THEME.overlay(library.textTheme(doc, highContrast))
        val values = listOf("stellar.reserve", "stellar.batches", "stellar.parallel", "stellar.research", "stellar.state", "stellar.running")
            .mapNotNull { field -> reading(field)?.let { field to it } }.toMap() +
            if (doc.id.namespace == "gt_shanhai" && doc.id.path.startsWith("guixu"))
                com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArchiveReadouts.knowledgeValues else emptyMap()
        val locale = numberLocale()
        val unavailable = text("unavailable").string
        if (staticWidth != dataWidth) {
            staticWidth = dataWidth
            materialBlocks = null
            recipeBlocks = null
        }
        noteTargets.clear()
        lastAnchorRevision = -1
        noteLocations.clear()
        return buildList {
            var ordinal = 0
            var section: String? = null
            fun attach(from: Int, blockId: Any?, node: GuideNode? = null, blockWidth: Int = w) {
                val authored = if (blockId == null || blockId is String) {
                    authoredMargins[blockId].orEmpty().takeIf { placed.add(blockId ?: doc.id) }.orEmpty()
                } else emptyList()
                val personal = blockId?.let(noteNodes::remove).orEmpty() + node?.let(noteNodes::remove).orEmpty()
                if (authored.isEmpty() && personal.isEmpty()) return
                val original = if (marginWidth > 0) getOrNull(from) else null
                val width = if (marginWidth == 0) blockWidth else marginWidth - 9
                val cards = authored.mapIndexed { i, mark ->
                    val label = argument(mark, "author").ifBlank { text("notes.annotation").string }
                    val body = mark.children.joinToString("\n") { it.plainText() }
                    noteCard(listOf(selected, blockId, i), label, body, width, false)
                } + personal.map { note ->
                    noteLocations.putIfAbsent(note.id, original?.id ?: note.id)
                    noteCard(note.id, text("notes.title").string, note.body, width, true) { editNote(note) }
                }
                if (original == null) addAll(cards)
                else {
                    var top = 0
                    val positioned = cards.map { card -> (top to card).also { top += card.height } }
                    val left = blockWidth + 9
                    val actions = positioned.flatMap { (y, card) -> card.actions.map {
                        Action(it.id, it.label, left + it.left, y + it.top, it.width, it.height, it.run)
                    } }
                    this[from] = Block(original.id, maxOf(original.height, top), original.actions + actions, original.text) {
                            g, x, y, mx, my, now ->
                        original.draw(g, x, y, mx, my, now)
                        positioned.forEach { (dy, card) -> card.draw(g, x + left, y + dy, mx, my, now) }
                    }.also { it.sticky = original.sticky }
                }
            }
            fun center(from: Int, blockWidth: Int) {
                for (i in from until size) this[i].left = (fullWidth - marginWidth - blockWidth) / 2
            }
            fun declarationControls() {
                if (doc.id != HumanisticDeclarationOpening.DOCUMENT || comparePane != null) return
                val enabled = Config.declarationAutoplay()
                add(control(reader, "declaration-replay", HumanisticDeclarationOpening.text("opening_replay"),
                    width = coverWidth, run = screen::replayDeclarationOpening))
                add(control(reader, "declaration-autoplay", HumanisticDeclarationOpening.text(
                    if (enabled) "opening_auto_on" else "opening_auto_off"), enabled, coverWidth) {
                    Config.setDeclarationAutoplay(!enabled)
                    refreshBody()
                })
            }
            val headerIndex = doc.body.indexOfFirst { it.component?.toString() == "ukn:archive-header" }
            // Keep the actual heading, including its anchor, text selection and annotations.
            val coverTitle = doc.body.getOrNull(headerIndex + 1)?.takeIf {
                headerIndex <= 0 && it.kind == GuideKind.HEADING && it.number == 1 && it.plainText() == doc.title &&
                    doc.metadata["cover"] == null && doc.metadata["icon"] == null && doc.id != StellarEngineeringArchive.STAR_LIFTER
            }
            fun addCover(id: Any) {
                add(header(doc, id, coverWidth, coverTitle != null))
                if (coverTitle == null) declarationControls()
                views(doc, coverWidth)?.let(::add)
            }
            if (headerIndex < 0) addCover("archive-header:${doc.id}")
            attach(0, null, blockWidth = coverWidth)
            attach(0, doc.id, blockWidth = coverWidth)
            center(0, coverWidth)
            unresolved.forEach { note ->
                add(noteCard(note.id, text("notes.orphan").string, note.body, w, true) { editNote(note, true) }
                    .also { it.left = (fullWidth - marginWidth - w) / 2 })
            }
            fun render(node: GuideNode, depth: Int = 0, prefix: String = "",
                       inherited: RichStyle = RichStyle.EMPTY, alignment: NativeRichTextBlock.Align = NativeRichTextBlock.Align.LEFT,
                       annotation: GuideRichContent.Annotation? = null, quote: Boolean = false) {
                if (node.component == GuideCompiler.ANNOTATION && argument(node, "placement") == "margin") return
                if (node.kind == GuideKind.HEADING) section = node.target
                val id = node.stableId() ?: "body-${ordinal++}"
                val from = size
                if (node.kind in prose) noteTargets[id] = NoteTarget(node, section, prefix)
                noteRanges[node].orEmpty().forEach { (_, note) -> noteLocations.putIfAbsent(note.id, id) }
                val component = node.component?.toString()
                val blockWidth = when {
                    component == "ukn:archive-header" || component == "uge:mindmap" || component == "uge:flowchart" ||
                        component == "uge:interactive-demo" || component == "uge:svg" -> coverWidth
                    node.kind == GuideKind.ROW || component == "gt_shanhai:engineering" -> dataWidth
                    else -> w
                }
                val inset = (depth * 9).coerceAtMost(blockWidth / 3)
                val align = node.richStyle.alignment?.let { NativeRichTextBlock.Align.valueOf(it.name) } ?: alignment
                fun content(part: GuideNode, style: RichStyle = inherited, lead: String = ""): GuideRichContent {
                    val ranges = noteRanges[part].orEmpty().map { (span, note) ->
                        span to GuideAnnotationRef(privateMark(note), "private_${(note.color ?: GuideNoteColor.GOLD).name.lowercase(Locale.ROOT)}")
                    }
                    return GuideRichContent.lower(GuideAnnotationLayout.mark(part, ranges), style, annotation, theme,
                        values, lead, unavailable, ::describe, { GuideResources.image(it, doc) }) { target ->
                        resolve(target, part.origin)?.destinations?.firstOrNull()?.let { library.documents[it.document]?.title }
                    }
                }
                fun renderChild(child: GuideNode, level: Int = depth, lead: String = "") =
                    render(child, level, lead, inherited, align, annotation, quote)
                when (node.kind) {
                    GuideKind.HEADING -> add(richParagraph(node.target, content(node, RichStyle(inherited.color(), true,
                        inherited.italic(), inherited.underlined(), inherited.strikethrough(), inherited.obfuscated(),
                        inherited.font(), inherited.token())), w, inset, align, locale,
                        D.TEXT, gap = if (node.number <= 2) 6 else 4, size = D.headingSize(node.number),
                        top = when {
                            node === coverTitle -> if (reader.height < 215) 4 else 7
                            node.number <= 2 -> if (reader.height < 215) 7 else 13
                            else -> 8
                        }, leading = 3,
                        marks = visualMarks(node)))
                    GuideKind.PARAGRAPH, GuideKind.CODE_BLOCK -> add(richParagraph(id, content(node, lead = prefix),
                        w, inset + if (quote) 10 else 0, align, locale,
                        if (quote) D.GOLD else D.BODY, gap = Config.knowledgeParagraphSpacing(),
                        quote = quote, top = if (quote) 4 else 0, leading = leading,
                        marks = visualMarks(node, prefix)))
                    GuideKind.RICH_TEXT -> {
                        val style = node.richStyle.resolve(inherited, theme, values)
                        val action = node.richStyle.action ?: annotation?.action
                        val tooltip = node.richStyle.tooltip ?: annotation?.tooltip
                        val mark = if (action == null && tooltip == null) null else GuideRichContent.Annotation(action, tooltip)
                        node.children.forEach { render(it, depth, "", style, align, mark, quote) }
                    }
                    GuideKind.BULLETS, GuideKind.ORDERED -> node.children.forEachIndexed { index, child ->
                        renderChild(child, depth + 1, if (node.kind == GuideKind.ORDERED) "${node.number + index}. " else "• ")
                    }
                    GuideKind.QUOTE -> node.children.forEach { render(it, depth, "", inherited, align, annotation, true) }
                    GuideKind.LIST_ITEM -> node.children.filter { it.kind != GuideKind.TASK }.forEachIndexed { i, child ->
                        val task = node.children.firstOrNull { it.kind == GuideKind.TASK }
                        renderChild(child, depth, if (i == 0) prefix + when (task?.number) {
                            0 -> "☐ "
                            1 -> "☑ "
                            else -> ""
                        } else "")
                    }
                    GuideKind.RULE -> add(Block(id, 12, emptyList()) { g, x, y, _, _, _ -> g.fill(x, y + 4, x + w, y + 5, D.LINE) })
                    GuideKind.TABLE -> node.children.forEach { renderChild(it) }
                    GuideKind.ROW -> {
                        node.children.forEachIndexed { index, cell -> noteTargets[id to index] = NoteTarget(cell, section) }
                        add(tableRow(id, node, blockWidth, locale, { visualMarks(it) }) { content(it) })
                        node.children.forEach { cell ->
                            noteRanges[cell].orEmpty().forEach { (_, note) -> noteLocations.putIfAbsent(note.id, id) }
                            attach(from, null, cell, blockWidth)
                        }
                    }
                    GuideKind.FOOTNOTE -> {
                        add(paragraph("footnote-${node.target}",
                            Component.literal("[${node.number.takeIf { it > 0 } ?: node.target}]"), w, inset, D.MUTED))
                        node.children.forEach { renderChild(it, depth + 1) }
                        footnoteReturn?.takeIf { it.first == selected }?.let { (_, offset) ->
                            add(control(reader, id, Component.translatable("gui.back")) { reader.jump(offset) })
                        }
                    }
                    GuideKind.COMPONENT -> when (component) {
                        "ukn:archive-header" -> addCover(id)
                        "uge:callout" -> {
                            val kind = argument(node, "type")
                            val ink = if (kind in setOf("warning", "danger", "error")) D.ALERT else D.CYAN
                            argument(node, "title").takeIf(String::isNotBlank)?.let {
                                add(paragraph(id, Component.literal(it).withStyle(ChatFormatting.BOLD), w, inset, ink))
                            }
                            node.children.forEach { renderChild(it, depth + 1) }
                        }
                        "uge:fold" -> {
                            val sectionKey = doc.id to argument(node, "id")
                            val open = sectionKey in expandedSections
                            val label = Component.literal(if (open) "⌄  " else "›  ").append(argument(node, "title"))
                            add(control(reader, id, label, open, w) {
                                if (!expandedSections.add(sectionKey)) expandedSections.remove(sectionKey)
                                refreshBody()
                            })
                            if (open) node.children.forEach { renderChild(it, depth + 1) }
                        }
                        "uge:annotation" -> {
                            val author = argument(node, "author")
                            val above = argument(node, "target")
                            val title = author.ifBlank { above }
                            if (title.isNotBlank()) add(paragraph(id, Component.literal(title), w, inset + 8, D.MUTED))
                            node.children.forEach { renderChild(it, depth + 1, "│ ") }
                        }
                        "uge:mindmap", "uge:flowchart" -> doc.graphs[id]?.let { graph ->
                            add(control(reader, id, Component.literal(graph.title), width = blockWidth) {
                                screen.openGraph(doc.id, graph, this@ArchiveGuidePage)
                            })
                        }
                        "uge:svg" -> {
                            val source = GuideId.parse(argument(node, "src"))
                            val label = argument(node, "title").takeIf(String::isNotBlank)?.let(Component::literal)
                                ?: text("connections.blueprint")
                            add(vector(id, source, node.target.ifBlank { null }, label, blockWidth))
                        }
                        "uge:interactive-demo" -> if (argument(node, "scenario") == "gt_shanhai:stellar_capture") {
                            if (registeredRecipe() != null) add(control(reader, id, text("capture.title"), width = blockWidth) { openAdvanced(id) })
                            else add(paragraph(id, text("capture.unavailable"), blockWidth, ink = D.MUTED))
                        }
                        "gt_shanhai:structure-preview" -> {
                            com.dishanhai.gt_shanhai.client.guide.GuideStructureScreen.definition(argument(node, "machine"))?.let { definition ->
                                add(control(reader, id, Component.translatable("gt_shanhai.guixu.archive.structure_preview"), width = blockWidth) {
                                    com.dishanhai.gt_shanhai.client.guide.GuideStructureScreen.open(definition)
                                })
                            }
                        }
                        "gt_shanhai:engineering" -> {
                            val view = argument(node, "view")
                            if (view == "materials") addAll(materialBlocks ?: materials(blockWidth).also { materialBlocks = it })
                            else if (view == "recipe") {
                                val registered = registeredRecipe()
                                val cached = recipeBlocks?.takeIf { it.first === registered }?.second
                                addAll(cached ?: recipe(blockWidth, registered).also { recipeBlocks = registered to it })
                            }
                            else {
                                val action = screen.guideView(view)
                                val label = if (view == "guixu_memorial")
                                    Component.translatable("gt_shanhai.guixu.memorial.title") else text("view.$view")
                                if (action != null) add(control(reader, id, label, width = blockWidth, run = action))
                                else if (view in setOf("records", "research", "orientation"))
                                    add(paragraph(id, text("onsite"), blockWidth, ink = D.MUTED))
                            }
                        }
                        else -> node.children.forEach { renderChild(it) }
                    }
                    else -> Unit
                }
                if (size > from && node.kind !in containers) {
                    attach(from, id, node, blockWidth)
                    center(from, blockWidth)
                }
                if (node === coverTitle) {
                    coverHeight = sumOf { it.height }
                    val controls = size
                    declarationControls()
                    center(controls, coverWidth)
                }
            }
            doc.body.forEach { render(it) }
            val trailing = size
            add(control(reader, "new-note", text("notes.add"), width = w) { newNote() })
            for (missing in authoredMargins.keys.filterNotNull().filterNot(placed::contains)) {
                authoredMargins.getValue(missing).forEachIndexed { index, node ->
                    add(noteCard(listOf(selected, missing, index), text("notes.unresolved", missing).string,
                        node.children.joinToString("\n") { it.plainText() }, w, false))
                }
            }
            center(trailing, w)
        }
    }

    private fun walk(node: GuideNode): Sequence<GuideNode> = sequenceOf(node) + node.children.asSequence().flatMap(::walk)
    private fun privateMark(note: GuideNote) = GuideId("uge", "private_notes/${note.id}")
    private fun documentRevision(doc: GuideDocument) = doc.metadata["revision"]?.toString()
        ?: doc.origin?.resource?.let { GuideResources.latestBuild?.resources?.get(it)?.hash }

    fun openNotebook() {
        ForgeHooksClient.pushGuiLayer(Minecraft.getInstance(), GuideNotebookScreen(::jumpNote,
            { navigate(it.document, it.anchor.orEmpty()) }, ::annotationsChanged, workspace = personalWorkspace))
    }

    private fun jumpNote(note: GuideNote) {
        val id = GuideId.parse(note.document)
        val anchor = note.anchor?.takeIf { library.canOpen(GuideDestination(id, it)) }.orEmpty()
        if (comparePane == null) screen.openGuideDocument(id, anchor) else screen.openComparedDocument(id, anchor)
        if (selected == id) reader.jumpTo(noteLocations[note.id] ?: note.id)
    }

    private fun annotationsChanged() {
        knownNotes = GuidePrivateNotes.all(personalWorkspace)
        notesLoading = GuidePrivateNotes.loading(personalWorkspace)
        if (query.isNotBlank()) updateSearch(query)
        refreshBody()
        if (comparePane == null) screen.refreshGuideIndex()
        screen.refreshGuideContents()
    }

    private fun refreshBody() {
        if (comparePane == null) screen.refreshGuideBody() else screen.refreshComparison()
    }

    fun relateSelection(anchor: KnowledgeConnectionsScreen.MenuAnchor?) {
        val phrase = reader.selectedText().trim().take(80)
        val snapshot = library
        val source = selected
        val generation = reader.selectionRevision
        val client = Minecraft.getInstance()
        CompletableFuture.supplyAsync({
            val matching = snapshot.search(phrase, 8).asSequence().map {
                GuideDestination(it.id, it.anchor.ifBlank { null })
            }
            val other = snapshot.documents.values.asSequence().filter { it.id != source && it.publiclyReadable }
                .map { GuideDestination(it.id) }
            (matching + other).distinct().take(64).mapNotNull { dest -> snapshot.preview(dest)?.let { dest to it.title } }.toList()
        }, Util.backgroundExecutor()).thenAcceptAsync({ targets ->
            if (targets.isNotEmpty() && client.screen === screen && source == selected && generation == reader.selectionRevision) {
                screen.openViewMenu(text("selection.relate"), targets.map { (dest, title) ->
                    Component.literal(title) to { newNote(true, GuideNoteType.REFERENCE, dest.toString()) }
                }, anchor)
            }
        }, client)
    }

    fun canAnnotate(): Boolean {
        if (lastAnchorRevision == reader.selectionRevision) return lastAnchorValid
        lastAnchorRevision = reader.selectionRevision
        val selection = reader.selectedBlocks().filter { pick ->
            pick.rendered.substring(pick.offsets.first, pick.offsets.last + 1).isNotBlank()
        }
        if (selection.size !in 1..256) {
            lastAnchorRanges = emptyList()
            lastAnchorValid = false
            return false
        }
        val ranges = selection.mapNotNull { picked ->
            val target = noteTargets[picked.id] ?: return@mapNotNull null
            val source = target.node.plainText()
            if (picked.rendered != target.prefix + source) return@mapNotNull null
            val start = (picked.offsets.first - target.prefix.length).coerceAtLeast(0)
            val end = picked.offsets.last + 1 - target.prefix.length
            val quote = GuideNoteQuote.capture(source, start, end) ?: return@mapNotNull null
            GuideTextAnchor(target.node.annotationBlockId(), target.section, start, end, quote)
        }
        lastAnchorRanges = ranges
        lastAnchorValid = ranges.size == selection.size
        return lastAnchorValid
    }

    fun newNote(useSelection: Boolean = false, type: GuideNoteType = GuideNoteType.NOTE, reference: String? = null) {
        val doc = document ?: return
        val anchored = useSelection && reader.hasSelection
        if (anchored && !canAnnotate() || !anchored && (type != GuideNoteType.NOTE || reassociating != null)) {
            Minecraft.getInstance().player?.displayClientMessage(text("notes.select"), true)
            return
        }
        val ranges = if (anchored) lastAnchorRanges else emptyList()
        val anchor = ranges.firstOrNull()?.section ?: if (comparePane == null) screen.guideAnchor() else screen.comparisonAnchor()
        val prior = reassociating
        reassociating = null
        val note = (prior ?: GuideNote(document = doc.id.toString(), anchor = anchor, node = null, quote = null,
            body = "", type = type, reference = reference)).copy(document = doc.id.toString(), anchor = anchor,
            node = null, quote = null, revision = documentRevision(doc), ranges = ranges.takeIf { it.isNotEmpty() })
        if (prior == null && type != GuideNoteType.NOTE && type != GuideNoteType.REFERENCE) {
            GuidePrivateNotes.update(note, false, personalWorkspace) { saved ->
                if (NexusPersonalWorkspace.current().scope != personalWorkspace.scope) return@update
                if (saved) annotationsChanged()
                else Minecraft.getInstance().player?.displayClientMessage(text("notes.error"), true)
            }
        } else editNote(note)
    }

    private fun editNote(note: GuideNote, orphan: Boolean = false) {
        if (comparePane == null) screen.contents.reveal("private:${note.id}")
        ForgeHooksClient.pushGuiLayer(Minecraft.getInstance(), GuideNoteEditor(note, ::annotationsChanged,
            if (!orphan) null else { {
                reassociating = note
                Minecraft.getInstance().player?.displayClientMessage(text("notes.select"), true)
            } }, workspace = personalWorkspace))
    }

    internal fun resumeDraft() {
        val doc = document ?: return
        GuideNoteEditor.resume(doc.id.toString(), ::annotationsChanged, personalWorkspace)?.let {
            ForgeHooksClient.pushGuiLayer(Minecraft.getInstance(), it)
        }
    }

    private fun noteCard(id: Any, title: String, content: String, width: Int, private: Boolean,
                         edit: (() -> Unit)? = null): Block {
        val open = id in expandedNotes
        val editWidth = if (edit != null) 21 else 0
        val button = Action(id, Component.literal(title), 0, 0, width - editWidth, D.CONTROL) {
            if (!expandedNotes.add(id)) expandedNotes.remove(id)
            refreshBody()
        }
        val editAction = edit?.let { Action("edit:$id", text("notes.edit"), width - editWidth, 0, editWidth, D.CONTROL, it) }
        val body = if (open) paragraph(null, Component.literal(content), (width - 12).coerceAtLeast(1),
            ink = D.MUTED) else null
        val ink = if (private) D.GOLD else D.CYAN
        val height = D.CONTROL + (body?.height ?: 0) + 4
        return Block(id, height, listOfNotNull(button, editAction)) { g, x, y, mx, my, now ->
            g.fill(x, y, x + width, y + height - 2, D.WELL)
            g.fill(x, y, x + 2, y + height - 2, ink)
            reader.hover(button, g, x, y, mx, my, now, ink = ink)
            if (editAction != null) {
                reader.hover(editAction, g, x, y, mx, my, now, ink = ink, drawLabel = false)
                StellarResearchVectors.icon(g, "ukn_note", (x + width - 17).toDouble(), (y + 3).toDouble(), 14.0)
            }
            body?.draw?.invoke(g, x + 6, y + D.CONTROL + 2, mx, my, now)
        }
    }

    private fun header(document: GuideDocument, id: Any, width: Int, titleInBody: Boolean): Block {
        val department = BrandRegistry.find(document.metadata["department"]?.toString()?.substringAfter(':').orEmpty())
            ?: BrandRegistry.GROUP
        val declaration = document.id == HumanisticDeclarationOpening.DOCUMENT
        val iconId = document.metadata["icon"]?.toString()?.let(ResourceLocation::tryParse)
            ?: screen.controller?.itemKey?.takeIf { document.id == StellarEngineeringArchive.STAR_LIFTER }
        val icon = iconId?.let(ForgeRegistries.ITEMS::getValue)?.defaultInstance?.takeUnless { it.isEmpty }
        val cover = document.metadata["cover"]?.toString()?.let(ResourceLocation::tryParse)?.takeIf {
            it.path.startsWith("textures/") && it.path.endsWith(".png") && Minecraft.getInstance().resourceManager.getResource(it).isPresent
        }
        val style = Cover.entries.firstOrNull { it.name.equals(document.metadata["cover_type"]?.toString(), true) } ?: Cover.TEXT
        val engineering = comparePane == null && document.id == StellarEngineeringArchive.STAR_LIFTER &&
            style in setOf(Cover.ENGINEERING, Cover.MODEL, Cover.BLUEPRINT)
        val mode = ArchiveLayout.cover(reader.height, width, engineering || cover != null, screen.expandedCover)
        val compact = mode == ArchiveLayout.Cover.COMPACT
        val expanded = mode == ArchiveLayout.Cover.EXPANDED
        val budget = ArchiveLayout.coverBudget(reader.height, mode)
        val coverWidth = if (compact) 0 else minOf((width * .37f).roundToInt(), budget * 2)
        val strip = titleInBody && !declaration
        val textLeft = when {
            strip -> 0
            icon == null && !declaration -> 6
            else -> 36
        }
        val textWidth = (width - textLeft - coverWidth - if (strip) 0 else 8).coerceAtLeast(1)
        val preferredTitleScale = (if (compact) D.BODY_SIZE * 1.8f else D.COVER_SIZE) * readingScale / font.lineHeight
        val titleText = Component.literal(document.title)
        val titleScale = if (declaration) (textWidth.toFloat() / font.width(titleText).coerceAtLeast(1))
            .coerceIn(preferredTitleScale * .8f, preferredTitleScale) else preferredTitleScale
        val title = if (titleInBody) emptyList() else font.split(titleText, (textWidth / titleScale).toInt().coerceAtLeast(1))
        val tag = document.metadata["subtitle"]?.toString().orEmpty()
        val code = document.metadata["designation"]?.toString().orEmpty()
        val fields = listOfNotNull(document.metadata["archive"], document.metadata["revision"],
            document.metadata["knowledge_level"], D.ui("access_public").string)
        val badge = Component.literal(fields.joinToString("  ·  "))
        val captionScale = maxOf(1f, D.CAPTION_SIZE * screen.interfaceScale / font.lineHeight)
        val captionHeight = ceil(font.lineHeight * captionScale).toInt()
        val captionWidth = (textWidth / captionScale).toInt().coerceAtLeast(1)
        val nameHeight = ceil(title.size * font.lineHeight * titleScale).toInt()
        val titleTop = if (compact) 7 else if (expanded) 24 else captionHeight + 9
        val showCode = (!compact || declaration) && code.isNotEmpty()
        val showTag = (!compact || declaration) && tag.isNotEmpty()
        val designationLines = if (showCode) font.split(Component.literal(code), captionWidth) else emptyList()
        val tagLines = if (showTag) font.split(Component.literal(tag), captionWidth) else emptyList()
        val captionTop = titleTop + nameHeight + if (titleInBody) 0 else 3
        val metadataTop = if (strip) 0 else captionTop + (designationLines.size + tagLines.size) * (captionHeight + 2)
        val metadataHeight = maxOf(18, captionHeight + 7)
        val detailsOpen = document.id in expandedMetadata
        val departmentName = department.label()
        val issuer = D.fitLabel(font, departmentName, textWidth, captionScale)
        val metadataWidth = textWidth - 19
        var metadataLabel = if (strip) departmentName.copy().append("  ·  ").append(badge) else badge
        // Keep the archive identifier intact. The hint and expanded panel still include every field.
        for (count in fields.size downTo 1) {
            if (font.width(metadataLabel) * captionScale <= metadataWidth) break
            metadataLabel = Component.literal(fields.take(count).joinToString(" · "))
        }
        val metadata = D.fitLabel(font, metadataLabel, metadataWidth, captionScale)
        val metadataSpan = ceil(font.width(metadata) * captionScale).toInt()
        val details = if (detailsOpen) {
            val values = listOfNotNull(code.takeUnless { showCode }, tag.takeUnless { showTag },
                document.metadata["organization"]?.toString(), departmentName.string, badge.string,
                document.metadata["updated"]?.toString() ?: document.metadata["updated_at"]?.toString(),
                (document.metadata["tags"] as? List<*>)?.joinToString(" · ")).filter(String::isNotBlank)
            val label = Component.literal(values.distinct().joinToString("  ·  "))
            font.split(label, ((width - textLeft - 6) / captionScale).toInt().coerceAtLeast(1))
        } else emptyList()
        val baseHeight = maxOf(metadataTop + metadataHeight + if (strip) 0 else 4,
            if (expanded) budget else if (compact) 0 else minOf(budget, 76))
        val quote = if (declaration) font.split(Component.translatable("gt_shanhai.humanistic.message.future.short"),
            captionWidth) else emptyList()
        val quoteTop = baseHeight + if (details.isEmpty()) 0 else details.size * (captionHeight + 2) + 7
        val lineY = quoteTop + if (quote.isEmpty()) 0 else quote.size * (captionHeight + 2) + 6
        coverHeight = lineY
        val hue = when (style) {
            Cover.OBSERVATION, Cover.IMAGINARY -> D.VIOLET
            Cover.ENGINEERING, Cover.MODEL, Cover.BLUEPRINT, Cover.RESEARCH -> D.GOLD
            else -> D.CYAN
        }
        val preview = if (!engineering || coverWidth == 0) emptyList() else listOf(
            Action("cover-renderer", text("projection.mode"),
                width - 40, baseHeight - 19, 18, 17, screen::switchCoverProjection).also {
                it.available = { screen.coverCanSwitch }
            },
            Action("cover-preview", text("graph.fullscreen"), width - 21, baseHeight - 19, 18, 17, screen::openCoverProjection)
        ).onEach { it.tooltip = true }
        val showMetadata = Action("cover-metadata", text("navigation.metadata"), textLeft, metadataTop,
            textWidth, metadataHeight) {
            val opened = expandedMetadata.add(document.id)
            if (!opened) expandedMetadata.remove(document.id)
            refreshBody()
            if (opened && document.id.toString() == TrainingRuntime.KNOWLEDGE_DOCUMENT) {
                PersonnelTraining.observe("knowledge_expand")
            }
        }.also {
            it.hint = it.label.copy().append("\n").append(departmentName).append("\n").append(badge)
            if (document.id.toString() == TrainingRuntime.KNOWLEDGE_DOCUMENT) it.trainingStep = "knowledge_expand"
        }
        var coverStarted: Long? = null
        val blockId = if (declaration) HumanisticDeclarationOpening.COVER_BLOCK else id
        return Block(blockId, lineY + if (strip) 1 else 4, preview + showMetadata) { g, x, y, mx, my, now ->
            val collapse = coverCollapse
            val secondary = (1 - collapse * 1.6f).coerceAtLeast(0f)
            if (!strip) g.fillGradient(x, y, x + width, y + lineY, D.alpha(hue, .07f * secondary), 0)
            if (declaration && secondary > 0f && Config.ArchiveEffect.VECTOR.enabled()) {
                val clip = screen.nexusClip(reader)
                val left = maxOf(x, clip?.x()?.toInt() ?: x)
                val right = minOf(x + width, clip?.right()?.toInt() ?: x + width)
                val top = maxOf(y, reader.y, clip?.y()?.toInt() ?: y)
                val bottom = minOf(y + lineY, reader.y + reader.height, clip?.bottom()?.toInt() ?: y + lineY)
                if (right > left && bottom > top) {
                    GuideResources.vector(HumanisticDeclarationOpening.ART)?.let { art ->
                        val started = coverStarted ?: now.also { coverStarted = it }
                        val end = art.duration().takeIf(Double::isFinite) ?: 1.7
                        val time = if (screen.reducedMotion()) end else ((now - started) / 1000.0).coerceIn(0.0, end)
                        val ratio = art.aspectRatio().toFloat()
                        val artWidth = minOf(width * .52f, lineY * ratio)
                        val artHeight = artWidth / ratio
                        art.draw(g, time, x + width - artWidth, y + (lineY - artHeight) / 2f,
                            artWidth, artHeight, left, top, right, bottom, DECLARATION_ART_BINDINGS)
                    }
                }
            }
            if (!compact) D.label(g, font, issuer, x + textLeft, y + 5, D.MUTED, captionScale)
            if (declaration) BrandClient.draw(g, department, x + 6f, y + titleTop + 1f, 23f)
            else if (icon != null) {
                D.box(g, x + 6, y + titleTop + 1, 23, 23, D.WELL, D.LINE)
                g.renderItem(icon, x + 9, y + titleTop + 4)
            }
            if (cover != null && coverWidth > 0) {
                val coverSize = minOf(coverWidth, (baseHeight - 8) * 16 / 9)
                g.blit(cover, x + width - (coverWidth + coverSize) / 2, y + 4, 0f, 0f,
                    coverSize, coverSize * 9 / 16, coverSize, coverSize * 9 / 16)
            }
            if (engineering && coverWidth > 0 && secondary > 0f) {
                val drawingHeight = ((baseHeight - 6) * (1 - .42f * collapse)).roundToInt()
                val drawingTop = y + (baseHeight - drawingHeight) / 2
                screen.drawCoverProjection(g, x + width - coverWidth, drawingTop, coverWidth, drawingHeight)
            }
            for (action in preview) {
                if (!action.isAvailable()) continue
                reader.hover(action, g, x, y, mx, my, now, drawLabel = false)
                val glyph = if (action.id == "cover-renderer")
                    (if (screen.vectorCover) "ukn_structure" else "ukn_document") else "ukn_workspace"
                StellarResearchVectors.icon(g, glyph, (x + action.left + 2).toDouble(),
                    (y + action.top + 1).toDouble(), 14.0)
            }
            val left = x + textLeft
            title.forEachIndexed { row, label ->
                D.label(g, font, label, left, y + titleTop + (row * font.lineHeight * titleScale).roundToInt(), D.TEXT, titleScale)
            }
            var cursor = y + captionTop
            for (line in designationLines) {
                D.label(g, font, line, left, cursor, D.MUTED, captionScale)
                cursor += captionHeight + 2
            }
            for (line in tagLines) {
                D.label(g, font, line, left, cursor, D.BODY, captionScale)
                cursor += captionHeight + 2
            }
            reader.hover(showMetadata, g, x, y, mx, my, now, drawLabel = false, flatChrome = true)
            val centerY = y + metadataTop + metadataHeight / 2
            val metadataInk = if (detailsOpen) hue else D.MUTED
            D.label(g, font, metadata, left + 2, centerY - captionHeight / 2, metadataInk, captionScale)
            StellarResearchVectors.control(g, "archive_branch", left + metadataSpan + 6.0, centerY - 5.0,
                10.0, metadataInk, if (detailsOpen) 1.0 else 0.0)
            details.forEachIndexed { index, line ->
                D.label(g, font, line, left, y + baseHeight + 4 + index * (captionHeight + 2), D.BODY, captionScale)
            }
            quote.forEachIndexed { index, line ->
                D.label(g, font, line, left, y + quoteTop + index * (captionHeight + 2), D.BODY, captionScale)
            }
        }
    }

    private enum class Cover { TEXT, ENGINEERING, MODEL, BLUEPRINT, OBSERVATION, RESEARCH, IMAGINARY, ARCHIVE }

    private fun views(doc: GuideDocument, width: Int): Block? {
        val icons = mutableListOf<String>()
        val entries = buildList<Pair<Component, () -> Unit>> {
            fun entry(icon: String, label: Component, action: () -> Unit) {
                icons += icon
                add(label to {
                    selectedView[doc.id] = icon
                    action()
                })
            }
            fun choices(icon: String, label: Component, entries: List<Pair<Component, () -> Unit>>) {
                if (entries.size == 1) entry(icon, label, entries.single().second)
                else {
                    icons += icon
                    add(label.copy().append(" ▾") to {
                        screen.openViewMenu(label, entries.map { (title, action) -> title to {
                            selectedView[doc.id] = icon
                            action()
                        } })
                    })
                }
            }
            if (doc.headings.any { it.anchor == "overview" }) {
                entry("document", text("category.overview")) { navigate(doc.id, "overview") }
            }
            if (doc.body.asSequence().flatMap(::walk).any { it.component?.toString() == "gt_shanhai:engineering" && argument(it, "view") == "structure" }) {
                screen.guideView("structure")?.let { entry("structure", text("category.engineering"), it) }
            }
            val graphGroups = doc.graphs.values.groupBy { graph ->
                when (graph.kind) {
                    GraphDocument.Kind.MINDMAP -> "mindmap"
                    GraphDocument.Kind.ARCHIVE -> "workspace"
                    else -> "process"
                }
            }
            for ((icon, key) in listOf("mindmap" to "category.mindmap", "process" to "category.process",
                "workspace" to "navigation.graphs")) {
                val views = graphGroups[icon].orEmpty().map { graph ->
                    Component.literal(graph.title) to { screen.openGraph(doc.id, graph, this@ArchiveGuidePage) }
                }
                if (views.isNotEmpty()) choices(icon, text(key), views)
            }
            val demos = doc.body.asSequence().flatMap(::walk).filter { it.component?.toString() == "uge:interactive-demo" }.mapNotNull { demo ->
                if (argument(demo, "scenario") == "gt_shanhai:stellar_capture" && registeredRecipe() != null) {
                    text("capture.title") to { openAdvanced(argument(demo, "id")); Unit }
                } else null
            }.toList()
            if (demos.isNotEmpty()) choices("demonstration", text("view.demonstrations"), demos)
        }
        if (entries.size < 2) return null
        val scale = reader.textScale
        val line = ceil(font.lineHeight * scale).toInt()
        val short = reader.height < 215
        val height = maxOf(18, line + 6, ((if (short) 18 else 21) * screen.interfaceScale).roundToInt())
        val gap = if (short) 1 else 3
        val overflow = text("view.more")
        val overflowWidth = ceil(font.width(overflow) * scale).toInt() + 12
        val spans = entries.map { ceil(font.width(it.first) * scale).toInt() }
        val textWidth = spans.sum() + (12 + gap) * entries.size - gap
        val iconsFit = textWidth + 12 * entries.size <= width
        val allFit = textWidth <= width
        val showIcons = iconsFit || !allFit && spans.first() + 24 + gap + overflowWidth <= width
        val actions = buildList {
            var left = 0
            for ((i, entry) in entries.withIndex()) {
                val (label, action) = entry
                val measured = spans[i] + if (showIcons) 24 else 12
                if (!allFit && left + measured + gap + overflowWidth > width) {
                    add(Action("view:overflow", overflow, left, 0, minOf(overflowWidth, width - left), height) {
                        screen.openViewMenu(overflow, entries.drop(i))
                    })
                    break
                }
                add(Action(icons[i], label, left, 0, measured, height, action))
                left += measured + gap
            }
        }
        val glyphs = actions.map { if (showIcons && it.id != "view:overflow") "ukn_${it.id}" else null }
        val labels = actions.mapIndexed { i, action ->
            D.fitLabel(font, action.label, action.width - if (glyphs[i] == null) 12 else 24, scale)
        }
        return Block("document-views", height + if (short) 2 else 4, actions) { g, x, y, mx, my, now ->
            g.fill(x, y + height, x + width, y + height + 1, D.LINE)
            val active = selectedView[doc.id] ?: icons.first()
            val selected = actions.firstOrNull { it.id == active } ?: actions.lastOrNull()
            if (selected != null) {
                val left = selected.left.toFloat()
                val span = selected.width.toFloat()
                if (indicatorDocument != doc.id || screen.reducedMotion()) {
                    viewIndicator.snap(left)
                    viewIndicatorWidth.snap(span)
                } else {
                    if (viewIndicator.target() != left) viewIndicator.setTarget(left, now)
                    if (viewIndicatorWidth.target() != span) viewIndicatorWidth.setTarget(span, now)
                    viewIndicator.update(now)
                    viewIndicatorWidth.update(now)
                }
                indicatorDocument = doc.id
                val edge = x + viewIndicator.value().roundToInt()
                g.fill(edge + 2, y + height - 1, edge + viewIndicatorWidth.value().roundToInt() - 2,
                    y + height + 1, D.CYAN)
            }
            for ((i, button) in actions.withIndex()) {
                val ink = if (button == selected) D.CYAN else D.BODY
                val glyph = glyphs[i]
                val inset = if (glyph == null) 6 else 19
                val top = y + if (reader.isActionPressed(button)) 1 else 0
                reader.hover(button, g, x, y, mx, my, now, drawLabel = false, flatChrome = true)
                if (glyph != null) StellarResearchVectors.icon(g, glyph, x + button.left + 4.0,
                    top + (height - 13) / 2.0, 13.0)
                D.label(g, font, labels[i], x + button.left + inset, top + (height - line) / 2, ink, scale)
            }
        }.also { it.sticky = true }
    }

    private fun vector(id: Any, source: GuideId, part: String?, label: Component, width: Int): Block {
        val height = (width / 3).coerceIn(88, 190)
        val viewportHeight = height - 26
        val state = vectorView(source)
        var origin: GuideSvgScreen.Origin? = null
        val action = Action(id, label, 0, viewportHeight, width, 24) {
            screen.openVector(source, this@ArchiveGuidePage, part, origin)
        }
        return Block(id, height + 12, listOf(action)) { g, x, y, mx, my, now ->
            val pane = reader
            val clip = screen.nexusClip(pane)
            val top = maxOf(y, pane.y, clip?.y()?.toInt() ?: y)
            val bottom = minOf(y + viewportHeight, pane.y + pane.height, clip?.bottom()?.toInt() ?: Int.MAX_VALUE)
            val left = maxOf(x, clip?.x()?.toInt() ?: x)
            val right = minOf(x + width, clip?.right()?.toInt() ?: Int.MAX_VALUE)
            if (bottom > top && right > left) {
                val scene = GuideResources.vector(source)
                val fitWidth = minOf(width.toDouble(), viewportHeight * (scene?.aspectRatio() ?: 1.0))
                val fitHeight = fitWidth / (scene?.aspectRatio() ?: 1.0)
                val paintedWidth = fitWidth * state.zoom
                val paintedHeight = fitHeight * state.zoom
                val imageX = x + (width - paintedWidth) / 2 + state.panX
                val imageY = y + (viewportHeight - paintedHeight) / 2 + state.panY
                val time = if (scene?.animated() == true) state.playback.sample(screen.reducedMotion()) else 0.0
                g.fill(x, top, x + width, bottom, D.WELL)
                val painted = scene?.draw(g, time, imageX.toFloat(), imageY.toFloat(), paintedWidth.toFloat(),
                    paintedHeight.toFloat(), left, top, right, bottom, readings.vectorBindings()) ?: false
                origin = if (painted) GuideSvgScreen.Origin(GuideSvgScreen.Drawing(imageX, imageY, paintedWidth, paintedHeight),
                    Bounds(left, top, right - left, bottom - top), screen.width, screen.height) else null
                if (!painted) D.label(g, font, text("connections.unavailable"), x + 8, top + 8, width - 16, D.GOLD)
            } else origin = null
            pane.hover(action, g, x, y, mx, my, now, flatChrome = false)
        }
    }

    private fun materials(width: Int): List<Block> = buildList {
        val spec = StarLifterStructure.specifications()
        add(paragraph("material-total", text("material.total", screen.displayNumber(spec.blocks().toLong()),
            screen.displayNumber(spec.interfaces().toLong())), width, ink = D.GOLD))
        for (symbol in listOf('~') + ('B'..'M')) {
            val count = StarLifterStructure.templateCount(symbol)
            if (count == 0) continue
            val item = if (symbol == '~') screen.controller?.itemKey?.let(ForgeRegistries.ITEMS::getValue)
                else StarLifterStructure.expectedBlock(symbol).asItem()
            val stack = item?.defaultInstance ?: continue
            val label = text("material.row", stack.hoverName, screen.displayNumber(count.toLong()))
            val lines = font.split(label, (width - 23).coerceAtLeast(1))
            add(Block("material-$symbol", (lines.size * D.LEADING + 5).coerceAtLeast(21), emptyList()) { g, x, y, _, _, _ ->
                g.renderItem(stack, x, y)
                lines.forEachIndexed { index, line -> g.drawString(font, line, x + 23, y + 3 + index * D.LEADING, D.BODY, false) }
            })
        }
    }

    private fun registeredRecipe() =
        Minecraft.getInstance().level?.recipeManager?.byKey(StellarHarvestRecipe.ID)?.orElse(null) as? GTRecipe

    private fun recipe(width: Int, registered: GTRecipe?): List<Block> = buildList {
        val id = StellarHarvestRecipe.ID
        if (registered == null) {
            add(paragraph("recipe-missing", text("recipe.unavailable", id), width, ink = D.MUTED))
            return@buildList
        }
        add(paragraph("recipe-id", Component.literal(id.toString()), width, ink = D.CYAN))
        val recipe = try {
            StellarHarvestRecipe.compile(registered).settlement()
        } catch (_: IllegalArgumentException) {
            add(paragraph("recipe-details", text("recipe.custom"), width, ink = D.MUTED))
            return@buildList
        }
        add(paragraph("recipe-cost", text("recipe.cost", screen.displayNumber(recipe.energy()), registered.duration), width))
        for ((kind, stacks) in listOf("input" to recipe.inputs(), "output" to recipe.outputs())) {
            stacks.entries.sortedBy { it.key.displayName.string }.forEachIndexed { i, (key, amount) ->
                add(paragraph("recipe-$kind-$i", text("recipe.$kind", key.displayName,
                    screen.displayNumber(amount), if (key is AEFluidKey) "mB" else ""), width))
            }
        }
    }

    private fun reading(target: String): Any? = when (target) {
        "stellar.reserve" -> readings.reserve
        "stellar.batches" -> readings.batches
        "stellar.parallel" -> readings.parallel
        "stellar.research" -> readings.research?.toBigIntegerOrNull()
        "stellar.state" -> readings.state?.let { Component.translatable(StarLifterTerminal.TEXT + "state.$it").string }
        "stellar.running" -> readings.running
        else -> null
    }

    private fun numberLocale() = Locale.forLanguageTag(Minecraft.getInstance().languageManager.selected.replace('_', '-'))

    private fun destination(action: GuideTextAction, origin: GuideResourceOrigin?): (() -> Unit)? = when (action.type) {
        GuideTextAction.Type.LINK, GuideTextAction.Type.DOCUMENT -> destination(action.target, origin)
        GuideTextAction.Type.MODEL -> if (action.target == screen.controller?.itemKey?.toString()) screen.guideView("structure") else null
        GuideTextAction.Type.DEMO -> if (action.target in document?.componentAnchors.orEmpty())
            ({ openAdvanced(action.target); Unit }) else null
    }

    private fun resolve(target: String, origin: GuideResourceOrigin?) =
        runCatching { library.resolveLink(target, selected, origin?.resource) }.getOrNull()

    private fun describe(node: GuideNode, action: GuideTextAction?): String? {
        val personal = node.semantics.annotations.firstNotNullOfOrNull { personalMarks[it.id] }
        if (personal != null) return personal.body.take(300)
        val annotations = node.semantics.annotations.mapNotNull { library.annotation(it.id) }.distinct().take(3)
        if (annotations.isNotEmpty()) return annotations.joinToString("\n").take(650)
        node.semantics.summary?.let { return it.take(300) }
        if (action == null || !node.semantics.preview) return null
        val link = resolve(action.target, node.origin) ?: return null
        link.reference.url?.let { return it.host }
        val destination = link.destinations.firstOrNull() ?: return null
        val doc = library.documents[destination.document] ?: return null
        val preview = library.preview(destination)
        return listOfNotNull(preview?.title ?: doc.title, doc.metadata["department"] as? String,
            doc.metadata["knowledge_level"] as? String, preview?.excerpt?.takeIf(String::isNotBlank))
            .joinToString("\n").take(420)
    }

    private fun destination(target: String, origin: GuideResourceOrigin?): (() -> Unit)? {
        val link = resolve(target, origin) ?: return null
        val ref = link.reference
        if (link.destinations.size == 1) {
            val entry = link.destinations.single()
            val anchor = entry.anchor.orEmpty()
            return if (entry.document == selected && anchor.startsWith("footnote-")) {
                {
                    footnoteReturn = selected to reader.offset
                    refreshBody()
                    reader.jumpTo(anchor, 0)
                    Unit
                }
            } else { {
                val related = isTrainingDocument() && entry.document.toString() == TRAINING_RELATED_DOCUMENT
                navigate(entry.document, anchor)
                if (related && document?.id == entry.document) PersonnelTraining.observe("knowledge_link")
            } }
        }
        if (link.destinations.size > 1 && ref.id != null) {
            val key = runCatching { ContextKey(ref.type.protocol, ref.id) }.getOrNull() ?: return null
            val entries = library.knowledge.candidates(listOf(key)).filter { it.destination in link.destinations }
            return { ForgeHooksClient.pushGuiLayer(Minecraft.getInstance(),
                KnowledgeSelector(GuideContextApi.Target(Component.literal(ref.id.toString()), setOf(key)), entries)) }
        }
        if (ref.type == ResourceReference.Type.MODEL && ref.id != null && ref.id.toString() == screen.controller?.itemKey?.toString()) {
            return screen.guideView("structure")
        }
        if (ref.type == ResourceReference.Type.DEMO && ref.id?.namespace == selected.namespace &&
            ref.id.path in document?.componentAnchors.orEmpty()) return { openAdvanced(ref.id.path); Unit }
        val url = ref.url ?: return null
        if (!Minecraft.getInstance().options.chatLinks().get()) return null
        return {
            val client = Minecraft.getInstance()
            ForgeHooksClient.pushGuiLayer(client, ConfirmLinkScreen({ accepted ->
                ForgeHooksClient.popGuiLayer(client)
                if (accepted) Util.getPlatform().openUri(url)
            }, url.toString(), true))
        }
    }

    private fun tableRow(id: Any, row: GuideNode, width: Int, locale: Locale,
                         marks: (GuideNode) -> List<ArchiveTextMarks.Mark>, content: (GuideNode) -> GuideRichContent): Block {
        val scale = 12f * readingScale / font.lineHeight
        val count = row.children.size.coerceAtLeast(1)
        val span = (width / count).coerceAtLeast(1)
        val cells = row.children.mapIndexed { index, node ->
            val align = when (node.target) {
                "CENTER" -> NativeRichTextBlock.Align.CENTER
                "RIGHT" -> NativeRichTextBlock.Align.RIGHT
                else -> NativeRichTextBlock.Align.LEFT
            }
            val source = content(node)
            val block = prepare(id to index, source, ((span - 7) / scale).toInt().coerceAtLeast(1), align, locale, 3)
            val left = index * span + 4
            val area = ArchivePane.TextArea(id to index, block, left, tooltips(source), scale, 4)
            Triple(area, links(id to index, block, source, left, 4, scale), ArchiveTextMarks.layout(block, marks(node)))
        }
        val height = ceil((cells.maxOfOrNull { it.first.content.layout().height() } ?: font.lineHeight) * scale).toInt() + 8
        return Block(id, height, cells.flatMap { it.second }, cells.map { it.first }) { g, x, y, _, _, _ ->
            g.fill(x, y, x + width, y + height, D.WELL)
            cells.forEachIndexed { column, (area, _, strokes) ->
                g.pose().pushPose()
                g.pose().translate((x + area.left).toFloat(), y + 4f, 0f)
                g.pose().scale(scale, scale, 1f)
                ArchiveTextMarks.draw(g, 0, 0, strokes)
                area.content.draw(g, 0, 0, if (row.children[column].number == 1) D.CYAN else D.BODY,
                    reader.selectionFor(area), D.LINE)
                g.pose().popPose()
            }
        }
    }

    private fun tooltips(content: GuideRichContent): Map<UiId, Component> = content.annotations.mapNotNull { (id, mark) ->
        val note = mark.references.firstNotNullOfOrNull { personalMarks[it.id] }
        val preview = note?.body?.takeIf { it.isNotBlank() } ?: mark.tooltip
        preview?.let { id to Component.literal(it) }
    }.toMap()

    private fun paragraph(id: Any?, content: Component, width: Int, inset: Int = 0, ink: Int = D.BODY, gap: Int = 6): Block {
        val source = RichTextComponents.resolve(UiId("uge", "component"), content)
        val block = NativeRichTextBlock.prepare(source, font, (width - inset).coerceAtLeast(1))
        return Block(id, block.layout().height() + gap, emptyList()) { g, x, y, _, _, _ ->
            block.draw(g, x + inset, y, ink)
        }
    }

    private fun links(id: Any, block: NativeRichTextBlock, content: GuideRichContent, left: Int, top: Int,
                      scale: Float = 1f): List<Action> {
        if (content.annotations.isEmpty()) return emptyList()
        return buildList {
            val handlers = content.annotations.mapValues { (_, mark) ->
                val link = mark.action?.let { destination(it, mark.origin) }
                val privateNotes = mark.references.mapNotNull { personalMarks[it.id] }
                val semantic = mark.references.mapNotNull { library.annotationDetails(it.id) }
                val hasConnections = semantic.any { it.targets.isNotEmpty() || it.citation != null } || semantic.size > 1
                if (privateNotes.isEmpty()) {
                    if (hasConnections) ({ screen.showConnections(semantic, link, source = this@ArchiveGuidePage) }) else link
                } else if (privateNotes.size == 1 && link == null && !hasConnections) {
                    { editNote(privateNotes.single()) }
                } else {
                    val notes = privateNotes.map { note ->
                        Component.literal(note.body.ifBlank { note.excerpt }.lineSequence().first().take(90)) to { editNote(note) }
                    }
                    if (hasConnections) ({ screen.showConnections(semantic, link, notes, this@ArchiveGuidePage) })
                    else ({
                        val entries = if (link == null) notes else listOf(KnowledgeConnectionsScreen.text("follow") to link) + notes
                        screen.openViewMenu(text("notes.title"), entries)
                    })
                }
            }
            for (row in block.layout().lines()) for (fragment in row.fragments()) {
                val mark = content.annotations[fragment.node().id()] ?: continue
                val invoke = handlers[fragment.node().id()] ?: continue
                val box = fragment.bounds()
                val visibleWidth = box.width().coerceAtMost(block.layout().width() - box.x())
                val label = (fragment.node() as? TextRun)?.text?.let(Component::literal) ?: Component.literal(mark.action?.target.orEmpty())
                if (visibleWidth > 0) add(Action(listOf(id, fragment.node().id(), fragment.textOffset()), label,
                    left + (box.x() * scale).roundToInt(), top + (box.y() * scale).roundToInt(),
                    ceil(visibleWidth * scale).toInt(), ceil(box.height() * scale).toInt(), invoke).also {
                    if (isTrainingDocument() && mark.action?.target?.startsWith("doc:$TRAINING_RELATED_DOCUMENT") == true) {
                        it.trainingStep = "knowledge_link"
                    }
                })
            }
        }
    }

    private fun richParagraph(id: Any, content: GuideRichContent, width: Int, inset: Int,
                              align: NativeRichTextBlock.Align, locale: Locale, ink: Int = D.BODY, gap: Int = 6,
                              size: Float = D.BODY_SIZE, quote: Boolean = false, top: Int = 0,
                              leading: Int = D.TEXT_LEADING, marks: List<ArchiveTextMarks.Mark> = emptyList()): Block {
        val baseScale = size * readingScale / font.lineHeight
        val available = width - inset
        val block = prepare(id, content, (available / baseScale).toInt().coerceAtLeast(1), align, locale, leading)
        // Enlarge a one-line quotation only within its actual spare width, without forcing a short last line.
        val quoteWidth = if (quote && align == NativeRichTextBlock.Align.LEFT)
            block.layout().lines().singleOrNull()?.fragments()?.maxOfOrNull { it.bounds().x() + it.bounds().width() }
        else null
        val scale = if (quoteWidth != null && quoteWidth > 0)
            (available.toFloat() / quoteWidth).coerceIn(baseScale, baseScale * 1.19f) else baseScale
        val actions = links(id, block, content, inset, top, scale)
        val area = ArchivePane.TextArea(id, block, inset, tooltips(content), scale, top)
        val strokes = ArchiveTextMarks.layout(block, marks)
        val height = ceil(block.layout().height() * scale).toInt()
        return Block(id, top + height + gap, actions, listOf(area)) { g, x, y, mx, my, _ ->
            if (quote) g.fill(x + inset - 9, y + top, x + inset - 8, y + top + height, D.alpha(D.GOLD, .72f))
            for (action in actions) {
                if (reader.isActionFocused(action) ||
                    reader.isMouseOver(mx.toDouble(), my.toDouble()) &&
                    action.contains((mx - x).toDouble(), (my - y).toDouble())) {
                    val color = if (reader.isActionPressed(action)) D.CYAN else D.LINE
                    g.fill(x + action.left, y + action.top, x + action.left + action.width,
                        y + action.top + action.height, color)
                }
            }
            if (scale == 1f) {
                ArchiveTextMarks.draw(g, x + inset, y + top, strokes)
                block.draw(g, x + inset, y + top, ink, reader.selectionFor(area), D.LINE)
            }
            else {
                g.pose().pushPose()
                g.pose().translate((x + inset).toFloat(), (y + top).toFloat(), 0f)
                g.pose().scale(scale, scale, 1f)
                ArchiveTextMarks.draw(g, 0, 0, strokes)
                block.draw(g, 0, 0, ink, reader.selectionFor(area), D.LINE)
                g.pose().popPose()
            }
        }
    }

    private fun control(pane: ArchivePane, id: Any, label: Component, selected: Boolean = false,
                        width: Int = pane.contentWidth, run: () -> Unit): Block {
        val action = Action(id, label, 0, 0, width, D.CONTROL, run)
        return Block(id, D.CONTROL + 3, listOf(action)) { g, x, y, mx, my, now ->
            pane.hover(action, g, x, y, mx, my, now, selected = selected)
        }
    }

    private fun argument(node: GuideNode, key: String) = (node.arguments[key] as? GuideValue.Text)?.value.orEmpty()
    private fun text(key: String, vararg args: Any) = Component.translatable("gt_shanhai.ukn.$key", *args)

    companion object {
        private const val TRAINING_RELATED_DOCUMENT = "gt_shanhai:civilization_values"
        val WORLDVIEW_INDEX = GuideId("gt_shanhai", "worldview_index")
        private val DECLARATION_ART_BINDINGS = mapOf("opening.opacity" to .62f)
        private val containers = setOf(GuideKind.RICH_TEXT, GuideKind.BULLETS, GuideKind.ORDERED, GuideKind.QUOTE,
            GuideKind.LIST_ITEM, GuideKind.TABLE, GuideKind.FOOTNOTE)
        private val DEFAULT_THEME = GuideTextTheme(mapOf("accent" to (D.CYAN and 0xffffff)), emptyMap())
        private val prose = setOf(GuideKind.PARAGRAPH, GuideKind.HEADING, GuideKind.CODE_BLOCK)
        private val TEXT_THEME = mapOf(
            UiId("cosmos", "text.primary") to ink(D.BODY),
            UiId("cosmos", "text.secondary") to ink(D.MUTED),
            UiId("cosmos", "state.active") to ink(D.CYAN),
            UiId("cosmos", "state.warning") to ink(D.GOLD),
            UiId("cosmos", "protocol.fantasia") to ink(D.GOLD)
        )
        private fun ink(color: Int) = RichStyle(color and 0xffffff, false, false, false, false, false, null)
    }
}
