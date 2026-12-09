package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalStructure
import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalViewport
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig
import net.minecraft.client.gui.GuiGraphics

/** Workbench scene adapter; all optical rendering and archive picking remain in the production renderers. */
internal class ChaosWorkbenchScene : AutoCloseable {
    val glass = StellarSceneGlass()
    var structure: OrbitalTerminalStructure? = null
        private set
    var universe: OrbitalTerminalViewport? = null
        private set
    private var archive: OrbitalTerminalViewport? = null
    private var seed: Long? = null
    var dirty = true

    fun structureView(): OrbitalTerminalStructure = structure ?: OrbitalTerminalStructure().also { structure = it }

    fun draw(g: GuiGraphics, width: Int, height: Int, frame: WorkbenchArea, model: Boolean, observation: Boolean,
             live: TerminalTelemetry, now: Long, age: Long, seconds: Float,
             low: Boolean, still: Boolean, highContrast: Boolean, mx: Int, my: Int) {
        if (width <= 0 || height <= 0) return
        val enabled = OrbitalClientConfig.quality() != OrbitalClientConfig.Quality.OFF
        val fresh = live.valid(now)
        val requested = live.number("seed").takeIf { enabled && fresh }
        if ((!enabled || requested != null) && requested != seed) {
            universe?.close()
            universe = requested?.let(::OrbitalTerminalViewport)
            if (universe != null) { archive?.close(); archive = null }
            seed = requested
            dirty = true
        }
        glass.appearance(mx / width.toFloat(), my / height.toFloat(), !still && !highContrast && mx in 0 until width && my in 0 until height,
            highContrast, now)
        // Only the already captured viewport and sky are sampled; no secondary blur target.
        glass.drawScene(g, width, height, if (low) 460_000 else 1_100_000, 0, 100, !low && !highContrast,
            0, 1, now, if (low) 12 else 30, dirty, true) {
            ChaosCatalogSky.draw(g, width, height, age, low, still, fresh)
            val power = if (!fresh) 0f else if (live.data.getBoolean("energized")) 1f else .45f
            val matter = if (fresh && live.data.getBoolean("materialWorking")) .7f else 0f
            val mask = if (fresh) live.data.getInt("extractorMask") else 0
            if (enabled && frame.width > 10 && frame.height > 10) {
                if (model) {
                    val viewport = universe ?: archive ?: OrbitalTerminalViewport().also { archive = it }
                    viewport.drawArchive(g, frame.x, frame.y, frame.width, frame.height, structureView(),
                        seconds, power, matter, mask, low, still)
                } else if (observation && requested != null) {
                    universe?.draw(g, frame.x, frame.y, frame.width, frame.height, seconds, power, matter, mask, low, still)
                }
            }
        }
        dirty = false
    }

    fun invalidate() {
        dirty = true
        archive?.invalidate()
        universe?.invalidate()
    }

    override fun close() {
        glass.close()
        universe?.close()
        archive?.close()
        structure?.close()
    }
}
