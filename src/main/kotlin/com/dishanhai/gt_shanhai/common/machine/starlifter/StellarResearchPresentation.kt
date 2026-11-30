package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ResearchEffect
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import net.minecraft.network.chat.Component
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundEvent
import java.math.BigInteger
import java.util.Locale

internal class StellarResearchPresentation {
    enum class Kind { UNLOCK, PROMOTION, OMEGA, LEGACY, ADVANCED, ASCENSION, CERTIFICATION }
    enum class Beat { SIGNAL, VERIFY, CONVERGE, REVEAL, RESULT, DIALOGUE }

    data class Event(val kind: Kind, val started: Long, val stage: Int, val ids: Set<String> = emptySet(),
                     val legacy: CompoundTag? = null, val receipt: CompoundTag? = null, val previousCap: Long = 0,
                     val count: Long = 0, val capacity: Long = 0, val points: BigInteger = BigInteger.ZERO,
                     val replayed: Boolean = false) {
        val roles = receipt?.getList("roles", Tag.TAG_COMPOUND.toInt())?.takeUnless { it.isEmpty() }
        val tier = receipt?.getInt(if (kind == Kind.CERTIFICATION) "tier" else "depth") ?: 0
        val timeline = when {
            kind == Kind.PROMOTION && stage in 4..12 && stage % 4 == 0 -> 8
            kind == Kind.UNLOCK && count > 1 -> 7
            else -> kind.ordinal
        }
        val profileName = when (kind) {
            Kind.CERTIFICATION -> "stellar.research.motion.certification.$tier"
            Kind.PROMOTION -> "stellar.research.motion.promotion.$stage"
            Kind.OMEGA -> "stellar.research.motion.omega"
            Kind.ASCENSION -> "stellar.research.motion.legacy.ascension"
            Kind.ADVANCED, Kind.LEGACY -> "stellar.research.motion.legacy"
            Kind.UNLOCK -> "stellar.research.motion.unlock"
        }
    }

    class Frame {
        val values = DoubleArray(11)
        val progress get() = values[0]
        val beat get() = Beat.entries[values[1].toInt()]
        val fraction get() = values[2]
        val role get() = values[3].toInt()
        val stageReveal get() = values[4].toInt()
        val capacity get() = values[5].toLong()
        val charge get() = values[6]
        val wave get() = values[7]
        val dim get() = values[8]
        val camera get() = values[9].toInt()
        val sound get() = values[10].toInt()
    }

    var current: Event? = null
        private set
    val frame = Frame()
    private var levels: CompoundTag? = null
    private var stage = -1
    private var seenCertifications = 0
    private var lastReceipts: CompoundTag? = null
    private var lastResearch: CompoundTag? = null
    private var lastLegacy: CompoundTag? = null
    private var spent = BigInteger.ZERO
    private var legacyId: java.util.UUID? = null
    val hasObservedLegacy get() = legacyId != null
    val observedLevels get() = levels
    private var baseline = false
    private var soundPlayed = -1
    private var queued: Event? = null
    var cameraTaken = false

    fun observe(state: CompoundTag, research: CompoundTag, ceremonies: CompoundTag, legacy: CompoundTag, now: Long,
                justActivated: Boolean, previousLevels: CompoundTag? = null): Event? {
        if (!state.contains("stage") || !research.contains("levels") || !ceremonies.contains("certifications")) return null
        val actualStage = state.getInt("stage")
        if (actualStage == stage && research === lastResearch && ceremonies === lastReceipts && legacy === lastLegacy) return null
        lastResearch = research
        lastReceipts = ceremonies
        lastLegacy = legacy
        val actualLevels = research.getCompound("levels")
        val certifications = ceremonies.getCompound("certifications")
        var received = 0
        var newest = 0
        for (tier in 1..4) {
            if (!certifications.contains(tier.toString())) continue
            val bit = 1 shl tier
            received = received or bit
            if (seenCertifications and bit == 0) newest = tier
        }
        val certification = if ((!baseline && !justActivated) || newest == 0) null
            else datedEvent(certifications.getCompound(newest.toString()), true, now)
        val actualSpent = research.getString("spent").toBigIntegerOrNull() ?: BigInteger.ZERO
        val actualLegacy = if (legacy.getBoolean("Claimed") && legacy.hasUUID("Event")) legacy.getUUID("Event") else null
        val paid = (actualSpent - spent).max(BigInteger.ZERO)
        val knownLevels = levels ?: previousLevels
        val transition = when {
            !baseline && certification != null -> certification
            !baseline && knownLevels == null -> null
            baseline && actualLegacy != null && actualLegacy != legacyId -> legacyEvent(legacy, now)
            baseline && actualStage > stage && ceremonies.getCompound("promotions").contains(actualStage.toString()) ->
                datedEvent(ceremonies.getCompound("promotions").getCompound(actualStage.toString()), false, now)
            certification != null -> certification
            actualLevels != knownLevels -> {
                val increased = linkedSetOf<String>()
                var count = 0L
                for (id in actualLevels.allKeys) {
                    val added = actualLevels.getInt(id) - (knownLevels?.getInt(id) ?: 0)
                    if (added <= 0) continue
                    increased.add(id)
                    count += added.toLong()
                }
                if (increased.isEmpty()) null else Event(Kind.UNLOCK, now, actualStage, increased, count = count,
                    points = if (baseline) paid else BigInteger.ZERO)
            }
            else -> null
        }
        stage = actualStage
        seenCertifications = received
        spent = actualSpent
        levels = actualLevels
        legacyId = actualLegacy
        baseline = true
        if (transition?.kind == Kind.UNLOCK && current != null) {
            val previous = queued
            queued = if (previous == null) transition else transition.copy(
                ids = previous.ids + transition.ids, count = previous.count + transition.count,
                points = previous.points + transition.points)
        } else if (transition != null) {
            if (transition != certification) queued = certification
            start(transition)
        }
        return transition
    }

    fun replay(legacy: CompoundTag, now: Long): Event? {
        if (!legacy.getBoolean("Claimed")) return null
        val event = legacyEvent(legacy, now).copy(replayed = true)
        replay(event)
        return event
    }

    fun replay(event: Event) {
        queued = null
        start(event.copy(replayed = true))
    }

    private fun start(event: Event) {
        current = event
        soundPlayed = -1
        cameraTaken = false
    }

    fun sample(now: Long, reduced: Boolean): Double {
        val event = current ?: return 1.0
        val enabled = when (event.kind) {
            Kind.PROMOTION, Kind.OMEGA, Kind.CERTIFICATION -> ResearchEffect.PROMOTION.enabled()
            Kind.LEGACY, Kind.ADVANCED, Kind.ASCENSION -> ResearchEffect.LEGACY.enabled()
            else -> true
        }
        val motion = if (reduced || !enabled) 0f else ShanhaiUiClientConfig.researchMotion()
        StarLifterRust.researchShow(frame.values, now - event.started, event.timeline, motion, event.roles?.size ?: 0, event.stage)
        if (frame.progress >= 1.0) {
            current = null
            queued?.let {
                queued = null
                start(it.copy(started = now))
                return sample(now, reduced)
            }
        } else if (motion > 0 && frame.sound != soundPlayed) {
            soundPlayed = frame.sound
            play(event, frame.sound)
        }
        return frame.progress
    }

    fun skip(): Boolean {
        if (current == null) return false
        current = null
        queued = null
        return true
    }

    private fun play(event: Event, cue: Int) {
        when (event.kind) {
            Kind.UNLOCK -> if (cue == 2 && event.count > 1) StarLifterTerminalSounds.SUCCESS.research(1.15f)
            Kind.PROMOTION, Kind.CERTIFICATION -> when (cue) {
                0 -> StarLifterTerminalSounds.BOOT.research(.82f + event.stage * .022f)
                2 -> audio(SoundEvents.BEACON_POWER_SELECT, .76f + event.stage * .035f)
                3 -> StarLifterTerminalSounds.SUCCESS.research(.88f + event.stage * .016f)
            }
            Kind.OMEGA -> when (cue) {
                0 -> audio(SoundEvents.BEACON_ACTIVATE, .63f)
                2 -> audio(SoundEvents.RESPAWN_ANCHOR_CHARGE, .76f)
                3 -> audio(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, .9f)
            }
            else -> when (cue) {
                0 -> StarLifterTerminalSounds.NAVIGATE.research(legacyPitch(event.legacy!!))
                2 -> audio(SoundEvents.BEACON_POWER_SELECT, legacyPitch(event.legacy!!))
                3 -> if (event.kind == Kind.ASCENSION) audio(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, .85f)
                4 -> if (event.kind == Kind.ASCENSION && event.legacy?.getString("Source") == "minecraft:villager")
                    audio(SoundEvents.VILLAGER_AMBIENT, 1f)
            }
        }
    }

    private fun audio(sound: SoundEvent, pitch: Float) {
        val volume = ShanhaiUiClientConfig.researchVolume()
        if (volume > 0) Minecraft.getInstance().soundManager.play(SimpleSoundInstance.forUI(sound, pitch, volume * .55f))
    }

    private fun legacyPitch(tag: CompoundTag) = when (tag.getString("Source").substringAfter(':')) {
        "dishanhai_fumo" -> .83f
        "beibeipuo_fumo" -> 1.30f
        "dgyjh02804_fumo" -> 1.08f
        else -> .96f
    }

    private fun legacyEvent(tag: CompoundTag, now: Long): Event {
        val kind = when (tag.getString("Tier").lowercase(Locale.ROOT)) {
            "ascension" -> Kind.ASCENSION
            "ordinary" -> Kind.LEGACY
            else -> Kind.ADVANCED
        }
        val ids = tag.getList("Technology", Tag.TAG_STRING.toInt()).mapTo(linkedSetOf(), Tag::getAsString)
        return Event(kind, now, tag.getInt("Stage"), ids, tag, previousCap = tag.getLong("PreviousCap"),
            count = ids.size.toLong(), capacity = tag.getLong("Cap"), points = tag.getString("Points").toBigInteger())
    }

    companion object {
        fun datedEvent(tag: CompoundTag, certification: Boolean, now: Long): Event {
            val stage = tag.getInt("stage")
            val kind = if (certification) Kind.CERTIFICATION else if (stage == 14) Kind.OMEGA else Kind.PROMOTION
            val gate = tag.getString("prerequisite")
            return Event(kind, now, stage, if (gate.isEmpty() || certification) emptySet() else setOf(gate), receipt = tag,
                previousCap = tag.getLong("previousCap"), capacity = tag.getLong("capacity"),
                points = tag.getString("cost").toBigInteger())
        }

        fun source(tag: CompoundTag) = legacy("source." + tag.getString("Source").substringAfter(':'))
        fun dialogue(tag: CompoundTag): Component {
            val source = tag.getString("Source").substringAfter(':')
            val variant = when (tag.getString("Tier").lowercase(Locale.ROOT)) {
                "ordinary", "advanced" -> tag.getInt("Dialogue").toString()
                "ascension" -> "omega"
                else -> "high"
            }
            return legacy("dialogue.$source.$variant")
        }

        fun legacy(key: String, vararg args: Any): Component = Component.translatable(StellarLegacy.TEXT + key, *args)
    }
}
