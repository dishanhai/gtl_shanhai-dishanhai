package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.common.machine.starlifter.EngineeringRecognition.Event
import net.minecraft.network.chat.Component
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import java.util.Locale

internal class StellarTrainingNarrative {
    enum class Address(val source: String) {
        INDUCTION("training_center"), GRADUATION("heavy_industries")
    }

    enum class Moment(val variants: Int = 1, val recognition: Event? = null) {
        ARRIVAL, RETURN(2), ASSISTED(2), INDEPENDENT, DISCOVERED,
        RECOVERED(recognition = Event.PRACTICE_RESUMED), LESSON_VERIFIED,
        CERTIFICATE_VERIFIED, ASSESSMENT_VERIFIED, GRADUATED(recognition = Event.TRAINING_COMPLETE),
        PAUSED, RESUMED, LEAVING, INDUCTED(recognition = Event.INDUCTION)
    }

    data class Notice(val moment: Moment, val variant: Int, val tick: Long) {
        fun text(): Component = moment.recognition?.let(EngineeringRecognition::inline)
            ?: StellarTrainingDesk.text("narrative." + moment.name.lowercase(Locale.ROOT) + "." + variant)
    }

    private val history = ArrayDeque<Notice>()
    private val lastSeen = java.util.EnumMap<Moment, Notice>(Moment::class.java)
    val recent get() = history.lastOrNull()
    fun review(): List<Notice> = history.toList().asReversed()

    fun snapshot(): ListTag = ListTag().also { tag ->
        for (notice in history) tag.add(CompoundTag().apply {
            putString("Moment", notice.moment.name)
            putInt("Variant", notice.variant)
        })
    }

    fun restore(tag: ListTag) {
        for (entry in tag.takeLast(MAX_NOTICES)) {
            val saved = entry as CompoundTag
            val moment = Moment.entries.firstOrNull { it.name == saved.getString("Moment") } ?: continue
            val notice = Notice(moment, saved.getInt("Variant").coerceIn(1, moment.variants), -200)
            history.addLast(notice)
            lastSeen[moment] = notice
        }
    }

    fun post(moment: Moment, tick: Long) {
        val previous = lastSeen[moment]
        if (previous != null && tick - previous.tick < 160) return
        val notice = Notice(moment, ((previous?.variant ?: 0) % moment.variants) + 1, tick)
        lastSeen[moment] = notice
        if (history.size == MAX_NOTICES) history.removeFirst()
        history.addLast(notice)
    }

    companion object {
        private const val MAX_NOTICES = 32
        fun phase(phase: StellarTrainingEngine.Phase): Component =
            StellarTrainingDesk.text("phase." + phase.name.lowercase(Locale.ROOT))
    }
}
