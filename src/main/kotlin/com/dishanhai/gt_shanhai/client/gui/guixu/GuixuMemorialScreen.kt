// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui.guixu

import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.branding.BrandCollection
import com.dishanhai.gt_shanhai.client.guide.GuixuMemorialScore
import com.dishanhai.gt_shanhai.client.guide.GuideResources
import com.dishanhai.gt_shanhai.client.guide.KnowledgeAccess
import com.dishanhai.gt_shanhai.client.guide.KnowledgeScreens
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.common.culture.GuixuMemorial as Archive
import com.dishanhai.gt_shanhai.common.culture.GuixuMemorialNetwork
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveButton
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig as Config
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.GuixuMemorialQuality
import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuArchiveTheme.Surface
import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMemorialSky.Scene
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi
import com.dishanhai.sh_better_ui.client.blur.GlassStyle
import com.dishanhai.sh_better_ui.client.glass.GlassBlur
import com.dishanhai.sh_better_ui.client.glass.GuiRect
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.dishanhai.sh_better_ui.client.gui.scaled.UiTextField
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.dishanhai.sh_better_ui.config.ClientUiSettings
import com.dishanhai.uge.GuideId
import com.dishanhai.uge.GuideDestination
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.network.Connection
import net.minecraft.network.chat.Component
import net.minecraft.sounds.SoundEvents
import net.minecraft.util.FormattedCharSequence
import net.minecraftforge.client.ForgeHooksClient
import org.lwjgl.glfw.GLFW
import org.lwjgl.opengl.GL11C
import org.lwjgl.opengl.GL30C
import java.text.NumberFormat
import java.util.IdentityHashMap
import java.util.Locale
import java.util.WeakHashMap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/** A single Forge GUI layer owns the reader, its drawers and the whole audio visit. */
internal class GuixuMemorialScreen private constructor(private val terminalPhase: Component?,
    private var afterReturn: (() -> Unit)?) : Screen(label("title")) {
    private enum class Chapter { OVERVIEW, TIMELINE, PARTICIPATION, EVIDENCE, THANKS }
    private enum class Drawer { NONE, CONTENTS, MAP, EVIDENCE, SETTINGS, FILTER }
    private enum class View { STANDARD, READING, IMMERSIVE }
    private data class Reading(val chapter: Chapter, val page: Int, val offset: Int)
    private data class Evidence(val row: Archive.Row? = null, val receipt: Archive.Receipt? = null)
    private data class Rect(val x: Int, val y: Int, val w: Int, val h: Int) {
        val right get() = x + w
        val bottom get() = y + h
        fun contains(px: Double, py: Double) = px >= x && px < right && py >= y && py < bottom
    }
    private data class Line(val text: FormattedCharSequence, val top: Int, val size: Float, val height: Float, val color: Int,
        val paragraph: Int, val fragment: Int)
    private data class Anchor(val paragraph: Int, val fragment: Int, val placement: Int)
    private data class ClosingEvidence(val rect: Rect, val lines: List<Line>, val scroll: Int)
    private data class PreviousReading(val rect: Rect, val lines: List<Line>, val left: Int, val top: Int, val scroll: Int)
    private data class ReadingAction(val id: String, val top: Int, val bottom: Int,
        val timeline: Boolean, val execute: () -> Unit)
    private data class Control(val id: String, val text: Component, val active: Boolean = true, val action: () -> Unit)

    private val buttons = linkedMapOf<String, ArchiveButton>()
    private val fields = linkedMapOf<String, UiTextField>()
    private val historyBack = ArrayDeque<Reading>()
    private val historyForward = ArrayDeque<Reading>()
    private val chapterPositions = mutableMapOf<Chapter, Reading>()
    private val timelineIndices = IdentityHashMap<Archive.Row, Int>()
    private val map = GuixuMemorialMap()
    private val sky = GuixuMemorialSky()
    private var snapshot = Archive.Snapshot(Archive.State.LOADING)
    private var received = ArrayList<Archive.Row>()
    private var receipts = emptyList<Archive.Receipt>()
    private var direct = emptyList<Archive.Row>()
    private var spatial = emptyList<Archive.Row>()
    private var byType = emptyMap<Archive.Kind, List<Archive.Row>>()
    private var filteredRows = emptyList<Archive.Row>()
    private var filter: Archive.Kind? = null
    private var search = ""
    private var firstTick: Long? = null
    private var lastTick: Long? = null
    private var groupTicks = hashSetOf<Long>()
    private var readThanksAt = 0L
    private var thanksNoted = false
    private var expanding: Archive.Row? = null
    private var evidence: Evidence? = null
    private var returnDrawer = Drawer.NONE
    private var returnFocus = "back"
    private var returnBodyAction = ""
    private var returnViewFocus = ""
    private var returnMapFocus = ""
    private var chunkState: Archive.State? = null
    private var chunkIssue: Archive.State? = null
    private var total = -1
    private var request = 0L
    private var deadline = 0L
    private var started = 0L
    private var opening = false
    private var pressedKey = -1
    private var activeConnection: Connection? = null
    private var resumed: Reading? = null
    private var cover = true
    private var view = View.STANDARD
    private var brandTaps = 0
    private var brandTappedAt = 0L
    private var message: Component? = null
    private var messageUntil = 0L
    private var preview = false
    private var closed = false
    private var chapter = Chapter.OVERVIEW
    private var drawer = Drawer.NONE
    private var page = 0
    private var scroll = 0
    private var targetScroll = 0
    private var scrollGrab: Int? = null
    private var scrollOrigin = 0
    private var pressedAction: ReadingAction? = null
    private var focusedAction = ""
    private var contentHeight = 0
    private var lines = emptyList<Line>()
    private var previousReading: PreviousReading? = null
    private var actions = emptyList<ReadingAction>()
    private var panelLines = emptyList<Line>()
    private var evidenceScroll = 0
    private var evidenceHeight = 0
    private val paperSlide = Spring(Spring.HOVER)
    private val chapterMarker = Spring(Spring.HOVER)
    private val evidenceActions = linkedMapOf<String, Int>()
    private var evidenceShift = 0
    private var closingEvidence: ClosingEvidence? = null
    private var archivistHumor = false
    private var wide = false
    private var sideContents = false
    private var contrast = false
    private var body = Rect(0, 0, 1, 1)
    private var contents = body
    private var space = body
    private var overlay = body
    private var coverCard = body
    private var savedFocus = "enter"
    private var signature = label("signature")
    private var lastFrame = 0L
    private var averageFrame = 16f
    private var chapterChanged = 0L
    private var parallaxX = 0f
    private var parallaxY = 0f
    private var audioStatus: GuixuMemorialScore.Status? = null
    private val state get() = if (preview) Archive.State.PREVIEW else snapshot.state
    private val edge get() = if (contrast) 0xff788797.toInt() else GuixuArchiveTheme.RULE
    private val ink get() = if (contrast) -1 else GuixuArchiveTheme.TEXT
    private val accent get() = if (contrast) 0xffc3eeff.toInt() else GuixuArchiveTheme.LINK
    private val gold get() = if (contrast) 0xffffdc9f.toInt() else GuixuArchiveTheme.GOLD
    private val muted get() = if (contrast) 0xffd6e0ea.toInt() else GuixuArchiveTheme.MUTED
    private val cyan get() = accent
    private val stateInk get() = when (state) {
        Archive.State.ARCHIVED, Archive.State.UNARCHIVED -> gold
        Archive.State.FAILED, Archive.State.INCOMPATIBLE -> if (contrast) 0xffffc2ac.toInt() else 0xffeab19e.toInt()
        Archive.State.PREVIEW -> cyan
        else -> muted
    }
    private val reduceMotion get() = contrast || GuixuMaterials.reducedControls()
    private var leavingSince = 0L
    private var leaveQueued = false
    private val rows get() = if (preview) emptyList() else when (chapter) {
        Chapter.TIMELINE -> filteredRows
        Chapter.EVIDENCE -> snapshot.rows
        Chapter.PARTICIPATION -> direct
        else -> emptyList()
    }
    private val contextMap get() = wide && chapter != Chapter.THANKS
    private val mapVisible get() = !cover && (contextMap && drawer == Drawer.NONE || drawer == Drawer.MAP)
    private val toolsVisible get() = !cover && drawer == Drawer.NONE

    override fun init() {
        if (started == 0L) {
            started = Util.getMillis()
            activeConnection = minecraft?.connection?.connection
            resumed = activeConnection?.let(readingHistory::get)
            if (resumed != null) savedFocus = "resume"
            archivistHumor = java.util.concurrent.ThreadLocalRandom.current().nextInt(180) == 0
            opening = !GuixuMaterials.reducedControls() && !UiPreferences.configured().highContrast()
        }
        rebuild(savedFocus)
    }

    override fun resize(client: Minecraft, width: Int, height: Int) {
        savedFocus = focusId()
        val anchor = readingAnchor()
        previousReading = null
        super.resize(client, width, height)
        restoreAnchor(anchor)
    }

    private fun rebuild(focus: String = focusId()) {
        StarLifterProfile.begin("GuixuArchive.Layout", false).use { rebuildLayout(focus) }
    }

    private fun rebuildLayout(focus: String) {
        clearWidgets()
        setFocused(null)
        isDragging = false
        pressedAction = null
        scrollGrab = null
        buttons.clear()
        fields.clear()
        evidenceActions.clear()
        evidenceShift = 0
        contrast = UiPreferences.configured().highContrast()
        labelForState = label("state.${id(state)}")
        wide = view == View.STANDARD && width >= 1200 && height >= 220
        sideContents = view == View.STANDARD && width >= 900 && height >= 185
        if (sideContents && drawer == Drawer.CONTENTS) drawer = Drawer.NONE
        val margin = when {
            width < 450 -> 8
            view != View.STANDARD -> ((width - 704) / 2).coerceAtLeast(16)
            else -> ((width - 1536) / 2).coerceAtLeast(16)
        }
        val gap = if (width < 450) 4 else 12
        val available = (width - margin * 2).coerceAtLeast(1)
        val buttonHeight = if (height < 180) 16 else 22
        val modal = drawer == Drawer.EVIDENCE || drawer == Drawer.SETTINGS || drawer == Drawer.FILTER
        val header = buildList {
            add(Control("back", Component.translatable("gui.back"), action = ::leave))
            if (!cover && !sideContents && view != View.IMMERSIVE) {
                add(Control("contents", label(if (drawer == Drawer.CONTENTS) "hide_contents" else "contents")) {
                    toggle(Drawer.CONTENTS, "contents")
                })
            }
            if (!cover && view != View.IMMERSIVE && !contextMap) {
                add(Control("map", label(if (drawer == Drawer.MAP) "hide_map" else "map")) {
                    toggle(Drawer.MAP, "map")
                })
            }
            if (!cover) add(Control("reading", label("reading",
                Component.translatable(if (view != View.STANDARD) "options.on" else "options.off"))) {
                setView(if (view == View.IMMERSIVE) View.IMMERSIVE else View.READING, "reading")
            })
            add(Control("settings", label("settings")) { openOverlay(Drawer.SETTINGS, "settings.close") })
            if (cover || sideContents) add(muteControl())
            if (opening) add(Control("skip", label("skip"), action = ::finishOpening))
        }
        fun bar(controls: List<Control>, top: Int, columns: Int, leftEdge: Int = margin, span: Int = available) {
            controls.chunked(columns).forEachIndexed { row, band ->
                band.forEachIndexed { index, control ->
                    val unit = span + gap
                    val left = leftEdge + unit * index / band.size
                    val right = leftEdge + unit * (index + 1) / band.size - gap
                    button(control, left, top + row * (buttonHeight + 2), (right - left).coerceAtLeast(1), buttonHeight)
                }
            }
        }
        val headColumns = if (sideContents || available >= header.size * 74) header.size else minOf(4, maxOf(1, available / 68))
        val headHeight = ((header.size + headColumns - 1) / headColumns) * (buttonHeight + 2)
        val signed = height >= 155
        signature = if (signed) label("signature") else Component.empty()
        val headerTop = if (cover || sideContents) 12 else if (signed) 35 else 22
        val headWidth = if (cover || sideContents) minOf(header.size * 96, available) else available
        if (!modal && cover) {
            val backWidth = minOf(82, available / 3).coerceAtLeast(1)
            button(header.first(), margin, headerTop, backWidth, buttonHeight)
            val coverActions = header.drop(1)
            val actionWidth = minOf(coverActions.size * 92, available - backWidth - gap).coerceAtLeast(1)
            bar(coverActions, headerTop, coverActions.size, width - margin - actionWidth, actionWidth)
        } else if (!modal) bar(header, headerTop, headColumns, width - margin - headWidth, headWidth)
        val listCount = Archive.pageCount(rows.size)
        page = page.coerceIn(0, listCount - 1)
        val footer = buildList {
            add(Control("history_back", label("history_back"), historyBack.isNotEmpty()) { traverse(historyBack, historyForward) })
            add(Control("history_forward", label("history_forward"), historyForward.isNotEmpty()) { traverse(historyForward, historyBack) })
            if (listCount > 1) {
                add(Control("prev", label("previous_page"), page > 0) { move(chapter, page - 1) })
                add(Control("next", label("next_page"), page + 1 < listCount) { move(chapter, page + 1) })
            }
        }
        val footColumns = if (available >= 320) footer.size else 2
        val footHeight = if (cover || view == View.IMMERSIVE && listCount <= 1) 0
            else ((footer.size + footColumns - 1) / footColumns) * (buttonHeight + 2)
        val bottom = (height - footHeight - margin.coerceAtMost(12)).coerceAtLeast(0)
        val top = minOf(if (sideContents && !cover) 52 else headerTop + headHeight + 4, bottom - 2).coerceAtLeast(0)
        val paneHeight = (bottom - top - 4).coerceAtLeast(1)
        val left = (available * .18f).roundToInt().coerceIn(136, 230)
        val right = (available * .24f).roundToInt().coerceIn(242, 350)
        val full = Rect(margin, top, available, paneHeight)
        contents = if (sideContents) Rect(margin, top, left, paneHeight) else full
        val readingStart = if (sideContents) contents.right + gap else margin
        body = if (sideContents && chapter == Chapter.THANKS) {
            val span = minOf(568, (available - 2 * (left + gap)).coerceAtLeast(1))
            Rect((width - span) / 2, top, span, paneHeight)
        } else Rect(readingStart, top, full.right - readingStart - if (contextMap) right + gap else 0, paneHeight)
        space = if (drawer == Drawer.MAP) full
            else Rect(full.right - right, top, right, paneHeight.coerceAtMost(248))
        val windowWidth = if (drawer == Drawer.EVIDENCE) {
            if (wide) right else available
        } else minOf(464, available)
        val overlayX = if (drawer == Drawer.EVIDENCE) width - margin - windowWidth else (width - windowWidth) / 2
        overlay = Rect(overlayX, top, windowWidth, paneHeight)
        val coverWidth = minOf(612, available)
        val coverHeight = minOf(350, paneHeight)
        coverCard = Rect((width - coverWidth) / 2, top + (paneHeight - coverHeight) / 2, coverWidth, coverHeight)
        if (cover) {
            val layout = Typeset(font, (coverCard.w - 32).coerceAtLeast(1), minOf(textSize, 1.48f), 0)
            layout.text(label("cover_intro"), muted, 1f, 0)
            coverLines = layout.lines
            coverTextHeight = layout.y
        }
        if (cover && !modal) {
            val options = buildList {
                if (resumed != null) add(Control("resume", label("resume")) { enter(resumed) })
                add(Control("enter", label("enter")) { enter(null) })
            }
            val span = minOf(128 * options.size, (coverCard.w - 24).coerceAtLeast(1))
            bar(options, coverCard.bottom - buttonHeight - 4, options.size, coverCard.x + (coverCard.w - span) / 2, span)
            val brandWidth = minOf(coverCard.w - 16, 300).coerceAtLeast(1)
            button(Control("brand", label("cover_group"), action = ::brandTap), (width - brandWidth) / 2,
                coverCard.y + 3, brandWidth, buttonHeight)
        }
        if (!cover && !modal && drawer != Drawer.MAP && (sideContents || drawer == Drawer.CONTENTS)) {
            val columns = if (!sideContents && paneHeight < 130) minOf(5, maxOf(2, available / 84)) else 1
            val size = (contents.w - 16) / columns
            val first = contents.y + if (paneHeight >= 74) 24 else 4
            val count = (Chapter.entries.size + columns - 1) / columns
            val step = minOf(32, (contents.bottom - first - 2) / count).coerceAtLeast(1)
            for ((index, entry) in Chapter.entries.withIndex()) {
                button(Control(chapterId(entry), chapterText(entry)) { move(entry) },
                    contents.x + 8 + size * (index % columns), first + step * (index / columns),
                    (size - 3).coerceAtLeast(1), (step - 2).coerceAtLeast(1), entry == chapter)
            }
        }
        if (toolsVisible) {
            val tools = buildList {
                if (chapter == Chapter.OVERVIEW) {
                    add(Control("preview", label(if (preview) "live_records" else "preview")) {
                        preview = !preview
                        setScroll(0)
                        rebuild("preview")
                    })
                    if (!preview && (snapshot.issue != null || snapshot.state in retryStates)) {
                        add(Control("refresh", label("refresh"), action = ::requestRecords))
                    }
                }
                if (chapter == Chapter.TIMELINE && snapshot.rows.isNotEmpty() && !preview) {
                    add(Control("search", label("search")) { openOverlay(Drawer.FILTER, "search.query") })
                    add(Control("latest", label("latest_action"), rows.isNotEmpty()) { move(chapter, 0) })
                    add(Control("earliest", label("earliest_action"), rows.isNotEmpty()) {
                        move(chapter, listCount - 1)
                        setScroll(maxScroll())
                    })
                }
                if (hasReadingActions()) {
                    add(Control("body.focus", label("record_focus"), action = ::activateReading))
                }
            }
            if (tools.isNotEmpty()) bar(tools, body.y + 5, tools.size,
                body.x + 8, (body.w - 16).coerceAtLeast(1))
        }
        if (!cover && drawer == Drawer.NONE && footHeight > 0)
            bar(footer, bottom, footColumns, span = minOf(available, 440))
        buildReading()
        val mapRows = when {
            preview -> emptyList()
            drawer == Drawer.MAP -> filteredRows
            chapter == Chapter.TIMELINE || chapter == Chapter.EVIDENCE || chapter == Chapter.PARTICIPATION -> Archive.page(rows, page)
            else -> spatial
        }
        if (mapVisible) {
            val fullMap = drawer == Drawer.MAP
            val dimensions = if (fullMap) mapRows.mapNotNull { it.site?.dimension }.distinct() else emptyList()
            val mapFoot = if (fullMap) 2 * (buttonHeight + 2) else buttonHeight + 6
            map.layout(space.x, space.y, space.w, (space.h - mapFoot).coerceAtLeast(1), mapRows, font)
            if (fullMap) {
                val choices = listOf(
                    Control("map.dimension", label("map_dimension"), dimensions.size > 1) {
                        map.dimension = dimensions[(dimensions.indexOf(map.dimension) + 1) % dimensions.size]
                        rebuild("map.dimension")
                    },
                    Control("map.filter", label("search")) { openOverlay(Drawer.FILTER, "search.query") },
                    Control("map.evidence", label("evidence_open"), map.interactive) {
                        map.selection?.let { showEvidence(Evidence(row = it)) }
                    })
                bar(choices, space.bottom - 2 * buttonHeight - 6, choices.size, space.x + 7, space.w - 14)
            }
            if (map.interactive) {
                val controls = buildList {
                    add(Control("map.focus", label("map_focus")) { map.selection?.let(::locateRow) })
                    if (drawer == Drawer.MAP) add(Control("map.reset", label("map_reset"), action = map::reset))
                    if (contextMap) add(Control("map", label(if (drawer == Drawer.MAP) "hide_map" else "map")) {
                        toggle(Drawer.MAP, "map")
                    })
                }
                bar(controls, space.bottom - buttonHeight - 4, controls.size,
                    space.x + 7, (space.w - 14).coerceAtLeast(1))
                buttons["map.focus"]?.tooltip = Tooltip.create(label("map_controls"))
            } else if (contextMap) {
                bar(listOf(Control("map", label(if (drawer == Drawer.MAP) "hide_map" else "map")) {
                    toggle(Drawer.MAP, "map")
                }), space.bottom - buttonHeight - 4, 1, space.x + 7, space.w - 14)
            }
        }
        when (drawer) {
            Drawer.SETTINGS -> buildSettings(buttonHeight)
            Drawer.FILTER -> buildFilters(buttonHeight)
            Drawer.EVIDENCE -> {
                button(Control("evidence.close", Component.translatable("gui.back"), action = ::closeOverlay),
                    overlay.x + 9, overlay.y + 8, minOf(96, overlay.w - 18), buttonHeight)
                buildEvidence(buttonHeight)
                val actions = buildList {
                    val row = evidenceRow()
                    add(Control("evidence.copy", label("copy_fields"), evidence != null, action = ::copyEvidence))
                    if (row != null) {
                        add(Control("evidence.event", label("source_event")) {
                            closeOverlay()
                            locateRow(row)
                        })
                        if (row.site != null) add(Control("evidence.map", label("map")) {
                            closeOverlay()
                            openMap(row)
                        })
                    }
                }
                bar(actions, overlay.bottom - buttonHeight - 5, actions.size, overlay.x + 8, overlay.w - 16)
                buttons.forEach { (id, widget) -> evidenceActions[id] = widget.x }
            }
            else -> Unit
        }
        buttons["mute"]?.let { audioStatus = null; updateAudioTooltip() }
        val initial: AbstractWidget? = fields[focus] ?: buttons[focus]?.takeIf { it.active } ?: buttons[
            if (cover && !modal) if (resumed != null) "resume" else "enter" else "back"]
        if (initial != null) setInitialFocus(initial)
    }

    private fun buildFilters(height: Int) {
        val x = overlay.x + 12
        val width = (overlay.w - 24).coerceAtLeast(1)
        val row = ((overlay.h - 12) / 6).coerceIn(12, height + 6)
        val top = overlay.y + 5
        fun field(id: String, y: Int, content: String, limit: Int) {
            fields[id] = addRenderableWidget(ArchiveDesign.field(font, x, y, width, row - 2, label(id), limit))
                .also { it.setValue(content) }
        }
        field("search.query", top + row, search, 128)
        field("search.from", top + row * 2, firstTick?.toString().orEmpty(), 19)
        field("search.to", top + row * 3, lastTick?.toString().orEmpty(), 19)
        var kind = filter
        val kinds = listOf<Archive.Kind?>(null) + Archive.Kind.entries.filter(byType::containsKey)
        fun category(): Component = label("filter", kind?.let { label("event.${it.key}") } ?: label("filter_all"))
        button(Control("filter.close", Component.translatable("gui.back"), action = ::closeOverlay),
            x, top, width, row - 2)
        button(Control("filter", category()) {
            kind = kinds[(kinds.indexOf(kind) + 1) % kinds.size]
            buttons["filter"]?.message = category()
        }, x, top + row * 4, width, row - 2)
        fun apply() {
            val fromField = fields.getValue("search.from")
            val toField = fields.getValue("search.to")
            val from = fromField.value.trim().toLongOrNull()
            val to = toField.value.trim().toLongOrNull()
            val error = label("search.invalid")
            val invalidFrom = fromField.value.isNotBlank() && (from == null || from < 0)
            val invalidTo = toField.value.isNotBlank() && (to == null || to < 0 || from != null && to < from)
            fromField.setError(if (invalidFrom) error else null)
            toField.setError(if (invalidTo) error else null)
            if (invalidFrom || invalidTo) {
                setInitialFocus(if (invalidFrom) fromField else toField)
                showMessage(error)
                return
            }
            search = fields.getValue("search.query").value.trim()
            firstTick = from
            lastTick = to
            filter = kind
            refreshFilter()
            expanding = null
            groupTicks.clear()
            page = 0
            setScroll(0)
            closeOverlay()
        }
        fields.values.forEach { it.setOnSubmit { apply() } }
        button(Control("filter.apply", label("search.apply"), action = ::apply), x, top + row * 5, width, row - 2)
    }

    private fun refreshFilter() {
        val candidates = filter?.let { byType[it].orEmpty() } ?: snapshot.rows
        val from = firstTick ?: 0L
        val to = lastTick ?: Long.MAX_VALUE
        filteredRows = if (search.isEmpty() && firstTick == null && lastTick == null) candidates else candidates.filter {
            it.tick in from..to && (search.isEmpty() || event(it).string.contains(search, true) ||
                it.tick.toString().contains(search) || it.site?.let { site -> Archive.address(site).contains(search, true) } == true)
        }
    }

    private fun button(control: Control, x: Int, y: Int, width: Int, height: Int, selected: Boolean = false) {
        val widget = ArchiveButton(font, x, y, width, height, control.text, { if (selected) gold else accent }, { selected }) {
            if (control.id != "mute" && control.id != "brand") cue(when (control.id) {
                "enter", "resume" -> .81f
                "back", "settings.close", "evidence.close" -> .73f
                else -> 1.06f
            })
            control.action()
        }
        widget.cornerRadius = 3f
        if (font.width(control.text) + 12 > width) {
            widget.textScale = ((width - 12).toFloat() / font.width(control.text).coerceAtLeast(1)).coerceIn(.82f, 1f)
        }
        widget.flat = true
        widget.role = if (control.id == "enter") ArchiveButton.Role.PRIMARY
            else ArchiveButton.Role.SECONDARY
        widget.reduceMotion = { reduceMotion }
        val audio = control.id == "mute"
        val brand = control.id == "brand"
        if (audio || brand) widget.visibleText = Component.empty()
        widget.surface = ArchiveButton.Surface { g, left, top, w, h, current, focused, hover, down, enabled, primary ->
            val fill = when {
                primary -> if (contrast) 0xff28516a.toInt()
                    else ShBetterUiApi.motion().lerpColor(0xff304754.toInt(), accent, hover * .23f)
                down -> ArchiveDesign.alpha(accent, .22f)
                current -> ArchiveDesign.alpha(gold, if (contrast) .28f else .13f)
                enabled -> ArchiveDesign.alpha(accent, hover * if (contrast) .28f else .13f)
                else -> 0
            }
            ArchiveDesign.box(g, left, top, w, h, fill, if (focused) accent else 0, widget.cornerRadius)
            if (audio && w >= 16 && h >= 12) audioIcon(g, left + w / 2, top + h / 2)
            if (brand) {
                val groupWidth = font.width(control.text)
                val start = left + ((w - groupWidth - 18) / 2).coerceAtLeast(2)
                BrandCollection.signature(g, BrandRegistry.GUIXU, start.toFloat(), top + (h - 10) / 2f,
                    9f, BrandClient.Tone.FOUNDING)
                ArchiveDesign.label(g, font, control.text, start + 21, top + (h - 8) / 2,
                    left + w - start - 20, ink)
            }
        }
        widget.active = control.active
        if (font.width(control.text) > width - (if (brand) 28 else 12)) {
            widget.tooltip = Tooltip.create(control.text)
            widget.setTooltipDelay(340)
        }
        buttons[control.id] = addRenderableWidget(widget)
    }

    private fun cue(pitch: Float) {
        val volume = Config.guixuMemorialEffects().toFloat()
        if (volume > 0 && !Config.guixuMemorialMuted())
            minecraft?.soundManager?.play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, pitch, .12f * volume))
    }

    private fun muteControl() = Control("mute", label(if (Config.guixuMemorialMuted()) "unmute" else "mute")) {
        val muted = !Config.guixuMemorialMuted()
        Config.setGuixuMemorialMuted(muted)
        if (muted) GuixuMemorialScore.mute()
        rebuild("mute")
    }

    private fun audioIcon(g: GuiGraphics, cx: Int, cy: Int) {
        g.fill(cx - 6, cy - 2, cx - 2, cy + 2, ink)
        g.fill(cx - 2, cy - 3, cx - 1, cy + 3, ink)
        g.fill(cx - 1, cy - 4, cx, cy + 4, ink)
        if (audioStatus == GuixuMemorialScore.Status.MUTED) {
            for (point in 0..3) g.fill(cx + 2 + point, cy - 2 + point, cx + 3 + point, cy - 1 + point, muted)
        } else {
            g.fill(cx + 2, cy - 2, cx + 3, cy + 2, accent)
            g.fill(cx + 4, cy - 4, cx + 5, cy + 4, accent)
        }
    }

    private fun buildSettings(buttonHeight: Int) {
        val display = ClientUiSettings.current()
        fun switch(value: Boolean) = Component.translatable(if (value) "options.on" else "options.off")
        fun adjust(id: String, value: Double, change: () -> Unit) =
            Control("setting.$id", label(id, (value * 100).roundToInt())) {
                val anchor = readingAnchor()
                change()
                rebuild("setting.$id")
                restoreAnchor(anchor)
            }
        val settings = listOf(
            Control("settings.close", Component.translatable("gui.back"), action = ::closeOverlay),
            muteControl(),
            Control("immersive", label("immersive", switch(view == View.IMMERSIVE))) {
                setView(View.IMMERSIVE, "immersive")
            },
            Control("setting.background", label("background", switch(Config.guixuMemorialBackdrop()))) {
                Config.setGuixuMemorialBackdrop(!Config.guixuMemorialBackdrop())
                rebuild("setting.background")
            },
            Control("setting.contrast", label("contrast", switch(display.highContrast()))) {
                ShBetterUiApi.settings().save(display.withDisplay(!display.highContrast(), display.reducedMotion(),
                    display.widgetBackdropBlur()))
                rebuild("setting.contrast")
            },
            Control("setting.motion", label("motion", switch(display.reducedMotion()))) {
                ShBetterUiApi.settings().save(display.withDisplay(display.highContrast(), !display.reducedMotion(),
                    display.widgetBackdropBlur()))
                rebuild("setting.motion")
            },
            Control("setting.font", label("font_scale", Config.guixuMemorialTextScale())) {
                val anchor = readingAnchor()
                val size = Config.guixuMemorialTextScale()
                Config.setGuixuMemorialTextScale(if (size >= 135) 85 else minOf(135, size + 10))
                rebuild("setting.font")
                restoreAnchor(anchor)
            },
            Control("setting.quality", label("quality", label("quality.${id(Config.guixuMemorialQuality())}"))) {
                val qualities = GuixuMemorialQuality.values()
                Config.setGuixuMemorialQuality(qualities[(Config.guixuMemorialQuality().ordinal + 1) % qualities.size])
                rebuild("setting.quality")
            },
            adjust("line_spacing", Config.guixuMemorialLineSpacing(), Config::cycleGuixuMemorialLineSpacing),
            adjust("background_light", Config.guixuMemorialLight(), Config::cycleGuixuMemorialLight),
            adjust("halo", Config.guixuMemorialHalo(), Config::cycleGuixuMemorialHalo),
            adjust("music_volume", Config.guixuMemorialMusic(), Config::cycleGuixuMemorialMusic),
            adjust("effects_volume", Config.guixuMemorialEffects(), Config::cycleGuixuMemorialEffects)
        )
        val cols = if (overlay.h < 330) 2 else 1
        val size = ((overlay.w - 22) / cols).coerceAtLeast(1)
        val step = minOf(buttonHeight + 4, (overlay.h - 36) / ((settings.size + cols - 1) / cols)).coerceAtLeast(1)
        for ((index, setting) in settings.withIndex()) button(setting,
            overlay.x + 9 + size * (index % cols), overlay.y + 26 + step * (index / cols),
            (size - 3).coerceAtLeast(1), (step - 3).coerceAtLeast(1))
    }

    private fun enter(position: Reading?) {
        cover = false
        opening = false
        chapter = position?.chapter ?: Chapter.OVERVIEW
        page = position?.page ?: 0
        setScroll(position?.offset ?: 0)
        chapterChanged = Util.getMillis()
        rebuild(if (sideContents) chapterId(chapter) else "contents")
    }

    private fun setView(target: View, focus: String) {
        val anchor = readingAnchor()
        val restoring = view == target
        if (view == View.STANDARD) returnViewFocus = if (drawer == Drawer.SETTINGS) returnFocus else focusId()
        view = if (view == target) View.STANDARD else target
        rebuild(if (restoring && drawer == Drawer.NONE) returnViewFocus.ifEmpty { focus } else focus)
        restoreAnchor(anchor)
    }

    private fun updateAudioTooltip() {
        val button = buttons["mute"] ?: return
        val status = GuixuMemorialScore.status()
        if (audioStatus == status) return
        audioStatus = status
        val code = minecraft?.languageManager?.selected.orEmpty().replace('_', '-')
        val number = NumberFormat.getNumberInstance(Locale.forLanguageTag(code)).format(GuixuMemorialScore.DURATION_SECONDS)
        button.tooltip = Tooltip.create(label("audio.${id(status)}").copy().append("\n").append(label("audio.duration", number)))
        button.setTooltipDelay(340)
    }

    private fun brandTap() {
        if (!Config.humanisticPrompts()) return
        val now = Util.getMillis()
        brandTaps = if (now - brandTappedAt < 1400L) brandTaps + 1 else 1
        brandTappedAt = now
        if (brandTaps == 3) {
            brandTaps = 0
            showMessage(label("archivist"))
        }
    }

    private fun showMessage(text: Component) {
        message = text
        messageUntil = Util.getMillis() + 5200L
    }

    private class Typeset(private val font: net.minecraft.client.gui.Font,
                          private val span: Int, private val baseScale: Float, start: Int) {
        val lines = ArrayList<Line>()
        var y = start
            private set
        private var paragraphIndex = 0

        fun text(text: Component, color: Int, size: Float = 1f, gap: Int = 5) {
            val nominalScale = baseScale * size
            val useDisplayFace = size >= 1.45f
            val glyphHeight = font.lineHeight * nominalScale
            val lineHeight = ceil(glyphHeight * Config.guixuMemorialLineSpacing()).toInt()
            for (paragraph in text.string.split('\n')) {
                val current = paragraphIndex++
                if (paragraph.isEmpty()) {
                    y += lineHeight
                    continue
                }
                val textLine = Component.literal(paragraph)
                val shaped = GuixuArchiveTheme.typeset(textLine, useDisplayFace)
                val scale = if (useDisplayFace) GuixuArchiveTheme.displayScale(font, textLine, shaped, nominalScale)
                    else nominalScale
                val width = (span / scale).toInt().coerceAtLeast(1)
                for ((index, line) in font.split(shaped, width).withIndex()) {
                    lines += Line(line, y, scale, glyphHeight, color, current, index)
                    y += lineHeight
                }
            }
            y += gap
        }
    }

    private val textSize get() = Config.guixuMemorialTextScale() / 100f * if (width < 450) 1.35f else 1.60f
    private val readingInset get() = if (body.w > 400) 24 else 12
    private val readingWidth get() = minOf(body.w - 2 * readingInset, if (chapter == Chapter.THANKS) 490 else 584).coerceAtLeast(1)
    private val readingLeft get() = body.x + (body.w - readingWidth) / 2
    private val toolHeight get() = if (chapter == Chapter.OVERVIEW || hasReadingActions() ||
        chapter == Chapter.TIMELINE && snapshot.rows.isNotEmpty() && !preview) 32 else 10

    private fun hasReadingActions() = when (chapter) {
        Chapter.OVERVIEW -> true
        Chapter.THANKS -> Config.humanisticPrompts()
        else -> rows.isNotEmpty() || chapter == Chapter.EVIDENCE && receiptsAvailable()
    }

    private fun receiptsAvailable() = !preview && snapshot.receipts.isNotEmpty()

    private fun buildReading() {
        val layout = Typeset(font, readingWidth - 11, textSize, toolHeight + 5)
        val nextActions = ArrayList<ReadingAction>()
        fun action(id: String, title: Component, color: Int = cyan, timeline: Boolean = false, run: () -> Unit) {
            val top = layout.y
            layout.text(title, color, if (timeline) 1.04f else .98f, 5)
            nextActions += ReadingAction(id, top, layout.y - 2, timeline, run)
        }
        fun text(value: Component, color: Int = ink, size: Float = 1f, gap: Int = 5) {
            layout.text(value, color, size, gap)
        }
        text(chapterText(chapter), ink, 2.05f, 12)
        if (Archive.pageCount(rows.size) > 1) text(label("page", page + 1, Archive.pageCount(rows.size)), muted, .88f)
        when (state) {
            Archive.State.LOADING -> text(label("loading"), muted)
            Archive.State.PREVIEW -> text(label("preview_info"), muted)
            Archive.State.EMPTY, Archive.State.MISSING, Archive.State.FAILED, Archive.State.INCOMPATIBLE -> {
                text(label("reason.${id(state)}"), muted)
                if (state == Archive.State.FAILED || state == Archive.State.INCOMPATIBLE) text(label("gap"))
            }
            else -> Unit
        }
        if (!preview) snapshot.issue?.let {
            text(label("partial_info"), gold)
            text(label("reason.${id(it)}"), muted)
        }
        when (chapter) {
            Chapter.OVERVIEW -> {
                text(label("project"), accent, 1.06f, 9)
                text(label("lore_heading"), ink, 1.35f)
                text(label("lore_text"))
                text(label("scope"), muted)
                if (!preview && (terminalPhase != null || snapshot.rows.isNotEmpty()))
                    text(label("current_record"), gold, 1.35f)
                if (!preview && terminalPhase != null) text(label("terminal_phase", terminalPhase), accent)
                if (!preview && snapshot.rows.isNotEmpty()) {
                    val first = snapshot.rows.last()
                    val latest = snapshot.rows.first()
                    text(label("overview_count", snapshot.rows.size, direct.size), accent)
                    text(label("first_record", first.tick), muted, .92f)
                    text(label("latest", latest.tick, event(latest)), muted, .92f)
                    if (snapshot.receipts.isEmpty()) text(label("unknown_ref"), muted, .92f)
                }
                if (state == Archive.State.UNARCHIVED && snapshot.issue == null) text(label("unarchived"))
                if (state == Archive.State.ARCHIVED) text(label("archived_info"))
                action("overview.timeline", chapterText(Chapter.TIMELINE)) { move(Chapter.TIMELINE) }
                action("overview.evidence", chapterText(Chapter.EVIDENCE)) { move(Chapter.EVIDENCE) }
                if (GuideResources.library.canOpen(technicalReference)) {
                    action("related", label("related_knowledge")) { KnowledgeAccess.open(technicalReference) }
                }
            }
            Chapter.TIMELINE, Chapter.PARTICIPATION, Chapter.EVIDENCE -> {
                if (chapter == Chapter.PARTICIPATION && !preview) {
                    minecraft?.player?.gameProfile?.name?.let { text(label("reader_name", it), muted) }
                    text(label("participation_scope"), muted, .9f, 12)
                    if (direct.isEmpty() && state != Archive.State.LOADING && Config.humanisticPrompts())
                        text(label("visitor"))
                }
                if (chapter == Chapter.EVIDENCE && receiptsAvailable()) {
                    for (receipt in snapshot.receipts) {
                        val title = label("receipt", receipt.tick, requireNotNull(receipt.kind.archiveId))
                        action("receipt.${receipt.kind.key}", title, gold) { showEvidence(Evidence(receipt = receipt)) }
                    }
                }
                if (rows.isEmpty() && (state == Archive.State.ARCHIVED || state == Archive.State.UNARCHIVED))
                    text(label(if (chapter == Chapter.TIMELINE && snapshot.rows.isNotEmpty()) "search.empty" else "empty"), muted)
                val pageRows = Archive.page(rows, page)
                val groups = if (chapter == Chapter.TIMELINE) pageRows.groupingBy { it.tick }.eachCount() else emptyMap()
                var previousTick: Long? = null
                for ((index, row) in pageRows.withIndex()) {
                    val title = label("row", row.tick, event(row))
                    val key = "row.$index"
                    val isTimeline = chapter == Chapter.TIMELINE
                    val groupSize = groups[row.tick] ?: 0
                    if (groupSize > 1 && previousTick != row.tick) {
                        action("group.${row.tick}", label(if (row.tick in groupTicks) "group.expand" else "group.collapse",
                            row.tick, groupSize), muted) {
                            val anchor = readingAnchor()
                            if (!groupTicks.remove(row.tick)) groupTicks.add(row.tick)
                            buildReading()
                            restoreAnchor(anchor)
                        }
                    }
                    previousTick = row.tick
                    if (isTimeline && row.tick in groupTicks) continue
                    val current = expanding === row
                    val color = if (current || row.kind == Archive.Kind.WHITE_HOLE ||
                        snapshot.receipts.any { it.kind == row.kind && it.tick == row.tick }) gold else ink
                    if (isTimeline && groupSize <= 1) text(label("tick", row.tick), muted, .79f, 0)
                    action(key, if (isTimeline) event(row) else title, color, isTimeline) {
                        if (chapter == Chapter.EVIDENCE) showEvidence(Evidence(row = row))
                        else {
                            expanding = if (expanding === row) null else row
                            if (expanding != null && mapVisible) map.focus(row)
                            buildReading()
                        }
                    }
                    if (isTimeline && !current) text(label(rowType(row)), muted, .82f, 12)
                    if (current && chapter != Chapter.EVIDENCE) {
                        if (row.kind.direct) minecraft?.player?.gameProfile?.name?.let {
                            text(label("reader_name", it), muted, .90f, 1)
                        }
                        text(label(rowType(row)), muted, .92f, 2)
                        text(rowSite(row), muted, .92f)
                        action("body.evidence.$index", label("evidence_open")) { showEvidence(Evidence(row = row)) }
                        if (row.site != null) action("body.map.$index", label("map")) { openMap(row) }
                    }
                }
            }
            Chapter.THANKS -> if (Config.humanisticPrompts()) {
                text(label("thanks"))
                when {
                    state == Archive.State.ARCHIVED -> text(label("thanks_archived"), gold)
                    terminalPhase != null && state == Archive.State.UNARCHIVED && snapshot.issue == null -> text(label("thanks_active"))
                }
                text(label("thanks_signature"), muted, .9f, 24)
                action("future", label("future"), gold) { showMessage(label("future_message")) }
                if (archivistHumor) text(label("archivist_joke"), muted, .83f, 0)
            }
        }
        lines = layout.lines
        actions = nextActions
        contentHeight = layout.y + 8
        scroll = scroll.coerceIn(0, maxScroll())
        targetScroll = targetScroll.coerceIn(0, maxScroll())
    }

    private fun buildEvidence(buttonHeight: Int) {
        val layout = Typeset(font, (overlay.w - 28).coerceAtLeast(1), textSize, buttonHeight + 21)
        layout.text(chapterText(Chapter.EVIDENCE), ink, 1.45f, 11)
        layout.text(labelForState, stateInk, .86f, 8)
        evidence?.let { entry ->
            entry.row?.let { row ->
                layout.text(label("row", row.tick, event(row)), accent)
                layout.text(label(rowType(row)), muted)
                layout.text(rowSite(row), muted)
                if (row.source == Archive.Source.LEGACY_SIGNAL) layout.text(label("legacy_source"), cyan)
                else {
                    layout.text(label("source"), cyan)
                    layout.text(label("evidence_version", Archive.SCHEMA), muted)
                }
                layout.text(label("evidence_id_missing"), muted)
                layout.text(label("evidence_verified"), ink)
            }
            entry.receipt?.let { receipt ->
                layout.text(label("row", receipt.tick, label("event.${receipt.kind.key}")), accent)
                layout.text(label("evidence_id", requireNotNull(receipt.kind.archiveId)), gold)
                layout.text(Component.literal(requireNotNull(receipt.kind.discoveryId).toString()), cyan)
                layout.text(label("source"), cyan)
                layout.text(label("evidence_verified"), ink)
            }
        }
        panelLines = layout.lines
        evidenceHeight = layout.y + 7
        evidenceScroll = evidenceScroll.coerceIn(0, evidenceMaxScroll())
    }

    private fun evidenceRow(): Archive.Row? = evidence?.let { entry ->
        entry.row ?: entry.receipt?.let { receipt ->
            byType[receipt.kind]?.firstOrNull { it.tick == receipt.tick }
        }
    }

    private fun copyEvidence() {
        val copy = panelLines.joinToString("\n") { line ->
            buildString {
                line.text.accept { _, _, codePoint -> appendCodePoint(codePoint); true }
            }
        }
        minecraft?.keyboardHandler?.clipboard = copy
        showMessage(label("copied_fields"))
    }

    private fun openMap(row: Archive.Row) {
        map.dimension = row.site?.dimension ?: return
        if (filteredRows.none { it === row }) clearFilter()
        returnMapFocus = focusId()
        drawer = Drawer.MAP
        rebuild("map.focus")
        map.focus(row)
    }

    private fun rowType(row: Archive.Row) = when {
        !row.kind.direct -> "observed"
        row.source == Archive.Source.LEGACY_SIGNAL -> "legacy_direct"
        row.creative -> "creative"
        else -> "direct"
    }

    private fun rowSite(row: Archive.Row) = row.site?.let { Component.literal(Archive.address(it)) } ?: label("no_site")
    private fun clipTop() = body.y + toolHeight
    private fun maxScroll() = (contentHeight - body.h + 4).coerceAtLeast(0)
    private fun evidenceMaxScroll() = (evidenceHeight - overlay.h + 34).coerceAtLeast(0)
    private fun setScroll(offset: Int) {
        scroll = offset
        targetScroll = offset
    }

    private fun readingAnchor(): Anchor? {
        if (cover || scroll == 0) return null
        val line = lines.firstOrNull { it.top >= toolHeight + scroll } ?: return null
        return Anchor(line.paragraph, line.fragment, line.top - scroll - toolHeight)
    }

    private fun restoreAnchor(anchor: Anchor?) {
        if (anchor == null) return
        val line = lines.lastOrNull { it.paragraph == anchor.paragraph && it.fragment <= anchor.fragment } ?: return
        setScroll((line.top - anchor.placement - toolHeight).coerceIn(0, maxScroll()))
    }

    private fun shift(amount: Int, smooth: Boolean = false) {
        targetScroll = (targetScroll + amount).coerceIn(0, maxScroll())
        if (!smooth || reduceMotion) scroll = targetScroll
    }

    private fun focusId(): String = buttons.entries.firstOrNull { it.value === focused }?.key
        ?: fields.entries.firstOrNull { it.value === focused }?.key ?: savedFocus
    private fun position() = Reading(chapter, page, scroll)
    private fun push(stack: ArrayDeque<Reading>, reading: Reading) {
        if (stack.size == 64) stack.removeFirst()
        stack.addLast(reading)
    }

    private fun clearFilter() {
        filter = null
        search = ""
        firstTick = null
        lastTick = null
        refreshFilter()
    }

    private fun move(next: Chapter, target: Int? = null) {
        val wasDrawer = drawer
        val current = position()
        val previousFocus = focusId()
        val changedChapter = chapter != next
        if (changedChapter) rememberOutgoing()
        val saved = if (changedChapter && target == null) chapterPositions[next] else null
        val destination = Reading(next, target ?: saved?.page ?: 0, saved?.offset ?: 0)
        if (changedChapter || current.page != destination.page) {
            push(historyBack, current)
            historyForward.clear()
            chapterPositions[current.chapter] = current
            chapterChanged = Util.getMillis()
        }
        chapter = destination.chapter
        page = destination.page
        setScroll(destination.offset)
        expanding = null
        focusedAction = ""
        drawer = Drawer.NONE
        rebuild(when {
            previousFocus.startsWith("chapter.") && sideContents -> chapterId(next)
            wasDrawer == Drawer.CONTENTS -> "contents"
            else -> previousFocus
        })
    }

    private fun traverse(from: ArrayDeque<Reading>, to: ArrayDeque<Reading>) {
        val destination = from.removeLastOrNull() ?: return
        val current = position()
        if (destination.chapter != chapter) rememberOutgoing()
        push(to, current)
        chapterPositions[current.chapter] = current
        chapter = destination.chapter
        page = destination.page
        setScroll(destination.offset)
        expanding = null
        focusedAction = ""
        drawer = Drawer.NONE
        chapterChanged = Util.getMillis()
        rebuild()
    }

    private fun rememberOutgoing() {
        if (!reduceMotion && drawer == Drawer.NONE)
            previousReading = PreviousReading(body, lines, readingLeft + 10, clipTop(), scroll)
    }

    private fun locateRow(row: Archive.Row) {
        val storedIndex = timelineIndices[row] ?: return
        val filteredIndex = if (filteredRows === snapshot.rows) storedIndex else filteredRows.indexOfFirst { it === row }
        if (filteredIndex < 0) clearFilter()
        val index = if (filteredIndex < 0) storedIndex else filteredIndex
        move(Chapter.TIMELINE, index / Archive.PAGE_SIZE)
        groupTicks.remove(row.tick)
        expanding = row
        buildReading()
        focusedAction = "row.${index % Archive.PAGE_SIZE}"
        buttons["body.focus"]?.let(::setInitialFocus)
        actions.firstOrNull { it.id == focusedAction }?.let {
            setScroll((it.top - toolHeight - 3).coerceIn(0, maxScroll()))
        }
    }

    private fun toggle(target: Drawer, focus: String) {
        if (target == Drawer.MAP && drawer != Drawer.MAP) returnMapFocus = focus
        drawer = if (drawer == target) Drawer.NONE else target
        rebuild(when (drawer) {
            Drawer.CONTENTS -> chapterId(chapter)
            Drawer.MAP -> "map.focus"
            else -> focus
        })
    }

    private fun showEvidence(entry: Evidence) {
        cue(.93f)
        closingEvidence = null
        evidence = entry
        evidenceScroll = 0
        openOverlay(Drawer.EVIDENCE, "evidence.close")
    }

    private fun openOverlay(target: Drawer, focus: String) {
        if (target != Drawer.EVIDENCE) closingEvidence = null
        returnDrawer = drawer
        returnFocus = focusId()
        returnBodyAction = focusedAction
        targetScroll = scroll
        drawer = target
        rebuild(focus)
    }

    private fun closeOverlay() {
        if (drawer == Drawer.EVIDENCE && !reduceMotion)
            closingEvidence = ClosingEvidence(overlay, panelLines, evidenceScroll)
        drawer = returnDrawer
        returnDrawer = Drawer.NONE
        evidence = null
        panelLines = emptyList()
        focusedAction = returnBodyAction
        rebuild(returnFocus)
    }

    override fun render(g: GuiGraphics, mx: Int, my: Int, partialTicks: Float) {
        val now = Util.getMillis()
        val frame = (now - lastFrame).coerceIn(1L, 100L).toFloat()
        if (lastFrame != 0L) averageFrame += (frame - averageFrame) * .035f
        lastFrame = now
        val show = Config.guixuMemorialBackdrop()
        val quality = when (Config.guixuMemorialQuality()) {
            GuixuMemorialQuality.LOW -> 0
            GuixuMemorialQuality.MEDIUM -> 1
            GuixuMemorialQuality.HIGH, GuixuMemorialQuality.STATIC -> 2
            GuixuMemorialQuality.AUTO -> if (cover || averageFrame < 32f) 1 else 0
        }
        val active = minecraft?.screen === this
        val moving = !reduceMotion && minecraft?.isWindowActive == true &&
            Config.guixuMemorialQuality() != GuixuMemorialQuality.STATIC
        val activity = if (moving && active && mx >= 0 && my >= 0) 1f else 0f
        val movement = activity * if (view == View.READING || !cover && body.contains(mx.toDouble(), my.toDouble())) .42f else 1f
        val smoothing = if (reduceMotion) 1f else (frame / 150f).coerceIn(.02f, .4f)
        parallaxX += (((mx.toFloat() / width.coerceAtLeast(1) - .5f) * 22 * movement) - parallaxX) * smoothing
        parallaxY += (((my.toFloat() / height.coerceAtLeast(1) - .5f) * 16 * movement) - parallaxY) * smoothing
        StarLifterProfile.begin("GuixuArchive.Background", true).use {
            renderArchiveSky(g, scene(), quality, moving, active, frame, openingProgress(now, 0L, 380f))
        }
        if (!cover && drawer == Drawer.NONE && show && !contrast && quality == 2 && moving && active &&
            ClientUiSettings.current().widgetBackdropBlur() &&
            GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING) == minecraft?.mainRenderTarget?.frameBufferId) {
            StarLifterProfile.begin("GuixuArchive.Blur", true).use {
                GlassBlur.tryBackdrop(g, GuiRect(body.x.toFloat(), body.y.toFloat(), body.w.toFloat(), body.h.toFloat()),
                    .38f, GlassStyle.BACKDROP, 9f)
            }
        }
        val headerRight = buttons["back"]?.x?.takeIf { sideContents } ?: width - 8
        val headerLeft = contents.x + 1
        if (!cover) {
            val headAlpha = openingProgress(now, 110L, 390f)
            val stateX = width - (font.width(labelForState) + contents.x).coerceAtMost(width / 3)
            val hasHeaderState = !sideContents && height >= 155 && view != View.IMMERSIVE
            val titleRight = if (hasHeaderState) stateX else headerRight
            ArchiveDesign.label(g, font, title, headerLeft, 7, titleRight - headerLeft - 5,
                ArchiveDesign.alpha(ink, headAlpha), 1.37f)
            if (view != View.IMMERSIVE) ArchiveDesign.label(g, font, signature, headerLeft, 23,
                headerRight - headerLeft - 5, ArchiveDesign.alpha(muted, headAlpha), .95f)
            if (hasHeaderState) ArchiveDesign.label(g, font, labelForState, stateX, 9, width - stateX - 5, stateInk)
            if (sideContents && (drawer == Drawer.NONE || drawer == Drawer.EVIDENCE && wide)) {
                pane(g, contents.copy(h = contents.h.coerceAtMost(200)), Surface.NAVIGATION)
                ArchiveDesign.label(g, font, labelForState, contents.x + 8, contents.y + 8, contents.w - 16, stateInk)
            } else if (drawer == Drawer.CONTENTS) {
                pane(g, contents, Surface.FLOATING)
                if (contents.h >= 74) ArchiveDesign.label(g, font, labelForState,
                    contents.x + 8, contents.y + 8, contents.w - 16, stateInk)
            }
            if (mapVisible) {
                pane(g, space, Surface.DATA)
                map.render(g, font, ink, cyan, openingProgress(now, 280L, 570f),
                    focusId() == "map.focus", true, reduceMotion)
            }
            if (drawer == Drawer.NONE || drawer == Drawer.EVIDENCE && wide) {
                renderReading(g, mx, my, now, frame)
            }
        } else {
            renderCover(g, now)
        }
        if (drawer == Drawer.SETTINGS || drawer == Drawer.FILTER) {
            g.fill(0, 0, width, height, 0x78080b12)
            pane(g, overlay, Surface.FLOATING)
            if (drawer == Drawer.SETTINGS) ArchiveDesign.label(g, font, label("settings"),
                overlay.x + 12, overlay.y + 8, overlay.w - 24, ink, 1.22f)
        }
        renderEvidence(g, now)
        super.render(g, mx, my, partialTicks)
        buttons[chapterId(chapter)]?.let { selected ->
            val y = selected.y + 3f
            if (reduceMotion || chapterMarker.value() == 0f) chapterMarker.snap(y)
            else {
                if (chapterMarker.target() != y) chapterMarker.setTarget(y, now)
                chapterMarker.update(now)
            }
            val top = chapterMarker.value().roundToInt()
            g.fill(selected.x + 1, top, selected.x + 3, top + (selected.height - 6).coerceAtLeast(1), gold)
        }
        if (mapVisible) {
            map.tooltip(g, font, mx, my, now)
            if (focusId() == "map.focus" && minecraft?.lastInputType?.isKeyboard == true) {
                map.selectionLabel?.let {
                    val control = buttons.getValue("map.focus")
                    g.renderTooltip(font, it, control.x, control.y - 4)
                }
            }
        }
        message?.takeIf { now < messageUntil }?.let {
            val x = if (cover) coverCard.x + 10 else body.x + 9
            val y = if (cover) coverCard.bottom + 2 else body.bottom + 2
            g.renderTooltip(font, it, x, y)
        }
        if (leavingSince != 0L) {
            val progress = if (reduceMotion) 1f else ((now - leavingSince) / 150f).coerceIn(0f, 1f)
            g.fill(0, 0, width, height, ArchiveDesign.alpha(GuixuMaterials.SPACE, progress))
            if (progress >= 1f && !leaveQueued) {
                leaveQueued = true
                minecraft?.tell {
                    leaveQueued = false
                    if (minecraft?.screen === this && leavingSince != 0L) finishLeaving()
                }
            }
        }
    }

    private fun renderEvidence(g: GuiGraphics, now: Long) {
        val open = drawer == Drawer.EVIDENCE
        if (reduceMotion) paperSlide.snap(if (open) 1f else 0f)
        else {
            val target = if (open) 1f else 0f
            if (paperSlide.target() != target) paperSlide.setTarget(target, now)
            paperSlide.update(now)
        }
        val value = paperSlide.value().coerceIn(0f, 1f)
        if (!open && value <= .03f) closingEvidence = null
        val record = if (open) ClosingEvidence(overlay, panelLines, evidenceScroll) else closingEvidence ?: return
        evidenceShift = ((1f - value) * 16f).roundToInt()
        val rect = record.rect.copy(x = record.rect.x + evidenceShift)
        evidenceActions.forEach { (id, x) -> buttons[id]?.x = x + evidenceShift }
        if (!wide) g.fill(0, 0, width, height, ArchiveDesign.alpha(0x78080b12, value))
        pane(g, rect, Surface.FLOATING, if (open) Surface.FLOATING.opacity else Surface.FLOATING.opacity * value)
        val area = rect.copy(h = (rect.h - 33).coerceAtLeast(1))
        drawLines(g, record.lines, area, rect.x + 13, rect.y + 28, record.scroll, if (open) 1f else value)
        if (open) drawScrollbar(g, area, rect.y + 26, evidenceHeight, evidenceScroll, evidenceMaxScroll())
    }

    private fun scene() = when {
        cover -> Scene.COVER
        drawer == Drawer.MAP -> Scene.MAP
        view != View.STANDARD -> Scene.READING
        chapter == Chapter.TIMELINE || chapter == Chapter.PARTICIPATION -> Scene.HISTORY
        chapter == Chapter.THANKS -> Scene.THANKS
        chapter == Chapter.EVIDENCE -> Scene.EVIDENCE
        else -> Scene.OVERVIEW
    }

    private fun renderArchiveSky(g: GuiGraphics, scene: Scene, quality: Int, moving: Boolean,
                                 active: Boolean, frame: Float, alpha: Float) =
        sky.render(g, width, height, scene, Config.guixuMemorialBackdrop(), contrast, quality, moving,
            active, frame, alpha, parallaxX, parallaxY,
            Config.guixuMemorialLight().toFloat(), Config.guixuMemorialHalo().toFloat())

    private fun renderCover(g: GuiGraphics, now: Long) {
        val center = width / 2
        val half = minOf(coverCard.w / 2, (width * .21f).roundToInt())
        val topShade = coverCard.y + 14
        val bottomShade = coverCard.bottom - 8
        val shade = if (contrast) GuixuMaterials.SPACE else ArchiveDesign.alpha(GuixuMaterials.SPACE, .76f)
        if (contrast || width < 540) g.fill(coverCard.x, topShade, coverCard.right, bottomShade, shade)
        else {
            g.fill(center - half + 30, topShade, center + half - 30, bottomShade, shade)
            val pose = g.pose()
            pose.pushPose()
            pose.translate(center.toFloat(), topShade.toFloat(), 0f)
            pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(90f))
            g.fillGradient(0, -half, bottomShade - topShade, 30 - half, GuixuMaterials.SPACE and 0xffffff, shade)
            g.fillGradient(0, half - 30, bottomShade - topShade, half, shade, GuixuMaterials.SPACE and 0xffffff)
            pose.popPose()
        }
        val alpha = openingProgress(now, 160L, 710f)
        val compact = coverCard.h < 175
        fun centered(text: Component, y: Int, size: Float, color: Int) {
            val span = coverCard.w - 24
            val scale = minOf(size, span.toFloat() / font.width(text).coerceAtLeast(1)).coerceAtLeast(.85f)
            val x = center - minOf(span, (font.width(text) * scale).roundToInt()) / 2
            ArchiveDesign.label(g, font, text, x, y, coverCard.right - 6 - x, ArchiveDesign.alpha(color, alpha), scale)
        }
        centered(label("cover_museum"), coverCard.y + if (compact) 20 else 28, 1.08f, muted)
        val top = coverCard.y + if (compact) 35 else 58
        val titleSize = if (compact) 1.7f else if (coverCard.h < 255) 2.4f else 3.1f
        val coverTitle = GuixuArchiveTheme.typeset(title, true)
        centered(coverTitle, top, GuixuArchiveTheme.displayScale(font, title, coverTitle, titleSize), ink)
        val subtitleTop = top + (font.lineHeight * titleSize).roundToInt() + 4
        centered(label("cover_subtitle"), subtitleTop, if (compact) .88f else 1.14f, cyan)
        centered(labelForState, subtitleTop + if (compact) 13 else 24, 1f,
            if (state == Archive.State.ARCHIVED || state == Archive.State.INCOMPATIBLE) stateInk else muted)
        val next = subtitleTop + if (compact) 26 else 48
        val available = (coverCard.bottom - next - 28).coerceAtLeast(0)
        if (available >= 20) {
            val contentTop = next + (available - coverTextHeight).coerceAtLeast(0) / 2
            val clip = Rect(coverCard.x + 2, contentTop, coverCard.w - 4, coverCard.bottom - contentTop - 27)
            drawLines(g, coverLines, clip, coverCard.x + 16, contentTop, 0, alpha, center)
        }
    }

    private fun renderReading(g: GuiGraphics, mx: Int, my: Int, now: Long, frame: Float) {
        val white = scene().white
        val distance = abs(width * white.x() - (body.x + body.w * .5f)) / body.w
        val localLight = (.68f - distance).coerceAtLeast(0f) * white.light() * Config.guixuMemorialLight().toFloat()
        val opacity = ((if (chapter == Chapter.THANKS) .85f else .89f) + localLight * .12f).coerceAtMost(.94f)
        val height = if (chapter == Chapter.THANKS || chapter == Chapter.OVERVIEW)
            minOf(body.h, contentHeight + 18) else body.h
        pane(g, body.copy(h = height), Surface.READING, opacity)
        if (scroll != targetScroll && scrollGrab == null) {
            val delta = targetScroll - scroll
            scroll += if (abs(delta) < 2 || reduceMotion) delta
                else (delta * (frame / 115f).coerceIn(.12f, .84f)).roundToInt().let {
                    if (it != 0) it else if (delta > 0) 1 else -1
                }
        }
        val progress = if (reduceMotion) 1f else ((now - chapterChanged) / 190f).coerceIn(0f, 1f)
        val alpha = .45f + .55f * progress
        if (progress >= .52f) previousReading = null
        previousReading?.let {
            drawLines(g, it.lines, it.rect, it.left, it.top, it.scroll, (.52f - progress) * .64f)
        }
        val lift = chapterOffset(now)
        val top = clipTop()
        if (body.bottom > top + 5) {
            val hover = if (drawer == Drawer.NONE) actionAt(mx.toDouble(), my.toDouble()) else null
            val recordFocus = focusId() == "body.focus" && minecraft?.lastInputType?.isKeyboard == true
            g.enableScissor(body.x + 4, top, body.right - 4, body.bottom - 4)
            try {
                if (chapter == Chapter.TIMELINE && actions.any { it.timeline }) {
                    val first = actions.first { it.timeline }
                    val last = actions.last { it.timeline }
                    g.vLine(readingLeft + 3, body.y + first.top + 5 - scroll + lift,
                        body.y + last.top + 6 - scroll + lift, edge)
                }
                for (action in actions) {
                    val y = body.y + action.top - scroll + lift
                    val end = body.y + action.bottom - scroll + lift
                    if (end <= top) continue
                    if (y >= body.bottom) break
                    val selected = recordFocus && action.id == focusedAction
                    if (hover === action || selected) {
                        val color = ArchiveDesign.alpha(if (action.timeline) gold else cyan,
                            if (pressedAction === action) .20f else .11f)
                        g.fill(readingLeft, y - 2, readingLeft + readingWidth, end, color)
                        if (!action.timeline) g.hLine(readingLeft + 10, readingLeft + readingWidth - 10, end - 1,
                            ArchiveDesign.alpha(cyan, .54f))
                    }
                    if (action.timeline) {
                        val dot = if (action.id == focusedAction) gold else if (contrast) ink else muted
                        g.fill(readingLeft + 2, y + 4, readingLeft + 5, y + 7, dot)
                    }
                    if (selected) g.hLine(readingLeft + 9, readingLeft + readingWidth - 9, end - 1, accent)
                }
            } finally { g.disableScissor() }
            drawLines(g, lines, body, readingLeft + 10, top, scroll - lift, alpha)
        }
        drawScrollbar(g, body, top, contentHeight, scroll, maxScroll())
        val max = maxScroll()
        if (max > 0 && body.w > 20 && body.h > 45) {
            val span = ((body.w - 20L) * scroll / max).toInt()
            g.fill(body.x + 10, body.bottom - 3, body.x + 10 + span, body.bottom - 2, accent)
        }
    }

    private fun drawLines(g: GuiGraphics, values: List<Line>, frame: Rect, left: Int, clipTop: Int,
                          scroll: Int, alpha: Float, center: Int? = null) {
        if (frame.w < 9 || frame.bottom < clipTop + 5 || alpha <= .04f) return
        g.enableScissor(frame.x + 4, clipTop, frame.right - 4, frame.bottom - 4)
        try {
            g.drawManaged {
                for (line in values) {
                    val top = frame.y + line.top - scroll
                    if (top >= frame.bottom - 4) break
                    if (top + line.height <= clipTop) continue
                    val pose = g.pose()
                    pose.pushPose()
                    val x = if (center == null) left.toFloat() else center - font.width(line.text) * line.size / 2
                    pose.translate(x, top.toFloat(), 0f)
                    pose.scale(line.size, line.size, 1f)
                    g.drawString(font, line.text, 0, 0, ArchiveDesign.alpha(line.color, alpha), false)
                    pose.popPose()
                }
            }
        } finally { g.disableScissor() }
    }

    private fun scrollbar(frame: Rect, top: Int, length: Int, offset: Int, max: Int): Rect? {
        val track = frame.bottom - top - 7
        if (max <= 0 || track <= 10) return null
        val thumb = (track.toLong() * track / length.coerceAtLeast(1)).toInt().coerceIn(9, track - 1)
        return Rect(frame.right - 8, top + (track - thumb) * offset / max, 5, thumb)
    }

    private fun drawScrollbar(g: GuiGraphics, frame: Rect, top: Int, length: Int, offset: Int, max: Int) {
        val thumb = scrollbar(frame, top, length, offset, max) ?: return
        g.fill(frame.right - 7, top, frame.right - 4, frame.bottom - 7, edge)
        g.fill(thumb.x + 1, thumb.y, thumb.right - 1, thumb.bottom, accent)
    }

    private fun openingProgress(now: Long, delay: Long, duration: Float): Float {
        if (!opening) return 1f
        val t = ((now - started - delay) / duration).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private var labelForState: Component = label("state.loading")
    private var coverLines = emptyList<Line>()
    private var coverTextHeight = 0

    private fun pane(g: GuiGraphics, rect: Rect, surface: Surface, opacity: Float = surface.opacity) {
        GuixuArchiveTheme.paint(g, rect.x, rect.y, rect.w, rect.h, surface, contrast, opacity)
    }

    private fun chapterOffset(now: Long) =
        if (reduceMotion) 0 else (8f * (1f - (now - chapterChanged).div(190f).coerceIn(0f, 1f))).roundToInt()

    private fun actionAt(x: Double, y: Double): ReadingAction? {
        if (cover || drawer != Drawer.NONE || x < readingLeft || x >= readingLeft + readingWidth ||
            y < clipTop() || y >= body.bottom - 4) return null
        val local = y - body.y + scroll - chapterOffset(Util.getMillis())
        return actions.firstOrNull { local >= it.top - 2 && local < it.bottom }
    }

    private fun activateReading() {
        val next = actions.firstOrNull { it.id == focusedAction }
        if (next != null) next.execute()
        else focusReading(1)
    }

    private fun focusReading(direction: Int) {
        if (actions.isEmpty()) return
        val index = actions.indexOfFirst { it.id == focusedAction }
        val action = actions[(if (index < 0) if (direction > 0) 0 else actions.lastIndex
            else (index + direction).coerceIn(0, actions.lastIndex))]
        focusedAction = action.id
        if (action.top - scroll < toolHeight + 3) setScroll((action.top - toolHeight - 3).coerceIn(0, maxScroll()))
        if (action.bottom - scroll > body.h - 10) setScroll((action.bottom - body.h + 10).coerceIn(0, maxScroll()))
    }

    override fun keyPressed(key: Int, scan: Int, modifiers: Int): Boolean {
        if (leavingSince != 0L && key != GLFW.GLFW_KEY_ESCAPE) return true
        if (key != GLFW.GLFW_KEY_ESCAPE && key != GLFW.GLFW_KEY_TAB &&
            (focused as? UiTextField)?.keyPressed(key, scan, modifiers) == true) return true
        if (key == GLFW.GLFW_KEY_ESCAPE || key in ArchiveButton.ACTIVATE) {
            if (pressedKey == key) return true
            pressedKey = key
        }
        if (key != GLFW.GLFW_KEY_ESCAPE && opening && !(key in ArchiveButton.ACTIVATE && focusId() == "skip"))
            finishOpening()
        if (mapVisible && focusId() == "map.focus" && map.key(key)) return true
        when (key) {
            GLFW.GLFW_KEY_ESCAPE -> onClose()
            GLFW.GLFW_KEY_TAB -> {
                val available = buildList<AbstractWidget> {
                    addAll(buttons.values)
                    addAll(fields.values)
                }.filter { it.active && it.visible }
                if (available.isEmpty()) return true
                val index = available.indexOf(focused)
                val backwards = modifiers and GLFW.GLFW_MOD_SHIFT != 0
                val next = if (index < 0) { if (backwards) available.lastIndex else 0 }
                    else Math.floorMod(index + if (backwards) -1 else 1, available.size)
                available.getOrNull(next)?.let(::setInitialFocus)
            }
            GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT -> {
                val current = Chapter.entries.indexOfFirst { buttons[chapterId(it)] === focused && focused != null }
                val direction = if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_LEFT) -1 else 1
                when {
                    current >= 0 -> buttons[chapterId(Chapter.entries[Math.floorMod(current + direction, Chapter.entries.size)])]
                        ?.let(::setInitialFocus)
                    drawer == Drawer.EVIDENCE -> evidenceScroll = (evidenceScroll + direction * 18).coerceIn(0, evidenceMaxScroll())
                    drawer == Drawer.NONE && !cover && focusId() == "body.focus" -> focusReading(direction)
                    drawer == Drawer.NONE && !cover -> shift(direction * 18)
                }
            }
            GLFW.GLFW_KEY_PAGE_UP, GLFW.GLFW_KEY_PAGE_DOWN -> {
                val direction = if (key == GLFW.GLFW_KEY_PAGE_UP) -1 else 1
                if (drawer == Drawer.EVIDENCE) evidenceScroll = (evidenceScroll + direction * (overlay.h - 28).coerceAtLeast(12))
                    .coerceIn(0, evidenceMaxScroll())
                else if (!cover && drawer == Drawer.NONE) shift(direction * (body.h - toolHeight - 16).coerceAtLeast(12))
            }
            GLFW.GLFW_KEY_HOME, GLFW.GLFW_KEY_END -> {
                val last = key == GLFW.GLFW_KEY_END
                if (drawer == Drawer.EVIDENCE) evidenceScroll = if (last) evidenceMaxScroll() else 0
                else if (!cover && drawer == Drawer.NONE) setScroll(if (last) maxScroll() else 0)
            }
            else -> super.keyPressed(key, scan, modifiers)
        }
        return true
    }

    override fun keyReleased(key: Int, scan: Int, modifiers: Int): Boolean {
        if (pressedKey == key) pressedKey = -1
        return true
    }
    override fun charTyped(char: Char, modifiers: Int) = (focused as? UiTextField)?.charTyped(char, modifiers) ?: true

    override fun mouseClicked(x: Double, y: Double, button: Int): Boolean {
        if (leavingSince != 0L) return true
        if (super.mouseClicked(x, y, button) || button != 0) return true
        if (opening) finishOpening()
        if (mapVisible && map.begin(x, y)) {
            buttons["map.focus"]?.let(::setInitialFocus)
            return true
        }
        if (drawer == Drawer.NONE && !cover) {
            val thumb = scrollbar(body, clipTop(), contentHeight, scroll, maxScroll())
            if (thumb != null && x >= body.right - 12 && x < body.right - 2 && y >= clipTop() && y < body.bottom - 6) {
                scrollOrigin = scroll
                scrollGrab = if (y >= thumb.y && y < thumb.bottom) (y - thumb.y).toInt() else thumb.h / 2
                dragScrollbar(y, thumb)
                return true
            }
            pressedAction = actionAt(x, y)
            if (pressedAction != null) {
                focusedAction = pressedAction!!.id
                buttons["body.focus"]?.let(::setInitialFocus)
            }
        }
        return true
    }

    override fun mouseDragged(x: Double, y: Double, button: Int, dx: Double, dy: Double): Boolean {
        if (leavingSince != 0L) return true
        if (button != 0 || map.drag(x, y)) return true
        scrollbar(body, clipTop(), contentHeight, scroll, maxScroll())?.let { if (scrollGrab != null) dragScrollbar(y, it) }
        return true
    }

    private fun dragScrollbar(y: Double, thumb: Rect) {
        val travel = body.bottom - clipTop() - 7 - thumb.h
        val amount = (y - clipTop() - (scrollGrab ?: 0)) / travel.coerceAtLeast(1)
        setScroll((amount.coerceIn(0.0, 1.0) * maxScroll()).roundToInt())
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        if (leavingSince != 0L) return true
        isDragging = false
        if (button == 0) {
            if (scrollGrab != null) { scrollGrab = null; return true }
            map.finish(x, y)?.let {
                if (drawer != Drawer.MAP) locateRow(it)
                return true
            }
            val pressed = pressedAction
            pressedAction = null
            if (pressed != null && actionAt(x, y) === pressed) { pressed.execute(); return true }
        }
        focused?.mouseReleased(x, y, button)
        if (opening && button == 0) finishOpening()
        return true
    }

    override fun mouseScrolled(x: Double, y: Double, delta: Double): Boolean {
        if (leavingSince != 0L) return true
        if (opening) finishOpening()
        if (mapVisible && map.scroll(x, y, delta)) return true
        if (drawer == Drawer.EVIDENCE && overlay.copy(x = overlay.x + evidenceShift).contains(x, y)) {
            evidenceScroll = (evidenceScroll + (-delta * 36).roundToInt()).coerceIn(0, evidenceMaxScroll())
        } else if (!cover && drawer == Drawer.NONE && body.contains(x, y)) shift((-delta * 36).roundToInt(), smooth = true)
        return true
    }

    private fun finishOpening() {
        if (!opening) return
        opening = false
        rebuild()
    }

    override fun tick() {
        val now = Util.getMillis()
        if (opening && (now - started >= OPENING_MS || reduceMotion || UiPreferences.configured().highContrast())) finishOpening()
        if (contrast != UiPreferences.configured().highContrast()) rebuild()
        updateAudioTooltip()
        if (!thanksNoted && minecraft?.screen === this && !cover && drawer == Drawer.NONE && chapter == Chapter.THANKS &&
            Config.humanisticPrompts() && scroll >= maxScroll()) {
            if (readThanksAt == 0L) readThanksAt = now
            if (now - readThanksAt >= 2000) {
                thanksNoted = true
                showMessage(label("thanks_read"))
            }
        } else readThanksAt = 0L
        if (snapshot.state == Archive.State.LOADING && deadline > 0 && now >= deadline) failTransfer()
    }

    override fun onClose() {
        if (leavingSince != 0L) {
            leavingSince = 0L
            return
        }
        if (map.cancel()) return
        if (scrollGrab != null) {
            scrollGrab = null
            setScroll(scrollOrigin)
            return
        }
        if (pressedAction != null) {
            pressedAction = null
            return
        }
        if (drawer == Drawer.EVIDENCE || drawer == Drawer.SETTINGS || drawer == Drawer.FILTER) closeOverlay()
        else if (drawer != Drawer.NONE) {
            val focus = if (drawer == Drawer.CONTENTS) "contents" else returnMapFocus.ifEmpty { "map" }
            drawer = Drawer.NONE
            rebuild(focus)
        } else if (opening) finishOpening()
        else if (view != View.STANDARD) setView(view, "reading")
        else leave()
    }

    private fun leave() {
        if (reduceMotion) finishLeaving()
        else if (leavingSince == 0L) leavingSince = Util.getMillis()
    }

    private fun finishLeaving() {
        val resume = afterReturn
        afterReturn = null
        minecraft?.let(ForgeHooksClient::popGuiLayer)
        resume?.invoke()
    }

    override fun isPauseScreen() = false

    override fun removed() {
        closed = true
        if (current === this) current = null
        afterReturn = null
        if (!cover) activeConnection?.let { readingHistory[it] = position() }
        if (snapshot.state == Archive.State.LOADING) cancelTransfer()
        activeConnection = null
        GuixuMemorialScore.close(this)
        received.clear()
        receipts = emptyList()
        snapshot = Archive.Snapshot(Archive.State.MISSING)
        direct = emptyList()
        spatial = emptyList()
        byType = emptyMap()
        expanding = null
        evidence = null
        timelineIndices.clear()
        lines = emptyList()
        previousReading = null
        actions = emptyList()
        panelLines = emptyList()
        coverLines = emptyList()
        historyBack.clear()
        historyForward.clear()
        map.clear()
        sky.close()
        buttons.clear()
        fields.clear()
        clearWidgets()
    }

    private fun requestRecords() {
        request = nextId++
        val connection = activeConnection
        if (connection == null) update(Archive.Snapshot(Archive.State.MISSING))
        else if (!GuixuMemorialNetwork.request(connection, request)) update(Archive.Snapshot(Archive.State.INCOMPATIBLE))
        else {
            update(Archive.Snapshot(Archive.State.LOADING))
            deadline = Util.getMillis() + 15_000L
        }
    }

    private fun receiveChunk(chunk: GuixuMemorialNetwork.Chunk) {
        if (closed || snapshot.state != Archive.State.LOADING || chunk.visit != request) return
        if (chunk.offset != received.size || (total >= 0 &&
                (chunk.total != total || chunkState != chunk.state || chunkIssue != chunk.issue))) {
            failTransfer()
            return
        }
        total = chunk.total
        if (chunk.offset == 0) {
            receipts = chunk.receipts
            chunkState = chunk.state
            chunkIssue = chunk.issue
        }
        received.addAll(chunk.rows)
        deadline = Util.getMillis() + 15_000L
        if (received.size == total) update(Archive.Snapshot(chunk.state, received, receipts, chunk.issue))
    }

    private fun cancelTransfer() {
        activeConnection?.let { GuixuMemorialNetwork.cancel(it, request) }
    }

    private fun failTransfer() {
        cancelTransfer()
        if (received.isEmpty() && receipts.isEmpty()) update(Archive.Snapshot(Archive.State.FAILED))
        else {
            val available = if (receipts.isNotEmpty()) Archive.State.ARCHIVED else Archive.State.UNARCHIVED
            update(Archive.Snapshot(available, received, receipts, Archive.State.FAILED))
        }
    }

    private fun update(next: Archive.Snapshot) {
        deadline = 0
        total = -1
        received = ArrayList()
        receipts = emptyList()
        chunkState = null
        chunkIssue = null
        snapshot = next
        direct = next.rows.filter { it.kind.direct }
        spatial = next.rows.asSequence().filter { it.site != null }.take(Archive.PAGE_SIZE).toList()
        byType = next.rows.groupBy(Archive.Row::kind)
        refreshFilter()
        timelineIndices.clear()
        next.rows.forEachIndexed { index, row -> timelineIndices[row] = index }
        rebuild()
    }

    companion object {
        private const val OPENING_MS = 1000L
        private val technicalReference = GuideDestination(GuideId("gt_shanhai", "guixu_vision_core"), "overview")
        private val retryStates = setOf(Archive.State.FAILED, Archive.State.MISSING, Archive.State.EMPTY)
        private val readingHistory = WeakHashMap<Connection, Reading>()
        private var current: GuixuMemorialScreen? = null
        private var nextId = 1L

        fun label(key: String, vararg args: Any): Component = Component.translatable("gt_shanhai.guixu.memorial.$key", *args)
        fun event(row: Archive.Row): Component = label("event.${row.kind.key}")
        private fun id(value: Enum<*>) = value.name.lowercase(Locale.ROOT)
        private fun chapterId(value: Chapter) = "chapter.${id(value)}"
        private fun chapterText(value: Chapter) = label(chapterId(value))

        fun open(terminalPhase: Component? = null, afterReturn: (() -> Unit)? = null) {
            val game = Minecraft.getInstance()
            if (current != null) return
            val screen = GuixuMemorialScreen(terminalPhase, afterReturn)
            if (KnowledgeScreens.open(game, screen)) {
                current = screen
                GuixuMemorialScore.open(screen)
                screen.requestRecords()
            }
        }

        fun receive(chunk: GuixuMemorialNetwork.Chunk) {
            current?.receiveChunk(chunk)
        }
    }
}
