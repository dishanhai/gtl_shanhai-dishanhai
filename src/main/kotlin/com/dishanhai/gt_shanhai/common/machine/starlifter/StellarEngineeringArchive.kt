package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.guide.GuideResources
import com.dishanhai.gt_shanhai.client.guide.KnowledgeAccess
import com.dishanhai.gt_shanhai.client.guide.KnowledgeScreens
import com.dishanhai.gt_shanhai.client.guide.KnowledgeGraphScreen
import com.dishanhai.gt_shanhai.client.guide.KnowledgeConnectionsScreen
import com.dishanhai.gt_shanhai.client.guide.GuideSvgScreen
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterTerminalPreview
import com.dishanhai.gt_shanhai.client.guide.CaptureDemonstrationScreen
import com.dishanhai.gt_shanhai.client.gui.starlifter.CivilizationArchives
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry.Brand
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog.Product
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ArchiveEffect
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ArchiveQuality
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.KnowledgeLayout
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig as Config
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.dishanhai.sh_better_ui.client.gui.scaled.GuiRenderUtil
import com.dishanhai.sh_better_ui.client.gui.scaled.UiTextField
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds
import com.dishanhai.sh_better_ui.client.gui.layout.AlignmentGeometry.Rect
import com.dishanhai.uge.GuideId
import com.dishanhai.uge.GuideDestination
import com.dishanhai.uge.GraphDocument
import com.dishanhai.uge.GuideLibrary
import com.dishanhai.uge.GuideNoteType
import com.dishanhai.gt_shanhai.client.guide.ArchivePerformance
import com.dishanhai.uge.ResourceReference
import com.dishanhai.uge.SemanticObjectRef
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.ComponentPath
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.events.GuiEventListener
import net.minecraft.client.gui.navigation.FocusNavigationEvent
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.controls.KeyBindsScreen
import net.minecraft.locale.Language
import net.minecraft.network.chat.Component
import net.minecraft.stats.Stats
import net.minecraft.nbt.Tag
import net.minecraftforge.client.ForgeHooksClient
import net.minecraftforge.registries.ForgeRegistries
import com.dishanhai.sh_better_ui.client.glass.GlassBlur
import com.dishanhai.sh_better_ui.client.glass.GuiRect
import org.lwjgl.glfw.GLFW
import java.math.BigInteger
import java.text.NumberFormat
import java.util.Locale
import java.util.Optional
import kotlin.math.roundToInt
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D

/** The archive owns view state only. The terminal continues to own the server connection. */
internal class StellarEngineeringArchive private constructor(
    private val sync: StarLifterTerminalSync?, internal val controller: Product, internal val history: StellarOperatingHistory,
    initialDocument: GuideId, private var initialAnchor: String?, private val openResearch: (() -> Unit)?,
    private val direct: Boolean = false, private var source: NexusSource? = null
) : Screen(Component.translatable("gt_shanhai.ukn.title")) {
    enum class Page(val key: String, val ink: Int) {
        KNOWLEDGE("knowledge", D.CYAN), GROUP("group", D.CYAN), PRODUCTS("products", D.CYAN),
        RECORDS("records", D.GOLD), CIVILIZATION("civilization", D.VIOLET)
    }

    data class Telemetry(val ready: Boolean = false, val formed: Boolean = false, val batches: Long = 0,
                         val stage: Int = -1, val operating: Int = -1, val link: String = "",
                         val legacy: Boolean = false, val omega: Boolean = false) {
        fun grants() = StellarEngineering.certifications(formed, batches, stage, operating, link, omega)
        fun admits(entry: CivilizationArchives.Entry) =
            entry.gate.isOpen(formed, batches > 0, link == "working", legacy)
    }

    private val client = Minecraft.getInstance()
    internal val archiveFont get() = client.font
    internal var page = Page.KNOWLEDGE
        private set
    internal val guide = ArchiveGuidePage(this, initialDocument)
    private var readingEntry = GuideDestination(initialDocument, initialAnchor)
    private var comparisonEntry: GuideDestination? = null
    private var comparisonGuide: ArchiveGuidePage? = null
    private var comparisonOnly = false
    private var restoreWindow = false
    private data class ReadingVisit(val destination: GuideDestination, val position: ArchivePane.ReadingPosition)
    private val previousReads = ArrayDeque<ReadingVisit>()
    private val nextReads = ArrayDeque<ReadingVisit>()
    private var traversingReads = false
    private val firstCoreArchive = initialDocument == STAR_LIFTER &&
        Config.knowledgeHistory().none { it.substringBefore('#') == initialDocument.toString() }
    private val graphViews = mutableMapOf<GuideDestination, KnowledgeGraphScreen.State>()
    private val captureViews = mutableMapOf<GuideDestination, CaptureDemonstrationScreen.State>()
    private val vectorViews = mutableMapOf<GuideId, GuideSvgScreen.State>()
    private val subjectByDocument = mutableMapOf<GuideId, String>()
    private var selectedSubject: SemanticObjectRef? = null
    internal var telemetry = Telemetry()
        private set
    internal var products = listOf(controller)
        private set
    internal var product = controller
        private set
    internal var brand: Brand = BrandRegistry.GROUP
        private set
    internal var chapter: CivilizationArchives.Chapter? = null
        private set
    internal var chapters = CivilizationArchives.chapters
        private set
    internal val queries = Array(Page.entries.size) { "" }
    internal val openedEvents = mutableSetOf<Long>()
    internal var follow = true
    internal var events = history.newestFirst()
        private set
    internal var animationStart = 0L
        private set
    internal var animationFloor = Long.MAX_VALUE
        private set
    private var historyRevision = history.revision
    private var currentLanguage = Language.getInstance()
    private var number = NumberFormat.getIntegerInstance()
    private var sidebarOpen = true
    private var compactIndex = false
    private var compactContents = false
    internal var commandSearch = false
        private set
    private enum class Side { NAVIGATION, INSPECTOR, COMPARISON }
    private data class DividerDrag(val side: Side, val origin: Double, val originalWidth: Int,
                                   val minimum: Int, val limit: Int, var width: Int, var applied: Int)
    private var dividerDrag: DividerDrag? = null
    private val dividers = mutableMapOf<Side, Int>()
    private var productDetails = false
    private var productDrawer = false
    private var projectionFullscreen = false
    private var animateProjection = false
    private var coverFullscreen = false
    private var coverBounds: Bounds? = null
    private var returningToCover = false
    private var coverVector = true
    private var search: UiTextField? = null
    private var nav = emptyList<ArchiveButton>()
    private val nexus = NexusSequence { cue ->
        if (cue != NexusCue.ARCHIVE_TRANSITION || Config.knowledgeSound()) NexusSound.play(cue)
    }
    private val account = NexusVisits.account()
    private var presented = NexusSequence.CLOSED
    private var workspaceClip: Rect? = null
    private var skip: ArchiveButton? = null
    private var inputChildren: List<GuiEventListener>? = null
    private var accepted = false
    private var presentedVersion: String? = null
    private var pendingAdvanced: String? = null
    private var resumeDraft = false
    private var visibleQuality = ArchiveQuality.HIGH
    private val background = ArchiveBackground()
    private val indicator = Spring(Spring.INDICATOR)
    private val indicatorWidth = Spring(Spring.INDICATOR)
    private val batchCount = Spring(Spring.STAGGER, 1f)
    private var batchFrom = 0L
    private var batchTo = 0L
    private val contentOffsets = DoubleArray(Page.entries.size)
    private val workspaceIndexOffsets = mutableMapOf<KnowledgeLayout, Double>()
    private val indexOffsets = DoubleArray(Page.entries.size)
    private val chapterOffsets = mutableMapOf<net.minecraft.resources.ResourceLocation, Double>()
    private val pages = ArchivePages(this)
    internal val main = ArchivePane(archiveFont, D.ui("detail"), ::accent)
    private val comparison = ArchivePane(archiveFont, Component.translatable("gt_shanhai.ukn.navigation.comparison"), ::accent)
    internal val index = ArchivePane(archiveFont, D.ui("index"), ::accent, flat = true)
    internal val contents = ArchivePane(archiveFont, Component.translatable("gt_shanhai.ukn.navigation.contents"), ::accent, flat = true)
    private val projection = ArchiveProjection(archiveFont, controller, { visibleQuality }, ::reducedMotion).also {
        it.onGuidePart = ::pickModelPart
    }
    private var cachedStatus: Component = D.text("probe.pending")
    private var guideBuild = GuideResources.latestBuild
    private var tooltip: Component? = null
    private var tooltipSince = 0L
    private var contextSelectionRevision = 0

    override fun init() {
        val firstInit = nexus.state == NexusSequence.State.CLOSED
        telemetry = readTelemetry()
        projection.updateVisual(sync?.takeIf { it.ready() }?.group("status")?.let(StarLifterVisualState::load))
        if (guide.document?.id == STAR_LIFTER) ArchiveEngineeringSvg.request()
        batchTo = telemetry.batches
        refreshMetadata()
        discover()
        refreshChapters()
        refreshLanguage()
        if (firstInit && layout == KnowledgeLayout.FULLSCREEN) enterFullScreen()
        buildWidgets()
        if (firstInit) {
            presentedVersion = NexusArtwork.version
            indicator.snap(nav[page.ordinal].x.toFloat())
            indicatorWidth.snap(nav[page.ordinal].width.toFloat())
        }
        if (firstInit && children().contains(main)) {
            val saved = if (direct && initialAnchor != null) null else KnowledgeAccess.readingPosition(readingEntry, layout)
            if (saved != null) main.restoreReading(saved) else initialAnchor?.let { main.jumpTo(it, 0) }
        }
        if (firstInit) {
            val mode = NexusVisits.choose(account, direct, D.motionOff() || !ArchiveEffect.STARTUP.enabled(), reducedMotion())
            nexus.open(mode, D.now(), Config.knowledgeMotionSpeed(), source != null)
            presented = nexus.frame
        }
        workspaceClip = if (nexus.state == NexusSequence.State.INTERACTIVE) null else workspace(presented)
        initialAnchor = null
    }

    private fun refreshLanguage() {
        currentLanguage = Language.getInstance()
        number = NumberFormat.getIntegerInstance(Locale.forLanguageTag(client.languageManager.selected.replace('_', '-')))
        pages.clearEventLayouts()
    }

    private fun readTelemetry(): Telemetry {
        val source = sync ?: return Telemetry()
        val evolution = source.group("evolution")
        return Telemetry(source.ready(), source.group("status").getBoolean("formed"),
            maxOf(source.group("progress").getLong("completed"), evolution.getLong("batch")),
            StellarEngineering.readStage(evolution, "stage"), StellarEngineering.readStage(evolution, "operating"),
            source.group("link").getString("state"), evolution.getBoolean("legacy"), evolution.getBoolean("legacyOmega"))
    }

    internal data class GuideReadings(val reserve: Long?, val batches: Long?, val parallel: Long?,
                                      val research: String?, val state: String?) {
        val running get() = state?.let { it == "working" || it == "startup" || it == "high_load" }
        fun vectorBindings(): Map<String, Any> = running?.let { mapOf("stellar.running" to it) }.orEmpty()
    }

    internal fun guideReadings(): GuideReadings {
        val source = sync?.takeIf { it.ready() } ?: return GuideReadings(null, null, null, null, null)
        val reserve = source.group("reserve")
        val evolution = source.group("evolution")
        val status = source.group("status")
        return GuideReadings(reserve.getLong("remaining").takeIf { reserve.contains("remaining", Tag.TAG_LONG.toInt()) },
            maxOf(source.group("progress").getLong("completed"), evolution.getLong("batch")),
            evolution.getLong("parallel").takeIf { evolution.contains("parallel", Tag.TAG_LONG.toInt()) },
            evolution.getString("research").ifEmpty { null }, status.getString("state").ifEmpty { null })
    }

    private fun refreshMetadata() {
        cachedStatus = when {
            page == Page.KNOWLEDGE && GuideResources.latestBuild == null ->
                KnowledgeAccess.text("nexus.loading")
            page == Page.KNOWLEDGE && guide.document?.publiclyReadable != true ->
                KnowledgeAccess.text("nexus.unavailable")
            telemetry.ready -> D.ui("data_ready")
            sync == null && guide.document != null -> Component.translatable("gt_shanhai.ukn.public_ready")
            else -> D.text("probe.pending")
        }
    }

    private fun discover() {
        val player = client.player
        products = EngineeringCatalog.products().filter { entry ->
            entry == controller || (sync == null || telemetry.formed) && entry.project == controller.project ||
                ForgeRegistries.ITEMS.getValue(entry.itemKey)?.let { item ->
                    player != null && (player.inventory.contains(item.defaultInstance) ||
                        player.stats.getValue(Stats.ITEM_CRAFTED.get(item)) > 0 || player.stats.getValue(Stats.ITEM_USED.get(item)) > 0)
                } == true
        }
        if (product !in products) {
            product = controller
            projection.select(product)
        }
    }

    private fun refreshChapters() {
        val previous = chapter?.resource
        chapters = CivilizationArchives.chapters
        chapter = chapters.firstOrNull { it.resource == previous } ?: chapters.firstOrNull()
    }

    override fun tick() {
        if (nexus.state == NexusSequence.State.SUSPENDING) {
            nexus.sample(D.now(), source != null)
            if (nexus.state == NexusSequence.State.CLOSED) finishClose()
            return
        }
        val latest = readTelemetry()
        if (latest.ready && sync != null) client.level?.let { level ->
            history.observe(level.gameTime, sync.group("status"), sync.group("structure"), sync.group("link"),
                sync.group("evolution"), sync.group("progress"), sync.group("evolutionResearch"))
        }
        val changed = latest != telemetry
        val formationChanged = latest.formed != telemetry.formed
        val accessChanged = changed && (latest.formed != telemetry.formed || (latest.batches > 0) != (telemetry.batches > 0)
            || latest.link != telemetry.link || latest.legacy != telemetry.legacy)
        if (latest.batches != telemetry.batches) {
            batchFrom = displayedBatches()
            batchTo = latest.batches
            batchCount.snap(0f)
            batchCount.setTarget(1f, D.now())
        }
        telemetry = latest
        projection.updateVisual(sync?.takeIf { it.ready() }?.group("status")?.let(StarLifterVisualState::load))
        val languageChanged = currentLanguage !== Language.getInstance()
        val reloaded = chapters !== CivilizationArchives.chapters
        val eventChange = history.revision != historyRevision
        if (eventChange) {
            events = history.newestFirst()
            openedEvents.retainAll(events.mapTo(mutableSetOf()) { it.sequence })
            if (page == Page.RECORDS && historyRevision > 0) {
                animationFloor = historyRevision + 1
                animationStart = D.now()
            }
            historyRevision = history.revision
        }
        if (formationChanged) discover()
        if (reloaded) {
            refreshChapters()
            nav.last().active = chapters.isNotEmpty()
        }
        if (languageChanged) refreshLanguage()
        val documentChanged = guide.poll(page == Page.KNOWLEDGE)
        val published = GuideResources.latestBuild
        val buildChanged = guideBuild !== published
        if (buildChanged) {
            guideBuild = published
            if (!documentChanged) refreshGuideBody()
        }
        comparisonGuide?.poll(children().contains(comparison))
        if (page == Page.KNOWLEDGE && !engineeringWorkspace && children().contains(contents) &&
            !main.draggingSelection && contextSelectionRevision != main.selectionRevision) refreshGuideContents()
        if (changed || documentChanged || buildChanged) refreshMetadata()
        if (languageChanged || reloaded || formationChanged || page == Page.CIVILIZATION && accessChanged ||
            page == Page.RECORDS && (changed || eventChange)) {
            refresh()
            if (page == Page.RECORDS && follow) main.jump(0.0)
        }
        if (client.screen === this && nexus.state == NexusSequence.State.INTERACTIVE) {
            val anchor = pendingAdvanced
            if (anchor != null) {
                pendingAdvanced = null
                guide.openAdvanced(anchor)
            } else if (resumeDraft && guide.document != null) {
                resumeDraft = false
                guide.resumeDraft()
            }
        }
    }

    private fun savePosition() {
        rememberReading()
        contentOffsets[page.ordinal] = main.offset
        indexOffsets[page.ordinal] = index.offset
        if (page == Page.CIVILIZATION) chapter?.let { chapterOffsets[it.resource] = main.offset }
    }

    private fun switch(target: Page) {
        if (page == target) return
        if (commandSearch) finishSearch()
        val old = page
        savePosition()
        rememberComparison()
        main.clearSelection()
        page = target
        D.feedback(D.Cue.SELECT)
        commandSearch = false
        compactIndex = false
        compactContents = false
        productDetails = false
        if (target == Page.PRODUCTS) discover()
        if (old == Page.PRODUCTS) projection.suspendMotion()
        refreshMetadata()
        background.select((target.ordinal - 1).coerceAtLeast(0), D.now())
        buildWidgets(false)
        main.jump(if (target == Page.RECORDS && follow) 0.0 else contentOffsets[target.ordinal])
        index.jump(indexOffsets[target.ordinal])
        main.transition(D.now(), if (target.ordinal > old.ordinal) 1 else -1)
        indicator.setTarget(nav[target.ordinal].x.toFloat(), D.now())
        setFocused(nav[target.ordinal])
    }

    internal fun selectBrand(next: Brand) {
        if (brand == next) return
        brand = next
        refreshMetadata()
        refresh()
    }

    internal fun openProduct(next: Product) {
        val changed = next != product
        val toolbarChanged = changed && (product == controller || next == controller)
        if (page != Page.PRODUCTS) {
            queries[Page.PRODUCTS.ordinal] = ""
            switch(Page.PRODUCTS)
        }
        product = next
        val key = next.itemKey.toString()
        val history = Config.productHistory()
        if (history.firstOrNull() != key) {
            Config.setProductHistory((listOf(key) + history.filterNot { it == key }).take(128))
            Config.SPEC.save()
        }
        projection.select(next)
        refreshMetadata()
        syncProjectionControls()
        if (compactIndex || toolbarChanged) {
            compactIndex = false
            buildWidgets()
        } else refresh()
        if (changed) {
            main.jump(0.0)
            main.transition(D.now(), 1)
        }
    }

    internal fun openChapter(next: CivilizationArchives.Chapter, anchor: String? = null, fromIndex: Boolean = false) {
        if (page != Page.CIVILIZATION) switch(Page.CIVILIZATION)
        val old = chapter
        val changed = old != next
        if (changed && old != null) chapterOffsets[old.resource] = main.offset
        chapter = next
        if (compactIndex && fromIndex) { compactIndex = false; buildWidgets() } else refresh()
        if (changed) main.jump(chapterOffsets[next.resource] ?: 0.0)
        if (anchor != null) main.jumpTo(anchor)
        if (fromIndex) setFocused(main)
    }

    internal fun openCivilization(key: String) {
        val next = chapters.firstOrNull { candidate -> candidate.entries.any { it.key == key } } ?: return
        openChapter(next, key, true)
    }

    internal fun hasEntry(key: String) = chapters.any { candidate -> candidate.entries.any { it.key == key } }
    internal fun openGuideDocument(id: GuideId, anchor: String = "") {
        val destination = GuideDestination(id, anchor.ifEmpty { null })
        if (!GuideResources.library.canOpen(destination)) return
        pendingAdvanced = null
        val documentChanged = guide.document?.id != id
        if (!traversingReads && readingEntry != destination) {
            previousReads.addLast(ReadingVisit(readingEntry, main.readingPosition()))
            if (previousReads.size > 128) previousReads.removeFirst()
            nextReads.clear()
        }
        if (commandSearch) finishSearch()
        rememberReading()
        if (!guide.select(id)) return
        readingEntry = destination
        KnowledgeAccess.recordVisit(readingEntry)
        if (anchor.isNotEmpty() && guide.document?.headings?.any { it.anchor == anchor } == true) {
            subjectByDocument[id] = anchor
        }
        comparisonOnly = false
        compactIndex = false
        compactContents = false
        if (page == Page.KNOWLEDGE) {
            refreshMetadata()
            buildWidgets(!documentChanged)
        } else switch(Page.KNOWLEDGE)
        if (anchor.isEmpty()) {
            val saved = KnowledgeAccess.readingPosition(readingEntry, layout)
            if (saved == null) main.jump(0.0) else main.restoreReading(saved)
        } else main.jumpTo(anchor, 0)
        if (documentChanged && children().contains(index)) index.reveal(id)
        if (documentChanged) {
            if (nexus.state != NexusSequence.State.ACTIVATING) NexusSound.play(NexusCue.ARCHIVE_TRANSITION)
            main.transition(D.now(), 1)
        }
        setFocused(main)
    }

    private fun finishSearch() {
        guide.rememberQuery()
        guide.search("")
        commandSearch = false
    }

    internal fun jumpGuideHeading(anchor: String) {
        val doc = guide.document ?: return
        if (doc.hasAnchor(anchor)) openGuideDocument(doc.id, anchor)
        else revealGuideAnnotation(anchor)
    }

    internal fun revealGuideAnnotation(anchor: Any): Boolean {
        if (compactIndex || compactContents) {
            compactIndex = false
            compactContents = false
            buildWidgets()
        }
        if (!main.jumpTo(anchor)) return false
        setFocused(main)
        return true
    }

    private fun traverseReads(back: Boolean) {
        val source = if (back) previousReads else nextReads
        val target = if (back) nextReads else previousReads
        while (source.isNotEmpty()) {
            val visit = source.removeLast()
            if (!GuideResources.library.canOpen(visit.destination)) continue
            target.addLast(ReadingVisit(readingEntry, main.readingPosition()))
            traversingReads = true
            try {
                openGuideDocument(visit.destination.document, visit.destination.anchor.orEmpty())
                main.restoreReading(visit.position)
            } finally {
                traversingReads = false
            }
            return
        }
    }

    internal fun guideAnchor(): String? = readingEntry.anchor

    internal fun comparisonAnchor(): String? = comparisonEntry?.anchor

    private fun ensureComparison() {
        if (comparisonGuide != null) return
        val saved = Config.knowledgeComparison()
        val destination = if (saved.isBlank()) null else runCatching {
            GuideDestination(GuideId.parse(saved.substringBefore('#')), saved.substringAfter('#', "").ifBlank { null })
        }.getOrNull()?.takeIf(GuideResources.library::canOpen)
        val entry = destination ?: readingEntry
        comparisonEntry = entry
        comparisonGuide = ArchiveGuidePage(this, entry.document, comparison)
    }

    internal fun openComparedDocument(id: GuideId, anchor: String = "") {
        val entry = GuideDestination(id, anchor.ifBlank { null })
        if (!GuideResources.library.canOpen(entry)) return
        if (page != Page.KNOWLEDGE) switch(Page.KNOWLEDGE)
        ensureComparison()
        rememberComparison()
        comparisonEntry = entry
        comparisonGuide?.select(id)
        if (Config.knowledgeComparison() != entry.toString()) Config.setKnowledgeComparison(entry.toString())
        if (commandSearch) finishSearch()
        compactIndex = false
        compactContents = false
        comparisonOnly = true
        if (layout != KnowledgeLayout.SPLIT) selectWorkspace(KnowledgeLayout.SPLIT) else buildWidgets()
        restoreComparison()
        if (children().contains(comparison)) setFocused(comparison)
    }

    private fun rememberComparison() {
        comparisonEntry?.takeIf { children().contains(comparison) }?.let {
            KnowledgeAccess.remember(it, KnowledgeLayout.SPLIT, comparison.readingPosition(), comparison = true)
        }
    }

    private fun restoreComparison() {
        val entry = comparisonEntry ?: return
        val saved = KnowledgeAccess.readingPosition(entry, KnowledgeLayout.SPLIT, comparison = true)
        if (saved != null) comparison.restoreReading(saved)
        else if (entry.anchor == null || !comparison.jumpTo(entry.anchor, 0)) comparison.jump(0.0)
    }

    private fun enterFullScreen() {
        if (!client.window.isFullscreen) {
            restoreWindow = true
            client.window.toggleFullScreen()
        }
    }

    private fun leaveFullScreen() {
        if (restoreWindow && client.window.isFullscreen) client.window.toggleFullScreen()
        restoreWindow = false
    }

    internal val vectorCover get() = coverVector
    internal fun switchCoverProjection() {
        coverVector = !coverVector
    }

    internal fun openCoverProjection() {
        projection.select(controller)
        projection.showBlueprint(coverVector)
        coverFullscreen = true
        if (!returningToCover) coverBounds?.let { projection.place(it.x(), it.y(), it.width(), it.height()) }
        returningToCover = false
        toggleProjectionFullscreen()
    }

    internal fun drawCoverProjection(g: GuiGraphics, left: Int, top: Int, width: Int, height: Int) {
        if (returningToCover || height < 5 || width < 5) return
        coverBounds = Bounds(left - 2, top - 21, width + 4, height + 42)
        projection.drawCover(g, coverVector, left, top, width, height,
            maxOf(top, main.y), minOf(top + height, main.y + main.height), nexusClip(main))
    }

    internal fun openViewMenu(label: Component, entries: List<Pair<Component, () -> Unit>>,
                              from: KnowledgeConnectionsScreen.MenuAnchor? = null) {
        D.feedback(D.Cue.SELECT)
        val anchor = from ?: (focused as? ArchiveButton)?.let {
            KnowledgeConnectionsScreen.MenuAnchor(it.x, it.y, it.y + it.height)
        } ?: (focused as? ArchivePane)?.focusedBounds()?.let {
            KnowledgeConnectionsScreen.MenuAnchor(it.x(), it.y(), it.y() + it.height())
        } ?: KnowledgeConnectionsScreen.MenuAnchor(main.contentLeft, bodyTop, bodyTop + controlHeight)
        ForgeHooksClient.pushGuiLayer(client, KnowledgeConnectionsScreen(
            listOf(KnowledgeConnectionsScreen.Entry(guide.document?.title.orEmpty(), entries)), label,
            anchor))
    }

    private val selectionToolbar = ArchiveSelectionToolbar(this)

    private val selectedReader get() = if (children().contains(comparison) &&
        (focused === comparison || !children().contains(main))) comparison else main
    private val selectedGuide get() = if (selectedReader === comparison) requireNotNull(comparisonGuide) else guide
    private fun selectionVisible() = page == Page.KNOWLEDGE && !projectionFullscreen && !compactContents &&
        !commandSearch && children().contains(selectedReader) && accepts(selectedReader)

    private fun returningModelAt(x: Double, y: Double) = returningToCover && y >= bodyTop && y < height - footerHeight &&
        x >= main.x && x < main.x + main.width &&
        x >= projection.x && x < projection.x + projection.width && y >= projection.y && y < projection.y + projection.height

    private fun selectionLabel(key: String) = Component.translatable("gt_shanhai.ukn.selection.$key")

    private fun selectionAnchor() = selectedReader.selectedBounds()?.let {
        KnowledgeConnectionsScreen.MenuAnchor(it.x(), it.y(), it.y() + it.height())
    }

    internal fun selectionActions(): List<ArchiveSelectionToolbar.Action> {
        fun action(key: String, icon: String, available: () -> Boolean = { true }, run: () -> Unit) =
            ArchiveSelectionToolbar.Action(key, "ukn_$icon", available, run)
        val canMark = { selectedGuide.canAnnotate() }
        return listOf(
            action("copy", "copy") { selectedReader.copySelection() },
            action("formatted", "rich_copy") { selectedReader.copySelection(true) },
            action("highlight", "highlight", canMark) { selectedGuide.newNote(true, GuideNoteType.HIGHLIGHT) },
            action("note", "note", canMark) { selectedGuide.newNote(true) },
            action("with_source", "copy") {
                val source = if (selectedReader === comparison) comparisonEntry else readingEntry
                val title = selectedGuide.document?.title.orEmpty()
                client.keyboardHandler.clipboard = "${selectedReader.selectedText()}\n\n$title · $source"
            },
            action("marker", "step", canMark) { selectedGuide.newNote(true, GuideNoteType.MARKER) },
            action("favorite", "favorites", canMark) { selectedGuide.newNote(true, GuideNoteType.FAVORITE) },
            action("reference", "mindmap", canMark) { selectedGuide.newNote(true, GuideNoteType.REFERENCE) },
            action("relate", "process", canMark) { selectedGuide.relateSelection(selectionAnchor()) },
            action("search", "search") {
                val value = selectedReader.selectedText().replace('\n', ' ').trim().take(80)
                if (value.isNotEmpty()) { revealGuideSearch(); setGuideQuery(value) }
            },
            action("term", "search", { selectedReader.selectedTooltip() != null }) {
                val label = selectionLabel("term")
                val meaning = selectedReader.selectedTooltip()
                if (meaning != null) openViewMenu(label, listOf(meaning to {
                    client.keyboardHandler.clipboard = meaning.string
                }), selectionAnchor())
            },
            action("notes", "history") { selectedGuide.openNotebook() }
        )
    }

    internal fun openSelectionMenu() {
        openViewMenu(selectionLabel("actions"), selectionActions().filter { it.available() }.map { it.label to it.run },
            selectionAnchor())
    }

    internal fun vectorView(id: GuideId) = vectorViews.getOrPut(id) { GuideSvgScreen.State(id) }

    internal fun openVector(id: GuideId, part: String? = null) {
        val state = vectorView(id)
        if (part != null) state.selected = part
        val type = ResourceReference.Type.SVG
        val library = GuideResources.library
        val labels = library.annotationTargets(type, id).mapNotNull { (ref, marks) ->
            ref.part?.let { it to marks.first().summary }
        }.toMap()
        ForgeHooksClient.pushGuiLayer(client, GuideSvgScreen(state, labels, { guideReadings().vectorBindings() },
            { selectedSubject = SemanticObjectRef(type, id, it) },
            { selected ->
                ForgeHooksClient.popGuiLayer(client)
                showConnections(GuideResources.library.annotationsFor(SemanticObjectRef(type, id, selected)))
            }))
    }

    internal fun openGraph(document: GuideId, graph: GraphDocument) {
        val destination = GuideDestination(document, graph.id)
        val prior = graphViews[destination]
        val state = if (prior?.graph == graph) prior else KnowledgeGraphScreen.State(graph).also {
            graphViews[destination] = it
        }
        val graphId = GuideId(document.namespace, "${document.path}/${graph.id}")
        val preferred = selectedSubject?.takeIf { it.id == graphId && it.type in graphTypes }?.part
        val matched = preferred?.let { id -> graph.nodes.indexOfFirst { it.id == id } } ?: -1
        if (matched >= 0) state.selected = matched
        fun marks(node: GraphDocument.Node) = graphTypes.flatMap { type ->
            GuideResources.library.annotationsFor(SemanticObjectRef(type, graphId, node.id))
        }.distinct()
        ForgeHooksClient.pushGuiLayer(client, KnowledgeGraphScreen(document, state,
            { subjectByDocument[document].takeIf { matched < 0 } }, { subjectByDocument[document] = it },
            { anchor -> openGuideDocument(document, anchor) },
            { node -> marks(node).takeIf(List<*>::isNotEmpty)?.joinToString("\n") { it.summary } },
            { node ->
                val type = graphTypes.firstOrNull { GuideResources.library.annotationsFor(SemanticObjectRef(it, graphId, node.id)).isNotEmpty() }
                if (type != null) selectedSubject = SemanticObjectRef(type, graphId, node.id)
                val annotations = marks(node)
                // Leave the graph before following a destination, so Back returns to the archive.
                ForgeHooksClient.popGuiLayer(client)
                showConnections(annotations)
            }))
    }

    internal fun showConnections(marks: List<GuideLibrary.Annotation>, extra: (() -> Unit)? = null) {
        val library = GuideResources.library
        val entries = marks.distinct().map { mark ->
            val rows = buildList {
                if (extra != null) add(KnowledgeConnectionsScreen.text("follow") to extra)
                for (target in mark.targets) {
                    val follow = subjectAction(target) ?: continue
                    val label = when (target.type) {
                        ResourceReference.Type.DOCUMENT, ResourceReference.Type.KNOWLEDGE ->
                            library.preview(GuideDestination(target.id, target.part))?.title ?: target.id.toString()
                        ResourceReference.Type.MODEL -> KnowledgeConnectionsScreen.text("model").string
                        ResourceReference.Type.SVG -> KnowledgeConnectionsScreen.text("blueprint").string
                        in graphTypes -> findGraph(target.id)?.second?.title ?: target.id.toString()
                        ResourceReference.Type.DEMO -> Component.translatable("gt_shanhai.ukn.capture.title").string
                        ResourceReference.Type.RECIPE -> Component.translatable("gt_shanhai.ukn.view.recipe").string
                        ResourceReference.Type.TECHNOLOGY -> Component.translatable("gt_shanhai.ukn.view.research").string
                        else -> target.id.toString()
                    }
                    add(Component.literal(label) to follow)
                }
                library.backlinks(SemanticObjectRef(ResourceReference.Type.ANNOTATION, mark.id))
                    .distinctBy { it.source }.forEach { link ->
                        val title = library.preview(link.source)?.title ?: link.source.document.toString()
                        add(Component.literal(title) to { openGuideDocument(link.source.document, link.source.anchor.orEmpty()) })
                    }
            }
            KnowledgeConnectionsScreen.Entry(mark.display(), rows)
        }
        if (entries.isNotEmpty()) ForgeHooksClient.pushGuiLayer(client, KnowledgeConnectionsScreen(entries))
    }

    private fun findGraph(id: GuideId): Pair<GuideId, GraphDocument>? {
        if ('/' !in id.path) return null
        val doc = GuideId(id.namespace, id.path.substringBeforeLast('/'))
        val guide = GuideResources.library.documents[doc]?.takeIf { it.publiclyReadable } ?: return null
        return guide.graphs[id.path.substringAfterLast('/')]?.let { doc to it }
    }

    private fun subjectAction(target: SemanticObjectRef): (() -> Unit)? {
        val action: (() -> Unit)? = when (target.type) {
            ResourceReference.Type.DOCUMENT, ResourceReference.Type.KNOWLEDGE -> if (
                GuideResources.library.canOpen(GuideDestination(target.id, target.part))) {
                { openGuideDocument(target.id, target.part.orEmpty()) }
            } else null
            ResourceReference.Type.MODEL -> if (target.id.toString() == controller.itemKey.toString()) {
                val part = modelPart(target.part)
                if (part == null) guideView("structure") else {
                    {
                        guideView("structure")?.invoke()
                        val label = GuideResources.library.annotationsFor(target).firstOrNull()?.summary.orEmpty()
                        projection.annotate(part, Component.literal(label.substringBefore('.').take(65)))
                    }
                }
            } else null
            ResourceReference.Type.SVG -> GuideResources.latestBuild?.resources?.get(target.id)?.takeIf {
                it.id.path.substringAfterLast('.') in com.dishanhai.uge.GuideResourceResolver.vectorExtensions
            }?.let { { openVector(target.id, target.part) } }
            in graphTypes -> findGraph(target.id)?.let { (doc, graph) -> { openGraph(doc, graph) } }
            ResourceReference.Type.DEMO -> if (GuideResources.library.canOpen(GuideDestination(target.id, target.part))) {
                { openGuideDocument(target.id, target.part.orEmpty()); target.part?.let(guide::openAdvanced); Unit }
            } else null
            ResourceReference.Type.RECIPE, ResourceReference.Type.TECHNOLOGY, ResourceReference.Type.COMPONENT ->
                GuideResources.library.resolveLink("${target.type.protocol}:${target.id}", guide.document?.id ?: STAR_LIFTER)
                    .destinations.firstOrNull()?.let { dest -> { openGuideDocument(dest.document, dest.anchor.orEmpty()) } }
            else -> null
        }
        return action?.let { run -> { selectedSubject = target; run() } }
    }

    private fun modelPart(id: String?): StarLifterTerminalPreview.GuidePart? {
        if (id == null) return null
        val ring = id.substringBefore('/').removePrefix("ring-").toIntOrNull()?.minus(1) ?: return null
        if (ring !in StarLifterGeometry.RINGS.indices) return null
        val surface = StarLifterGeometry.Surface.entries.firstOrNull {
            it.name.equals(id.substringAfter('/'), ignoreCase = true)
        } ?: return null
        return StarLifterTerminalPreview.GuidePart(ring, surface)
    }

    private fun pickModelPart(part: StarLifterTerminalPreview.GuidePart): Boolean {
        val target = SemanticObjectRef(ResourceReference.Type.MODEL, GuideId.parse(controller.itemKey.toString()),
            "ring-${part.ring + 1}/${part.surface.name.lowercase(Locale.ROOT)}")
        val marks = GuideResources.library.annotationsFor(target)
        selectedSubject = target
        projection.annotate(part, Component.literal(marks.firstOrNull()?.summary.orEmpty().take(65)))
        if (marks.isEmpty()) return false
        showConnections(marks)
        return true
    }

    internal fun openCapture(destination: GuideDestination, duration: Int) {
        val capacity = StellarCaptureRules.current().workTicks()
        val prior = captureViews[destination]
        val state = prior?.takeIf { it.sandbox.duration == duration && it.sandbox.capacity == capacity }
            ?: CaptureDemonstrationScreen.State(StellarCaptureSandbox(capacity, duration)).also { captureViews[destination] = it }
        ForgeHooksClient.pushGuiLayer(client, CaptureDemonstrationScreen(state))
    }

    internal fun revealGuideSearch() {
        revealGuideIndex(true)
    }

    internal fun setGuideQuery(value: String) {
        search?.let { input ->
            input.value = value
            guide.search(value)
            refreshGuideIndex()
            index.jump(0.0)
            setFocused(input)
        }
    }

    private fun revealGuideIndex(commands: Boolean) {
        switch(Page.KNOWLEDGE)
        commandSearch = commands
        if (commands || !children().contains(index)) {
            compactIndex = !commands || !searchBesideReader()
            compactContents = false
        }
        buildWidgets()
        search?.let(::setFocused)
    }

    private fun showGuideList(list: ArchiveGuidePage.ListMode) {
        guide.listMode = if (guide.listMode == list) ArchiveGuidePage.ListMode.TREE else list
        guide.search("")
        revealGuideIndex(false)
        index.jump(0.0)
    }

    internal fun guideView(view: String): (() -> Unit)? = when (view) {
        "organization" -> { { switch(Page.GROUP) } }
        "structure" -> { {
            openProduct(controller)
            productDetails = false
            buildWidgets()
        } }
        "records" -> if (sync == null) null else { { switch(Page.RECORDS) } }
        "civilization" -> if (!hasEntry("device_harvester")) null else { { openCivilization("device_harvester") } }
        "research" -> openResearch?.let { action -> { onClose(); action() } }
        else -> null
    }
    internal fun displayNumber(value: Long): String = number.format(value)
    internal fun displayNumber(value: BigInteger): String = number.format(value)
    internal fun displayedBatches(): Long = if (reducedMotion() || batchCount.settled()) batchTo
        else batchFrom + ((batchTo - batchFrom).toDouble() * batchCount.value()).toLong()
    internal fun reducedMotion() = D.reduced()
    internal fun accent() = if (page == Page.GROUP && brand != BrandRegistry.GROUP) {
        0xff000000.toInt() or brand.highlight
    } else page.ink

    internal val interfaceScale get() = Config.knowledgeUiScale() / 100f
    private val layout get() = Config.knowledgeLayout()
    internal val expandedCover get() = layout == KnowledgeLayout.IMMERSIVE ||
        layout == KnowledgeLayout.STANDARD && firstCoreArchive && guide.document?.id == STAR_LIFTER
    internal val focusedReader get() = page == Page.KNOWLEDGE && layout in setOf(KnowledgeLayout.FOCUS, KnowledgeLayout.FULLSCREEN)
    private val engineeringWorkspace get() = page == Page.KNOWLEDGE && layout == KnowledgeLayout.ENGINEERING &&
        guide.document?.id == STAR_LIFTER
    private val titleHeight get() = (33 * interfaceScale).roundToInt()
    private val controlHeight get() = (20 * interfaceScale).roundToInt()
    private val tabsEnd get() = titleHeight + controlHeight + 3
    private val auxiliaryRow get() = page == Page.PRODUCTS || page == Page.RECORDS
    private val bodyTop get() = if (immersive) titleHeight + 3 else tabsEnd + if (auxiliaryRow) controlHeight + 6 else 4
    private val footerHeight get() = 17
    private val immersive get() = page == Page.KNOWLEDGE && layout in setOf(KnowledgeLayout.IMMERSIVE, KnowledgeLayout.FULLSCREEN) &&
        !compactIndex && !compactContents && !commandSearch
    private val uiTextScale get() = D.NAV_SIZE * interfaceScale / archiveFont.lineHeight

    private fun compactLayout() = width < (455 * interfaceScale).roundToInt() ||
        page == Page.KNOWLEDGE && (Config.knowledgeCompact() || layout == KnowledgeLayout.COMPACT)

    private fun paneWidth(side: Side, inner: Int): Int {
        dividerDrag?.takeIf { it.side == side }?.let { return it.width }
        val inspector = side == Side.INSPECTOR
        val saved = Config.knowledgePane(layout, inspector)
        if (saved != 0) return kotlin.math.abs(saved).coerceAtLeast((ArchiveLayout.MIN_PANE * interfaceScale).roundToInt()) *
            if (saved > 0) 1 else -1
        val requested = if (inspector) (inner * if (layout == KnowledgeLayout.ENGINEERING) .18f else .15f).roundToInt()
            else if (Config.knowledgeNavWidth() == 156) (inner * .21f).roundToInt() else Config.knowledgeNavWidth()
        val width = requested.coerceIn((ArchiveLayout.MIN_PANE * interfaceScale).roundToInt(), ArchiveLayout.MAX_PANE)
        val showByDefault = if (inspector) layout in setOf(KnowledgeLayout.STANDARD, KnowledgeLayout.ENGINEERING) &&
            Config.knowledgeContents() else layout == KnowledgeLayout.STANDARD
        return if (showByDefault) width else -width
    }

    private fun savePane(side: Side, width: Int) {
        Config.setKnowledgePane(layout, side == Side.INSPECTOR, width.coerceIn(-ArchiveLayout.MAX_PANE, ArchiveLayout.MAX_PANE))
        Config.SPEC.save()
    }

    private fun setReadingZoom(value: Int, pivot: Double? = null) {
        val next = value.coerceIn(Config.MIN_READING_ZOOM, Config.MAX_READING_ZOOM)
        if (next == Config.knowledgeReadingZoom()) return
        Config.setKnowledgeReadingZoom(next)
        Config.SPEC.save()
        refreshGuideBody(pivot)
    }

    private fun openWorkspaceMenu() {
        val choices = listOf(KnowledgeLayout.STANDARD, KnowledgeLayout.ENGINEERING, KnowledgeLayout.IMMERSIVE,
            KnowledgeLayout.SPLIT, KnowledgeLayout.FULLSCREEN)
        openViewMenu(Component.translatable("gt_shanhai.ukn.navigation.workspace"), choices.map { choice ->
            Component.translatable("gt_shanhai.ukn.layout." + choice.name.lowercase(Locale.ROOT)) to { selectWorkspace(choice) }
        })
    }

    private fun selectWorkspace(next: KnowledgeLayout) {
        if (next == layout) return
        if (page == Page.KNOWLEDGE) {
            rememberReading()
            rememberComparison()
            workspaceIndexOffsets[layout] = index.offset
        }
        if (layout == KnowledgeLayout.FULLSCREEN) leaveFullScreen()
        Config.setKnowledgeLayout(next)
        if (next == KnowledgeLayout.FULLSCREEN) enterFullScreen()
        if (next == KnowledgeLayout.SPLIT) ensureComparison()
        if (engineeringWorkspace) {
            projection.select(controller)
            projection.showBlueprint(coverVector)
        }
        Config.setKnowledgeCompact(false)
        if (commandSearch) finishSearch()
        compactIndex = false
        compactContents = false
        Config.SPEC.save()
        buildWidgets()
        if (page == Page.KNOWLEDGE) {
            index.jump(workspaceIndexOffsets[next] ?: 0.0)
            main.transition(D.now(), 1)
        }
    }

    private fun searchBesideReader() =
        width >= 28 + ArchiveLayout.MIN_READER + ArchiveLayout.GAP + (208 * interfaceScale).roundToInt()

    private fun buildWidgets(keepAnchor: Boolean = true) {
        val retainSearch = search?.isFocused == true
        val retainReader = focused as? ArchivePane
        val hadComparison = children().contains(comparison)
        val readingPosition = if (keepAnchor && page == Page.KNOWLEDGE && children().contains(main)) main.readingPosition() else null
        val comparisonPosition = if (keepAnchor && hadComparison) comparison.readingPosition() else null
        val hadIndex = children().contains(index)
        val hadContents = children().contains(contents)
        clearWidgets()
        val skipLabel = KnowledgeAccess.text("nexus.skip")
        val skipWidth = minOf(width - 12, archiveFont.width(skipLabel) + 24).coerceAtLeast(1)
        skip = addRenderableWidget(ArchiveButton(archiveFont, (width - skipWidth) / 2, height - 39,
            skipWidth, 21, skipLabel, { D.CYAN }, { false }) {
            nexus.sample(D.now(), source != null)
            nexus.skip(D.now())
        }).also { it.visible = nexus.canSkip }
        projectionButtons.clear()
        search = null
        productDrawer = false
        main.overlay = false
        val margin = if (width < 300) 6 else 14
        val right = width - margin
        val inner = right - margin
        dividers.clear()
        index.textScale = uiTextScale
        contents.textScale = D.TOC_SIZE / archiveFont.lineHeight
        main.textScale = uiTextScale
        comparison.textScale = uiTextScale
        if (projectionFullscreen) {
            projection.visible = true
            addProjection(margin, titleHeight + 4, inner, height - 12)
            button(right - 80, 9, 80, 18, Component.translatable("gui.back"), action = ::toggleProjectionFullscreen).flat = true
            return
        }
        val knowledge = page == Page.KNOWLEDGE
        val isSplit = knowledge && layout == KnowledgeLayout.SPLIT
        if (isSplit) ensureComparison()
        val compact = compactLayout()
        val hasContents = engineeringWorkspace || knowledge && guide.document != null
        val toolSize = (23 * interfaceScale).roundToInt()
        val topSearch = knowledge && !commandSearch && !immersive && inner >= (500 * interfaceScale).roundToInt()
        val labels = Page.entries.map { route -> when (route) {
            Page.CIVILIZATION -> Component.translatable(CivilizationArchives.TEXT + "tab")
            Page.KNOWLEDGE -> Component.translatable("gt_shanhai.ukn.document")
            else -> D.text("archive." + route.key)
        } }
        val tabWidths = labels.map { (archiveFont.width(it) * uiTextScale).roundToInt() + 20 }
        val navigationTools = toolSize * 3 + 5
        val fit = ((inner - navigationTools - 3f * labels.lastIndex) / tabWidths.sum()).coerceIn(.01f, 1f)
        var tabLeft = margin
        nav = Page.entries.mapIndexed { i, route ->
            val iconsOnly = fit < .87f
            val tabWidth = if (iconsOnly) minOf(toolSize + 2,
                ((inner - navigationTools - 3 * labels.lastIndex) / labels.size).coerceAtLeast(1))
            else (tabWidths[i] * fit).toInt().coerceAtLeast(1)
            button(tabLeft, titleHeight + 1, tabWidth, controlHeight, labels[i],
                { page == route }) { switch(route) }.also {
                it.flat = true
                it.visible = !immersive
                if (iconsOnly) it.icon = "ukn_" + listOf("document", "mindmap", "structure", "history", "workspace")[i]
                tabLeft += tabWidth + 3
            }
        }
        nav.last().active = chapters.isNotEmpty()
        fun toolbar(x: Int, icon: String, label: Component, action: () -> Unit) {
            button(x, (titleHeight - controlHeight) / 2, toolSize - 2, controlHeight, label, action = action).also {
                it.flat = true
                it.icon = "ukn_$icon"
                it.tooltip = Tooltip.create(label)
            }
        }
        toolbar(right - toolSize, "close", Component.translatable("gui.back"), ::onClose)
        toolbar(right - toolSize * 2, "settings", D.ui("settings"), ::openSettings)
        toolbar(right - toolSize * 3, "favorites", Component.translatable("gt_shanhai.ukn.selector.favorites")) {
            showGuideList(ArchiveGuidePage.ListMode.FAVORITES)
        }
        toolbar(right - toolSize * 4, "history", Component.translatable("gt_shanhai.ukn.selector.history")) {
            val history = buildList<Pair<Component, () -> Unit>> {
                if (previousReads.isNotEmpty()) add(Component.translatable("gt_shanhai.ukn.navigation.back") to { traverseReads(true) })
                if (nextReads.isNotEmpty()) add(Component.translatable("gt_shanhai.ukn.navigation.forward") to { traverseReads(false) })
                add(Component.translatable("gt_shanhai.ukn.selector.history") to { showGuideList(ArchiveGuidePage.ListMode.HISTORY) })
            }
            openViewMenu(Component.translatable("gt_shanhai.ukn.selector.history"), history)
        }
        if (!topSearch) toolbar(right - toolSize * 5, "search", Component.translatable("gt_shanhai.ukn.search"), ::revealGuideSearch)

        val hasIndex = page != Page.GROUP
        val leftPreference = paneWidth(Side.NAVIGATION, inner)
        val rightPreference = paneWidth(Side.INSPECTOR, inner)
        val readerWidth = when {
            engineeringWorkspace -> 310
            knowledge -> ArchiveLayout.MIN_READER
            else -> (300 * interfaceScale).roundToInt()
        }
        val panes = ArchiveLayout.panes(inner, if (compact || immersive || !hasIndex) 0
            else if (knowledge) leftPreference else if (sidebarOpen) Config.knowledgeNavWidth() else 0,
            if (compact || immersive || !hasContents) 0 else rightPreference, interfaceScale, readerWidth)
        val splitSearch = commandSearch && searchBesideReader()
        if (commandSearch) compactIndex = !splitSearch
        val sidebar = if (splitSearch) (inner - ArchiveLayout.MIN_READER - ArchiveLayout.GAP).coerceAtMost(340)
            else if (compactIndex) 0 else panes.navigation
        val rightSidebar = if (compactIndex || compactContents || splitSearch) 0 else panes.inspector
        val showIndex = hasIndex && (compactIndex || sidebar > 0)
        val showContents = hasContents && (compactContents || rightSidebar > 0)
        val separate = page == Page.PRODUCTS && inner - sidebar >= 486
        productDrawer = page == Page.PRODUCTS && !separate && !compactIndex && productDetails
        val showProjection = !compactIndex &&
            (engineeringWorkspace || page == Page.PRODUCTS)
        val bottom = (height - footerHeight).coerceAtLeast(bodyTop + 1)
        val indexWidth = if (compactIndex) inner else sidebar
        if (sidebar > 0 && knowledge && !splitSearch) dividers[Side.NAVIGATION] = margin + sidebar + ArchiveLayout.GAP / 2
        if (rightSidebar > 0) dividers[Side.INSPECTOR] = right - rightSidebar - ArchiveLayout.GAP / 2
        fun navigationTool(slot: Int, icon: String, label: Component, selected: Boolean, action: () -> Unit) {
            button(right - slot * toolSize, titleHeight + 1,
                toolSize - 2, controlHeight, label, { selected }, action).also {
                it.flat = true
                it.icon = "ukn_$icon"
                it.tooltip = Tooltip.create(label)
            }
        }
        if (hasIndex && !immersive) {
            val name = if (knowledge) Component.translatable("gt_shanhai.ukn.navigation.space") else D.ui("index")
            navigationTool(3, "space", name, showIndex) {
                if (compact || layout == KnowledgeLayout.FOCUS || compactIndex || sidebar == 0 && (!knowledge || leftPreference > 0 ||
                        ArchiveLayout.panes(inner, -leftPreference, 0, interfaceScale, readerWidth).navigation == 0)) {
                    compactIndex = !compactIndex
                    if (!compactIndex && commandSearch) finishSearch()
                    compactContents = false
                } else if (knowledge) savePane(Side.NAVIGATION, -leftPreference)
                else sidebarOpen = !sidebarOpen
                buildWidgets()
            }
        }
        if (hasContents && !immersive) {
            val key = if (engineeringWorkspace) "navigation.inspector" else if (showContents) "navigation.hide_contents" else "navigation.contents"
            val label = Component.translatable("gt_shanhai.ukn.$key")
            navigationTool(2, "contents", label, showContents) {
                if (compact || layout == KnowledgeLayout.FOCUS || compactContents || rightSidebar == 0 && (rightPreference > 0 ||
                        ArchiveLayout.panes(inner, sidebar, -rightPreference, interfaceScale, readerWidth).inspector == 0)) {
                    compactContents = !compactContents
                    compactIndex = false
                    if (commandSearch) finishSearch()
                } else savePane(Side.INSPECTOR, -rightPreference)
                buildWidgets()
                if (compactContents) setFocused(contents)
            }
        }
        val mode = Component.translatable("gt_shanhai.ukn.layout." + layout.name.lowercase(Locale.ROOT))
        val modeLabel = Component.translatable("gt_shanhai.ukn.navigation.workspace_mode", mode)
        val splitBudget = inner - sidebar - rightSidebar - (if (sidebar > 0) ArchiveLayout.GAP else 0) -
            (if (rightSidebar > 0) ArchiveLayout.GAP else 0)
        val dualReader = isSplit && !commandSearch && !compactIndex && !compactContents &&
            splitBudget >= 2 * MIN_SPLIT_READER + ArchiveLayout.GAP
        if (knowledge) {
            if (immersive) toolbar(right - toolSize * 6, "workspace", modeLabel, ::openWorkspaceMenu)
            else navigationTool(1, "workspace", modeLabel, layout != KnowledgeLayout.STANDARD, ::openWorkspaceMenu)
        }
        if (knowledge && !showProjection && !compactIndex && !compactContents) {
            val label = Component.translatable("gt_shanhai.ukn.navigation.top")
            button(right - 22, height - footerHeight, 22, footerHeight, label) { main.jump(0.0) }.also {
                it.flat = true
                it.icon = "ukn_top"
                it.tooltip = Tooltip.create(label)
            }
        }
        if (page == Page.PRODUCTS && !separate) {
            val key = if (productDetails) "projection" else "detail"
            button(margin, tabsEnd + 3, toolSize, controlHeight, D.ui(key)) {
                productDetails = !productDetails
                compactIndex = false
                buildWidgets()
            }.also { it.icon = if (productDetails) "ukn_structure" else "ukn_contents" }
        }
        if (page == Page.RECORDS) {
            val followButton = button(margin, tabsEnd + 3, minOf(115, inner / 2), controlHeight, D.ui("follow"), { follow }) {
                follow = !follow
                if (follow) main.jump(0.0)
            }
            followButton.tooltip = Tooltip.create(D.ui("follow_help"))
        }
        val commandWidth = if (splitSearch) sidebar else minOf(inner, (690 * interfaceScale).roundToInt())
        val commandLeft = if (splitSearch) margin else (width - commandWidth) / 2
        if (topSearch || commandSearch || showIndex && page != Page.CIVILIZATION && !knowledge) {
                val hint = if (page == Page.KNOWLEDGE) Component.translatable("gt_shanhai.ukn.search") else D.ui("search")
                val searchWidth = if (commandSearch) commandWidth - 16 else if (topSearch) minOf(230, inner / 3) else indexWidth - 8
                val leftSearch = if (commandSearch) commandLeft + 8 else if (topSearch) right - toolSize * 4 - 8 - searchWidth else margin + 4
                val input = D.field(archiveFont, leftSearch, if (topSearch && !commandSearch) (titleHeight - 18) / 2 else bodyTop + 4,
                    searchWidth, 18, hint, 80)
                input.value = if (page == Page.KNOWLEDGE) guide.query else queries[page.ordinal]
                input.setOnChange { value ->
                    if (page == Page.KNOWLEDGE) {
                        guide.search(value)
                        if (!commandSearch && topSearch && value.isNotBlank()) revealGuideSearch()
                        else refreshGuideIndex()
                    } else {
                        queries[page.ordinal] = value
                        refresh()
                    }
                    if (page == Page.RECORDS) main.jump(0.0) else index.jump(0.0)
                }
                search = addRenderableWidget(input)
                if (retainSearch) setFocused(input)
        }
        if (showIndex) {
            val top = bodyTop + if (search != null && (!topSearch || commandSearch)) 25 else 0
            index.place(if (commandSearch) commandLeft else margin, top, if (commandSearch) commandWidth else indexWidth, bottom - top)
            addRenderableWidget(index)
        }
        val detailLeft = margin + if (sidebar > 0) sidebar + ArchiveLayout.GAP else 0
        val detailWidth = (right - detailLeft - if (rightSidebar > 0) rightSidebar + ArchiveLayout.GAP else 0).coerceAtLeast(1)
        val detailPanelWidth = when {
            separate -> (detailWidth * .32f).roundToInt().coerceIn(164, 286)
            productDrawer -> minOf(250, detailWidth - 8)
            else -> detailWidth
        }
        val projectionWidth = if (separate) detailWidth - detailPanelWidth - ArchiveLayout.GAP else detailWidth
        val showDetails = !compactIndex && (!showProjection || separate || productDrawer)
        val showComparison = isSplit && showDetails && !commandSearch && !compactContents && (dualReader || comparisonOnly)
        if (isSplit && !dualReader && !commandSearch && !compactIndex && !compactContents) {
            navigationTool(4, "document", Component.translatable("gt_shanhai.ukn.navigation.comparison"), comparisonOnly) {
                rememberReading()
                rememberComparison()
                comparisonOnly = !comparisonOnly
                buildWidgets()
                setFocused(if (comparisonOnly) comparison else main)
            }
        }
        if (showDetails && (!showComparison || dualReader)) {
            val available = detailWidth - if (separate) projectionWidth + ArchiveLayout.GAP else 0
            val readingWidth = when {
                dualReader -> {
                    val total = available - ArchiveLayout.GAP
                    val requested = dividerDrag?.takeIf { it.side == Side.COMPARISON }?.width
                        ?: (total * (Config.knowledgeSplitPercent() / 100f)).roundToInt()
                    requested.coerceIn(MIN_SPLIT_READER, total - MIN_SPLIT_READER)
                }
                productDrawer -> detailPanelWidth
                focusedReader -> minOf(available, Config.knowledgeReadingWidth() + D.GUTTER * 2)
                else -> available
            }
            val left = when {
                dualReader -> detailLeft
                separate || productDrawer -> right - detailPanelWidth
                else -> detailLeft + (available - readingWidth) / 2
            }
            main.overlay = productDrawer
            main.place(left, bodyTop, readingWidth, bottom - bodyTop)
            if (!productDrawer) addRenderableWidget(main)
        }
        if (showComparison) {
            val left = if (dualReader) main.x + main.width + ArchiveLayout.GAP else detailLeft
            comparison.place(left, bodyTop, (detailLeft + detailWidth - left).coerceAtLeast(1), bottom - bodyTop)
            addRenderableWidget(comparison)
            if (dualReader) dividers[Side.COMPARISON] = left - ArchiveLayout.GAP / 2
        }
        projection.visible = showProjection
        if (showProjection) addProjection(detailLeft, bodyTop, projectionWidth, bottom)
        else if (!returningToCover) projection.suspendMotion()
        if (productDrawer) addRenderableWidget(main)
        if (showContents) {
            val contentsWidth = if (compactContents) minOf(inner, (205 * interfaceScale).roundToInt()) else rightSidebar
            contents.overlay = compactContents
            contents.place(right - contentsWidth, bodyTop, contentsWidth, bottom - bodyTop)
            addRenderableWidget(contents)
        }

        main.onScroll = { if (page == Page.RECORDS) follow = false }
        refresh(keepAnchor)
        if (hadIndex != showIndex) index.revealPanel(showIndex, fromRight = false, animate = workspaceInteractive())
        if (hadContents != showContents) contents.revealPanel(showContents, fromRight = true, animate = workspaceInteractive())
        if (children().contains(main)) readingPosition?.let(main::restoreReading)
        if (showComparison) {
            if (comparisonPosition != null) comparison.restoreReading(comparisonPosition)
            else if (!hadComparison) restoreComparison()
        }
        if (!retainSearch && retainReader != null && children().contains(retainReader)) setFocused(retainReader)
    }

    private fun openSettings() = ForgeHooksClient.pushGuiLayer(client, ArchiveSettingsDrawer(
        ::selectWorkspace, { buildWidgets() }, ::openKeyBindings))

    private fun openKeyBindings() {
        ForgeHooksClient.pushGuiLayer(client, object : KeyBindsScreen(this, client.options) {
            override fun onClose() {
                client.options.save()
                ForgeHooksClient.popGuiLayer(client)
            }
        })
    }

    private val projectionButtons = linkedMapOf<ModelTool, ArchiveButton>()
    private enum class ModelTool(val icon: String) {
        MODE("structure"), TIER("layers"), EXPLODE("explode"), SECTION("section"), FULLSCREEN("fullscreen"),
        PERSPECTIVE("workspace"), RINGS("mindmap"), ISOLATE("space"), SCAN("search"), RESET("top")
    }

    private fun addProjection(x: Int, y: Int, w: Int, bottom: Int) {
        projectionButtons.clear()
        val cell = 24
        val rowHeight = 22
        val core = if (!projection.isController()) listOf(ModelTool.FULLSCREEN) else
            listOf(ModelTool.MODE, ModelTool.TIER, ModelTool.EXPLODE, ModelTool.SECTION, ModelTool.FULLSCREEN)
        val visible = core.take((w / cell - 1).coerceAtLeast(0))
        val overflow = core.drop(visible.size) + ModelTool.entries.drop(5)
        projection.place(x, y + rowHeight, w, bottom - y - rowHeight, animateProjection)
        addRenderableWidget(projection)
        visible.forEachIndexed { i, tool ->
            projectionButtons[tool] = button(x + i * cell, y, cell - 2, rowHeight - 2,
                modelLabel(tool), { modelSelected(tool) }) { runModelTool(tool) }.also { it.icon = "ukn_${tool.icon}" }
        }
        button(x + visible.size * cell, y, minOf(w, cell - 2), rowHeight - 2,
            Component.translatable("gt_shanhai.ukn.projection.tools")) {
            val choices = overflow.filter(::modelEnabled).map { tool -> modelLabel(tool) to { runModelTool(tool) } }
            if (choices.isNotEmpty()) openViewMenu(Component.translatable("gt_shanhai.ukn.projection.tools"), choices)
        }.also { it.icon = "ukn_more"; it.active = overflow.any(::modelEnabled) }
        syncProjectionControls()
    }

    private fun modelLabel(tool: ModelTool): Component = when (tool) {
        ModelTool.MODE -> Component.translatable("gt_shanhai.ukn." +
            if (projection.isBlueprint()) "projection.show_model" else "projection.show_svg")
        ModelTool.TIER -> Component.translatable("gt_shanhai.ukn.material.tier", projection.materialTier)
        ModelTool.SECTION -> Component.translatable("gt_shanhai.ukn.projection.section")
        ModelTool.FULLSCREEN -> Component.translatable("gt_shanhai.ukn.graph." + if (projectionFullscreen) "window" else "fullscreen")
        ModelTool.RESET -> Component.translatable("gt_shanhai.ukn.graph.fit")
        else -> D.ui(tool.name.lowercase(Locale.ROOT))
    }

    private fun modelSelected(tool: ModelTool) = when (tool) {
        ModelTool.MODE -> projection.isBlueprint()
        ModelTool.EXPLODE -> projection.isExploded()
        ModelTool.SECTION -> projection.isSection()
        ModelTool.PERSPECTIVE -> projection.isPerspective()
        ModelTool.RINGS -> projection.selectedRing() >= 0
        ModelTool.ISOLATE -> projection.isIsolated()
        else -> false
    }

    private fun modelEnabled(tool: ModelTool) = tool == ModelTool.FULLSCREEN || projection.isController() && when (tool) {
        ModelTool.MODE, ModelTool.SECTION -> projection.isBlueprint() || projection.blueprintAvailable()
        ModelTool.EXPLODE, ModelTool.PERSPECTIVE, ModelTool.SCAN -> !projection.isBlueprint()
        ModelTool.ISOLATE -> projection.selectedRing() >= 0
        else -> true
    }

    private fun runModelTool(tool: ModelTool) {
        if (!modelEnabled(tool)) return
        D.feedback(D.Cue.FOCUS)
        when (tool) {
            ModelTool.MODE -> projection.toggleBlueprint()
            ModelTool.TIER -> projection.cycleMaterial()
            ModelTool.EXPLODE -> projection.toggleExplosion()
            ModelTool.SECTION -> {
                if (projection.isBlueprint()) projection.toggleSection()
                else {
                    projection.showBlueprint(true)
                    if (!projection.isSection()) projection.toggleSection()
                }
            }
            ModelTool.FULLSCREEN -> toggleProjectionFullscreen()
            ModelTool.PERSPECTIVE -> projection.togglePerspective()
            ModelTool.RINGS -> projection.cycleRing()
            ModelTool.ISOLATE -> projection.toggleIsolate()
            ModelTool.SCAN -> projection.scan()
            ModelTool.RESET -> projection.reset()
        }
        if (tool == ModelTool.MODE || tool == ModelTool.SECTION) coverVector = projection.isBlueprint()
        syncProjectionControls()
    }

    private fun toggleProjectionFullscreen() {
        projection.cancelDrag()
        projectionFullscreen = !projectionFullscreen
        if (!projectionFullscreen && coverFullscreen && coverBounds != null && !reducedMotion()) {
            val cover = checkNotNull(coverBounds)
            returningToCover = true
            projection.place(cover.x(), cover.y(), cover.width(), cover.height(), animate = true)
        }
        if (!projectionFullscreen) coverFullscreen = false
        animateProjection = true
        try { buildWidgets() } finally { animateProjection = false }
        if (children().contains(projection)) setFocused(projection) else if (children().contains(main)) setFocused(main)
    }

    private fun syncProjectionControls() {
        for ((tool, button) in projectionButtons) {
            button.active = modelEnabled(tool)
            if (tool != ModelTool.MODE && tool != ModelTool.TIER) continue
            val label = modelLabel(tool)
            if (button.message != label) {
                button.message = label
                button.tooltip = Tooltip.create(label)
            }
        }
    }

    private fun button(x: Int, y: Int, w: Int, h: Int, text: Component, selected: () -> Boolean = { false },
                       action: () -> Unit): ArchiveButton =
        addRenderableWidget(ArchiveButton(archiveFont, x, y, w, h, text, ::accent, selected, action)).also {
            it.textScale = uiTextScale
            it.tooltip = Tooltip.create(text)
        }

    internal fun refresh(keepAnchor: Boolean = true) {
        if (children().contains(index)) index.replace(pages.index(), keepAnchor)
        if (children().contains(main)) ArchivePerformance.measure(ArchivePerformance.Stage.PAGE_LAYOUT) {
            main.replace(pages.main(), keepAnchor)
        }
        if (children().contains(contents)) contents.replace(
            if (engineeringWorkspace) projection.inspector(contents) else guide.contents(), keepAnchor)
        refreshComparison()
    }

    internal fun refreshIndex() {
        if (children().contains(index)) index.replace(pages.index())
    }

    internal fun refreshGuideBody(pivot: Double? = null) {
        if (page == Page.KNOWLEDGE && children().contains(main)) ArchivePerformance.measure(ArchivePerformance.Stage.PAGE_LAYOUT) {
            main.replace(guide.body(), pivot = pivot)
        }
    }

    internal fun refreshComparison() {
        if (children().contains(comparison)) comparisonGuide?.let { view ->
            ArchivePerformance.measure(ArchivePerformance.Stage.PAGE_LAYOUT) { comparison.replace(view.body()) }
        }
    }

    internal fun refreshGuideIndex() {
        if (page == Page.KNOWLEDGE && children().contains(index)) index.replace(guide.index())
    }

    internal fun refreshGuideContents(keepAnchor: Boolean = true) {
        if (page != Page.KNOWLEDGE || !children().contains(contents)) return
        contextSelectionRevision = main.selectionRevision
        contents.replace(if (engineeringWorkspace) projection.inspector(contents) else guide.contents(), keepAnchor)
    }

    private fun rect(left: Int, top: Int, right: Int, bottom: Int) =
        Rect(left.toDouble(), top.toDouble(), (right - left).coerceAtLeast(0).toDouble(),
            (bottom - top).coerceAtLeast(0).toDouble())

    private fun workspace(frame: NexusSequence.Frame): Rect {
        val origin = source.takeIf { frame.source > 0f }
        val x = NexusSequence.mix(width / 2f, (origin?.u ?: .5f) * width, frame.source)
        val y = NexusSequence.mix(height * .44f, (origin?.v ?: .44f) * height, frame.source)
        return rect(NexusSequence.mix(x, 0f, frame.horizontal).roundToInt(),
            NexusSequence.mix(y, 0f, frame.vertical).roundToInt(),
            NexusSequence.mix(x, width.toFloat(), frame.horizontal).roundToInt(),
            NexusSequence.mix(y, height.toFloat(), frame.vertical).roundToInt())
    }

    private fun headerClip(frame: NexusSequence.Frame) =
        rect(0, 0, width, (bodyTop * frame.header).roundToInt())
    private fun footerClip(frame: NexusSequence.Frame) =
        rect(0, height - (footerHeight * frame.footer).roundToInt(), width, height)

    internal fun nexusClip(widget: AbstractWidget): Rect? {
        val shell = workspaceClip ?: return null
        val frame = presented
        val x = widget.x
        val y = widget.y
        val w = widget.width
        val h = widget.height
        val clip = when {
            widget === index || widget === search && y >= bodyTop ->
                rect(x, y, x + (w * frame.tree).roundToInt(), y + h)
            widget === contents -> rect(x + (w * (1 - frame.inspector)).roundToInt(), y, x + w, y + h)
            y >= height - footerHeight -> footerClip(frame)
            y < bodyTop -> headerClip(frame)
            else -> rect(x, y, x + w, y + (h * frame.reader).roundToInt())
        }
        return clip.intersect(shell).intersect(rect(x, y, x + w, y + h))
    }

    private inline fun clipped(g: GuiGraphics, area: Rect?, draw: () -> Unit) {
        if (area == null) {
            draw()
            return
        }
        if (area.empty()) return
        g.enableScissor(area.x().toInt(), area.y().toInt(), area.right().toInt(), area.bottom().toInt())
        try { draw() } finally { g.disableScissor() }
    }

    private fun drawWidgets(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        if (workspaceClip == null) {
            super.render(g, mx, my, partial)
            return
        }
        for (widget in super.children().filterIsInstance<AbstractWidget>()) {
            if (widget === skip) continue
            val clip = nexusClip(widget) ?: continue
            val hover = clip.contains(mx.toDouble(), my.toDouble())
            clipped(g, clip) {
                if (widget === projection) projection.nexusClip = clip
                if (widget is ArchivePane) {
                    widget.nexusClip = clip
                    widget.nexusOffset = if (widget === main || widget === comparison) ((1f - presented.reader) * 5).roundToInt() else 0
                }
                try {
                    val pointer = hover || widget === focused && isDragging
                    widget.render(g, if (pointer) mx else -1, if (pointer) my else -1, partial)
                } finally {
                    if (widget === projection) projection.nexusClip = null
                    if (widget is ArchivePane) {
                        widget.nexusClip = null
                        widget.nexusOffset = 0
                    }
                }
            }
        }
    }

    override fun children(): List<GuiEventListener> = inputChildren ?: super.children()

    private fun accepts(widget: GuiEventListener, mx: Double? = null, my: Double? = null): Boolean {
        if (widget === skip) return nexus.canSkip
        if (nexus.state == NexusSequence.State.SUSPENDING || presented.veil > .8f) return false
        val clip = (widget as? AbstractWidget)?.let(::nexusClip) ?: return true
        return if (mx == null || my == null) !clip.empty() else clip.contains(mx, my)
    }

    override fun nextFocusPath(event: FocusNavigationEvent): ComponentPath? {
        if (workspaceClip == null) return super.nextFocusPath(event)
        inputChildren = super.children().filter { accepts(it) }
        try { return super.nextFocusPath(event) } finally { inputChildren = null }
    }

    override fun getChildAt(mx: Double, my: Double): Optional<GuiEventListener> {
        if (workspaceClip == null) return super.getChildAt(mx, my)
        return Optional.ofNullable(super.children().firstOrNull { it.isMouseOver(mx, my) && accepts(it, mx, my) })
    }

    private fun clickVisible(mx: Double, my: Double, button: Int): Boolean {
        if (workspaceClip == null) return super.mouseClicked(mx, my, button)
        for (child in super.children().toList()) {
            if (accepts(child, mx, my) && child.mouseClicked(mx, my, button)) {
                if (child in super.children()) setFocused(child)
                isDragging = button == 0
                return true
            }
        }
        return false
    }

    private fun acceptVisit() {
        if (accepted || !workspaceInteractive() || guide.document?.publiclyReadable != true) return
        accepted = true
        if (!direct) NexusVisits.remember(account, readingEntry, presentedVersion)
        source = null
    }

    private fun workspaceInteractive() = nexus.state == NexusSequence.State.INTERACTIVE

    override fun render(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        ArchivePerformance.measure(ArchivePerformance.Stage.FRAME_CPU) { renderArchive(g, mx, my, partial) }
    }

    private fun renderArchive(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        dividerDrag?.let { drag ->
            if (drag.applied != drag.width) {
                drag.applied = drag.width
                buildWidgets()
            }
        }
        val now = D.now()
        val frame = nexus.sample(now, source != null)
        if (nexus.state == NexusSequence.State.CLOSED) {
            finishClose()
            return
        }
        presented = frame
        val steady = nexus.state == NexusSequence.State.INTERACTIVE
        workspaceClip = if (steady) null else workspace(frame)
        val showSkip = nexus.canSkip && client.screen === this
        skip?.visible = showSkip
        if (!showSkip && focused === skip) setFocused(null as GuiEventListener?)
        acceptVisit()
        val reduced = reducedMotion()
        val window = client.window
        visibleQuality = background.quality(ArchiveQuality.current(), now, window.width.toLong() * window.height)
        val light = visibleQuality <= ArchiveQuality.MEDIUM || client.fps in 1..44
        val intensity = if (ArchiveEffect.VECTOR.enabled()) Config.nexusVector() / 100f else 0f
        if (!steady && frame.dim > 0f && frame.veil == 0f) {
            val blur = Config.nexusBlur() / 100f * frame.dim
            if (!light && !reduced && blur > .01f)
                GlassBlur.backdrop(g, GuiRect(0f, 0f, width.toFloat(), height.toFloat()), blur)
            g.fill(0, 0, width, height, D.alpha(0xd708101e.toInt(), frame.dim))
        }
        if (frame.art > 0f) NexusOpeningArt.atmosphere(g, frame, light, intensity)
        if (frame.veil < 1f) GuiRenderUtil.withAttentionContent(g, 1f - frame.veil, 0f) {
            drawWorkspace(g, mx, my, partial, now, frame, steady, reduced, intensity, showSkip)
        }
    }

    private fun drawWorkspace(g: GuiGraphics, mx: Int, my: Int, partial: Float, now: Long, frame: NexusSequence.Frame,
                              steady: Boolean, reduced: Boolean, intensity: Float, showSkip: Boolean) {
        val margin = if (width < 300) 6 else 14
        val logoSize = 25f * interfaceScale
        val reading = page == Page.KNOWLEDGE && !engineeringWorkspace && !projectionFullscreen
        clipped(g, workspaceClip) {
            background.draw(g, width, height, mx, my, now, visibleQuality,
                reduced || reading || !ArchiveEffect.ENVIRONMENT.enabled(), ArchiveEffect.SHADER.enabled() && frame.veil <= 0f,
                1f, clipped = !steady)
            if (!steady && frame.veil <= 0f) workspaceClip?.let {
                val edge = D.alpha(D.CYAN, (1f - frame.reader) * frame.vertical * .4f)
                g.renderOutline(it.x().toInt(), it.y().toInt(), it.width().toInt(), it.height().toInt(), edge)
                if (intensity > 0f && frame.art > 0f && frame.film in 2820f..3300f) {
                    val scan = NexusSequence.section(frame.film, 2820, 3300)
                    val y = (it.y() + it.height() * scan).toInt()
                    g.fill(it.x().toInt(), y, it.right().toInt(), y + 1,
                        D.alpha(D.CYAN, frame.art * intensity * .12f * (1f - scan)))
                }
            }
        }
        if (workspaceClip?.empty() == true) {
            NexusOpeningArt.identity(g, archiveFont, frame, margin.toFloat(), 4f, logoSize, intensity)
            if (showSkip) skip?.render(g, mx, my, partial)
            return
        }
        if (projectionFullscreen) {
            clipped(g, workspaceClip?.intersect(headerClip(frame))) {
                g.fill(0, 0, width, titleHeight, D.HEADER)
                BrandClient.draw(g, BrandRegistry.GROUP, margin.toFloat(), 6f, 24f)
                D.label(g, archiveFont, Component.translatable("gt_shanhai.ukn.category.engineering"), margin + 32,
                    14, width - margin * 2 - 125, D.TEXT)
            }
            syncProjectionControls()
            drawWidgets(g, mx, my, partial)
            return
        }
        if (indicator.target() != nav[page.ordinal].x.toFloat()) indicator.setTarget(nav[page.ordinal].x.toFloat(), now)
        if (indicatorWidth.target() != nav[page.ordinal].width.toFloat()) indicatorWidth.setTarget(nav[page.ordinal].width.toFloat(), now)
        if (reduced) {
            indicator.snap(indicator.target())
            indicatorWidth.snap(indicatorWidth.target())
        } else {
            indicator.update(now)
            indicatorWidth.update(now)
        }
        if (reduced) batchCount.snap(1f) else batchCount.update(now)
        val right = width - margin
        val edge = indicator.value().roundToInt()
        val headerSearch = search?.takeIf { it.y < titleHeight }
        val toolbarWidth = (23 * interfaceScale).roundToInt() * if (immersive) 6 else if (headerSearch == null) 5 else 4
        val headerBottom = if (immersive) titleHeight else tabsEnd
        clipped(g, workspaceClip?.intersect(headerClip(frame))) {
        g.fillGradient(0, 0, width, headerBottom, D.HEADER, D.alpha(D.SPACE, .95f))
        g.fill(margin, titleHeight, right, titleHeight + 1, D.LINE)
        if (!immersive) g.fill(margin, tabsEnd - 1, right, tabsEnd, D.LINE)
        if (frame.dock >= 1f) BrandClient.draw(g, BrandRegistry.GROUP, margin.toFloat(), 4f, logoSize)
        val titleX = margin + logoSize.roundToInt() + 8
        val titleWidth = (headerSearch?.x ?: (right - toolbarWidth)) - titleX - 8
        D.label(g, archiveFont, title, titleX, (5 * interfaceScale).roundToInt(), titleWidth, D.TEXT, 1.28f * interfaceScale)
        val archiveTitle = guide.document?.title?.takeIf { page == Page.KNOWLEDGE && children().contains(main) }
        val compactTitle = if (archiveTitle == null) 0f else guide.coverCollapse
        val subtitleY = (19 * interfaceScale).roundToInt()
        if (archiveTitle != null && compactTitle >= .5f) {
            D.label(g, archiveFont, Component.literal(archiveTitle), titleX, subtitleY, titleWidth, D.GOLD, .94f * interfaceScale)
        } else {
            D.label(g, archiveFont, Component.translatable("gt_shanhai.ukn.subtitle"), titleX, subtitleY, titleWidth,
                D.MUTED, .88f * interfaceScale)
        }
        if (!immersive && indicatorWidth.value() > 6) g.fill(edge + 3, tabsEnd - 2,
            edge + indicatorWidth.value().roundToInt() - 3, tabsEnd, accent())
        }
        clipped(g, workspaceClip?.intersect(footerClip(frame))) {
        g.fill(0, height - footerHeight, width, height, D.HEADER)
        g.fill(margin, height - footerHeight, right, height - footerHeight + 1, D.LINE)
        val documentSummary = if (page == Page.KNOWLEDGE) listOfNotNull(guide.document?.metadata?.get("revision"),
            "${Config.knowledgeReadingZoom()}%", Component.translatable("gt_shanhai.ukn.layout." + layout.name.lowercase(Locale.ROOT)).string)
            .joinToString("  ·  ") else ""
        val summaryWidth = minOf(archiveFont.width(documentSummary), width / 2)
        val summaryRight = right - if (page == Page.KNOWLEDGE && !compactIndex && !compactContents) 29 else 0
        D.label(g, archiveFont, cachedStatus, margin + 2, height - footerHeight + 5, summaryRight - margin - summaryWidth - 10,
            if (telemetry.ready || sync == null && guide.document != null) D.CYAN else D.GOLD)
        if (summaryWidth > 0) D.label(g, archiveFont, Component.literal(documentSummary), summaryRight - summaryWidth,
            height - footerHeight + 5, summaryWidth, D.MUTED)
        if (page == Page.KNOWLEDGE && children().contains(main)) {
            guide.trackSection()
            if (main.offset > 0) g.fill(main.x, height - footerHeight,
                main.x + (main.width * main.progress).roundToInt(), height - footerHeight + 1, D.alpha(D.CYAN, .67f))
        }
        }
        if (projection.visible) syncProjectionControls()
        val coveredByPanel = closingPanelAt(mx.toDouble(), my.toDouble())
        drawWidgets(g, if (coveredByPanel) -1 else mx, if (coveredByPanel) -1 else my, partial)
        clipped(g, workspaceClip) {
        if (!children().contains(index)) index.renderClosingPanel(g, partial)
        if (!children().contains(contents)) contents.renderClosingPanel(g, partial)
        if (returningToCover) {
            if (projection.moving()) {
                projection.visible = true
                g.enableScissor(main.x, bodyTop, main.x + main.width, height - footerHeight)
                try {
                    g.fill(projection.x, projection.y, projection.x + projection.width, projection.y + projection.height, D.HEADER)
                    projection.render(g, -1, -1, partial)
                } finally {
                    g.disableScissor()
                    projection.visible = false
                }
            } else {
                returningToCover = false
                projection.suspendMotion()
            }
        }
        for ((side, divider) in dividers) {
            val preview = dividerDrag?.takeIf { it.side == side }
            g.fill(divider, bodyTop, divider + 1, height - footerHeight,
                if (preview != null || kotlin.math.abs(mx - divider) <= 3) D.MUTED else D.alpha(D.LINE, .6f))
        }
        val reader = selectedReader
        selectionToolbar.render(g, mx, my, partial, if (nexus.state != NexusSequence.State.SUSPENDING &&
            selectionVisible() && !reader.draggingSelection) reader.selectedBounds() else null, now)
        }
        if (!steady) {
            NexusOpeningArt.identity(g, archiveFont, frame, margin.toFloat(), 4f, logoSize, intensity)
            source?.takeIf { frame.source > 0f }?.let { anchor ->
                val x = NexusSequence.mix((main.x + main.width / 2).toFloat(), width * anchor.u, frame.source)
                val y = NexusSequence.mix((main.y + minOf(main.height / 3, 60)).toFloat(), height * anchor.v, frame.source)
                val ink = ResearchInk(g)
                ink.outline(StellarResearchGraphRenderer.CIRCLE, x.toDouble(), y.toDouble(), 5.0 + 7 * (1 - frame.source),
                    D.alpha(D.CYAN, frame.source * frame.dim * .85f), 1.0)
            }
            if (showSkip) skip?.render(g, mx, my, partial)
        }
        val nextTooltip = if (steady && !coveredByPanel && !selectionToolbar.contains(mx.toDouble(), my.toDouble()) &&
            !returningModelAt(mx.toDouble(), my.toDouble())) {
            if (compactContents && contents.isMouseOver(mx.toDouble(), my.toDouble())) contents.hoverLabel(mx, my)
            else (if (children().contains(index)) index.hoverLabel(mx, my) else null) ?:
                (if (children().contains(main)) main.hoverLabel(mx, my) else null) ?:
                (if (children().contains(comparison)) comparison.hoverLabel(mx, my) else null) ?:
                (if (children().contains(contents)) contents.hoverLabel(mx, my) else null)
        } else null
        if (tooltip != nextTooltip) {
            tooltip = nextTooltip
            tooltipSince = now
        }
        if (nextTooltip != null && now - tooltipSince >= if (reduced) 0 else 320) {
            val lines = archiveFont.split(nextTooltip, minOf(215, width - 24))
            g.renderTooltip(archiveFont, lines, mx, my)
        }
    }

    override fun mouseClicked(mx: Double, my: Double, button: Int): Boolean {
        if (nexus.state == NexusSequence.State.SUSPENDING || presented.veil > .8f) return true
        skip?.takeIf { nexus.canSkip && it.isMouseOver(mx, my) }?.let {
            if (it.mouseClicked(mx, my, button)) {
                setFocused(it)
                isDragging = button == 0
            }
            return true
        }
        if (workspaceClip?.contains(mx, my) == false) return true
        if (projectionFullscreen) return clickVisible(mx, my, button)
        if (returningModelAt(mx, my)) return true
        if (selectionVisible() && !selectedReader.draggingSelection) {
            if (selectionToolbar.press(mx, my, button)) return true
            if (button == 1 && selectedReader.hasSelection && accepts(selectedReader, mx, my) && selectedReader.isMouseOver(mx, my)) {
                openSelectionMenu()
                return true
            }
        }
        if (closingPanelAt(mx, my)) return true
        if (productDrawer && my >= bodyTop && accepts(main, mx, my)) {
            if (main.isMouseOver(mx, my)) {
                if (main.mouseClicked(mx, my, button)) {
                    setFocused(main)
                    isDragging = button == 0
                }
            } else if (button == 0) {
                productDetails = false
                buildWidgets()
            }
            return true
        }
        if (compactContents && contents.isMouseOver(mx, my) && accepts(contents, mx, my)) {
            if (contents.mouseClicked(mx, my, button)) {
                setFocused(contents)
                isDragging = button == 0
            }
            return true
        }
        if (button == 0 && my >= bodyTop && my < height - footerHeight &&
            (workspaceClip == null || my < bodyTop + (height - footerHeight - bodyTop) * presented.reader)) {
            val side = dividers.entries.firstOrNull { kotlin.math.abs(mx - it.value) <= 3 }?.key
            if (side != null) {
                val oldWidth = when (side) {
                    Side.NAVIGATION -> index.width
                    Side.INSPECTOR -> contents.width
                    Side.COMPARISON -> main.width
                }
                val minimum = if (side == Side.COMPARISON) MIN_SPLIT_READER else (ArchiveLayout.MIN_PANE * interfaceScale).roundToInt()
                val limit = if (side == Side.COMPARISON) oldWidth + comparison.width - minimum else {
                    val available = if (engineeringWorkspace) projection.width - 310 else main.width - ArchiveLayout.MIN_READER
                    (oldWidth + available.coerceAtLeast(0)).coerceAtMost(ArchiveLayout.MAX_PANE)
                }
                dividerDrag = DividerDrag(side, mx, oldWidth, minimum, limit, oldWidth, oldWidth)
                return true
            }
        }
        return clickVisible(mx, my, button)
    }

    override fun mouseReleased(mx: Double, my: Double, button: Int): Boolean {
        isDragging = false
        if (nexus.state == NexusSequence.State.SUSPENDING) return true
        if (selectionToolbar.release(mx, my, button)) return true
        val drag = dividerDrag
        if (button == 0 && drag != null) {
            dividerDrag = null
            if (drag.width != drag.originalWidth) {
                if (drag.side == Side.COMPARISON) {
                    val total = main.width + comparison.width
                    Config.setKnowledgeSplitPercent((100f * drag.width / total).roundToInt().coerceIn(25, 75))
                } else savePane(drag.side, drag.width)
            }
            if (drag.width != drag.applied) buildWidgets()
            return true
        }
        return focused?.mouseReleased(mx, my, button) ?: false
    }

    override fun mouseDragged(mx: Double, my: Double, button: Int, dx: Double, dy: Double): Boolean {
        if (nexus.state == NexusSequence.State.SUSPENDING) return true
        val drag = dividerDrag
        if (button == 0 && drag != null) {
            val delta = (mx - drag.origin).roundToInt()
            drag.width = (drag.originalWidth + if (drag.side == Side.INSPECTOR) -delta else delta)
                .coerceIn(drag.minimum, drag.limit)
            return true
        }
        return focused?.mouseDragged(mx, my, button, dx, dy) ?: false
    }

    override fun keyPressed(key: Int, scan: Int, modifiers: Int): Boolean {
        if (nexus.state == NexusSequence.State.SUSPENDING) return true
        if (workspaceClip != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true }
            if (presented.veil > .8f) return true
            if (focused?.let { !accepts(it) } == true) setFocused(null as GuiEventListener?)
            if (presented.header < .25f || focused === skip) {
                return super.keyPressed(key, scan, modifiers)
            }
        }
        val input = InputConstants.getKey(key, scan)
        if (commandSearch && focused === search && guide.query.isNotBlank()) {
            when (key) {
                GLFW.GLFW_KEY_UP -> if (guide.searchKey(-1)) return true
                GLFW.GLFW_KEY_DOWN -> if (guide.searchKey(1)) return true
                GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> if (guide.searchKey(0)) return true
            }
        }
        if (!projectionFullscreen) {
            if (KnowledgeAccess.backKey.isActiveAndMatches(input)) { traverseReads(true); return true }
            if (KnowledgeAccess.forwardKey.isActiveAndMatches(input)) { traverseReads(false); return true }
        }
        if (selectionVisible() && focused === selectedReader && selectedReader.hasSelection &&
            (key == GLFW.GLFW_KEY_MENU || key == GLFW.GLFW_KEY_F10 && Screen.hasShiftDown())) {
            openSelectionMenu()
            return true
        }
        if (selectionVisible() && KnowledgeAccess.notebookKey.isActiveAndMatches(input)) {
            selectedGuide.openNotebook()
            return true
        }
        if (projection.visible && key == GLFW.GLFW_KEY_F && modifiers == 0 && search?.isFocused != true) {
            toggleProjectionFullscreen(); return true
        }
        if (selectionVisible() && KnowledgeAccess.noteKey.isActiveAndMatches(input)) {
            selectedGuide.newNote(useSelection = true)
            return true
        }
        if (!projectionFullscreen && (KnowledgeAccess.searchKey.isActiveAndMatches(input) ||
                Screen.hasControlDown() && key == GLFW.GLFW_KEY_F)) { revealGuideSearch(); return true }
        val routeFocus = (focused as? ArchiveButton)?.let(nav::indexOf) ?: -1
        if (!projectionFullscreen && routeFocus >= 0 && (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT)) {
            val step = if (key == GLFW.GLFW_KEY_LEFT) -1 else 1
            val next = (routeFocus + step).mod(nav.size)
            if (nav[next].active) switch(Page.entries[next])
            return true
        }
        if (page == Page.KNOWLEDGE && Screen.hasControlDown() && key == GLFW.GLFW_KEY_0) {
            setReadingZoom(Config.DEFAULT_READING_ZOOM)
            return true
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && dividerDrag != null) {
            val restore = dividerDrag?.let { it.applied != it.originalWidth } == true
            dividerDrag = null
            if (restore) buildWidgets()
            return true
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && (focused as? ArchivePane)?.cancelDrag() == true) return true
        if (key == GLFW.GLFW_KEY_ESCAPE && projection.cancelDrag()) return true
        if (key == GLFW.GLFW_KEY_ESCAPE && projectionFullscreen) { toggleProjectionFullscreen(); return true }
        if (key == GLFW.GLFW_KEY_ESCAPE && productDrawer) { productDetails = false; buildWidgets(); return true }
        if (key == GLFW.GLFW_KEY_ESCAPE && (commandSearch || compactContents || compactIndex)) {
            if (commandSearch) finishSearch()
            compactContents = false; compactIndex = false; buildWidgets(); return true
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && layout == KnowledgeLayout.FULLSCREEN) {
            selectWorkspace(KnowledgeLayout.STANDARD)
            return true
        }
        return super.keyPressed(key, scan, modifiers)
    }

    override fun charTyped(char: Char, modifiers: Int): Boolean =
        nexus.state == NexusSequence.State.SUSPENDING || focused?.let { !accepts(it) } == true ||
            super.charTyped(char, modifiers)

    override fun mouseScrolled(mx: Double, my: Double, amount: Double): Boolean {
        if (nexus.state == NexusSequence.State.SUSPENDING || presented.veil > .8f ||
            workspaceClip?.contains(mx, my) == false) return true
        if (returningModelAt(mx, my)) return true
        if (selectionVisible() && selectionToolbar.contains(mx, my)) return true
        if (closingPanelAt(mx, my)) return true
        if (productDrawer && my >= bodyTop && accepts(main, mx, my)) {
            main.mouseScrolled(mx, my, amount)
            return true
        }
        if (!projectionFullscreen && compactContents && contents.isMouseOver(mx, my) && accepts(contents, mx, my)) {
            contents.mouseScrolled(mx, my, amount)
            return true
        }
        if (page == Page.KNOWLEDGE && !projectionFullscreen && Screen.hasControlDown() &&
            children().contains(main) && main.isMouseOver(mx, my) && accepts(main, mx, my)) {
            if (amount != 0.0) setReadingZoom(Config.knowledgeReadingZoom() + if (amount > 0) 10 else -10, my - main.y)
            return true
        }
        return super.mouseScrolled(mx, my, amount)
    }

    private fun closingPanelAt(x: Double, y: Double) =
        index.panelClosingAt(x, y) || contents.panelClosingAt(x, y)

    override fun isPauseScreen() = false
    override fun onClose() {
        if (nexus.state == NexusSequence.State.SUSPENDING || nexus.state == NexusSequence.State.CLOSED) return
        val drag = dividerDrag
        dividerDrag = null
        if (drag != null && drag.applied != drag.originalWidth) buildWidgets()
        (focused as? ArchivePane)?.cancelDrag()
        projection.cancelDrag()
        isDragging = false
        rememberWorkspace()
        nexus.suspend(D.now(), source != null)
        if (nexus.state == NexusSequence.State.CLOSED) finishClose()
    }

    private fun finishClose() {
        if (client.screen === this) ForgeHooksClient.popGuiLayer(client)
    }

    private fun rememberWorkspace() {
        rememberReading()
        rememberComparison()
        if (guide.document?.publiclyReadable == true) NexusVisits.remember(account, readingEntry)
    }

    private fun rememberReading() {
        if (page == Page.KNOWLEDGE && children().contains(main)) KnowledgeAccess.remember(readingEntry, layout, main.readingPosition())
    }
    override fun removed() {
        rememberWorkspace()
        if (nexus.state != NexusSequence.State.CLOSED) NexusSound.stop()
        nexus.close()
        leaveFullScreen()
        guide.close()
        comparisonGuide?.close()
        background.close()
        projection.close()
    }

    companion object {
        private const val MIN_SPLIT_READER = 265
        private val graphTypes = setOf(ResourceReference.Type.GRAPH_NODE, ResourceReference.Type.FLOW_NODE)
        val STAR_LIFTER = GuideId("gt_shanhai", "star_lifter")

        @JvmStatic
        fun open(sync: StarLifterTerminalSync, controller: Product, history: StellarOperatingHistory, research: Runnable) =
            open(sync, controller, history, null, research)

        @JvmStatic
        fun open(sync: StarLifterTerminalSync, controller: Product, history: StellarOperatingHistory,
                 anchor: String?, research: Runnable) {
            val client = Minecraft.getInstance()
            if (client.screen != null && client.player != null) {
                val archive = client.screen as? StellarEngineeringArchive
                if (archive != null && archive.sync === sync && archive.nexus.reopen(D.now(), archive.source != null)) {
                    if (anchor != null) archive.openGuideDocument(STAR_LIFTER, anchor)
                    return
                }
                ForgeHooksClient.pushGuiLayer(client, StellarEngineeringArchive(sync, controller, history, STAR_LIFTER,
                    anchor, research::run))
            }
        }

        @JvmStatic @JvmOverloads fun openPublic(id: GuideId, anchor: String?, replaceRoot: Boolean = false): Boolean {
            return openArchive(id, anchor, replaceRoot)
        }

        @JvmStatic fun openWorkspace() {
            val client = Minecraft.getInstance()
            val destination = NexusVisits.lastDestination(NexusVisits.account()) ?: GuideDestination(STAR_LIFTER)
            if (!openArchive(destination.document, destination.anchor, workspace = true)) {
                client.player?.displayClientMessage(KnowledgeAccess.text("nexus.unavailable"), false)
            }
        }

        internal fun openDirect(destination: GuideDestination, replaceRoot: Boolean, source: NexusSource?): Boolean =
            openArchive(destination.document, destination.anchor, replaceRoot, direct = true, source = source)

        private fun openArchive(id: GuideId, anchor: String?, replaceRoot: Boolean = false, direct: Boolean = false,
                                source: NexusSource? = null, workspace: Boolean = false): Boolean {
            val client = Minecraft.getInstance()
            val controller = EngineeringCatalog.product(net.minecraft.resources.ResourceLocation(STAR_LIFTER.toString()))
                ?: return false
            val library = GuideResources.library
            val destination = GuideDestination(id, anchor)
            if (!workspace && !library.canOpen(destination)) return false
            val present = client.screen as? StellarEngineeringArchive
            if (present != null) {
                present.nexus.reopen(D.now(), present.source != null)
                if (!workspace && (present.readingEntry != destination || present.page != Page.KNOWLEDGE))
                    present.openGuideDocument(id, anchor.orEmpty())
                if (anchor != null && anchor in library.documents[id]?.componentAnchors.orEmpty()) present.pendingAdvanced = anchor
                return true
            }
            val archive = StellarEngineeringArchive(null, controller, StellarOperatingHistory(), id, anchor, null, direct, source)
            archive.resumeDraft = workspace
            if (!KnowledgeScreens.open(client, archive, replaceRoot)) return false
            if (library.canOpen(destination)) KnowledgeAccess.recordVisit(destination)
            if (anchor != null && anchor in library.documents[id]?.componentAnchors.orEmpty()) {
                archive.pendingAdvanced = anchor
            }
            return true
        }
    }
}
