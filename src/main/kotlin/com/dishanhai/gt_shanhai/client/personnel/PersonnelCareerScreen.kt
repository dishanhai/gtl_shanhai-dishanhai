// Author: dishanhai
package com.dishanhai.gt_shanhai.client.personnel

import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.culture.CultureScreen
import com.dishanhai.gt_shanhai.client.guide.ArchivePerformance
import com.dishanhai.gt_shanhai.client.guide.GuideNotebookScreen
import com.dishanhai.gt_shanhai.client.guide.GuideResources
import com.dishanhai.gt_shanhai.client.guide.KnowledgeAccess
import com.dishanhai.gt_shanhai.client.guide.KnowledgeScreens
import com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass.Material
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveButton
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchivePane
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchVectors
import com.dishanhai.gt_shanhai.common.personnel.PersonnelCareerService
import com.dishanhai.sh_better_ui.client.visual.NativeRichTextBlock
import com.dishanhai.sh_better_ui.client.visual.RichTextComponents
import com.dishanhai.sh_better_ui.kernel.api.UiId
import com.dishanhai.uge.GuideDestination
import com.dishanhai.uge.GuideId
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.ConfirmScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import net.minecraftforge.client.ForgeHooksClient
import java.math.BigInteger
import java.time.Instant
import java.time.LocalDate
import java.time.Year
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.sin

internal class PersonnelCareerScreen(private var page: Page, private val observatory: PersonnelObservatory) :
    Screen(careerText("title")) {
    enum class Page(val key: String) {
        TRAINING("training"), HONORS("honors"), REPORTS("reports"), CHRONICLE("chronicle")
    }

    private enum class Period(val key: String) {
        ANNUAL("annual"), MONTH("month"), CAREER("career"), CUSTOM("custom"), ANNIVERSARY("anniversary"),
        VERSION("version"), ENGINEERING("engineering"), WORLD_PHASE("world_phase")
    }

    private enum class Chapter(val key: String, val series: String) {
        INTRO("intro", "humanistic"), ACTIVITY("activity", "humanistic"), KNOWLEDGE("knowledge", "research"),
        TRAINING("training", "humanistic"),
        INDUSTRY("industry", "industrial"), RESEARCH("research", "research"), ENGINEERING("engineering", "industrial"),
        STELLAR("stellar", "stellar"), FRONTIER("frontier", "guixu"), HONORS("honors", "humanistic"),
        TEAM("team", "joint"), RECOVERY("recovery", "industrial"), HISTORY("history", "humanistic"), TIMELINE("timeline", "stellar"),
        LETTER("letter", "humanistic"), CREDENTIAL("credential", "humanistic")
    }

    private var snapshot = PersonnelClient.snapshot
    private var previousTrainingReceipt = snapshot?.takeUnless { it.getBoolean("archiveWritePending") }
    private lateinit var pane: ArchivePane
    private var left = 0
    private var span = 0
    private var query = ""
    private var period = Period.ANNUAL
    private var periodInput = yearFor(Period.ANNUAL)
    private var chronicleDraft = ""
    private var memorialId: String? = null
    private var memorialDate = ""
    private var archiveOnly = false
    private var archiveQuery = ""
    private var archiveResult: CompoundTag? = null
    private var archiveRequest: String? = null
    private var archiveRequestedAt = 0L
    private var immersive = false
    private var reportReading: ArchivePane.ReadingPosition? = null
    private var showChronicleEvents = true
    private var chronicleProject: String? = null
    private var favoriteOnly = false
    private var oldestFirst = false
    private var honorFacet = 0
    private var honorFilter = ""
    private var selection: String? = if (page == Page.TRAINING) PersonnelTraining.activeCourseId(snapshot) else null
    private var newCertificate = ""
    private var certificateShownAt = 0L
    private var replayStarted = 0L
    private var exhibitedHonor: String? = null
    private var reportChapter = Chapter.INTRO
    private var historyPeriod: String? = null
    private var timelineMonth: YearMonth? = null
    private var timelineKind: String? = null
    private var autoPlayAt = 0L
    private var playbackRate = 1
    private var quiet = false

    fun playsHallScore(): Boolean =
        page == Page.HONORS && !quiet && com.dishanhai.gt_shanhai.config.CultureDisplayConfig.get().let {
            it.sounds() && it.volume() > 0f
        }
    private var pendingAt = 0L
    private var pendingAction = ""
    private var pendingValue = ""
    private var exporting = false
    private var status: Component? = null
    private var privacy = PersonnelReportExport.Privacy()
    private val chapterBookmarks = mutableMapOf<String, MutableSet<Chapter>>()
    private val reading = mutableMapOf<Page, ArchivePane.ReadingPosition>()
    private val report get() = snapshot?.getCompound("careerReport") ?: CompoundTag()
    private val reduced get() = D.reduced() || ShanhaiLoadingPreferences.reduceMotion()
    private val accent get() = when (page) {
        Page.TRAINING -> D.CYAN
        Page.HONORS -> D.GOLD
        Page.REPORTS -> D.VIOLET
        Page.CHRONICLE -> 0xffa4cbb9.toInt()
    }

    override fun init() {
        span = (width - 20).coerceIn(1, 720)
        left = (width - span) / 2
        if (exhibitedHonor != null) {
            pane = addRenderableWidget(ArchivePane(font, careerText("honors"), { accent }, true).also {
                it.place(left, 34, span, (height - 66).coerceAtLeast(1))
                it.backdrop = observatory.glass
                it.actionSurface = ArchiveButton.Surface(observatory::control)
            })
            controlRow(height - 24, listOf(
                careerText("replay") to ::replayHonor,
                Component.translatable("gui.back") to ::onClose
            ))
            refresh(false)
            return
        }
        controlRow(31, Page.entries.map { item ->
            careerText(item.key) to { changePage(item) }
        })
        when (page) {
            Page.TRAINING, Page.HONORS -> {
                addRenderableWidget(D.field(font, left, 55, span, 20, careerText("search")).also { field ->
                    field.value = query
                    field.setOnChange { query = it; refresh(false) }
                })
                val controls = if (page == Page.TRAINING) listOf(
                    careerText(if (favoriteOnly) "filter_all" else "filter_favorites") to ::toggleFavorites,
                    careerText("assistance", careerText("assistance." + assistance())) to ::cycleAssistance
                ) else listOf(
                    careerText(if (immersive) "archive_mode" else "gallery_mode") to ::toggleImmersive,
                    careerText(if (favoriteOnly) "filter_all" else "filter_favorites") to ::toggleFavorites,
                    careerText(if (oldestFirst) "order_new" else "order_old") to {
                        oldestFirst = !oldestFirst
                        rebuildWidgets()
                    },
                    careerText("filter", facetLabel()) to ::cycleHonorFilter
                )
                controlRow(79, controls)
            }
            Page.REPORTS -> {
                if (archiveOnly) {
                    val field = D.field(font, left, 55, span, 20, careerText("report_archive_search"), 82)
                    field.value = archiveQuery
                    field.active = snapshot?.contains("reportArchivePages") == true
                    field.setOnChange { archiveQuery = it }
                    addRenderableWidget(field)
                    controlRow(79, buildList {
                        if (field.active) add(careerText("report_search_submit") to { requestArchive(0, archiveQuery) })
                        add(careerText("current_report") to ::toggleReportArchive)
                    })
                } else {
                    val buttonWidth = (span / 3).coerceAtLeast(1)
                    addRenderableWidget(D.button(font, left, 55, buttonWidth, 20, periodLabel(period), action = ::cyclePeriod))
                    addRenderableWidget(D.field(font, left + buttonWidth + 4, 55, (span - buttonWidth - 4).coerceAtLeast(1),
                        20, careerText("period_input." + period.key), 82).also {
                        it.value = periodInput
                        it.active = period != Period.CAREER
                        it.setOnChange { value -> periodInput = value }
                    })
                    controlRow(79, listOf(
                        careerText("generate") to ::generate,
                        careerText("saved_reports") to ::toggleReportArchive,
                        careerText(if (immersive) "archive_mode" else "story_mode") to ::toggleImmersive
                    ))
                }
            }
            Page.CHRONICLE -> {
                val editing = memorialId
                if (editing != null) {
                    addRenderableWidget(D.field(font, left, 55, span, 20, careerText("chronicle_date_input"), 10).also {
                        it.value = memorialDate
                        it.setOnChange { value -> memorialDate = value }
                    })
                    controlRow(79, listOf(
                        careerText("chronicle_date_save") to { saveMemorialDate(editing) },
                        Component.translatable("gui.cancel") to ::closeMemorialDate
                    ))
                } else {
                    val buttonWidth = (span / 4).coerceAtLeast(1)
                    addRenderableWidget(D.field(font, left, 55, (span - buttonWidth - 4).coerceAtLeast(1), 20,
                        careerText("chronicle_input"), 96).also {
                        it.value = chronicleDraft
                        it.setOnChange { value -> chronicleDraft = value }
                    })
                    addRenderableWidget(D.button(font, left + span - buttonWidth, 55, buttonWidth, 20,
                        careerText("chronicle_add")) {
                        val draft = chronicleDraft.trim()
                        if (draft.isNotEmpty() && request("chronicle_add", draft)) pendingChronicle = draft
                    })
                    controlRow(79, listOf(
                        careerText(if (showChronicleEvents) "chronicle_personal" else "chronicle_all") to {
                            showChronicleEvents = !showChronicleEvents; rebuildWidgets()
                        }
                    ))
                }
            }
        }
        pane = addRenderableWidget(ArchivePane(font, careerText(page.key), { accent }, true).also {
            it.place(left, 105, span, height - 134)
            it.backdrop = observatory.glass
            it.actionSurface = ArchiveButton.Surface(observatory::control)
        })
        controlRow(height - 24, listOf(
            careerText(if (quiet) "sound_on" else "sound_off") to { quiet = !quiet; rebuildWidgets() },
            careerText(if (reduced) "motion_on" else "motion_off") to {
                ShanhaiLoadingPreferences.setReduceMotion(!ShanhaiLoadingPreferences.reduceMotion()); rebuildWidgets()
            },
            Component.translatable("gui.back") to ::onClose
        ))
        refresh(false)
        reading.remove(page)?.let(pane::restoreReading)
    }

    private var pendingChronicle = ""
    private var pendingMemorialDate: Pair<String, String>? = null

    override fun tick() {
        val next = PersonnelClient.snapshot
        if (next !== snapshot) {
            val wasArchive = archiveOnly
            val oldReport = report.getString("id")
            val oldAssistance = assistance()
            if (next != null && !next.getBoolean("unavailable") && !next.getBoolean("archiveWritePending")) {
                val previous = previousTrainingReceipt
                previousTrainingReceipt = next
                val attempt = previous?.getCompound("courses")
                if (page == Page.TRAINING && previous != null && attempt != null &&
                    PersonnelTraining.completionCue(attempt, previous, next) == PersonnelClient.Cue.TRAINING_COMPLETE) {
                    newCertificate = attempt.getString("active")
                    certificateShownAt = D.now()
                }
            }
            snapshot = next
            val waitingForCourse = pendingAction.startsWith("course_")
            val result = next?.getCompound("actionResult")
            val courseReply = waitingForCourse && result != null && result.getString("action") == pendingAction &&
                result.getString("value") == pendingValue
            if (courseReply && result?.getBoolean("accepted") == false) status = careerText("course_rejected")
            if (page == Page.TRAINING && pendingAction == "stellar_link") {
                next?.getString("linkError")?.takeIf(String::isNotEmpty)?.let {
                    status = Component.translatable("gt_shanhai.personnel.$it")
                }
            }
            if (page == Page.TRAINING && selection == null) selection = PersonnelTraining.activeCourseId(next)
            if (!waitingForCourse || courseReply) pendingAt = 0
            if (next?.getBoolean("unavailable") == true) status = careerText("unavailable")
            if (oldReport != report.getString("id")) {
                reportChapter = Chapter.INTRO
                historyPeriod = null
                timelineMonth = null
                timelineKind = null
                archiveOnly = false
                archiveResult = null
                autoPlayAt = 0
            }
            if (pendingAction == "report_open" && report.getString("id").isNotBlank()) archiveOnly = false
            if (pendingAt == 0L) {
                pendingAction = ""
                pendingValue = ""
            }
            pendingMemorialDate?.let { (id, date) ->
                if (next.records("chronicle").any { it.getString("id") == id && it.getString("memorialDate") == date }) {
                    pendingMemorialDate = null
                    if (memorialId == id && page == Page.CHRONICLE) {
                        closeMemorialDate()
                        return
                    }
                }
            }
            if (pendingChronicle.isNotEmpty() && next.records("chronicle").any { it.getString("text") == pendingChronicle }) {
                if (chronicleDraft.trim() == pendingChronicle) chronicleDraft = ""
                pendingChronicle = ""
                rebuildWidgets()
                return
            }
            if ((oldAssistance != assistance() && page == Page.TRAINING) || (wasArchive != archiveOnly && page == Page.REPORTS)) {
                rebuildWidgets()
            } else refresh()
        }
        if (archiveRequest != null && D.now() - archiveRequestedAt > 5_000L) {
            archiveRequest = null
            if (page == Page.REPORTS && archiveOnly) {
                status = careerText("retry")
                refresh()
            }
        }
        if (pendingAt != 0L && D.now() - pendingAt > if (pendingAction == "report_generate") 30_000L else 5_000L) {
            pendingAt = 0
            pendingAction = ""
            pendingValue = ""
            pendingMemorialDate = null
            status = careerText("retry")
            refresh()
        }
        if (page == Page.REPORTS && immersive && autoPlayAt != 0L && D.now() >= autoPlayAt) stepChapter(1)
    }

    private fun controlRow(y: Int, controls: List<Pair<Component, () -> Unit>>) {
        val cell = (span / controls.size).coerceAtLeast(1)
        controls.forEachIndexed { i, (label, action) ->
            addRenderableWidget(ArchiveButton(font, left + i * cell, y, (cell - 3).coerceAtLeast(1), 19, label,
                { accent }, { y == 31 && i == page.ordinal }) {
                play(PersonnelClient.Cue.CLICK)
                action()
            }.also {
                it.surface = ArchiveButton.Surface(observatory::control)
                it.reduceMotion = { reduced }
            })
        }
    }

    private fun changePage(next: Page) {
        if (page == next) return
        if (::pane.isInitialized) reading[page] = pane.readingPosition()
        page = next
        query = ""
        immersive = false
        favoriteOnly = false
        selection = if (page == Page.TRAINING) PersonnelTraining.activeCourseId(snapshot) else null
        memorialId = null
        autoPlayAt = 0
        status = null
        rebuildWidgets()
    }

    private fun refresh(keep: Boolean = true) {
        if (!::pane.isInitialized) return
        pane.replace(buildList {
            status?.let { add(line("status", it, D.ALERT)) }
            if (pendingAt != 0L) add(line("pending", careerText("pending"), D.MUTED))
            when {
                snapshot == null -> add(line("loading", careerText("pending")))
                snapshot?.getBoolean("unavailable") == true -> add(action("retry", careerText("retry")) { request("refresh") })
                snapshot?.getBoolean("archiveWritePending") == true ->
                    add(action("archive_pending", careerText("write_pending")) { request("refresh") })
                else -> when (page) {
                    Page.TRAINING -> training(this)
                    Page.HONORS -> if (exhibitedHonor != null) honorExhibit(this) else honors(this)
                    Page.REPORTS -> reports(this)
                    Page.CHRONICLE -> chronicle(this)
                }
            }
        }, keep)
    }

    private fun request(action: String, value: String = ""): Boolean {
        if (pendingAt != 0L) return false
        pendingAt = D.now()
        pendingAction = action
        pendingValue = value
        status = null
        PersonnelClient.send(action, value)
        refresh()
        return true
    }

    private fun training(rows: MutableList<ArchivePane.Block>) {
        val state = snapshot?.getCompound("courses")
        val all = state.records("catalog")
        if (all.isEmpty()) {
            rows += line("empty", careerText("training_empty"))
            return
        }
        rows += line("total", careerText("training_count", all.count { it.getString("status") in completedCourses }, all.size))
        val current = PersonnelTraining.activeCourseId(snapshot)
        val catalog = all.filter { course ->
            val id = course.getString("id")
            id == current || (!favoriteOnly || course.getBoolean("favorite")) && matches(courseName(course).string, id)
        }.sortedBy { it.getString("id") != current }
        if (catalog.isEmpty()) rows += line("no_results", careerText("no_results"))
        catalog.forEach { course ->
            val id = course.getString("id")
            val stateName = course.getString("status").key()
            val recipeViewerMissing = id == "UUG-IND-005" && !PersonnelTraining.recipeViewerAvailable()
            val reason = course.getString("lockReason").ifBlank { if (recipeViewerMissing) "recipe_viewer" else "" }
            val displayStatus = if (reason.isNotBlank() && stateName == "available") "locked" else stateName
            val qualified = course.getLong("certifiedAt")
            val visual = when (id) {
                "UUG-ADV-001" -> "stellar"
                "UUG-ADV-002" -> "guixu"
                "UUG-ADV-003" -> "imagination"
                "UUG-IND-003", "UUG-IND-004", "UUG-IND-005" -> "research"
                "UUG-IND-006", "UUG-IND-007", "UUG-IND-008", "UUG-IND-009", "UUG-IND-010" -> "industrial"
                else -> "humanistic"
            }
            rows += card("course.$id", courseName(course), careerText("training_progress", courseStatus(displayStatus),
                course.getInt("observed"), course.getInt("passed"), course.getInt("total")), visual, selected = selection == id) {
                selection = id.takeUnless { it == selection }
                refresh()
            }
            if (selection != id) return@forEach
            rows += line("$id.description", courseText(course, "description"))
            val department = course.getString("department")
            if (department.isNotBlank()) rows += line("$id.department", departmentLabel(department))
            rows += line("$id.version", careerText("definition_version", course.getInt("version")))
            if (reason.isNotBlank()) rows += line("$id.lock",
                Component.translatableWithFallback("gt_shanhai.personnel.course.lock." + reason, reason), D.ALERT)
            course.getString("next").takeIf(String::isNotBlank)?.let { next ->
                rows += line("$id.next", Component.translatable("gt_shanhai.personnel.training.current")
                    .append(" · ").append(PersonnelTraining.stepLabel(next)), D.CYAN)
                if (id == current && state?.getCompound("demonstrations")?.contains(next) == true) {
                    rows += line("$id.demonstration", Component.translatable("gt_shanhai.personnel.training.status.demonstrated"), D.MUTED)
                }
            }
            if (stateName in setOf("in_progress", "paused")) rows += courseProgress(id, course)
            if (qualified > 0) {
                rows += courseSeal(id)
                rows += line("$id.certified", careerText("training_certified", date(qualified), course.getString("certificateId")))
                val receipts = course.getCompound("certificate").getCompound("receipts")
                for (step in receipts.allKeys.sortedBy { receipts.getCompound(it).getLong("at") }) {
                    val proof = receipts.getCompound(step).getString("proof")
                    if (proof.isNotBlank()) rows += line("$id.proof.$step", careerText("proof", code(proof)), D.MUTED)
                }
            }
            val legacy = course.getInt("legacyEvidence")
            if (legacy > 0) rows += line("$id.legacy", careerText("training_legacy", legacy), D.MUTED)
            when (stateName) {
                "available", "updated", "skipped", "passed", "review", "awaiting_assessment", "observation_complete", "practice_complete", "partial" ->
                    if (reason.isBlank()) rows += action("$id.start",
                        careerText(if (stateName == "available") "start_course" else "revisit_course")) {
                        request("course_start", id)
                    }
                "paused" ->
                    if (reason.isBlank()) rows += action("$id.resume", careerText("resume_course")) { request("course_resume", id) }
                "in_progress" -> rows += action("$id.pause", careerText("pause_course")) { request("course_pause", id) }
            }
            if (reason.isBlank() && course.getBoolean("assessment") && stateName in assessmentEntryStates) {
                val label = if (course.getCompound("exam").getLong("finishedAt") > 0) "reassess_course" else "assess_course"
                rows += action("$id.assess", careerText(label)) { request("course_assess", id) }
            }
            if (id == current) {
                val skip = Component.translatable("gt_shanhai.personnel.training.skip")
                rows += action("$id.skip_step", skip) {
                    confirm(skip, careerText("skip_confirm")) { request("course_skip_step", id) }
                }
                rows += action("$id.skip", careerText("skip_course")) {
                    confirm(careerText("skip_course"), careerText("skip_confirm")) { request("course_skip", id) }
                }
            }
            if (reason.isBlank()) addPracticeActions(rows, id, course)
            rows += action("$id.favorite", favoriteLabel(course)) { request("course_favorite", id) }
        }
        rows += action("training_announcements", careerText("training_announcements")) {
            minecraft?.let { KnowledgeScreens.open(it, CultureScreen("announcements")) }
        }
        rows += action("training_notes", careerText("training_notes")) {
            val client = minecraft ?: return@action
            KnowledgeScreens.open(client, GuideNotebookScreen(
                { note -> KnowledgeAccess.open(GuideDestination(GuideId.parse(note.document), note.anchor)) },
                { KnowledgeAccess.open(it) }, {}, observatory))
        }
    }

    private fun courseSeal(id: String): ArchivePane.Block {
        val label = careerText("event.certification_issued")
        return ArchivePane.Block("$id.seal", 32, emptyList()) { g, x, y, _, _, now ->
            val reveal = if (!reduced && id == newCertificate) ((now - certificateShownAt) / 800.0).coerceIn(0.0, 1.0) else 1.0
            StellarResearchVectors.seal(g, x + 15.0, y + 15.0, 30.0, reveal, 255)
            D.label(g, font, label, x + 36, y + 11, pane.contentWidth - 36, D.GOLD)
        }
    }

    private fun addPracticeActions(rows: MutableList<ArchivePane.Block>, id: String, course: CompoundTag) {
        when (id) {
            "UUG-IND-003" -> if (PersonnelTraining.knowledgeAvailable()) {
                rows += action("$id.practice", careerText("practice_knowledge")) {
                    if (!PersonnelTraining.openKnowledge()) {
                        status = Component.translatable("gt_shanhai.personnel.guide_unavailable")
                        refresh()
                    }
                }
            } else {
                rows += line("$id.practice.unavailable", Component.translatable("gt_shanhai.personnel.guide_unavailable"), D.MUTED)
            }
            "UUG-IND-004" -> rows += action("$id.practice", careerText("practice_research")) {
                request("stellar_link", "research")
            }
            "UUG-IND-005", "UUG-IND-006" -> if (PersonnelTraining.recipeViewerAvailable() && !PersonnelTraining.targetItem().isEmpty) {
                rows += action("$id.practice", careerText("practice_recipe")) {
                    if (!PersonnelTraining.openRecipe()) { status = careerText("recipe_unavailable"); refresh() }
                }
            }
            "UUG-IND-007" -> if (PersonnelTraining.structurePreviewAvailable()) {
                rows += action("$id.practice", careerText("practice_structure")) {
                    if (!PersonnelTraining.openStructurePreview()) {
                        status = Component.translatable("gt_shanhai.personnel.guide_unavailable")
                        refresh()
                    }
                }
            }
            "UUG-ADV-002" -> addKnowledgeLink(rows, id, "gt_shanhai:guixu#overview")
        }
        if (id in setOf("UUG-IND-007", "UUG-ADV-001")) {
            rows += action("$id.site", Component.translatable("gt_shanhai.personnel.service.engineering")) {
                val certification = course.getString("next") in setOf("structure_certify", "stellar_training_certification")
                request("stellar_link", if (certification) "research" else "terminal")
            }
        }
        if (id in setOf("UUG-IND-004", "UUG-IND-007", "UUG-ADV-001") && !course.getBoolean("assessing")) {
            val label = Component.translatable("gt_shanhai.star_lifter.terminal.training.title_short").append(" · ")
                .append(Component.translatable("gt_shanhai.star_lifter.terminal.training.simulated"))
            rows += action("$id.simulator", label) {
                request("stellar_link", "training")
            }
        }
    }

    private fun courseProgress(id: String, course: CompoundTag): ArchivePane.Block {
        val total = course.getInt("total").coerceAtLeast(1)
        val verified = course.getInt("passed")
        val observed = verified + course.getInt("observed")
        val resolved = observed + course.getInt("skipped")
        return ArchivePane.Block("$id.progress", 10, emptyList()) { g, x, y, _, _, _ ->
            val width = pane.contentWidth
            val full = x + (width * verified / total).coerceIn(0, width)
            val seen = x + (width * observed / total).coerceIn(0, width)
            val skipped = x + (width * resolved / total).coerceIn(0, width)
            g.fill(x, y + 2, x + width, y + 6, D.WELL)
            g.fill(x, y + 2, full, y + 6, D.CYAN)
            g.fill(full, y + 2, seen, y + 6, D.VIOLET)
            g.fill(seen, y + 2, skipped, y + 6, D.MUTED)
        }
    }

    private fun honors(rows: MutableList<ArchivePane.Block>) {
        val earned = snapshot.records("honorArchive")
        val earnedIds = earned.mapTo(hashSetOf()) { it.getString("id") }
        val catalog = earned + snapshot.records("honorCatalog").filterNot { it.getString("id") in earnedIds }
        if (immersive) rows += artwork("memorial", careerText("honors"), "humanistic", 72)
        rows += line("honor_scope", careerText("honor_scope"))
        val filtered = catalog.filter { honor ->
            (!favoriteOnly || honor.getBoolean("favorite")) && matches(personnelHonorName(honor).string,
                honor.getString("id"), seriesLabel(honor.getString("series")).string, departmentLabel(honor.getString("department")).string) &&
                when (honorFacet) {
                    0 -> true
                    4 -> (honor.getString("id") in earnedIds) == (honorFilter == "earned")
                    else -> honor.getString(facets[honorFacet - 1]) == honorFilter
                }
        }.let { cards ->
            if (oldestFirst) cards.sortedBy { it.getLong("at") } else cards.sortedByDescending { it.getLong("at") }
        }
        if (filtered.isEmpty()) rows += line("empty", careerText(if (catalog.isEmpty()) "honor_empty" else "no_results"))
        filtered.forEach { honor ->
            val id = honor.getString("id")
            val earnedHere = id in earnedIds
            val series = honor.getString("series").key()
            val grade = honor.getString("tier").takeIf(String::isNotBlank) ?: "r1"
            val label = if (earnedHere) honorDate(honor, grade) else careerText("honor_pending", tierLabel(grade))
            rows += card("honor.$id", personnelHonorName(honor), label, series, grade,
                if (immersive) 58 else 39, selection == id) {
                selection = id.takeUnless { it == selection }
                replayStarted = D.now()
                refresh()
            }
            if (selection != id) return@forEach
            honorDetails(rows, honor, earnedHere)
            if (earnedHere) {
                rows += action("$id.exhibit", careerText("honor_exhibit")) {
                    reading[page] = pane.readingPosition()
                    exhibitedHonor = id
                    replayHonor()
                    rebuildWidgets()
                }
                rows += action("$id.favorite", favoriteLabel(honor)) { request("honor_favorite", id) }
                rows += action("$id.feature", careerText(if (honor.getBoolean("representative")) "feature_remove" else "feature")) {
                    request("honor_feature", id)
                }
                rows += action("$id.replay", careerText("replay")) {
                    replayHonor()
                    pane.reveal("honor.$id")
                }
            }
        }
    }

    private fun honorDate(honor: CompoundTag, grade: String) =
        careerText("honor_awarded", tierLabel(grade), date(honor.getLong("at"), configuredZone()))

    private fun honorDetails(rows: MutableList<ArchivePane.Block>, honor: CompoundTag, earned: Boolean) {
        val id = honor.getString("id")
        rows += line("$id.description", Component.translatableWithFallback("gt_shanhai.personnel.honor.$id.description", id))
        rows += line("$id.series", seriesLabel(honor.getString("series")))
        honor.getString("department").takeIf(String::isNotBlank)?.let { rows += line("$id.department", departmentLabel(it)) }
        rows += line("$id.version", careerText("definition_version", honor.getInt("version")))
        if (earned) {
            for ((field, label) in listOf("source" to "source", "project" to "project", "subject" to "subject", "evidenceId" to "proof")) {
                honor.getString(field).takeIf(String::isNotBlank)?.let { rows += line("$id.$label", careerText(label, code(it))) }
            }
            val zone = configuredZone()
            if (honor.getBoolean("historical")) {
                rows += line("$id.historical", careerText("historical", date(honor.getLong("at"), zone)), D.MUTED)
                val archivedAt = honor.getLong("observedAt")
                if (archivedAt > 0L) rows += line("$id.archived", careerText("award_recorded", date(archivedAt, zone)), D.MUTED)
            }
            if (honor.getString("evidence") == "observed") rows += line("$id.observed", careerText("observed"), D.MUTED)
        }
        addKnowledgeLink(rows, id, honor.getString("knowledge").ifBlank { projectGuide(projectReference(honor)) })
    }

    private fun honorExhibit(rows: MutableList<ArchivePane.Block>) {
        val honor = snapshot.records("honorArchive").firstOrNull { it.getString("id") == exhibitedHonor }
        if (honor == null) {
            rows += line("empty", careerText("honor_empty"))
            return
        }
        val size = minOf(pane.contentWidth - 12, (pane.height * .60f).toInt(), 192).coerceAtLeast(32)
        rows += artwork("exhibit", personnelHonorName(honor), honor.getString("series"), size, true)
        rows += line("awarded", honorDate(honor, honor.getString("tier").ifBlank { "r1" }), accent)
        honorDetails(rows, honor, true)
    }

    private fun replayHonor() {
        replayStarted = D.now()
        play(PersonnelClient.Cue.HONOR_REPLAY)
    }

    private fun reports(rows: MutableList<ArchivePane.Block>) {
        if (archiveOnly) {
            val result = archiveResult
            val archived = if (result == null) snapshot.records("reportArchive") else result.records("rows")
            val pages = result?.getInt("pageCount") ?: snapshot?.getInt("reportArchivePages") ?: 0
            val index = result?.getInt("page") ?: 0
            val submitted = result?.getString("request")?.substringAfter(':').orEmpty()
            if (archiveRequest != null) rows += line("archive_pending", careerText("pending"), D.MUTED)
            if (archived.isEmpty()) rows += line("empty", careerText(if (submitted.isBlank()) "reports_empty" else "report_search_empty"))
            if (pages > 1) {
                rows += line("archive_page", careerText("report_archive_page", index + 1, pages))
                if (index > 0) rows += action("archive_previous", careerText("report_archive_previous")) { requestArchive(index - 1, submitted) }
                if (index + 1 < pages) rows += action("archive_next", careerText("report_archive_next")) { requestArchive(index + 1, submitted) }
            }
            archived.forEach { item ->
                val zone = personnelReportZone(item.getString("zone"))
                rows += action("saved." + item.getString("id"), careerText("saved_report",
                    careerText("period." + item.getString("kind")), date(item.getLong("from"), zone), date(item.getLong("generatedAt"), zone))) {
                    request("report_open", item.getString("id"))
                }
            }
            return
        }
        val data = report
        if (data.getString("id").isBlank()) {
            rows += artwork("report_cover", PersonnelObservatory.text("report_cover"), "stellar", 82)
            rows += line("empty", careerText("reports_empty"))
            rows += line("report_scope", PersonnelObservatory.text("report_scope"), D.BODY)
            return
        }
        val zone = zone()
        val events = data.records("events")
        val counts = reportCounts(data)
        val available = chapters(data)
        if (reportChapter !in available) reportChapter = available.first()
        if (immersive) {
            rows += artwork("chapter_art", chapterLabel(reportChapter), reportChapter.series, 69)
            rows += line("chapter_index", careerText("chapter_index", available.indexOf(reportChapter) + 1, available.size))
            rows += action("autoplay", careerText(if (autoPlayAt != 0L) "pause_playback" else "start_playback")) {
                autoPlayAt = if (autoPlayAt == 0L) D.now() + playbackDelay() else 0L
                refresh()
            }
            rows += action("speed", careerText("speed", playbackRate)) {
                playbackRate = if (playbackRate == 4) 1 else playbackRate * 2
                if (autoPlayAt != 0L) autoPlayAt = D.now() + playbackDelay()
                refresh()
            }
            if (reportChapter != available.first()) rows += action("previous", careerText("previous_chapter")) { stepChapter(-1) }
            if (reportChapter != available.last()) rows += action("next", careerText("next_chapter")) { stepChapter(1) }
            val bookmarks = chapterBookmarks.getOrPut(data.getString("id")) { mutableSetOf() }
            rows += action("bookmark", careerText(if (reportChapter in bookmarks) "bookmark_remove" else "bookmark")) {
                if (!bookmarks.add(reportChapter)) bookmarks.remove(reportChapter)
                refresh()
            }
            reportSection(rows, reportChapter, data, events, counts, zone)
        } else {
            rows += line("title", careerText("report_title", careerText("period." + data.getString("kind")),
                careerText(if (data.getBoolean("sealed")) "report_sealed" else "report_preview")), D.TEXT)
            available.forEach { chapter ->
                rows += action("toc." + chapter.key, chapterLabel(chapter)) { pane.jumpTo("section." + chapter.key) }
            }
            available.forEach { chapter ->
                rows += line("section." + chapter.key, chapterLabel(chapter), accent)
                reportSection(rows, chapter, data, events, counts, zone)
            }
        }
        if (immersive) available.forEach { chapter ->
            val label = if (chapter in chapterBookmarks[data.getString("id")].orEmpty())
                careerText("bookmarked_chapter", chapterLabel(chapter)) else chapterLabel(chapter)
            rows += action("toc." + chapter.key, label) { selectChapter(chapter) }
        }
        exports(rows, data)
    }

    private fun reportSection(rows: MutableList<ArchivePane.Block>, chapter: Chapter, data: CompoundTag,
                              events: List<CompoundTag>, counts: Map<String, BigInteger>, zone: ZoneId) {
        when (chapter) {
            Chapter.INTRO -> {
                rows += line("intro", careerText("report_intro"), D.TEXT)
                val identity = data.getCompound("identity")
                identity.getString("name").takeIf(String::isNotBlank)?.let {
                    rows += line("employee.name", careerText("report_employee_name", code(it)))
                }
                identity.getString("employeeId").takeIf(String::isNotBlank)?.let {
                    rows += line("employee", Component.translatable("gt_shanhai.personnel.profile.number", code(it)))
                }
                identity.getString("rank").takeIf(String::isNotBlank)?.let {
                    val rank = Component.translatableWithFallback("gt_shanhai.personnel.rank." + it.key(), it)
                    rows += line("employee.rank", careerText("report_employee_rank", rank))
                }
                identity.getString("department").takeIf(String::isNotBlank)?.let {
                    rows += line("employee.department", careerText("report_employee_department", departmentLabel(it)))
                }
                identity.getLong("firstEntry").takeIf { it > 0L }?.let {
                    rows += line("employee.first_entry", Component.translatable("gt_shanhai.personnel.profile.date", date(it, zone)))
                }
                if (identity.isEmpty) rows += line("employee.unknown", careerText("report_employee_unknown"), D.MUTED)
                if (data.contains("fromTick")) rows += line("range", careerText("tick_range", data.getLong("fromTick"), data.getLong("toTick")))
                else rows += line("range", careerText("range", date(data.getLong("from"), zone), date(data.getLong("to"), zone)))
                rows += line("timezone", careerText("timezone", code(zone.id)))
                if (data.getBoolean("partial")) rows += line("coverage", careerText("coverage", date(data.getLong("coverageFrom"), zone)), D.ALERT)
                rows += line("event_count", careerText("event_count", data.getLong("eventCount")))
                if (data.contains("recordedDays", Tag.TAG_INT.toInt())) {
                    rows += line("recorded_days", careerText("recorded_days", data.getInt("recordedDays")), D.MUTED)
                }
            }
            Chapter.LETTER -> rows += line("letter", careerText(when {
                counts.keys.any { chapterFor(it) == Chapter.STELLAR } -> "letter_stellar"
                counts.keys.any { chapterFor(it) == Chapter.INDUSTRY } -> "letter_industry"
                else -> "letter_general"
            }), D.TEXT)
            Chapter.CREDENTIAL -> {
                rows += line("credential.id", careerText("report_id", code(data.getString("id"))))
                rows += line("credential.date", careerText("generated_at", date(data.getLong("generatedAt"), zone)))
                rows += line("credential.state", careerText(if (data.getBoolean("sealed")) "report_sealed" else "report_preview"))
            }
            Chapter.TIMELINE -> {
                rows += line("timeline_statement", careerText("timeline_statement"), D.MUTED)
                timeline(rows, events, zone)
            }
            Chapter.HISTORY -> reportHistory(rows, data, events, zone)
            else -> {
                val selected = counts.filterKeys { chapterFor(it) == chapter }
                val peak = selected.values.maxOrNull() ?: BigInteger.ZERO
                val roles = data.getCompound("roleCounts")
                val measured = data.getCompound("amounts")
                for ((kind, count) in selected) {
                    rows += metric("metric." + kind, eventLabel(kind), count, peak)
                    val recordsByRole = roles.getCompound(kind)
                    for (role in recordsByRole.allKeys.sorted()) {
                        val total = recordsByRole.getString(role).toBigIntegerOrNull() ?: continue
                        val label = Component.translatableWithFallback("gt_shanhai.personnel.career.role.$role", role)
                        rows += line("role.$kind.$role", careerText("role_total", label, total.toString()), D.MUTED)
                    }
                    val values = measured.getCompound(kind)
                    for (subject in values.allKeys.sorted().take(24)) {
                        val amount = values.getString(subject).takeIf(String::isNotBlank) ?: continue
                        rows += line("amount.$kind.$subject", careerText("measured_amount", eventLabel(kind), code(subject), code(amount)))
                    }
                }
                events.filter { chapterFor(it) == chapter }.take(24).forEachIndexed { i, row ->
                    rows += eventRow(chapter.key + ".$i", row, zone)
                }
            }
        }
    }

    private fun reportHistory(rows: MutableList<ArchivePane.Block>, data: CompoundTag,
                              events: List<CompoundTag>, zone: ZoneId) {
        val periods = data.records("periodBreakdown")
        val peak = periods.maxOfOrNull { it.getInt("eventCount") } ?: return
        val kind = data.getString("kind")
        for (period in periods) {
            val label = period.getString("period")
            val id = "history.$label"
            val count = period.getInt("eventCount")
            val caption = careerText("report_history_bucket", code(label), count, period.getInt("recordedDays"))
            val expanded = historyPeriod == label
            val control = ArchivePane.Action(id, caption, 0, 0, pane.contentWidth, 29) {
                play(PersonnelClient.Cue.CLICK)
                historyPeriod = if (expanded) null else label
                selection = null
                autoPlayAt = 0L
                refresh()
            }.also { it.tooltip = true; it.cornerRadius = D.CONTROL_RADIUS }
            rows += ArchivePane.Block(id, 32, listOf(control)) { g, x, y, mx, my, now ->
                pane.hover(control, g, x, y, mx, my, now, accent, expanded, drawLabel = false)
                val track = (pane.contentWidth - 12).coerceAtLeast(1)
                D.label(g, font, caption, x + 6, y + 4, track, D.TEXT)
                D.box(g, x + 6, y + 18, track, 4, D.LINE, radius = 2f)
                if (count > 0) {
                    val pixels = ((count.toLong() * track) / peak).toInt().coerceAtLeast(1)
                    D.box(g, x + 6, y + 18, pixels, 4, accent, radius = 2f)
                }
            }
            if (!expanded) continue
            rows += line("$id.sample", careerText("history_sample"), D.MUTED)
            val sample = events.filter { event ->
                val at = event.getLong("at")
                if (at <= 0L) return@filter false
                val day = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
                label == when (kind) {
                    "month" -> day.toString()
                    "annual" -> YearMonth.from(day).toString()
                    else -> Year.from(day).toString()
                }
            }
            if (sample.isEmpty()) rows += line("$id.empty", careerText("no_results"), D.MUTED)
            sample.forEachIndexed { index, row -> rows += eventRow("$id.event.$index", row, zone) }
        }
    }

    private fun timeline(rows: MutableList<ArchivePane.Block>, events: List<CompoundTag>, zone: ZoneId) {
        fun month(row: CompoundTag): YearMonth? = row.getLong("at").takeIf { it > 0 }
            ?.let { YearMonth.from(Instant.ofEpochMilli(it).atZone(zone)) }
        val months = listOf(null) + events.mapNotNull(::month).distinct().sorted()
        val kinds = listOf(null) + events.map { it.getString("type") }.filter(String::isNotBlank).distinct().sorted()
        rows += action("timeline.month", careerText("month_filter", timelineMonth?.let { code(it.toString()) } ?: careerText("all"))) {
            timelineMonth = months[(months.indexOf(timelineMonth) + 1) % months.size]
            refresh()
        }
        rows += action("timeline.kind", careerText("type_filter", timelineKind?.let(::eventLabel) ?: careerText("all"))) {
            timelineKind = kinds[(kinds.indexOf(timelineKind) + 1) % kinds.size]
            refresh()
        }
        val filtered = events.filter {
            (timelineMonth == null || month(it) == timelineMonth) && (timelineKind == null || it.getString("type") == timelineKind)
        }
        if (filtered.isEmpty()) rows += line("timeline.empty", careerText("no_results"))
        filtered.sortedBy { it.getLong("at") }.forEachIndexed { i, row -> rows += eventRow("timeline.$i", row, zone) }
    }

    private fun chronicle(rows: MutableList<ArchivePane.Block>) {
        val zone = configuredZone()
        val manual = snapshot.records("chronicle")
        memorialId?.let { selected ->
            rows += line("memorial_date_help", careerText("chronicle_date_input"), D.MUTED)
            manual.firstOrNull { it.getString("id") == selected }?.let { entry ->
                rows += line("memorial_body", code(entry.getString("text")), D.TEXT)
            }
            return
        }
        val journal = if (showChronicleEvents) chronicleJournal() else emptyList()
        val projects = journal.map(::projectReference).filter(String::isNotEmpty).distinct().sorted()
        val project = chronicleProject?.takeIf { it in projects }
        if (projects.isNotEmpty()) {
            val label = when (project) {
                null -> careerText("all")
                "guixu", "stellar" -> seriesLabel(project)
                else -> code(project)
            }
            rows += action("chronicle.project", careerText("project_filter", label)) {
                chronicleProject = projects.getOrNull(projects.indexOf(project) + 1)
                selection = null
                refresh(false)
            }
        }
        val visibleMemories = if (project == null) manual else emptyList()
        val visibleEvents = if (project == null) journal else journal.filter { projectReference(it) == project }
        val entries = (visibleMemories.map { true to it } + visibleEvents.map { false to it }).sortedByDescending { (personal, row) ->
            val dated = if (personal) PersonnelCareerService.parseMemorialDate(row.getString("memorialDate")) else null
            dated?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: row.getLong("at")
        }
        if (entries.isEmpty()) rows += line("empty", careerText("chronicle_empty"))
        entries.forEachIndexed { index, (personal, row) ->
            if (personal) {
                val id = row.getString("id")
                val key = "memory.$id"
                rows += line("$key.label", careerText("chronicle_self", date(row.getLong("at"), zone)), accent)
                row.getString("memorialDate").takeIf(String::isNotEmpty)?.let {
                    rows += line("$key.date", careerText("chronicle_date_label", code(it)), accent)
                }
                rows += line("$key.body", code(row.getString("text")), D.TEXT)
                rows += action("$key.edit_date", careerText("chronicle_date_edit")) {
                    memorialId = id
                    memorialDate = row.getString("memorialDate")
                    status = null
                    rebuildWidgets()
                }
                rows += action("$key.delete", careerText("chronicle_remove")) {
                    confirm(careerText("chronicle_remove"), careerText("chronicle_remove_confirm")) {
                        request("chronicle_remove", row.getString("id"))
                    }
                }
            } else {
                val id = "entry." + row.getString("id").ifBlank { index.toString() }
                rows += eventRow(id, row, zone)
                if (selection == id) addKnowledgeLink(rows, id, projectGuide(projectReference(row)))
            }
        }
    }

    private fun chronicleJournal() = if (snapshot?.contains("chronicleEvents") == true) snapshot.records("chronicleEvents")
        else report.records("events")

    private fun projectReference(row: CompoundTag) = row.getString("project").ifBlank {
        when (row.getString("source")) {
            "guixu" -> "guixu"
            "starlifter", "stellar_certification" -> "stellar"
            else -> ""
        }
    }

    private fun projectGuide(project: String): String = when {
        project == "stellar" || project.startsWith("stellar_site_") -> "gt_shanhai:star_lifter#overview"
        project == "guixu" || project.startsWith("guixu_") -> "gt_shanhai:guixu#overview"
        else -> ""
    }

    private fun saveMemorialDate(id: String) {
        if (memorialDate.isNotEmpty() && PersonnelCareerService.parseMemorialDate(memorialDate) == null) {
            status = careerText("chronicle_date_invalid")
            refresh()
        } else if (request("chronicle_date", "$id:$memorialDate")) {
            pendingMemorialDate = id to memorialDate
        }
    }

    private fun closeMemorialDate() {
        memorialId = null
        status = null
        rebuildWidgets()
    }

    private fun exports(rows: MutableList<ArchivePane.Block>, data: CompoundTag) {
        rows += line("export_privacy", careerText("export_privacy"), D.MUTED)
        rows += action("privacy_dates", careerText(if (privacy.preciseDates) "export_dates_hide" else "export_dates_show")) {
            privacy = privacy.copy(preciseDates = !privacy.preciseDates); refresh()
        }
        rows += action("privacy_amounts", careerText(if (privacy.amounts) "export_amounts_hide" else "export_amounts_show")) {
            privacy = privacy.copy(amounts = !privacy.amounts); refresh()
        }
        PersonnelReportExport.Format.entries.forEach { format ->
            if (format == PersonnelReportExport.Format.SECTION && !immersive) return@forEach
            rows += action("export." + format.name, careerText("export." + format.name.key())) {
                if (!exporting) {
                    val client = minecraft ?: return@action
                    exporting = true
                    status = careerText("exporting")
                    refresh()
                    val section = if (format == PersonnelReportExport.Format.SECTION) reportChapter else null
                    val types = section?.takeUnless { it == Chapter.TIMELINE }?.let {
                        reportCounts(data).keys.filter { kind -> chapterFor(kind) == section }.toSet()
                    }
                    PersonnelReportExport.write(client, data, privacy, format, { eventLabel(it).string },
                        section?.let { chapterLabel(it).string }, types) { path ->
                        exporting = false
                        status = if (path == null) careerText("export_failed") else careerText("exported", code(path.fileName.toString()))
                        if (client.screen === this) refresh()
                    }
                }
            }
        }
    }

    private fun eventRow(id: String, row: CompoundTag, zone: ZoneId): ArchivePane.Block {
        val subject = row.getString("subject")
        val source = row.getString("source")
        val subjectLabel = when {
            subject.isEmpty() -> code(source)
            source == "stellar_certification" -> PersonnelEngineering.stellarName(subject, PersonnelEngineering.Category.CERTIFICATION)
            source == "stellar_research" -> PersonnelEngineering.stellarName(subject, PersonnelEngineering.Category.RESEARCH)
            else -> code(subject)
        }
        val label = careerText("event", date(row.getLong("at"), zone), eventLabel(row.getString("type")),
            subjectLabel)
        val details = careerText("source", code(source))
        for (field in listOf("role", "evidence")) row.getString(field).takeIf(String::isNotBlank)?.let {
            details.append(" · ").append(Component.translatableWithFallback("gt_shanhai.personnel.career.$field.$it", it))
        }
        row.getString("amount").takeIf(String::isNotBlank)?.let { details.append(" · ").append(code(it)) }
        row.getString("project").takeIf(String::isNotBlank)?.let {
            details.append("\n").append(careerText("project", code(it)))
        }
        row.getString("id").takeIf(String::isNotBlank)?.let { details.append("\n").append(careerText("proof", code(it))) }
        return if (selection == id) line(id, label.copy().append("\n").append(details), D.TEXT)
        else action(id, label) { selection = id; refresh() }
    }

    private fun addKnowledgeLink(rows: MutableList<ArchivePane.Block>, id: String, knowledge: String) {
        if (knowledge.isBlank()) return
        val destination = runCatching {
            GuideDestination(GuideId.parse(knowledge.removePrefix("doc:").substringBefore('#')),
                knowledge.substringAfter('#', "").ifBlank { null })
        }.getOrNull() ?: return
        if (GuideResources.library.canOpen(destination)) rows += action("$id.knowledge", careerText("knowledge_link")) {
            KnowledgeAccess.open(destination)
        }
    }

    private fun line(id: String, label: Component, color: Int = D.BODY): ArchivePane.Block {
        val content = NativeRichTextBlock.prepare(RichTextComponents.resolve(UiId("gt_shanhai", "personnel/career"), label),
            font, pane.contentWidth, D.TEXT_LEADING)
        val area = ArchivePane.TextArea(id, content, 0, emptyMap())
        return ArchivePane.Block(id, content.layout().height() + 8, emptyList(), listOf(area)) { g, x, y, _, _, _ ->
            content.draw(g, x, y, color, pane.selectionFor(area), D.LINE)
        }
    }

    private fun action(id: String, label: Component, run: () -> Unit): ArchivePane.Block {
        val control = ArchivePane.Action(id, label, 0, 0, pane.contentWidth, 20) { play(PersonnelClient.Cue.CLICK); run() }
            .also { it.tooltip = true }
        return ArchivePane.Block(id, 23, listOf(control)) { g, x, y, mx, my, now ->
            pane.hover(control, g, x, y, mx, my, now, accent)
        }
    }

    private fun card(id: String, title: Component, detail: Component, series: String, tier: String = "",
                     height: Int = 39, selected: Boolean, run: () -> Unit): ArchivePane.Block {
        val size = height - 9
        val control = ArchivePane.Action(id, title, 0, 0, pane.contentWidth, height) {
            play(PersonnelClient.Cue.CLICK); run()
        }.also { it.tooltip = true; it.hint = detail }
        return ArchivePane.Block(id, height + 4, listOf(control)) { g, x, y, mx, my, now ->
            pane.hover(control, g, x, y, mx, my, now, accent, selected, drawLabel = false, flatChrome = !immersive)
            val seconds = if (!reduced && selected && replayStarted != 0L) (now - replayStarted) / 1000.0
            else if (!reduced && isHovering(control, x, y, mx, my)) 0.48 + control.focus.value() * 0.72 else 1.2
            drawMark(g, x + 4, y + 4, size, series, seconds)
            D.label(g, font, title, x + size + 10, y + height / 2 - 9, pane.contentWidth - size - 14, D.TEXT)
            D.label(g, font, detail, x + size + 10, y + height / 2 + 3, pane.contentWidth - size - 14,
                tierColors[tier] ?: accent)
        }
    }

    private fun isHovering(control: ArchivePane.Action, x: Int, y: Int, mx: Int, my: Int) =
        pane.isMouseOver(mx.toDouble(), my.toDouble()) && control.contains((mx - x).toDouble(), (my - y).toDouble())

    private fun artwork(id: String, label: Component, series: String, height: Int, exhibit: Boolean = false): ArchivePane.Block =
        ArchivePane.Block(id, height + 25, emptyList()) { g, x, y, mx, _, now ->
            val center = x + pane.contentWidth / 2
            val parallax = if (reduced) 0 else ((mx - center).coerceIn(-180, 180) / 24f).roundToInt()
            D.box(g, x, y, pane.contentWidth, height + 21, D.WELL, D.LINE, 8f)
            val time = when {
                reduced -> 1.2
                exhibit -> (now - replayStarted) / 1000.0
                else -> .6 + sin(now / 900.0) * .6
            }
            drawMark(g, center - height / 2 + parallax, y + 2, height, series, time)
            D.label(g, font, label, x + 10, y + height + 5, pane.contentWidth - 20, accent, 1.1f)
        }

    private fun drawMark(g: GuiGraphics, x: Int, y: Int, size: Int, series: String, time: Double) {
        val mark = if (series in knownSeries) series else "humanistic"
        val drawn = ArchivePerformance.measure(ArchivePerformance.Stage.SVG) {
            GuideResources.vector(GuideId("gt_shanhai", "guide/shared/blueprints/personnel/$mark.svg"))
                ?.draw(g, time.coerceIn(0.0, 1.2), x.toFloat(), y.toFloat(), size.toFloat(), size.toFloat(),
                    x, maxOf(y, pane.y), x + size, minOf(y + size, pane.y + pane.height), emptyMap<String, Any>()) == true
        }
        if (!drawn) BrandClient.draw(g, BrandRegistry.GROUP, x.toFloat(), y.toFloat(), size.toFloat())
    }

    private fun metric(id: String, label: Component, count: BigInteger, peak: BigInteger): ArchivePane.Block =
        ArchivePane.Block(id, 29, emptyList()) { g, x, y, _, _, _ ->
            D.label(g, font, careerText("metric", label, count.toString()), x, y + 2, pane.contentWidth, D.TEXT)
            val pixels = if (peak.signum() > 0) count.multiply(BigInteger.valueOf(pane.contentWidth.toLong()))
                .divide(peak).toInt() else 0
            g.fill(x, y + 16, x + pane.contentWidth, y + 21, D.WELL)
            if (pixels > 0) g.fill(x, y + 16, x + pixels.coerceAtMost(pane.contentWidth), y + 21, accent)
        }

    private fun confirm(title: Component, message: Component, accept: () -> Unit) {
        val client = minecraft ?: return
        KnowledgeScreens.open(client, ConfirmScreen({ decision ->
            ForgeHooksClient.popGuiLayer(client)
            if (decision) accept()
        }, title, message))
    }

    private fun toggleImmersive() {
        if (page == Page.REPORTS && !immersive && report.getString("id").isBlank()) return
        if (page == Page.REPORTS && !immersive) reportReading = pane.readingPosition()
        immersive = !immersive
        autoPlayAt = 0
        rebuildWidgets()
        if (page == Page.REPORTS && !immersive) {
            reportReading?.let(pane::restoreReading)
            reportReading = null
        }
    }

    private fun toggleReportArchive() {
        archiveOnly = !archiveOnly
        autoPlayAt = 0
        status = null
        rebuildWidgets()
    }

    private fun requestArchive(page: Int, query: String) {
        if (archiveRequest != null) return
        val request = "$page:${query.trim()}"
        archiveRequest = request
        archiveRequestedAt = D.now()
        status = null
        PersonnelClient.send("report_archive", request)
        refresh()
    }

    internal fun receiveArchive(result: CompoundTag) {
        if (archiveRequest != result.getString("request")) return
        archiveRequest = null
        archiveResult = result
        if (page == Page.REPORTS && archiveOnly) refresh(false)
    }
    private fun toggleFavorites() { favoriteOnly = !favoriteOnly; rebuildWidgets() }
    private fun assistance() = snapshot?.getCompound("courses")?.getString("assistance").orEmpty().ifBlank { "standard" }

    private fun cycleAssistance() {
        val modes = listOf("full", "standard", "light", "independent")
        request("course_assistance", modes[(modes.indexOf(assistance()) + 1) % modes.size])
    }

    private fun cycleHonorFilter() {
        val data = snapshot.records("honorArchive") + snapshot.records("honorCatalog")
        val available = facets.flatMapIndexed { index, key ->
            data.map { it.getString(key) }.filter(String::isNotBlank).distinct().sorted().map { index + 1 to it }
        }
        val options = listOf(0 to "", 4 to "earned", 4 to "pending") + available
        val next = options[(options.indexOf(honorFacet to honorFilter) + 1) % options.size]
        honorFacet = next.first
        honorFilter = next.second
        rebuildWidgets()
    }

    private fun facetLabel(): Component = when (honorFacet) {
        1 -> seriesLabel(honorFilter)
        2 -> departmentLabel(honorFilter)
        3 -> tierLabel(honorFilter)
        4 -> careerText(if (honorFilter == "earned") "earned" else "unearned")
        else -> careerText("all")
    }

    private fun cyclePeriod() {
        period = Period.entries[(period.ordinal + 1) % Period.entries.size]
        periodInput = yearFor(period)
        rebuildWidgets()
    }

    private fun yearFor(period: Period): String = when (period) {
        Period.ANNUAL -> Year.now(configuredZone()).toString()
        Period.MONTH -> YearMonth.now(configuredZone()).toString()
        else -> ""
    }

    private fun generate() {
        val input = periodInput.trim()
        val valid = runCatching {
            when (period) {
                Period.ANNUAL -> Year.parse(input).value in 1970..9999
                Period.ANNIVERSARY -> (input.toIntOrNull() ?: 0) in 1..100
                Period.MONTH -> YearMonth.parse(input).year in 1970..9999
                Period.CUSTOM -> {
                    val (start, end) = input.split(':').takeIf { it.size == 2 } ?: return@runCatching false
                    LocalDate.parse(start) <= LocalDate.parse(end)
                }
                Period.CAREER -> true
                Period.WORLD_PHASE -> {
                    val (rawStart, rawEnd) = input.split(':').takeIf { it.size == 2 } ?: return@runCatching false
                    val start = rawStart.toLongOrNull() ?: return@runCatching false
                    val end = rawEnd.toLongOrNull() ?: return@runCatching false
                    start >= 0 && end > start
                }
                else -> input.isNotBlank()
            }
        }.getOrDefault(false)
        if (!valid) {
            status = careerText("period_invalid", careerText("period_input." + period.key))
            play(PersonnelClient.Cue.FAILURE)
            refresh()
            return
        }
        request("report_generate", if (period == Period.CAREER) period.key else period.key + ":" + input)
    }

    private fun chapters(data: CompoundTag): List<Chapter> {
        val present = (reportCounts(data).keys.map(::chapterFor) + data.records("events").map(::chapterFor)).toSet()
        val collaborative = minecraft?.singleplayerServer == null
        return Chapter.entries.filter { chapter -> when (chapter) {
            Chapter.INTRO, Chapter.LETTER, Chapter.CREDENTIAL -> true
            Chapter.TIMELINE -> data.records("events").isNotEmpty()
            Chapter.HISTORY -> data.records("periodBreakdown").isNotEmpty()
            Chapter.TEAM -> collaborative && chapter in present
            else -> chapter in present
        } }
    }

    private fun chapterFor(event: CompoundTag): Chapter {
        val type = event.getString("type")
        return when {
            type == "official_milestone" && event.getString("source") == "starlifter" -> Chapter.STELLAR
            type == "official_milestone" && event.getString("source") == "guixu" -> Chapter.FRONTIER
            type in setOf("engineering_started", "engineering_milestone_reached", "engineering_fault_resolved") &&
                event.getString("project").startsWith("stellar_site_") -> Chapter.STELLAR
            type == "engineering_milestone_reached" && event.getString("project") == "guixu" -> Chapter.FRONTIER
            else -> chapterFor(type)
        }
    }

    private fun stepChapter(direction: Int) {
        val available = chapters(report)
        val index = available.indexOf(reportChapter) + direction
        if (index in available.indices) selectChapter(available[index], direction)
        else { autoPlayAt = 0; refresh() }
    }

    private fun selectChapter(chapter: Chapter, direction: Int = 1) {
        if (chapter == reportChapter) return
        reportChapter = chapter
        selection = null
        replayStarted = D.now()
        if (autoPlayAt != 0L) autoPlayAt = D.now() + playbackDelay()
        refresh(false)
        if (!reduced) pane.transition(D.now(), direction)
        play(PersonnelClient.Cue.REPORT_CHAPTER)
    }

    private fun playbackDelay() = 9500L / playbackRate
    private fun play(cue: PersonnelClient.Cue) { if (!quiet) PersonnelClient.sound(cue) }
    private fun matches(vararg terms: String) = query.trim().split(Regex("\\s+")).all { term ->
        terms.any { it.contains(term, ignoreCase = true) }
    }

    private fun zone(): ZoneId = personnelReportZone(if (snapshot?.contains("careerReport") == true)
        report.getString("zone") else configuredZone().id)
    private fun configuredZone(): ZoneId = personnelReportZone(snapshot?.getString("reportZone").orEmpty())
    private fun date(value: Long, zone: ZoneId = zone()): Component = if (value <= 0L) careerText("date_unknown")
        else code(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
            .withLocale(minecraft?.languageManager?.selected?.replace('_', '-')?.let(Locale::forLanguageTag) ?: Locale.getDefault())
            .withZone(zone).format(Instant.ofEpochMilli(value)))

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        val view = when (page) {
            Page.TRAINING -> PersonnelObservatory.View.TRAINING
            Page.HONORS -> PersonnelObservatory.View.HONORS
            Page.REPORTS -> if (immersive) PersonnelObservatory.View.RECALL else PersonnelObservatory.View.REPORTS
            Page.CHRONICLE -> PersonnelObservatory.View.CHRONICLE
        }
        observatory.draw(g, width, height, mouseX, mouseY, view, reduced)
        observatory.glass.panel(g, left, 5, span, 23, Material.FROSTED, 0f)
        if (page == Page.HONORS) {
            BrandClient.drawCeremonial(g, left + 3f, 7f, 20f, BrandClient.Tone.FOUNDING, 1f)
        } else BrandClient.draw(g, BrandRegistry.GROUP, left + 3f, 7f, 20f)
        val titleWidth = if (span >= 385) span / 2 else span - 33
        D.label(g, font, careerText(page.key), left + 27, 12, titleWidth, D.TEXT, 1.28f)
        if (span >= 385) observatory.slogan(g, font, left + span - 191, 13, 181, reduced)
        super.render(g, mouseX, mouseY, delta)
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean =
        super.mouseReleased(x, y, button) || if (::pane.isInitialized) pane.mouseReleased(x, y, button) else false

    fun openAt(next: Page) {
        if (next == page) return
        page = next
        query = ""
        immersive = false
        favoriteOnly = false
        selection = null
        status = null
    }

    override fun onClose() {
        if (exhibitedHonor != null) {
            exhibitedHonor = null
            replayStarted = 0
            rebuildWidgets()
            return
        }
        if (page == Page.REPORTS && immersive) {
            toggleImmersive()
            return
        }
        autoPlayAt = 0
        if (::pane.isInitialized) reading[page] = pane.readingPosition()
        ForgeHooksClient.popGuiLayer(minecraft)
    }
    override fun isPauseScreen() = false

    private fun chapterFor(kind: String): Chapter = when (kind.key()) {
        "world_joined" -> Chapter.ACTIVITY
        "knowledge_viewed", "knowledge_search", "knowledge_searched", "note_created", "knowledge_bookmarked" -> Chapter.KNOWLEDGE
        "training_completed", "training_started", "training_skipped", "training_step_verified", "certification_issued",
        "onboarding_completed", "rank_changed" -> Chapter.TRAINING
        "recipe_executed", "industrial_craft", "item_crafted", "machine_constructed" -> Chapter.INDUSTRY
        "research_completed", "research_points_earned", "research_points_spent" -> Chapter.RESEARCH
        "structure_certified", "engineering_started", "engineering_milestone_reached" -> Chapter.ENGINEERING
        "stellar_harvest_completed", "stellar_started", "stellar_complete", "stellar_structure_certified" -> Chapter.STELLAR
        "guixu_linked", "guixu_certified", "guixu_engine_linked", "guixu_nyarlathotep_linked", "guixu_horizon_inverted",
        "imagination_unlocked" -> Chapter.FRONTIER
        "honor_granted" -> Chapter.HONORS
        "joint_project_completed" -> Chapter.TEAM
        "engineering_fault_resolved" -> Chapter.RECOVERY
        else -> Chapter.INTRO
    }

    private fun courseName(course: CompoundTag) = courseText(course, "name")
    private fun courseText(course: CompoundTag, part: String): Component {
        val id = course.getString("id")
        return Component.translatableWithFallback("gt_shanhai.personnel.course." + id.key() + "." + part, id)
    }
    private fun courseStatus(key: String) = Component.translatableWithFallback("gt_shanhai.personnel.course.status.$key", key)
    private fun favoriteLabel(row: CompoundTag) = careerText(if (row.getBoolean("favorite")) "unfavorite" else "favorite")
    private fun seriesLabel(series: String) = Component.translatableWithFallback("gt_shanhai.personnel.career.series.${series.key()}", series)
    private fun departmentLabel(department: String) = Component.translatableWithFallback("gt_shanhai.personnel.department.$department", department)
    private fun tierLabel(tier: String) = Component.translatableWithFallback("gt_shanhai.personnel.career.tier.$tier", tier)
    private fun chapterLabel(chapter: Chapter) = careerText("chapter." + chapter.key)
    private fun periodLabel(period: Period) = careerText("period." + period.key)
    private fun code(value: String) = Component.literal(value)

    private companion object {
        val facets = listOf("series", "department", "tier")
        val knownSeries = setOf("industrial", "research", "stellar", "guixu", "imagination", "humanistic", "joint")
        val tierColors = mapOf("r1" to D.BODY, "r2" to 0xff82b9eb.toInt(), "r3" to D.GOLD, "r4" to 0xffd5c3a7.toInt(),
            "r5" to D.CYAN, "r6" to D.VIOLET, "r7" to 0xffa4cbb9.toInt())
        val completedCourses = setOf("PASSED", "OBSERVATION_COMPLETE", "PRACTICE_COMPLETE")
        val assessmentEntryStates = setOf("available", "updated", "skipped", "partial", "passed", "review", "awaiting_assessment")
    }
}

internal fun careerText(key: String, vararg values: Any): MutableComponent =
    Component.translatable("gt_shanhai.personnel.career.$key", *values)

internal fun personnelHonorName(honor: CompoundTag): Component {
    val id = honor.getString("id")
    return Component.translatableWithFallback("gt_shanhai.personnel.honor.$id.name", id)
}

internal fun eventLabel(kind: String): Component =
    Component.translatableWithFallback("gt_shanhai.personnel.career.event." + kind.key(), kind)

internal fun personnelReportZone(value: String): ZoneId = runCatching { ZoneId.of(value) }.getOrDefault(ZoneId.of("UTC"))

internal fun CompoundTag?.records(key: String): List<CompoundTag> {
    val entries = this?.getList(key, Tag.TAG_COMPOUND.toInt()) ?: return emptyList()
    return (0 until entries.size).map(entries::getCompound)
}

internal fun reportCounts(report: CompoundTag): Map<String, BigInteger> {
    val counts = report.getCompound("counts")
    return counts.allKeys.sorted().mapNotNull { key ->
        val count = counts.getString(key).toBigIntegerOrNull() ?: return@mapNotNull null
        (key to count).takeIf { count.signum() >= 0 }
    }.toMap()
}

private fun String.key() = lowercase(Locale.ROOT)
