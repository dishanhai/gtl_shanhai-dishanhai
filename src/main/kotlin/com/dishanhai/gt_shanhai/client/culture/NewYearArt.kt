package com.dishanhai.gt_shanhai.client.culture

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.gui.terminal.AnnouncementTypeface
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.BufferBuilder
import com.mojang.blaze3d.vertex.BufferUploader
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.Tesselator
import com.mojang.blaze3d.vertex.VertexFormat
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.GameRenderer
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import org.joml.Matrix4f
import org.lwjgl.opengl.GL11
import kotlin.math.*

internal fun smooth(a: Float, b: Float, t: Float): Float {
    val x = ((t - a) / (b - a)).coerceIn(0f, 1f)
    return x * x * (3 - 2 * x)
}

/** Both atlases use the same 680 x 440 coordinates. The upper 330 units are the paper. */
internal object NewYearArt {
    private val night = ResourceLocation.fromNamespaceAndPath(GTDishanhaiMod.MOD_ID, "textures/gui/new_year/eve.png")
    private val morning = ResourceLocation.fromNamespaceAndPath(GTDishanhaiMod.MOD_ID, "textures/gui/new_year/day.png")
    private val bursts = Fireworks()

    fun popBetween(from: Long, to: Long) = bursts.popBetween(from, to)

    fun draw(g: GuiGraphics, elapsed: Long, turn: Float, day: Boolean, bridge: Boolean, reduced: Boolean) {
        val t = if (!reduced) elapsed / 1000f else if (day) 22.92f else 7.91f
        val phase = if (reduced) 0f else turn
        val time = if (t < 23.2f) t else {
            val u = min(1f, (t - 23.2f) / 1.8f)
            23.2f + 1.8f * (u - .5f * u * u)
        }
        val scale = min((g.guiWidth() - 16) / 680f, (g.guiHeight() * .5f - 54f) / 330f)
        if (scale <= 0) return
        val stack = g.pose()
        g.flush()
        stack.pushPose()
        val prior = RenderSystem.getShader()
        val texture = RenderSystem.getShaderTexture(0)
        val cull = GL11.glIsEnabled(GL11.GL_CULL_FACE)
        val blend = GL11.glIsEnabled(GL11.GL_BLEND)
        try {
            stack.translate((g.guiWidth() - 680 * scale) * .5f, g.guiHeight() * .5f + 9f, 600f)
            stack.scale(scale, scale, 1f)
            RenderSystem.enableBlend()
            RenderSystem.defaultBlendFunc()
            RenderSystem.disableCull()
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader)
            val canvas = Paper(stack.last().pose(), phase)
            val crossing = bridge && phase > 0 && phase < 1
            if (crossing) {
                canvas.page(morning, true, time, bursts, false, under = true)
                canvas.page(night, false, time, bursts, true)
            } else canvas.page(if (day) morning else night, day, time, bursts, false)
            lettering(g, day, t, reduced)
            g.flush()
        } finally {
            RenderSystem.setShaderTexture(0, texture)
            RenderSystem.setShader { prior }
            if (cull) RenderSystem.enableCull()
            if (!blend) RenderSystem.disableBlend()
            stack.popPose()
        }
    }

    private fun lettering(g: GuiGraphics, day: Boolean, t: Float, reduced: Boolean) {
        val key = if (day) "gt_shanhai.new_year.day" else "gt_shanhai.new_year.eve"
        val font = Minecraft.getInstance().font
        val date = if (day) 0xa34428 else 0xd97757
        val text = if (day) 0x4f4b43 else 0xdcd8cd
        fun alpha(i: Int): Float = when {
            reduced -> 1f
            t < 12f -> 1 - smooth(10.54f + i * .095f, 11.48f + i * .065f, t)
            else -> smooth(13.04f + i * .15f, 13.9f + i * .26f, t)
        }
        fun line(value: Component, y: Float, height: Float, maxWidth: Float, rgb: Int, opacity: Float): Float {
            if (opacity < .02f) return 0f
            val width = max(1, font.width(value))
            val size = min(height / font.lineHeight, maxWidth / width)
            val pose = g.pose()
            pose.pushPose()
            pose.translate(49f, y, 1f)
            pose.scale(size, size, 1f)
            g.drawString(font, value, 0, 0, rgb or ((opacity * 255).toInt() shl 24), false)
            pose.popPose()
            return width * size
        }
        val rule = if (reduced) 1f else if (t < 12) smooth(.05f, 1.09f, t) else smooth(13.12f, 14.42f, t)
        // Cache keys in the text layout engine must include the resolved language, even mid-show.
        fun localized(suffix: String) = Component.translatable("$key.$suffix").string
        val x = 60 + line(Component.literal(localized("date")), 54f, 15f, 190f, date, alpha(0)).roundToInt()
        if (alpha(0) > .02f) g.fill(x, 60, x + (34 * rule).toInt(), 61, date or ((168 * alpha(0)).toInt() shl 24))
        line(AnnouncementTypeface.heading(Component.literal(localized("title"))), 89f, 41f, 255f,
            if (day) 0x25231e else 0xfaf9f5, alpha(1))
        localized("message").lines().forEachIndexed { i, string ->
            line(Component.literal(string), 153f + 29f * i, 18f, 245f, text, alpha(2))
        }
    }
}

/** Batched textured quads for the printed layers, brush strokes and curved paper edge. */
internal class Paper(private val matrix: Matrix4f, private val phase: Float) {
    private val buffer: BufferBuilder = Tesselator.getInstance().builder
    private val progress = smooth(0f, 1f, phase)
    private val lift = sin(PI.toFloat() * progress)
    private var clipped = false

    private fun rim(v: Float) = 680f * (1 - progress + lift * ((v - .54f) * .17f + .046f * sin(PI.toFloat() * v)))
    private fun depth(v: Float) = 680f * lift * (.12f + .077f * (1 - v) + .038f * sin(PI.toFloat() * v))

    private fun vertex(x: Float, y: Float, color: Int, a: Float, u: Float = 4f, v: Float = 338f) {
        val px = if (clipped) min(x, rim(y / 330f)) else x
        buffer.vertex(matrix, px, y, 0f).uv(u / 680f, v / 440f)
            .color(color shr 16 and 255, color shr 8 and 255, color and 255, (a * 255).toInt().coerceIn(0, 255)).endVertex()
    }

    private fun sprite(u: Int, v: Int, w: Int, h: Int, x: Float, y: Float,
                       angle: Float = 0f, pivotX: Float = 0f, pivotY: Float = 0f) {
        val c = cos(angle)
        val s = sin(angle)
        fun corner(i: Float, j: Float) {
            val dx = i - pivotX
            val dy = j - pivotY
            vertex(x + pivotX + c * dx - s * dy, y + pivotY + s * dx + c * dy, 0xffffff, 1f, u + i, v + j)
        }
        corner(0f, 0f)
        corner(0f, h.toFloat())
        corner(w.toFloat(), h.toFloat())
        corner(w.toFloat(), 0f)
    }

    fun page(texture: ResourceLocation, day: Boolean, t: Float, bursts: Fireworks, cut: Boolean, under: Boolean = false) {
        RenderSystem.setShaderTexture(0, texture)
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR)
        clipped = cut
        if (!cut) sprite(0, 0, 680, 330, 0f, 0f)
        else for (i in 0 until 36) {
            val y = 330f * i / 36
            val bottom = 330f * (i + 1) / 36
            val topX = rim(y / 330f)
            val bottomX = rim(bottom / 330f)
            vertex(0f, y, 0xffffff, 1f, 0f, y)
            vertex(0f, bottom, 0xffffff, 1f, 0f, bottom)
            vertex(bottomX, bottom, 0xffffff, 1f, bottomX, bottom)
            vertex(topX, y, 0xffffff, 1f, topX, y)
        }
        bursts.draw(this, day, t)
        sprite(12, 338, 112, 48, 12f + 153.68f * smooth(0f, 24f, t), 262f + sin(1.58f * t) * .66f,
            sin(1.75f * t) * .011f, 69f, 24f)
        sprite(400, 338, 280, 100, 400f, 230f)
        for (j in 0..1) {
            val tilt = .09f * sin(PI.toFloat() * smooth(1.5f + j, 6f + j, t)) +
                .12f * sin(PI.toFloat() * smooth(15f + j, 22f + j, t))
            val pivot = 41f + j * 28
            val sign = if (j == 0) 1 else -1
            sprite(132 + 118 * j, 410, 108, 26, 530f, 285f, sign * .14f * sin(1.15f * t + j), pivot, 22f)
            sprite(132 + 118 * j, 338, 108, 70, 530f, 246f, sign * tilt, pivot, 36f + 4 * j)
        }
        clipped = false
        if (phase > 0 && phase < 1 && !under) fold()
        BufferUploader.drawWithShader(buffer.end())
    }

    private fun fold() {
        fun strip(start: Float, end: Float, color: Int, alpha: Float = 1f) {
            fun edge(i: Int, width: Float) {
                val v = i / 36f
                vertex((rim(v) - width * depth(v)).coerceIn(0f, 680f), v * 330f, color, alpha)
            }
            for (i in 0 until 36) {
                edge(i, start)
                edge(i + 1, start)
                edge(i + 1, end)
                edge(i, end)
            }
        }
        strip(-.08f, .1f, 0x211a14, .1f)
        strip(.9f, 1.055f, 0x0f0d0a, .21f)
        strip(0f, 1f, 0xe4dfd2)
        strip(.57f, 1f, 0xebe6d8)
        strip(.79f, 1f, 0xf1ecdf)
        strip(.97f, 1f, 0xf7f4e9)
        strip(.01f, .16f, 0xdad4c6)
        strip(.01f, .055f, 0xcac4b5)
        strip(0f, .012f, 0xa9a293)
        val random = InkRandom(21)
        repeat(260) {
            val v = random.next() * .97f
            val x = rim(v) - depth(v) * random.next() * .85f
            val y = v * 330
            val end = x - lift * (3 + 12 * random.next())
            if (end >= 0) thread(x, y, x - lift * 5, y - 1.1f, end, y - 2, .52f, 0x776d57, .24f, 2)
        }
    }

    fun spark(x: Float, y: Float, radius: Float, color: Int, a: Float) {
        vertex(x - radius, y, color, a)
        vertex(x, y + 1.35f * radius, color, a)
        vertex(x + radius, y, color, a)
        vertex(x, y - 1.35f * radius, color, a)
    }

    fun thread(x: Float, y: Float, cx: Float, cy: Float, ex: Float, ey: Float,
               width: Float, color: Int, alpha: Float, steps: Int = 5) {
        val length = max(1f, hypot(ex - x, ey - y))
        val nx = width * (ey - y) / length
        val ny = width * (x - ex) / length
        var px = x
        var py = y
        var previous = 0f
        for (i in 1..steps) {
            val v = i.toFloat() / steps
            val u = 1 - v
            val k = 2 * u * v
            val tx = u * u * x + k * cx + v * v * ex
            val ty = u * u * y + k * cy + v * v * ey
            vertex(px - nx * previous, py - ny * previous, color, alpha)
            vertex(tx - nx * k, ty - ny * k, color, alpha)
            vertex(tx + nx * k, ty + ny * k, color, alpha)
            vertex(px + nx * previous, py + ny * previous, color, alpha)
            px = tx
            py = ty
            previous = k
        }
    }
}
