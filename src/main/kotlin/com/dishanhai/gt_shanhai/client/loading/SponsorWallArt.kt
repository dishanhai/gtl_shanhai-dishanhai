// Author: dishanhai
package com.dishanhai.gt_shanhai.client.loading

import com.dishanhai.gt_shanhai.client.gui.starlifter.StellarAtlasUpload
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.resources.ResourceLocation
import org.lwjgl.opengl.GL11
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.awt.image.DataBufferInt
import java.util.Random

/** Four registration passes, held on the same paper grain. No texture changes while turning pages. */
internal class SponsorWallArt : AutoCloseable {
    private val atlas = ResourceLocation("gt_shanhai", "dynamic/sponsor_letter")
    private var uploaded = false

    fun icon(g: GuiGraphics, index: Int, cx: Int, cy: Int, side: Int, clock: Long) {
        if (index in 0..3) draw(g, index * ICON, ICON, cx, cy, side, clock)
    }

    fun letter(g: GuiGraphics, cx: Int, cy: Int, side: Int, clock: Long) =
        draw(g, ICON * 4, LETTER, cx, cy, side, clock)

    private fun draw(g: GuiGraphics, y: Int, size: Int, cx: Int, cy: Int, side: Int, clock: Long) {
        if (side <= 0) return
        if (!uploaded) {
            val image = printSheet()
            StellarAtlasUpload.register(Minecraft.getInstance().textureManager, atlas, image.width,
                image.height, (image.raster.dataBuffer as DataBufferInt).data)
            uploaded = true
        }
        val frame = EXPOSURES[((clock.coerceAtLeast(0) / 155L) % EXPOSURES.size).toInt()]
        val blending = GL11.glIsEnabled(GL11.GL_BLEND)
        RenderSystem.enableBlend()
        RenderSystem.defaultBlendFunc()
        try {
            g.blit(atlas, cx - side / 2, cy - side / 2, side, side, (frame * LETTER).toFloat(), y.toFloat(),
                size, size, WIDTH, HEIGHT)
        } finally {
            if (!blending) RenderSystem.disableBlend()
        }
    }

    override fun close() {
        if (uploaded) Minecraft.getInstance().textureManager.release(atlas)
        uploaded = false
    }

    companion object {
        private const val ICON = 80
        private const val LETTER = 448
        private const val WIDTH = LETTER * 4
        private const val HEIGHT = LETTER + 4 * ICON
        private val EXPOSURES = intArrayOf(0, 0, 0, 1, 2, 3, 3, 2, 1, 0, 0, 0)
        private const val INK = 0x182236
        private const val PAPER = 0xffedbf
        private const val GOLD = 0xffb543
        private const val RED = 0xf26542
        private const val TEAL = 0x5ccdc6
        private const val BLUE = 0x216178

        internal fun printSheet(): BufferedImage {
            val sheet = BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB)
            for (frame in 0..3) for (index in 0..4) {
                val side = if (index == 4) LETTER else ICON
                val tile = sheet.getSubimage(frame * LETTER, index * ICON, side, side)
                val g = tile.createGraphics()
                try {
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                    g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
                    g.scale(side / 200.0, side / 200.0)
                    val press = Press(g, frame)
                    if (index == 4) press.stationery() else press.symbol(index)
                } finally {
                    g.dispose()
                }
            }
            return sheet
        }
    }

    private class Press(val g: Graphics2D, val frame: Int) {
        private fun path(vararg points: Int) = Path2D.Float().apply {
            moveTo(points[0].toFloat(), points[1].toFloat())
            for (i in 2 until points.size step 2) lineTo(points[i].toFloat(), points[i + 1].toFloat())
        }

        private fun fill(color: Int, vararg p: Int) {
            g.color = Color(color)
            g.fill(path(*p))
        }

        private fun pen(color: Int, width: Float, vararg p: Int) {
            g.color = Color(color)
            g.stroke = BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g.draw(path(*p))
        }

        private fun dot(color: Int, x: Int, y: Int, r: Int) {
            g.color = Color(color)
            g.fill(Ellipse2D.Double((x - r).toDouble(), (y - r).toDouble(), 2.0 * r, 2.0 * r))
        }

        private fun star(x: Int, y: Int, r: Int, color: Int = PAPER) {
            val d = (r / 4).coerceAtLeast(1)
            fill(color, x - 1, y - r, x + d, y - d, x + r, y - 1, x + d, y + d,
                x + 1, y + r, x - d, y + d, x - r, y + 1, x - d, y - d)
        }

        // At menu size the black key plate stays still, only the coloured impressions move.
        fun symbol(index: Int) {
            val slip = frame * 2
            when (index) {
                0 -> {
                    pen(TEAL, 12f, 47, 99, 24, 120, 13, 138, 19, 149, 46, 152, 90, 135,
                        136, 108, 178, 73, 185, 54, 173, 48, 140, 52)
                    star(94, 91, 80, PAPER)
                    star(93 + slip, 89, 59, GOLD)
                    fill(RED, 94, 90, 139, 89, 107, 104, 95, 140)
                    star(162, 154, 22 + slip)
                }
                1 -> {
                    fill(PAPER, 12, 45, 51, 37, 96, 56, 138, 33, 182, 32, 190, 148, 141, 150,
                        100, 170, 53, 155, 13, 157)
                    fill(TEAL, 21, 65, 56, 62, 92, 76, 95, 149, 55, 136, 20, 141)
                    fill(GOLD, 105, 72, 138, 54, 173, 52, 176, 134, 135, 134, 106, 147)
                    pen(INK, 8f, 98, 58, 101, 154)
                    for (i in 0..2) pen(INK, 6f, 34, 80 + 18*i, 54, 79 + 18*i, 78, 87 + 18*i)
                    star(141, 96, 30 + slip, INK)
                    fill(RED, 141, 36, 158, 34, 162, 81 + slip, 152, 73, 143, 84)
                }
                2 -> {
                    dot(PAPER, 102, 104, 79)
                    dot(TEAL, 105 + slip, 105, 66)
                    dot(INK, 102, 104, 53)
                    pen(PAPER, 11f, 101, 64, 102, 105, 130, 119 - slip)
                    dot(GOLD, 101, 105, 10)
                    fill(RED, 6, 46, 67, 59, 54, 5)
                    pen(GOLD, 9f, 22, 99, 19, 117, 32, 148, 57, 169)
                }
                else -> {
                    fill(GOLD, 12, 65, 101, 14, 184, 64, 190, 152, 17, 163)
                    fill(PAPER, 22, 68, 99, 31, 177, 65, 107, 125)
                    pen(INK, 8f, 16, 72, 99, 126, 183, 67)
                    pen(INK, 7f, 31, 148, 78, 111, 121, 108, 179, 144)
                    dot(RED, 101 + slip, 116, 31)
                    star(102, 116, 21)
                }
            }
        }

        fun stationery() {
            val random = Random(371L)
            val slip = if (frame == 1 || frame == 2) 1 else 0
            dot(BLUE, 98, 102, 81)
            dot(INK, 94 + slip, 103, 78)
            repeat(96) {
                val x = random.nextInt(148) + 21
                val y = random.nextInt(114) + 21
                if ((x-95)*(x-95) + (y-101)*(y-101) < 5400)
                    pen(if (it % 3 == 0) TEAL else PAPER, .7f, x, y, x + 1, y)
            }
            dot(PAPER, 51, 57, 15)
            dot(INK, 57, 52, 15)
            fill(BLUE, 17, 98, 37, 80, 48, 92, 72, 74, 89, 90, 116, 81, 141, 90, 164, 73, 174, 104, 108, 143, 26, 137)
            fill(TEAL, 17, 98, 37, 80, 32, 93, 39, 90, 25, 104)
            for (i in 0..9) pen(INK, 1.2f, 24 + i*2, 99 + i, 36 + i*2, 88 + i)
            val mx = 87 - frame*4
            val my = 43 + frame*2
            fill(RED, mx, my, 134, 19, 168, 11, 129, 26, mx + 3, my + 4)
            pen(GOLD, 2.3f, mx, my, 114, 27, 139, 18, 172, 8)
            pen(PAPER, 1f, mx + 13, my + 1, 133, 29, 151, 23)
            star(mx, my, 13 + frame, GOLD)
            star(mx, my, 8)
            star(20, 67, 9 - frame)
            star(136, 53, 6 + frame, TEAL)
            star(168, 43, 8, GOLD)
            star(183, 114, 11 - frame)
            star(25, 161, 6 + frame, GOLD)
            // Folded envelope and warm reflected light behind the stationery.
            fill(INK, 25, 112, 75, 52, 159, 88, 167, 165, 47, 184)
            fill(RED, 24, 111, 73, 51, 157, 86, 165, 163, 46, 181)
            pen(GOLD, 2.5f, 27, 108, 73, 50, 156, 86)
            fill(INK, 31, 111, 75, 56, 147, 88, 91, 152)
            g.rotate(-.144, 90.0, 114.0)
            fill(PAPER, 45, 68, 79, 68, 129, 66, 138, 77, 137, 166, 45, 167)
            pen(INK, 1.9f, 46, 128, 45, 68, 86, 68, 129, 66, 139, 77, 137, 116)
            fill(GOLD, 127, 67, 126, 79, 139, 77)
            pen(INK, 1.2f, 127, 69, 126, 79, 137, 78)
            for (i in 0..4) pen(RED, .8f, 50, 74 + 3*i, 56, 70 + 3*i)
            star(86, 82, 9, RED)
            pen(BLUE, 1.6f, 61, 82, 74, 81)
            pen(BLUE, 1.6f, 98, 82, 114, 81)
            for (i in 0..3) {
                val y = 95 + 7*i
                pen(INK, 1.5f, 56, y, 62, y-1, 64, y+1, 69, y-1, 76, y, 81, y-2, 86, y, 95, y-1)
                pen(INK, 1.3f, 99, y, 106, y-1, 112, y, 124-i*3, y-1)
            }
            g.rotate(.144, 90.0, 114.0)
            fill(GOLD, 25, 110, 92, 139, 157, 87, 165, 164, 46, 181)
            fill(RED, 28, 114, 93, 141, 157, 91, 159, 100, 95, 151, 30, 122)
            pen(INK, 2f, 27, 110, 94, 139, 157, 87)
            fill(0xffcc75, 47, 179, 89, 130, 96, 127, 163, 163)
            pen(INK, 1.6f, 48, 177, 89, 130, 95, 128, 162, 162)
            pen(PAPER, 1.7f, 52, 175, 89, 133, 95, 131, 148, 159)
            for (i in 0..10) pen(RED, 1f, 69 + 5*i, 174 - i, 73 + 5*i, 170 - i)
            dot(INK, 95, 142, 15)
            dot(RED, 94 + slip, 140, 15)
            dot(0xb83630, 94, 140, 11)
            star(94, 140, 9)
            pen(PAPER, 1f, 81, 139, 83, 134, 88, 129)
            // Lacquered fountain pen, brass clip and a split nib pointing back at the seal.
            g.rotate(.57, 147.0, 106.0)
            fill(INK, 137, 51, 141, 45, 151, 45, 156, 52, 154, 134, 150, 146, 147, 164, 139, 145, 138, 128)
            fill(TEAL, 139, 52, 143, 47, 152, 48, 153, 82, 152, 128, 140, 129)
            fill(BLUE, 145 + slip, 50, 152, 48, 152, 128, 147, 130)
            fill(GOLD, 137, 78, 155, 78, 155, 84, 137, 85)
            pen(INK, 1.4f, 138, 78, 155, 78)
            pen(INK, 1.5f, 137, 85, 155, 84)
            pen(PAPER, 1.2f, 141, 57, 142, 73)
            pen(GOLD, 2f, 151, 53, 147, 55, 147, 71)
            dot(GOLD, 147, 71, 2)
            for (i in 0..8) pen(INK, 1f, 147, 92 + i*4, 152, 87 + i*4)
            fill(GOLD, 140, 133, 152, 132, 152, 138, 140, 139)
            fill(PAPER, 141, 143, 151, 142, 147, 160)
            pen(INK, 1.1f, 146, 149, 147, 162)
            dot(INK, 146, 148, 2)
            g.rotate(-.57, 147.0, 106.0)
            pen(TEAL, 1.6f, 40, 188, 67, 184, 104, 181, 141, 174, 177, 173)
            pen(GOLD, 1.4f, 74, 190, 110, 187, 125, 183)
            // Flecks only on printed areas. The same seed keeps the grain from flickering.
            g.composite = java.awt.AlphaComposite.SrcAtop.derive(.24f)
            repeat(1150) {
                val x = random.nextInt(182) + 9
                val y = random.nextInt(182) + 9
                pen(if (it % 2 == 0) PAPER else INK, .65f, x, y, x + 1, y)
            }
        }
    }
}
