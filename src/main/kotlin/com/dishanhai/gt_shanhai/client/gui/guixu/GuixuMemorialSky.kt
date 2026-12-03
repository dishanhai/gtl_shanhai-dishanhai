// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui.guixu

import com.dishanhai.gt_shanhai.client.renderer.blackhole.GuixuArchiveOptics
import com.dishanhai.gt_shanhai.client.renderer.blackhole.GuixuArchiveOptics.Body
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi
import net.minecraft.client.gui.GuiGraphics
import kotlin.random.Random

internal class GuixuMemorialSky : AutoCloseable {
    enum class Scene(val black: Body, val white: Body, val floor: Int) {
        COVER(Body(.25f, .51f, .114f, .91f), Body(.75f, .49f, .086f, .93f), GuixuArchiveTheme.SHADOW),
        OVERVIEW(Body(.19f, .49f, .13f, .74f), Body(.80f, .45f, .09f, .72f), 0xff101722.toInt()),
        HISTORY(Body(.24f, .48f, .15f, .96f), Body(.89f, .52f, .061f, .38f), GuixuArchiveTheme.SHADOW),
        EVIDENCE(Body(.13f, .49f, .11f, .58f), Body(.85f, .46f, .08f, .66f), 0xff111924.toInt()),
        THANKS(Body(.07f, .56f, .08f, .28f), Body(.79f, .46f, .128f, .96f), 0xff172330.toInt()),
        READING(Body(.14f, .52f, .115f, .59f), Body(.86f, .44f, .087f, .67f), 0xff111825.toInt()),
        MAP(Body(.17f, .55f, .105f, .35f), Body(.84f, .43f, .074f, .32f), GuixuArchiveTheme.SPACE),
        BLACK(Body(.50f, .50f, .15f, .96f), Body(.80f, .50f, .08f, 0f), GuixuArchiveTheme.SHADOW),
        WHITE(Body(.20f, .50f, .10f, 0f), Body(.50f, .50f, .128f, .96f), 0xff172330.toInt())
    }

    private val optics = GuixuArchiveOptics()
    private var black = Scene.COVER.black
    private var white = Scene.COVER.white
    private var floor = Scene.COVER.floor
    private var time = 4.0

    fun render(g: GuiGraphics, width: Int, height: Int, scene: Scene, show: Boolean, contrast: Boolean,
               quality: Int, moving: Boolean, active: Boolean, frame: Float, alpha: Float,
               dx: Float, dy: Float, brightness: Float, halo: Float) {
        if (width <= 0 || height <= 0) return
        if (contrast || !show) {
            g.fill(0, 0, width, height, GuixuArchiveTheme.SPACE)
            return
        }
        val step = if (!moving) 1f else if (active) (frame / 425f).coerceIn(.01f, .35f) else 0f
        val localWidth = width.toFloat()
        val localHeight = height.toFloat()
        val aspect = (localWidth / localHeight).coerceIn(.55f, 1.78f)
        fun frameBody(body: Body): Body {
            val x = if (aspect < 1.2f && scene != Scene.BLACK && scene != Scene.WHITE)
                .5f + (body.x - .5f) * 1.28f else body.x
            return Body(x + dx / localWidth, body.y + dy / localHeight,
                body.radius * minOf(1f, aspect / 1.3f), body.light)
        }
        black = slide(black, frameBody(scene.black), step)
        white = slide(white, frameBody(scene.white), step)
        floor = ShBetterUiApi.motion().lerpColor(floor, scene.floor, step)
        if (moving && active) time += frame.coerceAtMost(50f) / 1000.0
        g.fillGradient(0, 0, width, height, GuixuArchiveTheme.SPACE, floor)
        g.drawManaged {
            val density = when (quality) { 0 -> 60; 1 -> 116; else -> stars.size }
            val light = if (scene == Scene.MAP) .34f else .70f
            for (index in 0 until density) {
                val star = stars[index]
                val x = (star.x * width).toInt()
                val y = (star.y * height).toInt()
                g.fill(x, y, x + 1, y + 1, ArchiveDesign.alpha(GuixuArchiveTheme.WHITE, light * star.light))
            }
        }
        val featured = scene == Scene.COVER || scene == Scene.BLACK || scene == Scene.WHITE
        optics.render(g, width, height, quality, moving, active, time, black, white, alpha * brightness, halo, featured)
        g.fillGradient(0, 0, width, height / 5, 0xa0080b12.toInt(), 0x00080b12)
        g.fillGradient(0, height * 4 / 5, width, height, 0x00080b12, 0xa0080b12.toInt())
    }

    override fun close() = optics.close()

    private fun slide(from: Body, to: Body, amount: Float) = Body(
        mix(from.x(), to.x(), amount), mix(from.y(), to.y(), amount),
        mix(from.radius(), to.radius(), amount), mix(from.light(), to.light(), amount))

    private fun mix(from: Float, to: Float, amount: Float) =
        if (kotlin.math.abs(to - from) < .0002f) to else from + (to - from) * amount

    companion object {
        private data class Star(val x: Float, val y: Float, val light: Float)
        private val stars = Random(392).let { random ->
            List(176) { Star(random.nextFloat(), random.nextFloat(), .14f + random.nextFloat() * .52f) }
        }

        fun grid(g: GuiGraphics, x: Int, y: Int, width: Int, height: Int, alpha: Float) {
            if (width < 10 || height < 10) return
            val color = ArchiveDesign.alpha(GuixuArchiveTheme.LINK, alpha * .20f)
            for (index in 1..7) {
                g.vLine(x + width * index / 8, y, y + height, color)
                g.hLine(x, x + width, y + height * index / 8, color)
            }
        }
    }
}
