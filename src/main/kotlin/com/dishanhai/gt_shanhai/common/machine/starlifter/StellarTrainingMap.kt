package com.dishanhai.gt_shanhai.common.machine.starlifter

import net.minecraft.client.gui.GuiGraphics
import net.minecraft.core.BlockPos
import org.joml.Vector3f
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The engineering locator and the production preview share the same ring geometry and origin. */
internal object StellarTrainingMap {
    private const val STEPS = 48
    private val rings by lazy {
        StarLifterGeometry.RINGS.map { ring ->
            val rotation = ring.orientation(0.0)
            (0..STEPS).map { i ->
                val phi = 2 * PI * i / STEPS
                rotation.transform(Vector3f((ring.radius() * cos(phi)).toFloat(), 0f, (ring.radius() * sin(phi)).toFloat()))
            }
        }
    }

    fun draw(g: GuiGraphics, area: ResearchArea, ring: Int, center: BlockPos, fault: BlockPos?, working: Boolean) {
        val scale = minOf(area.width, area.height) * .35
        val cx = area.cx
        val cy = area.cy
        val ink = ResearchInk(g)
        g.fill(area.left.toInt(), area.top.toInt(), area.right.toInt(), area.bottom.toInt(), 0xe5101e2c.toInt())
        fun x(px: Double, pz: Double) = cx + (px - .4 * pz) * scale
        fun y(py: Double, pz: Double) = cy + (-.83 * py + .53 * pz) * scale
        for ((index, points) in rings.withIndex()) {
            val color = if (ring == index) 0xff8cd5e2.toInt() else 0xff4d6c80.toInt()
            for (i in 0 until points.lastIndex) {
                val a = points[i]
                val b = points[i + 1]
                ink.line(x(a.x.toDouble(), a.z.toDouble()), y(a.y.toDouble(), a.z.toDouble()),
                    x(b.x.toDouble(), b.z.toDouble()), y(b.y.toDouble(), b.z.toDouble()), color, if (ring == index) 1.4 else .7)
            }
        }
        ink.mark(cx, cy, 2.5, if (working) 0xfff4cf82.toInt() else 0xff73899c.toInt())
        val radius = StarLifterGeometry.DEFAULT_RADIUS.toDouble()
        fun mark(pos: BlockPos, size: Double, color: Int) {
            ink.mark(x(pos.x / radius, pos.z / radius), y(pos.y / radius, pos.z / radius), size, color)
        }
        mark(center, 2.3, 0xff8cd5e2.toInt())
        fault?.let { mark(it, 3.0, 0xffffae83.toInt()) }
    }
}
