// Author: dishanhai
package com.dishanhai.gt_shanhai.common.culture

import net.minecraft.core.BlockPos
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.Tag
import net.minecraft.resources.ResourceLocation

/** The memorial projects one reader's verified culture signals and archive receipts. */
internal object GuixuMemorial {
    const val LIMIT = 12_000
    const val MAX_ROWS = LIMIT + 12
    const val PAGE_SIZE = 24
    const val SCHEMA = 1
    const val FIELD = "guixuMemorial"

    enum class State { LOADING, PREVIEW, UNARCHIVED, ARCHIVED, MISSING, FAILED, INCOMPATIBLE, EMPTY }
    enum class Source { JOURNAL, LEGACY_SIGNAL }
    enum class Kind(val key: String, val direct: Boolean, private val receipt: String? = null) {
        ENGINE_LINKED("engine_linked", true),
        NYARLATHOTEP_LINKED("nyarlathotep_linked", true, "cross_domain_acknowledgment"),
        WHITE_HOLE("white_hole", true, "white_address"),
        LINK_REMOVED("link_removed", true),
        BLACK_HOLE("black_hole", false),
        ANNIHILATION("annihilation", false);

        val discoveryId: ResourceLocation? = when (receipt) {
            "cross_domain_acknowledgment" -> ResourceLocation("gt_shanhai", "guixu/ny_linked_archive")
            "white_address" -> ResourceLocation("gt_shanhai", "guixu/white_archive")
            else -> null
        }
        val archiveId: ResourceLocation? = receipt?.let { ResourceLocation("gt_shanhai", "archives/$it") }
    }

    data class Row(val kind: Kind, val tick: Long, val site: CultureHistory.Device? = null,
                   val creative: Boolean = false, val source: Source = Source.JOURNAL)
    data class Receipt(val kind: Kind, val tick: Long)
    data class Snapshot(val state: State, val rows: List<Row> = emptyList(), val receipts: List<Receipt> = emptyList(),
                        val issue: State? = null)
    data class Journal(val rows: List<Row> = emptyList(), val failure: State? = null)

    fun kind(key: String): Kind? = Kind.entries.firstOrNull { it.key == key }
    fun pageCount(size: Int) = maxOf(1, (size + PAGE_SIZE - 1) / PAGE_SIZE)
    fun <T> page(rows: List<T>, page: Int): List<T> {
        val start = page.coerceIn(0, pageCount(rows.size) - 1) * PAGE_SIZE
        return rows.subList(start, minOf(start + PAGE_SIZE, rows.size))
    }

    fun project(journal: Journal, signals: Map<String, CultureHistory.Stamp>,
                discoveries: Map<ResourceLocation, CultureHistory.Stamp>, archives: Set<ResourceLocation>): Snapshot {
        val endpoints = linkedSetOf<Pair<Kind, Long>>()
        for (kind in Kind.entries) {
            val stamp = signals[CultureEvents.signal("guixu_operation", kind.key)] ?: continue
            endpoints.add(kind to stamp.first)
            endpoints.add(kind to stamp.last)
        }
        for (row in journal.rows) endpoints.remove(row.kind to row.tick)
        val rows = (journal.rows + endpoints.map { (kind, tick) -> Row(kind, tick, source = Source.LEGACY_SIGNAL) })
            .sortedByDescending(Row::tick)
        val receipts = Kind.entries.mapNotNull { kind ->
            val archive = kind.archiveId ?: return@mapNotNull null
            val stamp = discoveries[requireNotNull(kind.discoveryId)] ?: return@mapNotNull null
            val signal = signals[CultureEvents.signal("guixu_operation", kind.key)] ?: return@mapNotNull null
            if (archive in archives && stamp.count == 1L && stamp.first == stamp.last && stamp.first in signal.first..signal.last)
                Receipt(kind, stamp.first) else null
        }.sortedByDescending(Receipt::tick)
        if (rows.isEmpty()) return Snapshot(journal.failure ?: State.EMPTY)
        return Snapshot(when {
            receipts.isNotEmpty() -> State.ARCHIVED
            else -> State.UNARCHIVED
        }, rows, receipts, journal.failure)
    }

    fun write(rows: Collection<Row>) = CompoundTag().apply {
        putInt("schema", SCHEMA)
        put("rows", ListTag().apply {
            for (row in rows) add(CompoundTag().apply {
                putString("kind", row.kind.key)
                putLong("tick", row.tick)
                row.site?.let {
                    putString("dimension", it.dimension.toString())
                    putLong("position", it.position)
                }
                if (row.creative) putBoolean("creative", true)
            })
        })
    }

    fun read(tag: CompoundTag): Journal {
        if (!tag.contains("schema", Tag.TAG_INT.toInt())) return Journal(failure = State.FAILED)
        if (tag.getInt("schema") != SCHEMA) return Journal(failure = State.INCOMPATIBLE)
        val entries = tag.get("rows") as? ListTag ?: return Journal(failure = State.FAILED)
        if (entries.isNotEmpty() && entries.elementType != Tag.TAG_COMPOUND) return Journal(failure = State.FAILED)
        val rows = ArrayList<Row>(minOf(entries.size, LIMIT))
        var incomplete = entries.size > LIMIT
        for (index in (entries.size - LIMIT).coerceAtLeast(0) until entries.size) {
            val row = readRow(entries.getCompound(index))
            if (row == null) incomplete = true else rows.add(row)
        }
        return Journal(rows, State.FAILED.takeIf { incomplete })
    }

    private fun readRow(saved: CompoundTag): Row? {
        val kind = kind(saved.getString("kind")) ?: return null
        val tick = saved.getLong("tick")
        if (!saved.contains("tick", Tag.TAG_LONG.toInt()) || tick < 0) return null
        if (saved.contains("creative") && (!saved.contains("creative", Tag.TAG_BYTE.toInt()) ||
                saved.getByte("creative").toInt() !in 0..1)) return null
        val site = if (saved.contains("dimension") || saved.contains("position")) {
            val id = saved.getString("dimension")
            val dimension = id.takeIf { it.length in 1..192 && ':' in it }?.let(ResourceLocation::tryParse) ?: return null
            if (!saved.contains("position", Tag.TAG_LONG.toInt())) return null
            CultureHistory.Device(dimension, saved.getLong("position"))
        } else null
        return Row(kind, tick, site, saved.getBoolean("creative"))
    }

    fun address(site: CultureHistory.Device): String = "${site.dimension} · ${BlockPos.of(site.position).toShortString()}"
}
