package com.dishanhai.gt_shanhai.client.gui.asteria

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumMotion
import com.dishanhai.gt_shanhai.client.gui.terminal.StellarStyle
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.renderer.asteria.AsteriaFirmament
import com.dishanhai.gt_shanhai.client.renderer.asteria.AsteriaPreview
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaMachine
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaTelemetry
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaTelemetry.Job
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalSounds as Sound
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea as Box
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.lowdragmc.lowdraglib.gui.modular.ModularUIGuiContainer
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner
import net.minecraft.network.chat.Component
import net.minecraftforge.fml.ModList
import org.joml.Vector2i
import org.lwjgl.glfw.GLFW.*
import org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT
import kotlin.math.roundToInt

internal fun tr(key: String, vararg args: Any) = Component.translatable("gt_shanhai.asteria.ui.$key", *args)
internal const val RINGED_SKY = ShanhaiUiClientConfig.ASTERIA_DEFAULT_SKY
internal const val SKY_COUNT = ShanhaiUiClientConfig.ASTERIA_SKIES
internal fun mode(index: Int) = Component.translatable(if (index == 0) "gtceu.asteria_mining" else "gtceu.asteria_collection")

internal enum class Page(val icon: String) {
    HOME("overview"), VIEW("observe"), MINING("pick"), IO("io"), STRUCTURE("structure"),
    DIAG("diagnostics"), CONTROL("control"), LOG("log"), PARALLEL("bolt");
    val label get() = tr(name.lowercase())
    val scene get() = this == HOME || this == VIEW || this == STRUCTURE
}

internal class ConsoleLayout @JvmOverloads constructor(width: Int, height: Int, wide: Boolean, inspector: Boolean,
                                                       lift: Int = 0, drawer: Float = if (inspector) 1f else 0f,
                                                       observation: Boolean = false) {
    val scale = minOf(width / 720f, height / 504f).coerceAtLeast(.01f)
    val w = (width / scale).roundToInt()
    val h = (height / scale).roundToInt()
    val rail = if (w < 790) 98 else 116
    val emblem = Box(23,19,26,26)
    val side = Box(w - (220 * drawer).roundToInt(), 64, 208, h - 114)
    val main = if (wide) Box(12, 12, w - 24, h - 24)
        else if (observation) Box(rail+24,64+lift,w-rail-36,h-135)
        else Box(rail + 24, 64 + lift, side.x - rail - 36, h - 114)
    // Keep the GPU allocation fixed throughout a drawer slide. Only the optical centre moves.
    val scene = if (wide) main else if (observation) main.copy(y=main.y+30,height=main.height-30) else {
        val span = w - rail - 36 - if (inspector) 220 else 0
        Box(main.x + (main.width-span)/2, main.y + 27, span, main.height - 76)
    }
    val gesture = if (wide || observation) scene else Box(main.x, main.y + 27, main.width, main.height - 76)
    val timeline = Box(12,h-61,w-24,51)
    val seek = if (observation) Box(timeline.x+46,timeline.y+23,timeline.width-160,17)
        else Box(side.x + 34, side.y + 95, side.width - 46, 16)
    val dock = Box((w - 436) / 2, h - 41, 436, 34)
    val navigation = Box(12,64,rail,52 + 31 * Page.entries.size)
    // The shader uses a bottom-left origin. Keep the disc between the rail and the dock.
    val panelFocusX = main.x * .5f / w
    val panelFocusY = minOf(.31f,1f - (navigation.bottom + dock.y) * .5f / h)
    fun tab(i: Int) = Box(navigation.x+5,navigation.y+34+31*i+(if(i>=2) 6 else 0)+(if(i>=5) 6 else 0),rail-10,28)
    fun dockAction(i: Int) = Box(dock.x+4+i*108,dock.y+3,104,28)
    fun milestone(i: Int, count: Int): Box {
        val span = main.width - 32
        val start = i * span / count
        return Box(main.x+18+start,main.y+54,(i+1)*span/count-start-4,32)
    }
    fun parallelReading(i: Int): Box {
        val span = main.width - 32
        val start = i * span / 3
        return Box(main.x+16+start,main.y+142,(i+1)*span/3-start,60)
    }
    fun sheet(offset: Int) = Box((w-460)/2,(h-286)/2+offset,460,286)
    fun skyChoice(sheet: Box, index: Int): Box {
        val span = sheet.width - 32
        val start = (index-1)*span/SKY_COUNT
        return Box(sheet.x+16+start,sheet.y+74,index*span/SKY_COUNT-start-3,27)
    }
    fun part(i: Int) = Box(main.x+53+i*25,main.y+1,24,24)
    fun observationPart(i: Int): Box {
        val gap = (main.width - 192)/5
        return Box(main.x+54+i*gap,main.y+1,gap-2,25)
    }
    fun fraction(x: Double) = ((x - seek.x) / seek.width).coerceIn(0.0, 1.0)

    // Keep the identity, energy calculation and actions visible even with 16 inputs and 16 outputs.
    val recipeHeader get() = Box(main.x+12,main.y+9,main.width-24,47)
    val energy get() = Box(main.x+12,main.y+61,main.width-24,36)
    val flowList get() = Box(main.x+12,main.y+106,main.width-24,main.height-184)
    fun recipeAction(index: Int): Box {
        val span = main.width-24
        val y = main.bottom-40
        return when (index) {
            0 -> Box(main.x+12,y,span/3-4,30)
            1 -> Box(main.x+12+span/3,y,span-span/3,30)
            else -> Box(main.x+12,y-34,span,29)
        }
    }
}

internal class MiningConsole(val host: ModularUIGuiContainer, val machine: AsteriaMachine) {
    val production = com.dishanhai.gt_shanhai.client.gui.terminal.ProductionDesk(host, false)
    private val widget = host.modularUI.mainGroup.widgets.filterIsInstance<AsteriaTelemetry>().singleOrNull()
    val data get() = widget?.received()
    val letters = TerminalTypography.forMillennium()
    var shown = true
        set(value) {
            // F6 and both panel buttons share the GT menu's single latest acknowledgement.
            if (value || pending == 0) field = value
        }
    var page = Page.HOME
    val researchMask get() = widget?.researchMask() ?: -2
    val researchBase get() = widget?.legacyBase() ?: 0L
    var researchConfirm = -1
    var researchNode = -1
    var wide = false
    var inspector = true
    var sky: Int
        get() = ShanhaiUiClientConfig.asteriaSky()
        set(value) = ShanhaiUiClientConfig.setAsteriaSky(value)
    var contrast = false
    var still = false
    val frozen get() = still || UiPreferences.configured().reducedMotion()
    val camera = ConsoleCamera()
    val motion = ConsoleMotion()
    var entrance = MillenniumMotion.Entrance()
        private set
    private val opening by lazy(LazyThreadSafetyMode.NONE) { AsteriaOpening(letters) }
    private val heldDuringOpening = mutableSetOf<Int>()
    private val clicks = ModelClicks()
    var focus = 0
    var dialog: String? = null
        set(value) {
            if (value != field) {
                targets.clear()
                keyboard = null
                clicks.reset()
            }
            field = value
        }
    var selected: Job? = null
    var recipeViewer: Screen? = null
        private set

    fun viewingRecipes(screen: Screen?): Boolean {
        val viewer = recipeViewer ?: return false
        return screen === viewer || RecipeLink.previewOf(screen, viewer)
    }
    val list = ConsoleList()
    val catalog = MiningCatalog()
    private var catalogOrigin: Pair<String, Int>? = null
    var pending = 0
    var note: Component? = null
    var noteKey = ""
        private set
    var noteSequence = 0L
        private set
    private var expires = 0L
    private var requestDeadline = 0L
    private var previous = Util.getMillis()
    private var animation = 0.0
    var replay: Job? = null
    var playing = false
    private var elapsed = 0.0
    val observed get() = replay ?: data?.job()
    val detail get() = selected ?: observed ?: sample(samples())
    val observing get() = page == Page.VIEW && !wide
    private var sampleIndex = 0
    fun samples(): List<Job> {
        val snapshot = data ?: return emptyList()
        return catalog.rows(snapshot.recipes(), snapshot.mode())
    }
    fun sample(list: List<Job>) = if (list.isEmpty()) null else list[Math.floorMod(sampleIndex,list.size)]
    fun cycle(delta: Int) { sampleIndex += delta }
    val fraction get() = observed?.let { (if (replay == null) it.progress().toDouble() else elapsed)
        .div(it.duration().coerceAtLeast(1)).coerceIn(0.0, 1.0).toFloat() } ?: 0f

    data class Target(val id: String, val area: Box, val label: Component, val run: () -> Unit,
                      val intent: String = id)
    val targets = mutableListOf<Target>()
    var keyboard: String? = null
    private var showKeyHint = false
    private var pointerX = 0
    private var pointerY = 0
    var pressed: String? = null
    private var armed: String? = null
    private var startX = 0.0
    private var startY = 0.0
    private var prevReplay: Job? = null
    private var prevElapsed = 0.0
    private var prevPlay = false
    private var layout = ConsoleLayout(host.width, host.height, wide, inspector)

    fun focusPart(index: Int) {
        if (focus != index) Sound.FOCUS.play()
        focus = index
        camera.focus(index,page == Page.VIEW)
    }

    fun open(next: Page) {
        blur()
        wide = false
        val previousPage = page
        if (next != previousPage) Sound.NAVIGATE.play()
        page = next
        if (next == Page.PARALLEL) researchNode = -1
        researchConfirm = -1
        if (next != previousPage && next.scene) focusPart(if (next == Page.STRUCTURE) 4 else 0)
        if (next != Page.IO) selected = null
        val returning = catalogOrigin.takeIf { previousPage == Page.IO && next == Page.MINING }
        if (next != Page.IO) catalogOrigin = null
        list.reset(returning?.second ?: 0)
        keyboard = returning?.first
        dialog = null
        targets.clear()
    }

    fun inspect(job: Job, id: String, index: Int) {
        catalogOrigin = id to list.returnPosition(index)
        selected = job
        open(Page.IO)
    }

    fun filter(mode: Int) {
        if (catalog.filter == mode) return
        catalog.filter = mode
        list.reset()
        targets.clear()
    }

    fun live() { replay = null; playing = false; elapsed = 0.0 }

    fun replayOpening() {
        if (frozen) return
        blur()
        dialog = null
        entrance = MillenniumMotion.Entrance()
        opening.announce = true
    }

    fun preview(job: Job, at: Double) {
        replay = job
        elapsed = job.duration() * at.coerceIn(0.0, 1.0)
        playing = false
    }

    /** The detail page owns its sample. A different replay must not hijack Space. */
    fun playDetail() {
        val source = detail ?: return
        if (source !== replay) {
            preview(source,source.progress().coerceAtLeast(0).toDouble()/source.duration().coerceAtLeast(1))
        }
        if (fraction >= 1f) elapsed = 0.0
        open(Page.VIEW)
        playing = true
    }

    fun play(example: Job? = null) {
        if (replay == null) {
            val source = example ?: data?.job() ?: sample(samples()) ?: return
            preview(source, fraction.toDouble())
            if (!wide && !page.scene) open(Page.VIEW)
            if (source.progress() < 0) focusPart(0)
        }
        if (fraction >= 1f) elapsed = 0.0
        playing = !playing
    }

    private fun message(key: String, time: Long = 2700) {
        when (key) {
            "pending" -> Sound.SUBMIT.play()
            "accepted" -> Sound.SUCCESS.play()
            "rejected", "timeout", "viewer_missing" -> Sound.REJECT.play()
        }
        val label = tr(key)
        note = label
        noteKey = key
        noteSequence++
        expires = Util.getMillis() + time
        Minecraft.getInstance().narrator.sayNow(label)
    }

    fun send(command: String) {
        dialog = null
        if (pending != 0) return
        pending = widget?.submit(command) ?: 0
        if (pending > 0) {
            message("pending", 6000)
            requestDeadline = expires
        } else message("rejected")
    }

    fun changeZoom(delta: Float) = camera.zoom(delta)

    fun recipes(index: Int) {
        if (ModList.get().isLoaded("jei")) {
            try {
                if (RecipeLink.open(index) { recipeViewer = it }) return
            } finally {
                if (Minecraft.getInstance().screen !== recipeViewer) recipeViewer = null
            }
        }
        message("viewer_missing")
    }

    fun resumeMenu() {
        recipeViewer = null
        blur()
        targets.clear()
        previous = Util.getMillis()
    }

    private fun back() {
        when {
            pressed != null -> blur()
            dialog != null -> dialog = null
            wide -> wide = false
            page == Page.IO && catalogOrigin != null -> open(Page.MINING)
            page != Page.HOME -> open(Page.HOME)
            replay != null -> live()
            else -> host.onClose()
        }
    }

    fun blur() {
        production.blur()
        entrance.pause()
        showKeyHint = false
        heldDuringOpening.clear()
        clicks.reset()
        if (pressed == "@model") camera.release(cancel = true)
        if (pressed == "@seek") { replay = prevReplay; elapsed = prevElapsed; playing = prevPlay }
        if (pressed == "@scroll") targets.clear()
        list.cancel()
        armed = null
        pressed = null
    }

    fun press(mx: Double, my: Double, button: Int) {
        if (entrance.active) {
            if (button == 0) entrance.requestSkip()
            return
        }
        if (button == 1) return back()
        if (button != 0 || pressed != null) return
        keyboard = null
        val l = layout
        startX = mx / l.scale
        startY = my / l.scale
        val hit = targets.lastOrNull { it.area.contains(startX, startY) }
        if (hit != null) {
            clicks.reset()
            pressed = hit.id
            armed = hit.intent
        } else if (dialog == null && !wide && !page.scene && list.grab(startX, startY)) {
            pressed = "@scroll"
            clicks.reset()
        } else if (dialog == null && (page.scene || wide) && l.gesture.contains(startX, startY)) {
            pressed = "@model"
            camera.grab(Util.getMillis())
        } else if (dialog == null && (observing || !wide && inspector && page != Page.STRUCTURE && page != Page.IO) &&
            l.seek.contains(startX, startY)) {
            val source = observed ?: (if (observing) sample(samples()) else null) ?: return
            pressed = "@seek"
            clicks.reset()
            prevReplay = replay
            prevElapsed = elapsed
            prevPlay = playing
            if (observed == null) preview(source,0.0)
            drag(mx, my, button)
        }
    }

    fun drag(mx: Double, my: Double, button: Int) {
        if (button != 0) return
        val l = layout
        val x = mx / l.scale
        when (pressed) {
            "@model" -> camera.drag(x - startX, my / l.scale - startY, Util.getMillis())
            "@seek" -> observed?.let { preview(it, l.fraction(x)) }
            "@scroll" -> list.drag(my / l.scale)
        }
    }

    fun release(mx: Double, my: Double, button: Int) {
        if (button != 0) return
        val key = pressed ?: return
        val intent = armed
        armed = null
        if (key == "@scroll") {
            list.drag(my / layout.scale, release = true)
            pressed = null
            targets.clear()
            return
        }
        drag(mx, my, button)
        pressed = null
        val l = layout
        if (key == "@model") {
            if (!camera.release(cancel = false, now = Util.getMillis()) || !l.gesture.contains(mx / l.scale, my / l.scale)) clicks.reset()
            else if (clicks.doubleClick(Util.getMillis(),startX,startY)) focusPart(if (focus == 3) 0 else 3)
            return
        }
        val hit = targets.lastOrNull { it.id == key && it.intent == intent &&
            it.area.contains(mx / l.scale, my / l.scale) } ?: return
        activate(hit)
    }

    private fun activate(hit: Target) {
        val previousPage = page
        val previousFocus = focus
        val previousDialog = dialog
        val previousNotice = noteSequence
        motion.activate(hit.id)
        hit.run()
        if (previousNotice != noteSequence || page != previousPage || focus != previousFocus) return
        when {
            dialog != previousDialog -> if (dialog == null) Sound.CLOSE.play() else Sound.OPEN.play()
            !entrance.active -> Sound.ADJUST.play()
        }
    }

    fun scroll(mx: Double, my: Double, delta: Double) {
        if (entrance.active || dialog != null || pressed != null) return
        val l = layout
        if (!l.main.contains(mx / l.scale, my / l.scale)) return
        if (!delta.isFinite()) return
        if (wide || page.scene) changeZoom(delta.toFloat() * .1f)
        else {
            val first = list.first
            list.wheel(delta)
            if (first != list.first) targets.clear()
        }
    }

    fun keyUp(code: Int) { heldDuringOpening.remove(code) }

    fun key(code: Int, mods: Int) {
        if (code in heldDuringOpening) return
        if (entrance.active) {
            heldDuringOpening.add(code)
            when (code) {
                GLFW_KEY_ESCAPE, GLFW_KEY_SPACE, GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER -> entrance.requestSkip()
                GLFW_KEY_E -> host.onClose()
            }
            return
        }
        if (code == GLFW_KEY_ESCAPE) return back()
        if (pressed != null) return
        if (code == GLFW_KEY_TAB && targets.isNotEmpty()) {
            val i = targets.indexOfFirst { it.id == keyboard }
            val reverse = mods and GLFW_MOD_SHIFT != 0
            val t = targets[Math.floorMod(if (reverse) (if (i == -1) 0 else i) - 1 else i + 1, targets.size)]
            keyboard = t.id
            showKeyHint = true
            Minecraft.getInstance().narrator.sayNow(t.label)
            return
        }
        if (code == GLFW_KEY_ENTER || code == GLFW_KEY_KP_ENTER) {
            targets.find { it.id == keyboard }?.let(::activate)
            return
        }
        if (dialog != null) return
        if (code == GLFW_KEY_P && mods == 0) return production.open()
        if (!wide && !page.scene && list.key(code)) {
            targets.clear()
            return
        }
        when (code) {
            in GLFW_KEY_1..GLFW_KEY_8 -> {
                val id = code - GLFW_KEY_1
                if (mods and GLFW_MOD_ALT != 0) open(Page.entries[id]) else sky = id + 1
            }
            GLFW_KEY_9 -> if (mods and GLFW_MOD_ALT != 0) open(Page.PARALLEL)
            GLFW_KEY_F6 -> { blur(); shown = false }
            GLFW_KEY_F -> wide = !wide
            GLFW_KEY_I -> inspector = !inspector
            GLFW_KEY_SLASH -> dialog = "help"
            GLFW_KEY_SPACE -> if (page == Page.IO && !wide) playDetail() else play()
            GLFW_KEY_L -> live()
            GLFW_KEY_HOME -> focusPart(focus)
            GLFW_KEY_LEFT -> if (wide || page.scene) camera.turn(-6f,0f)
            GLFW_KEY_RIGHT -> if (wide || page.scene) camera.turn(6f,0f)
            GLFW_KEY_UP -> if (wide || page.scene) camera.turn(0f,-5f)
            GLFW_KEY_DOWN -> if (wide || page.scene) camera.turn(0f,5f)
            GLFW_KEY_EQUAL, GLFW_KEY_KP_ADD -> if (wide || page.scene) changeZoom(.1f)
            GLFW_KEY_MINUS, GLFW_KEY_KP_SUBTRACT -> if (wide || page.scene) changeZoom(-.1f)
            GLFW_KEY_E -> back()
        }
    }

    fun draw(g: GuiGraphics, mx: Int, my: Int) {
        if (mx != pointerX || my != pointerY) showKeyHint = false
        pointerX = mx
        pointerY = my
        val now = Util.getMillis()
        val ms = (now - previous).coerceIn(0, 100)
        val delta = ms * .001
        previous = now
        if (pending > 0 && data?.request() == pending) {
            pending = 0
            message(if (data?.success() == true) "accepted" else "rejected")
        } else if (pending > 0 && now > requestDeadline) {
            pending = 0
            message("timeout")
        } else if (now > expires) note = null
        val reduced = frozen
        val foreground = Minecraft.getInstance().isWindowActive
        if (foreground || reduced) entrance.frame(now, reduced) else entrance.pause()
        val reveal = !entrance.active || entrance.elapsed >= OpeningFrame.REVEAL
        val active = dialog == null && foreground
        motion.frame(if (foreground) ms else 0L, page, dialog, inspector && !wide && !observing, reduced)
        camera.advance(ms, reduced, active && reveal && (page.scene || wide))
        if (active) {
            if (!reduced) animation += delta
            if (playing && !entrance.active) replay?.let {
                elapsed = minOf(it.duration().toDouble(), elapsed + delta * 20)
                if (elapsed >= it.duration()) playing = false
            }
        }
        motion.model.update(data, motion.millis, reduced || !active || replay != null || !(page.scene || wide))
        val ringTime = if (replay != null) elapsed else motion.model.ticks
        val ringPhase = if (replay != null) fraction else motion.model.phase
        layout = ConsoleLayout(host.width, host.height, wide, inspector, motion.lift, motion.drawer.value, observing)
        val l = layout
        // Other Render.Post handlers can still write depth after the GT screen was cancelled.
        g.flush()
        RenderSystem.depthMask(true)
        RenderSystem.clear(GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX)
        // A successful sky blit replaces every pixel, including during a dissolve.
        val painted = if (!contrast && !UiPreferences.configured().highContrast()) {
            if (sky in 9..SKY_COUNT && !page.scene && !wide)
                AsteriaFirmament.draw(g, sky, animation.toFloat(), reduced, l.panelFocusX, l.panelFocusY)
            else AsteriaFirmament.draw(g, sky, animation.toFloat(), reduced)
        } else {
            AsteriaFirmament.hide()
            false
        }
        if (!painted) g.fill(0, 0, host.width, host.height, StellarStyle.MINE.base)
        val box = l.scene
        val eye = camera.shown
        val model = !reveal || !(page.scene || wide) || AsteriaPreview.draw(g,
            (box.x * l.scale).roundToInt(), (box.y * l.scale).roundToInt(),
            (box.width * l.scale).roundToInt(), (box.height * l.scale).roundToInt(),
            eye.yaw, eye.pitch, eye.zoom, focus, ringTime, ringPhase,
            if (replay != null) fraction < 1 else data?.phase() == "working", reduced,
            if (replay != null) 1f else motion.model.oreIntake)
        targets.clear()
        var tip: Component? = null
        g.pose().pushPose()
        try {
            g.pose().scale(l.scale, l.scale, 1f)
            if (reveal) {
                val frame = ConsoleFrame(this, l, g, if (entrance.active) -1.0 else mx / l.scale.toDouble(),
                    if (entrance.active) -1.0 else my / l.scale.toDouble())
                frame.paint(model, ringPhase)
                tip = frame.tip
            }
            if (entrance.active) {
                targets.clear()
                opening.draw(g,l,entrance.elapsed, machine.pos.toShortString(), tr(data?.phase() ?: "sync"))
            }
        } finally { g.pose().popPose() }
        if (entrance.active) return
        // A remotely changed action may disappear and come back before mouse-up.
        if (armed != null && targets.none { it.id == pressed && it.intent == armed }) armed = null
        val focusTarget = keyboard?.let { id -> targets.find { it.id == id } }
        if (focusTarget == null) keyboard = null
        val font = Minecraft.getInstance().font
        // Restoring a row keeps the outline. Only explicit keyboard navigation opens a hint.
        if (focusTarget != null && showKeyHint && pressed == null) {
            val b = focusTarget.area
            val anchor = ClientTooltipPositioner { w, h, _, _, tw, th ->
                val x = ((b.x + b.width / 2) * l.scale).roundToInt() - tw / 2
                val above = (b.y * l.scale).roundToInt() - th - 6
                val y = if (above >= 6) above else (b.bottom * l.scale).roundToInt() + 6
                Vector2i(x.coerceIn(6, maxOf(6, w - tw - 6)), y.coerceIn(6, maxOf(6, h - th - 6)))
            }
            g.renderTooltip(font, font.split(focusTarget.label, (host.width - 16).coerceAtLeast(1)), anchor, mx, my)
        } else tip?.let { g.renderTooltip(font, it, mx, my) }
    }
}

private object RecipeLink {
    fun previewOf(screen: Screen?, viewer: Screen) =
        screen is com.dishanhai.gt_shanhai.integration.jei.AdaptiveRecipePreview && screen.returnsTo(viewer)

    fun open(index: Int, handoff: (Screen) -> Unit): Boolean {
        val runtime = com.dishanhai.gt_shanhai.client.ShanhaiJEIPlugin.getRuntime() ?: return false
        val type = if (index == 0) com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes.ASTERIA_MINING
            else com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes.ASTERIA_COLLECTION
        val category = com.gregtechceu.gtceu.integration.jei.recipe.GTRecipeTypeCategory.TYPES.apply(type)
        if (runtime.recipeManager.createRecipeLookup(category).get().findAny().isEmpty) return false
        val gui = runtime.recipesGui
        // showTypes synchronously fires Closing for the host.
        if (gui is Screen) handoff(gui)
        gui.showTypes(listOf(category))
        return Minecraft.getInstance().screen === gui
    }
}
