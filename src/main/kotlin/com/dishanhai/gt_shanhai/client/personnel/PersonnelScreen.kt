// Author: dishanhai
package com.dishanhai.gt_shanhai.client.personnel

import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.branding.BrandAtlasScreen
import com.dishanhai.gt_shanhai.client.branding.BrandOpeningScreen
import com.dishanhai.gt_shanhai.client.branding.brandText
import com.dishanhai.gt_shanhai.client.branding.BrandPlayback
import com.dishanhai.gt_shanhai.client.culture.CultureScreen
import com.dishanhai.gt_shanhai.client.culture.CultureClient
import com.dishanhai.gt_shanhai.client.guide.GuideNotebookScreen
import com.dishanhai.gt_shanhai.client.guide.GuidePrivateNotes
import com.dishanhai.gt_shanhai.client.guide.GuideResources
import com.dishanhai.gt_shanhai.client.guide.KnowledgeAccess
import com.dishanhai.gt_shanhai.client.guide.KnowledgeScreens
import com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences
import com.dishanhai.gt_shanhai.client.renderer.preview.AstralPalette
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass.Material
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveButton
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchivePane
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchVectors
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarEngineeringArchive
import com.dishanhai.gt_shanhai.common.personnel.TrainingRuntime
import com.dishanhai.gt_shanhai.config.CultureDisplayConfig
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPageSlide
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.dishanhai.sh_better_ui.client.gui.scaled.UiTextField
import com.dishanhai.sh_better_ui.client.visual.NativeRichTextBlock
import com.dishanhai.sh_better_ui.client.visual.RichTextComponents
import com.dishanhai.sh_better_ui.config.ClientUiSettings
import com.dishanhai.sh_better_ui.kernel.api.UiId
import com.dishanhai.uge.GuideDestination
import com.dishanhai.uge.GuideId
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.PlayerFaceRenderer
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.components.events.GuiEventListener
import net.minecraft.client.gui.screens.Screen
import net.minecraft.core.BlockPos
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import net.minecraft.network.chat.Component
import net.minecraftforge.client.ForgeHooksClient
import org.lwjgl.glfw.GLFW
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.sin
import kotlin.math.roundToInt

class PersonnelScreen(welcome: Boolean) : Screen(personnelText("title")) {
    private enum class Page(val title: String? = null) {
        WELCOME, GROUP, ONBOARDING, PROFILE, TRAINING, ENGINEERING, SERVICES, SETTINGS, CREDENTIAL, DIAGNOSTICS,
        ENGINEERING_DETAIL("engineering"), DECLARATION
    }
    private data class Control(val label: Component, val training: String? = null, val target: Page? = null, val run: () -> Unit)
    private enum class Service { NEXUS, RESEARCH, GUIDANCE, STRUCTURE, ENGINEERING, RECIPES, ANNOUNCEMENTS, NOTES, ARCHIVES, HISTORY }
    private enum class ServiceFilter { ALL, KNOWLEDGE, ENGINEERING, EMPLOYEES, SYSTEM, FAVORITES, RECENT }
    private enum class Availability { READY, RESOURCES, RECIPE_VIEWER, RECIPE_TARGET, OPEN_CONTROLLER, LOADING_NOTES }
    private data class Department(val id: String, val brand: BrandRegistry.Brand?)

    private var page = if (welcome) Page.WELCOME else Page.ONBOARDING
    private var back = page
    private var snapshot: CompoundTag? = null
    private var confirmedPhase: String? = null
    private val phase get() = snapshot?.getString("phase").orEmpty()
    private val durable get() = snapshot?.getBoolean("archiveWritePending") != true
    private val reduced get() = ShanhaiLoadingPreferences.reduceMotion() || D.reduced()
    private var pendingSince = 0L
    private var pendingAction = ""
    private var failedAction = ""
    private var connectionFailed = false
    private val diagnosticLog = ArrayDeque<Component>()
    private var introDismissed = false
    internal var welcomeScorePlayed = false
    internal fun playsWelcomeScore(): Boolean {
        val audio = CultureDisplayConfig.get()
        return page == Page.WELCOME && !observing && connected() && !introDismissed &&
            audio.sounds() && audio.observatoryMusicPercent() > 0
    }

    private var welcomeStarted = 0L
    private var initialWaitSince = 0L
    private var initialWaitExpired = false
    private var awaitingInitialProfile = false
    private var initialized = false
    private var left = 0
    private var span = 0
    private var cardTop = 0
    private var cardBottom = 0
    private var headerBottom = 0
    private var navBottom = 0
    private val observatory = PersonnelObservatory()
    private val publicObservatory = PublicObservatory()
    private var observing = false
    internal fun isPublicObservation() = observing
    internal fun reservesCultureToastArea() = !observing
    internal fun observationGain() = publicObservatory.ambienceGain()
    internal fun observationPitch() = publicObservatory.ambiencePitch()
    private var observationFocus: GuiEventListener? = null
    private var observationEntry: ArchiveButton? = null
    private var reposeEntry: ArchiveButton? = null
    private var pressedObservationEntry = false
    private lateinit var endObservation: ArchiveButton
    private lateinit var observationMode: ArchiveButton
    private lateinit var observationHistory: ArchiveButton
    private lateinit var observationProjector: ArchiveButton
    private lateinit var observationRepose: ArchiveButton
    private var observationReturnAt = 0L
    private lateinit var pane: ArchivePane
    private var phasePane: ArchivePane? = null
    private var engineeringPane: ArchivePane? = null
    private var engineeringSearch: UiTextField? = null
    private var serviceSearch: UiTextField? = null
    private var serviceQuery = ""
    private var serviceFilter = ServiceFilter.ALL
    private val pageSlide = motion().pageSlide()
    private val navX = Spring(Spring.HOVER)
    private val navY = Spring(Spring.HOVER)
    private val navWidth = Spring(Spring.HOVER)
    private var navPlaced = false
    private val focusTargets = linkedMapOf<String, ArchiveButton>()
    private val navigationButtons = mutableMapOf<Page, ArchiveButton>()
    private val welcomeLogo = BrandPlayback(BrandPlayback.Use.TERMINAL)
    private val credentialLogo = BrandPlayback(BrandPlayback.Use.STARTUP)
    private var completionStarted = 0L
    private var stageStarted = 0L
    private val railProgress = Spring(Spring.INDICATOR)
    private var credentialPlaying = false
    private var revealStarted = 0L
    private var profileBack = false
    private var groupSelection: Department? = null
    private var notice: Component? = null
    private var noticeInk = D.ALERT
    private var confirmReset = false
    private var career: PersonnelCareerScreen? = null
    private var trainingNav: ArchiveButton? = null
    private var serviceNav: ArchiveButton? = null
    private var announcementCount = 0
    private var engineeringFilter: PersonnelEngineering.Category? = null
    private var engineeringQuery = ""
    private var engineeringSelection: String? = null
    private var declarationTheme: String? = null
    private val reading = mutableMapOf<Page, ArchivePane.ReadingPosition>()
    private data class PageFocus(val navigation: Page? = null, val action: Any? = null, val region: Int = 0,
                                 val footer: Int = -1)
    private val pageFocus = mutableMapOf<Page, PageFocus>()
    private val footerButtons = mutableListOf<ArchiveButton>()
    private var stageAction: ArchiveButton? = null
    private var skipCeremony: ArchiveButton? = null
    private var primary: Control? = null
    private var condensedRail = false

    override fun init() {
        val historyFocused = observing && ::observationHistory.isInitialized && focused === observationHistory
        val projectionFocused = observing && ::observationProjector.isInitialized && focused === observationProjector
        val modeFocused = observing && ::observationMode.isInitialized && focused === observationMode
        val reposeFocused = observing && ::observationRepose.isInitialized && focused === observationRepose
        if (!initialized) {
            initialized = true
            stageStarted = D.now()
            snapshot = PersonnelClient.snapshot
            PersonnelClient.pendingOnboarding()?.let {
                pendingAction = it.action
                pendingSince = it.sentAt
            }
            if (durable) confirmedPhase = phase.takeIf(String::isNotBlank)
            if (snapshot == null || loadingArchive()) initialWaitSince = D.now()
            awaitingInitialProfile = page == Page.WELCOME && initialWaitSince != 0L
            when {
                page == Page.WELCOME -> startWelcome()
                else -> {
                    if (phase == COMPLETED) page = Page.PROFILE
                    PersonnelTraining.observe("terminal_open")
                }
            }
            credentialLogo.skip()
        }
        val cover = page == Page.WELCOME
        val margin = when {
            width >= 850 -> 26
            width >= 500 -> 18
            else -> 8
        }
        span = (width - 2 * margin).coerceIn(1, if (cover) 470 else 960)
        left = if (cover && width >= 700) (width - span) / 4 else (width - span) / 2
        val cardHeight = (height - if (height < 270) 12 else 20).coerceAtLeast(1).let { if (cover) minOf(it, 253) else it }
        cardTop = (height - cardHeight) / 2
        cardBottom = cardTop + cardHeight
        val top = cardTop + when {
            cover && cardHeight < 206 -> 38
            height < 270 -> 47
            else -> 49
        }
        headerBottom = top - 4
        focusTargets.clear()
        navigationButtons.clear()
        trainingNav = null
        serviceNav = null
        val nav = if (page in SPECIAL) emptyList() else listOf(
            nav(Page.ONBOARDING, "terminal_switch"), nav(Page.PROFILE, "terminal_profile"),
            nav(Page.TRAINING, "terminal_switch"), nav(Page.ENGINEERING, "terminal_switch"), nav(Page.SERVICES, "terminal_switch")
        )
        navBottom = top
        val shortNav = span < 430
        val tabLabels = if (shortNav) nav.map { text("terminal.nav." + it.target?.key()) } else emptyList()
        val tabSlots = controlSlots(nav, if (shortNav) 15 else 32, tabLabels)
        nav.zip(tabSlots).forEach { (control, slot) ->
            val (x, line, w) = slot
            button(control, left + x, top + line * 23, w, 21, navigation = true).also {
                if (shortNav) {
                    it.visibleText = text("terminal.nav." + control.target?.key())
                    it.leadingIcon = null
                }
            }
        }
        navBottom = top + (tabSlots.lastOrNull()?.let { it.second * 23 + 23 } ?: 0)
        val paneTop = if (nav.isNotEmpty()) navBottom + 6 else top
        val workLeft = left
        val workSpan = left + span - workLeft
        val observationControl = Control(PersonnelObservatory.text("enter"), run = ::enterObservation)
        val reposeControl = Control(reposeText("entry"), run = ::enterRepose)
        val controls = footerControls() + listOf(reposeControl, observationControl)
        val footerLabels = if (shortNav && page !in SPECIAL) listOf("access", "game", "repose", "observe")
            .map { text("terminal.footer.$it") } else emptyList()
        val slots = controlSlots(controls, 18, footerLabels)
        val footer = cardBottom - 5 - (slots.last().second + 1) * 21
        val onboarding = page == Page.ONBOARDING
        val railWidth = if (onboarding && workSpan >= 510 && height >= 265) (workSpan * .26).roundToInt().coerceIn(133, 205) else 0
        condensedRail = onboarding && railWidth == 0 && footer - paneTop >= 87
        val actionHeight = if (onboarding) 31 else 0
        val sideWidth = if (railWidth > 0) railWidth + 7 else 0
        phasePane = if (railWidth == 0 && !condensedRail) null else addRenderableWidget(
            ArchivePane(font, text("terminal.progress"), { TERMINAL_CYAN }, true)
        ).also {
            if (condensedRail) it.place(workLeft, paneTop, workSpan, 27)
            else it.place(workLeft, paneTop, railWidth, footer - paneTop - 4)
            it.surface = { g, x, y, w, h -> observatory.glass.panel(g, x, y, w, h, Material.NAVIGATION_GLASS, 0f) }
        }
        engineeringSearch = if (page != Page.ENGINEERING) null else addRenderableWidget(D.field(font,
            workLeft + 8, paneTop + 2, (workSpan - 16).coerceIn(1, 300), 19, text("engineering.search"), 100)).also {
            it.value = engineeringQuery
            it.setOnChange { query ->
                engineeringQuery = query
                rebuildContent(false)
            }
        }
        serviceSearch = if (page != Page.SERVICES) null else {
            val filterWidth = (workSpan / 3).coerceIn(34, 140)
            val fieldWidth = (workSpan - filterWidth - 21).coerceIn(1, 360)
            val field = addRenderableWidget(D.field(font, workLeft + 8, paneTop + 2, fieldWidth, 19,
                PersonnelObservatory.text("service_search"), 100)).also {
                it.value = serviceQuery
                it.setOnChange { query -> serviceQuery = query; rebuildContent(false) }
            }
            lateinit var filter: ArchiveButton
            filter = button(Control(serviceFilterLabel()) {
                serviceFilter = ServiceFilter.entries[(serviceFilter.ordinal + 1) % ServiceFilter.entries.size]
                filter.message = serviceFilterLabel()
                filter.tooltip = Tooltip.create(filter.message)
                rebuildContent(false)
            }, workLeft + fieldWidth + 13, paneTop + 2, filterWidth, 19)
            field
        }
        val contentTop = paneTop + when {
            engineeringSearch != null || serviceSearch != null -> 27
            condensedRail -> 30
            else -> 0
        }
        val detailWidth = if (page == Page.ENGINEERING && workSpan >= 562) (workSpan * .43).roundToInt() else 0
        pane = addRenderableWidget(ArchivePane(font, pageTitle(), { palette() }, true)).also {
            it.place(workLeft + sideWidth, contentTop, workSpan - sideWidth - detailWidth - if (detailWidth > 0) 5 else 0,
                footer - contentTop - actionHeight - 4)
            it.textScale = controlScale()
            it.backdrop = observatory.glass
            it.actionSurface = ArchiveButton.Surface(observatory::terminalControl)
            if (onboarding || page == Page.DECLARATION) it.surface = { g, x, y, w, h ->
                observatory.glass.panel(g, x, y, w, h, Material.DEEP_SPACE_GLASS, 0f)
            }
        }
        engineeringPane = if (detailWidth == 0) null else addRenderableWidget(
            ArchivePane(font, text("engineering.detail"), { palette() }, true)).also {
            it.place(left + span - detailWidth, contentTop, detailWidth, footer - contentTop - 4)
            it.textScale = controlScale()
            it.backdrop = observatory.glass
            it.actionSurface = ArchiveButton.Surface(observatory::control)
        }
        footerButtons.clear()
        stageAction = null
        skipCeremony = null
        if (onboarding) {
            val actionWidth = (workSpan - sideWidth - 12).coerceAtLeast(1)
            val primaryWidth = (font.width(text("terminal.action.profile")) * controlScale()).roundToInt() + 30
            val buttonWidth = minOf(actionWidth, maxOf(primaryWidth, minOf(actionWidth * 2 / 3, 225)))
            stageAction = button(Control(Component.empty()) { primary?.run?.invoke() },
                left + span - buttonWidth - 6, footer - 29, buttonWidth, 23).also {
                it.role = ArchiveButton.Role.PRIMARY
                footerButtons += it
            }
            skipCeremony = button(Control(text("skip_show"), run = ::stopCompletion),
                workLeft + sideWidth + 6, footer - 29, (actionWidth - buttonWidth - 5).coerceAtLeast(1), 23).also {
                footerButtons += it
            }
        }
        controls.zip(slots).forEachIndexed { index, (control, slot) ->
            val (x, line, w) = slot
            button(control, left + x, footer + line * 21, w, 19).also {
                it.visibleText = footerLabels.getOrNull(index)
                footerButtons += it
                if (index == 0 && page == Page.WELCOME && !reduced) it.role = ArchiveButton.Role.PRIMARY
                if (control === observationControl) observationEntry = it
                if (control === reposeControl) reposeEntry = it
            }
        }
        updateNav()
        rebuildContent(false)
        reading[page]?.let(pane::restoreReading)
        restorePageFocus()
        if (observing) observationFocus = focused
        val exit = PersonnelObservatory.text("exit")
        val exitWidth = (font.width(exit) + 28).coerceIn(1, span)
        val exitTop = minOf(height - 20, maxOf(height - 28, (height * .929f).roundToInt()))
        endObservation = addRenderableWidget(ArchiveButton(font, width - margin - exitWidth, exitTop, exitWidth, 20, exit,
            { D.CYAN }, action = ::leaveObservation).also {
            it.visible = observing
            it.reduceMotion = { reduced }
        })
        val modeWidth = (PublicObservatory.ViewMode.entries.maxOf {
            font.width(Component.translatable("gt_shanhai.personnel.observatory.mode.control", it.label()))
        } + 20).coerceIn(1, (width - margin * 2 - exitWidth - 6).coerceAtLeast(1))
        observationMode = addRenderableWidget(ArchiveButton(font, margin, exitTop, modeWidth, 20,
            publicObservatory.modeLabel(), { D.CYAN }, action = ::switchObservationMode))
        observationMode.visible = observing
        val history = text("service.history")
        val historyWidth = (font.width(history) + 20).coerceIn(1, span)
        val historyX = margin + modeWidth + 6
        val sameRow = historyX + historyWidth + 6 <= endObservation.x
        observationHistory = addRenderableWidget(ArchiveButton(
            font, if (sameRow) historyX else margin, if (sameRow) exitTop else (exitTop - 24).coerceAtLeast(0),
            historyWidth, 20, history, { D.CYAN }, action = { openService(Service.HISTORY) }
        )).also {
            it.visible = observing
            it.reduceMotion = { reduced }
        }
        val projectorLabel = publicObservatory.projectionLabel()
        val projectorWidth = maxOf(font.width(PublicObservatory.text("projector.hide")),
            font.width(PublicObservatory.text("projector.show"))).plus(20).coerceIn(1, span)
        val projectorInline = sameRow && historyX + historyWidth + projectorWidth + 12 <= endObservation.x
        val projectorBelow = !sameRow && margin + historyWidth + projectorWidth + 6 <= width - margin
        val projectorX = when {
            projectorInline -> historyX + historyWidth + 6
            projectorBelow -> margin + historyWidth + 6
            else -> margin
        }
        val projectorY = when {
            projectorInline -> exitTop
            sameRow || projectorBelow -> (exitTop - 24).coerceAtLeast(0)
            else -> (exitTop - 48).coerceAtLeast(0)
        }
        observationProjector = addRenderableWidget(ArchiveButton(font, projectorX, projectorY, projectorWidth, 20,
            projectorLabel, { D.CYAN }, action = ::switchObservationProjection)).also {
            it.visible = observing
            it.reduceMotion = { reduced }
        }
        val reposeLabel = reposeText("entry")
        val reposeWidth = (font.width(reposeLabel) + 20).coerceIn(1, span)
        val reposeY = (minOf(exitTop, observationHistory.y, projectorY) - 22).coerceAtLeast(0)
        observationRepose = addRenderableWidget(ArchiveButton(font, width - margin - reposeWidth, reposeY,
            reposeWidth, 20, reposeLabel, { D.GOLD }, action = ::enterRepose)).also {
            it.visible = observing
            it.reduceMotion = { reduced }
        }
        if (observing) setFocused(when {
            reposeFocused -> observationRepose
            historyFocused -> observationHistory
            projectionFocused -> observationProjector
            modeFocused -> observationMode
            publicObservatory.projectorFocused() -> null
            else -> endObservation
        })
    }

    private fun pageTitle() = text("page." + (page.title ?: page.key()))

    private fun nav(target: Page, training: String): Control {
        return Control(text("page." + target.key()), training.takeIf { target != page && (it != "terminal_switch" || page == Page.PROFILE) },
            target) { change(target) }
    }

    private fun controlSlots(controls: List<Control>, padding: Int, labels: List<Component> = emptyList()): List<Triple<Int, Int, Int>> {
        val scale = controlScale()
        var cursor = 0
        var row = 0
        return controls.mapIndexed { index, control ->
            val label = labels.getOrNull(index) ?: control.label
            val w = minOf(span, maxOf(42, (font.width(label) * scale).toInt() + padding))
            if (cursor > 0 && cursor + w > span) {
                cursor = 0
                row++
            }
            Triple(cursor, row, w).also { cursor += w + 5 }
        }
    }

    private fun button(control: Control, x: Int, y: Int, w: Int, h: Int, navigation: Boolean = false): ArchiveButton {
        val widget = addRenderableWidget(ArchiveButton(font, x, y, w, h, control.label, { if (navigation) D.CYAN else palette() },
            { control.target == page }) {
            PersonnelClient.sound(if (navigation) PersonnelClient.Cue.NAVIGATE else PersonnelClient.Cue.CLICK)
            control.run()
        }.also {
            it.surface = ArchiveButton.Surface(observatory::terminalControl)
            it.reduceMotion = { reduced }
            it.textScale = controlScale()
            it.tooltip = Tooltip.create(control.label)
            it.leadingIcon = when (control.target) {
                Page.ONBOARDING -> "certification_1"
                Page.PROFILE -> "ukn_document"
                Page.TRAINING -> "ukn_process"
                Page.ENGINEERING -> "star_live"
                Page.SERVICES -> "ukn_settings"
                else -> null
            }
        })
        control.target?.let { navigationButtons[it] = widget }
        if (control.target == Page.TRAINING) trainingNav = widget
        if (control.target == Page.SERVICES) serviceNav = widget
        control.training?.let { focusTargets.putIfAbsent(it, widget) }
        return widget
    }

    private fun controlScale() = (ShanhaiUiClientConfig.knowledgeTextScale() / 100f).coerceIn(1f, 1.35f)

    private fun footerControls() = when (page) {
        Page.WELCOME -> listOf(
            Control(text("continue"), run = ::leaveWelcome),
            Control(text("page.group")) { openSpecial(Page.GROUP) },
            Control(text("later"), "terminal_exit", run = ::onClose),
            Control(text("skip_show")) { leaveWelcome() },
            Control(text("page.settings")) { openSpecial(Page.SETTINGS) }
        )
        Page.GROUP -> listOf(Control(Component.translatable("gui.back"), run = ::onClose),
            Control(text("declaration")) { openGuide(DECLARATION) })
        Page.SETTINGS, Page.CREDENTIAL, Page.DIAGNOSTICS, Page.ENGINEERING_DETAIL, Page.DECLARATION ->
            listOf(Control(Component.translatable("gui.back"), run = ::onClose))
        else -> listOf(
            Control(text("page.settings")) { openSpecial(Page.SETTINGS) },
            Control(text("close"), "terminal_exit", run = ::onClose)
        )
    }

    override fun tick() {
        if (minecraft?.screen is InterstellarReposeScreen) return
        val next = PersonnelClient.snapshot
        if (next !== snapshot) {
            val previous = phase
            val previouslyDurable = durable
            snapshot = next
            if (next != null && !loadingArchive()) {
                initialWaitSince = 0L
                initialWaitExpired = false
            }
            if (durable && phase.isNotBlank()) confirmedPhase = phase
            if (durable && phase.isNotBlank() && (!previouslyDurable || previous != phase)) {
                stageStarted = D.now()
                connectionFailed = false
                failedAction = ""
            }
            val ack = next?.getCompound("actionResult")
            if (next != null && (next.contains("syncRevision").not() && ack?.isEmpty == true ||
                ack?.getString("action") == pendingAction || pendingAction == "refresh" && ack?.getString("action") == "refresh_delta")) {
                val action = pendingAction
                pendingSince = 0L
                pendingAction = ""
                connectionFailed = false
                if (ack?.contains("accepted") == true && !ack.getBoolean("accepted")) {
                    failedAction = action
                    val detail = if (next.getBoolean("unavailable") || !durable) connectionStatus() else text("checks.action_rejected")
                    if (durable && !next.getBoolean("unavailable")) setNotice(detail)
                    rememberDiagnostic(detail)
                } else if (action.isNotBlank() && durable && ack?.getBoolean("accepted") == true) {
                    failedAction = ""
                    setNotice(text("checks.action_accepted"), D.CYAN)
                }
            }
            val linkError = next?.getString("linkError").orEmpty()
            if (linkError.isNotEmpty()) {
                setNotice(text(linkError))
                rememberDiagnostic(text(linkError))
                PersonnelClient.sound(PersonnelClient.Cue.FAILURE)
            }
            if (previous.isNotBlank() && durable && (!previouslyDurable || previous != phase) && phase == CREDENTIAL_ISSUED)
                playCredential(false)
            val completedNow = previous.isNotBlank() && durable && (!previouslyDurable || previous != phase) && phase == COMPLETED
            if (completedNow) {
                startCompletion()
                if (page == Page.TRAINING) change(Page.ONBOARDING)
            }
            updateNav()
            rebuildContent(keepAnchor = page != Page.ONBOARDING || previous == phase)
            if (completedNow && page == Page.ONBOARDING) pane.jumpTo("completion.mark", padding = 0, immediate = true)
            if (awaitingInitialProfile && connected()) {
                awaitingInitialProfile = false
                val returning = phase == COMPLETED || (next?.getLong("completedAt") ?: 0L) > 0L
                if (page == Page.WELCOME) {
                    if (returning) change(Page.PROFILE)
                    else if (next?.getBoolean("legacy") == true || next?.getBoolean("deferred") == true ||
                        next?.let { it.getBoolean("welcomed") && it.getString("archiveState") != "created" } == true) leaveWelcome()
                }
            }
        }
        val timeout = if (recovering() || loadingArchive()) 30_000L else PersonnelClient.ONBOARDING_TIMEOUT
        if (initialWaitSince != 0L && !initialWaitExpired && pendingSince == 0L && D.now() - initialWaitSince > timeout) {
            initialWaitExpired = true
            rememberDiagnostic(text("checks.connection_failed"))
            rebuildContent()
            PersonnelClient.sound(PersonnelClient.Cue.FAILURE)
        }
        if (pendingSince != 0L && D.now() - pendingSince > timeout) {
            connectionFailed = pendingAction == "start" || pendingAction == "refresh"
            failedAction = pendingAction
            initialWaitSince = 0L
            pendingSince = 0L
            pendingAction = ""
            showNotice(text("sync_retry"))
            rememberDiagnostic(text("sync_retry"))
            PersonnelClient.sound(PersonnelClient.Cue.FAILURE)
        }
        if (page == Page.WELCOME && connected() && durable && focused == null &&
            (reduced || D.now() - welcomeStarted >= 5200L)) leaveWelcome()
        val now = D.now()
        if (credentialPlaying && (reduced || credentialLogo.progress(now) >= 1f)) {
            credentialPlaying = false
            if (page == Page.ONBOARDING) rebuildContent()
        }
        if (completionStarted != 0L && (reduced || now - completionStarted >= CEREMONY_DURATION)) stopCompletion()
        if (announcementCount != CultureClient.unreadAnnouncements()) updateNav()
    }

    private fun updateNav() {
        val lesson = if (phase == "TRAINING_IN_PROGRESS")
            text("training.nav", trainingCleared(), TrainingRuntime.steps.size) else text("page.training")
        trainingNav?.let { it.tooltip = Tooltip.create(lesson) }
        announcementCount = CultureClient.unreadAnnouncements()
        val services = if (announcementCount > 0) text("service.nav_unread", announcementCount) else text("page.services")
        serviceNav?.let { it.tooltip = Tooltip.create(services) }
    }

    private fun trainingCleared(): Int {
        val states = snapshot?.getCompound("training") ?: return 0
        return TrainingRuntime.steps.count { states.getString(it.id) in CLEARED_TRAINING }
    }

    private fun openSpecial(next: Page) { back = page; change(next) }

    private fun change(next: Page) {
        if (page == next) return
        val old = page
        val keyboard = focused != null && minecraft?.lastInputType?.isKeyboard == true
        rememberPage()
        page = next
        notice = null
        confirmReset = false
        rebuildWidgets()
        if (keyboard && focused == null) setInitialFocus(navigationButtons[next] ?: pane)
        if (pageMotion()) pageSlide.start(if (next.ordinal > old.ordinal) UiPageSlide.Direction.UP else UiPageSlide.Direction.DOWN,
            UiPageSlide.Motion.FLAT, 8, D.now(), UiPreferences.configured())
        if (next == Page.GROUP) PersonnelTraining.observe("organization_open")
        if (next == Page.PROFILE) PersonnelTraining.observe("terminal_profile")
        if (next == Page.SERVICES) PersonnelTraining.observe("organization_services")
        if (old == Page.PROFILE && next !in SPECIAL) PersonnelTraining.observe("terminal_switch")
    }

    override fun resize(client: Minecraft, width: Int, height: Int) {
        rememberPage()
        super.resize(client, width, height)
        navPlaced = false
    }

    private fun rememberPage() {
        if (!::pane.isInitialized) return
        reading[page] = pane.readingPosition()
        val target = if (observing) observationFocus else focused
        if (target == null) {
            if (observing) pageFocus.remove(page)
            return
        }
        val navigation = navigationButtons.entries.firstOrNull { it.value === target }?.key
        pageFocus[page] = when (target) {
            pane -> PageFocus(action = pane.focusedActionId())
            phasePane -> PageFocus(action = phasePane?.focusedActionId(), region = 1)
            engineeringPane -> PageFocus(action = engineeringPane?.focusedActionId(), region = 2)
            engineeringSearch -> PageFocus(region = 3)
            serviceSearch -> PageFocus(region = 4)
            else -> PageFocus(navigation, footer = footerButtons.indexOfFirst { it === target })
        }
    }

    private fun restorePageFocus() {
        val state = pageFocus[page] ?: return
        state.navigation?.let(navigationButtons::get)?.let { setInitialFocus(it); return }
        footerButtons.getOrNull(state.footer)?.takeIf { it.visible && it.active }?.let { setInitialFocus(it); return }
        if (state.region == 3) engineeringSearch?.let { setInitialFocus(it); return }
        if (state.region == 4) serviceSearch?.let { setInitialFocus(it); return }
        val target = when (state.region) {
            1 -> phasePane ?: pane
            2 -> engineeringPane ?: pane
            else -> pane
        }
        target.restoreActionFocus(state.action)
        setInitialFocus(target)
    }

    private fun rebuildContent(keepAnchor: Boolean = true) {
        if (!::pane.isInitialized) return
        updateStageAction()
        pane.textScale = controlScale()
        val engineeringRecords = if (page == Page.ENGINEERING) filteredEngineering() else emptyList()
        phasePane?.let { side ->
            side.replace(listOf(phaseRail(side, vertical = !condensedRail)), false)
        }
        pane.replace(buildList {
            if (page == Page.ONBOARDING && phasePane == null) add(phaseRail(pane, vertical = false))
            notice?.let { add(paragraph("notice", it, noticeInk)) }
            if (pendingSince != 0L) add(paragraph("waiting", text("syncing"), D.MUTED))
            if (!durable && page in setOf(Page.ONBOARDING, Page.PROFILE, Page.TRAINING, Page.CREDENTIAL)) {
                add(paragraph("archive.write_pending", text("checks.archive_write_pending"), D.ALERT))
                if (pendingSince == 0L && page != Page.ONBOARDING)
                    add(link("refresh", text("refresh"), primary = true) { request("refresh") })
                return@buildList
            }
            if (snapshot?.getBoolean("unavailable") == true && page !in SPECIAL && page != Page.SERVICES) {
                add(paragraph("error", connectionStatus(), connectionInk()))
                if (!recovering() && pendingSince == 0L && page != Page.ONBOARDING)
                    add(link("refresh", text("refresh")) { request("refresh") })
                return@buildList
            }
            when (page) {
                Page.WELCOME -> welcome(this)
                Page.GROUP -> group(this)
                Page.ONBOARDING -> onboarding(this)
                Page.PROFILE -> profile(this)
                Page.TRAINING -> training(this)
                Page.ENGINEERING -> engineering(this, engineeringRecords)
                Page.ENGINEERING_DETAIL -> engineeringDetails(this, pane, selectedRecord(PersonnelEngineering.records(snapshot)))
                Page.SERVICES -> services(this)
                Page.SETTINGS -> settings(this)
                Page.CREDENTIAL -> credentialDetails(this)
                Page.DIAGNOSTICS -> diagnostics(this)
                Page.DECLARATION -> acceptanceDeclaration(this)
            }
        }, keepAnchor)
        engineeringPane?.let { details ->
            details.replace(buildList { engineeringDetails(this, details, selectedRecord(engineeringRecords)) }, keepAnchor)
        }
    }

    private fun updateStageAction() {
        val widget = stageAction ?: return
        val pending = pendingSince != 0L
        val paused = snapshot?.getBoolean("paused") == true
        val action = when {
            !connected() || !durable || connectionFailed -> "refresh"
            phase in BEFORE_IDENTITY -> "start"
            phase == IDENTITY_REGISTERED -> "confirm"
            phase == "DECLARATION_CONFIRMED" -> "issue"
            phase == CREDENTIAL_ISSUED -> "initialize"
            phase == "TERMINAL_INITIALIZED" -> "train"
            phase == "TRAINING_IN_PROGRESS" -> "training"
            phase == COMPLETED -> "profile"
            else -> "refresh"
        }
        val label = when {
            pending -> text("terminal.action.waiting." + (pendingAction.takeIf { it in PHASE_REQUESTS } ?: "refresh"))
            recovering() || loadingArchive() -> text("checks.waiting")
            failedAction == action && !connectionFailed -> text("terminal.action.retry")
            action == "training" && paused -> text("terminal.action.training_paused")
            else -> text("terminal.action.$action")
        }
        widget.active = !pending && !recovering() && (!loadingArchive() || initialWaitExpired)
        widget.message = label
        widget.tooltip = Tooltip.create(label)
        primary = Control(label) {
            when (action) {
                "profile" -> change(Page.PROFILE)
                "training" -> change(Page.TRAINING)
                "train" -> {
                    request("train")
                    change(Page.TRAINING)
                }
                else -> request(action)
            }
        }
        skipCeremony?.visible = completionStarted != 0L && !reduced
    }

    private fun startCompletion(replay: Boolean = false) {
        if (replay && !reduced) PersonnelClient.sound(PersonnelClient.Cue.ONBOARDING_COMPLETE)
        completionStarted = if (reduced) 0L else D.now()
    }

    private fun stopCompletion() {
        completionStarted = 0L
        val skip = skipCeremony
        skip?.visible = false
        if (skip != null && focused === skip) setFocused(stageAction)
    }

    private fun welcome(rows: MutableList<ArchivePane.Block>) {
        if (!connected()) {
            rows += paragraph("identity.status", connectionStatus(), connectionInk())
            if (!recovering() && pendingSince == 0L) rows += link("refresh", text("refresh")) { request("refresh") }
            return
        }
        rows += paragraph("subtitle", text("welcome.subtitle"), D.CYAN, .12f)
        rows += paragraph("welcome", text("welcome.body"), revealAfter = .20f)
        rows += link("civilization.opening", brandText("opening.main")) {
            BrandOpeningScreen.onboarding(phase in BEFORE_IDENTITY)
        }
        val name = snapshot?.getString("name").orEmpty()
        if (name.isNotBlank() && CultureDisplayConfig.get().care())
            rows += paragraph("care", text("welcome.named", name), D.GOLD, .30f)
        rows += paragraph("identity.status", connectionStatus(), connectionInk(), .28f)
        val archive = when (snapshot?.getString("archiveState")) {
            "created" -> "checks.archive_created"
            "recovered" -> "checks.archive_recovered"
            else -> "checks.archive_ready"
        }
        if (durable) rows += paragraph("archive.status", text(archive), D.CYAN, .30f)
        val document = GuideDestination(GuideId("gt_shanhai", DECLARATION))
        val knowledge = GuideResources.library.canOpen(document)
        rows += paragraph("knowledge.status", text(if (knowledge) "checks.knowledge_ready" else "checks.knowledge_pending"),
            if (knowledge) D.CYAN else D.MUTED, .31f)
        val training = snapshot?.contains("courses", Tag.TAG_COMPOUND.toInt()) == true
        rows += paragraph("training.status", text(if (training) "checks.training_ready" else "checks.training_pending"),
            if (training) D.CYAN else D.MUTED, .31f)
    }

    private fun group(rows: MutableList<ArchivePane.Block>) {
        rows += paragraph("overview", text("group.overview"))
        rows += link("brand.atlas", brandText("atlas"), host = pane) { BrandAtlasScreen.open() }
        rows += link("values", text("group.values")) {
            if (openGuide(VALUES)) PersonnelTraining.observe("organization_values")
        }
        rows += heading("organization", text("group.organization"))
        rows += organization()
        groupSelection?.let { rows += paragraph("department.info", text("group." + it.id + ".body")) }
        rows += heading("projects", text("group.projects"))
        rows += project("star", "star_lifter", "research", BrandRegistry.STAR_HARVESTER)
        rows += project("guixu", "guixu", "mandate", BrandRegistry.GUIXU)
    }

    private fun organization(): ArchivePane.Block {
        val columns = if (pane.contentWidth < 320) 2 else 4
        val cell = pane.contentWidth / columns
        val actions = DEPARTMENTS.mapIndexed { index, department ->
            val label = department.brand?.label() ?: text("title")
            ArchivePane.Action(department.id, label, index % columns * cell, 24 + index / columns * 29, cell - 3, 23) {
                groupSelection = department.takeUnless { it == groupSelection }
                rebuildContent()
                if (groupSelection != null) PersonnelTraining.observe("organization_department")
            }.also { it.tooltip = true; it.cornerRadius = D.CONTROL_RADIUS }
        }
        return ArchivePane.Block("org", if (columns == 2) 83 else 54, actions) { g, x, y, mx, my, now ->
            val opacity = if (reduced) 1f else (.86 + .14 * sin(now / 800.0)).toFloat()
            val mid = x + pane.contentWidth / 2
            BrandClient.draw(g, BrandRegistry.GROUP, mid - 8f, y.toFloat(), 16f)
            g.fill(mid, y + 16, mid + 1, y + 22, D.alpha(D.CYAN, opacity))
            g.fill(x + cell / 2, y + 21, x + pane.contentWidth - cell / 2, y + 22, D.alpha(D.CYAN, opacity))
            actions.forEachIndexed { index, action ->
                val department = DEPARTMENTS[index]
                val rowX = x + action.left
                val rowY = y + action.top
                val brand = department.brand ?: BrandRegistry.GROUP
                val ink = brand.highlight or (0xff shl 24)
                pane.hover(action, g, x, y, mx, my, now, ink, selected = department == groupSelection,
                    drawLabel = false, flatChrome = false)
                BrandClient.draw(g, brand, rowX + 4f, rowY + 5f, 12f)
                D.label(g, font, action.label, rowX + 19, rowY + 8, action.width - 22, D.TEXT)
            }
        }
    }

    private fun project(key: String, document: String, anchor: String, brand: BrandRegistry.Brand): ArchivePane.Block {
        val label = text("group.project." + key)
        val visible = if (key == "star") values("qualifications").any { it.startsWith("research.") }
            else "guixu_engineering" in values("qualifications")
        if (visible)
            return link("project." + key, label) { openGuide(document, anchor) }
        val actions = if (key == "guixu") listOf(ArchivePane.Action("project.guixu", label, 0, 0, pane.contentWidth, 29) {
            PersonnelEasterEggs.tap("restricted")
            showNotice(text("group.restricted"))
        }.also { it.cornerRadius = D.CONTROL_RADIUS }) else emptyList()
        return ArchivePane.Block("project." + key, 35, actions) { g, x, y, mx, my, now ->
            D.box(g, x, y, pane.contentWidth, 29, D.WELL, D.LINE)
            actions.firstOrNull()?.let { pane.hover(it, g, x, y, mx, my, now, drawLabel = false) }
            BrandClient.drawMark(g, brand, x + 5f, y + 4f, 20f, 1f, .35f, BrandClient.Tone.MONO_LIGHT, false)
            D.label(g, font, label, x + 33, y + 4, pane.contentWidth - 37)
            D.label(g, font, text("group.restricted"), x + 33, y + 16, pane.contentWidth - 37, D.MUTED)
        }
    }

    private fun onboarding(rows: MutableList<ArchivePane.Block>) {
        val record = snapshot
        if (record == null) {
            rows += paragraph("identity.status", connectionStatus(), connectionInk())
            return
        }
        val stage = phaseStep().coerceAtMost(PHASES.lastIndex) + 1
        if (phase != COMPLETED) {
            rows += paragraph("phase.label", text("terminal.phase", stage, text("phase.label.$stage")), TERMINAL_CYAN)
            rows += paragraph("phase.title", text("terminal.stage.$stage"), TERMINAL_WHITE, size = 1.7f)
        }
        when (phase) {
            "", "UNREGISTERED", "WELCOME_PENDING" -> {
                rows += paragraph("identity.greeting", text("onboarding.greeting"), TERMINAL_WHITE)
                rows += identityCard(record)
                rows += paragraph("identity", text("onboarding.identity"))
                rows += identityChecks(record)
                if (CultureDisplayConfig.get().care()) rows += paragraph("identity.welcome", text("terminal.identity.greeting"))
                if (record.getBoolean("legacy")) rows += paragraph("legacy", text("legacy"), TERMINAL_MUTED)
                rows += link("identity.help", text("page.diagnostics")) { openSpecial(Page.DIAGNOSTICS) }
            }
            IDENTITY_REGISTERED -> {
                rows += paragraph("principle.summary", text("terminal.philosophy.summary"))
                rows += paragraph("principle.motto", text("terminal.philosophy.motto"), TERMINAL_GOLD, size = 1.18f)
                rows += paragraph("principle.titles", text("terminal.philosophy.titles"))
                rows += link("acceptance", text("terminal.declaration.read")) { openSpecial(Page.DECLARATION) }
                if (probe(Service.HISTORY) == Availability.READY) {
                    rows += lineage()
                    rows += paragraph("principle.history", text("terminal.philosophy.history"))
                    rows += link("philosophy.history", text("service.history")) { openService(Service.HISTORY) }
                }
                val declaration = GuideId("gt_shanhai", DECLARATION)
                if (GuideResources.library.canOpen(GuideDestination(declaration))) {
                    rows += heading("values", text("declaration"))
                    rows += modules(DECLARATION_TOPICS.map { (topic, _) ->
                        Module("declaration.$topic", text("onboarding.topic.$topic"), "ukn_document",
                            selected = declarationTheme == topic) {
                            declarationTheme = if (declarationTheme == topic) null else topic
                            rebuildContent()
                        }
                    })
                    DECLARATION_TOPICS.firstOrNull { it.first == declarationTheme }?.let { (topic, anchor) ->
                        rows += paragraph("declaration.topic.body", text("onboarding.topic.$topic.summary"), D.TEXT)
                        if (GuideResources.library.canOpen(GuideDestination(declaration, anchor))) {
                            rows += link("declaration.topic.read", text("onboarding.read_topic")) { openGuide(DECLARATION, anchor) }
                        }
                    }
                    rows += link("declaration", text("onboarding.read")) { openGuide(DECLARATION) }
                } else rows += paragraph("declaration.status", text("checks.knowledge_pending"), D.MUTED)
                rows += paragraph("declaration.scope", text("terminal.philosophy.scope"), TERMINAL_MUTED)
            }
            "DECLARATION_CONFIRMED" -> {
                rows += credentialPreview()
                rows += paragraph("credential", text("terminal.credential.promise"))
            }
            CREDENTIAL_ISSUED -> {
                rows += paragraph("signed.welcome", text("terminal.declaration.line.1"), TERMINAL_WHITE)
                rows += paragraph("signed.titles", text("terminal.declaration.line.3"), TERMINAL_GOLD)
                rows += paragraph("signed.receipt", text("terminal.credential.welcome"), TERMINAL_VERIFIED)
                rows += credential()
                if (credentialPlaying) rows += link("issue.skip", text("skip_show")) {
                    credentialLogo.skip()
                    credentialPlaying = false
                    rebuildContent()
                }
                rows += initializationChecks()
                rows += paragraph("terminal", text("onboarding.terminal"))
                if (CultureDisplayConfig.get().care()) rows += paragraph("terminal.care", text("terminal.initialization.care"))
                rows += link("diagnostics", text("page.diagnostics")) { openSpecial(Page.DIAGNOSTICS) }
            }
            "TERMINAL_INITIALIZED" -> {
                rows += paragraph("training.intro", text("onboarding.training_intro"))
                if (CultureDisplayConfig.get().care()) rows += paragraph("training.care", text("terminal.training.care"))
            }
            "TRAINING_IN_PROGRESS" -> {
                rows += paragraph("training.intro", text("onboarding.training_intro"))
                rows += paragraph("training.progress", text("training.nav", trainingCleared(), TrainingRuntime.steps.size), TERMINAL_CYAN)
                if (CultureDisplayConfig.get().care()) rows += paragraph("training.care", text("terminal.training.care"))
            }
            COMPLETED -> {
                rows += completionMark()
                rows += paragraph("completed.welcome", text("terminal.declaration.line.1"), TERMINAL_WHITE,
                    size = 1.7f, ceremonyAfter = 1000L)
                rows += paragraph("completed.titles.lead", text("terminal.ceremony.titles_lead"), TERMINAL_WHITE,
                    ceremonyAfter = 1600L)
                rows += paragraph("completed.titles", text("terminal.ceremony.titles"), TERMINAL_GOLD,
                    size = 1.62f, ceremonyAfter = 1710L)
                rows += paragraph("completed", text("terminal.ceremony.body"), TERMINAL_WHITE, ceremonyAfter = 2300L)
                rows += paragraph("completed.motto", text("terminal.ceremony.motto"), TERMINAL_GOLD, ceremonyAfter = 2480L)
                rows += modules(listOf(
                    Module("finish.declaration", text("terminal.declaration.read"), "ukn_document") { openSpecial(Page.DECLARATION) },
                    Module("finish.credential", text("profile.credential"), "certification_3") { openSpecial(Page.CREDENTIAL) },
                    Module("finish.observatory", PersonnelObservatory.text("enter"), "star_live") { enterObservation() },
                    Module("finish.repose", reposeText("entry"), "ukn_settings") { enterRepose() }
                ))
                if (signed()) rows += credential()
            }
        }
        rows += link("history.details", text("profile.history")) { openSpecial(Page.CREDENTIAL) }
        record.getList("honorArchive", Tag.TAG_COMPOUND.toInt()).let { honors ->
            val representative = (0 until honors.size).asSequence().map(honors::getCompound)
                .firstOrNull { it.getBoolean("representative") }
            if (representative != null) {
                rows += link("representative_honor", text("career.representative", personnelHonorName(representative))) {
                    openCareer(PersonnelCareerScreen.Page.HONORS)
                }
            }
        }
    }

    private fun acceptanceDeclaration(rows: MutableList<ArchivePane.Block>) {
        rows += paragraph("acceptance.title", text("terminal.declaration.title"), TERMINAL_GOLD, size = 1.58f)
        if (!signed()) rows += paragraph("acceptance.preview", text("terminal.declaration.preview"), TERMINAL_MUTED)
        rows += paragraph("acceptance.summary", text("terminal.declaration.summary"), TERMINAL_WHITE)
        rows += heading("acceptance.full", text("terminal.declaration.full"))
        for (line in 1..19) {
            val color = if (line == 1 || line == 3 || line == 19) TERMINAL_GOLD else TERMINAL_WHITE
            rows += paragraph("acceptance.line.$line", text("terminal.declaration.line.$line"), color)
        }
        if (GuideResources.library.canOpen(GuideDestination(GuideId("gt_shanhai", DECLARATION))))
            rows += link("acceptance.humanistic", text("declaration")) { openGuide(DECLARATION) }
    }

    private fun lineage() = ArchivePane.Block("philosophy.lineage", 45, emptyList()) { g, x, y, _, _, now ->
        val brands = listOf(BrandRegistry.BLUE_STAR, BrandRegistry.COMMUNITY, BrandRegistry.GROUP)
        val opacity = if (reduced || stageStarted == 0L) 1f else eased(now - stageStarted, 0L, 420L)
        val w = pane.contentWidth
        val spacing = (w / 5).coerceIn(38, 86)
        val start = x + w / 2 - spacing
        g.fill(start, y + 20, start + spacing * 2, y + 21, D.alpha(TERMINAL_CYAN, opacity * .34f))
        brands.forEachIndexed { index, brand ->
            val cx = start + spacing * index
            D.box(g, cx - 17, y + 3, 34, 34, TERMINAL_SPACE, 0, 5f)
            BrandClient.drawMark(g, brand, cx - 14f, y + 6f, 28f, opacity, .95f, BrandClient.Tone.MONO_LIGHT, false)
        }
    }

    private fun identityCard(record: CompoundTag): ArchivePane.Block {
        val name = record.getString("name").ifBlank { minecraft?.player?.gameProfile?.name.orEmpty() }
        val account = text("profile.account", name.ifBlank { text("engineering.unknown").string })
        val origin = record.getString("entryKind").takeIf(String::isNotBlank)?.let { text("profile.origin.$it") }
        val world = minecraft?.singleplayerServer?.worldData?.levelName ?: minecraft?.currentServer?.name
        val source = world?.takeIf(String::isNotBlank)?.let { text("terminal.identity.world", it) }
        return ArchivePane.Block("identity.card", 72, emptyList()) { g, x, y, _, _, now ->
            val w = pane.contentWidth
            val scanning = pendingAction == "start" && pendingSince != 0L && !reduced
            val opened = if (reduced || stageStarted == 0L) 1f else eased(now - stageStarted, 0L, 280L)
            observatory.glass.panel(g, x, y, w, 64, Material.FLOATING_GLASS, .32f * (1f - opened))
            minecraft?.player?.takeIf { w >= 66 }?.let {
                PlayerFaceRenderer.draw(g, it.skinTextureLocation, x + 10, y + 14, 32)
                if (scanning) {
                    val scan = y + 14 + ((now - pendingSince) % 1050L * 31 / 1050L).toInt()
                    g.fill(x + 10, scan, x + 42, scan + 1, D.alpha(TERMINAL_CYAN, .58f))
                }
            }
            val labelX = if (w >= 66) 51 else 6
            D.label(g, font, account, x + labelX, y + 10, w - labelX - 6, TERMINAL_WHITE, controlScale())
            if (origin != null) D.label(g, font, origin, x + labelX, y + 29, w - labelX - 6, TERMINAL_MUTED)
            if (source != null) D.label(g, font, source, x + labelX, y + 45, w - labelX - 6, TERMINAL_MUTED)
        }
    }

    private fun identityChecks(record: CompoundTag): ArchivePane.Block {
        val verified = record.getBoolean("identityVerified")
        val worldKnown = record.getString("worldId").isNotEmpty()
        val archiveStatus = record.getString("archiveState")
        val knownArchive = archiveStatus in setOf("created", "recovered", "loaded") && durable
        val checks = listOf(
            text(if (verified) "terminal.identity.account_ok" else "terminal.identity.account_pending") to verified,
            text(if (worldKnown) "terminal.identity.world_ok" else "terminal.identity.world_pending") to worldKnown,
            text(when {
                !durable -> "checks.archive_write_pending"
                archiveStatus == "created" -> "checks.archive_created"
                archiveStatus == "recovered" -> "checks.archive_recovered"
                archiveStatus == "loaded" -> "checks.archive_ready"
                else -> "terminal.identity.archive_pending"
            }) to knownArchive
        )
        val cellWidth = checks.maxOf { font.width(it.first) } + 17
        val columns = (pane.contentWidth / cellWidth).coerceIn(1, checks.size)
        val w = pane.contentWidth / columns
        return ArchivePane.Block("identity.checks", (checks.size + columns - 1) / columns * 17 + 6, emptyList()) {
                g, x, y, _, _, _ ->
            checks.forEachIndexed { index, (label, confirmed) ->
                val dx = x + (index % columns) * w
                val dy = y + (index / columns) * 17
                g.fill(dx, dy + 5, dx + 3, dy + 8, if (confirmed) TERMINAL_VERIFIED else TERMINAL_MUTED)
                D.label(g, font, label, dx + 8, dy + 2, w - 10, TERMINAL_WHITE)
            }
        }
    }

    private fun credentialPreview(): ArchivePane.Block {
        val title = text("profile.credential")
        val status = text(if (pendingAction == "issue") "onboarding.issue_pending" else "profile.credential_pending")
        return ArchivePane.Block("credential.preview", 81, emptyList()) { g, x, y, _, _, now ->
            val w = pane.contentWidth
            observatory.glass.panel(g, x, y, w, 73, Material.CREDENTIAL_ALLOY, -.45f)
            val trace = if (pendingAction == "issue" && !reduced) ((now - pendingSince) % 1200L) / 1200f else 1f
            val seal = if (trace < 1f) 100 else 78
            if (w >= 170) StellarResearchVectors.seal(g, x + w - 38.0, y + 36.0, 50.0, trace.toDouble(), seal)
            D.label(g, font, title, x + 10, y + 13, w - if (w >= 170) 78 else 20, TERMINAL_GOLD, controlScale())
            D.label(g, font, status, x + 10, y + 38, w - if (w >= 170) 78 else 20, TERMINAL_WHITE)
        }
    }

    private fun initializationChecks(): List<ArchivePane.Block> {
        fun status(ready: Boolean) = if (ready) null else text("service.status.unavailable")
        val research = probe(Service.RESEARCH)
        val checks = listOf(
            Module("init.profile", text("page.profile"), "ukn_document", status(connected() && durable)),
            Module("init.nexus", text("service.nexus"), "ukn_workspace", status(probe(Service.NEXUS) == Availability.READY)),
            Module("init.research", text("service.research"), "star_live",
                if (research == Availability.READY) null else serviceStatus(Service.RESEARCH, research)),
            Module("init.training", text("page.training"), "ukn_process", status(snapshot?.contains("courses", Tag.TAG_COMPOUND.toInt()) == true)),
            Module("init.engineering", text("page.engineering"), "certification_1", status(connected() && durable)),
            Module("init.observatory", PersonnelObservatory.text("title"), "star_live"),
            Module("init.terminal", text("page.services"), "ukn_settings"),
            Module("init.repose", reposeText("entry"), "ukn_workspace")
        )
        val ready = checks.count { it.status == null }
        val summary = text("observatory.checks_ready", ready, checks.size)
        return listOf(paragraph("init.summary", summary, if (ready == checks.size) D.TEAL else D.BODY)) + modules(checks)
    }

    private fun completionMark(): ArchivePane.Block =
        ArchivePane.Block("completion.mark", 84, emptyList()) { g, x, y, _, _, now ->
            val cx = x + pane.contentWidth / 2.0
            val shown = completionOpacity(now, 400L, 600L)
            if (shown > .01f) {
                StellarResearchVectors.seal(g, cx, y + 42.0, 76.0, shown.toDouble(), (132 * shown).toInt())
                BrandClient.drawMark(g, BrandRegistry.GROUP, (cx - 25).toFloat(), y + 17f, 50f, shown, shown,
                    BrandClient.Tone.MONO_LIGHT, false)
            }
        }

    private fun phaseStep(): Int {
        val visiblePhase = if (durable) phase else confirmedPhase ?: when (phase) {
            CREDENTIAL_ISSUED -> "DECLARATION_CONFIRMED"
            COMPLETED -> "TRAINING_IN_PROGRESS"
            else -> phase
        }
        return when (visiblePhase) {
            IDENTITY_REGISTERED -> 1
            "DECLARATION_CONFIRMED" -> 2
            CREDENTIAL_ISSUED -> 3
            "TERMINAL_INITIALIZED" -> 4
            "TRAINING_IN_PROGRESS" -> 4
            COMPLETED -> 6
            else -> 0
        }
    }

    private fun phaseRail(host: ArchivePane, vertical: Boolean): ArchivePane.Block {
        val stage = phaseStep()
        val receipts = snapshot?.getCompound("history")
        val labels = PHASES.indices.map { text("phase.label." + (it + 1)) }
        val scale = controlScale()
        val columns = if (vertical) 1 else PHASES.size
        val cell = host.contentWidth / columns
        val offset = if (vertical) 34 else 0
        val pitch = if (vertical) ((host.height - offset - 14) / PHASES.size).coerceIn(24, 34) else 18
        val railState = text(when {
            pendingSince != 0L -> "terminal.rail.processing"
            failedAction.isNotBlank() || initialWaitExpired -> "terminal.rail.retry"
            !connected() || !durable -> "terminal.rail.unavailable"
            stage == PHASES.size -> "terminal.rail.complete"
            phase == "TRAINING_IN_PROGRESS" && snapshot?.getBoolean("paused") == true -> "terminal.rail.paused"
            else -> "terminal.rail.waiting"
        })
        val rows = PHASES.mapIndexed { index, (_, receipt) ->
            val recorded = receipts?.getLong(receipt) ?: 0L
            if (!durable || index >= stage || recorded <= 0) return@mapIndexed null
            ArchivePane.Action("phase.$index", labels[index], index % columns * cell, offset + index / columns * pitch,
                (cell - 2).coerceAtLeast(1), pitch - 1) {
                openSpecial(Page.CREDENTIAL)
                pane.jumpTo("history.$receipt", immediate = true)
            }.also {
                it.cornerRadius = D.CONTROL_RADIUS
                it.hint = text("profile.history_row", text("stage." + receipt.lowercase(Locale.ROOT)), date(recorded))
            }
        }
        return ArchivePane.Block("phase", offset + (PHASES.size + columns - 1) / columns * pitch + 2, rows.filterNotNull()) {
                g, x, y, mx, my, now ->
            val target = stage.coerceAtMost(PHASES.lastIndex).toFloat()
            if (reduced) railProgress.snap(target)
            else {
                if (railProgress.target() != target) railProgress.setTarget(target, now)
                railProgress.update(now)
            }
            if (vertical) {
                D.label(g, font, text("terminal.rail.count", stage, PHASES.size), x + 3, y + 2, host.contentWidth - 6, TERMINAL_WHITE)
                D.label(g, font, railState, x + 3, y + 16, host.contentWidth - 6, TERMINAL_MUTED)
                val lineTop = y + offset + 8
                val lineBottom = lineTop + PHASES.lastIndex * pitch
                g.fill(x + 11, lineTop, x + 12, lineBottom, 0xff345064.toInt())
                val end = lineTop + (railProgress.value().coerceIn(0f, PHASES.lastIndex.toFloat()) * pitch).roundToInt()
                if (end > lineTop) g.fill(x + 11, lineTop, x + 12, end, TERMINAL_CYAN)
            }
            PHASES.forEachIndexed { index, _ ->
                val dx = x + index % columns * cell
                val dy = y + offset + index / columns * pitch
                val active = index == stage
                val completed = index < stage
                val ink = when {
                    completed -> TERMINAL_VERIFIED
                    active && (failedAction.isNotBlank() || initialWaitExpired) -> TERMINAL_ANOMALY
                    active && pendingSince != 0L -> TERMINAL_AMBER
                    active -> TERMINAL_CYAN
                    else -> TERMINAL_MUTED
                }
                val action = rows[index]
                if (active) D.box(g, dx, dy, cell - 2, pitch - 1, D.alpha(ink, .20f), D.alpha(ink, .55f), 4f)
                if (action != null) host.hover(action, g, x, y, mx, my, now, ink, drawLabel = false)
                val cx = dx + if (vertical) 11 else cell / 2
                val cy = dy + 8
                if (vertical || completed) {
                    D.box(g, cx - 4, cy - 4, 9, 9, if (active || completed) ink else TERMINAL_SPACE, ink, 4.5f)
                    if (completed) {
                        g.fill(cx - 2, cy, cx, cy + 1, TERMINAL_SPACE)
                        g.fill(cx, cy - 1, cx + 3, cy, TERMINAL_SPACE)
                    }
                }
                if (vertical) {
                    D.label(g, font, labels[index], dx + 23, dy + 4, cell - 26, ink, scale)
                } else if (!completed) {
                    val numeral = Component.literal((index + 1).toString())
                    D.label(g, font, numeral, cx - font.width(numeral) / 2, cy - 3, cell / 2, ink)
                }
            }
        }
    }

    private fun profile(rows: MutableList<ArchivePane.Block>) {
        val record = snapshot
        if (record == null) { rows += skeleton(); return }
        if (record.getString("employeeId").isBlank()) {
            rows += credentialPreview()
            rows += paragraph("empty", text("profile.pending"))
            rows += link("onboarding", text("page.onboarding")) { change(Page.ONBOARDING) }
            return
        }
        val first = record.getLong("firstEntry")
        val summary = listOfNotNull(
            PersonnelObservatory.text("profile_growth"),
            text("training.nav", trainingCleared(), TrainingRuntime.steps.size),
            first.takeIf { it > 0 }?.let { text("profile.date", date(it)) }
        )
        val actions = mutableListOf<Module>()
        val split = signed() && pane.contentWidth >= 470
        if (signed()) {
            rows += credential(if (split) summary else emptyList())
            actions += Module("flip", text(if (profileBack) "profile.front" else "profile.details"), "ukn_document") {
                profileBack = !profileBack
                rebuildContent()
                if (profileBack) PersonnelTraining.observe("organization_credential")
            }
            actions += Module("credential.fullscreen", text("profile.fullscreen"), "certification_1") { openSpecial(Page.CREDENTIAL) }
            actions += Module("replay", text("profile.replay"), "star_live") { playCredential() }
        } else {
            rows += credentialPreview()
            rows += link("profile.issue", text("page.onboarding"), primary = true) { change(Page.ONBOARDING) }
        }
        if (!split) summary.forEachIndexed { index, label ->
            rows += paragraph("profile.summary.$index", label, if (index == 0) D.CYAN else D.BODY)
        }
        actions += Module("alias", text("profile.alias"), "ukn_settings", run = if (canRequest()) ({
            minecraft?.let { KnowledgeScreens.open(it, PersonnelAliasScreen(record.getString("alias")) { value -> request("alias", value) }) }
        }) else null)
        rows += modules(actions, if (pane.contentWidth >= 570) 4 else if (pane.contentWidth >= 360) 2 else 1)
        if (phase == COMPLETED && durable) {
            rows += link("completion.replay", text("terminal.ceremony.replay")) {
                startCompletion(replay = true)
                change(Page.ONBOARDING)
                pane.jumpTo("completion.mark", immediate = true)
            }
        }
        rows += link("acceptance", text("terminal.declaration.read")) { openSpecial(Page.DECLARATION) }
        val recent = PersonnelEngineering.records(snapshot)
            .filter { it.at > 0 && it.event != null && it.category != PersonnelEngineering.Category.HONOR }
            .take(2)
        if (recent.isNotEmpty()) {
            rows += heading("profile.recent_engineering", PersonnelObservatory.text("recent_engineering"))
            recent.forEach { record ->
                rows += link("profile.recent.${record.id}", PersonnelEngineering.name(record)) {
                    engineeringSelection = record.id
                    openSpecial(Page.ENGINEERING_DETAIL)
                }
            }
        }
        rows += modules(careerModules() + listOf(
            Module("career.engineering", text("page.engineering"), "star_live") { change(Page.ENGINEERING) },
            serviceModule(Service.NOTES)
        ))
        rows += history()
        val promotions = record.getList("promotions", Tag.TAG_COMPOUND.toInt())
        if (promotions.isNotEmpty()) {
            rows += heading("promotions", text("profile.promotions"))
            for (index in promotions.size - 1 downTo 0) {
                val entry = promotions.getCompound(index)
                rows += paragraph("promotion." + index, text("profile.promotion", rank(entry.getString("rank")), date(entry.getLong("at"))))
            }
        }
    }

    private fun credential(aside: List<Component> = emptyList()): ArchivePane.Block {
        val record = requireNotNull(snapshot)
        val expanded = page == Page.CREDENTIAL
        val cardHeight = if (expanded) 116 else 92
        val cardWidth = if (aside.isEmpty()) pane.contentWidth else (pane.contentWidth * .60f).roundToInt()
        val action = if (expanded) {
            ArchivePane.Action("credential.mark", text("profile.mark"), 6, 6, 37, 37) {
                PersonnelEasterEggs.tap("credential")
            }.also { it.cornerRadius = D.CONTROL_RADIUS }
        } else {
            ArchivePane.Action("credential.open", text("profile.fullscreen"), 0, 0, cardWidth, cardHeight) {
                PersonnelClient.sound(PersonnelClient.Cue.OPEN)
                openSpecial(Page.CREDENTIAL)
            }.also { it.cornerRadius = 6f; it.tooltip = true }
        }
        val name = Component.literal(record.getString("alias").ifBlank { record.getString("name") })
        val employeeId = record.getString("employeeId")
        val title = text("profile.credential")
        val identifier = Component.literal(if (expanded || employeeId.length <= 16) employeeId
            else employeeId.take(8) + "…" + employeeId.takeLast(5))
        val department = department(record.getString("department"))
        val rank = rank(record.getString("rank"))
        val issued = record.getCompound("history").getLong(CREDENTIAL_ISSUED)
        val signature = if (issued > 0L) text("profile.issued", date(issued)) else rank
        val showingOrbits = cardWidth >= 205
        val glyph = PHASES[employeeId.hashCode().ushr(1) % PHASES.size].first
        return ArchivePane.Block("credential", cardHeight + 8, listOf(action)) { g, x, y, mx, my, now ->
            val sideTint = palette()
            val geometry = StellarSceneGlass.Geometry(x, y, cardWidth, cardHeight, 6f)
            val inside = pane.isMouseOver(mx.toDouble(), my.toDouble()) && geometry.contains(mx.toDouble(), my.toDouble())
            val focused = pane.isActionFocused(action)
            val highContrast = UiPreferences.configured().highContrast()
            val shiftX = if (inside && !reduced) ((mx - x) * 6f / cardWidth - 3f) else 0f
            val shiftY = if (inside && !reduced) ((my - y) * 4f / cardHeight - 2f) else 0f
            observatory.glass.panel(g, geometry, Material.CREDENTIAL_ALLOY, if (inside && !highContrast) .20f else 0f)
            geometry.border(g, .8f, D.alpha(D.GOLD, if (focused && !expanded || inside) .97f else .51f))
            if (cardWidth >= 30 && !highContrast)
                g.fillGradient(x + 6, y + 4, x + cardWidth - 6, y + cardHeight - 4, D.alpha(sideTint, .14f), 0)
            val seal = if (reduced) 1f else credentialLogo.progress(now)
            if (showingOrbits) {
                val size = cardHeight - 18.0
                val cx = x + cardWidth - size / 2 - 10 + shiftX
                val cy = y + cardHeight / 2.0 + shiftY
                StellarResearchVectors.seal(g, cx, cy, size, seal.toDouble(), if (inside) 160 else 105)
                val markOpacity = if (reduced || !inside) 112 else (115 + 24 * sin(now / 580.0)).toInt()
                StellarResearchVectors.iconPath(g, glyph, cx - 8.0, cy - 8.0, 16.0, markOpacity, seal.toDouble())
            }
            val textLeft = x + 49
            val textWidth = cardWidth - if (showingOrbits) cardHeight + 44 else 55
            D.label(g, font, title, textLeft, y + 10, textWidth, sideTint)
            D.label(g, font, if (profileBack) department else name, textLeft, y + 27, textWidth, D.TEXT, 1.25f)
            D.label(g, font, if (profileBack) rank else identifier, textLeft, y + 45, textWidth,
                if (highContrast) D.TEXT else D.MUTED)
            if (!profileBack) D.label(g, font, text("terminal.ceremony.titles"), textLeft, y + 59,
                textWidth, TERMINAL_GOLD)
            D.label(g, font, signature, textLeft, y + cardHeight - 20, textWidth, D.TEXT)
            if (cardWidth >= 30 && seal < 1f) {
                val line = y + 5 + (seal * (cardHeight - 10)).toInt()
                g.fill(x + 6, line, x + cardWidth - 6, line + 1, D.alpha(sideTint, .58f))
            }
            if (cardWidth >= 49) {
                minecraft?.player?.let { PlayerFaceRenderer.draw(g, it.skinTextureLocation, x + 11, y + 47, 24) }
                BrandClient.drawAnimated(g, BrandRegistry.GROUP, x + 8f, y + 7f, 31f, seal, 1f)
            }
            if (expanded && focused) {
                StellarSceneGlass.Geometry(x + action.left, y + action.top, action.width, action.height, action.cornerRadius)
                    .outline(g, .5f, .85f, sideTint)
            }
            if (aside.isNotEmpty()) {
                val left = x + cardWidth + 10
                val w = pane.contentWidth - cardWidth - 10
                D.box(g, left, y, w, cardHeight, D.HEADER, D.LINE, 6f)
                aside.forEachIndexed { index, value ->
                    D.label(g, font, value, left + 10, y + 12 + index * 23, w - 20,
                        if (index == 0) D.CYAN else D.TEXT, controlScale())
                }
            }
        }
    }

    private fun signed() = phaseStep() >= 3

    private fun credentialDetails(rows: MutableList<ArchivePane.Block>) {
        val record = snapshot ?: return
        val id = record.getString("employeeId")
        if (signed()) rows += credential()
        if (signed()) rows += link("credential.flip", text(if (profileBack) "profile.front" else "profile.details")) {
            profileBack = !profileBack
            rebuildContent()
        }
        if (id.isNotBlank()) {
            rows += paragraph("credential.id", text("profile.number", id))
            rows += link("credential.copy", text("profile.copy")) {
                minecraft?.keyboardHandler?.clipboard = id
                showNotice(text("profile.copied"), D.CYAN)
            }
        }
        rows += paragraph("credential.group", text("header.group"))
        if (signed()) {
            rows += paragraph("credential.member", text("terminal.ceremony.titles"), TERMINAL_GOLD)
            rows += paragraph("credential.status", text("terminal.credential.recorded"), TERMINAL_VERIFIED)
            record.getCompound("history").getLong(CREDENTIAL_ISSUED).takeIf { it > 0L }?.let {
                rows += paragraph("credential.issued", text("profile.issued", date(it)))
            }
        }
        rows += paragraph("credential.name", text("profile.account", record.getString("name")))
        record.getString("entryKind").takeIf(String::isNotBlank)?.let {
            rows += paragraph("credential.origin", text("profile.origin.$it"))
        }
        record.getString("worldId").takeIf(String::isNotBlank)?.let {
            rows += paragraph("credential.world", text("profile.world", it))
        }
        rows += paragraph("credential.department", department(record.getString("department")))
        rows += paragraph("credential.rank", rank(record.getString("rank")))
        if (record.getLong("firstEntry") > 0) rows += paragraph("credential.first", text("profile.date", date(record.getLong("firstEntry"))))
        if (record.contains("profileVersion")) rows += paragraph("credential.version", text("profile.version", record.getInt("profileVersion")))
        if (phase.isNotBlank()) rows += paragraph("credential.phase", text("stage." + phase.lowercase(Locale.ROOT)))
        rows += paragraph("credential.training", text("training.nav", trainingCleared(), TrainingRuntime.steps.size))
        rows += history()
    }

    private fun playCredential(sound: Boolean = true) {
        credentialLogo.play(D.now(), BrandPlayback.Motion.STATIC, 0f)
        credentialLogo.play(D.now(), ceremonyMotion())
        credentialPlaying = !reduced
        if (sound) PersonnelClient.sound(PersonnelClient.Cue.CREDENTIAL)
    }

    private fun ceremonyMotion() = when {
        reduced -> BrandPlayback.Motion.STATIC
        ShanhaiUiClientConfig.knowledgeMotion() == ShanhaiUiClientConfig.KnowledgeMotion.BALANCED -> BrandPlayback.Motion.SHORT
        else -> BrandPlayback.Motion.FULL
    }

    private fun history(): List<ArchivePane.Block> {
        val entries = snapshot?.getCompound("history") ?: return emptyList()
        if (entries.isEmpty) return emptyList()
        return listOf(heading("history", text("profile.history"))) + entries.allKeys.filter { entries.getLong(it) > 0L }
            .sortedBy(entries::getLong).map { key ->
            paragraph("history." + key, text("profile.history_row", text("stage." + key.lowercase(Locale.ROOT)), date(entries.getLong(key))))
        }
    }

    private fun training(rows: MutableList<ArchivePane.Block>) {
        val record = snapshot
        if (record == null) rows += paragraph("training.connection", connectionStatus(), connectionInk())
        if (phase !in listOf("TERMINAL_INITIALIZED", "TRAINING_IN_PROGRESS", COMPLETED) || record == null) {
            rows += paragraph("training.locked", text("training.locked"))
            rows += link("training.initialize", text("page.onboarding"), primary = true) { change(Page.ONBOARDING) }
            rows += heading("training.preview", text("training.preview"))
            for (step in TrainingRuntime.steps) rows += paragraph("preview." + step.id, PersonnelTraining.stepLabel(step.id))
            return
        }
        val courses = record.getCompound("courses")
        if (courses.contains("catalog", Tag.TAG_LIST.toInt())) {
            rows += link("training.catalog", text("career.training")) { openCareer(PersonnelCareerScreen.Page.TRAINING) }
        }
        val state = record.getCompound("training")
        if (phase == "TERMINAL_INITIALIZED") rows += link("train", text("onboarding.train")) { request("train") }
        if (phase == "TRAINING_IN_PROGRESS") {
            val paused = record.getBoolean("paused")
            PersonnelTraining.onboardingNext(record)?.let { id ->
                rows += heading("next", text("training.current"))
                rows += paragraph("next.goal", PersonnelTraining.stepLabel(id), D.CYAN)
            }
            rows += link("pause", text(if (paused) "training.resume" else "training.pause")) { request(if (paused) "resume" else "pause") }
            PersonnelTraining.onboardingNext(record)?.let { step ->
                rows += link("skip", text("training.skip")) { request("skip", value = step) }
            }
            rows += link("skip_all", text("training.skip_all")) { request("skip_all") }
        }
        if (phase != "TERMINAL_INITIALIZED") {
            rows += link("reset", text(if (confirmReset) "training.reset_confirm" else "training.reset")) {
                if (confirmReset) { confirmReset = false; request("reset") }
                else { confirmReset = true; rebuildContent() }
            }
            if (confirmReset) rows += paragraph("reset.note", text("training.reset_note"), D.GOLD)
        }
        rows += modules(listOf(
            Module("practice.knowledge", text("service.nexus"), "ukn_workspace", run = if (PersonnelTraining.knowledgeAvailable()) ({
                if (!PersonnelTraining.openKnowledge()) showNotice(text("guide_unavailable"))
            }) else null),
            serviceModule(Service.RESEARCH), serviceModule(Service.RECIPES),
            Module("practice.structure", text("service.structure"), "orthographic",
                run = if (PersonnelTraining.structurePreviewAvailable()) ({
                    if (!PersonnelTraining.openStructurePreview()) showNotice(text("guide_unavailable"))
                }) else null)
        ))
        for (step in TrainingRuntime.steps) {
            val id = step.id
            val status = state.getString(id).ifBlank { "pending" }.lowercase(Locale.ROOT)
            rows += paragraph(id, PersonnelTraining.stepLabel(id), D.TEXT)
            rows += paragraph(id + ".state", text("training.status." + status), if (status == "passed") D.CYAN else D.MUTED)
            val reason = record.getCompound("retries").getCompound(id).getString("reason")
            if (status == "failed" && reason.isNotBlank()) {
                rows += paragraph(id + ".reason", text("training.failure." + reason), D.ALERT)
            }
        }
    }

    private fun engineering(rows: MutableList<ArchivePane.Block>, records: List<PersonnelEngineering.Record>) {
        val filters = listOf(null) + PersonnelEngineering.Category.entries
        rows += modules(filters.map { category ->
            val key = category?.key ?: "filter_all"
            Module("engineering.filter.$key", text("engineering.$key"), category?.icon ?: "ukn_workspace",
                selected = category == engineeringFilter) {
                engineeringFilter = category
                rebuildContent(false)
            }
        }, columns = if (pane.contentWidth >= 510) 5 else if (pane.contentWidth >= 270) 3 else 2)
        val selected = selectedRecord(records)
        if (records.isEmpty()) rows += paragraph("engineering.empty", text("engineering.empty"), D.MUTED)
        for (record in records) {
            val name = PersonnelEngineering.name(record)
            val subtitle = text("engineering.timeline_row", engineeringDate(record.at), engineeringScope(record))
            val action = ArchivePane.Action(record.id, name, 0, 0, pane.contentWidth, 34) {
                engineeringSelection = record.id
                if (engineeringPane == null) openSpecial(Page.ENGINEERING_DETAIL) else rebuildContent()
            }.also { it.cornerRadius = D.CONTROL_RADIUS; it.hint = name }
            rows += ArchivePane.Block(record.id, 39, listOf(action)) { g, x, y, mx, my, now ->
                pane.hover(action, g, x, y, mx, my, now, selected = selected == record, drawLabel = false)
                g.fill(x + 12, y + 27, x + 13, y + 39, D.LINE)
                StellarResearchVectors.icon(g, record.category.icon, x + 5.0, y + 9.0, 15.0)
                D.label(g, font, name, x + 26, y + 5, pane.contentWidth - 31, D.TEXT, controlScale())
                D.label(g, font, subtitle, x + 26, y + 20, pane.contentWidth - 31, D.BODY)
            }
        }
        rows += modules(listOf(
            Module("career.chronicle", text("career.chronicle"), "ukn_document") { openCareer(PersonnelCareerScreen.Page.CHRONICLE) },
            Module("career.honors", text("career.honors"), "certification_4") { openCareer(PersonnelCareerScreen.Page.HONORS) }
        ))
        if (nearStellarTerminal()) rows += link("field_archive", text("service.engineering")) { stellarLink("archive") }
    }

    private fun filteredEngineering(): List<PersonnelEngineering.Record> {
        val query = engineeringQuery.trim().lowercase(Locale.ROOT)
        return PersonnelEngineering.records(snapshot).filter { record ->
            (engineeringFilter == null || record.category == engineeringFilter) &&
                (query.isEmpty() || listOf(PersonnelEngineering.name(record), engineeringScope(record), engineeringDate(record.at),
                    Component.literal(record.subject), Component.literal(record.event?.getString("project").orEmpty()))
                    .any { query in it.string.lowercase(Locale.ROOT) })
        }
    }

    private fun selectedRecord(records: List<PersonnelEngineering.Record>) =
        records.firstOrNull { it.id == engineeringSelection } ?: records.firstOrNull().takeIf { page == Page.ENGINEERING }

    private fun engineeringDate(at: Long) = if (at > 0) Component.literal(date(at)) else text("engineering.unknown_time")

    private fun engineeringScope(record: PersonnelEngineering.Record): Component = when {
        record.siteHistory -> text("engineering.scope_site")
        record.historical -> careerText("evidence.historical")
        record.event == null -> text("engineering.scope_archive")
        else -> {
            val role = record.event.getString("role").ifBlank { "unknown" }
            Component.translatableWithFallback("gt_shanhai.personnel.career.role.$role", careerText("role.unknown").string)
        }
    }

    private fun engineeringDetails(rows: MutableList<ArchivePane.Block>, host: ArchivePane, record: PersonnelEngineering.Record?) {
        rows += heading("engineering.detail", text("engineering.detail"), host)
        if (record == null) {
            rows += paragraph("engineering.empty", text("engineering.empty"), host = host)
            return
        }
        rows += paragraph("engineering.name", PersonnelEngineering.name(record), D.TEXT, host = host)
        rows += paragraph("engineering.scope", text("engineering.scope", engineeringScope(record)), host = host)
        rows += paragraph("engineering.time", text("engineering.time", engineeringDate(record.at)), host = host)
        val event = record.event
        val source = event?.getString("source").orEmpty()
        rows += paragraph("engineering.source", careerText("source", when {
            source.isNotBlank() -> Component.translatableWithFallback("gt_shanhai.personnel.engineering.source.$source", source)
            record.siteHistory -> text("engineering.source.site")
            else -> text("engineering.unknown")
        }), host = host)
        val evidence = event?.getString("evidence").orEmpty()
        rows += paragraph("engineering.state", text("engineering.state", when {
            record.siteHistory || record.historical -> text("engineering.historical_state")
            evidence.isNotBlank() -> careerText("evidence.$evidence")
            else -> text("engineering.unknown")
        }), host = host)
        val proof = event?.getString("id").orEmpty()
        rows += paragraph("engineering.proof", careerText("proof",
            if (proof.isBlank()) text("engineering.unknown") else Component.literal(proof)), host = host)
        event?.getString("project")?.takeIf(String::isNotBlank)?.let {
            rows += paragraph("engineering.project", careerText("project", Component.literal(it)), host = host)
        }
        val node = record.stellarNode
        if (node != null && record.category == PersonnelEngineering.Category.CERTIFICATION) {
            PersonnelEngineering.certificationKind(node)?.let { kind ->
                rows += paragraph("engineering.description",
                    Component.translatable("gt_shanhai.star_lifter.terminal.evolution.cert.impact.$kind"), host = host)
            }
        }
        val guide = when {
            source == "guixu" || record.subject.contains("guixu") -> "guixu"
            node != null || source == "starlifter" || record.subject.contains("stellar") || record.subject.contains("star_lifter") -> "star_lifter"
            else -> null
        }
        if (guide != null && GuideResources.library.canOpen(GuideDestination(GuideId("gt_shanhai", guide)))) {
            rows += link("engineering.knowledge", careerText("knowledge_link"), host = host) { openGuide(guide) }
        }
        if (node != null && nearStellarTerminal()) rows += link("engineering.live", text("engineering.live"), host = host) {
            stellarLink((if (record.category == PersonnelEngineering.Category.CERTIFICATION) "certification." else "research.") + node)
        }
    }

    private fun services(rows: MutableList<ArchivePane.Block>) {
        val keywords = serviceQuery.trim().split(Regex("\\s+")).filter(String::isNotBlank)
        val catalog = linkedMapOf<ServiceFilter, Pair<Component, List<Module>>>()
        fun category(filter: ServiceFilter, name: Component, entries: List<Module>) {
            val matches = entries.filter { module ->
                keywords.all { term -> listOf(name, module.label, module.status).any {
                    it?.string?.contains(term, ignoreCase = true) == true
                } }
            }
            if (matches.isNotEmpty()) catalog[filter] = name to matches
        }
        category(ServiceFilter.KNOWLEDGE, text("service.category.knowledge"), listOf(
            serviceModule(Service.NEXUS), serviceModule(Service.RESEARCH), serviceModule(Service.RECIPES),
            serviceModule(Service.ARCHIVES), serviceModule(Service.HISTORY)
        ))
        category(ServiceFilter.ENGINEERING, PersonnelObservatory.text("engineering_services"), listOf(
            serviceModule(Service.ENGINEERING), serviceModule(Service.STRUCTURE), serviceModule(Service.GUIDANCE),
            Module("continue", text("service.continue"), "ukn_document") { StellarEngineeringArchive.openContinue() }
        ))
        category(ServiceFilter.EMPLOYEES, text("service.category.employees"), careerModules() + listOf(
            serviceModule(Service.ANNOUNCEMENTS), serviceModule(Service.NOTES),
            Module("group", text("page.group"), "ukn_workspace") { openSpecial(Page.GROUP) },
            Module("welcome", text("service.welcome"), "star_live") { startWelcome(); change(Page.WELCOME) }
        ))
        category(ServiceFilter.SYSTEM, text("service.category.system"), listOf(
            Module("scan", text("onboarding.scan"), "certification_1", run = if (canRequest()) ({
                PersonnelEasterEggs.tap("identity")
                request("refresh")
            }) else null),
            Module("diagnostics", text("page.diagnostics"), "diagnostic") { openSpecial(Page.DIAGNOSTICS) },
            Module("settings", text("page.settings"), "ukn_settings") { openSpecial(Page.SETTINGS) }
        ))
        val config = CultureDisplayConfig.get()
        val groups = when (serviceFilter) {
            ServiceFilter.ALL -> catalog.values
            ServiceFilter.FAVORITES -> listOf(serviceFilterLabel() to catalog.values.flatMap { it.second }
                .filter { config.favoriteService(it.id) })
            ServiceFilter.RECENT -> {
                val byId = catalog.values.flatMap { it.second }.associateBy(Module::id)
                listOf(serviceFilterLabel() to config.recentServices().mapNotNull(byId::get))
            }
            else -> listOfNotNull(catalog[serviceFilter])
        }.filter { it.second.isNotEmpty() }
        if (groups.isEmpty()) rows += paragraph("no_services", PersonnelObservatory.text("service_empty"), D.BODY)
        groups.forEach { (name, entries) ->
            rows += heading("category.${entries.first().id}", name)
            rows += modules(entries, serviceDirectory = true)
        }
    }

    private fun serviceFilterLabel() = PersonnelObservatory.text("service_filter." + serviceFilter.key())

    private fun careerModules() = listOf(
        Module("career.training", text("career.training"), "ukn_process") { openCareer(PersonnelCareerScreen.Page.TRAINING) },
        Module("career.reports", text("career.reports"), "chart") { openCareer(PersonnelCareerScreen.Page.REPORTS) },
        Module("career.honors", text("career.honors"), "certification_4") { openCareer(PersonnelCareerScreen.Page.HONORS) },
        Module("career.chronicle", text("career.chronicle"), "ukn_document") { openCareer(PersonnelCareerScreen.Page.CHRONICLE) }
    )

    private fun openCareer(page: PersonnelCareerScreen.Page) {
        val client = minecraft ?: return
        val screen = career ?: PersonnelCareerScreen(page, observatory).also { career = it }
        screen.openAt(page)
        KnowledgeScreens.open(client, screen)
    }

    private fun serviceStatus(service: Service, availability: Availability = probe(service)): Component =
        text("service.status." + availability.key())

    private fun serviceModule(service: Service): Module {
        val id = "service." + service.key()
        val availability = probe(service)
        val icon = when (service) {
            Service.NEXUS -> "ukn_workspace"
            Service.RESEARCH, Service.ENGINEERING -> "star_live"
            Service.GUIDANCE -> "ukn_process"
            Service.STRUCTURE -> "orthographic"
            Service.RECIPES -> "shared_io"
            else -> "ukn_document"
        }
        val detail = if (availability == Availability.READY) PersonnelObservatory.text("service_hint." + service.key())
            else serviceStatus(service, availability)
        return Module(id, text(id), icon, detail,
            run = if (availability == Availability.READY) ({ openService(service) }) else null)
    }

    private fun probe(service: Service): Availability = when (service) {
        Service.NOTES -> if (GuidePrivateNotes.loading()) Availability.LOADING_NOTES else Availability.READY
        Service.ANNOUNCEMENTS -> Availability.READY
        Service.RECIPES -> when {
            !PersonnelTraining.recipeViewerAvailable() -> Availability.RECIPE_VIEWER
            PersonnelTraining.targetItem().isEmpty -> Availability.RECIPE_TARGET
            else -> Availability.READY
        }
        Service.RESEARCH, Service.ENGINEERING -> if (nearStellarTerminal()) Availability.READY else Availability.OPEN_CONTROLLER
        Service.STRUCTURE -> if (GuideResources.library.canOpen(GuideDestination(StellarEngineeringArchive.STAR_LIFTER)))
            Availability.READY else Availability.RESOURCES
        Service.GUIDANCE -> Availability.READY
        Service.NEXUS, Service.ARCHIVES -> if (GuideResources.library.canOpen(GuideDestination(StellarEngineeringArchive.STAR_LIFTER)))
            Availability.READY else Availability.RESOURCES
        Service.HISTORY -> if (GuideResources.library.canOpen(GuideDestination(GuideId("gt_shanhai", WORLDVIEW), "overview")))
            Availability.READY else Availability.RESOURCES
    }

    private fun nearStellarTerminal(): Boolean {
        val client = minecraft ?: return false
        val level = client.level ?: return false
        val player = client.player ?: return false
        val record = snapshot ?: return false
        if (record.getString("stellarDimension") != level.dimension().location().toString() || !record.contains("stellarPosition")) return false
        val pos = BlockPos.of(record.getLong("stellarPosition"))
        return level.hasChunkAt(pos) && player.distanceToSqr(pos.x + .5, pos.y + .5, pos.z + .5) <= 64.0
    }

    private fun openService(service: Service) {
        val client = minecraft ?: return
        when (service) {
            Service.NEXUS -> StellarEngineeringArchive.openWorkspace()
            Service.RESEARCH -> stellarLink("research")
            Service.STRUCTURE -> if (!PersonnelTraining.openStructurePreview()) openGuide("star_lifter", "structure")
            Service.GUIDANCE -> change(Page.TRAINING)
            Service.ENGINEERING -> stellarLink("archive")
            Service.ARCHIVES -> openGuide("star_lifter")
            Service.HISTORY -> openGuide(WORLDVIEW, "overview")
            Service.RECIPES -> if (!PersonnelTraining.openRecipe()) showNotice(text("service.recipe_tip"))
            Service.ANNOUNCEMENTS -> KnowledgeScreens.open(client, CultureScreen("announcements"))
            Service.NOTES -> KnowledgeScreens.open(client, GuideNotebookScreen(
                { note -> openGuide(note.document.substringAfter(':'), note.anchor, note.document.substringBefore(':')) },
                { KnowledgeAccess.open(it) }, {}, observatory))
        }
    }

    private fun settings(rows: MutableList<ArchivePane.Block>) {
        rows += link("reduce", text(if (ShanhaiLoadingPreferences.reduceMotion()) "settings.motion_off" else "settings.motion_on")) {
            ShanhaiLoadingPreferences.setReduceMotion(!ShanhaiLoadingPreferences.reduceMotion())
            if (reduced) { welcomeLogo.skip(); credentialLogo.skip() }
            rebuildContent()
        }
        val display = ClientUiSettings.current()
        val motion = ShanhaiUiClientConfig.knowledgeMotion()
        rows += link("motion.mode", text("settings.motion_mode", text("settings.motion_mode." + motion.key()))) {
            val levels = ShanhaiUiClientConfig.KnowledgeMotion.entries
            ShanhaiUiClientConfig.setKnowledgeMotion(levels[(motion.ordinal + 1) % levels.size])
            ShanhaiUiClientConfig.SPEC.save()
            rebuildContent()
        }
        rows += link("contrast", text(if (display.highContrast()) "settings.contrast_off" else "settings.contrast_on")) {
            val next = display.withDisplay(!display.highContrast(), display.reducedMotion(), display.widgetBackdropBlur())
            if (ShBetterUiApi.settings().save(next)) rebuildContent()
            else showNotice(text("settings.save_failed"))
        }
        rows += link("care", text(if (CultureDisplayConfig.get().carePreference()) "settings.care_off" else "settings.care_on")) {
            CultureDisplayConfig.get().toggleCare()
            rebuildContent()
        }
        rows += link("sound", text(if (CultureDisplayConfig.get().sounds()) "settings.sound_off" else "settings.sound_on")) {
            CultureDisplayConfig.get().toggleSounds()
            rebuildContent()
        }
        val quality = ShanhaiUiClientConfig.ArchiveQuality.current()
        val culture = CultureDisplayConfig.get()
        rows += setting("sound.volume", "settings.sound_volume", culture.personnelVolumePercent(), 10, culture::setPersonnelVolumePercent)
        rows += setting("sound.music", "observatory.music_volume", culture.observatoryMusicPercent(), 10,
            culture::setObservatoryMusicPercent)
        rows += setting("sound.observatory_room", "observatory.ambience_volume", culture.observatoryAmbiencePercent(), 5,
            culture::setObservatoryAmbiencePercent)
        rows += setting("sound.observatory_feedback", "observatory.feedback_volume", culture.observatoryFeedbackPercent(), 5,
            culture::setObservatoryFeedbackPercent)
        rows += setting("sound.ceremony", "observatory.ceremony_volume", culture.personnelCeremonyPercent(), 10,
            culture::setPersonnelCeremonyPercent)
        rows += link("quality", text("settings.quality", text("settings.quality." + quality.key()))) {
            quality.cycle()
            rebuildContent()
        }
        rows += setting("background.motion", "settings.background_motion", culture.personnelBackgroundPercent(), 25,
            culture::setPersonnelBackgroundPercent)
        rows += link("observatory.parallax", PublicObservatory.text(
            if (culture.observatoryParallax()) "parallax.disable" else "parallax.enable")) {
            culture.toggleObservatoryParallax()
            rebuildContent()
        }
        rows += setting("background.blur", "settings.background_blur", culture.personnelBlurPercent(), 25, culture::setPersonnelBlurPercent)
        rows += setting("training.highlight", "settings.training_highlight", culture.personnelHighlightPercent(), 25,
            culture::setPersonnelHighlightPercent)
        val scale = ShanhaiUiClientConfig.knowledgeTextScale()
        rows += link("text_scale", text("settings.text_scale", scale)) {
            ShanhaiUiClientConfig.setKnowledgeTextScale(if (scale >= 160) 100 else minOf(160, scale + 15))
            ShanhaiUiClientConfig.SPEC.save()
            rememberPage()
            rebuildWidgets()
        }
    }

    private fun setting(id: String, key: String, value: Int, step: Int, set: (Int) -> Unit) =
        link(id, text(key, value)) {
            set(if (value >= 100) 0 else minOf(100, value + step))
            ShanhaiUiClientConfig.SPEC.save()
            rebuildContent()
        }

    private fun connected(): Boolean = snapshot?.let { !it.getBoolean("unavailable") &&
        (it.getBoolean("identityVerified") || !it.contains("identityVerified") && it.getString("phase").isNotEmpty()) } == true

    private fun recovering() = snapshot?.getString("unavailableReason") == "archive_recovering"

    private fun loadingArchive() = snapshot?.getString("unavailableReason") == "archive_loading"

    private fun connectionStatus(): Component = when {
        initialWaitExpired || connectionFailed -> text("checks.connection_failed")
        snapshot?.getBoolean("unavailable") == true ->
            text("checks." + snapshot?.getString("unavailableReason").orEmpty().ifEmpty { "archive_unreadable" })
        pendingAction == "start" -> text("checks.verifying")
        !durable -> text("checks.archive_write_pending")
        connected() -> text("checks.connected")
        else -> text("checks.waiting")
    }

    private fun connectionInk() = when {
        connectionFailed || initialWaitExpired || !durable -> D.ALERT
        recovering() || loadingArchive() -> D.MUTED
        snapshot?.getBoolean("unavailable") == true -> D.ALERT
        connected() -> D.CYAN
        else -> D.MUTED
    }

    private fun diagnostics(rows: MutableList<ArchivePane.Block>) {
        rows += paragraph("identity", connectionStatus(), if (connected()) D.CYAN else D.ALERT)
        val schema = snapshot?.getInt("profileVersion") ?: 0
        if (schema > 0) rows += paragraph("schema", text("profile.version", schema), D.MUTED)
        if (!recovering()) {
            rows += link("refresh", text("refresh"), primary = true) { request("refresh") }
            rows += link("cache", text("service.rebuild_cache")) { request("refresh", clearCache = true) }
        }
        rows += heading("selfcheck", text("onboarding.selfcheck"))
        rows += modules(Service.entries.map(::serviceModule))
        rows += link("diagnostic.copy", text("checks.copy_report")) {
            val summary = buildList {
                add(connectionStatus().string)
                if (schema > 0) add(text("profile.version", schema).string)
                for (service in Service.entries) add(text("checks.service_row", text("service." + service.key()),
                    serviceStatus(service)).string)
                addAll(diagnosticLog.map(Component::getString))
            }
            minecraft?.keyboardHandler?.clipboard = summary.joinToString("\n")
            showNotice(text("checks.report_copied"), D.CYAN)
        }
        if (diagnosticLog.isNotEmpty()) {
            rows += heading("events", text("checks.recent"))
            diagnosticLog.asReversed().forEachIndexed { index, entry -> rows += paragraph("event." + index, entry) }
        }
    }

    private fun heading(id: String, label: Component, host: ArchivePane = pane): ArchivePane.Block =
        ArchivePane.Block("heading." + id, 23, emptyList()) { g, x, y, _, _, _ ->
            g.fill(x, y + 18, x + host.contentWidth, y + 19, D.LINE)
            D.label(g, font, label, x, y + 4, host.contentWidth, D.TEXT, 1.1f)
        }

    private fun paragraph(id: String, label: Component, color: Int = D.BODY, revealAfter: Float = 0f,
                          host: ArchivePane = pane, size: Float = 1f, ceremonyAfter: Long? = null): ArchivePane.Block {
        val scale = ShanhaiUiClientConfig.knowledgeTextScale() / 100f * size
        val readingWidth = if (page == Page.DECLARATION) minOf(host.contentWidth, 460) else host.contentWidth
        val content = NativeRichTextBlock.prepare(RichTextComponents.resolve(UiId("gt_shanhai", "personnel/text"), label),
            font, (readingWidth / scale).toInt().coerceAtLeast(1), D.TEXT_LEADING)
        val area = ArchivePane.TextArea(id, content, 0, emptyMap(), scale)
        return ArchivePane.Block(id, kotlin.math.ceil(content.layout().height() * scale).toInt() + 9,
            emptyList(), listOf(area)) { g, x, y, _, _, now ->
            val opacity = when {
                ceremonyAfter != null -> completionOpacity(now, ceremonyAfter)
                revealAfter != 0f -> reveal(now, revealAfter)
                else -> 1f
            }
            if (opacity > .03f) {
                g.pose().pushPose()
                g.pose().translate(x.toFloat(), y.toFloat(), 0f)
                g.pose().scale(scale, scale, 1f)
                val ink = if ((color == D.MUTED || color == D.BODY || color == TERMINAL_MUTED) &&
                    UiPreferences.configured().highContrast()) TERMINAL_WHITE else color
                content.draw(g, 0, 0, D.alpha(ink, opacity), host.selectionFor(area), D.LINE)
                g.pose().popPose()
            }
        }
    }

    private fun link(id: String, label: Component, primary: Boolean = false, available: (() -> Boolean)? = null,
                     host: ArchivePane = pane, run: () -> Unit): ArchivePane.Block {
        val scale = controlScale()
        val waiting = pendingSince != 0L && pendingAction == id
        val caption = if (waiting) text("syncing") else label
        val w = minOf(host.contentWidth, maxOf(57, (maxOf(font.width(label), font.width(caption)) * scale).toInt() + 21))
        val action = ArchivePane.Action(id, caption, 0, 0, w, 21) {
            PersonnelClient.sound(PersonnelClient.Cue.CLICK)
            run()
        }.also {
            it.tooltip = true
            it.cornerRadius = D.CONTROL_RADIUS
            it.available = if (waiting) ({ false }) else available
        }
        return ArchivePane.Block(id, if (primary) 29 else 24, listOf(action)) { g, x, y, mx, my, now ->
            host.hover(action, g, x, y, mx, my, now, selected = primary, flatChrome = !primary)
        }
    }

    private data class Module(
        val id: String, val label: Component, val icon: String, val status: Component? = null,
        val selected: Boolean = false, val run: (() -> Unit)? = null
    )

    private fun modules(entries: List<Module>, columns: Int = when {
        pane.contentWidth >= 670 -> 3
        pane.contentWidth >= 365 -> 2
        else -> 1
    }, serviceDirectory: Boolean = false): List<ArchivePane.Block> {
        val scale = controlScale()
        val gap = 5
        val cell = (pane.contentWidth + gap) / columns
        val w = (cell - gap).coerceAtLeast(1)
        val iconWidth = if (w >= 48) 26 else 5
        val favoriteWidth = if (serviceDirectory) 24 else 0
        val textWidth = (w - iconWidth - 5 - favoriteWidth).coerceAtLeast(1)
        val config = CultureDisplayConfig.get()
        return entries.chunked(columns).map { row ->
            val statusLines = row.map { module -> module.status?.let { font.split(it, textWidth) }.orEmpty() }
            val lineCount = statusLines.maxOf { it.size }
            val height = if (lineCount == 0) 28 else 33 + 10 * lineCount
            val controls = row.mapIndexed { index, module ->
                val run = module.run ?: return@mapIndexed null
                ArchivePane.Action(module.id, module.label, index * cell, 0, w - favoriteWidth, height) {
                    PersonnelClient.sound(PersonnelClient.Cue.CLICK)
                    val previousScreen = minecraft?.screen
                    val previousPage = page
                    run()
                    if (serviceDirectory && (previousScreen !== minecraft?.screen || previousPage != page))
                        config.openRecentService(module.id)
                }.also { it.cornerRadius = D.CONTROL_RADIUS; it.tooltip = true }
            }
            val favorites = if (!serviceDirectory) emptyList() else row.mapIndexed { index, module ->
                val key = if (config.favoriteService(module.id)) "remove_favorite" else "add_favorite"
                val label = Component.translatable("gt_shanhai.personnel.observatory.$key", module.label)
                ArchivePane.Action("favorite.${module.id}", label, index * cell + w - favoriteWidth,
                    0, favoriteWidth, height) {
                    PersonnelClient.sound(PersonnelClient.Cue.CLICK)
                    config.toggleFavoriteService(module.id)
                    rebuildContent()
                }.also { it.cornerRadius = D.CONTROL_RADIUS; it.tooltip = true }
            }
            ArchivePane.Block(row.first().id, height + gap, controls.filterNotNull() + favorites) { g, x, y, mx, my, now ->
                row.forEachIndexed { index, module ->
                    val dx = x + index * cell
                    val action = controls[index]
                    if (action != null) pane.hover(action, g, x, y, mx, my, now, selected = module.selected, drawLabel = false, flatChrome = false)
                    else D.box(g, dx, y, w, height, D.HEADER, D.LINE, D.CONTROL_RADIUS)
                    favorites.getOrNull(index)?.let { favorite ->
                        val selected = config.favoriteService(module.id)
                        pane.hover(favorite, g, x, y, mx, my, now, selected = selected, drawLabel = false)
                        val iconX = x + favorite.left + 6.0
                        val iconY = y + (height - 12) / 2.0
                        if (!StellarResearchVectors.iconPath(g, "star_live", iconX, iconY, 12.0,
                                if (selected) 255 else 112, 1.0)) {
                            StellarResearchVectors.icon(g, "star_live", iconX, iconY, 12.0)
                        }
                    }
                    if (w >= 48) StellarResearchVectors.icon(g, module.icon, dx + 6.0, y + (height - 14) / 2.0, 14.0)
                    D.label(g, font, module.label, dx + iconWidth, y + if (lineCount == 0) 9 else 7,
                        textWidth, D.TEXT, scale)
                    statusLines[index].forEachIndexed { line, content ->
                        g.drawString(font, content, dx + iconWidth, y + 22 + 10 * line, D.BODY, false)
                    }
                }
            }
        }
    }

    private fun skeleton(): ArchivePane.Block =
        ArchivePane.Block("skeleton", 66, emptyList()) { g, x, y, _, _, _ ->
            repeat(3) { line -> g.fill(x, y + line * 13, x + pane.contentWidth / (line + 1), y + line * 13 + 6, D.LINE) }
            D.label(g, font, text("syncing"), x, y + 44, pane.contentWidth, D.MUTED)
        }

    override fun render(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        if (minecraft?.screen is InterstellarReposeScreen) return
        StarLifterProfile.begin("PersonnelTerminal", false).use { renderTerminal(g, mx, my, partial) }
    }

    private fun pageMotion() = !reduced && !D.reduced(ShanhaiUiClientConfig.ArchiveEffect.PAGE)

    private fun renderTerminal(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        val now = D.now()
        val preferences = UiPreferences.configured()
        if (observing) {
            publicObservatory.render(g, font, width, height, mx, my, reduced, endObservation, observationMode,
                observationHistory, observationProjector, observationRepose, minecraft?.lastInputType?.isKeyboard == true)
            return
        }
        val view = when {
            page == Page.PROFILE -> PersonnelObservatory.View.PROFILE
            page == Page.CREDENTIAL || page == Page.ONBOARDING && phaseStep() == 2 -> PersonnelObservatory.View.CREDENTIAL
            page == Page.DECLARATION -> PersonnelObservatory.View.PHILOSOPHY
            page == Page.ONBOARDING -> when (phaseStep()) {
                1 -> PersonnelObservatory.View.PHILOSOPHY
                3 -> PersonnelObservatory.View.INITIALIZATION
                4 -> PersonnelObservatory.View.TRAINING
                6 -> PersonnelObservatory.View.ACCEPTANCE
                else -> PersonnelObservatory.View.ONBOARDING
            }
            page == Page.TRAINING -> PersonnelObservatory.View.TRAINING
            page == Page.ENGINEERING || page == Page.ENGINEERING_DETAIL -> PersonnelObservatory.View.ENGINEERING
            page == Page.SERVICES || page == Page.SETTINGS || page == Page.DIAGNOSTICS -> PersonnelObservatory.View.SERVICES
            else -> PersonnelObservatory.View.ONBOARDING
        }
        StarLifterProfile.begin("PersonnelTerminal.Background", false).use {
            observatory.draw(g, width, height, mx, my, view, reduced, terminal = true)
        }
        observatory.glass.panel(g, left, cardTop, span, headerBottom - cardTop, Material.STRUCTURAL_ALLOY, 0f)
        if (navigationButtons.isNotEmpty()) observatory.glass.panel(g, left, headerBottom + 4, span,
            navBottom - headerBottom - 4, Material.NAVIGATION_GLASS, 0f)
        stageAction?.let {
            val workLeft = if (!condensedRail) phasePane?.let { rail -> rail.x + rail.width + 7 } ?: left else left
            observatory.glass.panel(g, workLeft, it.y - 3, left + span - workLeft, 29, Material.NAVIGATION_GLASS, 0f)
        }
        if (page == Page.WELCOME) {
            val mark = if (cardBottom - cardTop < 206) 26f else 35f
            BrandClient.drawAnimated(g, BrandRegistry.GROUP, left + 6f, cardTop + 3f, mark,
                welcomeLogo.progress(now), 1f)
            val textX = left + mark.toInt() + 14
            D.label(g, font, PersonnelObservatory.text("title"), textX, cardTop + 8, span - mark.toInt() - 20, D.GOLD)
            D.label(g, font, if (connected()) text("welcome.title") else text("header.group"), textX, cardTop + 20, span - mark.toInt() - 20,
                D.alpha(D.TEXT, reveal(now, .05f)), if (span < 285) 1.12f else 1.52f)
        } else {
            BrandClient.drawMark(g, BrandRegistry.GROUP, left + 7f, cardTop + 6f, 29f, 1f, 1f,
                BrandClient.Tone.MONO_LIGHT, false)
            val textX = left + 44
            // Vanilla toasts enter from the upper right, above the fixed connection line.
            val mastheadWidth = (minOf(left + span - 7, width - 164) - textX).coerceAtLeast(1)
            val caption = if (font.width(PersonnelObservatory.text("masthead")) <= mastheadWidth)
                PersonnelObservatory.text("masthead") else text("header.group")
            D.label(g, font, caption, textX, cardTop + 6, mastheadWidth, TERMINAL_GOLD)
            D.label(g, font, pageTitle(), textX, cardTop + 18, mastheadWidth, TERMINAL_WHITE, 1.28f)
            val status = connectionStatus()
            D.label(g, font, status, textX, cardTop + 33, span - 51, connectionInk())
            val afterStatus = textX + font.width(status) + 17
            val remaining = left + span - afterStatus - 8
            if (remaining >= 105 && connected() && durable && canRequest()) {
                val terminal = text(if (phaseStep() >= 4) "terminal.header.ready" else "terminal.header.pending")
                D.label(g, font, terminal, afterStatus, cardTop + 33, remaining, TERMINAL_MUTED)
            }
        }
        val offset = if (pageMotion()) pageSlide.sample(now, preferences).offsetY() else 0
        pane.nexusOffset = offset
        phasePane?.nexusOffset = offset
        engineeringPane?.nexusOffset = offset
        StarLifterProfile.begin("PersonnelTerminal.Widgets", false).use { super.render(g, mx, my, partial) }
        navigationButtons[page]?.let {
            fun sample(spring: Spring, target: Int): Int {
                if (!navPlaced || !pageMotion()) spring.snap(target.toFloat())
                else {
                    if (spring.target() != target.toFloat()) spring.setTarget(target.toFloat(), now)
                    spring.update(now)
                }
                return spring.value().roundToInt()
            }
            val x = sample(navX, it.x + 6)
            val y = sample(navY, it.y + it.height - 2)
            val w = sample(navWidth, (it.width - 12).coerceAtLeast(1))
            navPlaced = true
            g.fill(x, y, x + w.coerceAtLeast(1), y + 1, TERMINAL_CYAN)
        }
        focusTargets.forEach { (id, button) -> PersonnelTraining.focus(g, id, button.x, button.y, button.width, button.height) }
        val returning = now - observationReturnAt
        if (!reduced && returning in 0 until 240L) {
            val alpha = 1f - returning / 240f
            g.fill(0, 0, width, height, D.alpha(0xff060d17.toInt(), .66f * alpha * alpha))
        }
    }

    private fun canRequest() = pendingSince == 0L

    private fun request(action: String, value: String = "", clearCache: Boolean = false) {
        if (pendingSince != 0L) return
        pendingSince = if (action in PHASE_REQUESTS) PersonnelClient.requestOnboarding(action)?.sentAt ?: return else D.now()
        pendingAction = action
        failedAction = ""
        connectionFailed = false
        initialWaitExpired = false
        if (snapshot == null || loadingArchive()) initialWaitSince = pendingSince
        notice = null
        if (action == "refresh") PersonnelClient.refresh(clearCache)
        else if (action !in PHASE_REQUESTS) PersonnelClient.send(action, value)
        rebuildContent(keepAnchor = action != "initialize")
    }

    private fun setNotice(message: Component, ink: Int = D.ALERT) {
        notice = message
        noticeInk = ink
    }

    private fun showNotice(message: Component, ink: Int = D.ALERT) {
        setNotice(message, ink)
        rebuildContent()
    }

    private fun rememberDiagnostic(message: Component) {
        if (diagnosticLog.lastOrNull()?.string == message.string) return
        if (diagnosticLog.size == 12) diagnosticLog.removeFirst()
        diagnosticLog.addLast(message)
    }

    private fun openGuide(document: String, anchor: String? = null, namespace: String = "gt_shanhai"): Boolean {
        val opened = KnowledgeAccess.open(GuideDestination(GuideId(namespace, document), anchor?.ifBlank { null }))
        if (!opened) {
            showNotice(text("guide_unavailable"))
            PersonnelClient.sound(PersonnelClient.Cue.FAILURE)
        }
        return opened
    }

    private fun stellarLink(target: String) = PersonnelClient.send("stellar_link", target)

    private fun values(key: String): List<String> =
        snapshot?.getList(key, Tag.TAG_STRING.toInt())?.map(Tag::getAsString).orEmpty()

    private fun rank(key: String) = text("rank." + key.lowercase(Locale.ROOT))
    private fun department(key: String) = text("department." + key.lowercase(Locale.ROOT))
    private fun palette() = when (snapshot?.getString("rank")?.lowercase(Locale.ROOT)) {
        "stellar_researcher", "distinguished_engineer" -> D.GOLD
        "imagination_researcher", "chief_engineer" -> D.VIOLET
        else -> D.CYAN
    }

    private fun startWelcome() {
        welcomeStarted = D.now()
        introDismissed = false
        revealStarted = if (reduced) 0L else welcomeStarted
        welcomeLogo.play(D.now(), BrandPlayback.Motion.STATIC, 0f)
        welcomeLogo.play(D.now(), if (reduced) BrandPlayback.Motion.STATIC else BrandPlayback.Motion.FULL)
        PersonnelClient.sound(PersonnelClient.Cue.BOOT)
    }

    private fun leaveWelcome() {
        introDismissed = true
        awaitingInitialProfile = false
        welcomeLogo.skip()
        revealStarted = 0L
        change(Page.ONBOARDING)
        PersonnelTraining.observe("terminal_open")
    }

    private fun reveal(now: Long, threshold: Float): Float {
        if (revealStarted == 0L || reduced) return 1f
        val raw = (((now - revealStarted) / 5200f - threshold) / .17f).coerceIn(0f, 1f)
        return raw * raw * (3f - 2f * raw)
    }

    private fun completionOpacity(now: Long, after: Long, span: Long = 360L): Float =
        if (completionStarted == 0L || reduced) 1f else eased(now - completionStarted, after, span)

    private fun eased(elapsed: Long, after: Long, span: Long): Float {
        val t = ((elapsed - after) / span.toFloat()).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        if (observing) return endObservation.mouseReleased(x, y, button) ||
            observationMode.mouseReleased(x, y, button) || observationHistory.mouseReleased(x, y, button) ||
            observationRepose.mouseReleased(x, y, button) ||
            observationProjector.mouseReleased(x, y, button) ||
            publicObservatory.release(x, y, button)
        isDragging = false
        val consumed = focused?.mouseReleased(x, y, button) == true
        pressedObservationEntry = false
        return consumed
    }

    private fun enterObservation() {
        if (!pressedObservationEntry) observationFocus = focused
        observing = true
        rememberPage()
        publicObservatory.open()
        endObservation.visible = true
        observationMode.visible = true
        observationHistory.visible = true
        observationProjector.visible = true
        observationRepose.visible = true
        observationProjector.message = publicObservatory.projectionLabel()
        observationMode.message = publicObservatory.modeLabel()
        setFocused(endObservation)
        isDragging = false
    }

    private fun leaveObservation() {
        observing = false
        observationReturnAt = D.now()
        publicObservatory.close()
        endObservation.visible = false
        observationMode.visible = false
        observationHistory.visible = false
        observationProjector.visible = false
        observationRepose.visible = false
        setFocused(observationFocus)
        observationFocus = null
        isDragging = false
        PersonnelClient.sound(PersonnelClient.Cue.NAVIGATE)
    }

    private fun enterRepose() {
        rememberPage()
        publicObservatory.pause()
        InterstellarReposeScreen.open(this) {
            setFocused(if (observing) observationRepose else reposeEntry)
            isDragging = false
        }
    }

    private fun switchObservationMode() {
        val mode = publicObservatory.cycleMode()
        observationMode.message = publicObservatory.modeLabel()
        minecraft?.narrator?.sayNow(mode.label())
    }

    private fun switchObservationProjection() {
        publicObservatory.toggleProjection()
        observationProjector.message = publicObservatory.projectionLabel()
        minecraft?.narrator?.sayNow(observationProjector.message)
    }

    override fun mouseClicked(x: Double, y: Double, button: Int): Boolean {
        if (observing) {
            val exitVisible = publicObservatory.controlsVisible()
            publicObservatory.wake()
            if (!exitVisible) {
                publicObservatory.resumeViewing()
                observationMode.message = publicObservatory.modeLabel()
                return true
            }
            val clicked = when {
                observationRepose.mouseClicked(x, y, button) -> observationRepose
                observationHistory.mouseClicked(x, y, button) -> observationHistory
                observationProjector.mouseClicked(x, y, button) -> observationProjector
                observationMode.mouseClicked(x, y, button) -> observationMode
                endObservation.mouseClicked(x, y, button) -> endObservation
                else -> null
            }
            if (clicked != null) {
                publicObservatory.focusProjector(false)
                setFocused(clicked)
                return true
            }
            return publicObservatory.press(x, y, button)
        }
        pressedObservationEntry = button == 0 && observationEntry?.isMouseOver(x, y) == true
        if (pressedObservationEntry) observationFocus = focused
        return super.mouseClicked(x, y, button)
    }

    override fun mouseScrolled(x: Double, y: Double, delta: Double): Boolean {
        if (!observing) return super.mouseScrolled(x, y, delta)
        publicObservatory.wake()
        publicObservatory.scroll(x, y, delta)
        return true
    }

    override fun mouseDragged(x: Double, y: Double, button: Int, dx: Double, dy: Double): Boolean =
        if (observing) publicObservatory.drag(x, y, button) else super.mouseDragged(x, y, button, dx, dy)

    override fun charTyped(character: Char, modifiers: Int): Boolean =
        !observing && super.charTyped(character, modifiers)

    override fun keyPressed(key: Int, scan: Int, modifiers: Int): Boolean {
        if (!observing) return super.keyPressed(key, scan, modifiers)
        publicObservatory.wake(keyboard = true)
        if (key != GLFW.GLFW_KEY_M && key != GLFW.GLFW_KEY_ESCAPE && publicObservatory.resumeViewing()) {
            observationMode.message = publicObservatory.modeLabel()
            return true
        }
        when (key) {
            GLFW.GLFW_KEY_ESCAPE -> leaveObservation()
            GLFW.GLFW_KEY_TAB -> {
                val stops: List<GuiEventListener?> = if (publicObservatory.projectionEnabled())
                    listOf(endObservation, null, observationMode, observationHistory, observationProjector, observationRepose)
                else listOf(endObservation, observationMode, observationHistory, observationProjector, observationRepose)
                val current = stops.indexOf(focused).coerceAtLeast(0)
                val next = stops[Math.floorMod(current + if (hasShiftDown()) -1 else 1, stops.size)]
                val projector = next == null
                publicObservatory.focusProjector(projector)
                setFocused(next)
                if (projector) minecraft?.narrator?.sayNow(PublicObservatory.text("projector.hint"))
            }
            GLFW.GLFW_KEY_LEFT -> publicObservatory.cycle(-1)
            GLFW.GLFW_KEY_RIGHT -> publicObservatory.cycle(1)
            GLFW.GLFW_KEY_F -> publicObservatory.toggleLensFocus()
            GLFW.GLFW_KEY_R -> publicObservatory.resetRotation()
            GLFW.GLFW_KEY_M -> switchObservationMode()
            GLFW.GLFW_KEY_P -> switchObservationProjection()
            GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> {
                if (publicObservatory.projectorFocused()) publicObservatory.cycle(1)
                else if (focused === observationMode) observationMode.keyPressed(key, scan, modifiers)
                else if (focused === observationHistory) observationHistory.keyPressed(key, scan, modifiers)
                else if (focused === observationProjector) observationProjector.keyPressed(key, scan, modifiers)
                else if (focused === observationRepose) observationRepose.keyPressed(key, scan, modifiers)
                else endObservation.keyPressed(key, scan, modifiers)
            }
        }
        return true
    }

    override fun onClose() {
        if (observing) { leaveObservation(); return }
        if (page in SPECIAL && page != Page.WELCOME) { change(back); return }
        val client = minecraft ?: return
        if (page == Page.WELCOME && phase != COMPLETED || page == Page.ONBOARDING && phase in BEFORE_IDENTITY)
            PersonnelClient.send("defer")
        PersonnelTraining.terminalClosing()
        ForgeHooksClient.popGuiLayer(client)
    }

    override fun removed() {
        rememberPage()
        publicObservatory.close()
        observatory.close()
        super.removed()
    }

    override fun isPauseScreen() = false

    companion object {
        @JvmStatic fun openPublicObservatory() {
            val client = Minecraft.getInstance()
            val screen = PersonnelScreen(false)
            ForgeHooksClient.pushGuiLayer(client, screen)
            if (client.screen === screen) screen.enterObservation()
        }

        private const val WORLDVIEW = "worldview_index"
        private val SPECIAL = setOf(Page.WELCOME, Page.GROUP, Page.SETTINGS, Page.CREDENTIAL, Page.DIAGNOSTICS,
            Page.ENGINEERING_DETAIL, Page.DECLARATION)
        private val PHASE_REQUESTS = setOf("start", "confirm", "issue", "initialize", "train")
        private const val CEREMONY_DURATION = 3000L
        private val TERMINAL_SPACE = 0xff0b1422.toInt()
        private val TERMINAL_CYAN = 0xff8ccfd8.toInt()
        private const val TERMINAL_GOLD = AstralPalette.IMAGINARY_GOLD
        private const val TERMINAL_WHITE = AstralPalette.PRIMARY_TEXT
        private const val TERMINAL_MUTED = AstralPalette.SECONDARY_TEXT
        private val TERMINAL_VERIFIED = 0xff79cdb0.toInt()
        private val TERMINAL_AMBER = 0xffd6ad73.toInt()
        private val TERMINAL_ANOMALY = 0xffd78a81.toInt()
        private val PHASES = listOf("certification_1" to IDENTITY_REGISTERED, "ukn_document" to "DECLARATION_CONFIRMED",
            "certification_3" to CREDENTIAL_ISSUED, "ukn_workspace" to "TERMINAL_INITIALIZED",
            "ukn_process" to "TRAINING_IN_PROGRESS", "certification_4" to COMPLETED)
        private val CLEARED_TRAINING = setOf("OBSERVED", "PASSED", "SKIPPED")
        private val BEFORE_IDENTITY = setOf("", "UNREGISTERED", "WELCOME_PENDING")
        private val DEPARTMENTS = listOf(
            Department("heavy", BrandRegistry.HEAVY_INDUSTRIES), Department("stellar", BrandRegistry.STELLAR),
            Department("imagination", BrandRegistry.IMAGINATION), Department("personnel", null))
        private const val IDENTITY_REGISTERED = "IDENTITY_REGISTERED"
        private const val CREDENTIAL_ISSUED = "CREDENTIAL_ISSUED"
        private const val COMPLETED = "ONBOARDING_COMPLETED"
        private const val DECLARATION = "humanistic_declaration"
        private val DECLARATION_TOPICS = listOf(
            "life" to "theme-life", "freedom" to "freedom", "knowledge" to "theme-knowledge",
            "responsibility" to "theme-responsibility", "respect" to "civilization", "heritage" to "history"
        )
        private const val VALUES = "civilization_values"
        private fun date(time: Long) = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(time))
    }
}

private fun Enum<*>.key() = name.lowercase(Locale.ROOT)
private fun text(key: String, vararg args: Any) = personnelText(key, *args)
private fun personnelText(key: String, vararg args: Any) = Component.translatable("gt_shanhai.personnel." + key, *args)

private class PersonnelAliasScreen(private val initial: String, private val save: (String) -> Unit) :
    Screen(personnelText("profile.alias")) {
    override fun init() {
        val left = width / 2 - 90
        val y = height / 2 - 12
        val field = addRenderableWidget(D.field(font, left, y, 180, 20, title, 32)).also { it.value = initial }
        setInitialFocus(field)
        val submit = addRenderableWidget(D.button(font, left, y + 25, 86, 19, text("profile.save")) {
            save(field.value.trim())
            onClose()
        }).also { it.active = false }
        field.setOnChange { value ->
            submit.active = value.trim() != initial &&
                value.none { it.isISOControl() || it == '§' || Character.getType(it) == Character.FORMAT.toInt() }
        }
        addRenderableWidget(D.button(font, left + 94, y + 25, 86, 19, Component.translatable("gui.cancel"), action = ::onClose))
    }

    override fun render(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        g.fill(0, 0, width, height, 0x9c070d16.toInt())
        D.box(g, width / 2 - 101, height / 2 - 40, 202, 87, D.PANEL, D.LINE, 6f)
        D.label(g, font, title, width / 2 - 90, height / 2 - 29, 180)
        super.render(g, mx, my, partial)
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        isDragging = false
        return focused?.mouseReleased(x, y, button) == true
    }

    override fun onClose() = ForgeHooksClient.popGuiLayer(minecraft)
    override fun isPauseScreen() = false
}
