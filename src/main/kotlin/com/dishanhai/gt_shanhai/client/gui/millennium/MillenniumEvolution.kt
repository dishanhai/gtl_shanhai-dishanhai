package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Research
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWork
import net.minecraft.network.chat.Component

private val ordinal = listOf("–", "Ⅰ", "Ⅱ", "Ⅲ", "Ⅳ", "Ⅴ", "Ⅵ")

internal fun gradeNumber(grade: Int) = ordinal.getOrElse(grade) { ordinal.first() }
internal fun gradeName(grade: Int) = techText("grade.$grade", gradeNumber(grade))
internal fun protection(grade: Int) = techText(if (grade >= 4) "shielded" else "hazard")
internal fun stellarName(grade: Int) = techText("stellar.name.$grade")

/** Never use the next research quote to change the installed star, shield or tuning. */
internal class MillenniumStar(private val work: MillenniumWork) {
    val grade = work.grade()
    val destination = work.target().takeIf { work.building() }
    val profile = work.profile().takeIf { grade == 6 }
    val shielded = work.shielded()
    val held = destination != null && !work.running()

    fun current() = techText("stellar.current", gradeNumber(grade), stellarName(grade))
    fun change(): Component? = destination?.let {
        techText(if (held) "stellar.hold" else "stellar.change", stellarName(it),
            100 * work.ticks() / work.duration())
    }
    fun tuning(): Component? = profile?.let {
        techText("stellar.tuning", techText("profile.$it"), techText("stellar.tone.$it"))
    }
    fun overview() = listOfNotNull(current(), change(), protection(grade), tuning())
}

private fun seconds(ticks: Int): String {
    val tenths = (ticks.coerceAtLeast(0) + 1) / 2
    return if (tenths % 10 == 0) (tenths / 10).toString() else "${tenths / 10}.${tenths % 10}"
}

/** The archive determines what is installed. A legacy ring may predate all thirteen studies. */
internal class MillenniumEvolution(record: Research) {
    val work = record.work()
    val star = MillenniumStar(work)
    val grade = work.grade()
    val count = Integer.bitCount(record.current().mask())
    val active = work.busy()
    val complete = count == MillenniumTech.nodes().size
    val target = when {
        active -> work.target()
        complete -> grade
        else -> MillenniumWork.next(grade, count)
    }
    val duration = when {
        active -> work.duration()
        complete -> 0
        else -> MillenniumWork.duration(grade, count)
    }
    val building = target > grade
    val materials get() = if (building) MillenniumWork.materials(target) else emptyMap<String, Int>()

    fun forecast(): Component = if (building)
        techText("build", gradeName(target), seconds(duration)) else techText("ordinary", seconds(duration))

    fun clock() = techText("timer", 100 * work.ticks() / duration.coerceAtLeast(1), seconds(duration - work.ticks()))
    fun state() = techText("work." + work.state())
    fun shortage(): Component? = if (work.state() == "material" && work.missing().isNotBlank() && work.remaining() > 0)
        techText("shortage", Component.translatable(work.missing()), work.remaining()) else null
}

/** Technology feedback is purely illustrative. No pulse ever changes a node's authorization or badge. */
internal data class MillenniumPulse(val grade: Int, val id: String, val phase: Double) {
    private fun branch() = if (id == "x") 'c' else id[0]
    private fun segment(start: Double, span: Double) = ((phase - start) / span).takeIf { it in 0.0..1.0 }

    fun light(node: String): Double {
        val t = when (grade) {
            1, 2 -> phase.takeIf { node == id }
            3 -> if (node == id) segment(.38, .62) else null
            4 -> if (node[0] != branch()) null else segment(when (node.last()) {
                '1' -> .08
                '4' -> .60
                else -> .34
            }, .4)
            5 -> when {
                node == "x" -> segment(.48, .52)
                node == id || node.last() == '4' -> segment(.0, .38)
                else -> null
            }
            6 -> segment(when (node.last()) {
                'x' -> .0
                '4' -> .24
                '1' -> .65
                else -> .44
            }, .35)
            else -> null
        } ?: return 0.0
        return 4 * t * (1 - t)
    }

    /** A short tapered tail follows the observed pulse. It cannot lead the pulse or bridge gaps. */
    fun trail(head: Double, point: Double, length: Double): Double {
        val behind = if (grade == 6) point - head else head - point
        if (behind < 0.0 || length <= 0.0) return 0.0
        val strength = (1.0 - behind * length / 24.0).coerceAtLeast(0.0)
        return strength * strength
    }

    /** Normalized position on an existing link, or no light on this link. */
    fun flow(from: String?, to: String): Double? = when (grade) {
        3 -> if (to == id) segment(.0, .55) else null
        4 -> if (to[0] != branch()) null else segment(when {
            from == null -> .0
            to.last() == '4' -> .45
            else -> .2
        }, .33)
        5 -> if (to == "x") segment(.12, .55) else null
        6 -> segment(when {
            to == "x" -> .04
            to.last() == '4' -> .29
            from != null -> .5
            else -> .71
        }, .29)?.let { 1.0 - it }
        else -> null
    }
}

internal class MillenniumTechMotion {
    private var selectedAt: Long? = null
    private var current: MillenniumWork? = null
    private var observedAt = 0L
    private var from = 0.0

    fun select(now: Long) { selectedAt = now }

    private fun phase(now: Long, work: MillenniumWork): Double {
        val t = ((now - observedAt) / 190.0).coerceIn(0.0, 1.0)
        return from + (work.fraction() - from) * t
    }

    fun frame(work: MillenniumWork?, selected: String, now: Long, reduced: Boolean): MillenniumPulse? {
        if (reduced || work == null || work.busy() && work.state() != "running") {
            selectedAt = null
            current = null
            return null
        }
        if (!work.busy()) {
            current = null
            val start = selectedAt ?: return null
            val t = (now - start) / 1_360.0
            return if (t in 0.0..1.0) MillenniumPulse(work.grade(), selected, t) else null
        }
        selectedAt = null
        val previous = current
        if (work != previous) {
            // Interpolate only between two confirmed samples. Never extrapolate across a hold.
            from = if (previous != null && work.id() == previous.id() && work.ticks() >= previous.ticks())
                phase(now, previous) else work.fraction().toDouble()
            current = work
            observedAt = now
        }
        return MillenniumPulse(work.target(), work.node(), phase(now, work))
    }
}
