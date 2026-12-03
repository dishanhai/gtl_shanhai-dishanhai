// Author: dishanhai
package com.dishanhai.gt_shanhai.client.culture

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.mojang.math.Axis
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.BufferBuilder
import com.mojang.blaze3d.vertex.BufferUploader
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.Tesselator
import com.mojang.blaze3d.vertex.VertexFormat
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.GameRenderer
import net.minecraft.client.renderer.ShaderInstance
import net.minecraft.resources.ResourceLocation
import org.joml.Matrix4f
import org.lwjgl.opengl.GL11
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

internal class SkeletonOpeningArt {
    private enum class Texture(file: String, val w: Int, val h: Int, val density: Int = 1) {
        DUNGEON("dungeon", 960, 540), TRIM("marketing_trim", 1024, 544, 2),
        TITLE("marketing_title", 1000, 420, 2);
        val id: ResourceLocation = StarHarvesterOpening.id("textures/gui/culture/skeleton/$file.png")
    }

    enum class Sprite(private val source: Texture, private val u: Int, private val v: Int, val w: Int, val h: Int) {
        DUNGEON(Texture.DUNGEON, 0, 0, 960, 540),
        WORK(Texture.TRIM, 0, 0, 112, 112), OUTER_FIRE(Texture.TRIM, 112, 0, 112, 112),
        INNER_FIRE(Texture.TRIM, 224, 0, 112, 112), CROWN(Texture.TRIM, 340, 0, 91, 53),
        STAMP(Texture.TRIM, 434, 0, 68, 68), FRAME(Texture.TRIM, 0, 120, 175, 150),
        WING(Texture.TRIM, 180, 120, 108, 94), BANNER(Texture.TRIM, 294, 120, 75, 110),
        FOG(Texture.TRIM, 369, 132, 142, 78), GLINT(Texture.TRIM, 376, 231, 40, 40),
        COIN(Texture.TRIM, 431, 231, 32, 32),
        TITLE_CN(Texture.TITLE, 0, 0, 500, 70), TITLE_TW(Texture.TITLE, 0, 70, 500, 70),
        TITLE_EN(Texture.TITLE, 0, 140, 500, 70);

        fun draw(g: GuiGraphics, x: Int, y: Int, width: Int, height: Int) {
            val d = source.density
            g.blit(source.id, x, y, width, height, (u * d).toFloat(), (v * d).toFloat(),
                w * d, h * d, source.w, source.h)
        }
    }

    private data class Spark(val x: Float, val y: Float, val speed: Float, val seed: Float)
    private val sparks = Random(114).let { random ->
        List(68) { Spark(random.nextFloat(), random.nextFloat(), random.nextFloat(), random.nextFloat()) }
    }
    private var geometry: SkeletonOpeningMesh? = null
    private var triedShader = false
    private var released = false
    private var shader: ShaderInstance? = null

    fun image(g: GuiGraphics, sprite: Sprite, x: Int, y: Int, w: Int, h: Int) {
        if (sprite == Sprite.DUNGEON) {
            sprite.draw(g, x, y, w, h)
            return
        }
        val blending = GL11.glIsEnabled(GL11.GL_BLEND)
        RenderSystem.enableBlend()
        RenderSystem.defaultBlendFunc()
        try {
            sprite.draw(g, x, y, w, h)
        } finally {
            if (!blending) RenderSystem.disableBlend()
        }
    }

    fun rotated(g: GuiGraphics, sprite: Sprite, x: Float, y: Float, width: Int, height: Int, angle: Float,
                scaleX: Float = 1f, scaleY: Float = 1f) {
        val pose = g.pose()
        pose.pushPose()
        pose.translate(x, y, 0f)
        pose.mulPose(Axis.ZP.rotationDegrees(angle))
        pose.scale(scaleX, scaleY, 1f)
        val mirrored = scaleX * scaleY < 0 && GL11.glIsEnabled(GL11.GL_CULL_FACE)
        if (mirrored) RenderSystem.disableCull()
        try {
            image(g, sprite, -width / 2, -height / 2, width, height)
        } finally {
            if (mirrored) RenderSystem.enableCull()
            pose.popPose()
        }
    }

    private fun torch(time: Float, low: Boolean) =
        if (low) .57f else .62f + .24f * sin(time * 5.4f) + .09f * sin(time * 9.9f)

    fun atmosphere(g: GuiGraphics, time: Float, low: Boolean) {
        image(g, Sprite.BANNER, 216, 90, 22, 37)
        image(g, Sprite.BANNER, 402, 90, 22, 37)
        val sway = if (low) 0 else (sin(time * .47f) * 8).toInt()
        val spread = (torch(time, low) * 22).toInt()
        image(g, Sprite.FOG, 151 - spread / 2, 150, 113 + spread, 74)
        image(g, Sprite.FOG, 380 - spread / 2, 150, 111 + spread, 75)
        if (!low) image(g, Sprite.FOG, 213 + sway, 202, 214, 39)
        batch(g) { buffer, matrix ->
            if (!low) for (torch in 0..1) {
                val x = 206 + torch * 229
                repeat(12) { index ->
                    val spark = sparks[index]
                    val lift = (spark.y + time * (.22f + .31f * spark.speed)) % 1
                    val px = x + (spark.x - .5f) * 12 + sin(time * 2f + spark.seed * 5) * lift * 6
                    val py = 184f - lift * 42
                    val opacity = ((1 - lift) * 150).toInt()
                    rect(buffer, matrix, px, py, 1.3f, 1.5f, (opacity shl 24) or 0x98ff50)
                }
            }
            repeat(if (low) 12 else 42) { index ->
                val s = sparks[index]
                val y = 94 + ((s.y - time * (.025f + s.speed * .029f)) % 1f + 1f) % 1f * 172
                val x = 24 + s.x * 592
                rect(buffer, matrix, x, y, if (s.seed > .82f) 2f else 1f, 2f,
                    if (s.seed > .7f) 0x81e0f345.toInt() else 0x7575b147)
            }
        }
    }

    fun titleBurst(g: GuiGraphics, age: Long, low: Boolean) {
        if (age !in 0..600) return
        val step = age / 600f
        batch(g) { buffer, matrix ->
            repeat(if (low) 8 else 26) { index ->
                val s = sparks[sparks.lastIndex - index]
                val x = 320 + (s.x - .5f) * (65 + step * 445)
                val y = 38 + (s.y - .5f) * step * 105 + 18 * step * step
                val alpha = (180 * (1 - step)).toInt()
                if (!low && index % 4 == 0) {
                    tri(buffer, matrix, x - 3, y + 2, x + 3, y + 2, x + s.seed * 4, y - 7,
                        (alpha shl 24) or 0xff5c12)
                }
                rect(buffer, matrix, x, y, 1 + s.seed * 3, 1 + s.seed * 3, (alpha shl 24) or 0xffcb29)
            }
        }
    }

    fun equipment(g: GuiGraphics, x: Int, y: Int, time: Float, opening: Float, low: Boolean) {
        val cx = x + 80f
        val floor = y + 98f
        batch(g) { buffer, matrix ->
            beam(buffer, matrix, cx, floor, y + 16f, 29f, 0x48ffa51a)
            beam(buffer, matrix, cx, floor, y + 12f, 10f, 0x93ff8714.toInt())
            beam(buffer, matrix, cx, floor - 2, y + 10f, 3f, 0xc9fff293.toInt())
            val phase = if (low) .5f else time * 1.95f
            for (ring in 0..1) {
                val r = 52f - ring * 9
                val segments = if (low) 18 else 36
                repeat(segments) { i ->
                    val a = phase + i * TAU / segments
                    val b = a + TAU / segments
                    line(buffer, matrix, cx + cos(a) * r, floor + sin(a) * r * .21f,
                        cx + cos(b) * r, floor + sin(b) * r * .21f, 1f,
                        if (i % 4 == 0) 0xbaffed61.toInt() else 0x99fa4710.toInt())
                }
            }
            repeat(5) { i ->
                val a = phase + i * TAU / 5
                val b = a + 2 * TAU / 5
                line(buffer, matrix, cx + cos(a) * 41, floor + sin(a) * 9,
                    cx + cos(b) * 41, floor + sin(b) * 9, 1f, 0xb3ffab2c.toInt())
            }
            val pulse = if (low) .55f else .55f + .24f * sin(time * 6 + x)
            repeat(if (low) 8 else 17) { i ->
                val s = sparks[i]
                val px = cx + (s.x - .5f) * 133
                val py = floor - 5 - ((s.y + time * .75f) % 1) * 76
                val shade = (pulse * 230).toInt() shl 24
                tri(buffer, matrix, px - 3, py + 8, px + 4, py + 8, px + 1, py - 6 * s.seed,
                    shade or if (i % 3 == 0) 0xffea57 else 0xff510b)
            }
            for (direction in -1..1 step 2) {
                var lx = cx + direction * 24
                var ly = y + 19f
                repeat(5) { i ->
                    val nx = cx + direction * (34 + i * 4 + sin(time * 4 + i * 7) * if (low) 0 else 7)
                    val ny = ly + 12
                    line(buffer, matrix, lx, ly, nx, ny, 2.8f, 0x94a929ff.toInt())
                    line(buffer, matrix, lx, ly, nx, ny, .8f, 0xecf0acff.toInt())
                    lx = nx
                    ly = ny
                }
            }
        }
        for (side in -1..1 step 2) {
            val spread = if (low) 1f else opening * (.96f + sin(time * 2.1f) * .04f)
            rotated(g, Sprite.WING, cx + side * (14 + 24 * spread), y + 57f,
                63, 64, side * (-18 + spread * 17), -side * (.38f + .62f * spread), 1f)
        }
    }

    fun skeletons(g: GuiGraphics, age: Long, beat: Float, riseDuration: Long,
                  idle: Long, staring: Boolean, low: Boolean) {
        val rise = (age / riseDuration.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        val feet = 246 + (1 - rise) * 119
        val mesh = geometry ?: loadGeometry().also { geometry = it }
        val rgb = createShader(low)
        val flow = age / 1000f
        val torch = torch(flow, low)
        batch(g, rgb, flow, VertexFormat.Mode.TRIANGLES) { buffer, matrix ->
            for (dancer in -1..1) {
                val pose = SkeletonDance.pose(beat, dancer, idle, staring, low)
                mesh.draw(buffer, matrix, pose, dancer, feet, if (low) .65f else flow, rgb != null, low, torch)
            }
        }
    }

    fun groundShadows(g: GuiGraphics) = batch(g) { buffer, matrix ->
        for (dancer in -1..1) {
            val x = 320f + dancer * 75f
            repeat(20) { index ->
                val a = index * TAU / 20
                val b = a + TAU / 20
                vertex(buffer, matrix, x, 244f, 0x93101714.toInt())
                vertex(buffer, matrix, x + cos(a) * 26f, 244f + sin(a) * 6f, 0x00121c15)
                vertex(buffer, matrix, x + cos(b) * 26f, 244f + sin(b) * 6f, 0x00121c15)
                vertex(buffer, matrix, x + cos(b) * 26f, 244f + sin(b) * 6f, 0x00121c15)
            }
        }
    }

    private fun loadGeometry(): SkeletonOpeningMesh {
        val path = "models/culture/skeleton_opening.bin"
        val id = StarHarvesterOpening.id(path)
        return Minecraft.getInstance().resourceManager.open(id).use(SkeletonOpeningMesh::read)
    }

    private fun createShader(low: Boolean): ShaderInstance? {
        if (low) return null
        if (!triedShader) {
            triedShader = true
            shader = try {
                ShaderInstance(Minecraft.getInstance().resourceManager, StarHarvesterOpening.id("culture_skeleton"),
                    DefaultVertexFormat.POSITION_COLOR_TEX)
            } catch (failure: Exception) {
                GTDishanhaiMod.LOGGER.warn("Could not initialize the skeleton opening shader", failure)
                null
            }
        }
        return shader
    }

    fun release() {
        if (released) return
        released = true
        shader?.close()
        shader = null
        geometry = null
        val textures = Minecraft.getInstance().textureManager
        Texture.entries.forEach { textures.release(it.id) }
    }

    private fun batch(g: GuiGraphics, effect: ShaderInstance? = null, time: Float = 0f,
                      mode: VertexFormat.Mode = VertexFormat.Mode.QUADS,
                      draw: (BufferBuilder, Matrix4f) -> Unit) {
        g.flush()
        val previous = RenderSystem.getShader()
        val blend = GL11.glIsEnabled(GL11.GL_BLEND)
        val cull = GL11.glIsEnabled(GL11.GL_CULL_FACE)
        RenderSystem.enableBlend()
        RenderSystem.defaultBlendFunc()
        RenderSystem.disableCull()
        try {
            if (effect != null) {
                effect.getUniform("Time")?.set(time)
                RenderSystem.setShader { effect }
            } else {
                RenderSystem.setShader(GameRenderer::getPositionColorShader)
            }
            val buffer = Tesselator.getInstance().builder
            buffer.begin(mode,
                if (effect == null) DefaultVertexFormat.POSITION_COLOR else DefaultVertexFormat.POSITION_COLOR_TEX)
            draw(buffer, g.pose().last().pose())
            buffer.endOrDiscardIfEmpty()?.let(BufferUploader::drawWithShader)
        } finally {
            RenderSystem.setShader { previous }
            if (!blend) RenderSystem.disableBlend()
            if (cull) RenderSystem.enableCull()
        }
    }

    private fun vertex(b: BufferBuilder, m: Matrix4f, x: Float, y: Float, color: Int) {
        b.vertex(m, x, y, 0f).color(color ushr 16 and 255, color ushr 8 and 255,
            color and 255, color ushr 24).endVertex()
    }

    private fun rect(b: BufferBuilder, m: Matrix4f, x: Float, y: Float, w: Float, h: Float, color: Int) {
        vertex(b, m, x, y, color)
        vertex(b, m, x, y + h, color)
        vertex(b, m, x + w, y + h, color)
        vertex(b, m, x + w, y, color)
    }

    private fun tri(b: BufferBuilder, m: Matrix4f, x: Float, y: Float, xx: Float, yy: Float,
                    tipX: Float, tipY: Float, color: Int) {
        vertex(b, m, x, y, color)
        vertex(b, m, xx, yy, color)
        vertex(b, m, tipX, tipY, color)
        vertex(b, m, tipX, tipY, color)
    }

    private fun beam(b: BufferBuilder, m: Matrix4f, x: Float, bottom: Float, top: Float, width: Float, color: Int) {
        vertex(b, m, x - width, bottom, color)
        vertex(b, m, x + width, bottom, color)
        vertex(b, m, x + width * .21f, top, color and 0xffffff)
        vertex(b, m, x - width * .21f, top, color and 0xffffff)
    }

    private fun line(b: BufferBuilder, m: Matrix4f, x: Float, y: Float, xx: Float, yy: Float, width: Float, color: Int) {
        val angle = atan2(yy - y, xx - x)
        val dx = -sin(angle) * width / 2
        val dy = cos(angle) * width / 2
        vertex(b, m, x + dx, y + dy, color)
        vertex(b, m, x - dx, y - dy, color)
        vertex(b, m, xx - dx, yy - dy, color)
        vertex(b, m, xx + dx, yy + dy, color)
    }

    companion object {
        private const val TAU = (2 * PI).toFloat()
    }
}
