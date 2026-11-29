package com.dishanhai.gt_shanhai.common.machine.starlifter

import net.minecraft.core.GlobalPos
import java.util.UUID
import java.util.function.BiFunction

internal class StellarLegacySchedule {
    enum class Outcome { INELIGIBLE, CHECKED, SEARCHED }

    private val next = HashMap<UUID, Long>()
    private val pending = LinkedHashMap<UUID, LinkedHashSet<GlobalPos>>()

    fun offer(owner: UUID, address: GlobalPos, now: Long) {
        if (now >= (next[owner] ?: 0)) pending.getOrPut(owner, ::LinkedHashSet).add(address)
    }

    fun drain(now: Long, interval: Long, attempt: BiFunction<UUID, Set<GlobalPos>, Outcome>) {
        var searches = 0
        val iterator = pending.iterator()
        repeat(2) {
            if (searches == 1 || !iterator.hasNext()) return
            val (owner, addresses) = iterator.next()
            iterator.remove()
            val state = attempt.apply(owner, addresses)
            if (state != Outcome.INELIGIBLE) next[owner] = now + interval
            if (state == Outcome.SEARCHED) searches++
        }
    }

    fun disconnect(owner: UUID) {
        pending.remove(owner)
        // Offline players keep their elapsed cooldown but never queue missed checks.
    }
}
