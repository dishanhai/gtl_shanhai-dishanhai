package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.mojang.blaze3d.systems.RenderSystem
import it.unimi.dsi.fastutil.longs.LongArrayList
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.Tesselator
import com.mojang.blaze3d.vertex.VertexFormat
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.GameRenderer
import net.minecraft.client.renderer.texture.TextureAtlas
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.nbt.CompoundTag
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** Editable sections of the production template. Picking and drawing share the same camera. */
internal class StellarTrainingViewport {
    private data class Basis(val right: Vec3, val down: Vec3, val depth: Vec3)
    private data class Face(val normal: Vec3, val corners: List<Vec3>, val light: Double)
    private data class Quad(val pos: BlockPos, val face: StellarTrainingMaterials.Face,
                            val depth: Double, val ghost: Boolean)
    private data class Section(val center: BlockPos, val sector: Int, val cells: LongArrayList)

    var center = BlockPos.ZERO
        private set
    var ring = 0
        private set
    var region = 0
        private set
    val regionCount get() = sections[ring].size
    val sector get() = sections[ring].getOrNull(region)?.sector
    var ghosts = true
    var slice = false
    var sliceAxis = Direction.Axis.Y
        private set
    var sliceDepth = 0
        private set
    var perspective = false
    var exploded = false
    private var lastSliceAxis = sliceAxis
    private var lastSliceDepth = sliceDepth
    private var lastExploded = exploded
    private var lastRevealGhosts = true
    private var transitionStart = 0L
    private var renderedZoom = 1.0
    private var renderedExplosion = 0.0
    val selection = linkedSetOf<BlockPos>()
    private var section = emptyList<BlockPos>()
    private var drawn = emptyList<BlockPos>()
    private var quads = emptyList<Quad>()
    val materials = StellarTrainingMaterials()
    private var area: ResearchArea? = null
    private var yaw = .66
    private var tilt = .54
    private var zoom = 1.0
    private var panX = 0.0
    private var panY = 0.0
    private var basis = basis()
    private var lastBasis: Basis? = null
    private var lastStructure: StellarTrainingStructure? = null
    private var lastRevision = -1L
    private var lastSlice = false
    private var lastGhosts = false
    private var lastSection: List<BlockPos>? = null
    private var start: Pair<Double, Double>? = null
    private var startCamera: Camera? = null
    private var dragX = 0.0
    private var dragY = 0.0

    private data class Camera(val yaw: Double, val tilt: Double, val panX: Double, val panY: Double)

    fun reset(structure: StellarTrainingStructure) {
        yaw = .66
        tilt = .54
        zoom = 1.0
        ghosts = true
        slice = false
        perspective = false
        exploded = false
        sliceAxis = Direction.Axis.Y
        sliceDepth = 0
        showRing(structure, 0)
    }

    fun showRing(structure: StellarTrainingStructure, index: Int) {
        ring = index
        val group = sections[index]
        val anchor = if (index == FIXTURES) structure.componentSite('~') else structure.worksite(index)
        val closest = anchor?.let { point -> group.indices.minByOrNull { group[it].center.distManhattan(point) } } ?: 0
        openRegion(closest)
    }

    fun moveRegion(amount: Int) {
        val count = regionCount
        if (count == 0) return
        openRegion(Math.floorMod(region.coerceAtLeast(0) + amount, count))
    }

    private fun openRegion(index: Int) {
        val group = sections[ring]
        val next = group.getOrNull(index) ?: return
        cancel()
        region = index
        center = next.center
        section = List(next.cells.size) { BlockPos.of(next.cells.getLong(it)) }
        selection.clear()
        panX = 0.0
        panY = 0.0
        sliceDepth = 0
    }

    fun show(structure: StellarTrainingStructure, pos: BlockPos) {
        cancel()
        region = -1
        center = pos
        section = structure.section(center, 4)
        selection.clear()
        panX = 0.0
        panY = 0.0
        sliceDepth = 0
    }

    fun save() = CompoundTag().apply {
        putLong("center", center.asLong())
        putInt("ring", ring)
        putInt("region", region)
        putDouble("yaw", yaw)
        putDouble("tilt", tilt)
        putDouble("zoom", zoom)
        putDouble("panX", panX)
        putDouble("panY", panY)
        putBoolean("ghosts", ghosts)
        putBoolean("slice", slice)
        putInt("sliceAxis", sliceAxis.ordinal)
        putInt("sliceDepth", sliceDepth)
        putBoolean("perspective", perspective)
        putBoolean("exploded", exploded)
        putLongArray("selection", selection.map(BlockPos::asLong))
    }

    fun restore(structure: StellarTrainingStructure, view: CompoundTag) {
        showRing(structure, view.getInt("ring").coerceIn(0, FIXTURES))
        val savedCenter = BlockPos.of(view.getLong("center"))
        if (view.contains("region") && view.getInt("region") >= 0) {
            openRegion(view.getInt("region"))
            if (view.contains("center") && savedCenter.x == center.x && savedCenter.z == center.z &&
                kotlin.math.abs(savedCenter.y - center.y) <= SECTION_WIDTH) center = savedCenter
        } else if (structure.target(savedCenter) != null) {
            show(structure, savedCenter)
        }
        yaw = view.getDouble("yaw").takeIf(Double::isFinite) ?: .66
        tilt = view.getDouble("tilt").takeIf(Double::isFinite)?.coerceIn(-1.45, 1.45) ?: .54
        zoom = view.getDouble("zoom").takeIf(Double::isFinite)?.coerceIn(.55, 5.0) ?: 1.0
        panX = view.getDouble("panX").takeIf(Double::isFinite)?.coerceIn(-4096.0, 4096.0) ?: 0.0
        panY = view.getDouble("panY").takeIf(Double::isFinite)?.coerceIn(-4096.0, 4096.0) ?: 0.0
        ghosts = view.getBoolean("ghosts")
        slice = view.getBoolean("slice")
        sliceAxis = if (view.contains("sliceAxis"))
            Direction.Axis.values()[view.getInt("sliceAxis").coerceIn(0, 2)] else Direction.Axis.Y
        sliceDepth = view.getInt("sliceDepth").coerceIn(-7, 7)
        perspective = view.getBoolean("perspective")
        exploded = view.getBoolean("exploded")
        selection.addAll(view.getLongArray("selection").take(729).map(BlockPos::of).filter { it in section })
    }

    fun focusFault(structure: StellarTrainingStructure, pos: BlockPos) {
        showRing(structure, ringFor(pos))
        show(structure, pos)
        ghosts = true
        slice = true
        sliceAxis = Direction.Axis.Y
        tilt = 1.45
    }

    fun ringFor(pos: BlockPos): Int {
        val slot = StarLifterMaterialLayout.positions().get(pos.asLong())
        return if (slot >= StarLifterMaterialLayout.FIXED_START) FIXTURES
            else slot / (StarLifterMaterialLayout.RING_SURFACES * StarLifterMaterialLayout.SECTORS)
    }

    fun regionFor(pos: BlockPos): Int =
        sections[ringFor(pos)].indexOfFirst { it.cells.contains(pos.asLong()) }

    fun openRegionFor(pos: BlockPos): Boolean {
        if (ring != ringFor(pos)) return false
        val index = regionFor(pos)
        if (index < 0) return false
        openRegion(index)
        // Expose the target's own plane before the learner moves closer.
        center = BlockPos(center.x, pos.y, center.z)
        slice = true
        sliceAxis = Direction.Axis.Y
        tilt = 1.45
        return true
    }

    fun transition(now: Long) { transitionStart = now }

    fun resetCamera() {
        yaw = .66
        tilt = if (slice && sliceAxis == Direction.Axis.Y) 1.45 else .54
        panX = 0.0
        panY = 0.0
        zoom = 1.0
    }

    fun cycleSectionAxis() {
        val axes = Direction.Axis.values()
        sliceAxis = axes[(sliceAxis.ordinal + 1) % axes.size]
        sliceDepth = 0
    }

    fun moveSection(delta: Int) { sliceDepth = (sliceDepth + delta).coerceIn(-7, 7) }

    private fun level(pos: BlockPos) = sliceAxis.choose(pos.x, pos.y, pos.z)
    fun sectionLevel() = level(center) + sliceDepth

    fun screenPoint(pos: BlockPos): org.joml.Vector2d? {
        val bounds = area ?: return null
        val center = local(pos)
        for (offset in PICK_POINTS) {
            val point = center.add(offset)
            val x = bounds.cx + panX + point.dot(basis.right) * projectedScale(bounds, point.dot(basis.depth))
            val y = bounds.cy + panY + point.dot(basis.down) * projectedScale(bounds, point.dot(basis.depth))
            if (pick(x, y, bounds) == pos) return org.joml.Vector2d(x, y)
        }
        return null
    }

    fun componentBounds(pos: BlockPos, checkOcclusion: Boolean = true): ResearchArea? {
        val bounds = area ?: return null
        if (checkOcclusion && screenPoint(pos) == null) return null
        val cells = FACES.flatMap(Face::corners).map { local(pos).add(it) }
        val xs = cells.map { bounds.cx + panX + it.dot(basis.right) * projectedScale(bounds, it.dot(basis.depth)) }
        val ys = cells.map { bounds.cy + panY + it.dot(basis.down) * projectedScale(bounds, it.dot(basis.depth)) }
        return ResearchArea(maxOf(xs.min(), bounds.left), maxOf(ys.min(), bounds.top),
            minOf(xs.max(), bounds.right), minOf(ys.max(), bounds.bottom))
    }

    fun positionAt(x: Double, y: Double): BlockPos? = area?.takeIf { it.contains(x, y) }?.let { pick(x, y, it) }

    fun selectAll(structure: StellarTrainingStructure) {
        selection.clear()
        selection.addAll(section.filter { structure.target(it)?.symbol != '~' && (!slice || level(it) == sectionLevel()) })
    }

    fun draw(g: GuiGraphics, bounds: ResearchArea, structure: StellarTrainingStructure, mx: Int, my: Int, locate: Boolean,
             previewAt: BlockPos? = null, previewPart: StellarTrainingStructure.Part? = null,
             now: Long = 0, reduced: Boolean = true, revealGhosts: Boolean = true,
             installed: BlockPos? = null, installation: Double = 1.0) {
        area = bounds
        if (bounds.width < 8 || bounds.height < 8) return
        g.fill(bounds.left.toInt(), bounds.top.toInt(), bounds.right.toInt(), bounds.bottom.toInt(), 0xff0b1724.toInt())
        for (x in bounds.left.toInt() + 8 until bounds.right.toInt() step 16)
            g.fill(x, bounds.top.toInt(), x + 1, bounds.bottom.toInt(), 0xff142535.toInt())
        for (y in bounds.top.toInt() + 8 until bounds.bottom.toInt() step 16)
            g.fill(bounds.left.toInt(), y, bounds.right.toInt(), y + 1, 0xff142535.toInt())
        basis = basis()
        val progress = if (reduced || transitionStart == 0L) 1.0 else ((now - transitionStart) / 420.0).coerceIn(0.0, 1.0)
        val ease = progress * progress * (3 - 2 * progress)
        renderedZoom = zoom * (.75 + .25 * ease)
        val previousExplosion = renderedExplosion
        renderedExplosion = if (exploded) ease else 0.0
        val changed = lastStructure !== structure || lastRevision != structure.revision || lastSection !== section ||
            lastSlice != slice || lastGhosts != ghosts || lastSliceAxis != sliceAxis || lastSliceDepth != sliceDepth ||
            lastRevealGhosts != revealGhosts
        if (changed) {
            drawn = section.filter { (!slice || level(it) == sectionLevel()) && (ghosts || structure.actual(it) != null) }
            lastStructure = structure
            lastRevision = structure.revision
            lastSection = section
            lastSlice = slice
            lastGhosts = ghosts
            lastSliceAxis = sliceAxis
            lastSliceDepth = sliceDepth
            lastRevealGhosts = revealGhosts
        }
        if (changed || basis != lastBasis || lastExploded != exploded || previousExplosion != renderedExplosion) {
            lastBasis = basis
            lastExploded = exploded
            quads = drawn.flatMap { pos ->
                val actual = structure.actual(pos)
                val part = actual ?: if (revealGhosts) structure.target(pos) else NEUTRAL_GHOST
                if (part == null) emptyList() else projectFaces(pos, part, actual == null)
            }.sortedBy(Quad::depth)
        }
        if (quads.isEmpty()) return
        val highlight = pick(mx.toDouble(), my.toDouble(), bounds)
        val matrix = g.pose().last().pose()
        val pixelCenterX = bounds.cx + panX
        val pixelCenterY = bounds.cy + panY
        val buffer = Tesselator.getInstance().builder
        val profile = StarLifterProfile.begin("TrainingConstruction", true)
        g.enableScissor(bounds.left.toInt(), bounds.top.toInt(), bounds.right.toInt(), bounds.bottom.toInt())
        try {
            g.flush()
            RenderSystem.enableBlend()
            RenderSystem.defaultBlendFunc()
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader)
            RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS)
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR)
            var vertices = 0
            fun render(quad: Quad, alpha: Int, rise: Double = 0.0) {
                val (pos, face) = quad
                val origin = local(pos)
                for ((point, u, v) in face.corners) {
                    val scale = projectedScale(bounds, origin.dot(basis.depth) + point.dot(basis.depth))
                    val x = (pixelCenterX + (origin.dot(basis.right) + point.dot(basis.right)) * scale).toFloat()
                    val y = (pixelCenterY + (origin.dot(basis.down) + point.dot(basis.down) - rise) * scale).toFloat()
                    val light = (face.light * 255).toInt()
                    buffer.vertex(matrix, x, y, 0f).uv(u, v).color(light, light, light, alpha).endVertex()
                }
                vertices += face.corners.size
            }
            quads.forEach { if (it.pos != installed || installation >= 1.0) render(it, if (it.ghost) 98 else 255) }
            if (installed != null && installation < 1.0) {
                quads.filter { it.pos == installed }.forEach { render(it, 236, (1.0 - installation) * 1.5) }
            }
            if (previewAt != null && previewPart != null && screenPoint(previewAt) != null)
                projectFaces(previewAt, previewPart, true).sortedBy(Quad::depth).forEach { render(it, 132) }
            Tesselator.getInstance().end()
            StarLifterProfile.draw(profile, 1, vertices, vertices * DefaultVertexFormat.POSITION_TEX_COLOR.vertexSize)
            val marked = if (locate) structure.faults.filter { it in drawn } + selection.toList().takeLast(24)
                else selection.toList().takeLast(24)
            for (pos in marked + listOfNotNull(highlight)) {
                val box = componentBounds(pos, pos !in selection || selection.size == 1) ?: continue
                val color = when {
                    pos in selection -> 0xff7fe3d5.toInt()
                    pos == highlight -> 0xffe6d39f.toInt()
                    else -> 0xffffa476.toInt()
                }
                g.renderOutline(box.left.toInt(), box.top.toInt(), box.width.toInt().coerceAtLeast(1),
                    box.height.toInt().coerceAtLeast(1), color)
            }
        } finally {
            RenderSystem.disableBlend()
            g.disableScissor()
            profile?.close()
        }
    }

    private fun projectFaces(pos: BlockPos, part: StellarTrainingStructure.Part, ghost: Boolean): List<Quad> {
        val origin = local(pos)
        return materials.faces(part).filter { it.normal.dot(basis.depth) > 0 }.map { face ->
            val depth = face.corners.sumOf { it.point.dot(basis.depth) } / 4
            Quad(pos, face, origin.dot(basis.depth) + depth, ghost)
        }
    }

    fun press(x: Double, y: Double, button: Int): Boolean {
        if (button !in 0..2 || area?.contains(x, y) != true) return false
        start = x to y
        startCamera = Camera(yaw, tilt, panX, panY)
        dragX = 0.0
        dragY = 0.0
        return true
    }

    fun drag(button: Int, dx: Double, dy: Double) {
        if (start == null) return
        dragX += dx
        dragY += dy
        if (button == 0) {
            yaw += dx * .028
            tilt = (tilt + dy * .018).coerceIn(-1.45, 1.45)
        } else if (button == 2) {
            panX += dx
            panY += dy
        }
    }

    fun release(x: Double, y: Double, button: Int, additive: Boolean): BlockPos? {
        val begin = start ?: return null
        start = null
        startCamera = null
        val bounds = area?.takeIf { it.contains(x, y) } ?: return null
        if (button == 1 && (kotlin.math.abs(dragX) > 3 || kotlin.math.abs(dragY) > 3)) {
            if (!additive) selection.clear()
            val area = ResearchArea(minOf(begin.first, x), minOf(begin.second, y), maxOf(begin.first, x), maxOf(begin.second, y))
            selection.addAll(drawn.filter { pos ->
                val local = local(pos)
                val scale = projectedScale(bounds, local.dot(basis.depth))
                area.contains(bounds.cx + panX + local.dot(basis.right) * scale,
                    bounds.cy + panY + local.dot(basis.down) * scale)
            })
            return selection.lastOrNull()
        }
        if (button != 0 || kotlin.math.abs(dragX) > 3 || kotlin.math.abs(dragY) > 3) return null
        val hit = pick(x, y, bounds) ?: return null
        if (!additive) selection.clear()
        if (!selection.add(hit) && additive) selection.remove(hit)
        return hit
    }

    fun cancel(): Boolean {
        val previous = startCamera ?: return false
        start = null
        startCamera = null
        yaw = previous.yaw
        tilt = previous.tilt
        panX = previous.panX
        panY = previous.panY
        return true
    }

    fun wheel(x: Double, y: Double, amount: Double): Boolean {
        val bounds = area?.takeIf { it.contains(x, y) } ?: return false
        val previous = zoom
        zoom = (zoom * exp(amount * .16)).coerceIn(.55, 5.0)
        val ratio = zoom / previous
        panX = x - bounds.cx - (x - bounds.cx - panX) * ratio
        panY = y - bounds.cy - (y - bounds.cy - panY) * ratio
        return zoom != previous
    }

    private fun pick(x: Double, y: Double, bounds: ResearchArea): BlockPos? {
        if (!bounds.contains(x, y)) return null
        val plane = basis.right.scale((x - bounds.cx - panX) / scale(bounds))
            .add(basis.down.scale((y - bounds.cy - panY) / scale(bounds)))
        val near = if (perspective) basis.depth.scale(24.0) else plane.add(basis.depth.scale(24.0))
        val far = if (perspective) plane.scale(2.0).subtract(basis.depth.scale(24.0))
            else plane.subtract(basis.depth.scale(24.0))
        return drawn.asSequence().mapNotNull { pos ->
            val c = local(pos)
            val hit = AABB(c.x - .5, c.y - .5, c.z - .5, c.x + .5, c.y + .5, c.z + .5).clip(near, far)
            if (hit.isPresent) pos to near.distanceToSqr(hit.get()) else null
        }.minByOrNull { it.second }?.first
    }

    private fun basis() = Basis(Vec3(cos(yaw), 0.0, -sin(yaw)),
        Vec3(sin(yaw) * sin(tilt), -cos(tilt), cos(yaw) * sin(tilt)),
        Vec3(sin(yaw) * cos(tilt), sin(tilt), cos(yaw) * cos(tilt)))

    private fun local(pos: BlockPos): Vec3 {
        val spread = 1 + renderedExplosion * .65
        return Vec3((pos.x - center.x) * spread, (pos.y - center.y) * spread, (pos.z - center.z) * spread)
    }

    private fun scale(bounds: ResearchArea) = minOf(bounds.width, bounds.height) * renderedZoom / 13
    private fun projectedScale(bounds: ResearchArea, depth: Double) =
        if (perspective) scale(bounds) * 24 / (24 - depth).coerceAtLeast(8.0) else scale(bounds)
    companion object {
        val FIXTURES = StarLifterGeometry.RINGS.size
        private const val SECTION_WIDTH = 8
        private val NEUTRAL_GHOST = StellarTrainingStructure.Part('B', 1)

        // Every template cell belongs to one cached section. The material atlas supplies the
        // ring/sector address and the Cartesian section keeps geometry uploads bounded.
        private val sections by lazy {
            val groups = Array(FIXTURES + 1) { linkedMapOf<Long, Section>() }
            val entries = StarLifterMaterialLayout.positions().long2IntEntrySet().fastIterator()
            val span = StarLifterMaterialLayout.RING_SURFACES * StarLifterMaterialLayout.SECTORS
            while (entries.hasNext()) {
                val entry = entries.next()
                val address = entry.longKey
                val slot = entry.intValue
                val fixed = slot >= StarLifterMaterialLayout.FIXED_START
                val ring = if (fixed) FIXTURES else slot / span
                val sector = if (fixed) 0 else slot % StarLifterMaterialLayout.SECTORS
                val x = Math.floorDiv(BlockPos.getX(address), SECTION_WIDTH)
                val y = Math.floorDiv(BlockPos.getY(address), SECTION_WIDTH)
                val z = Math.floorDiv(BlockPos.getZ(address), SECTION_WIDTH)
                val key = BlockPos.asLong(x, y, z)
                val section = groups[ring].getOrPut(key) {
                    val middle = SECTION_WIDTH / 2 - 1
                    Section(BlockPos(x * SECTION_WIDTH + middle, y * SECTION_WIDTH + middle,
                        z * SECTION_WIDTH + middle), sector, LongArrayList())
                }
                section.cells.add(address)
            }
            groups.map { group ->
                group.values.sortedWith(compareBy(Section::sector).thenBy { it.center.y }
                    .thenBy { it.center.x }.thenBy { it.center.z })
            }
        }

        private fun face(x: Int, y: Int, z: Int, light: Double): Face {
            val normal = Vec3(x.toDouble(), y.toDouble(), z.toDouble())
            val origin = normal.scale(.5)
            val u = Vec3(if (x == 0) 1.0 else 0.0, 0.0, if (x == 0) 0.0 else 1.0).scale(.48)
            val v = normal.cross(u)
            return Face(normal, listOf(origin.subtract(u).subtract(v), origin.add(u).subtract(v),
                origin.add(u).add(v), origin.subtract(u).add(v)), light)
        }
        private val PICK_POINTS = listOf(Vec3.ZERO, Vec3(.3, 0.0, .3), Vec3(-.3, 0.0, -.3),
            Vec3(-.3, 0.0, .3), Vec3(.3, 0.0, -.3))
        private val FACES = listOf(face(1, 0, 0, .78), face(-1, 0, 0, .78), face(0, 1, 0, 1.0),
            face(0, -1, 0, .62), face(0, 0, 1, .88), face(0, 0, -1, .88))
    }
}

