// Author: dishanhai
package com.dishanhai.gt_shanhai.client.culture

import com.dishanhai.gt_shanhai.client.culture.SkeletonOpeningArt.Sprite
import com.dishanhai.gt_shanhai.client.culture.SkeletonOpeningPlayback.Cue
import com.dishanhai.gt_shanhai.client.culture.SkeletonOpeningPlayback.Phase
import com.dishanhai.gt_shanhai.client.culture.SkeletonOpeningPlayback.Target
import com.dishanhai.gt_shanhai.client.culture.StarHarvesterOpening.text
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.config.CultureDisplayConfig
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion
import com.dishanhai.sh_better_ui.client.gui.layout.AlignmentGeometry.Rect
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.dishanhai.sh_better_ui.kernel.api.layout.VerticalScroll
import com.mojang.math.Axis
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraftforge.client.ForgeHooksClient
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

internal class SkeletonOpeningScreen(private val script: SkeletonOpeningScript) : Screen(text("title")) {
    private data class Box(val x: Int, val y: Int, val w: Int, val h: Int)
    private class RewardList(val x: Int, val keys: List<String>, val label: String, val claim: Target) {
        val area = Rect(x + 6.0, 255.0, 163.0, 49.0)
        val scroll = VerticalScroll().apply { resize(area.height(), keys.size * ROW_HEIGHT.toDouble()) }
        var manualAt = Long.MIN_VALUE
        var manualOffset = 0.0

        fun update(elapsed: Long, low: Boolean) {
            if (low) return
            val auto = if (manualAt == Long.MIN_VALUE) elapsed.toDouble() else (elapsed - manualAt - 3_500).coerceAtLeast(0).toDouble()
            val max = scroll.maxOffset()
            val travel = (manualOffset + auto / 65) % (max * 2)
            scroll.scrollTo(if (travel > max) 2 * max - travel else travel)
        }
    }

    private val art = SkeletonOpeningArt()
    private val equipment = SkeletonOpeningGear()
    private val audio = SkeletonOpeningAudio()
    private val playing = SkeletonOpeningPlayback(script, Random.Default)
    private val started = D.now()
    private val heat = motion().animation(Spring.PANEL)
    private val press = motion().animation(Spring.PANEL)
    private val rewards = listOf(RewardList(17, script.left, "idle", Target.CLAIM_LEFT),
        RewardList(448, script.right, "kills", Target.CLAIM_RIGHT))
    private val positions = mapOf(
        Target.WORK to Box(277, 246, 86, 86), Target.SKELETON to Box(288, 107, 64, 137),
        Target.CHAIR to Box(203, 309, 67, 20), Target.LEFT_GEAR to Box(17, 91, 175, 139),
        Target.RIGHT_GEAR to Box(448, 91, 175, 139), Target.STAMP to Box(563, 26, 52, 52),
        Target.CLAIM_LEFT to Box(119, 307, 64, 17), Target.CLAIM_RIGHT to Box(550, 307, 64, 17),
        Target.CLOSE to Box(564, 6, 69, 16),
    )
    private val controls = linkedMapOf<Target, Button>()
    private val hitBoxes = positions.mapValues { (_, box) -> Rect(box.x.toDouble(), box.y.toDouble(), box.w.toDouble(), box.h.toDouble()) }
    private var hovered: Target? = null
    private var armed = false
    private var workWidth = 1f
    private var workHeight = 1f
    private var stampAngle = 11f
    private var pointerX = -100.0
    private var pointerY = -100.0
    private var scale = 1f
    private var left = 0f
    private var top = 0f
    private var disposed = false
    private var lastFrame = -1L
    private var slowFrames = 0
    private var degraded = false

    override fun init() {
        scale = minOf(width / 640f, height / 360f)
        left = (width - 640 * scale) / 2
        top = (height - 360 * scale) / 2
        controls.clear()
        for ((target, box) in positions) {
            val label = when (target) {
                Target.WORK -> "work"
                Target.CHAIR -> "promotion"
                Target.SKELETON -> "skeleton"
                Target.LEFT_GEAR -> "harvester"
                Target.RIGHT_GEAR -> "guixu"
                Target.STAMP -> "stamp"
                Target.CLAIM_LEFT, Target.CLAIM_RIGHT -> "claim"
                Target.CLOSE -> "skip"
            }
            val button = object : Button(sx(box.x), sy(box.y), (box.w * scale).roundToInt().coerceAtLeast(1),
                (box.h * scale).roundToInt().coerceAtLeast(1), text(label),
                { act(target) }, { narration -> narration.get() }) {
                override fun isMouseOver(mouseX: Double, mouseY: Double): Boolean =
                    active && visible && hit(target, logicalX(mouseX), logicalY(mouseY))

                override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
                    if (button != 0 || !isMouseOver(mouseX, mouseY)) return false
                    if (target == Target.WORK) {
                        armed = true
                        press.animateTo(1f, elapsed())
                    } else act(target)
                    return true
                }

                override fun renderWidget(g: GuiGraphics, mouseX: Int, mouseY: Int, partial: Float) {
                    if (isFocused && minecraft?.lastInputType?.isKeyboard == true) {
                        if (target == Target.WORK) art.rotated(g, Sprite.INNER_FIRE, sx(WORK_X).toFloat(),
                            sy(WORK_Y).toFloat(), (112 * scale).roundToInt(), (112 * scale).roundToInt(), 0f)
                        else g.renderOutline(x, y, width, height, 0xfff7dc72.toInt())
                    }
                }
                override fun playDownSound(manager: net.minecraft.client.sounds.SoundManager) = Unit
            }
            controls[target] = addRenderableWidget(button)
        }
        syncControls(elapsed())
    }

    private fun sx(x: Int) = (left + x * scale).roundToInt()
    private fun sy(y: Int) = (top + y * scale).roundToInt()
    private fun logicalX(x: Double) = (x - left) / scale
    private fun logicalY(y: Double) = (y - top) / scale
    private fun elapsed() = (D.now() - started).coerceAtLeast(0)

    private fun hit(target: Target, x: Double, y: Double): Boolean = when (target) {
        Target.WORK -> workHit(x, y, workWidth, workHeight)
        Target.STAMP -> {
            val angle = Math.toRadians(stampAngle.toDouble())
            val dx = x - 589
            val dy = y - 52
            STAMP_HIT.contains(dx * cos(angle) + dy * sin(angle), -dx * sin(angle) + dy * cos(angle))
        }
        else -> hitBoxes.getValue(target).contains(x, y)
    }

    override fun mouseReleased(mouseX: Double, mouseY: Double, button: Int): Boolean {
        if (button != 0 || !armed) return super.mouseReleased(mouseX, mouseY, button)
        armed = false
        press.animateTo(0f, elapsed())
        if (controls[Target.WORK]?.isMouseOver(mouseX, mouseY) == true) act(Target.WORK)
        super.mouseReleased(mouseX, mouseY, button)
        return true
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, delta: Double): Boolean {
        if (playing.phase != Phase.AD || elapsed() < script.danceAt) return super.mouseScrolled(mouseX, mouseY, delta)
        val list = rewards.firstOrNull { it.area.contains(logicalX(mouseX), logicalY(mouseY)) } ?: return false
        list.scroll.scrollBy(-delta * ROW_HEIGHT)
        list.manualAt = elapsed() - script.danceAt
        list.manualOffset = list.scroll.offset()
        playing.activity(elapsed())
        return true
    }

    override fun keyPressed(key: Int, scanCode: Int, modifiers: Int): Boolean {
        playing.activity(elapsed())
        return super.keyPressed(key, scanCode, modifiers)
    }
    private fun act(target: Target) {
        playing.click(target, elapsed(), ::cue)
        if (playing.phase == Phase.CLOSED) finish()
    }

    private fun syncControls(time: Long) {
        controls.forEach { (target, button) ->
            val enabled = playing.available(target, time)
            button.visible = enabled
            button.active = enabled
            if (!enabled && focused === button) setFocused(null)
        }
    }

    private fun update(time: Long): Boolean {
        if (!StarHarvesterOpening.enabled() || disposed) {
            finish()
            return false
        }
        playing.update(time, ::cue)
        if (playing.phase == Phase.CLOSED) {
            finish()
            return false
        }
        syncControls(time)
        return true
    }

    override fun tick() {
        update(elapsed())
    }

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partial: Float) {
        val time = elapsed()
        if (!update(time)) return
        if (lastFrame >= 0) {
            slowFrames = when (time - lastFrame) {
                in 40..250 -> slowFrames + 1
                in 1..39 -> (slowFrames - 1).coerceAtLeast(0)
                else -> slowFrames
            }
            degraded = degraded || slowFrames >= 12
        }
        lastFrame = time
        val culture = CultureDisplayConfig.get()
        val low = degraded || D.reduced() || culture.skeletonLowEffects() ||
            culture.motion() != CultureDisplayConfig.Motion.FULL
        val phase = playing.phase
        if (phase == Phase.AD) {
            val x = logicalX(mouseX.toDouble())
            val y = logicalY(mouseY.toDouble())
            if (x != pointerX || y != pointerY) {
                pointerX = x
                pointerY = y
                playing.activity(time)
            }
            val target = controls.keys.firstOrNull { playing.available(it, time) && hit(it, x, y) }
            if (hovered != target) {
                hovered = target
                heat.animateTo(if (target == Target.WORK) 1f else 0f, time)
                playing.hover(target, time)
            }
        }
        controls[Target.CLOSE]?.message = if (phase == Phase.CORRECTION) Component.translatable("gui.back") else text("skip")
        g.fill(0, 0, width, height, 0xff050408.toInt())
        val pose = g.pose()
        pose.pushPose()
        pose.translate(left, top, 0f)
        pose.scale(scale, scale, 1f)
        when (phase) {
            Phase.AD -> ad(g, time, low)
            Phase.SIGNAL -> signal(g, playing.signalAge(time), low)
            Phase.CORRECTION -> correction(g)
            Phase.CLOSED -> Unit
        }
        val close = positions.getValue(Target.CLOSE)
        if (phase == Phase.CORRECTION) {
            D.box(g, close.x, close.y, close.w, close.h, D.PANEL, D.LINE, 2f)
            centered(g, Component.translatable("gui.back"), 598, 10, 1f, 60, D.BODY)
        } else {
            g.fill(close.x, close.y, close.x + close.w, close.y + close.h, 0xa5000000.toInt())
            centered(g, text("skip"), 598, 10, 1f, 60, 0xffe3deb0.toInt())
        }
        pose.popPose()
        super.render(g, mouseX, mouseY, partial)
    }

    private fun ad(g: GuiGraphics, time: Long, low: Boolean) {
        if (time < script.titleAt) return
        val seconds = time / 1000f
        art.image(g, Sprite.DUNGEON, 0, 0, 640, 360)
        art.atmosphere(g, seconds, low)
        centered(g, text("mark"), 320, 96, 1f, 116, 0x42d2e39d)
        if (time >= script.gearAt) {
            val t = ((time - script.gearAt) / 440f).coerceAtMost(1f)
            val distance = if (low) 0 else (210 * (1 - t) * (1 - t)).roundToInt()
            gear(g, 0, -distance, "harvester", seconds, t, low)
            gear(g, 1, distance, "guixu", seconds, t, low)
        }
        if (time >= script.riseAt) {
            art.groundShadows(g)
            // The floor crop also hides the parts still underneath the steps.
            clip(g, Box(175, 92, 290, 155)) {
                art.skeletons(g, time - script.riseAt, playing.beat(time),
                    script.danceAt - script.riseAt, playing.idleAge(time), playing.staring(time), low)
            }
        }
        val titleAge = time - script.titleAt
        art.titleBurst(g, titleAge, low)
        title(g, time, titleAge, low)
        if (time >= script.danceAt) {
            rewards.forEach { rewards(g, it, time, low) }
            gilded(g, 203, 309, 67, 20, if (hovered == Target.CHAIR) 0xff922c08.toInt() else 0xff681601.toInt())
            centered(g, text("promotion"), 236, 315, 1.03f, 61, 0xffffed86.toInt(), true)
            g.fillGradient(0, 337, 640, 360, 0xff680901.toInt(), 0xff260500.toInt())
            g.fill(0, 337, 640, 339, 0xfff8a61e.toInt())
            val broadcast = time / 2_650 % 3 == 2L
            val line = text(playing.slogan(time))
            centered(g, if (broadcast) tr("broadcast", line) else line,
                320, 345, 1.25f, 600, if (broadcast) 0xffb7ff52.toInt() else 0xffffd65d.toInt(), true)
        }
        if (time >= script.buttonAt) work(g, time, seconds, low)
        val workAge = playing.workAge(time)
        val lootAge = playing.lootAge(time)
        if (workAge in 0..2_200) drop(g, workAge, true, low)
        else if (lootAge in 0..1_650) drop(g, lootAge, false, low)
        val notice = playing.notice()
        val gear = hovered?.takeIf { it == Target.LEFT_GEAR || it == Target.RIGHT_GEAR } ?: playing.inspected
        if (gear != null && workAge < 0 && lootAge !in 0..1_650) tooltip(g, gear)
        if (notice != null) {
            g.pose().pushPose()
            g.pose().translate(0f, 0f, 420f)
            gilded(g, 108, 333, 424, 23, 0xf0811706.toInt())
            centered(g, text("event_${notice.event.name.lowercase(Locale.ROOT)}"), 320, 340, 1.13f, 399, 0xfffff2b0.toInt(), true)
            g.pose().popPose()
        }
    }

    private fun title(g: GuiGraphics, time: Long, age: Long, low: Boolean) {
        val damp = if (low) 0f else (1 - age / 430f).coerceAtLeast(0f)
        val bounce = cos(age / 42f) * damp
        val sceneTitle = when (minecraft?.languageManager?.selected) {
            "zh_cn" -> Sprite.TITLE_CN
            "zh_tw", "zh_hk" -> Sprite.TITLE_TW
            else -> Sprite.TITLE_EN
        }
        art.rotated(g, Sprite.CROWN, 320f, 18f - bounce * 7f, 62, 36, -4f)
        art.rotated(g, sceneTitle, 320f, 49f - bounce * 6f, 500, 70, 0f, 1f + .075f * bounce, 1f - .075f * bounce)
        g.fillGradient(197, 77, 443, 91, 0xee681b03.toInt(), 0xe8140501.toInt())
        g.hLine(202, 437, 77, 0xffec9d36.toInt())
        centered(g, text("subtitle"), 320, 80, 1.06f, 239, 0xffffe378.toInt(), true)
        val shine = (time % 3_250) / 740f
        if (!low && shine < 1f) {
            val spark = (7 + sin(shine * Math.PI.toFloat()) * 15).roundToInt()
            art.rotated(g, Sprite.GLINT, 112f + shine * 418f, 30f + shine * 25f, spark, spark, shine * 60)
            art.rotated(g, Sprite.GLINT, 94f + shine * 418f, 50f - shine * 10f, spark / 2, spark / 2, -shine * 45)
        }
        val dropping = playing.stampAge(time)
        if (dropping in 650..940 || low && dropping in 0..940) return
        val fall = if (dropping in 0..649) dropping / 650f else 0f
        stampAngle = if (fall > 0) 11f + fall * 530f else if (hovered == Target.STAMP && !low)
            11f + sin(time / 67f) * 11f else 11f
        val pose = g.pose()
        pose.pushPose()
        pose.translate(589f + fall * 34f, 52f + fall * fall * 305f, 0f)
        pose.mulPose(Axis.ZP.rotationDegrees(stampAngle))
        art.image(g, Sprite.STAMP, -27, -27, 54, 54)
        centered(g, text("stamp"), 0, -7, 1.65f, 43, if (hovered == Target.STAMP) 0xfffffff1.toInt() else 0xffffda6e.toInt(), true)
        pose.popPose()
    }

    private fun gear(g: GuiGraphics, side: Int, offset: Int, label: String, time: Float, opening: Float, low: Boolean) {
        val x = (if (side == 0) 17 else 448) + offset
        val hover = hovered == if (side == 0) Target.LEFT_GEAR else Target.RIGHT_GEAR
        art.image(g, Sprite.FRAME, x, 91, 175, 140)
        art.equipment(g, x + 7, 91, time, opening, low || hover)
        equipment.render(g, side, offset, time, pointerX, pointerY, hover, low)
        centered(g, Component.literal("+999"), x + 129, 116, 1.48f, 50, 0xffffdc50.toInt(), true)
        gilded(g, x + 8, 212, 159, 15, 0xff780f04.toInt())
        centered(g, text(label), x + 87, 215, 1.01f, 145, 0xffffde53.toInt(), true)
    }

    private fun rewards(g: GuiGraphics, list: RewardList, time: Long, low: Boolean) {
        val x = list.x
        art.image(g, Sprite.FRAME, x, 234, 175, 95)
        g.fillGradient(x + 6, 239, x + 169, 254, 0xffa83100.toInt(), 0xff621703.toInt())
        centered(g, text(list.label), x + 87, 242, 1.03f, 155, 0xfffff282.toInt(), true)
        list.update(time - script.danceAt, low)
        val offset = list.scroll.offset().roundToInt()
        val firstRow = offset / ROW_HEIGHT
        clip(g, Box(x + 6, 255, 158, 49)) {
            for (i in firstRow until minOf(firstRow + 5, list.keys.size)) {
                val row = 255 + i * ROW_HEIGHT - offset
                g.fill(x + 6, row, x + 163, row + ROW_HEIGHT - 1, if (i % 2 == 0) 0x4b513010 else 0x4a331425)
                centered(g, text(list.keys[i]), x + 84, row + 4, 1f, 148, REWARD_COLORS[i % REWARD_COLORS.size], true)
            }
        }
        g.fill(x + 165, 255, x + 168, 304, 0xff4d2912.toInt())
        val thumb = 255 + list.scroll.thumbTop(49)
        g.fill(x + 165, thumb, x + 168, thumb + list.scroll.thumbHeight(49), 0xffe2a146.toInt())
        val remain = 60 - (time - script.danceAt) / 1000 % 60
        g.fill(x + 9, 320, x + 91, 323, 0xff44200b.toInt())
        g.fill(x + 9, 320, x + 9 + (remain * 82 / 60).toInt(), 323, 0xffa8e329.toInt())
        centered(g, tr("countdown", remain), x + 50, 310, .84f, 81, 0xffbbfa57.toInt(), true)
        gilded(g, x + 102, 307, 64, 17, if (hovered == list.claim) 0xff9b2810.toInt() else 0xff5e1407.toInt())
        centered(g, text(if (playing.claimed(list.claim, time)) "claimed" else "claim"), x + 134, 311, .95f, 57, 0xfffff38c.toInt(), true)
    }

    private fun tooltip(g: GuiGraphics, target: Target) {
        val side = if (target == Target.LEFT_GEAR) 0 else 1
        val x = if (side == 0) 193 else 208
        val y = 151
        g.pose().pushPose()
        g.pose().translate(0f, 0f, 420f)
        gilded(g, x, y, 239, 52, 0xfb160517.toInt())
        centered(g, equipment.name(side, pointerX, pointerY), x + 119, y + 7, 1.24f, 219,
            equipment.quality(side, pointerX, pointerY), true)
        centered(g, text("gear_demo"), x + 119, y + 23, 1f, 219, 0xffffcd3e.toInt(), true)
        centered(g, text("gear_fake"), x + 119, y + 38, .94f, 219, 0xffffb4ff.toInt(), true)
        g.pose().popPose()
    }

    private fun work(g: GuiGraphics, time: Long, seconds: Float, low: Boolean) {
        val warm = heat.sample(time, low).coerceIn(0f, 1f)
        val down = press.sample(time, low).coerceIn(-.20f, 1f)
        val pulse = if (low) 1f else 1f + sin(seconds * 2.7f) * .035f
        workWidth = pulse + down * .04f
        workHeight = pulse - down * .115f
        val flame = (107 + warm * 8).roundToInt()
        art.rotated(g, Sprite.OUTER_FIRE, WORK_X.toFloat(), WORK_Y.toFloat(), flame, flame,
            if (low) 12f else (seconds * (18 + 8 * warm)) % 360, workWidth, workHeight)
        art.rotated(g, Sprite.INNER_FIRE, WORK_X.toFloat(), WORK_Y.toFloat(), flame - 12, flame - 12,
            if (low) 0f else -seconds * 29 % 360, workWidth, workHeight)
        art.rotated(g, Sprite.WORK, WORK_X.toFloat(), WORK_Y.toFloat(), 112, 112, 0f, workWidth, workHeight)
        val shine = (time % 3_900) / 880f
        if (!low && (shine < 1 || warm > .08f)) {
            val x = (shine.coerceAtMost(1f) - .5f) * 70
            val y = -(sin(shine.coerceAtMost(1f) * Math.PI.toFloat()) * 14 + 18)
            val glint = (12 + warm * 9).roundToInt()
            art.rotated(g, Sprite.GLINT, WORK_X + x, WORK_Y + y, glint, glint, shine * 45)
        }
        val key = if (playing.idleAge(time) > 20_000 || playing.stampAge(time) in 0..6_000) "work_alt" else "work"
        controls[Target.WORK]?.message = text(key)
        g.pose().pushPose()
        g.pose().translate(WORK_X.toFloat(), WORK_Y.toFloat(), 0f)
        g.pose().scale(workWidth, workHeight, 1f)
        centered(g, text(key), 0, -8, 1.6f, 64, if (warm > .24f) 0xfffffbe2.toInt() else 0xffffe167.toInt(), true)
        g.pose().popPose()
    }

    private fun drop(g: GuiGraphics, age: Long, work: Boolean, low: Boolean) {
        val pose = g.pose()
        pose.pushPose()
        pose.translate(0f, 0f, 238f)
        if (work && !low) {
            val time = age / 1_000f
            repeat(28) { i ->
                val spread = (i * 79 % 43 - 21) / 21f
                val arc = (i * 41 % 32) * 4f + 138f
                val x = 320 + spread * time * 196
                val y = 281 + (i % 5) * 2 - time * arc + time * time * 128
                val size = 9 + i % 9
                if (x in -10f..650f && y in -10f..360f) {
                    art.rotated(g, Sprite.COIN, x, y, size, size, time * (i % 6 - 3) * 48,
                        .33f + .67f * kotlin.math.abs(cos(time * 7 + i)), 1f)
                }
            }
        }
        val count = if (work && !low) 4 else 1
        repeat(count) { i ->
            val t = ((age - i * 135) / 650f).coerceIn(0f, 1f)
            if (age < i * 135L) return@repeat
            val x = if (count == 1) 320f else 111 + i * 140f
            val y = if (low) 155f else 159 - (1 - t) * (1 - t) * 206
            art.rotated(g, Sprite.GLINT, x, y, 79, 79, if (low) 0f else age / 10f + i * 17)
            equipment.drop(g, i, x, y, 2.52f, if (low) 0f else (1 - t) * (1 - t) * 60)
        }
        gilded(g, 219, 190, 202, 21, 0xf0912404.toInt())
        centered(g, text("jackpot"), 320, 196, 1.21f, 191, 0xffffdc51.toInt(), true)
        pose.popPose()
    }

    private fun tr(key: String, vararg args: Any) = EasterEggClient.component("gt_shanhai.culture.skeleton.$key", *args)

    private fun signal(g: GuiGraphics, age: Long, low: Boolean) {
        g.fillGradient(0, 0, 640, 360, 0xff251925.toInt(), D.SPACE)
        for (y in 1..360 step 5) g.fill(0, y, 640, y + 1, 0x52000000)
        val step = if (low) 0 else (age / 96).toInt()
        for (i in 0 until 14) {
            val y = (i * 43 + step * 71) % 354
            val x = (i * 223 + step * 61) % 409
            g.fill(x, y, (x + 94 + i * 13).coerceAtMost(640), y + 1 + i % 5,
                if (i % 4 == 0) 0x6cad697d else 0x487caf9e)
        }
    }

    private fun correction(g: GuiGraphics) {
        g.fillGradient(0, 0, 640, 360, D.SPACE, D.HEADER)
        D.box(g, 66, 62, 508, 235, D.PANEL, D.LINE, 5f)
        g.fill(66, 62, 574, 63, D.CYAN)
        g.drawString(font, text("correction_title"), 87, 86, D.CYAN, false)
        g.fill(87, 104, 552, 105, D.LINE)
        var y = 122
        script.correction.take(5).forEach { key ->
            val lines = font.split(text(key), 457)
            lines.forEach { line ->
                g.drawString(font, line, 87, y, D.TEXT, false)
                y += 11
            }
            y += 10
        }
        val signature = text(script.correction[5])
        g.drawString(font, signature, 552 - font.width(signature), 251, D.CYAN, false)
        centered(g, text(script.correction[6]), 320, 278, .83f, 457, D.MUTED)
    }

    private fun gilded(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, inside: Int) {
        g.fill(x + 2, y + 3, x + w + 2, y + h + 3, 0xb8040301.toInt())
        g.fillGradient(x, y, x + w, y + h, 0xffffe590.toInt(), 0xffa54206.toInt())
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, inside)
        g.fill(x, y, x + 6, y + 5, 0xfffff0b1.toInt())
        g.fill(x + w - 6, y, x + w, y + 5, 0xfffff0b1.toInt())
    }

    private fun centered(g: GuiGraphics, label: Component, x: Int, y: Int, size: Float,
                         maxWidth: Int, color: Int, shadow: Boolean = false) {
        val span = font.width(label)
        val fit = minOf(size, maxWidth.toFloat() / span.coerceAtLeast(1))
        g.pose().pushPose()
        g.pose().translate(x - span * fit / 2, y.toFloat(), 0f)
        g.pose().scale(fit, fit, 1f)
        g.drawString(font, label, 0, 0, color, shadow)
        g.pose().popPose()
    }

    private inline fun clip(g: GuiGraphics, box: Box, render: () -> Unit) {
        g.enableScissor(sx(box.x), sy(box.y), sx(box.x + box.w), sy(box.y + box.h))
        try {
            render()
        } finally {
            g.disableScissor()
        }
    }

    private fun cue(cue: Cue) {
        audio.play(cue)
        if (cue == Cue.SIGNAL) {
            armed = false
            heat.close()
            press.close()
            art.release()
        }
    }

    override fun onClose() {
        if (disposed) {
            finish()
            return
        }
        playing.skip(elapsed(), ::cue)
        if (playing.phase == Phase.CLOSED) finish()
    }

    private fun finish() {
        val client = minecraft ?: return
        release()
        if (client.screen === this) ForgeHooksClient.popGuiLayer(client)
    }

    override fun removed() = release()

    fun release() {
        if (disposed) return
        disposed = true
        playing.close()
        audio.stop()
        heat.close()
        press.close()
        art.release()
        StarHarvesterOpening.released(this)
    }

    override fun isPauseScreen() = false

    companion object {
        private const val ROW_HEIGHT = 16
        private const val WORK_X = 320
        private const val WORK_Y = 289
        private const val WORK_RADIUS = 43.0
        private val STAMP_HIT = Rect(-24.0, -24.0, 48.0, 48.0)
        private val REWARD_COLORS = intArrayOf(0xffffe380.toInt(), 0xffa6f03e.toInt(), 0xfffa87ff.toInt(), 0xffff9259.toInt())

        fun workHit(x: Double, y: Double, width: Float, height: Float): Boolean {
            val dx = (x - WORK_X) / (width * WORK_RADIUS)
            val dy = (y - WORK_Y) / (height * WORK_RADIUS)
            return dx * dx + dy * dy <= 1
        }
    }
}
