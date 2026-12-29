package com.dishanhai.gt_shanhai.common.machine.starfall

import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Action
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearPulse.*
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.*
import net.minecraft.resources.ResourceLocation

internal data class StarfallSite(val dimension: ResourceLocation, val position: Long)

/** Only the gate crossing hands work to the world clock. An unloaded console can never charge. */
internal class StarfallStation(val campaign: StarfallCampaign, val site: StarfallSite) {
    var phase = Phase.IDLE
    var spectrum = 0
    var charged = 0
    var pulse = 0
    var cooldown = 0
    var plan: Plan? = null
    var receipt: Plan? = null
    var blocked = Notice.NONE
    var lastTick = -1L

    fun reserving() = phase == Phase.CHARGING || phase == Phase.PAUSED || phase == Phase.PULSE ||
        phase == Phase.TRANSIT && pulse < IMPACT_TICK

    fun start(now: Long, order: StarfallOrder, quoted: Plan?, pay: (Plan) -> Notice): Notice {
        if (phase != Phase.IDLE || lastTick >= now) return Notice.BUSY
        if (order.action() != Action.FIRE || quoted == null) return Notice.STALE
        val fresh = campaign.quote(order)
        if (fresh.plan == null || fresh.plan != quoted) return Notice.STALE
        val result = pay(fresh.plan)
        if (result != Notice.NONE) return result
        lastTick = now
        charged = 1
        plan = fresh.plan
        move(Phase.CHARGING)
        return Notice.STARTED
    }

    fun control(action: Action, value: Int): Notice = when {
        action == Action.PAUSE && phase == Phase.CHARGING -> {
            move(Phase.PAUSED)
            Notice.PAUSED
        }
        action == Action.RESUME && phase == Phase.PAUSED -> {
            move(Phase.CHARGING)
            Notice.RESUMED
        }
        action == Action.CANCEL && reserving() && phase != Phase.TRANSIT -> {
            reset()
            Notice.CANCELLED
        }
        action == Action.SPECTRUM && phase == Phase.IDLE && value in StarfallView.SPECTRA.indices -> {
            spectrum = value
            campaign.revision++
            Notice.SELECTED
        }
        else -> Notice.BUSY
    }

    /** Called once per real world tick from the matching console. A full capacitor needs no further EU. */
    fun local(now: Long, check: (deep: Boolean) -> Notice, pay: () -> Notice): Boolean {
        if (lastTick >= now || phase != Phase.CHARGING && phase != Phase.PULSE) return false
        val cost = checkNotNull(plan)
        val gap = phase == Phase.PULSE && now - lastTick != 1L
        lastTick = now
        if (gap) interrupt(Notice.CONSOLE)
        if (phase == Phase.CHARGING) {
            if (charged < cost.ticks()) {
                blocked = check(false)
                if (blocked == Notice.NONE) blocked = pay()
                if (blocked != Notice.NONE) return false
                charged++
                if (charged < cost.ticks()) return true
            }
            blocked = check(true)
            if (blocked == Notice.NONE) move(Phase.PULSE)
        } else {
            val status = check(pulse + 1 == GATE_TICK)
            if (status != Notice.NONE) interrupt(status)
            else if (++pulse == GATE_TICK) move(Phase.TRANSIT)
        }
        return true
    }

    /** Server-end watchdog handles lost controllers and completes committed flights without chunk tickets. */
    fun world(now: Long): Boolean {
        if (lastTick >= now) return false
        when (phase) {
            Phase.CHARGING -> { blocked = Notice.CONSOLE; return false }
            Phase.PULSE -> interrupt(Notice.CONSOLE)
            Phase.TRANSIT -> {
                pulse++
                if (pulse == IMPACT_TICK) {
                    campaign.impact(this)
                    receipt = plan
                }
                if (pulse == DURATION_TICKS) {
                    cooldown = checkNotNull(plan).cooldown()
                    move(Phase.COOLING)
                }
            }
            Phase.COOLING -> if (--cooldown == 0) reset()
            else -> return false
        }
        lastTick = now
        return true
    }

    private fun interrupt(reason: Notice) {
        pulse = 0
        move(Phase.CHARGING)
        blocked = reason
    }

    private fun reset() {
        plan = null
        charged = 0
        pulse = 0
        cooldown = 0
        move(Phase.IDLE)
    }

    private fun move(next: Phase) {
        phase = next
        blocked = Notice.NONE
        campaign.revision++
    }
}
