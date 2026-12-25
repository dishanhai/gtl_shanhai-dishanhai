package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterTerminalPreview
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarBackgroundRenderer
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterMotion
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterVisual
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StellarSceneOption
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.WorkbenchEffect
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.util.Mth
import net.minecraft.world.phys.Vec3
import org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT
import org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_MIDDLE
import kotlin.math.exp

/** Page composition follows the live model. The same camera space is used for optical sampling and picking. */
internal class StellarWorkbenchScene(private val terminal: StarLifterTerminalView) : AutoCloseable {
    enum class Framing(val yaw: Float, val pitch: Float, val zoom: Float, val exposure: Float,
                       val stellar: Float = 0f, val perspective: Float = 0f) {
        OVERVIEW(0f, 0f, 1f, 1f), STAR(0f, 0f, 2.35f, 1f, 1f),
        EXTRACTION(.20f, .22f, 1f, .90f), LINK(.71f, .28f, 1.28f, .58f, perspective = .25f),
        DIAGNOSTIC(0f, 0f, 1f, .73f), POWER(-.28f, .38f, 1.18f, .48f),
        RENDER(0f, 0f, 1.30f, .82f), NETWORK(.60f, .36f, 1.14f, .42f),
    }

    val glass = StellarSceneGlass()
    private val sky = StellarBackgroundRenderer()
    private val camera = StarLifterCamera()
    private val pose = FloatArray(9)
    private val goal = FloatArray(pose.size)
    private var lastFrame = 0L
    private var framing: Framing? = null
    private var frozen: StarLifterTerminalPreview.View? = null
    private var previousStage: StarLifterLifecycle.Stage? = null
    private var previousSpectrum = -1
    private var showingModel = false
    private var previousWindow: WorkbenchArea? = null

    fun overviewScale(area: WorkbenchArea, width: Int, height: Int) =
        (minOf(area.width.toFloat(), area.height * 1.34f) / minOf(width, height)).coerceIn(.05f, 1f)

    fun draw(g: GuiGraphics, width: Int, height: Int, bounds: WorkbenchArea, workspace: WorkbenchArea, mx: Int, my: Int,
             partial: Float, tick: Double, now: Long, page: Framing, observer: StarLifterCamera?,
             still: Boolean, reduced: Boolean, ring: Int, isolated: Boolean, separation: Float,
             transparency: Float, standard: Boolean, fault: Vec3?, visual: StarLifterVisualState, heading: Float,
             professional: Boolean, interactivePointer: Boolean, idleMillis: Long, panelsInteractive: Boolean, showStellarShell: Boolean) {
        if (width <= 0 || height <= 0) return
        val fit = observer ?: camera
        fit.advance(now, reduced)
        val manual = observer != null
        val diagnostic = page == Framing.DIAGNOSTIC
        // Forge sends off-screen mouse coordinates to the terminal while the archive covers it.
        val pointerInScene = bounds.contains(mx.toDouble(), my.toDouble())
        val strength = if (still || fault != null || !pointerInScene) 0f
            else StellarSceneOption.ANIMATION.current() / 100f * if (professional) .38f else 1f
        val parallaxX = if (pointerInScene) (mx.toFloat() / width - .5f) * .042f * strength else 0f
        val parallaxY = if (pointerInScene) (my.toFloat() / height - .5f) * .034f * strength else 0f
        val showModel = (page != Framing.EXTRACTION || manual) &&
            terminal.workbenchSync().ready() && StarLifterVisual.PREVIEW.enabled()
        val previewChanged = showingModel != showModel
        if (previewChanged && !showModel) StarLifterTerminalPreview.closeFullscreen()
        showingModel = showModel
        val ringFraming = (StellarSceneOption.RING_FRAMING.current() - 50) / 50f
        val framingScale = when (page) {
            // At the default pose the projected rings are wider than they are tall.
            Framing.OVERVIEW, Framing.EXTRACTION -> overviewScale(workspace, width, height)
            Framing.DIAGNOSTIC -> (minOf(workspace.width, workspace.height).toFloat() / minOf(width, height)).coerceIn(.05f, 1f)
            Framing.RENDER -> minOf(workspace.width.toFloat() / width * 1.55f, workspace.height.toFloat() / height * 1.40f).coerceIn(.22f, 1f)
            Framing.STAR -> if (!showStellarShell) 1f else overviewScale(workspace, width, height)
            else -> minOf(bounds.width.toFloat() / width, bounds.height.toFloat() / height)
        }
        goal[0] = (if (manual) fit.yaw() else page.yaw) + parallaxX
        goal[1] = (if (manual) fit.pitch() else page.pitch) + parallaxY + if (diagnostic) 0f else ringFraming * .28f
        val contextualRings = page == Framing.STAR && showStellarShell
        // Frame the photographic surface against the working area, not the entire framebuffer.
        // Width is height-limited at narrow GUI scales; manual zoom and the player's display scale still apply.
        val zoom = if (contextualRings) 1.65f else if (page == Framing.STAR)
            StarLifterTerminalPreview.studyZoom(width.toFloat() / height, workspace.width, workspace.height, height)
        else page.zoom
        goal[2] = fit.zoom() * zoom * framingScale * StellarSceneOption.ZOOM.current() / 100f
        goal[3] = (workspace.x + workspace.width * .5f) / width - .5f + fit.panX() * workspace.width / width
        goal[4] = (workspace.y + workspace.height * (if (diagnostic) .5f else .51f)) / height - .5f + fit.panY() * workspace.height / height
        goal[5] = page.exposure * StellarSceneOption.BRIGHTNESS.current() / 100f * if (professional) .67f else 1f
        goal[6] = if (contextualRings) .80f else page.stellar
        goal[7] = if (diagnostic) 0f else (page.perspective + ringFraming * .22f).coerceAtLeast(0f)
        goal[8] = if (diagnostic) .65f else .15f
        val dragging = fit.owns(GLFW_MOUSE_BUTTON_LEFT) || fit.owns(GLFW_MOUSE_BUTTON_MIDDLE)
        val resized = previousWindow != bounds
        previousWindow = bounds
        val blend = if (resized || previewChanged || reduced || dragging) 1f
            else (1 - exp(-.012 * (now - lastFrame).coerceIn(0, 100))).toFloat()
        for (i in pose.indices) pose[i] = Mth.lerp(blend, pose[i], goal[i])
        lastFrame = now

        val window = Minecraft.getInstance().window
        val rank = sky.qualityRank(now, window.width * window.height.toLong())
        val budget = when (rank) { 0, 1 -> 480_000; 2 -> 920_000; 3 -> 1_440_000; else -> 2_300_000 }
        val quality = when (rank) { 0, 1 -> StarLifterMotion.MINIMAL; 2, 3 -> StarLifterMotion.STANDARD; else -> StarLifterMotion.FULL }
        val aspect = width.toFloat() / height
        val view = if (showModel) terminal.workbenchObservation(partial, fit, ring, false, isolated, aspect) else null
        if (!still || !showModel) frozen = null
        else if (frozen == null) frozen = view
        val stage = visual.stage(tick)
        val refresh = resized || previewChanged || framing != page || previousStage != stage || previousSpectrum != visual.spectrum()
        framing = page
        previousStage = stage
        previousSpectrum = visual.spectrum()
        val prefs = UiPreferences.configured()
        val highContrast = WorkbenchEffect.HIGH_CONTRAST.enabled() || prefs.highContrast()
        val glassDetail = rank >= 2 && !highContrast
        // No shared blur targets in low quality, high contrast, or when backdrop blur is disabled.
        val blur = if (glassDetail && prefs.backgroundBlur()) StellarSceneOption.BLUR.current() else 0
        glass.appearance(mx.toFloat() / width, my.toFloat() / height,
            glassDetail && panelsInteractive && mx in 0 until width && my in 0 until height && idleMillis < 5_000 &&
                !reduced && WorkbenchEffect.POINTER_REFLECTION.enabled(), highContrast, now)
        val cap = StellarSceneOption.FRAME_CAP.current()
        val idleCap = if (idleMillis >= 180_000 && (cap == 0 || cap > 30)) 30 else cap
        val sceneBudget = StarLifterTerminalPreview.sceneBudget(view != null, budget)
        glass.drawScene(g, width, height, sceneBudget, budget, blur, StellarSceneOption.DENSITY.current(),
            !highContrast && rank >= 3 && WorkbenchEffect.GLASS_REFRACTION.enabled(), visual.spectrum(), visual.engineeringTier(), now, idleCap, refresh, true) {
            g.fill(0, 0, width, height, StellarTerminalPresentation.SPACE)
            sky.draw(g, 0, 0, width, height, mx, my, StellarBackgroundRenderer.Page.OBSERVATION, visual, tick, heading,
                pose[5].coerceAtMost(1f), .88f, still, pose[8], StellarBackgroundRenderer.STARS or StellarBackgroundRenderer.NEBULA, rank, null, now)
            if (view != null) {
                val composed = view.workbench(pose[0], pose[1], pose[2], pose[3], pose[4], pose[6], pose[5], pose[7],
                    frozen ?: view, quality)
                    .structurePresentation(standard, separation, maxOf(transparency, ((pose[6] - .80f) * 5f).coerceIn(0f, 1f)))
                val inside = workspace.contains(mx.toDouble(), my.toDouble())
                StarLifterTerminalPreview.drawWorkbench(g, width, height, composed, fault,
                    if (inside && manual && interactivePointer) mx.toFloat() / width else -1f, my.toFloat() / height,
                    budget, StellarSceneOption.STELLAR_SIZE.current() / 100f, StellarSceneOption.BLOOM.current() != 0,
                    terminal.workbenchSync().group("status").getBoolean("formed"))
            }
        }
        if (view != null) {
            StarLifterTerminalPreview.drawWorkbenchDiagnostics(g, workspace.x, workspace.y, workspace.width, workspace.height)
        }
    }

    override fun close() {
        glass.close()
        sky.close()
        camera.close()
        StarLifterTerminalPreview.closeFullscreen()
    }
}
