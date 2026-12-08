package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.personnel.InterstellarReposeScreen

import com.dishanhai.gt_shanhai.client.personnel.PersonnelTraining

import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.culture.CultureClient
import com.dishanhai.gt_shanhai.client.culture.CultureScreen
import com.dishanhai.gt_shanhai.client.guide.GuideResources
import com.dishanhai.gt_shanhai.client.guide.KnowledgeAccess
import com.dishanhai.gt_shanhai.client.guide.KnowledgeScreens
import com.dishanhai.gt_shanhai.client.guide.KnowledgeTypography
import com.dishanhai.gt_shanhai.client.guide.NexusPersonalWorkspace
import com.dishanhai.gt_shanhai.client.guide.NexusPersonalWorkspaceScreen
import com.dishanhai.gt_shanhai.client.guide.UniverseAmbience
import com.dishanhai.gt_shanhai.client.guide.KnowledgeGraphScreen
import com.dishanhai.gt_shanhai.client.guide.KnowledgeConnectionsScreen
import com.dishanhai.gt_shanhai.client.guide.GuideSvgScreen
import com.dishanhai.gt_shanhai.client.renderer.preview.AstralScene
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterTerminalPreview
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarBackgroundRenderer
import com.dishanhai.gt_shanhai.common.machine.starlifter.NexusArchiveTheme.Material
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
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation
import com.dishanhai.sh_better_ui.client.gui.scaled.UiTextField
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds
import com.dishanhai.sh_better_ui.client.gui.layout.AlignmentGeometry.Rect
import com.dishanhai.sh_better_ui.kernel.api.layout.WorkspaceColumns
import com.dishanhai.sh_better_ui.theme.token.ColorValue
import com.dishanhai.uge.GuideId
import com.dishanhai.uge.GuideDestination
import com.dishanhai.uge.GraphDocument
import com.dishanhai.uge.GuideLibrary
import com.dishanhai.uge.GuideNoteType
import com.dishanhai.uge.GuideResolutionException
import com.dishanhai.uge.NexusRoute
import com.dishanhai.uge.NexusRouter
import com.dishanhai.gt_shanhai.client.guide.ArchivePerformance
import com.dishanhai.uge.ResourceReference
import com.dishanhai.uge.SemanticObjectRef
import com.dishanhai.uge.searchExcerpt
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
import net.minecraft.resources.ResourceLocation
import net.minecraft.stats.Stats
import net.minecraft.nbt.CompoundTag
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
    private val sync: StarLifterTerminalSync?, internal val controller: Product?, internal val history: StellarOperatingHistory,
    initialDocument: GuideId, private var initialAnchor: String?, private val openResearch: (() -> Unit)?,
    private val direct: Boolean = false, private var source: NexusSource? = null, private val openOrientation: (() -> Unit)? = null
) : Screen(Component.translatable("gt_shanhai.ukn.title")) {
    enum class Page(val key: String, val ink: Int, val icon: String) {
        KNOWLEDGE("knowledge", NexusArchiveTheme.TECHNICAL, "document"),
        GROUP("group", NexusArchiveTheme.ORGANIZATION, "mindmap"),
        PRODUCTS("products", NexusArchiveTheme.PRODUCT, "structure"),
        RECORDS("records", NexusArchiveTheme.HISTORY, "history"),
        CIVILIZATION("civilization", NexusArchiveTheme.CIVILIZATION, "workspace"),
        HOME("home", NexusArchiveTheme.HOME, "space"),
        PERSONAL("personal", NexusArchiveTheme.PERSONAL, "favorites");

        fun label(): Component = when (this) {
            CIVILIZATION -> Component.translatable(CivilizationArchives.TEXT + "tab")
            KNOWLEDGE -> KnowledgeAccess.text("document")
            HOME, PERSONAL -> KnowledgeAccess.text("workspace.$key")
            else -> D.text("archive.$key")
        }
    }

    data class Telemetry(val ready: Boolean = false, val formed: Boolean = false, val batches: Long = 0,
                         val stage: Int = -1, val operating: Int = -1, val link: String = "",
                         val legacy: Boolean = false, val omega: Boolean = false) {
        fun grants() = StellarEngineering.certifications(formed, batches, stage, operating, link, omega)
        fun admits(entry: CivilizationArchives.Entry) =
            entry.gate.isOpen(formed, batches > 0, link == "working", legacy)
    }

    private val client = Minecraft.getInstance()
    internal val archiveFont get() = KnowledgeTypography.font
    internal var page = Page.KNOWLEDGE
        private set
    internal val guide = ArchiveGuidePage(this, initialDocument)
    private var readingEntry = GuideDestination(initialDocument, initialAnchor)
    private var comparisonEntry: GuideDestination? = null
    private var comparisonGuide: ArchiveGuidePage? = null
    private var comparisonOnly = false
    private var restoreWindow = false
    private var quickImmersive = false
    private data class PagePosition(
        val reading: ArchivePane.ReadingPosition, val index: Double, val contents: Double,
        val compactIndex: Boolean, val compactContents: Boolean, val sidebar: Boolean,
        val comparisonOnly: Boolean, val productDetails: Boolean, val followRecords: Boolean,
        val focus: GuiEventListener?, val action: Any?,
    )
    private val router = NexusRouter<PagePosition>()
    private var historyDirection: Int? = null
    private val restoringRoute get() = historyDirection != null
    private val graphViews = mutableMapOf<GuideDestination, KnowledgeGraphScreen.State>()
    private val captureViews = mutableMapOf<GuideDestination, CaptureDemonstrationScreen.State>()
    private val vectorViews = mutableMapOf<GuideId, GuideSvgScreen.State>()
    private val subjectByDocument = mutableMapOf<GuideId, String>()
    private var selectedSubject: SemanticObjectRef? = null
    internal var telemetry = Telemetry()
        private set
    internal var products = listOfNotNull(controller)
        private set
    internal var product = controller
        private set
    internal var brand: Brand = BrandRegistry.GROUP
        private set
    internal var chapter: CivilizationArchives.Chapter? = null
        private set
    private var chapterAnchor: String? = null
    private var recordRoute: Long? = null
    internal var chapters = CivilizationArchives.chapters
        private set
    internal val queries = Array(Page.entries.size) { "" }
    internal val openedEvents = mutableSetOf<Long>()
    internal var follow = true
    internal val hasRecordSource get() = sync != null
    private var unreadRecords = 0
    private var unreadButton: ArchiveButton? = null
    internal var events = history.newestFirst()
        private set
    private var recognitionArchive = sync?.group(EngineeringRecognition.SYNC_GROUP)
    internal fun engineeringMilestones() = recognitionArchive?.let(EngineeringRecognition::milestones).orEmpty()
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
    private var searchOrigin: NexusRouter.Visit<PagePosition>? = null
    private var searchDocument: GuideId? = null
    private enum class Side { NAVIGATION, INSPECTOR, COMPARISON }
    private data class DividerDrag(val side: Side, val origin: Double, val originalWidth: Int,
                                   val minimum: Int, val limit: Int, var width: Int)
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
    private var coverSection = false
    private var catalogDisplay = ArchiveProjection.DisplayMode()
    private var search: UiTextField? = null
    private var commandInput: UiTextField? = null
    private var commandClose: ArchiveButton? = null
    private var commandBounds: Rect? = null
    private var nav = emptyList<ArchiveButton>()
    private val nexus = NexusSequence { cue ->
        if (cue != NexusCue.ARCHIVE_TRANSITION || Config.knowledgeSound()) NexusSound.play(cue)
    }
    private val account = NexusVisits.account()
    private val personalWorkspace = NexusPersonalWorkspace.current()
    private val firstCoreArchive = initialDocument == STAR_LIFTER &&
        personalWorkspace.recent().none { it.document == initialDocument }
    private var personalRevision = -1L
    internal val returningVisitor get() = NexusVisits.lastDestination(account, personalWorkspace) != null
    private var declarationVisited = false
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
    private var indicatorOnRail = false
    private val subtitleBlend = Spring(Spring.HOVER)
    private val themeBlend = InterruptibleAnimation(Spring.INDICATOR, 1f)
    private var themeFrom = ColorValue.argb(Page.KNOWLEDGE.ink)
    private var themeTo = themeFrom
    private var themeColor = themeFrom.argb()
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
    private val commandResults = ArchivePane(archiveFont, KnowledgeAccess.text("search"), ::accent, flat = true)
    internal val guideIndex get() = if (commandSearch) commandResults else index
    internal val contents = ArchivePane(archiveFont, Component.translatable("gt_shanhai.ukn.navigation.contents"), ::accent, flat = true)
    private val landing = NexusLanding(archiveFont, main)
    private val projection = ArchiveProjection(archiveFont, controller, { visibleQuality }, ::reducedMotion, ::accent).also {
        it.onGuidePart = ::pickModelPart
    }
    private var cachedStatus: Component = D.text("probe.pending")
    private var guideBuild = GuideResources.latestBuild
    private var tooltip: Component? = null
    private var tooltipSince = 0L
    private var contextSelectionRevision = 0

    override fun init() {
        font = archiveFont
        dividerDrag = null
        val firstInit = nexus.state == NexusSequence.State.CLOSED
        telemetry = readTelemetry()
        projection.updateVisual(sync?.takeIf { it.ready() }?.group("status")?.let(StarLifterVisualState::load))
        if (guide.document?.id == STAR_LIFTER) ArchiveEngineeringSvg.request()
        batchTo = telemetry.batches
        refreshMetadata()
        discover()
        refreshChapters()
        refreshLanguage()
        if (firstInit && page == Page.KNOWLEDGE && layout == KnowledgeLayout.FULLSCREEN) enterFullScreen()
        buildWidgets()
        if (firstInit) {
            presentedVersion = NexusArtwork.version
            updateIndicator(D.now(), snap = true)
            sampleTheme(D.now(), true)
        }
        if (firstInit && page == Page.KNOWLEDGE && children().contains(main)) {
            val saved = if (initialAnchor == null || resumeDraft)
                KnowledgeAccess.readingPosition(readingEntry, layout, workspaceProfile = personalWorkspace) else null
            if (saved != null) main.restoreReading(saved) else initialAnchor?.let {
                main.jumpTo(HumanisticDeclarationOpening.readingAnchor(readingEntry.document, it), 0, immediate = true)
            }
        }
        if (firstInit) {
            val mode = NexusVisits.choose(account, direct || readingEntry.document == HumanisticDeclarationOpening.DOCUMENT,
                D.motionOff() || !ArchiveEffect.STARTUP.enabled(), reducedMotion())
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

    internal data class GuideReadings(val reserve: BigInteger?, val batches: Long?, val parallel: Long?,
                                      val research: String?, val state: String?) {
        val running get() = state?.let { it == "working" || it == "startup" || it == "high_load" }
        fun vectorBindings(): Map<String, Any> = running?.let { mapOf("stellar.running" to it) }.orEmpty()
    }

    internal fun guideReadings(): GuideReadings {
        val source = sync?.takeIf { it.ready() } ?: return GuideReadings(null, null, null, null, null)
        val reserve = source.group("reserve")
        val evolution = source.group("evolution")
        val status = source.group("status")
        return GuideReadings(guideReserve(evolution, reserve),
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
            sync == null -> Component.translatable("gt_shanhai.ukn.public_ready")
            else -> D.text("probe.pending")
        }
    }

    private fun discover() {
        val player = client.player
        val publicProjects = if (sync == null) EngineeringCatalog.archives().mapNotNullTo(hashSetOf()) { archive ->
            val id = GuideId.parse(archive.document)
            archive.project.takeIf { GuideResources.library.documents[id]?.publiclyReadable == true }
        } else emptySet()
        products = EngineeringCatalog.products().filter { entry ->
            entry == controller || entry.project in publicProjects || telemetry.formed && entry.project == controller?.project ||
                ForgeRegistries.ITEMS.getValue(entry.itemKey)?.let { item ->
                    player != null && (player.inventory.contains(item.defaultInstance) ||
                        player.stats.getValue(Stats.ITEM_CRAFTED.get(item)) > 0 || player.stats.getValue(Stats.ITEM_USED.get(item)) > 0)
                } == true
        }
        if (product !in products) {
            product = controller ?: products.firstOrNull()
            product?.let(projection::select)
        }
    }

    private fun refreshChapters() {
        val previous = chapter?.resource
        chapters = CivilizationArchives.chapters
        chapter = chapters.firstOrNull { it.resource == previous } ?: chapters.firstOrNull()
        if (chapter?.entries?.any { it.key == chapterAnchor } != true) chapterAnchor = null
    }

    override fun tick() {
        if (nexus.state == NexusSequence.State.SUSPENDING || nexus.state == NexusSequence.State.CLOSED) {
            if (nexus.state == NexusSequence.State.SUSPENDING) nexus.sample(D.now(), source != null)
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
        val nextRecognition = sync?.group(EngineeringRecognition.SYNC_GROUP)
        val recognitionChanged = nextRecognition != recognitionArchive
        if (recognitionChanged) recognitionArchive = nextRecognition
        if (eventChange) {
            val prior = events.firstOrNull()?.sequence
            events = history.newestFirst()
            if (!follow) {
                unreadRecords += events.count { prior == null || it.sequence > prior }
                updateUnreadRecords()
            }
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
            nav.getOrNull(Page.CIVILIZATION.ordinal)?.active = chapters.isNotEmpty()
        }
        if (languageChanged) refreshLanguage()
        val documentChanged = guide.poll(page == Page.KNOWLEDGE || commandSearch)
        if (documentChanged || reloaded) discover()
        val published = GuideResources.latestBuild
        val buildChanged = guideBuild !== published
        if (buildChanged) {
            guideBuild = published
            discover()
            if (!documentChanged) refreshGuideBody()
        }
        comparisonGuide?.poll(children().contains(comparison))
        if (page == Page.KNOWLEDGE && !engineeringWorkspace && children().contains(contents) &&
            !main.draggingSelection && contextSelectionRevision != main.selectionRevision) refreshGuideContents()
        if (changed || documentChanged || buildChanged) refreshMetadata()
        val personalChanged = personalRevision != personalWorkspace.revision()
        if (personalChanged) personalRevision = personalWorkspace.revision()
        if (languageChanged || reloaded || formationChanged || page == Page.CIVILIZATION && accessChanged ||
            buildChanged && page == Page.PRODUCTS ||
            (personalChanged || buildChanged) && page in setOf(Page.HOME, Page.PERSONAL) ||
            page == Page.RECORDS && (changed || eventChange || recognitionChanged)) {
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
            } else if (!declarationVisited && page == Page.KNOWLEDGE &&
                guide.document?.takeIf { it.id == HumanisticDeclarationOpening.DOCUMENT }?.publiclyReadable == true) {
                declarationVisited = true
                val first = Config.recordDeclarationFirstVisit(account.toString())
                if (first && Config.declarationAutoplay() && !reducedMotion() && !D.motionOff() &&
                    ArchiveEffect.STARTUP.enabled() && Config.nexusOpening() != Config.NexusOpening.OFF) {
                    replayDeclarationOpening()
                }
            }
        }
    }

    internal fun replayDeclarationOpening() {
        val document = guide.document?.takeIf { it.id == HumanisticDeclarationOpening.DOCUMENT && it.publiclyReadable }
            ?: return
        if (client.screen !== this || page != Page.KNOWLEDGE) return
        val name = Component.literal(document.title)
        val official = document.metadata["official_title"]?.toString()?.let(Component::literal) ?: name
        val still = reducedMotion() || D.motionOff() || !ArchiveEffect.STARTUP.enabled() ||
            Config.nexusOpening() == Config.NexusOpening.OFF
        KnowledgeScreens.open(client, HumanisticDeclarationOpening(name, official, still))
    }

    private fun savePosition() {
        rememberReading()
        contentOffsets[page.ordinal] = main.offset
        indexOffsets[page.ordinal] = index.offset
        if (page == Page.CIVILIZATION) chapter?.let { chapterOffsets[it.resource] = main.offset }
    }

    private fun openPage(target: Page) = navigate {
        val openingArchive = target == Page.KNOWLEDGE && page != target
        if (target == Page.KNOWLEDGE && !GuideResources.library.canOpen(readingEntry)) {
            val readable = GuideResources.library.documents.values.firstOrNull { it.publiclyReadable }
            if (readable != null && guide.select(readable.id)) readingEntry = GuideDestination(readable.id)
        }
        switch(target)
        if (openingArchive && GuideResources.library.canOpen(readingEntry))
            KnowledgeAccess.recordVisit(readingEntry, workspaceProfile = personalWorkspace)
    }

    private inline fun navigate(open: () -> Unit) {
        val origin = if (restoringRoute) null else searchOrigin ?: visit()
        if (commandSearch) finishSearch()
        open()
        if (origin != null) router.opened(origin, route())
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
        compactIndex = false
        compactContents = false
        if (target == Page.PRODUCTS) {
            discover()
            product?.let(projection::select)
            projection.restoreDisplay(catalogDisplay)
        }
        if (old == Page.PRODUCTS) {
            catalogDisplay = projection.displayMode()
            projection.suspendMotion()
        }
        refreshMetadata()
        buildWidgets(false)
        main.jump(if (target == Page.RECORDS && follow) 0.0 else contentOffsets[target.ordinal])
        index.jump(indexOffsets[target.ordinal])
        if (main in children()) main.transition(D.now(), historyDirection ?:
            orderedPages.indexOf(target).compareTo(orderedPages.indexOf(old)))
        setFocused(nav[target.ordinal])
    }

    internal fun selectBrand(next: Brand) = navigate {
        if (page == Page.GROUP && brand == next) return@navigate
        val sameWorkspace = page == Page.GROUP
        brand = next
        if (!sameWorkspace) switch(Page.GROUP)
        refreshMetadata()
        if (sameWorkspace) {
            refresh(keepAnchor = false)
            if (!restoringRoute && main in children()) main.transition(D.now(), 1)
        }
    }

    internal fun openProduct(next: Product) = navigate {
        val changed = next != product
        val toolbarChanged = changed && (product == controller || next == controller)
        val sameWorkspace = page == Page.PRODUCTS
        if (!sameWorkspace) {
            if (!restoringRoute) queries[Page.PRODUCTS.ordinal] = ""
            switch(Page.PRODUCTS)
        }
        product = next
        val key = next.itemKey.toString()
        val history = Config.productHistory()
        if (!restoringRoute && history.firstOrNull() != key) {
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
            if (sameWorkspace && !restoringRoute && main in children()) main.transition(D.now(), 1)
        }
    }

    internal fun openChapter(next: CivilizationArchives.Chapter, anchor: String? = null, fromIndex: Boolean = false) = navigate {
        val sameWorkspace = page == Page.CIVILIZATION
        if (!sameWorkspace) switch(Page.CIVILIZATION)
        val old = chapter
        val changed = old != next
        if (changed && old != null) chapterOffsets[old.resource] = main.offset
        chapter = next
        chapterAnchor = anchor
        if (compactIndex && fromIndex) { compactIndex = false; buildWidgets() } else refresh()
        if (changed) main.jump(chapterOffsets[next.resource] ?: 0.0)
        if (anchor != null) main.jumpTo(anchor, immediate = changed || !sameWorkspace || restoringRoute)
        if (changed && sameWorkspace && !restoringRoute && main in children()) main.transition(D.now(), 1)
        if (fromIndex) setFocused(main)
    }

    internal fun openCivilization(key: String) {
        val next = chapters.firstOrNull { candidate -> candidate.entries.any { it.key == key } } ?: return
        openChapter(next, key, true)
    }

    internal fun hasEntry(key: String) = chapters.any { candidate -> candidate.entries.any { it.key == key } }
    internal fun openGuideDocument(id: GuideId, anchor: String = "", resume: Boolean = false) {
        val destination = GuideDestination(id, anchor.ifEmpty { null })
        if (!GuideResources.library.canOpen(destination)) return
        navigate { showGuideDocument(destination, resume) }
    }

    private fun showGuideDocument(destination: GuideDestination, resume: Boolean = false) {
        val id = destination.document
        val anchor = destination.anchor.orEmpty()
        pendingAdvanced = null
        val documentChanged = guide.document?.id != id
        val workspaceChanged = page != Page.KNOWLEDGE
        rememberReading()
        if (!guide.select(id)) return
        readingEntry = destination
        if (!restoringRoute) {
            KnowledgeAccess.recordVisit(readingEntry, workspaceProfile = personalWorkspace)
            NexusVisits.remember(account, readingEntry, workspaceProfile = personalWorkspace)
        }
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
        val saved = if (anchor.isEmpty() || resume)
            KnowledgeAccess.readingPosition(readingEntry, layout, workspaceProfile = personalWorkspace) else null
        if (saved != null) main.restoreReading(saved)
        else if (anchor.isEmpty()) main.jump(0.0)
        else main.jumpTo(HumanisticDeclarationOpening.readingAnchor(id, anchor), 0,
            immediate = documentChanged || workspaceChanged || restoringRoute)
        if (documentChanged && children().contains(index)) index.reveal(id)
        if (documentChanged) {
            if (nexus.state != NexusSequence.State.ACTIVATING && Config.knowledgeSound())
                NexusSound.play(NexusCue.ARCHIVE_TRANSITION)
            if (!workspaceChanged && main in children()) main.transition(D.now(), historyDirection ?: 1)
        }
        setFocused(main)
    }

    private fun finishSearch() {
        val origin = searchOrigin
        commandResults.cancelDrag()
        guide.rememberQuery()
        guide.search("")
        searchDocument = null
        commandSearch = false
        searchOrigin = null
        commandInput?.let(::removeWidget)
        commandInput = null
        commandClose?.let(::removeWidget)
        commandClose = null
        removeWidget(commandResults)
        commandBounds = null
        isDragging = false
        if (page == Page.KNOWLEDGE) search?.value = ""
        refreshGuideIndex()
        origin?.state?.let(::restoreFocus)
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

    private fun route(): NexusRoute = when (page) {
        Page.HOME -> NexusRoute.Home
        Page.KNOWLEDGE -> NexusRoute.Archive(readingEntry)
        Page.GROUP -> NexusRoute.Organization(brand.id)
        Page.PRODUCTS -> NexusRoute.Product(product?.itemKey?.toString()?.let(GuideId::parse))
        Page.RECORDS -> NexusRoute.Records(recordRoute)
        Page.CIVILIZATION -> NexusRoute.Civilization(chapter?.resource?.toString()?.let(GuideId::parse), chapterAnchor)
        Page.PERSONAL -> NexusRoute.Personal
    }

    private fun visit() = NexusRouter.Visit(route(), PagePosition(main.readingPosition(), index.offset, contents.offset,
        compactIndex, compactContents, sidebarOpen, comparisonOnly, productDetails, follow,
        focused, (focused as? ArchivePane)?.focusedActionId()))

    private fun canRestore(route: NexusRoute): Boolean = when (route) {
        is NexusRoute.Archive -> GuideResources.library.canOpen(route.destination)
        is NexusRoute.Product -> route.item == null || products.any { it.itemKey.toString() == route.item.toString() }
        is NexusRoute.Records -> route.sequence == null || hasRecordSource && events.any { it.sequence == route.sequence }
        is NexusRoute.Civilization -> route.document == null || chapters.any { chapter ->
            chapter.resource.toString() == route.document.toString() &&
                (route.entry == null || chapter.entries.any { it.key == route.entry })
        }
        else -> true
    }

    private fun restoreFocus(saved: PagePosition) {
        val former = saved.focus
        val target = when {
            former == null -> null
            former in children() -> former
            former is UiTextField -> search ?: nav.getOrNull(page.ordinal)?.takeIf { it.visible }
            former is ArchiveButton -> children().filterIsInstance<ArchiveButton>()
                .firstOrNull { it.visible && it.active && it.message == former.message && it.icon == former.icon }
            else -> main.takeIf { it in children() }
        }
        setFocused(target)
        if (target is ArchivePane) target.restoreActionFocus(saved.action)
    }

    private fun restoreVisit(visit: NexusRouter.Visit<PagePosition>, direction: Int) {
        historyDirection = direction
        try {
            val oldPage = page
            when (val target = visit.route) {
                NexusRoute.Home -> switch(Page.HOME)
                is NexusRoute.Archive -> showGuideDocument(target.destination)
                is NexusRoute.Organization ->
                    BrandRegistry.all().firstOrNull { it.id == target.id }?.let(::selectBrand)
                is NexusRoute.Product ->
                    products.firstOrNull { it.itemKey.toString() == target.item?.toString() }?.let(::openProduct)
                        ?: switch(Page.PRODUCTS)
                is NexusRoute.Records -> showRecord(target.sequence)
                is NexusRoute.Civilization ->
                    chapters.firstOrNull { it.resource.toString() == target.document?.toString() }
                        ?.let { openChapter(it, target.entry) }
                        ?: switch(Page.CIVILIZATION)
                NexusRoute.Personal -> switch(Page.PERSONAL)
            }
            val saved = visit.state
            val restoreComparison = page == Page.KNOWLEDGE && comparisonOnly != saved.comparisonOnly
            val restoreProduct = page == Page.PRODUCTS && productDetails != saved.productDetails
            if (page == Page.RECORDS) follow = saved.followRecords
            if (restoreComparison || restoreProduct || compactIndex != saved.compactIndex ||
                compactContents != saved.compactContents || sidebarOpen != saved.sidebar) {
                compactIndex = saved.compactIndex
                compactContents = saved.compactContents
                sidebarOpen = saved.sidebar
                if (restoreComparison) comparisonOnly = saved.comparisonOnly
                if (restoreProduct) productDetails = saved.productDetails
                buildWidgets(false)
            }
            if (main in children()) main.restoreReading(saved.reading)
            if (index in children()) index.jump(saved.index)
            if (contents in children()) contents.jump(saved.contents)
            if (oldPage == page && page != Page.KNOWLEDGE && main in children()) main.transition(D.now(), direction)
            restoreFocus(saved)
        } finally {
            historyDirection = null
        }
    }

    private fun traverseReads(back: Boolean): Boolean {
        if (commandSearch) return false
        val destination = router.traverse(back, visit(), ::canRestore) ?: return false
        restoreVisit(destination, if (back) -1 else 1)
        return true
    }

    internal fun guideAnchor(): String? = readingEntry.anchor

    private fun guixuArchive() = page == Page.KNOWLEDGE && UniverseAmbience.guixuResource(readingEntry.document)

    private val guixuPane: (GuiGraphics, Int, Int, Int, Int) -> Unit = { g, x, y, w, h ->
        com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMaterials.draw(g,
            com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMaterials.Type.ARCHIVE, x, y, w, h)
    }

    internal fun ambienceScene(): UniverseAmbience.Scene = when (page) {
        Page.GROUP, Page.CIVILIZATION -> UniverseAmbience.Scene.CIVILIZATION
        Page.KNOWLEDGE -> if (UniverseAmbience.guixuResource(readingEntry.document))
            UniverseAmbience.Scene.GUIXU else UniverseAmbience.Scene.ARCHIVE
        else -> UniverseAmbience.Scene.ARCHIVE
    }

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
            KnowledgeAccess.remember(it, KnowledgeLayout.SPLIT, comparison.readingPosition(), comparison = true,
                workspaceProfile = personalWorkspace)
        }
    }

    private fun restoreComparison() {
        val entry = comparisonEntry ?: return
        val saved = KnowledgeAccess.readingPosition(entry, KnowledgeLayout.SPLIT, comparison = true,
            workspaceProfile = personalWorkspace)
        if (saved != null) comparison.restoreReading(saved)
        else if (entry.anchor == null ||
            !comparison.jumpTo(HumanisticDeclarationOpening.readingAnchor(entry.document, entry.anchor), 0)) comparison.jump(0.0)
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
        projection.select(controller ?: return)
        projection.restoreDisplay(ArchiveProjection.DisplayMode(coverVector, coverSection))
        coverFullscreen = true
        if (!returningToCover) coverBounds?.let { projection.place(it.x(), it.y(), it.width(), it.height()) }
        returningToCover = false
        toggleProjectionFullscreen()
    }

    internal fun drawCoverProjection(g: GuiGraphics, left: Int, top: Int, width: Int, height: Int) {
        if (controller == null || returningToCover || height < 5 || width < 5) return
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

    internal fun openVector(id: GuideId, part: String? = null, origin: GuideSvgScreen.Origin? = null) {
        val state = vectorView(id)
        if (part != null) state.selected = part
        val type = ResourceReference.Type.SVG
        val library = GuideResources.library
        val labels = library.annotationTargets(type, id).mapNotNull { (ref, marks) ->
            ref.part?.let { it to marks.first().summary }
        }.toMap()
        ForgeHooksClient.pushGuiLayer(client, GuideSvgScreen(state, labels, { guideReadings().vectorBindings() }, origin,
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
            if (prior != null) it.restore(prior)
            graphViews[destination] = it
        }
        val graphId = GuideId(document.namespace, "${document.path}/${graph.id}")
        val preferred = selectedSubject?.takeIf { it.id == graphId && it.type in graphTypes }?.part
        val matched = preferred?.let { id -> graph.nodes.indexOfFirst { it.id == id } } ?: -1
        if (matched >= 0) {
            state.selected = matched
            state.focusRequested = true
        }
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
            },
            { expression -> followGraphReference(document, expression) }))
    }

    private fun followGraphReference(document: GuideId, expression: String): Boolean {
        val library = GuideResources.library
        val origin = library.documents[document]?.origin?.resource ?: return false
        val reference = runCatching {
            com.dishanhai.uge.GuideResourceResolver.parse(expression, com.dishanhai.uge.ResolveContext(document, origin))
        }.getOrNull()
        val target = reference?.id
        if (target != null && reference.type in graphTypes) {
            val (owner, graph) = findGraph(target) ?: return false
            val selected = reference.fragment
            if (selected != null && graph.nodes.none { it.id == selected }) return false
            selectedSubject = SemanticObjectRef(reference.type, target, selected)
            openGraph(owner, graph)
            return true
        }
        val action = try {
            val typedAction = if (target != null && reference.type != ResourceReference.Type.RESOURCE)
                subjectAction(SemanticObjectRef(reference.type, target, reference.fragment)) else null
            typedAction ?: library.resolveLink(expression, document).destinations.firstOrNull()?.let { destination ->
                { openGuideDocument(destination.document, destination.anchor.orEmpty()) }
            }
        } catch (_: GuideResolutionException) {
            null
        } ?: return false
        ForgeHooksClient.popGuiLayer(client)
        action()
        return true
    }

    internal fun showConnections(marks: List<GuideLibrary.Annotation>, extra: (() -> Unit)? = null,
                                 notes: List<Pair<Component, () -> Unit>> = emptyList()) {
        val library = GuideResources.library
        val noteEntries = if (notes.isEmpty()) emptyList() else listOf(KnowledgeConnectionsScreen.Entry(
            Component.translatable("gt_shanhai.ukn.notes.title").string, notes))
        val entries = noteEntries + marks.distinct().map { mark ->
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
            ResourceReference.Type.MODEL -> if (target.id.toString() == controller?.itemKey?.toString()) {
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
        val target = SemanticObjectRef(ResourceReference.Type.MODEL, GuideId.parse((controller ?: return false).itemKey.toString()),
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
        searchDocument = null
        revealGuideIndex()
    }

    private fun revealDocumentSearch() {
        searchDocument = guide.document?.takeIf { it.publiclyReadable }?.id ?: return
        revealGuideIndex()
    }

    internal fun setGuideQuery(value: String) {
        (commandInput ?: search)?.let { input ->
            input.value = value
            guide.search(value, searchDocument)
            refreshGuideIndex()
            guideIndex.jump(0.0)
            setFocused(input)
        }
    }

    private fun revealGuideIndex() {
        if (!commandSearch) {
            dividerDrag = null
            (focused as? ArchivePane)?.cancelDrag()
            projection.cancelDrag()
            isDragging = false
            searchOrigin = visit()
        } else {
            commandResults.cancelDrag()
            commandInput?.let(::removeWidget)
            commandClose?.let(::removeWidget)
        }
        commandSearch = true
        guide.search(guide.query, searchDocument)
        buildCommandSearch(resetScroll = true)
    }

    private fun buildCommandSearch(resetScroll: Boolean) {
        val margin = shellMargin
        val commandWidth = minOf(width - 2 * margin, (584 * interfaceScale).roundToInt()).coerceAtLeast(41)
        val left = (width - commandWidth) / 2
        val bottom = height - footerHeight
        val available = bottom - bodyTop - 8
        val panelHeight = available.coerceIn(31, (304 * interfaceScale).roundToInt())
        val top = bodyTop + ((available - panelHeight) / 5).coerceIn(0, 30)
        val end = top + panelHeight
        commandBounds = rect(left, top, left + commandWidth, end)
        val hint = if (searchDocument != null) KnowledgeAccess.text("workspace.find_in_archive")
            else Component.translatable("key.gt_shanhai.ukn_search")
        val closeWidth = 20
        val input = D.field(archiveFont, left + 8, top + 6, commandWidth - 20 - closeWidth, 18, hint, 80)
        input.value = guide.query
        input.setOnChange { value ->
            guide.search(value, searchDocument)
            refreshGuideIndex()
            commandResults.jump(0.0)
        }
        commandInput = addRenderableWidget(input)
        val closeLabel = Component.translatable("gui.cancel")
        commandClose = addRenderableWidget(D.button(archiveFont, left + commandWidth - 8 - closeWidth,
            top + 6, closeWidth, 18, closeLabel, "ukn_close", ::finishSearch))
        commandResults.place(left + 4, top + 30, commandWidth - 8, end - top - 34)
        commandResults.textScale = uiTextScale
        commandResults.material = Material.FLOATING_GLASS
        if (commandResults !in children()) addRenderableWidget(commandResults)
        commandResults.replace(guide.index(), !resetScroll)
        setFocused(input)
    }

    internal data class WorkspaceHit(val key: String, val label: Component, val summary: Component,
                                     val icon: String, val open: () -> Unit)

    internal fun workspaceScope(query: String): Page? =
        Page.entries.firstOrNull { it in searchablePages && query.trim().split(' ').any { term ->
            term.equals("#${it.key}", ignoreCase = true)
        } }

    internal fun workspaceHits(query: String): List<WorkspaceHit> = buildList {
        val scope = workspaceScope(query)
        val terms = query.trim().split(Regex("\\s+")).filterNot { it.startsWith("#") || it.isBlank() }
        if (terms.isEmpty() && scope == null) return@buildList
        fun includes(route: Page) = scope == null || route == scope
        fun hit(route: Page, key: String, label: Component, summary: Component, icon: String, open: () -> Unit) {
            if (size < 24 && terms.all { label.string.contains(it, ignoreCase = true) ||
                    summary.string.contains(it, ignoreCase = true) || key.contains(it, ignoreCase = true) }) {
                add(WorkspaceHit("${route.key}:$key", label, summary, icon, open))
            }
        }
        if (includes(Page.GROUP)) for (department in BrandRegistry.all()) {
            hit(Page.GROUP, department.id, department.label(), D.code(department.en), "ukn_mindmap") {
                selectBrand(department)
            }
        }
        if (includes(Page.PRODUCTS)) for (asset in products) {
            val name = ForgeRegistries.ITEMS.getValue(asset.itemKey)?.descriptionId?.let(Component::translatable)
                ?: D.code(asset.model)
            hit(Page.PRODUCTS, asset.itemKey.toString(), name, D.code(asset.model), "ukn_structure") { openProduct(asset) }
        }
        if (includes(Page.RECORDS) && hasRecordSource && telemetry.ready) for (record in events) {
            hit(Page.RECORDS, record.sequence.toString(), record.text,
                D.ui("world_tick", displayNumber(record.worldTick)), "ukn_history") { openRecord(record.sequence) }
        }
        if (includes(Page.CIVILIZATION)) for (section in chapters) for (entry in section.entries) {
            if (!telemetry.admits(entry)) continue
            val key = section.entryKey(entry)
            val summary = searchExcerpt(Component.translatable("$key.body").string, terms)
            hit(Page.CIVILIZATION, entry.key, Component.translatable(key), D.code(summary),
                "ukn_workspace") { openChapter(section, entry.key, true) }
        }
    }

    internal fun openRecord(sequence: Long) = navigate { showRecord(sequence) }

    private fun showRecord(sequence: Long?) {
        switch(Page.RECORDS)
        recordRoute = sequence
        if (sequence == null) pages.clearRecordLocation() else {
            follow = false
            openedEvents.add(sequence)
            pages.revealRecord(sequence)
        }
        refresh()
        if (sequence != null) main.jumpTo(sequence, immediate = true)
        setFocused(main)
    }

    internal fun landingPage(personal: Boolean): List<ArchivePane.Block> {
        fun entries(destinations: List<GuideDestination>, resume: Boolean = false): List<NexusLanding.Entry> =
            destinations.mapNotNull { destination ->
            val document = GuideResources.library.documents[destination.document]?.takeIf { it.publiclyReadable }
                ?: return@mapNotNull null
            if (!GuideResources.library.canOpen(destination)) return@mapNotNull null
            NexusLanding.Entry(destination, Component.literal(document.title)) {
                openGuideDocument(destination.document, destination.anchor.orEmpty(), resume)
            }
        }
        val recent = entries(personalWorkspace.recent().take(8), resume = true)
        val favorites = entries(personalWorkspace.favorites().take(8))
        if (personal) return landing.personal(recent, favorites, personalWorkspace.loading(), ::openPersonal)
        val last = personalWorkspace.continueReading()
        val resume = entries(listOfNotNull(last), resume = true).firstOrNull()
        val relatedIds = last?.document?.let(GuideResources.library::relationsFrom)
            .orEmpty().map { it.destination }.distinct().take(4)
        val categories = searchablePages.plus(Page.KNOWLEDGE).sortedBy(Page::ordinal).map { route ->
            NexusLanding.Entry(route, route.label()) { openPage(route) }
        }
        return landing.home(resume, recent.take(4), favorites.take(3), entries(relatedIds), categories, ::revealGuideSearch,
            { openPage(Page.PERSONAL) }, { KnowledgeScreens.open(client, CultureScreen("announcements")) }, ::openRepose)
    }

    private fun openRepose() {
        val reading = main.readingPosition()
        savePosition()
        InterstellarReposeScreen.open(this) {
            main.restoreReading(reading)
            main.restoreActionFocus("open" to "repose")
            setFocused(main)
        }
    }

    private fun openPersonal(tab: NexusPersonalWorkspaceScreen.Tab) {
        val trail = router.explored(route()).mapNotNull { (it as? NexusRoute.Archive)?.destination }
        ForgeHooksClient.pushGuiLayer(client, NexusPersonalWorkspaceScreen(trail, { destination ->
            openGuideDocument(destination.document, destination.anchor.orEmpty())
        }, {
            openPage(Page.KNOWLEDGE)
            guide.openNotebook()
        }, tab, resume = { destination ->
            openGuideDocument(destination.document, destination.anchor.orEmpty(), resume = true)
        }))
    }

    internal fun guideView(view: String): (() -> Unit)? = when (view) {
        "guixu_memorial" -> ::openGuixuMemorial
        "organization" -> { { openPage(Page.GROUP) } }
        "structure" -> controller?.let { product -> {
            openProduct(product)
            productDetails = false
            buildWidgets()
        } }
        "records" -> if (sync == null) null else { { openPage(Page.RECORDS) } }
        "civilization" -> if (!hasEntry("device_harvester")) null else { { openCivilization("device_harvester") } }
        "research" -> openResearch?.let { action -> { closeThen(action) } }
        "orientation" -> openOrientation?.let { action -> { closeThen(action) } }
        else -> null
    }

    private fun openGuixuMemorial() {
        val sourceWidth = width
        val sourceHeight = height
        val sourceFocus = focused
        val positions = listOf(main, index, contents, comparison)
            .filter { children().contains(it) }.associateWith(ArchivePane::readingPosition)
        com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMemorialScreen.open {
            if (client.screen === this && (sourceWidth != width || sourceHeight != height)) {
                positions.forEach { (pane, position) -> if (children().contains(pane)) pane.restoreReading(position) }
                if (sourceFocus != null && children().contains(sourceFocus)) setFocused(sourceFocus)
            }
        }
    }
    internal fun displayNumber(value: Long): String = number.format(value)
    internal fun displayNumber(value: BigInteger): String = number.format(value)
    internal fun displayedBatches(): Long = if (reducedMotion() || batchCount.settled()) batchTo
        else batchFrom + ((batchTo - batchFrom).toDouble() * batchCount.value()).toLong()
    internal fun reducedMotion() = D.reduced()
    internal fun accent() = themeColor

    internal val interfaceScale get() = Config.knowledgeUiScale() / 100f
    private val layout get() = if (quickImmersive) KnowledgeLayout.IMMERSIVE else Config.knowledgeLayout()
    internal val expandedCover get() = layout == KnowledgeLayout.IMMERSIVE ||
        layout == KnowledgeLayout.STANDARD && firstCoreArchive && guide.document?.id == STAR_LIFTER
    internal val focusedReader get() = page == Page.KNOWLEDGE && layout in setOf(KnowledgeLayout.FOCUS, KnowledgeLayout.FULLSCREEN)
    private val engineeringWorkspace get() = controller != null && page == Page.KNOWLEDGE && layout == KnowledgeLayout.ENGINEERING &&
        guide.document?.id == STAR_LIFTER
    private val titleHeight get() = (33 * interfaceScale).roundToInt()
    private val logoSize get() = 25f * interfaceScale
    private val controlHeight get() = (20 * interfaceScale).roundToInt()
    private val tabsEnd get() = titleHeight + controlHeight + 3
    private val shellMargin get() = if (width < 300) 6 else 14
    private val railTop get() = titleHeight + 9
    private val railBottom get() = railTop + Page.entries.size * (controlHeight + 3)
    private var railWidth = 0
    private fun measureRail() = if (!immersive && width >= 960 * interfaceScale &&
        height - footerHeight >= railBottom + 105 * interfaceScale) {
        val available = width - shellMargin * 2
        ArchiveLayout.panes(available, kotlin.math.abs(paneWidth(Side.NAVIGATION, available)), 0,
            interfaceScale, ArchiveLayout.MIN_READER).navigation
    } else 0
    private val auxiliaryRow get() = page == Page.PRODUCTS || page == Page.RECORDS && hasRecordSource
    private val bodyTop get() = if (immersive) titleHeight + 3 else tabsEnd + if (auxiliaryRow) controlHeight + 6 else 4
    private val footerHeight get() = 17
    private val immersive get() = page == Page.KNOWLEDGE && layout in setOf(KnowledgeLayout.IMMERSIVE, KnowledgeLayout.FULLSCREEN) &&
        !compactIndex && !compactContents
    private val uiTextScale get() = D.NAV_SIZE * interfaceScale / archiveFont.lineHeight

    private fun compactLayout() = width < (455 * interfaceScale).roundToInt() ||
        page == Page.KNOWLEDGE && (Config.knowledgeCompact() || layout == KnowledgeLayout.COMPACT)

    private fun paneWidth(side: Side, inner: Int): Int {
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
        val choices = KnowledgeLayout.entries.filter { it != KnowledgeLayout.FULLSCREEN }
        openViewMenu(Component.translatable("gt_shanhai.ukn.navigation.workspace"), choices.map { choice ->
            Component.translatable("gt_shanhai.ukn.layout." + choice.name.lowercase(Locale.ROOT)) to { selectWorkspace(choice) }
        } + (Component.translatable("gt_shanhai.ukn.graph." + if (restoreWindow) "window" else "fullscreen") to {
            toggleWorkspaceFullscreen()
        }))
    }

    private fun toggleWorkspaceFullscreen() {
        if (restoreWindow) leaveFullScreen() else enterFullScreen()
    }

    private fun selectWorkspace(next: KnowledgeLayout) {
        if (next == KnowledgeLayout.FULLSCREEN) {
            toggleWorkspaceFullscreen()
            return
        }
        if (next == layout) return
        if (page == Page.KNOWLEDGE) {
            rememberReading()
            rememberComparison()
            workspaceIndexOffsets[layout] = index.offset
        }
        Config.setKnowledgeLayout(next)
        if (next == KnowledgeLayout.SPLIT) ensureComparison()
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

    private fun updateUnreadRecords() {
        unreadButton?.let { button ->
            button.visible = unreadRecords > 0
            button.message = D.ui("record_unread", displayNumber(unreadRecords.toLong()))
            button.tooltip = Tooltip.create(button.message)
        }
    }

    private fun resumeRecords() {
        follow = true
        recordRoute = null
        pages.clearRecordLocation()
        unreadRecords = 0
        updateUnreadRecords()
        refresh()
        main.jump(0.0)
    }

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
        unreadButton = null
        search = null
        commandInput = null
        commandClose = null
        commandBounds = null
        productDrawer = false
        main.overlay = false
        val margin = shellMargin
        val right = width - margin
        railWidth = measureRail()
        val rail = railWidth
        val bodyLeft = if (rail > 0) margin + rail + ArchiveLayout.GAP else margin
        val inner = right - bodyLeft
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
        val topSearch = knowledge && !immersive && inner >= (500 * interfaceScale).roundToInt()
        val labels = Page.entries.map(Page::label)
        val tabWidths = labels.map { (archiveFont.width(it) * uiTextScale).roundToInt() + 20 }
        val navigationTools = toolSize * 3 + 5
        val fit = ((inner - navigationTools - 3f * labels.lastIndex) / tabWidths.sum()).coerceIn(.01f, 1f)
        var tabLeft = margin
        if (nav.isEmpty()) nav = Page.entries.mapIndexed { i, route ->
            ArchiveButton(archiveFont, 0, 0, 1, 1, labels[i], { route.ink }, { page == route }) { openPage(route) }
        }
        orderedPages.forEachIndexed { row, route ->
            val i = route.ordinal
            val iconsOnly = rail == 0 && fit < .87f
            val tabWidth = if (iconsOnly) minOf(toolSize + 2,
                ((inner - navigationTools - 3 * labels.lastIndex) / labels.size).coerceAtLeast(1))
            else (tabWidths[i] * fit).toInt().coerceAtLeast(1)
            addRenderableWidget(nav[i]).also {
                if (rail > 0) it.place(margin + 4, railTop + row * (controlHeight + 3), rail - 8, controlHeight)
                else it.place(tabLeft, titleHeight + 1, tabWidth, controlHeight)
                it.message = labels[i]
                it.textScale = uiTextScale
                it.tooltip = Tooltip.create(labels[i])
                it.flat = true
                it.visible = !immersive
                it.icon = if (iconsOnly) "ukn_${route.icon}" else null
                it.leadingIcon = if (rail > 0) "ukn_${route.icon}" else null
                tabLeft += tabWidth + 3
            }
        }
        nav[Page.CIVILIZATION.ordinal].active = chapters.isNotEmpty()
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
            openPage(Page.PERSONAL)
            openPersonal(NexusPersonalWorkspaceScreen.Tab.FAVORITES)
        }
        toolbar(right - toolSize * 4, "history", Component.translatable("gt_shanhai.ukn.selector.history")) {
            val history = buildList<Pair<Component, () -> Unit>> {
                if (router.canGoBack) add(Component.translatable("gt_shanhai.ukn.navigation.back") to { traverseReads(true) })
                if (router.canGoForward) add(Component.translatable("gt_shanhai.ukn.navigation.forward") to { traverseReads(false) })
                add(Component.translatable("gt_shanhai.ukn.selector.history") to {
                    openPage(Page.PERSONAL)
                    openPersonal(NexusPersonalWorkspaceScreen.Tab.RECENT)
                })
            }
            openViewMenu(Component.translatable("gt_shanhai.ukn.selector.history"), history)
        }
        if (!topSearch) toolbar(right - toolSize * 5, "search", Component.translatable("gt_shanhai.ukn.search"), ::revealGuideSearch)
        button(margin, 3, logoSize.roundToInt(), logoSize.roundToInt(), CultureClient.text("title"),
            action = CultureClient::open).also {
            it.flat = true
            it.visibleText = Component.empty()
            it.tooltip = Tooltip.create(CultureClient.text("title"))
        }

        val hasIndex = page != Page.GROUP && page in searchablePages || knowledge
        val showPageIndex = hasIndex && (page != Page.RECORDS || hasRecordSource)
        val leftPreference = paneWidth(Side.NAVIGATION, inner)
        val rightPreference = paneWidth(Side.INSPECTOR, inner)
        val readerWidth = when {
            engineeringWorkspace -> 310
            knowledge -> ArchiveLayout.MIN_READER
            else -> (300 * interfaceScale).roundToInt()
        }
        val panes = ArchiveLayout.panes(inner, if (rail > 0 || compact || immersive || !showPageIndex) 0
            else if (knowledge) leftPreference else if (sidebarOpen) Config.knowledgeNavWidth() else 0,
            if (compact || immersive || !hasContents) 0 else rightPreference, interfaceScale, readerWidth)
        val sidebar = when {
            compactIndex -> 0
            rail == 0 -> panes.navigation
            showPageIndex && (if (knowledge) leftPreference > 0 else sidebarOpen) -> rail
            else -> 0
        }
        val rightSidebar = if (compactIndex || compactContents) 0 else panes.inspector
        val showIndex = showPageIndex && (compactIndex || sidebar > 0)
        val showContents = hasContents && (compactContents || rightSidebar > 0)
        val hasProduct = page == Page.PRODUCTS && product != null
        val separate = hasProduct && inner - (if (rail == 0) sidebar else 0) >= 486
        productDrawer = hasProduct && !separate && !compactIndex && productDetails
        val showProjection = !compactIndex &&
            (engineeringWorkspace || hasProduct)
        val bottom = (height - footerHeight).coerceAtLeast(bodyTop + 1)
        val indexWidth = if (compactIndex) inner else sidebar
        if (sidebar > 0 && knowledge) dividers[Side.NAVIGATION] = margin + sidebar + ArchiveLayout.GAP / 2
        if (rightSidebar > 0) dividers[Side.INSPECTOR] = right - rightSidebar - ArchiveLayout.GAP / 2
        fun navigationTool(slot: Int, icon: String, label: Component, selected: Boolean, action: () -> Unit) {
            button(right - slot * toolSize, titleHeight + 1,
                toolSize - 2, controlHeight, label, { selected }, action).also {
                it.flat = true
                it.icon = "ukn_$icon"
                it.tooltip = Tooltip.create(label)
            }
        }
        if (showPageIndex && !immersive) {
            val name = if (knowledge) Component.translatable("gt_shanhai.ukn.navigation.space") else D.ui("index")
            navigationTool(3, "space", name, showIndex) {
                if (rail > 0 && !compactIndex) {
                    if (knowledge) savePane(Side.NAVIGATION, -leftPreference) else sidebarOpen = !sidebarOpen
                } else if (compact || layout == KnowledgeLayout.FOCUS || compactIndex || sidebar == 0 && (!knowledge || leftPreference > 0 ||
                        ArchiveLayout.panes(inner, -leftPreference, 0, interfaceScale, readerWidth).navigation == 0)) {
                    compactIndex = !compactIndex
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
                } else savePane(Side.INSPECTOR, -rightPreference)
                buildWidgets()
                if (compactContents) setFocused(contents)
            }
        }
        val mode = Component.translatable("gt_shanhai.ukn.layout." + layout.name.lowercase(Locale.ROOT))
        val modeLabel = Component.translatable("gt_shanhai.ukn.navigation.workspace_mode", mode)
        val splitBudget = inner - (if (rail == 0 && sidebar > 0) sidebar + ArchiveLayout.GAP else 0) - rightSidebar -
            (if (rightSidebar > 0) ArchiveLayout.GAP else 0)
        val dualReader = isSplit && !compactIndex && !compactContents &&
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
        if (hasProduct && !separate) {
            val key = if (productDetails) "projection" else "detail"
            button(bodyLeft, tabsEnd + 3, toolSize, controlHeight, D.ui(key)) {
                productDetails = !productDetails
                compactIndex = false
                buildWidgets()
            }.also { it.icon = if (productDetails) "ukn_structure" else "ukn_contents" }
        }
        if (page == Page.RECORDS && hasRecordSource) {
            val followButton = button(bodyLeft, tabsEnd + 3, minOf(115, inner / 2), controlHeight, D.ui("follow"), { follow }) {
                if (follow) follow = false else resumeRecords()
            }
            followButton.tooltip = Tooltip.create(D.ui("follow_help"))
            val left = followButton.x + followButton.width + ArchiveLayout.GAP
            unreadButton = button(left, tabsEnd + 3, minOf(190, right - left).coerceAtLeast(1),
                controlHeight, Component.empty(), action = ::resumeRecords)
            updateUnreadRecords()
        }
        val indexTop = if (rail > 0) railBottom + 5 else bodyTop
        if (topSearch || showIndex && page != Page.CIVILIZATION && !knowledge) {
            val hint = if (knowledge) KnowledgeAccess.text("search") else D.ui("search")
            val searchWidth = if (topSearch) minOf(230, inner / 3) else indexWidth - 8
            val leftSearch = if (topSearch) right - toolSize * 4 - 8 - searchWidth else margin + 4
            val searchTop = if (topSearch) (titleHeight - 18) / 2 else indexTop + 4
            val input = D.field(archiveFont, leftSearch, searchTop, searchWidth, 18, hint, 80)
            input.value = if (knowledge) "" else queries[page.ordinal]
            input.setOnChange { value ->
                if (knowledge) {
                    guide.search(value)
                    if (value.isNotBlank()) revealGuideSearch()
                } else {
                    queries[page.ordinal] = value
                    if (page == Page.RECORDS) {
                        recordRoute = null
                        pages.clearRecordLocation()
                    }
                    refresh()
                    if (page == Page.RECORDS) main.jump(0.0) else index.jump(0.0)
                }
            }
            search = addRenderableWidget(input)
            if (retainSearch) setFocused(input)
        }
        if (showIndex) {
            val top = indexTop + if (search != null && !topSearch) 25 else 0
            index.place(margin, top, indexWidth, bottom - top)
            addRenderableWidget(index)
        }
        val detailLeft = bodyLeft + if (rail == 0 && sidebar > 0) sidebar + ArchiveLayout.GAP else 0
        val detailWidth = (right - detailLeft - if (rightSidebar > 0) rightSidebar + ArchiveLayout.GAP else 0).coerceAtLeast(1)
        val detailPanelWidth = when {
            separate -> (detailWidth * .32f).roundToInt().coerceIn(164, 286)
            productDrawer -> minOf(250, detailWidth - 8)
            else -> detailWidth
        }
        val projectionWidth = if (separate) detailWidth - detailPanelWidth - ArchiveLayout.GAP else detailWidth
        val showDetails = !compactIndex && (!showProjection || separate || productDrawer)
        val showComparison = isSplit && showDetails && !compactContents && (dualReader || comparisonOnly)
        if (isSplit && !dualReader && !compactIndex && !compactContents) {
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
                    val requested = (total * (Config.knowledgeSplitPercent() / 100f)).roundToInt()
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
        if (showProjection) {
            if (engineeringWorkspace) {
                controller?.let(projection::select)
                projection.restoreDisplay(ArchiveProjection.DisplayMode(coverVector, coverSection))
            }
            addProjection(detailLeft, bodyTop, projectionWidth, bottom)
        }
        else if (!returningToCover) projection.suspendMotion()
        if (productDrawer) addRenderableWidget(main)
        if (showContents) {
            val contentsWidth = if (compactContents) minOf(inner, (205 * interfaceScale).roundToInt()) else rightSidebar
            contents.overlay = compactContents
            contents.place(right - contentsWidth, bodyTop, contentsWidth, bottom - bodyTop)
            addRenderableWidget(contents)
        }

        main.onScroll = { if (page == Page.RECORDS && hasRecordSource) follow = false }
        refresh(keepAnchor)
        if (hadIndex != showIndex) index.revealPanel(showIndex, fromRight = false, animate = workspaceInteractive())
        if (hadContents != showContents) contents.revealPanel(showContents, fromRight = true, animate = workspaceInteractive())
        if (children().contains(main)) readingPosition?.let(main::restoreReading)
        if (showComparison) {
            if (comparisonPosition != null) comparison.restoreReading(comparisonPosition)
            else if (!hadComparison) restoreComparison()
        }
        if (!retainSearch && retainReader != null && children().contains(retainReader)) setFocused(retainReader)
        if (commandSearch) buildCommandSearch(resetScroll = false)
    }

    private fun openSettings() = ForgeHooksClient.pushGuiLayer(client, ArchiveSettingsDrawer(
        ::selectWorkspace, { buildWidgets() }, ::openKeyBindings, { restoreWindow }))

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
        if (page == Page.KNOWLEDGE && (tool == ModelTool.MODE || tool == ModelTool.SECTION)) {
            val mode = projection.displayMode()
            coverVector = mode.blueprint
            coverSection = mode.section
        }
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

    private fun sampleTheme(now: Long, reduced: Boolean) {
        val target = page.ink
        if (target != themeTo.argb()) {
            themeFrom = ColorValue.interpolateOklab(themeFrom, themeTo, themeBlend.sample(now).toDouble())
            themeTo = ColorValue.argb(target)
            themeBlend.snapTo(0f)
            themeBlend.blendTo(1f, now, 0, D.motionDuration(280f).toLong().coerceAtLeast(1),
                InterruptibleAnimation.BlendCurve.SMOOTHSTEP)
        }
        themeColor = ColorValue.interpolateOklab(themeFrom, themeTo, themeBlend.sample(now, reduced).toDouble()).argb()
    }

    private fun updateIndicator(now: Long, snap: Boolean) {
        val selected = nav[page.ordinal]
        val rail = railWidth > 0
        val position = (if (rail) selected.y else selected.x).toFloat()
        val size = (if (rail) selected.height else selected.width).toFloat()
        if (snap || rail != indicatorOnRail) {
            indicator.snap(position)
            indicatorWidth.snap(size)
        } else {
            if (indicator.target() != position) indicator.setTarget(position, now) else indicator.update(now)
            if (indicatorWidth.target() != size) indicatorWidth.setTarget(size, now) else indicatorWidth.update(now)
        }
        indicatorOnRail = rail
    }

    internal fun refresh(keepAnchor: Boolean = true) {
        if (index in children() && (!commandSearch || page != Page.KNOWLEDGE)) index.replace(pages.index(), keepAnchor)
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
        if ((page == Page.KNOWLEDGE || commandSearch) && guideIndex in children()) guideIndex.replace(guide.index())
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
            railWidth > 0 && widget in nav -> rect(x, y, x + (w * frame.tree).roundToInt(), y + h)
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
        if (workspaceClip == null && !commandSearch) {
            super.render(g, mx, my, partial)
            return
        }
        for (widget in super.children().filterIsInstance<AbstractWidget>()) {
            if (widget === skip || commandControl(widget)) continue
            val clip = nexusClip(widget)
            val hover = !commandSearch && clip?.contains(mx.toDouble(), my.toDouble()) != false
            clipped(g, clip) {
                if (widget === projection) projection.nexusClip = clip
                if (widget is ArchivePane) {
                    widget.nexusClip = clip
                    widget.nexusOffset = if (widget === main || widget === comparison) ((1f - presented.reader) * 5).roundToInt() else 0
                }
                try {
                    val pointer = hover || !commandSearch && widget === focused && isDragging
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

    private fun commandControl(widget: GuiEventListener) =
        widget === commandInput || widget === commandClose || widget === commandResults

    private fun accepts(widget: GuiEventListener, mx: Double? = null, my: Double? = null): Boolean {
        if (widget === skip) return nexus.canSkip
        if (nexus.state == NexusSequence.State.SUSPENDING || presented.veil > .8f) return false
        if (commandSearch && !commandControl(widget)) return false
        val clip = (widget as? AbstractWidget)?.let(::nexusClip) ?: return true
        return if (mx == null || my == null) !clip.empty() else clip.contains(mx, my)
    }

    override fun nextFocusPath(event: FocusNavigationEvent): ComponentPath? {
        if (workspaceClip == null && !commandSearch) return super.nextFocusPath(event)
        inputChildren = super.children().filter { accepts(it) }
        try { return super.nextFocusPath(event) } finally { inputChildren = null }
    }

    override fun getChildAt(mx: Double, my: Double): Optional<GuiEventListener> {
        if (workspaceClip == null && !commandSearch) return super.getChildAt(mx, my)
        return Optional.ofNullable(super.children().firstOrNull { it.isMouseOver(mx, my) && accepts(it, mx, my) })
    }

    private fun clickVisible(mx: Double, my: Double, button: Int): Boolean {
        if (workspaceClip == null && !commandSearch) return super.mouseClicked(mx, my, button)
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
        if (accepted || !workspaceInteractive()) return
        if (page == Page.KNOWLEDGE && guide.document?.publiclyReadable != true) return
        accepted = true
        if (!direct) presentedVersion?.let { version ->
            if (page == Page.KNOWLEDGE) NexusVisits.remember(account, readingEntry, version, personalWorkspace)
            else NexusVisits.rememberOpening(account, version)
        }
        source = null
    }

    private fun workspaceInteractive() = nexus.state == NexusSequence.State.INTERACTIVE

    override fun render(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        if (client.screen is KnowledgeGraphScreen || client.screen is InterstellarReposeScreen) return
        ArchivePerformance.measure(ArchivePerformance.Stage.FRAME_CPU) { renderArchive(g, mx, my, partial) }
        if (client.screen !== this || !workspaceInteractive() || page != Page.KNOWLEDGE) return
        val step = PersonnelTraining.next() ?: return
        if (step == "knowledge_search") {
            (commandInput ?: search)?.takeIf { it.visible }?.let {
                PersonnelTraining.focus(g, step, it.x, it.y, it.width, it.height)
            }
            return
        }
        if (!selectedGuide.isTrainingDocument() || !selectionVisible()) return
        if (PersonnelTraining.needs("knowledge_select") && selectedReader.hasSelection && selectedGuide.canAnnotate()) {
            PersonnelTraining.observe("knowledge_select")
        }
        val target = when (step) {
            "knowledge_expand", "knowledge_link" -> selectedGuide.trainingAction(step)
            "knowledge_note" -> selectionToolbar.trainingNoteBounds()
            "knowledge_select" -> null
            else -> return
        }
        if (target != null) PersonnelTraining.focus(g, step, target)
        else PersonnelTraining.focus(g, step, selectedReader.x, selectedReader.y, selectedReader.width, selectedReader.height)
    }

    private fun renderArchive(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        val now = D.now()
        val frame = nexus.sample(now, source != null)
        if (nexus.state == NexusSequence.State.CLOSED) return
        presented = frame
        val steady = nexus.state == NexusSequence.State.INTERACTIVE
        workspaceClip = if (steady) null else workspace(frame)
        val showSkip = nexus.canSkip && client.screen === this
        skip?.visible = showSkip
        if (!showSkip && focused === skip) setFocused(null as GuiEventListener?)
        acceptVisit()
        val reduced = reducedMotion()
        sampleTheme(now, reduced || !ArchiveEffect.PAGE.enabled())
        val window = client.window
        visibleQuality = background.quality(ArchiveQuality.current(), window.width.toLong() * window.height)
        val light = visibleQuality <= ArchiveQuality.MEDIUM || client.fps in 1..44
        val intensity = if (ArchiveEffect.VECTOR.enabled()) Config.nexusVector() / 100f else 0f
        if (!steady && frame.dim > 0f && frame.veil == 0f) {
            val blur = Config.nexusBlur() / 100f * frame.dim
            if (!light && !reduced && blur > .01f)
                GlassBlur.backdrop(g, GuiRect(0f, 0f, width.toFloat(), height.toFloat()), blur)
            g.fill(0, 0, width, height, D.alpha(0xd708101e.toInt(), frame.dim))
        }
        if (frame.art > 0f) NexusOpeningArt.atmosphere(g, frame, light, intensity)
        if (!steady && frame.veil >= .25f && frame.veil <= .82f && height >= 180) {
            val note = com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingText.culture("knowledge")
            val line = archiveFont.plainSubstrByWidth(note, width - 24)
            g.drawCenteredString(archiveFont, line, width / 2, height - 55, D.MUTED)
        }
        if (frame.veil < 1f) GuiRenderUtil.withAttentionContent(g, 1f - frame.veil, 0f) {
            drawWorkspace(g, mx, my, partial, now, frame, steady, reduced, intensity, showSkip)
        }
    }

    private fun archiveRail(g: GuiGraphics, y: Int, thickness: Int) {
        if (guixuArchive()) guixuPane(g, 2, y, width - 4, thickness)
        else {
            NexusArchiveTheme.surface(g, 0, y, width, thickness, Material.ATMOSPHERIC_GLASS,
                background.glass.takeIf { background.glassReady })
            g.fillGradient(0, y, width, y + thickness, D.alpha(accent(), .065f), D.alpha(accent(), .015f))
        }
    }

    private fun drawWorkspace(g: GuiGraphics, mx: Int, my: Int, partial: Float, now: Long, frame: NexusSequence.Frame,
                              steady: Boolean, reduced: Boolean, intensity: Float, showSkip: Boolean) {
        val margin = shellMargin
        val rail = railWidth
        val reading = page == Page.KNOWLEDGE && !engineeringWorkspace && !projectionFullscreen
        clipped(g, workspaceClip) {
            val status = sync?.takeIf { it.ready() }?.group("status")
            val sheet = if (engineeringWorkspace || projectionFullscreen) StellarBackgroundRenderer.Page.CERTIFICATION
                else StellarBackgroundRenderer.Page.ARCHIVE
            val pane = when {
                compactIndex && children().contains(index) -> index
                children().contains(main) -> main
                else -> null
            }
            if (guixuArchive()) com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMaterials.backdrop(g, 0, 0, width, height,
                environment = ArchiveEffect.SHADER.enabled(), still = reduced || reading || !ArchiveEffect.ENVIRONMENT.enabled())
            else background.draw(g, width, height, mx, my, visibleQuality,
                reduced || reading || !ArchiveEffect.ENVIRONMENT.enabled(), ArchiveEffect.SHADER.enabled() && frame.veil <= 0f,
                sheet, status?.let(StarLifterVisualState::load) ?: StarLifterVisualState.IDLE,
                (client.level?.gameTime ?: 0L).toDouble() + partial, status?.getFloat("heading") ?: 0f,
                if (reading) .42f else 0f,
                pane?.let { StellarBackgroundRenderer.Readable(it.x.toFloat(), bodyTop.toFloat(),
                    (it.x + it.width).toFloat(), (height - footerHeight).toFloat()) },
                steady, status != null && reading, now,
                exploring = page == Page.HOME || page == Page.GROUP || page == Page.CIVILIZATION,
                scene = when (page) {
                    Page.GROUP -> AstralScene.UNITED
                    Page.CIVILIZATION -> AstralScene.UNION
                    else -> AstralScene.KNOWLEDGE
                })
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
        val guixu = guixuArchive()
        for (pane in listOf(main, comparison, index, contents)) {
            pane.surface = guixuPane.takeIf { guixu }
            pane.backdrop = background.glass.takeIf { !guixu && background.glassReady }
            pane.material = when (pane) {
                index -> Material.ATMOSPHERIC_GLASS
                contents -> Material.INSTRUMENT_GLASS
                else -> Material.READING_GLASS
            }
        }
        if (workspaceClip?.empty() == true) {
            NexusOpeningArt.identity(g, archiveFont, frame, margin.toFloat(), 4f, logoSize, intensity)
            if (showSkip) skip?.render(g, mx, my, partial)
            return
        }
        if (projectionFullscreen) {
            clipped(g, workspaceClip?.intersect(headerClip(frame))) {
                archiveRail(g, 0, titleHeight)
                BrandClient.draw(g, BrandRegistry.GROUP, margin.toFloat(), 6f, 24f)
                D.label(g, archiveFont, Component.translatable("gt_shanhai.ukn.category.engineering"), margin + 32,
                    14, width - margin * 2 - 125, D.TEXT)
            }
            syncProjectionControls()
            drawWidgets(g, mx, my, partial)
            return
        }
        updateIndicator(now, snap = reduced || !ArchiveEffect.PAGE.enabled())
        if (reduced) batchCount.snap(1f) else batchCount.update(now)
        val right = width - margin
        val edge = indicator.value().roundToInt()
        val headerSearch = search?.takeIf { it.y < titleHeight }
        val toolbarWidth = (23 * interfaceScale).roundToInt() * if (immersive) 6 else if (headerSearch == null) 5 else 4
        val headerBottom = if (immersive) titleHeight else tabsEnd
        clipped(g, workspaceClip?.intersect(headerClip(frame))) {
        archiveRail(g, 0, headerBottom)
        g.fill(margin, titleHeight, right, titleHeight + 1, D.LINE)
        if (!immersive) g.fill(margin, tabsEnd - 1, right, tabsEnd, D.LINE)
        if (frame.dock >= 1f) BrandClient.draw(g, BrandRegistry.GROUP, margin.toFloat(), 4f, logoSize)
        val titleX = margin + logoSize.roundToInt() + 8
        val titleWidth = (headerSearch?.x ?: (right - toolbarWidth)) - titleX - 8
        D.label(g, archiveFont, title, titleX, (5 * interfaceScale).roundToInt(), titleWidth, D.TEXT, 1.28f * interfaceScale)
        val archiveTitle = guide.document?.title?.takeIf { page == Page.KNOWLEDGE && children().contains(main) }
        val subtitleTarget = if (archiveTitle != null && guide.coverCollapse >= .5f) 1f else 0f
        if (archiveTitle == null || reduced || !ArchiveEffect.PAGE.enabled()) subtitleBlend.snap(subtitleTarget)
        else if (subtitleBlend.target() != subtitleTarget) subtitleBlend.setTarget(subtitleTarget, now)
        else subtitleBlend.update(now)
        val compactTitle = subtitleBlend.value().coerceIn(0f, 1f)
        val subtitleY = (19 * interfaceScale).roundToInt()
        if (compactTitle < 1f) D.label(g, archiveFont, Component.translatable("gt_shanhai.ukn.subtitle"),
            titleX, subtitleY, titleWidth, D.alpha(D.MUTED, 1f - compactTitle), .88f * interfaceScale)
        if (archiveTitle != null && compactTitle > 0f) D.label(g, archiveFont, Component.literal(archiveTitle),
            titleX, subtitleY, titleWidth, D.alpha(D.GOLD, compactTitle), .94f * interfaceScale)
        if (!immersive && rail == 0 && indicatorWidth.value() > 6) g.fill(edge + 3, tabsEnd - 2,
            edge + indicatorWidth.value().roundToInt() - 3, tabsEnd, accent())
        }
        if (rail > 0) clipped(g, workspaceClip) {
            val paneHeight = ((height - footerHeight - railTop + 5) * frame.tree).roundToInt()
            NexusArchiveTheme.surface(g, margin, railTop - 5, rail, paneHeight, Material.ATMOSPHERIC_GLASS,
                background.glass.takeIf { background.glassReady })
            val bottom = minOf(edge + indicatorWidth.value().roundToInt() - 3, railTop - 5 + paneHeight)
            if (bottom > edge + 3) g.fill(margin + 5, edge + 3, margin + 7, bottom, accent())
        }
        clipped(g, workspaceClip?.intersect(footerClip(frame))) {
        archiveRail(g, height - footerHeight, footerHeight)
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
        val coveredByPanel = closingPanelAt(mx.toDouble(), my.toDouble()) ||
            commandBounds?.contains(mx.toDouble(), my.toDouble()) == false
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
            val x = if (preview == null) divider else
                divider + (preview.width - preview.originalWidth) * if (side == Side.INSPECTOR) -1 else 1
            val active = preview != null || kotlin.math.abs(mx - divider) <= 3
            g.fill(x, bodyTop, x + if (active) 2 else 1, height - footerHeight, if (active) D.TEXT else D.DIVIDER)
            if (preview != null) {
                val label = Component.translatable("gt_shanhai.ukn.navigation.pane_width", displayNumber(preview.width.toLong()))
                val span = archiveFont.width(label) + 12
                val left = (x + 7).coerceIn(4, (width - span - 4).coerceAtLeast(4))
                val top = my.coerceIn(bodyTop, (height - footerHeight - 18).coerceAtLeast(bodyTop))
                D.box(g, left, top, span, 17, D.HEADER, D.DIVIDER)
                D.label(g, archiveFont, label, left + 6, top + 4, span - 12)
            }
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
        if (commandSearch) drawCommandSearch(g, mx, my, partial)
        val nextTooltip = if (commandSearch) {
            if (accepts(commandResults, mx.toDouble(), my.toDouble())) commandResults.hoverLabel(mx, my) else null
        } else if (steady && !coveredByPanel && !selectionToolbar.contains(mx.toDouble(), my.toDouble()) &&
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
            com.dishanhai.gt_shanhai.client.gui.ShanhaiTooltips.renderLines(g, archiveFont, lines, mx, my,
                com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTypes.ARCHIVE)
        }
    }

    private fun drawCommandSearch(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        val bounds = commandBounds ?: return
        val x = bounds.x().toInt()
        val y = bounds.y().toInt()
        val w = bounds.width().toInt()
        val h = bounds.height().toInt()
        clipped(g, workspaceClip) {
            g.pose().pushPose()
            try {
                g.pose().translate(0f, 0f, 200f)
                g.fill(0, 0, width, height, 0x93060D18.toInt())
                D.box(g, x - 4, y + 2, w + 8, h + 4, 0x86000000.toInt(), radius = 12f)
                NexusArchiveTheme.surface(g, x, y, w, h, Material.FLOATING_GLASS)
                commandInput?.render(g, mx, my, partial)
                commandClose?.render(g, mx, my, partial)
                commandResults.render(g, mx, my, partial)
            } finally {
                g.pose().popPose()
            }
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
        if (commandSearch) {
            if (commandBounds?.contains(mx, my) == true) clickVisible(mx, my, button)
            else if (button == 0) finishSearch()
            return true
        }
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
                val minimum = if (side == Side.COMPARISON)
                    maxOf(MIN_SPLIT_READER, ((oldWidth + comparison.width) * .25f).roundToInt())
                else (ArchiveLayout.MIN_PANE * interfaceScale).roundToInt()
                val limit = if (side == Side.COMPARISON) oldWidth + comparison.width - minimum else {
                    val available = if (engineeringWorkspace) projection.width - 310 else main.width - ArchiveLayout.MIN_READER
                    (oldWidth + available.coerceAtLeast(0)).coerceAtMost(ArchiveLayout.MAX_PANE)
                }
                dividerDrag = DividerDrag(side, mx, oldWidth, minimum, limit, oldWidth)
                return true
            }
        }
        return clickVisible(mx, my, button)
    }

    override fun mouseReleased(mx: Double, my: Double, button: Int): Boolean {
        val captured = isDragging
        if (button == 0) isDragging = false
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
                buildWidgets()
            }
            return true
        }
        if (button == 0 && !captured) return false
        val target = focused ?: return false
        return if (accepts(target, mx, my)) target.mouseReleased(mx, my, button)
        else if (target === projection && workspaceClip != null) projection.cancelDrag()
        else target.mouseReleased(-1.0, -1.0, button)
    }

    override fun mouseDragged(mx: Double, my: Double, button: Int, dx: Double, dy: Double): Boolean {
        if (nexus.state == NexusSequence.State.SUSPENDING) return true
        val drag = dividerDrag
        if (button == 0 && drag != null) {
            val delta = mx - drag.origin
            drag.width = WorkspaceColumns.resize(drag.originalWidth, if (drag.side == Side.INSPECTOR) -delta else delta,
                drag.minimum, drag.limit, ArchiveLayout.GAP)
            return true
        }
        val target = focused ?: return false
        return if ((isDragging || target === projection) && accepts(target)) target.mouseDragged(mx, my, button, dx, dy)
        else false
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
        if (commandSearch) {
            when (key) {
                GLFW.GLFW_KEY_ESCAPE -> {
                    if ((focused as? ArchivePane)?.cancelDrag() != true) finishSearch()
                    return true
                }
                GLFW.GLFW_KEY_UP -> if (focused === commandInput && guide.searchKey(-1)) return true
                GLFW.GLFW_KEY_DOWN -> if (focused === commandInput && guide.searchKey(1)) return true
                GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER ->
                    if (focused === commandInput && guide.searchKey(0)) return true
            }
            if (KnowledgeAccess.searchKey.isActiveAndMatches(input)) revealGuideSearch()
            else if (page == Page.KNOWLEDGE && modifiers == GLFW.GLFW_MOD_CONTROL && key == GLFW.GLFW_KEY_F)
                revealDocumentSearch()
            else super.keyPressed(key, scan, modifiers)
            return true
        }
        if (!projectionFullscreen && focused !is UiTextField && !commandSearch) {
            if (KnowledgeAccess.backKey.isActiveAndMatches(input)) { traverseReads(true); return true }
            if (KnowledgeAccess.forwardKey.isActiveAndMatches(input)) { traverseReads(false); return true }
        }
        if (selectionVisible() && focused === selectedReader && selectedReader.hasSelection &&
            (key == GLFW.GLFW_KEY_MENU || key == GLFW.GLFW_KEY_F10 && Screen.hasShiftDown())) {
            openSelectionMenu()
            return true
        }
        if (!commandSearch && focused !is UiTextField && selectionVisible() && KnowledgeAccess.notebookKey.isActiveAndMatches(input)) {
            selectedGuide.openNotebook()
            return true
        }
        if (!commandSearch && projection.visible && key == GLFW.GLFW_KEY_F && modifiers == 0 && focused !is UiTextField) {
            toggleProjectionFullscreen(); return true
        }
        if (!commandSearch && focused !is UiTextField && selectionVisible() && KnowledgeAccess.noteKey.isActiveAndMatches(input)) {
            selectedGuide.newNote(useSelection = true)
            return true
        }
        if (!projectionFullscreen && KnowledgeAccess.searchKey.isActiveAndMatches(input)) {
            revealGuideSearch()
            return true
        }
        if (!projectionFullscreen && page == Page.KNOWLEDGE && modifiers == GLFW.GLFW_MOD_CONTROL &&
            key == GLFW.GLFW_KEY_F) { revealDocumentSearch(); return true }
        if (!projectionFullscreen && page == Page.KNOWLEDGE && !commandSearch && focused !is UiTextField &&
            KnowledgeAccess.immersiveKey.isActiveAndMatches(input)) {
            quickImmersive = !quickImmersive
            buildWidgets()
            return true
        }
        val routeFocus = orderedPages.indexOfFirst { nav.getOrNull(it.ordinal) === focused }
        val previousKey = if (railWidth > 0) GLFW.GLFW_KEY_UP else GLFW.GLFW_KEY_LEFT
        val nextKey = if (railWidth > 0) GLFW.GLFW_KEY_DOWN else GLFW.GLFW_KEY_RIGHT
        if (!projectionFullscreen && routeFocus >= 0 && (key == previousKey || key == nextKey)) {
            val step = if (key == previousKey) -1 else 1
            val next = (1..orderedPages.size).asSequence()
                .map { orderedPages[(routeFocus + step * it).mod(orderedPages.size)] }
                .first { nav[it.ordinal].active }
            openPage(next)
            return true
        }
        if (!commandSearch && focused !is UiTextField && page == Page.KNOWLEDGE && Screen.hasControlDown() && key == GLFW.GLFW_KEY_0) {
            setReadingZoom(Config.DEFAULT_READING_ZOOM)
            return true
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && dividerDrag != null) {
            dividerDrag = null
            return true
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && (focused as? ArchivePane)?.cancelDrag() == true) return true
        if (key == GLFW.GLFW_KEY_ESCAPE && projection.cancelDrag()) return true
        if (key == GLFW.GLFW_KEY_ESCAPE && projectionFullscreen) { toggleProjectionFullscreen(); return true }
        if (key == GLFW.GLFW_KEY_ESCAPE && productDrawer) { productDetails = false; buildWidgets(); return true }
        if (key == GLFW.GLFW_KEY_ESCAPE && (compactContents || compactIndex)) {
            compactContents = false
            compactIndex = false
            buildWidgets()
            return true
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && restoreWindow) {
            leaveFullScreen()
            return true
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && quickImmersive) {
            quickImmersive = false
            buildWidgets()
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
        if (commandSearch) {
            if (accepts(commandResults, mx, my)) commandResults.mouseScrolled(mx, my, amount)
            return true
        }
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
        dividerDrag = null
        (focused as? ArchivePane)?.cancelDrag()
        projection.cancelDrag()
        isDragging = false
        rememberWorkspace()
        nexus.suspend(D.now(), source != null)
        if (nexus.state == NexusSequence.State.CLOSED) finishClose()
    }

    private var afterClose: (() -> Unit)? = null

    internal fun endExploration() = closeThen {
        if (Config.humanisticPrompts()) client.gui.chat.addMessage(
            EngineeringRecognition.inline(EngineeringRecognition.Event.EXPLORATION_ENDED))
    }

    private fun closeThen(action: () -> Unit) {
        if (afterClose != null) return
        afterClose = action
        onClose()
    }

    private fun finishClose() {
        if (client.screen !== this) return
        val action = afterClose
        afterClose = null
        ForgeHooksClient.popGuiLayer(client)
        action?.invoke()
    }

    private fun rememberWorkspace() {
        rememberReading()
        rememberComparison()
        if (page == Page.KNOWLEDGE && guide.document?.publiclyReadable == true)
            NexusVisits.remember(account, readingEntry, workspaceProfile = personalWorkspace)
    }

    private fun rememberReading() {
        if (page == Page.KNOWLEDGE && children().contains(main))
            KnowledgeAccess.remember(readingEntry, layout, main.readingPosition(), workspaceProfile = personalWorkspace,
                progress = main.progress)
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
        internal fun guideReserve(evolution: CompoundTag, legacy: CompoundTag): BigInteger? =
            if (evolution.contains("remaining")) evolution.getString("remaining").toBigIntegerOrNull()
            else if (legacy.contains("remaining", Tag.TAG_LONG.toInt())) BigInteger.valueOf(legacy.getLong("remaining"))
            else null

        private const val MIN_SPLIT_READER = 265
        private val graphTypes = setOf(ResourceReference.Type.GRAPH_NODE, ResourceReference.Type.FLOW_NODE)
        private val searchablePages = setOf(Page.GROUP, Page.PRODUCTS, Page.RECORDS, Page.CIVILIZATION)
        private val orderedPages = listOf(Page.HOME, Page.KNOWLEDGE, Page.GROUP, Page.PRODUCTS, Page.RECORDS,
            Page.CIVILIZATION, Page.PERSONAL)
        val STAR_LIFTER = GuideId("gt_shanhai", "star_lifter")

        @JvmStatic
        fun open(sync: StarLifterTerminalSync, controller: Product, history: StellarOperatingHistory, research: Runnable) =
            open(sync, controller, history, null, research)

        @JvmStatic
        fun open(sync: StarLifterTerminalSync, controller: Product, history: StellarOperatingHistory,
                 anchor: String?, research: Runnable) = open(sync, controller, history, anchor, research, null)

        @JvmStatic
        fun open(sync: StarLifterTerminalSync, controller: Product, history: StellarOperatingHistory,
                 anchor: String?, research: Runnable, orientation: Runnable?) {
            val client = Minecraft.getInstance()
            if (client.screen != null && client.player != null) {
                val archive = client.screen as? StellarEngineeringArchive
                if (archive != null && archive.sync === sync && archive.nexus.reopen(D.now(), archive.source != null)) {
                    if (anchor != null) archive.openGuideDocument(STAR_LIFTER, anchor)
                    return
                }
                ForgeHooksClient.pushGuiLayer(client, StellarEngineeringArchive(sync, controller, history, STAR_LIFTER,
                    anchor, research::run, openOrientation = orientation?.let { link -> link::run }))
            }
        }

        @JvmStatic
        fun openRecords(sync: StarLifterTerminalSync, controller: Product, history: StellarOperatingHistory) {
            val client = Minecraft.getInstance()
            if (client.screen == null || client.player == null) return
            ForgeHooksClient.pushGuiLayer(client, StellarEngineeringArchive(sync, controller, history, STAR_LIFTER,
                null, null).apply { page = Page.RECORDS })
        }

        @JvmStatic @JvmOverloads fun openPublic(id: GuideId, anchor: String?, replaceRoot: Boolean = false): Boolean {
            return openArchive(id, anchor, replaceRoot)
        }

        @JvmStatic fun openWorkspace() {
            openArchive(STAR_LIFTER, null, workspace = true, home = true)
        }

        @JvmStatic fun openContinue() {
            val client = Minecraft.getInstance()
            val destination = NexusVisits.lastDestination(NexusVisits.account()) ?: return openWorkspace()
            if (!openArchive(destination.document, destination.anchor, workspace = true)) {
                client.player?.displayClientMessage(KnowledgeAccess.text("nexus.unavailable"), false)
            }
        }

        internal fun openDirect(destination: GuideDestination, replaceRoot: Boolean, source: NexusSource?): Boolean =
            openArchive(destination.document, destination.anchor, replaceRoot, direct = true, source = source)

        private fun openArchive(id: GuideId, anchor: String?, replaceRoot: Boolean = false, direct: Boolean = false,
                                source: NexusSource? = null, workspace: Boolean = false, home: Boolean = false): Boolean {
            val client = Minecraft.getInstance()
            val controller = EngineeringCatalog.product(ResourceLocation(STAR_LIFTER.namespace, STAR_LIFTER.path))
            val library = GuideResources.library
            val destination = GuideDestination(id, anchor)
            if (!workspace && !library.canOpen(destination)) return false
            val present = client.screen as? StellarEngineeringArchive
            if (present != null) {
                present.nexus.reopen(D.now(), present.source != null)
                if (home) present.openPage(Page.HOME)
                else if (anchor != null || present.readingEntry != destination || present.page != Page.KNOWLEDGE)
                    present.openGuideDocument(id, anchor.orEmpty())
                if (anchor != null && anchor in library.documents[id]?.componentAnchors.orEmpty()) present.pendingAdvanced = anchor
                return true
            }
            val archive = StellarEngineeringArchive(null, controller, StellarOperatingHistory(), id, anchor, null, direct, source)
            archive.resumeDraft = workspace && !home
            if (home) archive.page = Page.HOME
            if (!KnowledgeScreens.open(client, archive, replaceRoot)) return false
            if (!home && library.canOpen(destination))
                KnowledgeAccess.recordVisit(destination, workspaceProfile = archive.personalWorkspace)
            if (anchor != null && anchor in library.documents[id]?.componentAnchors.orEmpty()) {
                archive.pendingAdvanced = anchor
            }
            return true
        }
    }
}
