package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.client.renderer.RenderTargetBindings
import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalStructure
import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalViewport
import com.dishanhai.gt_shanhai.client.renderer.chaos.TerminalArchiveBlit
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig
import net.minecraft.client.gui.GuiGraphics

/** Workbench scene adapter; all optical rendering and archive picking remain in the production renderers. */
internal class ChaosWorkbenchScene(private val rift: Boolean = false, private val sealedHall: Boolean = false) : AutoCloseable {
    val glass = StellarSceneGlass()
    var structure: OrbitalTerminalStructure? = null
        private set
    var universe: OrbitalTerminalViewport? = null
        private set
    // Updated only when the shared glass scene is actually recomposed. A GPU upload can
    // succeed in a frame whose archive coverage is still zero; don't hit-test that frame.
    var presentedArchive: ChaosArchiveChoreography.Frame? = null
        private set
    var archiveExposure = 0f
        private set
    private var archive: OrbitalTerminalViewport? = null
    private var seed: Long? = null
    private var observationArea: WorkbenchArea? = null
    private var sky = ChaosSkyPresentation.WAITING
    private val route = ChaosSceneRoute()
    var dirty = true

    fun structureView(): OrbitalTerminalStructure = structure ?: OrbitalTerminalStructure(rift,sealedHall).also { structure = it }

    fun currentObservation(live: TerminalTelemetry, now: Long): OrbitalTerminalViewport? =
        universe?.takeIf { observationArea != null && live.valid(now) && live.number("seed") == seed && it.isCurrentObservation() }

    fun hideObservation() { observationArea = null }

    fun draw(g: GuiGraphics, width: Int, height: Int, frame: WorkbenchArea, model: Boolean, observation: Boolean,
             live: TerminalTelemetry, now: Long, age: Long, seconds: Float, clientTick: Long, playerBound: Boolean,
             low: Boolean, still: Boolean, highContrast: Boolean, mx: Int, my: Int,
             archiveStage: ChaosArchiveChoreography.Frame? = null, archiveInk: Float = 1f) {
        if (width <= 0 || height <= 0) return
        val enabled = OrbitalClientConfig.quality() != OrbitalClientConfig.Quality.OFF
        val fresh = live.valid(now)
        val view = live.sky(playerBound)
        if (sky !== view) { sky = view; dirty = true }
        val skyTick = live.skyTick(clientTick)
        val requested = live.number("seed").takeIf { enabled && fresh }
        if (!enabled && (universe != null || archive != null) || requested != null && requested != seed) {
            hideObservation()
            universe?.close()
            archive?.close()
            archive = null
            universe = requested?.let(::OrbitalTerminalViewport)
            seed = requested
            dirty = true
        }
        val observing = enabled && observation && requested != null
        if (route.changed(enabled && model, observing, frame)) dirty = true
        if (!observing || observationArea != frame) hideObservation()
        glass.appearance(mx / width.toFloat(), my / height.toFloat(), !still && !highContrast && mx in 0 until width && my in 0 until height,
            highContrast, now)
        // Only the already captured viewport and sky are sampled; no secondary blur target.
        glass.drawScene(g, width, height, if (low) 460_000 else 1_100_000, 0, 100, !low && !highContrast,
            0, 1, now, if (low) 12 else 30, dirty, true) {
            presentedArchive = null
            archiveExposure = 0f
            ChaosCatalogSky.draw(g, width, height, age, low, still, fresh, view, skyTick)
            val power = if (requested == null) 0f else if (live.data.getBoolean("energized")) 1f else .45f
            val matter = if (fresh && live.data.getBoolean("materialWorking")) .7f else 0f
            val mask = if (fresh) live.data.getInt("extractorWorkingMask") else 0
            if (enabled && frame.width > 10 && frame.height > 10) {
                if (model) {
                    val viewport = universe ?: archive ?: OrbitalTerminalViewport().also { archive = it }
                    val raster=archiveStage?.raster ?: frame
                    val placement=archiveStage?.let { frame ->
                        val clip=frame.clip
                        TerminalArchiveBlit.Placement(frame.x,frame.y,frame.width,frame.height,
                            clip.x.toFloat(),clip.y.toFloat(),clip.right.toFloat(),clip.bottom.toFloat(),archiveInk)
                    }
                    val shape = structureView()
                    viewport.drawArchive(g,raster.x,raster.y,raster.width,raster.height,shape,
                        seconds,power,matter,mask,low,still,placement)
                    if (shape.ready()) {
                        archiveExposure = archiveInk
                        if (archiveInk >= .12f) presentedArchive = archiveStage
                    }
                } else if (observation && requested != null) {
                    universe?.let {
                        it.drawStable(g,frame.x,frame.y,frame.width,frame.height,width,height,seconds,power,matter,mask,low,still)
                        observationArea = frame.takeIf { _ -> it.isCurrentObservation() }
                    }
                }
            }
        }
        dirty = false
    }

    /** Used by the moving composite; do not invalidate/reallocate the archive render texture. */
    fun recompose() { dirty=true }

    fun invalidate() {
        dirty = true
        archive?.invalidate()
        universe?.invalidate()
    }

    override fun close() {
        presentedArchive = null
        archiveExposure = 0f
        hideObservation()
        RenderTargetBindings().use { bindings ->
            try {
                glass.close()
                universe?.close()
                archive?.close()
                structure?.close()
            } finally {
                bindings.forgetDeleted()
            }
        }
    }
}
