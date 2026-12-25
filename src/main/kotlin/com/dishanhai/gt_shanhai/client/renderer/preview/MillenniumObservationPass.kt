package com.dishanhai.gt_shanhai.client.renderer.preview

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumGlass
import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumOpsPage
import com.dishanhai.gt_shanhai.client.gui.millennium.hasModel
import com.dishanhai.gt_shanhai.client.renderer.RenderTargetBindings
import com.dishanhai.gt_shanhai.client.time.ShanhaiClientClock
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumControllerMachine
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry as Geometry
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumOrbit
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWork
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
import org.joml.Quaternionf
import org.joml.Vector3f
import org.lwjgl.BufferUtils
import org.lwjgl.opengl.GL33C.*
import kotlin.math.atan
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Geometry is immutable. The six disjoint radial intervals include the plate backs and strut chords. */
internal object MillenniumOptics {
    const val DISTANCE = 360f
    const val UNAVAILABLE = -2 // A missing readback is not a read of the sky.
    // A foreground model follows the GUI. Only reading-page scenery and sky-only frames
    // share a 30 Hz budget. Input and changes to the installation invalidate separately.
    fun animationDue(now: Long, due: Long, route: MillenniumOpsPage, model: Boolean, theme: Int, reduced: Boolean) =
        !reduced && (model && route.hasModel || (model || theme != 2) && now >= due)

    // Keep the phase across vsync jitter. Never queue missed frames after a stall.
    fun deadline(now: Long, due: Long): Long {
        val step = 33_333_333L
        return when {
            due == 0L || now - due >= step * 2 -> now + step
            now < due -> minOf(due, now + step)
            else -> now + step - (now - due) % step
        }
    }

    // The shader's local coordinate includes heading and rotor motion except on the fixed star.
    fun rotor(layer: Int, heading: Float, tick: Double): Quaternionf {
        val rotation = Quaternionf()
        if (layer == Geometry.LAYERS.size + 1) return rotation
        rotation.rotationY(Math.toRadians(heading.toDouble()).toFloat())
        return rotation.mul(if (layer == Geometry.LAYERS.size) Geometry.cageOrientation(tick)
            else Geometry.LAYERS[layer].orientation(tick))
    }
    // The equatorial sockets set the silhouette at full rotation. Keep the six pick intervals separate.
    private const val BOUND_SQUARED = MillenniumRing.RADIUS * MillenniumRing.RADIUS +
        MillenniumRing.HALF_HEIGHT * MillenniumRing.HALF_HEIGHT
    private val tangent = sqrt(BOUND_SQUARED / (DISTANCE * DISTANCE - BOUND_SQUARED))
    private val orbitSquared = MillenniumOrbit.REACH.toFloat() * MillenniumOrbit.REACH
    private val orbitScale = tangent / sqrt(orbitSquared / (DISTANCE * DISTANCE - orbitSquared))

    fun built(layer: Int, grade: Int): Boolean =
        layer in 0 until minOf(grade, Geometry.LAYERS.size) || layer in Geometry.LAYERS.size..Geometry.LAYERS.size + 1

    // The menu and the world subscription arrive independently. An order's target is
    // provisional and cannot stand in for the grade that the server has committed.
    fun matching(site: Installation?, liveGrade: Int) =
        site?.takeIf { liveGrade == 0 || it.work().grade() == liveGrade }

    fun frameScale(target: Int) = if (target >= 6) orbitScale else 1f
    private val radii = Geometry.LAYERS.map { layer ->
        layer.panels.minOf { it.center().length() - it.thickness }..layer.panels.maxOf { p -> p.corners.maxOf { it.length() } }
    } + listOf(
        (Geometry.CAGE.minOf { Vector3f(it.from).lerp(it.to, .5f).length() } - Geometry.STRUT_RADIUS)..
            (Geometry.CAGE_RADIUS + Geometry.STRUT_RADIUS),
        // The existing star is inscribed, at 48 divisions per half turn.
        (Geometry.CORE_RADIUS * Math.cos(Math.PI / 48).toFloat())..Geometry.CORE_RADIUS,
    )

    // The design plate can resume a decorative clock. A live rotor must always rejoin the world.
    fun pose(visibleTick: Double, lastTick: Double, currentTick: Double, continuous: Boolean,
             live: Boolean = false) = when {
        live || !lastTick.isFinite() -> currentTick
        !continuous -> visibleTick
        currentTick < lastTick -> currentTick
        else -> visibleTick + (currentTick - lastTick)
    }

    fun view(yaw: Float, pitch: Float, heading: Float) =
        Matrix4f().rotationX(pitch).rotateY(yaw - Math.toRadians(heading.toDouble()).toFloat())

    fun eye(view: Matrix4f) = view.positiveZ(Vector3f()).mul(DISTANCE)

    fun project(out: Matrix4f, aspect: Float, zoom: Float): Matrix4f =
        out.setPerspective(2f * atan(1.005f * tangent / (minOf(aspect, 1f) * zoom)), aspect, 100f, 600f)

    // The destination is the actual framebuffer, not the logical GUI or the world render scale.
    // Native through 2560x1600. Limit oversize HDR scenes to 4 Mi pixels and 3072 per axis.
    fun maxEdge(w: Int, h: Int, quality: Int = 2): Int {
        if (quality == 0) return 768
        val landscape = maxOf(w, h).toDouble() / minOf(w, h).coerceAtLeast(1)
        return if (quality == 1) minOf(1440, sqrt(1_048_576.0 * landscape).toInt())
            else minOf(3072, sqrt(4_194_304.0 * landscape).toInt())
    }

    fun rasterScale(physicalW: Int, physicalH: Int, quality: Int): Double =
        minOf(1.0, maxEdge(physicalW, physicalH, quality) / maxOf(1, physicalW, physicalH).toDouble())

    /**
     * Retain the original lens, but extend the frustum to the four edges of the colour target.
     * In clip space x' = x * modelWidth / w + (2 * centreX / w - 1) * clipW, and clipW = -eyeZ.
     * Depth and the GUI position of every projected point stay fixed. Unlike a small glViewport,
     * an enlarged shell now continues behind navigation, header and dock instead of being sliced.
     */
    fun fullFrame(out: Matrix4f, model: WorkbenchArea, w: Int, h: Int, zoom: Float): Matrix4f {
        project(out, model.width.toFloat() / model.height, zoom)
        return out.m00(out.m00() * model.width / w).m11(out.m11() * model.height / h)
            .m20(1f - (model.x * 2 + model.width).toFloat() / w)
            .m21(1f - (model.y * 2 + model.height).toFloat() / h)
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
        if (!pointer.isFinite() || !scale.isFinite() || scale <= 0 || texels <= 0) return -1
        val first = (start * scale).roundToInt()
        val count = (end * scale).roundToInt() - first
        val pixel = kotlin.math.floor(pointer * scale).toInt() - first
        if (pixel !in 0 until count) return -1
        return (((if (flip) count - 1 - pixel else pixel) + .5) * texels / count).toInt()
    }

    /** Only the depth attachment of a completed draw can supply a sample. The corona never writes depth. */
    @JvmOverloads
    fun part(inverse: Matrix4f, x: Int, y: Int, w: Int, h: Int, depth: Float,
             point: Vector3f = Vector3f()): Int {
        if (x !in 0 until w || y !in 0 until h || !(depth >= 0f && depth < 1f)) return -1
        point.set((2f * x + 1f) / w - 1f, (2f * y + 1f) / h - 1f, 2f * depth - 1f)
        val radius = inverse.transformProject(point).length()
        return partAtRadius(radius)
    }

    internal fun partAtRadius(radius: Float) = radii.indexOfFirst { radius >= it.start - .01f && radius <= it.endInclusive + .01f }
}

/**
 * Eight page-local material masks. Retarget from the last frame; never replay a lost or
 * suspended screen transition. These values locate a component, not a machine event.
 */
internal class MillenniumRouteLight {
    private companion object {
        const val BLEND_NS = 300_000_000L
        const val SWEEP_NS = 860_000_000L
    }

    private val count = MillenniumOpsPage.entries.size
    val weights = FloatArray(count)
    val phases = FloatArray(count) { 1f }
    private val from = FloatArray(count)
    private val sweep = LongArray(count) { SWEEP_NS }
    private var current = MillenniumOpsPage.OVERVIEW
    private var last = Long.MIN_VALUE
    private var blend = BLEND_NS

    fun pause() { last = Long.MIN_VALUE }

    fun sample(next: MillenniumOpsPage, now: Long, reduced: Boolean): Boolean {
        val elapsed = if (last == Long.MIN_VALUE) 0L else (now - last).coerceIn(0L, 100_000_000L)
        last = now
        val switched = next != current
        // The initial overview stays neutral until the first page change.
        if (!switched && blend == BLEND_NS && sweep[current.ordinal] == SWEEP_NS) return false
        var changed = switched
        if (switched) {
            weights.copyInto(from)
            current = next
            blend = 0L
        } else {
            blend = minOf(blend + elapsed, BLEND_NS)
        }
        if (reduced) blend = BLEND_NS
        val x = blend.toDouble() / BLEND_NS
        val ease = (x * x * (3.0 - 2.0 * x)).toFloat()
        for (i in weights.indices) {
            val selected = i == current.ordinal
            val target = if (selected) 1f else 0f
            val weight = if (blend == BLEND_NS) target else from[i] + (target - from[i]) * ease
            sweep[i] = when {
                reduced || !selected && weight == 0f -> SWEEP_NS
                // The preceding frame belongs to the previous page. A reversal keeps its live wave.
                switched && selected && sweep[i] == SWEEP_NS -> 0L
                else -> minOf(sweep[i] + elapsed, SWEEP_NS)
            }
            val phase = (sweep[i].toDouble() / SWEEP_NS).toFloat()
            changed = changed || weights[i] != weight || phases[i] != phase
            weights[i] = weight
            phases[i] = phase
        }
        return changed
    }
}

/** World snapshots retain the identities of every installation untouched by a packet. */
internal class MillenniumObservationSite {
    private var sites: List<Installation>? = null
    private var controller: BlockPos? = null
    private var facing: Direction? = null
    var visible: Installation? = null
        private set

    fun update(current: List<Installation>, pos: BlockPos, front: Direction): Boolean {
        if (sites === current && controller == pos && facing == front) return false
        sites = current
        controller = pos.immutable()
        facing = front
        val previous = visible
        visible = current.firstOrNull { it.controller() == pos && it.front() == front }
        return previous !== visible
    }

    fun clear() {
        sites = null
        visible = null
    }
}

/** A private colour/depth target, never a world event or another owner of the shared renderer. */
internal class MillenniumObservationPass(private val machine: MillenniumControllerMachine) : RenderTarget(true) {
    private val observed = MillenniumObservationSite()
    private val projection = Matrix4f()
    private val inverse = Matrix4f()
    private val viewport = IntArray(4)
    private val scissor = IntArray(4)
    private val mask = BufferUtils.createByteBuffer(4)
    private val clearColor = FloatArray(4)
    private val depthRange = DoubleArray(2)
    // Atlas, celestial image, panel map, facet data, local block volume.
    private val shaderTextures = IntArray(5)
    private val units = IntArray(shaderTextures.size)
    private val samplers = IntArray(shaderTextures.size)
    private val noFog = FloatArray(4)
    private var guiWidth = 0
    private var guiHeight = 0
    private var presentedWidth = 0
    private var presentedHeight = 0
    private lateinit var model: WorkbenchArea
    private var allocated = false
    private var frameAt = 0L
    private var nextFrame = 0L
    private var frameYaw = 0f
    private var framePitch = 0f
    private var frameZoom = 0f
    private var frameWave = 1f
    private var frameGlint = 0f
    private var frameTick = 0.0
    private val anchor = Vector3f()
    private val contact = Vector3f()
    private val routeLight = MillenniumRouteLight()
    private var skyTicks = 0.0
    private var poseTick = 0.0
    private var sampleTick = Double.NaN
    private var frameTarget = 0
    private var frameArea: WorkbenchArea? = null
    private var framePickArea: WorkbenchArea? = null
    private var frameReadTone = 0f
    private var frameTheme = -1
    private var frameBlend = 1f
    private var frameReduced = false
    private var frameContrast = false
    private var frameWorking = false
    private var frameDetail = false
    private var frameModelVisible = false
    private var frameGrade = 0
    private var frameWorkTarget = 0
    private var framePreview = false
    private var design: Installation? = null
    // A successful blit covers the entire framebuffer, including the margins of compact layouts.
    fun coversWindow(w: Int, h: Int) = allocated && !failed && frameArea != null &&
        presentedWidth == w && presentedHeight == h && viewport[0] == 0 && viewport[1] == 0 &&
        viewport[2] == w && viewport[3] == h
    var failed = false
        private set

    private fun synchronizedSite(): Installation? {
        val level = Minecraft.getInstance().level
        if (level == null || machine.isInValid || machine.level !== level || !machine.isFormed ||
            !machine.isShowEnabled || !machine.frontFacing.axis.isHorizontal) {
            if (observed.visible != null) invalidate()
            observed.clear()
            return null
        }
        if (observed.update(MillenniumWorld.installations(level), machine.pos, machine.frontFacing)) invalidate()
        return observed.visible
    }

    fun invalidate() {
        frameArea = null
        framePickArea = null
    }

    fun pause() {
        routeLight.pause()
        invalidate()
        frameAt = 0L
        nextFrame = 0L
    }

    // Never call scene() or reactivate the old depth attachment while the window is inactive.
    fun showPausedBackdrop(): Boolean {
        if (!allocated || failed || frameBufferId < 0 || glGetInteger(GL_SAMPLE_BUFFERS) > 0) return false
        glGetIntegerv(GL_VIEWPORT, viewport)
        RenderTargetBindings().use { bindings ->
            if (bindings.drawFramebuffer() == frameBufferId) return false
            blit()
        }
        return true
    }

    private fun blit() {
        GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, frameBufferId)
        // Reconstruct colour at the physical pixel centre. Picking still uses the nearest
        // unfiltered depth texel there, never an interpolated point between two shells.
        glBlitFramebuffer(0, 0, width, height, viewport[0], viewport[1], viewport[0] + viewport[2],
            viewport[1] + viewport[3], GL_COLOR_BUFFER_BIT, GL_LINEAR)
    }

    // Called after the shell flushes, before any controls or content scissors. Sky alone is not a model.
    fun present(area: WorkbenchArea, yaw: Float, pitch: Float, zoom: Float, partial: Float,
                working: Boolean, reduced: Boolean, quality: Int, opticalTarget: Int = 0,
                allowModel: Boolean = true, wave: Float = 1f, glint: Float = 0f,
                route: MillenniumOpsPage = MillenniumOpsPage.OVERVIEW,
                pickArea: WorkbenchArea? = null, readTone: Float = 0f,
                previewGrade: Int = 0, isolate: Int = 0, liveGrade: Int = 0): Boolean {
        if (failed) return false
        val client = Minecraft.getInstance()
        if (machine.isInValid || client.level == null || machine.level !== client.level) {
            close()
            return false
        }
        // A stage sample is a private render descriptor. Never insert it into the world's
        // installation list or let it replace a stationary construction flight.
        val preview = previewGrade in 1..6
        val site = when {
            !allowModel -> null
            !preview -> MillenniumOptics.matching(synchronizedSite(), liveGrade)
            else -> {
                val front = machine.frontFacing.takeIf { it.axis.isHorizontal } ?: Direction.EAST
                design?.takeIf { it.work().grade() == previewGrade && it.front() == front }
                    ?: Installation(machine.pos, front, 0, MillenniumWork.idle(previewGrade, "off")).also { design = it }
            }
        }
        val grade = site?.work()?.grade() ?: 0
        val workTarget = site?.work()?.target() ?: 0
        val tone = if (site != null && !route.hasModel) readTone else 0f
        val target = if (site != null && route == MillenniumOpsPage.OVERVIEW &&
            (isolate in 1..site.work().shellCount() || isolate == 6)) 10 + isolate
        else if (site != null && route == MillenniumOpsPage.OBSERVATION &&
            MillenniumOptics.built(kotlin.math.abs(opticalTarget) - 1, grade)) opticalTarget else 0
        val pulse = if (target in 1..6 && !reduced) wave else 1f
        val light = if (site != null && !reduced && tone == 0f) glint else 0f
        val detail = quality >= 2
        val contrast = UiPreferences.configured().highContrast()
        try {
            glGetIntegerv(GL_VIEWPORT, viewport)
            val gw = client.window.guiScaledWidth
            val gh = client.window.guiScaledHeight
            val scale = MillenniumOptics.rasterScale(viewport[2], viewport[3], quality)
            // Both output axes are native at scale 1, even when logical rounding gives them
            // different GU ratios. Flooring a capped target keeps its total pixel budget.
            val w = (viewport[2] * scale).toInt()
            val h = (viewport[3] * scale).toInt()
            // Single-sample colour blit, using the shell's untranslated, axis-aligned GUI coordinates.
            if (w <= 0 || h <= 0 || glGetInteger(GL_SAMPLE_BUFFERS) > 0 || glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING) != 0) {
                retire()
                failed = true
                return false
            }
            val now = System.nanoTime()
            val theme = MillenniumSky.effectiveTheme()
            val blend = MillenniumSky.transition()
            val resized = frameArea != area || width != w || height != h || guiWidth != gw || guiHeight != gh
            RenderTargetBindings().use { bindings ->
                if (allocated && bindings.drawFramebuffer() == frameBufferId) {
                    invalidate()
                    return false
                }
                val linked = if (site != null && tone == 0f) routeLight.sample(route, now, reduced)
                    else { routeLight.pause(); false }
                if (linked || resized || frameTheme != theme || frameReadTone != tone ||
                    frameReduced != reduced || frameContrast != contrast || frameWorking != working ||
                    frameDetail != detail || frameGrade != grade || frameWorkTarget != workTarget ||
                    frameModelVisible != (site != null) || frameTarget != target || framePreview != preview ||
                    site != null && (yaw != frameYaw || pitch != framePitch || zoom != frameZoom ||
                        frameWave != pulse || frameGlint != light) ||
                    frameBlend != blend && (blend == 1f || now >= nextFrame) ||
                    MillenniumOptics.animationDue(now, nextFrame, route, site != null, theme, reduced)) {
                    if (resized) {
                        guiWidth = gw
                        guiHeight = gh
                        model = MillenniumOptics.viewport(area, gw, gh, w, h)
                    }
                    invalidate()
                    // A decorative clock, never the authoritative machine pose. No catch-up after suspension.
                    val advancing = !reduced && !frameReduced && frameAt != 0L && !ShanhaiClientClock.frozen()
                    if (advancing) skyTicks += (now - frameAt).coerceIn(0L, 100_000_000L) / 50_000_000.0
                    val tick = client.level!!.gameTime.toDouble() + partial
                    if (!frameModelVisible || site == null || framePreview != preview || poseTick < site.startTick())
                        sampleTick = Double.NaN
                    poseTick = MillenniumOptics.pose(poseTick, sampleTick, tick, advancing, live = !preview && !reduced)
                    sampleTick = tick
                    frameWave = pulse
                    framePreview = preview
                    frameGlint = light
                    bindings.useUnitZero()
                    scene(bindings, site, w, h, yaw, pitch, zoom, working, target, reduced, detail, tone, theme)
                    frameReadTone = tone
                    frameAt = now
                    nextFrame = MillenniumOptics.deadline(now, nextFrame)
                    frameYaw = yaw
                    framePitch = pitch
                    frameZoom = zoom
                    frameTheme = theme
                    frameBlend = blend
                    frameReduced = reduced
                    frameContrast = contrast
                    frameWorking = working
                    frameDetail = detail
                    frameTarget = target
                    frameModelVisible = site != null
                    frameGrade = grade
                    frameWorkTarget = workTarget
                }
                blit()
            }
            // The private target is no longer bound for writing. Pass only its completed colour.
            MillenniumGlass.borrow(this, viewport, frameAt)
            frameArea = area
            framePickArea = if (route == MillenniumOpsPage.OBSERVATION && frameModelVisible) pickArea else null
            presentedWidth = client.window.width
            presentedHeight = client.window.height
            return frameModelVisible
        } catch (error: RuntimeException) {
            close()
            failed = true
            LogUtils.getLogger().warn("Millennium observation target unavailable", error)
            return false
        }
    }

    private fun drawModel(site: Installation, yaw: Float, pitch: Float, zoom: Float,
                          working: Boolean, target: Int, reduced: Boolean, detail: Boolean, passive: Boolean) {
        RenderSystem.viewport(0, 0, width, height)
        val spin = MillenniumOptics.view(yaw, pitch, site.heading())
        val offset = MillenniumOptics.eye(spin)
        val eye = site.center().add(offset.x.toDouble(), offset.y.toDouble(), offset.z.toDouble())
        val fit = if (target > 10) 1f else MillenniumOptics.frameScale(site.work().target())
        MillenniumOptics.fullFrame(projection, model, width, height, zoom * fit)
        // Reconstruct the actual world-aligned hit under the cursor, not its screen projection.
        inverse.set(projection).translate(0f, 0f, -MillenniumOptics.DISTANCE).mul(spin).invert()
        val frustum = Frustum(spin, projection)
        frustum.prepare(eye.x, eye.y, eye.z)
        check(frustum.isVisible(site.bounds()))
        val pose = PoseStack()
        pose.last().pose().set(spin)
        val view = StarLifterRenderer.WorldView(eye, frustum, pose, projection, poseTick, false, 0f, 0f, 0, noFog)
        frameTick = MillenniumRenderer.geometryTick(view, site)
        if (frameWave < 1f) MillenniumOptics.rotor(target - 1, site.heading(), frameTick).transform(anchor, contact)
        // Same entity meshes and bounded distortion as the world, but never its colour target.
        // Behind a reading page, decorative routes do not light up or masquerade as telemetry.
        MillenniumRenderer.drawObservation(view, site, this, frameTick, reduced, detail,
            working, target, contact, frameWave, frameGlint,
            if (passive) null else routeLight.weights, if (passive) null else routeLight.phases, framePreview)
    }

    private fun scene(bindings: RenderTargetBindings, site: Installation?, w: Int, h: Int,
                      yaw: Float, pitch: Float, zoom: Float, working: Boolean, target: Int,
                      reduced: Boolean, detail: Boolean, tone: Float, theme: Int) {
        // The draw owns its pose and projection. Neither RenderSystem matrix is replaced.
        val shader = RenderSystem.getShader()
        val tint = RenderSystem.getShaderColor().clone()
        val program = glGetInteger(GL_CURRENT_PROGRAM)
        val vao = glGetInteger(GL_VERTEX_ARRAY_BINDING)
        val array = glGetInteger(GL_ARRAY_BUFFER_BINDING)
        val samplerObjects = StarLifterPreviewSamples.hasSamplerObjects()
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
        for (i in units.lastIndex downTo 0) {
            shaderTextures[i] = RenderSystem.getShaderTexture(i)
            RenderSystem.activeTexture(GL_TEXTURE0 + i)
            units[i] = glGetInteger(GL_TEXTURE_BINDING_2D)
            if (samplerObjects) samplers[i] = glGetIntegeri(GL_SAMPLER_BINDING, i)
        }
        val atlas = Minecraft.getInstance().textureManager.getTexture(InventoryMenu.BLOCK_ATLAS)
        atlas.bind()
        val minFilter = glGetTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER)
        val magFilter = glGetTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER)
        try {
            if (samplerObjects) for (i in samplers.indices) if (samplers[i] != 0) glBindSampler(i, 0)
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
            if (!detail && frameDetail) MillenniumBloom.TERMINAL.close()
            if (!allocated || width != w || height != h) {
                if (allocated) {
                    bindings.retiring(this)
                    // A capture may leave the old preview bound. Don't restore a deleted texture
                    // name when the GL driver recycles it during this resize.
                    val colour = getColorTextureId()
                    val depthTexture = getDepthTextureId()
                    for (i in units.indices) {
                        if (units[i] == colour || units[i] == depthTexture) units[i] = 0
                        if (shaderTextures[i] == colour || shaderTextures[i] == depthTexture) shaderTextures[i] = 0
                    }
                }
                allocated = true
                resize(w, h, Minecraft.ON_OSX)
                setFilterMode(GL_LINEAR)
                setClearColor(.022f, .038f, .075f, 1f)
            }
            clear(Minecraft.ON_OSX)
            bindWrite(true)
            checkStatus()
            // skyTicks already stops on this preview's last visible phase in reduced motion.
            // Asking the sky for its canonical still instead would jump back to the first frame.
            MillenniumSky.draw(w, h, (model.x + .5f * model.width) / w, 1f - (model.y + .5f * model.height) / h,
                false, skyTicks, theme)
            if (site != null) {
                drawModel(site, yaw, pitch, zoom, working, target, reduced, detail, tone > 0f)
                if (tone > 0f) MillenniumSky.temper(tone)
            }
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
            RenderSystem.activeTexture(GL_TEXTURE0)
            // entitySolid configures the shared block atlas; preserve both its bookkeeping and custom filtering.
            atlas.bind()
            if (glGetTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER) != minFilter ||
                glGetTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER) != magFilter) {
                atlas.setFilter(magFilter == GL_LINEAR, minFilter != GL_LINEAR && minFilter != GL_NEAREST)
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, minFilter)
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, magFilter)
            }
            for (i in units.lastIndex downTo 0) {
                RenderSystem.setShaderTexture(i, shaderTextures[i])
                RenderSystem.activeTexture(GL_TEXTURE0 + i)
                RenderSystem.bindTexture(units[i])
                if (samplerObjects) glBindSampler(i, samplers[i])
            }
            BufferUploader.reset()
            GlStateManager._glBindVertexArray(vao)
            GlStateManager._glBindBuffer(GL_ARRAY_BUFFER, array)
            GlStateManager._glUseProgram(program)
        }
    }

    fun pick(mx: Double, my: Double): Int {
        if (framePickArea == null) return MillenniumOptics.UNAVAILABLE
        val site = synchronizedSite() ?: return MillenniumOptics.UNAVAILABLE
        // A replacement of the observed installation retires its previous depth.
        val area = framePickArea ?: return MillenniumOptics.UNAVAILABLE
        if (frameGrade != site.work().grade() || frameWorkTarget != site.work().target()) return MillenniumOptics.UNAVAILABLE
        if (!area.contains(mx, my) || frameBufferId < 0 || glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING) != 0 ||
            glGetInteger(GL_PACK_SKIP_PIXELS) != 0 || glGetInteger(GL_PACK_SKIP_ROWS) != 0 ||
            glGetBoolean(GL_PACK_SWAP_BYTES)) return MillenniumOptics.UNAVAILABLE
        val window = Minecraft.getInstance().window
        if (window.guiScaledWidth != guiWidth || window.guiScaledHeight != guiHeight ||
            window.width != presentedWidth || window.height != presentedHeight) return MillenniumOptics.UNAVAILABLE
        // The fixed optical centre does not define a hot zone. The usable canvas was checked
        // against the last rendered frame above; convert into the same full-frame texels the
        // blit sampled, even when that point lies outside the smaller projection anchor.
        val x = MillenniumOptics.pixel(mx, 0, guiWidth, viewport[2].toDouble() / guiWidth, width, false)
        val y = MillenniumOptics.pixel(my, 0, guiHeight, viewport[3].toDouble() / guiHeight, height, true)
        if (x !in 0 until width || y !in 0 until height) return MillenniumOptics.UNAVAILABLE
        // Unwritten on a rejected GL read: distinguish it from a valid clear-depth sample.
        val depth = floatArrayOf(Float.NaN)
        val original = glGetInteger(GL_READ_FRAMEBUFFER_BINDING)
        try {
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, frameBufferId)
            glReadPixels(x, y, 1, 1, GL_DEPTH_COMPONENT, GL_FLOAT, depth)
        } finally {
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, original)
        }
        if (depth[0] !in 0f..1f) return MillenniumOptics.UNAVAILABLE
        val hit = MillenniumOptics.part(inverse, x, y, width, height, depth[0], contact)
        if (!MillenniumOptics.built(hit, frameGrade)) return -1
        if (hit >= 0) {
            MillenniumOptics.rotor(hit, site.heading(), frameTick).transformInverse(contact, anchor).normalize()
            frameWave = -1f // a second click on the same shell still has a new physical origin
        }
        return hit
    }

    fun close() {
        failed = false
        observed.clear()
        retire()
    }

    private fun retire() {
        routeLight.pause()
        invalidate()
        frameAt = 0L
        nextFrame = 0L
        frameModelVisible = false
        frameGrade = 0
        frameWorkTarget = 0
        if (!allocated) return
        allocated = false
        MillenniumGlass.forget(this)
        RenderTargetBindings().use { bindings ->
            bindings.useUnitZero()
            bindings.retiring(this)
            try {
                MillenniumBloom.TERMINAL.close()
                destroyBuffers()
            } finally { bindings.forgetDeleted() }
        }
    }
}
