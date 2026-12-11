package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.client.renderer.RenderTargetBindings
import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalStructure
import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalViewport
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig
import net.minecraft.client.gui.GuiGraphics
import org.lwjgl.opengl.GL11.*
import org.lwjgl.system.MemoryStack
import kotlin.math.ceil
import kotlin.math.floor

/** Workbench scene adapter; all optical rendering and archive picking remain in the production renderers. */
internal class ChaosWorkbenchScene(private val rift: Boolean = false, private val sealedHall: Boolean = false) : AutoCloseable {
    val glass = StellarSceneGlass()
    var structure: OrbitalTerminalStructure? = null
        private set
    var universe: OrbitalTerminalViewport? = null
        private set
    private var archive: OrbitalTerminalViewport? = null
    private var seed: Long? = null
    private var observationArea: WorkbenchArea? = null
    private var sky = ChaosSkyPresentation.WAITING
    var dirty = true

    fun structureView(): OrbitalTerminalStructure = structure ?: OrbitalTerminalStructure(rift,sealedHall).also { structure = it }

    fun currentObservation(live: TerminalTelemetry, now: Long): OrbitalTerminalViewport? =
        universe?.takeIf { observationArea != null && live.valid(now) && live.number("seed") == seed && it.isCurrentObservation() }

    fun hideObservation() { observationArea = null }

    fun draw(g: GuiGraphics, width: Int, height: Int, frame: WorkbenchArea, model: Boolean, observation: Boolean,
             live: TerminalTelemetry, now: Long, age: Long, seconds: Float, clientTick: Long, playerBound: Boolean,
             low: Boolean, still: Boolean, highContrast: Boolean, mx: Int, my: Int,
             archiveStage: ChaosArchiveChoreography.Frame? = null) {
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
        if (!observation || requested == null || observationArea != frame) hideObservation()
        glass.appearance(mx / width.toFloat(), my / height.toFloat(), !still && !highContrast && mx in 0 until width && my in 0 until height,
            highContrast, now)
        // Only the already captured viewport and sky are sampled; no secondary blur target.
        glass.drawScene(g, width, height, if (low) 460_000 else 1_100_000, 0, 100, !low && !highContrast,
            0, 1, now, if (low) 12 else 30, dirty, true) {
            ChaosCatalogSky.draw(g, width, height, age, low, still, fresh, view, skyTick)
            val power = if (requested == null) 0f else if (live.data.getBoolean("energized")) 1f else .45f
            val matter = if (fresh && live.data.getBoolean("materialWorking")) .7f else 0f
            val mask = if (fresh) live.data.getInt("extractorMask") else 0
            if (enabled && frame.width > 10 && frame.height > 10) {
                if (model) {
                    val viewport = universe ?: archive ?: OrbitalTerminalViewport().also { archive = it }
                    val raster=archiveStage?.raster ?: frame
                    val draw={
                        viewport.drawArchive(g,raster.x,raster.y,raster.width,raster.height,structureView(),
                            seconds,power,matter,mask,low,still)
                    }
                    if(archiveStage==null) draw() else placeArchive(g,width,height,archiveStage,draw)
                } else if (observation && requested != null) {
                    universe?.let {
                        it.draw(g, frame.x, frame.y, frame.width, frame.height, seconds, power, matter, mask, low, still)
                        observationArea = frame.takeIf { _ -> it.isCurrentObservation() }
                    }
                }
            }
        }
        dirty = false
    }

    /** Camera-independent composition. The model pixels and projected selection share this transform. */
    private fun placeArchive(g: GuiGraphics,width: Int,height: Int,frame: ChaosArchiveChoreography.Frame,
                             draw: () -> Unit) {
        MemoryStack.stackPush().use { stack ->
            val vp=stack.mallocInt(4)
            glGetIntegerv(GL_VIEWPORT,vp)
            val clipped=glIsEnabled(GL_SCISSOR_TEST)
            val previous=if(clipped) stack.mallocInt(4).also { glGetIntegerv(GL_SCISSOR_BOX,it) } else null
            val a=frame.clip
            val sx=vp[2].toDouble()/width
            val sy=vp[3].toDouble()/height
            fun px(x: Int)=vp[0]+floor(x*sx).toInt()
            fun py(y: Int)=vp[1]+floor((height-y)*sy).toInt()
            var x=px(a.x)
            var y=py(a.bottom)
            var right=vp[0]+ceil(a.right*sx).toInt()
            var top=vp[1]+ceil((height-a.y)*sy).toInt()
            if(previous!=null) {
                x=maxOf(x,previous[0]);y=maxOf(y,previous[1])
                right=minOf(right,previous[0]+previous[2]);top=minOf(top,previous[1]+previous[3])
            }
            if(right<=x || top<=y) return
            g.flush()
            glEnable(GL_SCISSOR_TEST)
            glScissor(x,y,right-x,top-y)
            g.pose().pushPose()
            try {
                g.pose().translate(frame.x-frame.raster.x*frame.scale,frame.y-frame.raster.y*frame.scale,0f)
                g.pose().scale(frame.scale,frame.scale,1f)
                draw()
                g.flush()
            } finally {
                g.pose().popPose()
                if(previous!=null) glScissor(previous[0],previous[1],previous[2],previous[3])
                else glDisable(GL_SCISSOR_TEST)
            }
        }
    }

    /** Used by the moving composite; do not invalidate/reallocate the archive render texture. */
    fun recompose() { dirty=true }

    fun invalidate() {
        dirty = true
        archive?.invalidate()
        universe?.invalidate()
    }

    override fun close() {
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
