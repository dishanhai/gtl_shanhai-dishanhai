package com.dishanhai.gt_shanhai.common.machine.primordial.guixu

import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.chat.Component
import java.util.Locale

/** In-memory history for one loaded controller. Sampled with the production snapshot. */
class GuixuEngineeringJournal {
    enum class Kind { STRUCTURE, ENABLED, OPERATION, LINK, FIELD, TIER, SUPPLY, COLLAPSE, RECOVERY }
    enum class Link { UNBOUND, UNLOADED, MISSING, CONFLICT, PENDING, READY }
    enum class Supply { UNKNOWN, SHORT, OK }
    data class Event(val tick: Long, val kind: Kind, val value: Long) {
        fun label(): Component {
            val key = kind.name.lowercase(Locale.ROOT)
            val valueLabel = when (kind) {
                Kind.STRUCTURE -> GuixuArchiveReadouts.text(if (value == 1L) "formed" else "unformed")
                Kind.ENABLED -> GuixuArchiveReadouts.text(if (value == 1L) "event.enabled.on" else "event.enabled.off")
                Kind.OPERATION -> GuixuArchiveReadouts.text("operation.${GuixuOperationState.entries[value.toInt()].name.lowercase(Locale.ROOT)}")
                Kind.LINK -> GuixuArchiveReadouts.text("link_state.${Link.entries[value.toInt()].name.lowercase(Locale.ROOT)}")
                Kind.FIELD -> GuixuArchiveReadouts.text("field_state." + (GuixuContainmentField.Status.entries
                    .getOrNull(value.toInt())?.name?.lowercase(Locale.ROOT) ?: "absent"))
                Kind.SUPPLY -> GuixuArchiveReadouts.text("supply.${Supply.entries[value.toInt()].name.lowercase(Locale.ROOT)}")
                else -> value
            }
            return GuixuArchiveReadouts.text("event.row", tick, GuixuArchiveReadouts.text("event.$key", valueLabel))
        }
    }

    private data class Sample(val formed: Boolean, val status: GuixuArStatus, val link: Link, val supply: Supply, val tier: Long)
    private var last: Sample? = null
    private val events = ArrayDeque<Event>(LIMIT)
    var revision = 0
        private set

    fun sample(tick: Long, formed: Boolean, status: GuixuArStatus, link: Link, supply: Supply, tier: Long) {
        if (!status.known()) return
        val previous = last
        last = Sample(formed, status, link, supply, tier)
        if (previous == null) return
        fun record(kind: Kind, value: Long) {
            if (events.size == LIMIT) events.removeFirst()
            events.addLast(Event(tick, kind, value))
            revision++
        }
        val before = previous.status
        if (previous.formed != formed) record(Kind.STRUCTURE, if (formed) 1 else 0)
        if (before.enabled() != status.enabled()) record(Kind.ENABLED, if (status.enabled()) 1 else 0)
        if (before.operation() != status.operation()) record(Kind.OPERATION, status.operation().toLong())
        if (previous.link != link) record(Kind.LINK, link.ordinal.toLong())
        if (before.containment() != status.containment()) record(Kind.FIELD, status.containment().toLong())
        if (previous.tier != tier && tier > 1) record(Kind.TIER, tier)
        if (previous.supply != supply && supply != Supply.UNKNOWN) record(Kind.SUPPLY, supply.ordinal.toLong())
        if (before.lockSeconds() == 0 && status.lockSeconds() > 0) record(Kind.COLLAPSE, status.lockSeconds().toLong())
        if (before.lockSeconds() > 0 && status.lockSeconds() == 0) record(Kind.RECOVERY, 0)
    }

    fun write(buffer: FriendlyByteBuf) {
        buffer.writeVarInt(events.size)
        for (event in events.reversed()) {
            buffer.writeVarLong(event.tick)
            buffer.writeEnum(event.kind)
            buffer.writeLong(event.value)
        }
    }

    companion object {
        private const val LIMIT = 32
        fun read(buffer: FriendlyByteBuf): List<Event> =
            List(buffer.readVarInt()) { Event(buffer.readVarLong(), buffer.readEnum(Kind::class.java), buffer.readLong()) }
    }
}
