// Author: dishanhai
package com.dishanhai.gt_shanhai.client.culture

import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.SceneNotice as Event
import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.SceneTrigger as Trigger
import kotlin.random.Random

/** Scene lane priorities, limits and input milestones come from the compiled scene. */
internal class SkeletonOpeningEvents(random: Random, script: SkeletonOpeningScript) {
    data class Notice(val event: Event, val expires: Long)

    private val entropy = Random(random.nextInt())
    private val definitions = script.notices
    private val rules = script.pulses.groupBy { it.trigger() }.mapValues { (_, rows) ->
        rows.sortedByDescending { definitions.getValue(it.notice()).priority() }
    }

    private val counts = IntArray(Event.entries.size)
    private val last = LongArray(Event.entries.size)
    var notice: Notice? = null
        private set

    fun duration(event: Event) = definitions.getValue(event).duration()

    fun trigger(trigger: Trigger, previous: Long, current: Long, time: Long): Event? {
        for (rule in rules[trigger].orEmpty()) {
            if (rule.threshold() <= previous || rule.threshold() > current) continue
            if ((rule.probability() == 1.0 || entropy.nextDouble() < rule.probability()) && show(rule.notice(), time))
                return rule.notice()
        }
        return null
    }

    fun show(event: Event, now: Long): Boolean {
        update(now)
        val index = event.ordinal
        val timing = definitions.getValue(event)
        if (counts[index] >= timing.limit() || counts[index] > 0 && now - last[index] < timing.cooldown() ||
            (notice?.let { definitions.getValue(it.event).priority() } ?: -1) > timing.priority()) return false
        counts[index]++
        last[index] = now
        notice = Notice(event, now + timing.duration())
        return true
    }

    fun update(now: Long) {
        if (notice?.let { now >= it.expires } == true) notice = null
    }

    fun clear() { notice = null }
}
