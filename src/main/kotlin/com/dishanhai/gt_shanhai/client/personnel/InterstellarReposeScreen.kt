// Author: dishanhai
package com.dishanhai.gt_shanhai.client.personnel

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.guide.GuideNoteEditor
import com.dishanhai.gt_shanhai.client.guide.GuidePrivateNotes
import com.dishanhai.gt_shanhai.client.guide.KnowledgeAccess
import com.dishanhai.gt_shanhai.client.guide.KnowledgeScreens
import com.dishanhai.gt_shanhai.client.personnel.ReposeCamera.View
import com.dishanhai.gt_shanhai.client.renderer.preview.ReposeMesh
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveButton
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchivePane
import com.dishanhai.gt_shanhai.config.CultureDisplayConfig
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ArchiveQuality
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.dishanhai.sh_better_ui.client.gui.tooltip.TooltipContent
import com.dishanhai.sh_better_ui.client.gui.tooltip.TooltipSession
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver.Rect
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTheme
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTypes.Density
import com.dishanhai.uge.GuideDestination
import com.dishanhai.uge.GuideId
import com.dishanhai.uge.GuideNote
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraftforge.client.ForgeHooksClient
import org.lwjgl.glfw.GLFW
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal fun reposeText(key: String, vararg args: Any): Component =
    Component.translatable("gt_shanhai.repose.$key", *args)

internal class InterstellarReposeScreen private constructor(private val origin: Screen, private val returned: () -> Unit) :
    Screen(reposeText("title")) {
    private enum class Spot(val key: String, val geometry: Int, val view: View? = null) {
        WINDOW("window", 1), SEAT("seat", 2), ECOLOGY("ecology", 3, View.ECOLOGY),
        MEMORY("memory", 4, View.MEMORY), DRINK("drink", 5, View.DRINK), POD("pod", 6),
        NOTES("notes", 7), HONORS("honors", 8), MUSIC("music", 9);

        val label = reposeText("spot.$key")
        val hint = listOf(TooltipContent.Text(label, TooltipContent.Role.LABEL))
    }

    private val culture get() = CultureDisplayConfig.get()
    private val backdrop = ReposeBackdrop()
    private val visibility = Spring(Spring.FLUID_PANEL)
    private val quietBlend = Spring(Spring.PANEL)
    private val camera = ReposeCamera()
    private val tooltip = TooltipSession()
    private val spots = linkedMapOf<Spot, ArchiveButton>()
    private lateinit var panel: ArchivePane
    private lateinit var closePanel: ArchiveButton
    private lateinit var exit: ArchiveButton
    private lateinit var restoreQuiet: ArchiveButton
    private lateinit var nav: ArchiveButton
    private var section: Spot? = null
    private var panelOpen = false
    private var navigation = false
    private var closing = false
    private var popIssued = false
    private var seated = false
    private var quiet = false
    private var immersive = false
    private var selected = ReposeEnvironments.Preset.DAILY
    private var drink: String? = null
    private var drinkEasterEgg = false
    private var selectedTrack: ReposeEnvironments.Track? = null
    private var musicOn = true
    private var pose: ReposeCamera.Pose? = null
    private var pickX = Double.NaN
    private var pickY = Double.NaN
    private var picked = 0
    private var pourStarted = Long.MIN_VALUE
    private var audioGain = 0f
    private var audioHush = 0f
    private var notesLoading = false
    private var honorsSnapshot = PersonnelClient.snapshot
    private var tipTheme: TooltipTheme? = null
    private var tipContrast = false
    private val splash = reposeText("motto")
    private val hint = reposeText("navigation.hint")
    private val unavailable = reposeText("scene.unavailable")

    private fun still() = culture.reposeReducedMotion() || D.reduced()
    private fun environment() = when {
        immersive -> ReposeEnvironments.Preset.IMMERSIVE
        quiet -> ReposeEnvironments.Preset.QUIET
        else -> selected
    }
    internal fun track() = if (musicOn) selectedTrack ?: ReposeEnvironments.frames[environment()]?.track else null
    internal fun musicGain() = audioGain * (1f - .53f * audioHush) * culture.reposeMusicPercent() / 100f
    internal fun roomGain() = audioGain * (1f - .64f * audioHush) * culture.reposeRoomPercent() / 100f

    override fun init() {
        val oldSpot = spots.entries.firstOrNull { it.value === focused }?.key
        val oldReading = if (::panel.isInitialized && panelOpen) panel.readingPosition() else null
        val oldAction = if (::panel.isInitialized && panelOpen) panel.focusedActionId() else null
        pickX = Double.NaN
        spots.clear()
        for (spot in Spot.entries) {
            val outline = ArchiveButton.Surface { graphics, x, y, w, h, _, focused, hover, pressed, _, _ ->
                if (pressed || focused && hover > .02f) {
                    val shape = StellarSceneGlass.Geometry(x, y, w, h, 6f)
                    shape.outline(graphics, 0f, if (pressed || focused) 1.25f else .7f,
                        D.alpha(accent(), if (focused) 1f else .72f * hover))
                }
            }
            spots[spot] = control(spot.label, outline) { activate(spot) }.also {
                it.cornerRadius = 6f
                it.visibleText = Component.empty()
                it.hitRegion = { mx, my -> hit(mx, my) == spot.geometry }
            }
        }
        val exitLabel = Component.translatable("gui.back")
        val exitW = (font.width(exitLabel) + 18).coerceAtMost(width / 3)
        exit = control(exitLabel, action = ::closeRoom)
        exit.place(width - exitW - 9, height - 27, exitW, 18)
        val navLabel = reposeText("navigation")
        nav = control(navLabel, action = ::toggleNavigation)
        nav.place(9, height - 27, (font.width(navLabel) + 18).coerceAtMost(width / 2), 18)
        restoreQuiet = control(reposeText("quiet.leave"), action = { setQuiet(false) })
        val restoreW = (font.width(restoreQuiet.message) + 18).coerceAtMost(width - 18)
        restoreQuiet.place(width - restoreW - 9, height - 27, restoreW, 18)

        val paneWidth = (width * .44f).roundToInt().coerceAtLeast(145).coerceAtMost((width - 18).coerceAtLeast(1))
        val panelX = width - paneWidth - 9
        panel = addRenderableWidget(ArchivePane(font, title, ::accent, flat = true)).also {
            it.place(panelX, 43, paneWidth, (height - 80).coerceAtLeast(1))
            it.reduceMotion = culture::reposeReducedMotion
            it.surface = { graphics, x, y, w, h ->
                D.box(graphics, x, y, w, h, if (contrast()) 0xff141210.toInt() else 0xf2241e19.toInt(),
                    D.alpha(accent(), if (contrast()) .8f else .30f), 5f)
            }
        }
        closePanel = control(reposeText("panel.close"), action = ::dismissPanel)
        closePanel.place(panelX, 21, paneWidth, 18)
        updatePositions()
        syncControls()
        if (panelOpen) {
            buildPanel(false)
            oldReading?.let(panel::restoreReading)
            if (oldAction != null) panel.restoreActionFocus(oldAction)
            setInitialFocus(panel)
        } else if (quiet) setInitialFocus(restoreQuiet)
        else if (oldSpot != null) setInitialFocus(spots.getValue(oldSpot))
    }

    private fun control(label: Component, surface: ArchiveButton.Surface? = null, action: () -> Unit): ArchiveButton =
        addRenderableWidget(ArchiveButton(font, 0, 0, 1, 18, label, ::accent, action = action)).also {
            it.surface = surface ?: ArchiveButton.Surface { g, x, y, w, h, _, focused, hover, pressed, _, _ ->
                D.box(g, x, y, w, h, if (contrast()) 0xff141210.toInt() else 0xc9231c16.toInt(),
                    D.alpha(accent(), if (focused) 1f else if (pressed) .83f else .24f + .35f * hover))
            }
            it.reduceMotion = ::still
            it.tooltip = if (surface == null) Tooltip.create(label) else null
        }

    private fun contrast() = UiPreferences.configured().highContrast()
    private fun accent() = if (contrast()) 0xffffe1ac.toInt() else 0xffe0b783.toInt()

    private fun updatePositions() {
        val view = pose ?: return
        val anchors = ReposeEnvironments.layout?.anchors ?: return
        val aspect = width / height.toFloat()
        for ((spot, control) in spots) {
            val uv = anchors[spot.key]?.let { view.project(it, aspect) }
            val cx = ((uv?.x ?: .5f) * width).roundToInt().coerceIn(10, (width - 10).coerceAtLeast(10))
            val cy = ((uv?.y ?: .5f) * height).roundToInt().coerceIn(10, (height - 38).coerceAtLeast(10))
            control.place(cx - 8, cy - 8, 16, 16)
        }
    }

    private fun hit(x: Double, y: Double): Int {
        val view = pose ?: return 0
        if (x < 0 || y < 0 || x >= width || y >= height - 29 || panelOpen || quiet || immersive || closing) return 0
        if (x != pickX || y != pickY) {
            pickX = x
            pickY = y
            picked = ReposeMesh.cabin().hit(view.eye, view.ray((x / width).toFloat(), (y / height).toFloat(), width / height.toFloat()))
        }
        return picked
    }

    private fun syncControls() {
        panel.visible = panelOpen && !quiet && !immersive && !closing
        closePanel.visible = panel.visible
        nav.visible = !quiet && !immersive && !closing
        exit.visible = nav.visible
        restoreQuiet.visible = quiet && !closing
        spots.values.forEach { it.visible = !panelOpen && !quiet && !immersive && !closing }
    }

    private fun activate(spot: Spot) {
        if (spot == Spot.SEAT) {
            seated = !seated
            minecraft?.narrator?.sayNow(reposeText(if (seated) "seat.sit" else "seat.stand"))
        } else if (spot == Spot.POD) setQuiet(true)
        else {
            section = spot
            navigation = false
            showPanel()
        }
    }

    private fun toggleNavigation() {
        if (panelOpen && navigation) dismissPanel()
        else {
            navigation = true
            section = null
            showPanel()
        }
    }

    private fun showPanel() {
        val wasOpen = panelOpen
        panelOpen = true
        syncControls()
        buildPanel(false)
        if (!wasOpen) panel.revealPanel(true, true, !still())
        setInitialFocus(panel)
    }

    private fun dismissPanel(): Unit {
        if (!panelOpen) return
        panelOpen = false
        panel.revealPanel(false, true, !still())
        syncControls()
        setInitialFocus(section?.let(spots::get) ?: nav)
    }

    private fun setQuiet(active: Boolean) {
        if (panelOpen) dismissPanel()
        quiet = active
        syncControls()
        setInitialFocus(if (active) restoreQuiet else spots.getValue(Spot.POD))
        tooltip.clear()
    }

    private fun setImmersive(active: Boolean) {
        if (panelOpen) dismissPanel()
        immersive = active
        syncControls()
        if (active) {
            focused = null
            minecraft?.narrator?.sayNow(reposeText("view.immersive.exit"))
        } else setInitialFocus(spots.getValue(Spot.WINDOW))
        tooltip.clear()
    }

    private fun paragraph(id: String, body: Component, heading: Boolean = false): ArchivePane.Block {
        val scale = if (heading) 1.12f else 1f
        val lines = font.split(body, (panel.contentWidth / scale).toInt().coerceAtLeast(1))
        return ArchivePane.Block(id, lines.size * 13 + (if (heading) 9 else 6), emptyList()) { g, x, y, _, _, _ ->
            val pose = g.pose()
            pose.pushPose()
            pose.translate(x.toFloat(), (y + 3).toFloat(), 0f)
            pose.scale(scale, scale, 1f)
            lines.forEachIndexed { i, line ->
                g.drawString(font, line, 0, (i * 13 / scale).toInt(), if (heading) accent() else D.TEXT, false)
            }
            pose.popPose()
        }
    }

    private fun action(id: String, label: Component, selected: Boolean = false, run: () -> Unit): ArchivePane.Block {
        val row = ArchivePane.Action(id, label, 0, 0, panel.contentWidth, 19, run).also { it.tooltip = true }
        return ArchivePane.Block(id, 22, listOf(row)) { g, x, y, mx, my, now ->
            panel.hover(row, g, x, y, mx, my, now, selected = selected, flatChrome = true)
        }
    }

    private fun buildPanel(keepAnchor: Boolean = true) {
        val spot = section
        val rows = buildList {
            add(paragraph("heading", spot?.label ?: reposeText("navigation"), true))
            when (spot) {
                null -> {
                    add(paragraph("hint", hint))
                    add(action("panorama", reposeText("view.panorama")) {
                        seated = false
                        dismissPanel()
                    })
                    for (entry in Spot.entries) add(action("spot.${entry.key}", entry.label) {
                        if (entry == Spot.SEAT) dismissPanel()
                        activate(entry)
                    })
                    add(action("immersive", ReposeEnvironments.Preset.IMMERSIVE.label) { setImmersive(true) })
                }
                Spot.WINDOW -> {
                    for (preset in ReposeEnvironments.Preset.entries) add(action(preset.key, preset.label, preset == selected) {
                        if (preset == ReposeEnvironments.Preset.IMMERSIVE) setImmersive(true)
                        else {
                            selected = preset
                            buildPanel()
                        }
                    })
                    val quality = ArchiveQuality.current()
                    add(action("quality", reposeText("quality", reposeText("quality.${quality.name.lowercase(Locale.ROOT)}"))) {
                        quality.cycle()
                        buildPanel()
                    })
                    add(action("parallax", state("parallax", culture.reposeParallax())) {
                        culture.setReposeParallax(!culture.reposeParallax())
                        buildPanel()
                    })
                    add(action("motion", state("motion", culture.reposeReducedMotion())) {
                        culture.setReposeReducedMotion(!culture.reposeReducedMotion())
                        buildPanel()
                    })
                }
                Spot.ECOLOGY -> {
                    add(paragraph("ecology", reposeText("ecology.body")))
                    add(archive("humanistic_declaration"))
                }
                Spot.MEMORY -> {
                    for ((key, document) in ARCHIVES) {
                        add(paragraph(key, reposeText("archive.$key")))
                        add(archive(document))
                    }
                }
                Spot.DRINK -> {
                    drink?.let { add(paragraph("drink", reposeText("drink.served", reposeText("drink.$it")))) }
                    if (drinkEasterEgg && culture.humor()) add(paragraph("drink.egg", reposeText("drink.humor")))
                    for (choice in DRINKS) add(action(choice, reposeText("drink.$choice"), drink == choice) {
                        drinkEasterEgg = culture.humor() && choice == "water" && drink == choice
                        drink = choice
                        pourStarted = D.now()
                        minecraft?.narrator?.sayNow(reposeText("drink.served", reposeText("drink.$choice")))
                        buildPanel()
                    })
                }
                Spot.NOTES -> {
                    add(paragraph("source", reposeText("notes.source")))
                    for (i in 1..3) add(paragraph("note.$i", reposeText("notes.$i")))
                    if (culture.humor()) add(paragraph("note.humor", reposeText("notes.humor")))
                    notesLoading = GuidePrivateNotes.loading()
                    if (notesLoading) add(paragraph("private-note-loading", Component.translatable("gt_shanhai.ukn.notes.loading")))
                    else add(action("private-note-edit", reposeText("notes.private"), run = ::editPrivateNote))
                }
                Spot.HONORS -> {
                    val records = honorsSnapshot.takeUnless { it?.getBoolean("unavailable") == true ||
                        it?.getBoolean("archiveWritePending") == true }.records("honorArchive")
                    if (records.isEmpty()) add(paragraph("empty", reposeText("honors.empty")))
                    for (record in records) {
                        val id = record.getString("id")
                        add(paragraph(id, Component.translatableWithFallback("gt_shanhai.personnel.honor.$id.name", id)))
                    }
                }
                Spot.MUSIC -> {
                    add(action("music", state("music", musicOn)) {
                        musicOn = !musicOn
                        buildPanel()
                    })
                    add(action("automatic", reposeText("music.automatic"), selectedTrack == null) {
                        selectedTrack = null
                        musicOn = true
                        buildPanel()
                    })
                    for (track in ReposeEnvironments.Track.entries) {
                        add(action(track.key, reposeText("music.${track.key}"), selectedTrack == track) {
                            selectedTrack = track
                            musicOn = true
                            buildPanel()
                        })
                    }
                    addVolume("music.volume", culture.reposeMusicPercent(), culture::setReposeMusicPercent)
                    addVolume("room.volume", culture.reposeRoomPercent(), culture::setReposeRoomPercent)
                }
                Spot.SEAT, Spot.POD -> Unit
            }
        }
        panel.replace(rows, keepAnchor)
    }

    private fun MutableList<ArchivePane.Block>.addVolume(key: String, value: Int, updated: (Int) -> Unit) {
        val label = reposeText(key, value)
        add(paragraph(key, label))
        for (delta in listOf(-10, 10)) {
            val target = (value + delta).coerceIn(0, 100)
            add(action("$key.$delta", reposeText(if (delta < 0) "volume.lower" else "volume.raise", label)) {
                updated(target)
                buildPanel()
            })
        }
    }

    private fun state(key: String, enabled: Boolean) = reposeText("setting.$key",
        reposeText(if (enabled) "setting.on" else "setting.off"))

    private fun archive(document: String) = action(document, reposeText("archive.link.$document")) {
        KnowledgeAccess.open(GuideDestination(GuideId(GTDishanhaiMod.MOD_ID, document)))
    }

    private fun editPrivateNote() {
        if (GuidePrivateNotes.loading()) return
        val saved = { if (panelOpen && section == Spot.NOTES) buildPanel() }
        val editor = GuideNoteEditor.resume(NOTE_DOCUMENT, saved) ?: GuideNoteEditor(
            GuidePrivateNotes.forDocument(NOTE_DOCUMENT).maxByOrNull { it.modifiedAt } ?: GuideNote(
                document = NOTE_DOCUMENT, anchor = null, node = null, quote = null, body = ""), saved)
        ForgeHooksClient.pushGuiLayer(minecraft, editor)
    }

    override fun render(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        if (minecraft?.screen !== this || (minecraft?.window?.width ?: 0) < 1 ||
            (minecraft?.window?.height ?: 0) < 1) {
            backdrop.pause()
            return
        }
        val now = D.now()
        val reduced = still()
        val presence = reposeSpring(visibility, if (closing) 0f else 1f, now, reduced).coerceIn(0f, 1f)
        audioGain = presence
        val hush = reposeSpring(quietBlend, if (quiet || immersive) 1f else 0f, now, reduced).coerceIn(0f, 1f)
        audioHush = hush
        val shift = if (culture.reposeParallax() && !closing && !quiet && !immersive && !panelOpen && !reduced) .028f else 0f
        val focusedView = section?.view?.takeIf { panelOpen }
        val destination = when {
            immersive -> View.IMMERSIVE
            quiet -> View.QUIET
            focusedView != null -> focusedView
            seated -> View.SEATED
            else -> View.PANORAMA
        }
        val layout = ReposeEnvironments.layout
        val next = layout?.views?.get(destination)?.let { target ->
            camera.advance(target, (mx.toFloat()/width-.5f).coerceIn(-.5f,.5f) * shift,
                (.5f-my.toFloat()/height).coerceIn(-.5f,.5f) * shift * .56f,
                if (focusedView == null) 0f else (width / height.toFloat() * .13f).coerceAtMost(.26f), reduced, now)
        }
        val old = pose
        if (next == null || old == null || next.eye != old.eye || next.yaw != old.yaw ||
            next.pitch != old.pitch || next.lens != old.lens) pickX = Double.NaN
        pose = next
        updatePositions()
        val pointer = hit(mx.toDouble(), my.toDouble())
        val keyboard = spots.entries.firstOrNull { it.value.visible && it.value.isFocused && minecraft?.lastInputType?.isKeyboard == true }?.key
        val highlight = keyboard?.geometry ?: pointer
        val pour = if (!reduced && pourStarted != Long.MIN_VALUE) {
            val elapsed = (now - pourStarted) / 830f
            (.60f * (1f - abs(elapsed * 2f - 1f))).coerceAtLeast(0f)
        } else 0f
        val frame = ReposeEnvironments.frames[environment()]
        val ready = backdrop.draw(g, width, height, frame, next, hush, presence, highlight, pour, reduced, now)
        if (!ready && !immersive) D.label(g, font, unavailable, 12, height / 2, width - 24)
        val contrast = contrast()
        val chrome = if (immersive) 0f else presence * (1f - hush)
        if (chrome > .01f) {
            D.label(g, font, title, 12, 12, width - 24, D.alpha(if (contrast) D.TEXT else accent(), chrome), 1.2f)
            if (culture.care() && height >= 160 && !panelOpen && destination == View.PANORAMA) {
                layout?.anchors?.get("motto")?.let { next?.project(it, width / height.toFloat()) }?.let { at ->
                    val span = (width * .40f).roundToInt()
                    val scale = minOf(.78f, span / font.width(splash).toFloat())
                    val textWidth = (font.width(splash)*scale).roundToInt()
                    D.label(g, font, splash, (at.x * width).roundToInt() - textWidth / 2,
                        (at.y * height).roundToInt(), textWidth + 2, D.alpha(D.TEXT, .86f * chrome), scale)
                }
            }
        }
        super.render(g, mx, my, partial)
        if (!panelOpen && !immersive) panel.renderClosingPanel(g, partial)
        if (!quiet && !immersive && !closing && !panelOpen) {
            val spot = keyboard ?: Spot.entries.firstOrNull { it.geometry == pointer }
            if (spot != null) {
                if (tipTheme == null || tipContrast != contrast) {
                    tipContrast = contrast
                    tipTheme = TooltipTheme.material(Density.LIGHT, accent(), contrast)
                }
                val button = spots.getValue(spot)
                val anchor = if (keyboard == null) Rect(mx - 2, my - 2, 4, 4)
                    else Rect(button.x, button.y, button.width, button.height)
                tooltip.show(g, font, spot, spot, { spot.hint }, anchor, emptyList(), tipTheme, now, 140, reduced)
            } else tooltip.hide(g, now, reduced)
        } else tooltip.clear()
    }

    override fun tick() {
        if (minecraft?.screen !== this) return
        if (closing && (still() || visibility.value() <= .006f && visibility.destination() == 0f)) pop()
        if (honorsSnapshot !== PersonnelClient.snapshot) {
            honorsSnapshot = PersonnelClient.snapshot
            if (section == Spot.HONORS && panelOpen) buildPanel()
        }
        if (section == Spot.NOTES && panelOpen && notesLoading && !GuidePrivateNotes.loading()) buildPanel()
    }

    override fun onClose() {
        when {
            closing -> { closing = false; syncControls(); setInitialFocus(exit) }
            immersive -> setImmersive(false)
            quiet -> setQuiet(false)
            panelOpen -> dismissPanel()
            else -> closeRoom()
        }
    }

    private fun closeRoom() {
        if (closing) return
        if (panelOpen) dismissPanel()
        closing = true
        syncControls()
        if (still()) pop()
        else visibility.setTarget(0f, D.now())
    }

    private fun pop() {
        if (popIssued) return
        popIssued = true
        val game = minecraft ?: return
        ForgeHooksClient.popGuiLayer(game)
        if (game.screen === origin) returned()
    }

    override fun keyPressed(key: Int, scan: Int, modifiers: Int): Boolean {
        if (key == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true }
        if (closing || immersive) return true
        return super.keyPressed(key, scan, modifiers)
    }

    override fun removed() {
        tooltip.clear()
        backdrop.close()
        StarLifterProfile.mark("Repose.Disposed")
        super.removed()
    }

    override fun isPauseScreen() = false

    companion object {
        private val NOTE_DOCUMENT = GuideId(GTDishanhaiMod.MOD_ID, "interstellar_repose").toString()
        private val DRINKS = listOf("tea", "water", "milk")
        private val ARCHIVES = listOf(
            "blue" to "worldview_index",
            "followers" to "worldview_genesis",
            "bridge" to "worldview_bridge_and_gate",
            "community" to "worldview_union_origin",
            "memory" to "humanistic_declaration",
        )

        fun open(origin: Screen, returned: () -> Unit = {}) {
            val game = Minecraft.getInstance()
            if (game.screen !== origin) return
            StarLifterProfile.mark("Repose.Open")
            KnowledgeScreens.open(game, InterstellarReposeScreen(origin, returned))
        }
    }
}
