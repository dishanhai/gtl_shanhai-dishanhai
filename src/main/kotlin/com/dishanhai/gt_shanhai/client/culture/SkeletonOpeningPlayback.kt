// Author: dishanhai
package com.dishanhai.gt_shanhai.client.culture

import com.dishanhai.gt_shanhai.common.easteregg.EasterEggManager
import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.Pulse
import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.Timing
import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.SceneNotice as Event
import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.SceneTrigger as Trigger
import kotlin.random.Random

internal data class SkeletonOpeningScript(
    val logoClicks: Int, val logoGap: Long, val titleAt: Long, val gearAt: Long, val riseAt: Long,
    val danceAt: Long, val buttonAt: Long, val correctionAt: Long, val correctionDuration: Long,
    val voiceAt: List<Long>, val left: List<String>, val right: List<String>, val slogans: List<String>,
    val tooltip: List<String>, val correction: List<String>,
    val notices: Map<Event, Timing>, val pulses: List<Pulse>,
) {
    companion object {
        fun compiled(): SkeletonOpeningScript? {
            val data = EasterEggManager.snapshot ?: return null
            val scene = data.catalog().scene() ?: return null
            val t = scene.timings()
            val lines = scene.lines().map { group ->
                group.map { EasterEggManager.string(data, it) ?: return null }
            }
            return SkeletonOpeningScript(t[0].toInt(), t[1], t[2], t[3], t[4], t[5], t[6], t[7], t[8],
                t.subList(9, 13), lines[0], lines[1], lines[2], lines[3], lines[4], scene.notices(), scene.pulses())
        }
    }
}

internal class SkeletonOpeningClicks {
    private var last = -1L
    private var lastPress = 0L
    private var count = 0

    fun press(now: Long, mousePress: Long, script: SkeletonOpeningScript): Boolean {
        if (mousePress == lastPress) return false
        if (last < 0 || now < last || now - last > script.logoGap || mousePress != lastPress + 1) count = 0
        last = now
        lastPress = mousePress
        if (++count < script.logoClicks) return false
        count = 0
        return true
    }
}

internal class SkeletonOpeningPlayback(val script: SkeletonOpeningScript, private val random: Random) {
    enum class Phase { AD, SIGNAL, CORRECTION, CLOSED }
    enum class Target { WORK, CHAIR, SKELETON, LEFT_GEAR, RIGHT_GEAR, STAMP, CLAIM_LEFT, CLAIM_RIGHT, CLOSE }
    enum class Cue { HIT, LOOT, RISE, MUSIC, VOICE_1, VOICE_2, VOICE_3, VOICE_4, WIN, COIN, PROMOTION, SIGNAL }
    private data class TimedCue(val at: Long, val cue: Cue, val window: Long = 0)

    private val intro = listOf(TimedCue(script.titleAt, Cue.HIT, 650), TimedCue(script.gearAt, Cue.LOOT, 650),
        TimedCue(script.riseAt, Cue.RISE, 650), TimedCue(script.danceAt, Cue.MUSIC)) +
        script.voiceAt.zip(listOf(Cue.VOICE_1, Cue.VOICE_2, Cue.VOICE_3, Cue.VOICE_4)) { at, cue ->
            TimedCue(at, cue, 1_750)
        }
    private var nextCue = 0
    private var clickedSkeleton = 0
    private var stareUntil = 0L
    private var chairUntil = 0L
    private var workUntil = 0L
    private var claimUntil = 0L
    private var claimedTarget: Target? = null
    private var workStarted = -1L
    private var stampStarted = -1L
    private var lootStarted = -1L
    private var lastActivity = script.danceAt
    private var hover: Target? = null
    private var hoverSince = 0L
    private var lastHoverAge = 0L
    private var lastIdleAge = 0L
    private var lastRandomSlot = 0L
    private var lastClick = -5_000L
    private var consecutive = 0
    private var musicEpoch = script.danceAt
    private var endStarted = 0L
    private var sloganSlot = -1L
    private var sloganIndex = 0
    private val events = SkeletonOpeningEvents(random, script)
    var phase = Phase.AD
        private set
    var inspected: Target? = null
        private set

    fun update(elapsed: Long, sound: (Cue) -> Unit) {
        if (phase == Phase.AD) {
            if (workUntil != 0L && elapsed >= workUntil) {
                cut(elapsed, sound)
                return
            }
            while (nextCue < intro.size && intro[nextCue].at <= elapsed) {
                val cue = intro[nextCue++]
                if (cue.window == 0L || elapsed - cue.at <= cue.window) {
                    if (cue.cue == Cue.MUSIC) musicEpoch = elapsed
                    sound(cue.cue)
                }
            }
            events.update(elapsed)
            if (chairUntil != 0L && elapsed >= chairUntil) {
                chairUntil = 0
                events.show(Event.DISMISSAL, elapsed)
            }
            if (claimUntil != 0L && elapsed >= claimUntil) {
                claimUntil = 0
                claimedTarget = null
                events.show(Event.RECLAIM, elapsed)
            }
            if (workStarted >= 0) {
                if (elapsed >= workStarted + events.duration(Event.JACKPOT)) events.show(Event.WITHDRAWAL, elapsed)
                return
            }
            val idleAge = idleAge(elapsed)
            events.trigger(Trigger.IDLE, lastIdleAge, idleAge, elapsed)
            lastIdleAge = idleAge
            val hoverAge = elapsed - hoverSince
            if (hover == Target.LEFT_GEAR || hover == Target.RIGHT_GEAR) {
                events.trigger(Trigger.HOVER, lastHoverAge, hoverAge, elapsed)
            }
            lastHoverAge = hoverAge
            val slot = (elapsed - script.danceAt) / 6_700
            if (slot > lastRandomSlot) {
                lastRandomSlot = slot
                events.trigger(Trigger.RANDOM, 0, 1, elapsed)
            }
        } else if (phase == Phase.SIGNAL && elapsed >= endStarted + script.correctionAt) {
            phase = Phase.CORRECTION
        } else if (phase == Phase.CORRECTION && elapsed >= endStarted + script.correctionAt + script.correctionDuration) {
            close()
        }
    }

    fun available(target: Target, elapsed: Long): Boolean {
        if (target != Target.CLOSE && (phase != Phase.AD || workUntil != 0L)) return false
        return when (target) {
            Target.WORK -> elapsed >= script.buttonAt
            Target.CHAIR, Target.SKELETON, Target.CLAIM_LEFT, Target.CLAIM_RIGHT -> elapsed >= script.danceAt
            Target.LEFT_GEAR, Target.RIGHT_GEAR -> elapsed >= script.gearAt + 450
            Target.STAMP -> elapsed >= script.titleAt && stampAge(elapsed) !in 0..940
            Target.CLOSE -> phase != Phase.CLOSED
        }
    }

    fun activity(elapsed: Long) {
        lastActivity = elapsed
        lastIdleAge = 0
    }

    fun hover(target: Target?, elapsed: Long) {
        if (target == hover) return
        hover = target
        hoverSince = elapsed
        lastHoverAge = 0
        activity(elapsed)
    }

    fun click(target: Target, elapsed: Long, sound: (Cue) -> Unit) {
        if (!available(target, elapsed)) return
        activity(elapsed)
        if (elapsed - lastClick > 460) consecutive = 0
        lastClick = elapsed
        if (target == Target.STAMP || target == Target.LEFT_GEAR || target == Target.RIGHT_GEAR) {
            val previous = consecutive
            events.trigger(Trigger.SEQUENCE, previous.toLong(), (++consecutive).toLong(), elapsed)
        } else consecutive = 0
        when (target) {
            Target.WORK -> {
                chairUntil = 0
                claimUntil = 0
                claimedTarget = null
                workStarted = elapsed
                lootStarted = elapsed
                inspected = null
                events.show(Event.JACKPOT, elapsed)
                workUntil = elapsed + 3_200
                sound(Cue.WIN)
            }
            Target.CHAIR -> if (chairUntil == 0L && events.show(Event.CHAIR, elapsed)) {
                chairUntil = elapsed + events.duration(Event.CHAIR)
                sound(Cue.PROMOTION)
            }
            Target.SKELETON -> {
                val previous = clickedSkeleton++
                if (events.trigger(Trigger.CLICK, previous.toLong(), clickedSkeleton.toLong(), elapsed) == Event.STARE)
                    stareUntil = elapsed + 1_350
            }
            Target.LEFT_GEAR, Target.RIGHT_GEAR -> {
                inspected = target.takeUnless { inspected == it }
                if (inspected != null && lootAge(elapsed) !in 0..1_700) {
                    lootStarted = elapsed
                    sound(Cue.LOOT)
                }
            }
            Target.STAMP -> if (events.show(Event.STAMP, elapsed)) {
                stampStarted = elapsed
                sound(Cue.HIT)
            }
            Target.CLAIM_LEFT, Target.CLAIM_RIGHT -> if (claimUntil == 0L && events.show(Event.REWARD, elapsed)) {
                claimUntil = elapsed + events.duration(Event.REWARD)
                claimedTarget = target
                sound(Cue.COIN)
            }
            Target.CLOSE -> skip(elapsed, sound)
        }
    }

    fun skip(elapsed: Long, sound: (Cue) -> Unit) {
        if (phase == Phase.AD) cut(elapsed, sound) else close()
    }

    private fun cut(elapsed: Long, sound: (Cue) -> Unit) {
        clear()
        endStarted = elapsed
        phase = Phase.SIGNAL
        sound(Cue.SIGNAL)
    }

    fun close() {
        clear()
        phase = Phase.CLOSED
    }

    private fun clear() {
        events.clear()
        inspected = null
        workUntil = 0
        chairUntil = 0
        claimUntil = 0
        claimedTarget = null
        stareUntil = 0
        workStarted = -1
        lootStarted = -1
        stampStarted = -1
        hover = null
    }

    fun notice() = events.notice
    fun signalAge(elapsed: Long): Long = elapsed - endStarted
    fun idleAge(elapsed: Long): Long = (elapsed - lastActivity).coerceAtLeast(0)
    fun beat(elapsed: Long): Float = (elapsed - musicEpoch) * (144f / 60_000f)
    fun staring(elapsed: Long): Boolean = elapsed < stareUntil
    fun workAge(elapsed: Long): Long = if (workStarted < 0) -1 else elapsed - workStarted
    fun stampAge(elapsed: Long): Long = if (stampStarted < 0) -1 else elapsed - stampStarted
    fun lootAge(elapsed: Long): Long = if (lootStarted < 0) -1 else elapsed - lootStarted
    fun claimed(elapsed: Long) = claimUntil > elapsed
    fun claimed(target: Target, elapsed: Long) = claimedTarget == target && claimed(elapsed)

    fun slogan(elapsed: Long): String {
        val slot = elapsed / 2_650
        if (slot != sloganSlot) {
            sloganIndex = if (sloganSlot < 0) random.nextInt(script.slogans.size)
                else (sloganIndex + 1 + random.nextInt(script.slogans.size - 1)) % script.slogans.size
            sloganSlot = slot
        }
        return script.slogans[sloganIndex]
    }
}
