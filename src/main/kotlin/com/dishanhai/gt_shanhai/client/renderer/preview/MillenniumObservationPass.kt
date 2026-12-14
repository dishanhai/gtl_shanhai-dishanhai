package com.dishanhai.gt_shanhai.client.renderer.preview

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalViewport
import com.dishanhai.gt_shanhai.client.renderer.RenderTargetBindings
import com.dishanhai.gt_shanhai.client.time.ShanhaiClientClock
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumControllerMachine
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry as Geometry
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld.Installation
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.mojang.blaze3d.pipeline.RenderTarget
import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.BufferUploader
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.logging.LogUtils
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.culling.Frustum
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.world.inventory.InventoryMenu
import org.joml.Matrix4f
import org.joml.Vector3f
import org.lwjgl.BufferUtils
import org.lwjgl.opengl.GL33C.*
import kotlin.math.atan
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Geometry is immutable. The six disjoint radial intervals include the plate backs and strut chords. */
internal object MillenniumOptics {
    const val DISTANCE = 360f
    // The equatorial sockets set the silhouette at full rotation. Keep the six pick intervals separate.
    private const val BOUND_SQUARED = MillenniumRing.RADIUS * MillenniumRing.RADIUS +
        MillenniumRing.HALF_HEIGHT * MillenniumRing.HALF_HEIGHT
    private val tangent = sqrt(BOUND_SQUARED / (DISTANCE * DISTANCE - BOUND_SQUARED))
    private val radii = Geometry.LAYERS.map { layer ->
        layer.panels.minOf { it.center().length() - it.thickness }..layer.panels.maxOf { p -> p.corners.maxOf { it.length() } }
    } + listOf(
        (Geometry.CAGE.minOf { Vector3f(it.from).lerp(it.to, .5f).length() } - Geometry.STRUT_RADIUS)..
            (Geometry.CAGE_RADIUS + Geometry.STRUT_RADIUS),
        // The existing star is inscribed, at 48 divisions per half turn.
        (Geometry.CORE_RADIUS * Math.cos(Math.PI / 48).toFloat())..Geometry.CORE_RADIUS,
    )

    fun view(yaw: Float, pitch: Float, heading: Float) =
        Matrix4f().rotationX(pitch).rotateY(yaw - Math.toRadians(heading.toDouble()).toFloat())

    fun eye(view: Matrix4f) = view.positiveZ(Vector3f()).mul(DISTANCE)

    fun project(out: Matrix4f, aspect: Float, zoom: Float): Matrix4f =
        out.setPerspective(2f * atan(1.005f * tangent / (minOf(aspect, 1f) * zoom)), aspect, 100f, 600f)

    // Full-screen sky and model share one target. Squarer windows need more samples to preserve
    // the model's short edge now that the old 960-texel budget must also cover the instrument rail.
    fun maxEdge(w: Int, h: Int) = when {
        w < h -> 1280
        4 * w < 5 * h -> 1088
        2 * w < 3 * h -> 1040
        else -> 1024
    }

    // Snap both ends independently, once, in the bottom-origin coordinates used by GL and readback.
    fun viewport(area: WorkbenchArea, guiW: Int, guiH: Int, w: Int, h: Int): WorkbenchArea {
        val left = (area.x.toDouble() * w / guiW).roundToInt()
        val right = (area.right.toDouble() * w / guiW).roundToInt()
        val bottom = h - (area.bottom.toDouble() * h / guiH).roundToInt()
        val top = h - (area.y.toDouble() * h / guiH).roundToInt()
        return WorkbenchArea(left, bottom, right - left, top - bottom)
    }

    // Resolve the centre of the exact blitted pixel, including fractional GUI scales.
    fun pixel(pointer: Double, start: Int, end: Int, scale: Double, texels: Int, flip: Boolean): Int {
        val first = (start * scale).roundToInt()
        val count = (end * scale).roundToInt() - first
        val pixel = kotlin.math.floor(pointer * scale).toInt() - first
        if (pixel !in 0 until count) return -1
        return (((if (flip) count - 1 - pixel else pixel) + .5) * texels / count).toInt()
    }

    /** Only the depth attachment of a completed draw can supply a sample. The corona never writes depth. */
    fun part(inverse: Matrix4f, x: Int, y: Int, w: Int, h: Int, depth: Float): Int {
        if (x !in 0 until w || y !in 0 until h || !(depth >= 0f && depth < 1f)) return -1
        val point = Vector3f((2f * x + 1f) / w - 1f, (2f * y + 1f) / h - 1f, 2f * depth - 1f)
        val radius = inverse.transformProject(point).length()
        return partAtRadius(radius)
    }

    internal fun partAtRadius(radius: Float) = radii.indexOfFirst { radius >= it.start - .01f && radius <= it.endInclusive + .01f }
}

/** A private colour/depth target, never a world event or another owner of the shared renderer. */
internal class MillenniumObservationPass(private val machine: MillenniumControllerMachine) : RenderTarget(true) {
    private var sites: List<Installation>? = null
    private var controller: BlockPos? = null
    private var facing: Direction? = null
    private var visible = emptyList<Installation>()
    private val projection = Matrix4f()
    private val inverse = Matrix4f()
    private val viewport = IntArray(4)
    private val scissor = IntArray(4)
    private val mask = BufferUtils.createByteBuffer(4)
    private val clearColor = FloatArray(4)
    private val depthRange = DoubleArray(2)
    private val shaderTextures = IntArray(3)
    private val units = IntArray(3)
    private val noFog = FloatArray(4)
    private var guiWidth = 0
    private var guiHeight = 0
    private lateinit var model: WorkbenchArea
    private var allocated = false
    private var frameAt = 0L
    private var skyTicks = 0.0
    private var frameArea: WorkbenchArea? = null
    private var frameTheme = -1
    private var frameReduced = false
    private var frameWorking = false
    private var framePick = -1
    private var frameModelVisible = false
    var failed = false
        private set

    // The packet handler replaces the immutable list on a change. A stale list cannot serve a click.
    private fun synchronizedSite(): Installation? {
        val level = Minecraft.getInstance().level
        if (level == null || machine.isInValid || machine.level !== level || !machine.isFormed ||
            !machine.isShowEnabled || !machine.frontFacing.axis.isHorizontal) {
            if (sites != null) {
                sites = null
                visible = emptyList()
                invalidate()
            }
            return null
        }
        val pos = machine.pos
        val front = machine.frontFacing
        val current = MillenniumWorld.installations(level)
        if (sites !== current || controller != pos || facing != front) {
            sites = current
            controller = pos.immutable()
            facing = front
            visible = listOfNotNull(current.firstOrNull { it.controller() == pos && it.front() == front })
            invalidate()
        }
        return visible.firstOrNull()
    }

    fun invalidate() { frameArea = null }

    // Borrow the completed full-frame source (including sky-only frames), never the GUI target.
    // Origin and extent are the physical destination of the exact nearest blit below, GL Y-up.
    internal inline fun withScene(sample: (Int, Int, Int, Int, Int, Int, Int, Int, Int) -> Unit) {
        if (frameArea == null || !allocated || failed || colorTextureId <= 0) return
        sample(colorTextureId, width, height, guiWidth, guiHeight, viewport[0], viewport[1], viewport[2], viewport[3])
    }

    // Called after the shell flushes, before any controls or content scissors. Sky alone is not a model.
    fun present(area: WorkbenchArea, yaw: Float, pitch: Float, zoom: Float, partial: Float,
                working: Boolean, pickedLayer: Int, showModel: Boolean = true): Boolean {
        if (failed) return false
        val client = Minecraft.getInstance()
        if (machine.isInValid || client.level == null || machine.level !== client.level) {
            close()
            return false
        }
        val site = synchronizedSite()
        try {
            glGetIntegerv(GL_VIEWPORT, viewport)
            val gw = client.window.guiScaledWidth
            val gh = client.window.guiScaledHeight
            val density = TerminalViewport.rasterDensity(gw, gh, gw, gh, viewport[2], viewport[3],
                MillenniumOptics.maxEdge(gw, gh))
            val w = (gw * density).roundToInt()
            val h = (gh * density).roundToInt()
            // Single-sample colour blit, using the shell's untranslated, axis-aligned GUI coordinates.
            if (w <= 0 || h <= 0 || glGetInteger(GL_SAMPLE_BUFFERS) > 0 || glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING) != 0) {
                retire()
                failed = true
                return false
            }
            val now = System.nanoTime()
            val theme = MillenniumSky.effectiveTheme()
            val reduced = site == null || UiPreferences.configured().reducedMotion()
            val resized = frameArea != area || width != w || height != h || guiWidth != gw || guiHeight != gh
            RenderTargetBindings().use { bindings ->
                if (resized || frameTheme != theme || frameReduced != reduced || frameWorking != working ||
                    framePick != pickedLayer || frameModelVisible != showModel ||
                    site != null && now - frameAt >= 33_333_333L) {
                    if (resized) {
                        guiWidth = gw
                        guiHeight = gh
                        model = MillenniumOptics.viewport(area, gw, gh, w, h)
                    }
                    invalidate()
                    // A decorative clock, never the authoritative machine pose. No catch-up after suspension.
                    if (!reduced && !frameReduced && frameAt != 0L && !ShanhaiClientClock.frozen()) {
                        skyTicks += (now - frameAt).coerceIn(0L, 100_000_000L) / 50_000_000.0
                    }
                    bindings.useUnitZero()
                    scene(bindings, site.takeIf { showModel }, w, h, yaw, pitch, zoom, partial, reduced, working, pickedLayer)
                    frameAt = now
                    frameTheme = theme
                    frameReduced = reduced
                    frameWorking = working
                    framePick = pickedLayer
                    frameModelVisible = showModel
                }
                GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, frameBufferId)
                glBlitFramebuffer(0, 0, width, height, viewport[0], viewport[1], viewport[0] + viewport[2],
                    viewport[1] + viewport[3], GL_COLOR_BUFFER_BIT, GL_NEAREST)
            }
            frameArea = area
            return showModel && site != null
        } catch (error: RuntimeException) {
            close()
            failed = true
            LogUtils.getLogger().warn("Millennium observation target unavailable", error)
            return false
        }
    }

    private fun drawModel(site: Installation, yaw: Float, pitch: Float, zoom: Float,
                          partial: Float, working: Boolean, pickedLayer: Int) {
        RenderSystem.viewport(model.x, model.y, model.width, model.height)
        val spin = MillenniumOptics.view(yaw, pitch, site.heading())
        val offset = MillenniumOptics.eye(spin)
        val eye = site.center().add(offset.x.toDouble(), offset.y.toDouble(), offset.z.toDouble())
        MillenniumOptics.project(projection, model.width.toFloat() / model.height, zoom)
        // A rotation about the origin preserves radius; picking only needs the camera-space translation.
        inverse.set(projection).translate(0f, 0f, -MillenniumOptics.DISTANCE).invert()
        val frustum = Frustum(spin, projection)
        frustum.prepare(eye.x, eye.y, eye.z)
        check(frustum.isVisible(site.bounds()))
        val pose = PoseStack()
        pose.last().pose().set(spin)
        val tick = Minecraft.getInstance().level!!.gameTime.toDouble() + partial
        val view = StarLifterRenderer.WorldView(eye, frustum, pose, projection, tick, false, 0f, 0f, 0, noFog)
        MillenniumRenderer.draw(view, visible, working, pickedLayer)
    }

    private fun scene(bindings: RenderTargetBindings, site: Installation?, w: Int, h: Int,
                      yaw: Float, pitch: Float, zoom: Float, partial: Float, reduced: Boolean,
                      working: Boolean, pickedLayer: Int) {
        // The draw owns its pose and projection. Neither RenderSystem matrix is replaced.
        val shader = RenderSystem.getShader()
        val tint = RenderSystem.getShaderColor().clone()
        val program = glGetInteger(GL_CURRENT_PROGRAM)
        val vao = glGetInteger(GL_VERTEX_ARRAY_BINDING)
        val array = glGetInteger(GL_ARRAY_BUFFER_BINDING)
        val sampler = if (StarLifterPreviewSamples.hasSamplerObjects()) glGetIntegeri(GL_SAMPLER_BINDING, 0) else -1
        val depth = glIsEnabled(GL_DEPTH_TEST)
        val write = glGetBoolean(GL_DEPTH_WRITEMASK)
        val func = glGetInteger(GL_DEPTH_FUNC)
        val clearDepth = glGetDouble(GL_DEPTH_CLEAR_VALUE)
        val blend = glIsEnabled(GL_BLEND)
        val src = glGetInteger(GL_BLEND_SRC_RGB)
        val dst = glGetInteger(GL_BLEND_DST_RGB)
        val srcA = glGetInteger(GL_BLEND_SRC_ALPHA)
        val dstA = glGetInteger(GL_BLEND_DST_ALPHA)
        val eq = glGetInteger(GL_BLEND_EQUATION_RGB)
        val eqA = glGetInteger(GL_BLEND_EQUATION_ALPHA)
        val cull = glIsEnabled(GL_CULL_FACE)
        val clip = glIsEnabled(GL_SCISSOR_TEST)
        glGetIntegerv(GL_SCISSOR_BOX, scissor)
        glGetFloatv(GL_COLOR_CLEAR_VALUE, clearColor)
        glGetBooleanv(GL_COLOR_WRITEMASK, mask)
        glGetDoublev(GL_DEPTH_RANGE, depthRange)
        for (i in 2 downTo 0) {
            shaderTextures[i] = RenderSystem.getShaderTexture(i)
            RenderSystem.activeTexture(GL_TEXTURE0 + i)
            units[i] = glGetInteger(GL_TEXTURE_BINDING_2D)
        }
        val atlas = Minecraft.getInstance().textureManager.getTexture(InventoryMenu.BLOCK_ATLAS)
        atlas.bind()
        val minFilter = glGetTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER)
        val magFilter = glGetTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER)
        try {
            RenderSystem.disableScissor()
            RenderSystem.enableDepthTest()
            RenderSystem.depthFunc(GL_LEQUAL)
            RenderSystem.depthMask(true)
            RenderSystem.clearDepth(1.0)
            glDepthRange(0.0, 1.0)
            RenderSystem.colorMask(true, true, true, true)
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f)
            RenderSystem.disableBlend()
            RenderSystem.blendEquation(GL_FUNC_ADD)
            RenderSystem.enableCull()
            if (!allocated || width != w || height != h) {
                if (allocated) bindings.retiring(this)
                allocated = true
                resize(w, h, Minecraft.ON_OSX)
                setClearColor(.022f, .038f, .075f, 1f)
            }
            clear(Minecraft.ON_OSX)
            bindWrite(true)
            checkStatus()
            MillenniumSky.draw(w, h, (model.x + .5f * model.width) / w, 1f - (model.y + .5f * model.height) / h,
                reduced, skyTicks)
            if (site != null) drawModel(site, yaw, pitch, zoom, partial, working, pickedLayer)
        } finally {
            bindings.restoreFramebuffers()
            RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3])
            RenderSystem.clearDepth(clearDepth)
            glDepthRange(depthRange[0], depthRange[1])
            RenderSystem.clearColor(clearColor[0], clearColor[1], clearColor[2], clearColor[3])
            RenderSystem.colorMask(mask[0] != 0.toByte(), mask[1] != 0.toByte(), mask[2] != 0.toByte(), mask[3] != 0.toByte())
            RenderSystem.depthMask(write)
            RenderSystem.depthFunc(func)
            if (depth) RenderSystem.enableDepthTest() else RenderSystem.disableDepthTest()
            if (cull) RenderSystem.enableCull() else RenderSystem.disableCull()
            RenderSystem.blendFuncSeparate(src, dst, srcA, dstA)
            glBlendEquationSeparate(eq, eqA)
            if (blend) RenderSystem.enableBlend() else RenderSystem.disableBlend()
            if (clip) RenderSystem.enableScissor(scissor[0], scissor[1], scissor[2], scissor[3]) else RenderSystem.disableScissor()
            RenderSystem.setShader { shader }
            RenderSystem.setShaderColor(tint[0], tint[1], tint[2], tint[3])
            if (sampler >= 0) glBindSampler(0, sampler)
            RenderSystem.activeTexture(GL_TEXTURE0)
            // entitySolid configures the shared block atlas; preserve both its bookkeeping and custom filtering.
            atlas.bind()
            if (glGetTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER) != minFilter ||
                glGetTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER) != magFilter) {
                atlas.setFilter(magFilter == GL_LINEAR, minFilter != GL_LINEAR && minFilter != GL_NEAREST)
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, minFilter)
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, magFilter)
            }
            for (i in 2 downTo 0) {
                RenderSystem.setShaderTexture(i, shaderTextures[i])
                RenderSystem.activeTexture(GL_TEXTURE0 + i)
                RenderSystem.bindTexture(units[i])
            }
            BufferUploader.reset()
            GlStateManager._glBindVertexArray(vao)
            GlStateManager._glBindBuffer(GL_ARRAY_BUFFER, array)
            GlStateManager._glUseProgram(program)
        }
    }

    fun pick(mx: Double, my: Double): Int {
        if (!frameModelVisible || synchronizedSite() == null) return -1
        val area = frameArea ?: return -1
        if (!area.contains(mx, my) || frameBufferId < 0 || glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING) != 0 ||
            glGetInteger(GL_PACK_SKIP_PIXELS) != 0 || glGetInteger(GL_PACK_SKIP_ROWS) != 0 ||
            glGetBoolean(GL_PACK_SWAP_BYTES)) return -1
        val window = Minecraft.getInstance().window
        if (window.guiScaledWidth != guiWidth || window.guiScaledHeight != guiHeight) return -1
        // The blit covers the entire frame. Subtract the model origin only after snapping to its texel.
        val x = MillenniumOptics.pixel(mx, 0, guiWidth, viewport[2].toDouble() / guiWidth, width, false)
        val y = MillenniumOptics.pixel(my, 0, guiHeight, viewport[3].toDouble() / guiHeight, height, true)
        if (x !in model.x until model.right || y !in model.y until model.bottom) return -1
        val depth = floatArrayOf(1f)
        val original = glGetInteger(GL_READ_FRAMEBUFFER_BINDING)
        try {
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, frameBufferId)
            glReadPixels(x, y, 1, 1, GL_DEPTH_COMPONENT, GL_FLOAT, depth)
        } finally {
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, original)
        }
        return MillenniumOptics.part(inverse, x - model.x, y - model.y, model.width, model.height, depth[0])
    }

    fun close() {
        failed = false
        sites = null
        visible = emptyList()
        retire()
    }

    private fun retire() {
        invalidate()
        frameAt = 0L
        if (!allocated) return
        allocated = false
        RenderTargetBindings().use { bindings ->
            bindings.useUnitZero()
            bindings.retiring(this)
            try { destroyBuffers() } finally { bindings.forgetDeleted() }
        }
    }
}
