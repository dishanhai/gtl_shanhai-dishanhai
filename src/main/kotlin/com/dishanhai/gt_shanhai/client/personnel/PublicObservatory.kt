// Author: dishanhai
package com.dishanhai.gt_shanhai.client.personnel

import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.Event
import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.culture.EasterEggClient
import com.dishanhai.gt_shanhai.client.gui.ShanhaiTooltips
import com.dishanhai.gt_shanhai.client.renderer.preview.PublicObservatoryPass
import com.dishanhai.gt_shanhai.client.renderer.preview.PublicObservatoryPass.Layer
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.common.easteregg.EasterEggEventDispatcher
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveButton
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.config.CultureDisplayConfig
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ArchiveQuality
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.dishanhai.sh_better_ui.client.gui.tooltip.TooltipContent
import com.dishanhai.sh_better_ui.client.gui.tooltip.TooltipSession
import com.dishanhai.sh_better_ui.client.gui.tooltip.TooltipSurface
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver.Rect
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTypes
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.locale.Language
import net.minecraft.network.chat.Component
import net.minecraft.util.FormattedCharSequence
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** One public viewing session. The employee workspace retains its own background and reading state. */
internal class PublicObservatory : AutoCloseable {
    // Ordinals form the shader's scene contract. Keep the original six targets in their existing order.
    private enum class Material(
        val key: String, val red: Float, val green: Float, val blue: Float,
        val azimuth: Float, val cloud: Float, val satellite: Float, val light: Float,
        val gain: Float, val pitch: Float, val spectrum: Int = 0
    ) {
        TERRESTRIAL("terrestrial", .21f, .36f, .61f, .32f, .40f, 1f, .88f, 1f, 1f),
        GAS("gas", .71f, .38f, .20f, .47f, .29f, 1f, .75f, .94f, .96f),
        ICE_GIANT("ice_giant", .18f, .47f, .68f, .20f, .46f, 1f, .76f, .87f, 1.04f),
        ROCK("rock", .48f, .35f, .26f, .56f, .18f, 1f, .50f, .80f, .89f),
        FROZEN("frozen", .35f, .49f, .69f, .39f, .53f, 1f, .80f, .84f, 1.07f),
        RINGED("ringed", .64f, .43f, .22f, .65f, .32f, 1f, .94f, .95f, .98f),
        COMPACT_STAR("compact_star", .90f, .48f, .21f, .24f, .48f, 0f, 1.25f, .96f, 1.13f),
        MAGNETIC_STAR("magnetic_star", .16f, .48f, .91f, .73f, .68f, 0f, 1.30f, .91f, 1.17f),
        NEBULA("nebula", .44f, .30f, .72f, .94f, 1.14f, 0f, .70f, .74f, .92f),
        MEGASTRUCTURE("megastructure", .85f, .53f, .22f, .39f, .57f, 0f, 1.10f, .99f, .86f),
        BLACK_HOLE("black_hole", .64f, .29f, .14f, .78f, .22f, 0f, .61f, .72f, .81f),
        WHITE_HOLE("white_hole", .41f, .65f, .91f, .15f, .70f, 0f, 1.23f, .88f, 1.10f),
        MAIN_SEQUENCE("main_sequence", .68f, .65f, .56f, .28f, .31f, 0f, 1.31f, .93f, 1.02f, 3),
        RED_SUPERGIANT("red_supergiant", .79f, .32f, .16f, .54f, .43f, 0f, 1.47f, .88f, .91f, 5),
        BLUE_SUPERGIANT("blue_supergiant", .22f, .48f, .88f, .63f, .62f, 0f, 1.92f, .89f, 1.15f, 6);

        val framing = when (key) {
            "ringed" -> .85f
            "main_sequence" -> .90f
            "red_supergiant" -> 1.10f
            "blue_supergiant" -> .99f
            else -> 1f
        }
        val screenX = when (key) {
            "ringed" -> .230f
            "red_supergiant" -> .234f
            "blue_supergiant" -> .257f
            else -> .270f
        }
        val screenY = when (key) {
            "red_supergiant" -> .500f
            "blue_supergiant" -> .425f
            "main_sequence" -> .452f
            else -> .476f
        }
    }

    enum class ViewMode(val key: String) {
        NATURAL("natural"), SCIENCE("science"), IMMERSIVE("immersive");

        fun label() = text("mode.$key")
    }

    private enum class Quality(
        val starPixels: Int, val nebulaPixels: Int, val nebulaRate: Int,
        val bodyPixels: Int, val bodyRate: Int, val glassPixels: Int, val cabinPixels: Int,
        val projectorPixels: Int, val projectorRate: Int
    ) {
        LOW(240_000, 120_000, 3, 480_000, 30, 300_000, 620_000, 420_000, 30),
        MEDIUM(480_000, 230_000, 6, 920_000, 45, 560_000, 1_290_000, 860_000, 45),
        HIGH(790_000, 400_000, 12, 1_680_000, 60, 990_000, 2_100_000, 1_680_000, 60),
        MAX(1_300_000, 640_000, 18, 3_686_400, 90, 1_660_000, 4_150_000, 3_686_400, 90)
    }

    private val layers = PublicObservatoryPass()
    private val eggs = EasterEggEventDispatcher()
    private val parallaxX = Spring(Spring.HOVER)
    private val parallaxY = Spring(Spring.HOVER)
    private val chrome = Spring(Spring.HOVER)
    private val power = Spring(Spring.HOVER)
    private val inspection = TooltipSession()
    private val plaqueLight = Spring(Spring.HOVER)
    private val lensFocus = Spring(Spring.HOVER)
    private val magnification = Spring(Spring.HOVER)
    private val science = Spring(Spring.PANEL)
    private val immersion = Spring(Spring.PANEL)
    private val scan = Spring(Spring.HOVER)
    private val projection = Spring(Spring.PANEL)
    private val environment = FloatArray(3)
    private val optics = FloatArray(4)
    private val captionLayouts = HashMap<Int, MutableMap<Component, List<FormattedCharSequence>>>()
    private var captionWidth = -1
    private var captionLanguage: Language? = null
    private var captionGeneration: Any? = null
    private var positionText: Component? = null
    private var positionX = -1
    private var positionY = -1
    private var spectrumTemperature = 0
    private var modelRadiusKm = 0L
    private var spectrumText: Component? = null
    private var thermalPeakText: Component? = null
    private var modelRadiusText: Component? = null
    private val bodyLabels = Material.entries.map { text("body.${it.key}") }
    private val detailLabels = Material.entries.map { text("body.${it.key}.detail") }
    private val projectorHint = text("projector.hint")
    private val facilitySlogan = text("slogan.deep_space.0")
    private val facilitySignature = text("slogan.signature")
    private val scienceModel = text("science.model")
    private val moonLabel = text("inspection.moon")

    private var opened = 0L
    private var lastInput = 0L
    private var lastFrame = 0L
    private var seconds = 0f
    private var nebulaTime = 0f
    private var projectorTime = 0f
    private var w = 0
    private var h = 0
    private var mouseX = Int.MIN_VALUE
    private var mouseY = Int.MIN_VALUE
    private var cameraX = 0f
    private var cameraY = 0f
    private var centerX = 0f
    private var centerY = 0f
    private var radius = 0f
    private var drawnCenterX = 0f
    private var drawnCenterY = 0f
    private var drawnRadius = 0f
    private val moon = FloatArray(4)
    private val drawnMoon = FloatArray(4)
    private var drawnRingWeight = 0f
    private var drawnMoonWeight = 0f
    private var drawnMaterial = Material.TERRESTRIAL
    private var aspect = 1f
    private var reduced = false
    private var selected = Material.TERRESTRIAL
    private val materials = FloatArray(Material.entries.size)
    private val transitionStart = FloatArray(materials.size)
    private var changed = 0L
    private var duration = 0L
    private var transition = 1f
    private var keyFocus = false
    private var pointerInput = true
    private var pressed: Hit? = null
    private var hovered: Hit? = null
    private var rested = false
    private var hint: Component? = null
    private var hintAt = 0L
    private var bodyDirty = false
    private var lastPower = -1f
    private var lastProjectorPower = -1f
    private var lastEmblem = -1f
    private var lastScan = -1f
    private var lastGlassFocus = -2f
    private var lensFocused = false
    private var zoom = 0f
    private var viewMode = ViewMode.NATURAL
    private var projectorEnabled = true
    private var exposure = 1f
    private var automaticQuality = Quality.MEDIUM
    private var frameAverage = 0f
    private var qualitySince = 0L
    private var qualityDirection = 0
    private var yaw = 0f
    private var pitch = 0f
    private var yawVelocity = 0f
    private var pitchVelocity = 0f
    private var dragX = 0.0
    private var dragY = 0.0
    private var rotated = false
    private var dragAt = 0L
    private var attitudeDirty = false
    private var restoring = false

    private enum class Hit { EMBLEM, PROJECTOR, PLANET, MOON }

    fun open() {
        opened = D.now()
        lastInput = opened
        lastFrame = 0L
        seconds = 0f
        nebulaTime = 0f
        projectorTime = 0f
        mouseX = Int.MIN_VALUE
        mouseY = Int.MIN_VALUE
        selected = Material.TERRESTRIAL
        materials.fill(0f)
        materials[selected.ordinal] = 1f
        materials.copyInto(transitionStart)
        changed = 0L
        duration = 0L
        transition = 1f
        keyFocus = false
        pointerInput = true
        hovered = null
        pressed = null
        rotated = false
        viewMode = ViewMode.NATURAL
        projectorEnabled = CultureDisplayConfig.get().observatoryProjector()
        projection.snap(if (projectorEnabled) 1f else 0f)
        exposure = 1f
        rested = false
        hint = null
        bodyDirty = false
        resetRotation(immediate = true)
        lensFocus.snap(0f)
        magnification.snap(0f)
        science.snap(0f)
        immersion.snap(0f)
        scan.snap(0f)
        automaticQuality = Quality.MEDIUM
        frameAverage = 0f
        qualitySince = opened
        qualityDirection = 0
        chrome.snap(1f)
        power.snap(0f)
        parallaxX.snap(0f)
        parallaxY.snap(0f)
        inspection.clear()
        plaqueLight.snap(0f)
        eggs.reset()
    }

    fun wake(keyboard: Boolean = false) {
        lastInput = D.now()
        pointerInput = !keyboard
    }

    fun focusProjector(focused: Boolean) { keyFocus = focused }
    fun projectorFocused() = keyFocus
    fun projectionEnabled() = projectorEnabled
    fun projectionLabel() = text(if (projectorEnabled) "projector.hide" else "projector.show")
    fun toggleProjection() {
        projectorEnabled = !projectorEnabled
        if (!projectorEnabled) {
            keyFocus = false
            pressed = null
            yawVelocity = 0f
            pitchVelocity = 0f
        }
        wake(keyboard = !pointerInput)
        PersonnelClient.sound(PersonnelClient.Cue.OBSERVATORY_PROJECTOR)
    }

    fun controlsVisible() = chrome.value() * (1f - immersion.value()) > .16f
    fun cycleMode(): ViewMode {
        viewMode = ViewMode.entries[(viewMode.ordinal + 1) % ViewMode.entries.size]
        if (viewMode == ViewMode.SCIENCE) PersonnelClient.sound(PersonnelClient.Cue.OBSERVATORY_SCIENCE)
        if (viewMode == ViewMode.IMMERSIVE) {
            pressed = null
            yawVelocity = 0f
            pitchVelocity = 0f
        }
        wake(keyboard = !pointerInput)
        return viewMode
    }

    fun modeLabel(): Component = Component.translatable(
        PREFIX + "mode.control", viewMode.label())

    fun resumeViewing(): Boolean {
        if (viewMode != ViewMode.IMMERSIVE) return false
        viewMode = ViewMode.NATURAL
        return true
    }
    fun ambienceGain() = mixScene { it.gain }
    fun ambiencePitch() = mixScene { it.pitch }

    fun render(g: GuiGraphics, font: Font, width: Int, height: Int, mx: Int, my: Int,
               reduceMotion: Boolean, exit: ArchiveButton, mode: ArchiveButton, history: ArchiveButton,
               projector: ArchiveButton, repose: ArchiveButton, keyboard: Boolean) {
        if (width < 1 || height < 1) return
        val now = D.now()
        val shaderGeneration = PublicObservatoryPass.generation()
        if (captionWidth != width || captionLanguage !== Language.getInstance() || captionGeneration !== shaderGeneration) {
            captionWidth = width
            captionLanguage = Language.getInstance()
            captionGeneration = shaderGeneration
            captionLayouts.clear()
        }
        if (mx != mouseX || my != mouseY) {
            if (mouseX != Int.MIN_VALUE) pointerInput = true
            lastInput = now
        }
        mouseX = mx
        mouseY = my
        w = width
        h = height
        aspect = w / h.toFloat()
        val culture = CultureDisplayConfig.get()
        val motion = culture.personnelBackgroundPercent() / 100f
        val staticMotion = reduceMotion || motion == 0f
        val motionChanged = reduced != staticMotion
        reduced = staticMotion
        if (motionChanged && reduced) {
            yawVelocity = 0f
            pitchVelocity = 0f
        }
        val delta = if (lastFrame == 0L) 0f else (now - lastFrame).coerceIn(0, 250) / 1000f
        val quality = quality(now, delta)
        lastFrame = now
        advanceAttitude(now, delta)
        if (!reduced) {
            seconds += delta * motion
            nebulaTime += delta * motion
            projectorTime += delta * motion
        }
        val inside = mx in 0 until w && my in 0 until h
        val shift = if (inside && culture.observatoryParallax() && !reduced) .025f * motion else 0f
        val x = advance(parallaxX, (mx / w.toFloat() - .5f) * shift, now)
        val y = advance(parallaxY, (my / h.toFloat() - .5f) * shift * .65f, now)
        val cameraMoved = x != cameraX || y != cameraY
        cameraX = x
        cameraY = y
        advanceTarget(now)
        val narrow = aspect < 1.12f
        centerX = minOf(mixScene { it.screenX } * aspect * if (narrow) .75f else 1f, .87f) + .58f * cameraX
        centerY = mixScene { it.screenY } + .58f * cameraY + if (narrow) .075f else 0f
        radius = minOf(.288f, aspect * .335f) * mixScene { it.framing }
        val phase = .82f + seconds * .070f
        val phaseSin = sin(phase)
        moon[0] = -MOON_ORBIT * cos(phase)
        moon[1] = -MOON_ORBIT * MOON_TILT * phaseSin
        moon[2] = -MOON_ORBIT * MOON_DEPTH * phaseSin
        moon[3] = minOf(.028f / radius, .14f)
        environment[0] = mixScene { it.red }
        environment[1] = mixScene { it.green }
        environment[2] = mixScene { it.blue }
        optics[0] = mixScene { it.azimuth }
        optics[1] = mixScene { it.cloud }
        optics[2] = mixScene { it.satellite }
        optics[3] = mixScene { it.light }
        val adaptation = (1.18f - .31f * (optics[3] - .76f)).coerceIn(.69f, 1.23f)
        exposure += (adaptation - exposure) * if (reduced) 1f else (1f - exp(-delta * 1.58f))
        val aperture = if (reduced) 1f else smooth((now - opened) / 430f)
        val idle = now - lastInput
        val idleView = idle >= 15_000
        val chromeAlpha = advance(chrome, if (idleView) 0f else 1f, now).coerceIn(0f, 1f)
        val oldScience = science.value()
        val oldImmersion = immersion.value()
        val scienceAlpha = advance(science, if (viewMode == ViewMode.SCIENCE) 1f else 0f, now).coerceIn(0f, 1f)
        val immersionAlpha = advance(immersion,
            if (viewMode == ViewMode.IMMERSIVE || viewMode == ViewMode.NATURAL && idle >= 90_000) 1f else 0f, now)
            .coerceIn(0f, 1f)
        val interfaceAlpha = 1f - immersionAlpha
        val modeChanged = oldScience != scienceAlpha || oldImmersion != immersionAlpha
        val energy = advance(power, if (idle >= 42_000) .12f else 1f, now).coerceIn(0f, 1f)
        val projectionAlpha = advance(projection, if (projectorEnabled) 1f else 0f, now).coerceIn(0f, 1f)
        val projectorPower = energy * interfaceAlpha * projectionAlpha
        if (idle >= 90_000 && !rested) {
            rested = true
            showHint("observatory_rest", now)
        }

        StarLifterProfile.begin("Observatory.Scene", true).use {
            if (!PublicObservatoryPass.available()) {
                g.fillGradient(0, 0, w, h, 0xff070e1a.toInt(), 0xff1a2737.toInt())
            } else {
                layers.begin(g, w, h, quality.ordinal, centerX, centerY, radius, moon, materials,
                    environment, optics, yaw, pitch, projectorFocus(), scienceAlpha, immersionAlpha,
                    optics[3], exposure, cameraX, cameraY, aperture, 1f)
                try {
                    paintScene(quality, now, motionChanged, modeChanged, cameraMoved,
                        energy, projectorPower, idleView, exit, mode, history, projector, repose,
                        culture.observatoryPixelPercent(), culture.observatoryRateLimit())
                } finally {
                    layers.end()
                }
                val emblem = plaqueLight.value()
                val size = minOf(h * .215f, w * .27f)
                val x = w / 2f + h * cameraX
                val y = h * (.129f + cameraY)
                if (!BrandClient.drawSignature(g, BrandRegistry.GROUP,
                        BrandRegistry.Asset.COLLECTION, x - size / 2, y - size / 2, size, size,
                        BrandClient.Tone.INDUSTRIAL, (.55f + emblem * .38f) * aperture)) {
                    BrandClient.drawMark(g, BrandRegistry.GROUP, x - size / 2, y - size / 2, size,
                        1f, (.55f + emblem * .38f) * aperture, BrandClient.Tone.INDUSTRIAL, false)
                }
            }
        }
        StarLifterProfile.begin("Observatory.EnvironmentText", false).use {
            if (culture.care()) renderSlogan(g, font, now, aperture * interfaceAlpha * (1f - scienceAlpha))
            renderHint(g, font, now, interfaceAlpha * (1f - scienceAlpha))
            renderInspection(g, font, now, chromeAlpha * interfaceAlpha, scienceAlpha)
            if (scienceAlpha > .035f) renderScience(g, font, scienceAlpha * interfaceAlpha)
            val controls = chromeAlpha * interfaceAlpha
            if (controls > .025f) {
                renderControl(g, font, exit, keyboard, controls, mx, my)
                renderControl(g, font, mode, keyboard, controls, mx, my)
                renderControl(g, font, history, keyboard, controls, mx, my)
                renderControl(g, font, projector, keyboard, controls, mx, my)
                renderControl(g, font, repose, keyboard, controls, mx, my)
            }
        }
    }

    private fun paintScene(q: Quality, now: Long, motionChanged: Boolean, modeChanged: Boolean, cameraMoved: Boolean,
                           energy: Float, projectorPower: Float, idleView: Boolean, exit: ArchiveButton, mode: ArchiveButton,
                           history: ArchiveButton, projector: ArchiveButton, repose: ArchiveButton,
                           pixelPercent: Int, rateLimit: Int) {
        fun pixels(budget: Int) = budget * pixelPercent / 100
        layers.capture(Layer.DEEP_SPACE, 4096, 0, now, false, 0f, 0f, 0f, 0f, 0f)
        val sceneChanged = changed != 0L || bodyDirty
        val sceneSettled = changed == 0L && bodyDirty
        layers.capture(Layer.STARS, pixels(q.starPixels), 0, now, false, 0f, 0f, 0f, 0f, 0f)
        layers.capture(Layer.NEBULA, pixels(q.nebulaPixels), if (sceneChanged) minOf(q.nebulaRate, rateLimit) else 0, now,
            motionChanged || sceneSettled, nebulaTime, 0f, 0f, 0f, 0f)
        if (layers.capture(Layer.BODIES, pixels(q.bodyPixels), if (reduced) 0 else minOf(q.bodyRate, rateLimit), now,
                 motionChanged || modeChanged || bodyDirty, seconds, 0f, 0f, 0f, 0f)) {
            drawnCenterX = centerX
            drawnCenterY = centerY
            drawnRadius = radius
            moon.copyInto(drawnMoon)
            drawnMoonWeight = optics[2]
            drawnRingWeight = materials[Material.RINGED.ordinal]
            drawnMaterial = Material.entries[materials.indices.maxBy { materials[it] }]
        }
        val glassFocus = projectorFocus()
        layers.capture(Layer.GLASS, pixels(q.glassPixels), if (!reduced && sceneChanged) 24 else 0, now,
            cameraMoved || sceneSettled || glassFocus != lastGlassFocus, 0f, cameraX, cameraY, glassFocus, 0f)
        val hit = hitAt(mouseX.toDouble(), mouseY.toDouble())
        hovered = if (idleView) null else hit.takeUnless {
            exit.isMouseOver(mouseX.toDouble(), mouseY.toDouble()) || mode.isMouseOver(mouseX.toDouble(), mouseY.toDouble()) ||
                history.isMouseOver(mouseX.toDouble(), mouseY.toDouble()) || projector.isMouseOver(mouseX.toDouble(), mouseY.toDouble()) ||
                repose.isMouseOver(mouseX.toDouble(), mouseY.toDouble())
        }
        val emblem = advance(plaqueLight, if (hovered == Hit.EMBLEM || pressed == Hit.EMBLEM) 1f else 0f, now)
        val powerChanged = energy != lastPower
        val projectorHot = keyboardProjector() || hovered == Hit.PROJECTOR || pressed == Hit.PROJECTOR
        val scanGain = advance(scan, if (projectorHot) 1f else 0f, now).coerceIn(0f, 1f)
        layers.capture(Layer.CABIN, pixels(q.cabinPixels), if (reduced || !sceneChanged) 0 else minOf(30, rateLimit), now,
            cameraMoved || powerChanged || sceneSettled || emblem != lastEmblem,
            seconds, cameraX, cameraY, energy, emblem)
        layers.capture(Layer.PROJECTOR, pixels(q.projectorPixels),
            if (reduced || projectorPower < .02f) 0 else minOf(q.projectorRate, rateLimit), now,
            cameraMoved || motionChanged || modeChanged || sceneSettled || attitudeDirty ||
                projectorPower != lastProjectorPower || scanGain != lastScan,
            projectorTime, cameraX * 1.16f, cameraY * 1.16f, projectorPower, scanGain)
        lastPower = energy
        lastProjectorPower = projectorPower
        lastEmblem = emblem
        lastScan = scanGain
        lastGlassFocus = glassFocus
        bodyDirty = false
        attitudeDirty = false
        layers.present()
    }

    fun pause() { lastFrame = 0L }

    private fun quality(now: Long, delta: Float): Quality {
        return when (ArchiveQuality.current()) {
            ArchiveQuality.LOW -> Quality.LOW
            ArchiveQuality.MEDIUM -> Quality.MEDIUM
            ArchiveQuality.HIGH -> Quality.HIGH
            ArchiveQuality.MAX -> Quality.MAX
            ArchiveQuality.AUTO -> {
                if (delta > 0f) frameAverage = if (frameAverage == 0f) delta else frameAverage + .035f * (delta - frameAverage)
                val direction = when {
                    frameAverage > .023f && automaticQuality != Quality.LOW -> -1
                    frameAverage in 0.001f..0.014f && automaticQuality == Quality.LOW -> 1
                    else -> 0
                }
                if (direction != qualityDirection) {
                    qualitySince = now
                    qualityDirection = direction
                }
                if (direction != 0 && now - qualitySince >= if (direction < 0) 2600L else 8000L) {
                    automaticQuality = Quality.entries[automaticQuality.ordinal + direction]
                    qualitySince = now
                }
                automaticQuality
            }
        }
    }

    private fun renderControl(g: GuiGraphics, font: Font, button: ArchiveButton, keyboard: Boolean,
                              alpha: Float, mx: Int, my: Int) {
        if (alpha >= .995f) {
            button.render(g, mx, my, 0f)
            return
        }
        val focused = keyboard && button.isFocused
        val hot = button.isMouseOver(mx.toDouble(), my.toDouble())
        D.box(g, button.x, button.y, button.width, button.height,
            D.alpha(0xc4101924.toInt(), alpha),
            D.alpha(if (focused) D.TEXT else if (hot) D.CYAN else D.LINE, alpha), button.cornerRadius)
        D.label(g, font, button.message, button.x + 8, button.y + 6, button.width - 16, D.alpha(D.TEXT, alpha))
    }

    private fun renderSlogan(g: GuiGraphics, font: Font, now: Long, visibility: Float) {
        val elapsed = (now - opened).coerceAtLeast(0)
        val phase = elapsed % 64_000
        val contrast = UiPreferences.configured().highContrast()
        val label = facilitySlogan
        val x = if (aspect > 1.12f) (w * .30f).roundToInt() else w / 2
        val width = if (aspect > 1.12f) (w * .40f).roundToInt() else w - 24
        if (visibility <= .035f) return
        val y = (h * .32f).roundToInt()
        caption(g, font, label, x, y, width, D.alpha(D.TEXT, visibility * if (contrast) .94f else .63f))
        val row = y + captionLines(font, label, width).size * (font.lineHeight + 2) + 3
        val signature = facilitySignature
        caption(g, font, signature, x, row, width, D.alpha(D.BODY, visibility * .49f))
        if (phase >= 49_000 && hint == null) {
            val rotation = 1 + ((elapsed / 64_000) % 4).toInt()
            val fade = if (reduced) 1f else minOf(smooth((phase - 49_000) / 1700f), smooth((64_000 - phase) / 2200f))
            caption(g, font, text("slogan.deep_space.$rotation"), x,
                row + captionLines(font, signature, width).size * (font.lineHeight + 2) + 5,
                width, D.alpha(D.BODY, visibility * fade * .58f))
        }
    }

    private fun renderInspection(g: GuiGraphics, font: Font, now: Long, alpha: Float, scienceAlpha: Float) {
        val keyboard = keyboardProjector()
        val info = (if (keyboard) Hit.PROJECTOR else hovered)?.takeUnless { it == Hit.EMBLEM }
        val static = reduced || !ShanhaiUiClientConfig.tooltipAnimation()
        if (alpha < .12f || !Minecraft.getInstance().isWindowActive) {
            inspection.clear()
            return
        }
        if (info == null || pressed != null || info != Hit.PROJECTOR && scienceAlpha < .12f) {
            inspection.hide(g, now, static)
            return
        }
        val material = when (info) {
            Hit.MOON -> Material.ROCK
            Hit.PROJECTOR -> selected
            else -> drawnMaterial
        }
        val anchor = if (keyboard) Rect(w / 2, (h * .508f).toInt(), 1, 1) else Rect(mouseX, mouseY, 1, 1)
        val name = if (info == Hit.MOON) moonLabel else bodyLabels[material.ordinal]
        val description = if (info == Hit.PROJECTOR) projectorHint else detailLabels[material.ordinal]
        val type = if (info == Hit.PROJECTOR) TooltipTypes.ACTION else TooltipTypes.TELEMETRY
        val theme = ShanhaiTooltips.material(type, TooltipSurface.NEUTRAL_ACCENT, w, h)
        val shown = inspection.show(g, font, info, info to material, {
            listOf(TooltipContent.Text(name, TooltipContent.Role.TITLE),
                TooltipContent.Text(description, TooltipContent.Role.DESCRIPTION))
        }, anchor, emptyList(), theme, now, 90, static)
        if (!shown) {
            val lines = font.split(name, (w - 20).coerceAtLeast(1)) +
                font.split(description, (w - 20).coerceAtLeast(1))
            ShanhaiTooltips.renderLines(g, font, lines, anchor.x(), anchor.y(), type)
        }
    }

    private fun keyboardProjector() = projectorEnabled && keyFocus && !pointerInput

    private fun renderHint(g: GuiGraphics, font: Font, now: Long, visibility: Float) {
        val label = hint ?: return
        val age = now - hintAt
        if (age >= 8_000) {
            hint = null
            return
        }
        val alpha = if (reduced) 1f else minOf(smooth(age / 850f), smooth((8_000 - age) / 1700f))
        val x = if (aspect > 1.12f) (w * .29f).roundToInt() else w / 2
        caption(g, font, label, x, (h * .44f).roundToInt(), (w * .49f).toInt(), D.alpha(D.BODY, alpha * visibility * .73f))
    }

    private fun renderScience(g: GuiGraphics, font: Font, alpha: Float) {
        if (w < 48 || h < 72) return
        val narrow = aspect < 1.12f
        val width = minOf(212, if (narrow) w - 26 else (w * .365f).roundToInt()).coerceAtLeast(32)
        val x = if (narrow) (w - width) / 2 else (w * .11f).roundToInt()
        val y = (h * if (narrow) .185f else .218f).roundToInt()
        val rows = minOf(5, (h / 2 - y - 12) / (font.lineHeight + 3)).coerceAtLeast(1)
        val panelHeight = rows * (font.lineHeight + 3) + 12
        D.box(g, x, y, width, panelHeight, D.alpha(0xbd0b1721.toInt(), alpha),
            D.alpha(0x775f879b, alpha), 4f)
        g.fill(x + 2, y + 7, x + 3, y + panelHeight - 7, D.alpha(D.CYAN, alpha * .73f))
        var row = y + 7
        val step = font.lineHeight + 3
        val labelWidth = width - 18
        val left = x + 9
        D.label(g, font, bodyLabels[drawnMaterial.ordinal], left, row, labelWidth, D.alpha(D.TEXT, alpha))
        row += step
        if (drawnMaterial != Material.NEBULA && drawnRadius > 0f && row + font.lineHeight < y + panelHeight - 4) {
            val u = ((.5f + drawnCenterX / aspect) * 1_000f).roundToInt()
            val v = (drawnCenterY * 1_000f).roundToInt()
            if (positionText == null || u != positionX || v != positionY) {
                positionX = u
                positionY = v
                positionText = Component.translatable(PREFIX + "science.position", u / 1000.0, v / 1000.0)
            }
            D.label(g, font, requireNotNull(positionText), left, row, labelWidth, D.alpha(D.BODY, alpha))
            row += step
        }
        val star = drawnMaterial.spectrum
        if (star > 0) {
            val kelvin = PublicObservatoryPass.stellarTemperature(star)
            if (spectrumTemperature != kelvin) {
                spectrumTemperature = kelvin
                spectrumText = Component.translatable(PREFIX + "science.spectrum", kelvin)
                thermalPeakText = Component.translatable(PREFIX + "science.peak", (2_897_772f / kelvin).roundToInt())
            }
            if (row + font.lineHeight < y + panelHeight - 4) {
                D.label(g, font, requireNotNull(spectrumText),
                    left, row, labelWidth, D.alpha(D.BODY, alpha))
                row += step
            }
            if (row + font.lineHeight < y + panelHeight - 4) {
                D.label(g, font, requireNotNull(thermalPeakText),
                    left, row, labelWidth, D.alpha(D.BODY, alpha))
                row += step
            }
            if (row + font.lineHeight < y + panelHeight - 4) {
                val radiusKm = PublicObservatoryPass.stellarPhysicalRadiusKm(star)
                if (modelRadiusText == null || modelRadiusKm != radiusKm) {
                    modelRadiusKm = radiusKm
                    modelRadiusText = Component.translatable(PREFIX + "science.radius", radiusKm)
                }
                D.label(g, font, requireNotNull(modelRadiusText), left, row, labelWidth, D.alpha(D.BODY, alpha))
                row += step
            }
        }
        if (row + font.lineHeight < y + panelHeight - 4)
            D.label(g, font, scienceModel, left, row, labelWidth, D.alpha(D.MUTED, alpha))
    }

    private fun caption(g: GuiGraphics, font: Font, label: Component, cx: Int, y: Int, width: Int, color: Int) {
        if (width < 1 || color ushr 24 < 5) return
        captionLines(font, label, width).forEachIndexed { row, line ->
            g.drawString(font, line, cx - font.width(line) / 2, y + row * (font.lineHeight + 2), color, true)
        }
    }

    private fun captionLines(font: Font, label: Component, width: Int): List<FormattedCharSequence> {
        val layouts = captionLayouts.getOrPut(width) { HashMap() }
        if (layouts.size >= 40) layouts.clear()
        return layouts.getOrPut(label) { font.split(label, width) }
    }

    fun press(x: Double, y: Double, button: Int): Boolean {
        if (button == 1 && hitAt(x, y) == Hit.PROJECTOR) {
            toggleLensFocus()
            return true
        }
        if (button != 0) return false
        pressed = hitAt(x,y)
        if (pressed == Hit.PROJECTOR) {
            dragX = x
            dragY = y
            rotated = false
            dragAt = D.now()
            yawVelocity = 0f
            pitchVelocity = 0f
        }
        return pressed != null
    }

    fun drag(x: Double, y: Double, button: Int): Boolean {
        if (pressed != Hit.PROJECTOR || button != 0) return false
        wake()
        if (!rotated && hypot(x - dragX, y - dragY) < 3.0) return true
        rotated = true
        restoring = false
        val dx = ((x - dragX) * 7.5 / h).toFloat()
        val dy = ((y - dragY) * 7.5 / h).toFloat()
        val now = D.now()
        val elapsed = (now - dragAt).coerceIn(8, 45) / 1000f
        dragAt = now
        dragX = x
        dragY = y
        yaw = wrap(yaw + dx)
        pitch = (pitch + dy).coerceIn(-1.25f, 1.25f)
        yawVelocity = (dx / elapsed).coerceIn(-7f, 7f)
        pitchVelocity = (dy / elapsed).coerceIn(-7f, 7f)
        attitudeDirty = true
        return true
    }

    fun release(x: Double, y: Double, button: Int): Boolean {
        val target = pressed ?: return false
        if (button != 0) return false
        pressed = null
        if (target == Hit.PROJECTOR && rotated) {
            if (reduced || D.now() - dragAt > 100L) {
                yawVelocity = 0f
                pitchVelocity = 0f
            }
            rotated = false
            return true
        }
        if (target != hitAt(x,y)) return true
        when (target) {
            Hit.EMBLEM -> showHint("observatory_emblem", D.now())
            Hit.PROJECTOR -> cycle(1)
            Hit.PLANET, Hit.MOON -> Unit
        }
        return true
    }

    fun toggleLensFocus() {
        if (!projectorEnabled) return
        lensFocused = !lensFocused
        attitudeDirty = true
        PersonnelClient.sound(PersonnelClient.Cue.OBSERVATORY_PROJECTOR)
    }

    fun scroll(x: Double, y: Double, delta: Double): Boolean {
        if (viewMode == ViewMode.IMMERSIVE || hitAt(x, y) != Hit.PROJECTOR) return false
        zoom = (zoom + delta.toFloat() * .14f).coerceIn(-.35f, .95f)
        attitudeDirty = true
        return true
    }

    private fun projectorFocus() = (lensFocus.value() + magnification.value()).coerceIn(-.35f, 1.07f)

    fun resetRotation(immediate: Boolean = reduced) {
        yawVelocity = 0f
        pitchVelocity = 0f
        lensFocused = false
        zoom = 0f
        restoring = !immediate
        if (immediate) {
            yaw = 0f
            pitch = 0f
            lensFocus.snap(0f)
            magnification.snap(0f)
        }
        attitudeDirty = true
    }

    private fun advanceAttitude(now: Long, delta: Float) {
        val oldFocus = projectorFocus()
        val oldYaw = yaw
        val oldPitch = pitch
        advance(lensFocus, if (lensFocused) 1f else 0f, now)
        advance(magnification, zoom, now)
        val decay = exp(-delta * 7.5f)
        if (restoring) {
            yaw = if (reduced || abs(yaw) < .002f) 0f else yaw * decay
            pitch = if (reduced || abs(pitch) < .002f) 0f else pitch * decay
            restoring = yaw != 0f || pitch != 0f
        } else if (pressed != Hit.PROJECTOR && !reduced) {
            val travel = (1f - decay) / 7.5f
            yaw = wrap(yaw + yawVelocity * travel)
            pitch = (pitch + pitchVelocity * travel).coerceIn(-1.25f, 1.25f)
            yawVelocity = if (abs(yawVelocity) < .01f) 0f else yawVelocity * decay
            pitchVelocity = if (abs(pitchVelocity) < .01f) 0f else pitchVelocity * decay
        }
        attitudeDirty = attitudeDirty || oldFocus != projectorFocus() || oldYaw != yaw || oldPitch != pitch
    }

    private fun wrap(angle: Float): Float = when {
        angle > PI -> angle - TAU
        angle < -PI -> angle + TAU
        else -> angle
    }

    private inline fun mixScene(property: (Material) -> Float): Float {
        var value = 0f
        for (i in materials.indices) value += materials[i] * property(Material.entries[i])
        return value
    }

    fun cycle(direction: Int) {
        val now = D.now()
        val items = Material.entries
        advanceTarget(now)
        selected = items[Math.floorMod(selected.ordinal + direction, items.size)]
        materials.copyInto(transitionStart)
        changed = now
        duration = (680f * (1f - materials[selected.ordinal])).roundToInt().toLong()
        bodyDirty = true
        advanceTarget(now)
        showHint("observatory_projector", now)
        PersonnelClient.sound(PersonnelClient.Cue.OBSERVATORY_PROJECTOR)
    }

    private fun advanceTarget(now: Long) {
        if (changed == 0L) return
        transition = if (reduced || duration == 0L) 1f else smooth((now - changed) / duration.toFloat())
        for (i in materials.indices) {
            materials[i] = transitionStart[i] * (1f - transition) + if (i == selected.ordinal) transition else 0f
        }
        if (transition == 1f) {
            changed = 0L
            bodyDirty = true
        }
    }

    private fun showHint(target: String, now: Long) {
        val message = EasterEggClient.dispatch(Event.PERSONNEL_TAP, target, now = now, dispatcher = eggs)?.hint ?: return
        hint = message
        hintAt = now
    }

    private fun hitAt(x: Double, y: Double): Hit? {
        if (!PublicObservatoryPass.available() || h == 0 || x < 0 || y < 0 || x >= w || y >= h) return null
        val px = ((x - w / 2.0) / h).toFloat()
        val py = (y / h).toFloat()
        val xx = px - cameraX
        val yy = py - cameraY
        if (ellipse(xx, yy - .129f, .097f, .103f)) return Hit.EMBLEM
        val scale = minOf(1f, aspect * 1.15f)
        val instrumentX = (px - cameraX * 1.16f) / scale
        val instrumentY = py - cameraY * 1.16f
        val baseSide = maxOf(abs(instrumentX) - .126f, 0f)
        val baseHeight = maxOf(abs(instrumentY - .885f) - .011f, 0f)
        val modelRadius = .055f + .026f * projectorFocus()
        if (projectorEnabled && (ellipse(instrumentX, instrumentY - .904f, .145f, .026f) ||
            ellipse(instrumentX, instrumentY - .872f, .138f, .024f) ||
            baseSide * baseSide + baseHeight * baseHeight <= .012f * .012f ||
            power.value() > .27f && ellipse(instrumentX, instrumentY - .719f, modelRadius, modelRadius))) return Hit.PROJECTOR
        val side = abs(xx / (aspect * .5f))
        val arch = .105f + .125f * side * side + .16f * side.pow(4)
        val edge = .968f - .092f * exp(-((yy - .28f) * 3.2f).pow(2)) - .08f * smooth((yy - .54f) / .35f)
        if (yy < arch || yy > .879f - .146f * side * side || side > edge || drawnRadius <= 0f) return null
        val dx = px - drawnCenterX
        val dy = py - drawnCenterY
        val qx = dx / drawnRadius
        val qy = dy / drawnRadius
        // View-space orbit and ring depth match the celestial shader.
        val u = qx * ORBIT_COS + qy * ORBIT_SIN
        val v = -qx * ORBIT_SIN + qy * ORBIT_COS
        val moonRadius = drawnMoon[3]
        val mx = (u - drawnMoon[0]) / moonRadius
        val my = (v - drawnMoon[1]) / moonRadius
        val moonDisc = if (drawnMoonWeight > .12f) mx * mx + my * my else Float.POSITIVE_INFINITY
        val planetDisc = qx * qx + qy * qy
        val silhouette = when (drawnMaterial) {
            Material.COMPACT_STAR -> planetDisc < .40f
            Material.MAGNETIC_STAR -> planetDisc < .30f || abs(u) < 1.53f && abs(v) < .72f
            Material.MAIN_SEQUENCE -> planetDisc < .41f
            Material.RED_SUPERGIANT -> planetDisc < .67f
            Material.BLUE_SUPERGIANT -> planetDisc < .57f
            Material.NEBULA -> false
            Material.MEGASTRUCTURE -> hypot(u, v / .52f) in .48f..1.56f
            Material.BLACK_HOLE, Material.WHITE_HOLE -> planetDisc < .35f || hypot(u, v / .24f) in .47f..1.75f
            else -> planetDisc <= 1f
        }
        var depth = if (silhouette) sqrt(maxOf(0f, 1f - planetDisc)) else Float.NEGATIVE_INFINITY
        if (drawnRingWeight > .1f) {
            val ring = hypot(u, v / .39f)
            val gap = smooth((abs(ring - 1.81f) - .014f) / .031f)
            // Pick the ring's filled band. Fine dust gradients are a visual detail.
            if (ring in 1.19f..2.17f && drawnRingWeight * gap > .20f) {
                depth = maxOf(depth, v * RING_DEPTH)
            }
        }
        if (moonDisc <= 1f && drawnMoon[2] + moonRadius * sqrt(1f - moonDisc) >= depth)
            return Hit.MOON
        return if (depth.isFinite()) Hit.PLANET else null
    }

    private fun ellipse(x: Float, y: Float, rx: Float, ry: Float) = (x / rx).pow(2) + (y / ry).pow(2) <= 1f

    private fun advance(spring: Spring, target: Float, now: Long): Float {
        if (reduced) spring.snap(target)
        else {
            if (spring.target() != target) spring.setTarget(target, now)
            spring.update(now)
        }
        return spring.value()
    }

    override fun close() {
        inspection.clear()
        layers.close()
        drawnRadius = 0f
        pressed = null
        captionLayouts.clear()
    }

    companion object {
        private const val PI = 3.1415927f
        private const val PREFIX = "gt_shanhai.personnel.observatory."
        private const val TAU = 2f * PI
        private val ORBIT_COS = cos(.34f)
        private val ORBIT_SIN = sin(.34f)
        private val RING_DEPTH = sqrt(1f / (.39f * .39f) - 1f)
        private const val MOON_ORBIT = 2.37f
        private const val MOON_TILT = .30f
        private val MOON_DEPTH = sqrt(1f - MOON_TILT * MOON_TILT)

        fun text(key: String): Component = PersonnelObservatory.text(key)

        private fun smooth(value: Float): Float {
            val p = value.coerceIn(0f, 1f)
            return p * p * (3f - 2f * p)
        }
    }
}
