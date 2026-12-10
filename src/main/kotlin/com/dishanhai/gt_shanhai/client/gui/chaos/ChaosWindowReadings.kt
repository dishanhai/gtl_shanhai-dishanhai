package com.dishanhai.gt_shanhai.client.gui.chaos

import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import net.minecraft.network.chat.Component

/** A settled *server sampling window*, not a rate inferred from two client packets. */
internal class ChaosWindowReadings private constructor(val state: State, private val data: CompoundTag?) {
    enum class State(val key: String) {
        MISSING("missing"), STALE("stale"), INVALIDATED("invalidated"), INACTIVE("inactive"),
        COMMISSIONING("commissioning"), SETTLED("settled")
    }

    fun quantity(key: String): Int? =
        data?.takeIf { state == State.SETTLED && it.contains(key, Tag.TAG_INT.toInt()) }
            ?.getInt(key)?.takeIf { it >= 0 }

    fun reading(key: String): Component = quantity(key)?.let { Component.literal(it.toString()) }
        ?: chaosText("workbench.unreported")

    fun transition(first: String, last: String): Component {
        val a = quantity(first) ?: return chaosText("workbench.unreported")
        val b = quantity(last) ?: return chaosText("workbench.unreported")
        return chaosText("ops.transition", a, b)
    }

    fun note(): Component = chaosText("ops.window." + state.key)
    fun period(): Int? = data?.getInt("periodTicks")?.takeIf { it > 0 }

    companion object {
        fun from(live: TerminalTelemetry, now: Long): ChaosWindowReadings {
            if (!live.data.contains("workWindow", Tag.TAG_COMPOUND.toInt())) return ChaosWindowReadings(State.MISSING, null)
            val w = live.data.getCompound("workWindow")
            if (!w.contains("v", Tag.TAG_INT.toInt()) || w.getInt("v") != 1 ||
                !w.contains("tick", Tag.TAG_LONG.toInt()) || !w.contains("periodTicks", Tag.TAG_INT.toInt()) ||
                w.getInt("periodTicks") <= 0) return ChaosWindowReadings(State.MISSING, null)
            if (!live.controllerCurrent(now) || !live.fresh(now) || w.getLong("tick") != live.sampled)
                return ChaosWindowReadings(State.STALE, null)
            val state = when(w.getString("status")) {
                "inactive" -> State.INACTIVE
                "commissioning" -> State.COMMISSIONING
                "settled" -> if (live.data.getBoolean("formed")) State.SETTLED else State.INVALIDATED
                else -> State.MISSING
            }
            return ChaosWindowReadings(state, w.takeUnless { state == State.MISSING })
        }
    }
}
