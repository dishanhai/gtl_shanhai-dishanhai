// Author: dishanhai
package com.dishanhai.gt_shanhai.common.personnel

import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraftforge.common.ForgeConfigSpec
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.Year
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

object PersonnelReportConfig {
    private val builder = ForgeConfigSpec.Builder()
    private val zone = builder.define("reportTimeZone", "UTC") { value ->
        value is String && runCatching { ZoneId.of(value) }.isSuccess
    }
    @JvmField val SPEC: ForgeConfigSpec = builder.build()

    internal fun zoneId(): ZoneId = if (SPEC.isLoaded) ZoneId.of(zone.get()) else ZoneId.of("UTC")
}

internal object PersonnelReports {
    const val SNAPSHOT_VERSION = 2
    private const val ARCHIVE_PAGE_SIZE = 32

    data class Period(val selector: String, val kind: String, val from: Long, val to: Long,
                      val completeAt: Long, val zone: ZoneId, val subject: String? = null,
                      val gameTicks: LongRange? = null, val version: String? = null)

    /** Dates entered by the employee are inclusive; every query uses a half-open interval. */
    fun period(selector: String, now: Long, zone: ZoneId, enrolledAt: Long): Period? {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val parts = selector.split(':', limit = 3)
        val kind = parts.first()
        fun dateRange(first: LocalDate, afterLast: LocalDate): Period? {
            if (first.year !in 1970..9999 || afterLast.year > 10_000 || afterLast <= first || first > today) return null
            val start = first.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = afterLast.atStartOfDay(zone).toInstant().toEpochMilli()
            return Period(selector, kind, start, minOf(end, now + 1), end, zone)
        }
        return try {
            when (kind) {
                "annual" -> Year.parse(parts.singleArgument() ?: return null).atDay(1).let { dateRange(it, it.plusYears(1)) }
                "month" -> YearMonth.parse(parts.singleArgument() ?: return null).let { dateRange(it.atDay(1), it.plusMonths(1).atDay(1)) }
                "custom" -> if (parts.size == 3) dateRange(LocalDate.parse(parts[1]), LocalDate.parse(parts[2]).plusDays(1)) else null
                "anniversary" -> {
                    val index = parts.singleArgument()?.toLongOrNull()?.takeIf { it in 1..100 } ?: return null
                    if (enrolledAt <= 0) return null
                    val enrolled = Instant.ofEpochMilli(enrolledAt).atZone(zone).toLocalDate()
                    dateRange(enrolled.plusYears(index - 1), enrolled.plusYears(index))
                }
                "career" -> if (parts.size == 1) Period(selector, kind, 0, now + 1, Long.MAX_VALUE, zone) else null
                "engineering" -> selector.substringAfter(':', "").takeIf { SUBJECT.matches(it) }?.let {
                    Period(selector, kind, 0, now + 1, Long.MAX_VALUE, zone, subject = it)
                }
                "version" -> parts.singleArgument()?.takeIf { SUBJECT.matches(it) }?.let {
                    Period(selector, kind, 0, now + 1, Long.MAX_VALUE, zone, version = it)
                }
                "world_phase" -> {
                    if (parts.size != 3) return null
                    val first = parts[1].toLongOrNull()?.takeIf { it >= 0 } ?: return null
                    val afterLast = parts[2].toLongOrNull()?.takeIf { it > first } ?: return null
                    Period(selector, kind, 0, now + 1, Long.MAX_VALUE, zone, gameTicks = first until afterLast)
                }
                else -> null
            }
        } catch (_: DateTimeException) {
            null
        }
    }

    private fun List<String>.singleArgument() = if (size == 2) this[1] else null
    private val SUBJECT = Regex("[a-zA-Z0-9_./:-]{1,96}")

    /** Runs on a worker using copied NBT and immutable period data. */
    fun summarize(period: Period, events: List<CompoundTag>, coverageFrom: Long, migrated: Boolean,
                  now: Long, revision: Long): CompoundTag {
        val filtered = events.asSequence()
            .filter { event -> period.gameTicks?.let { event.getLong("tick") in it } ?: true }
            .filter { event -> period.version?.let { event.getString("gameVersion") == it } ?: true }
            .filter { it.getString("type") !in reportBookkeeping }
            .toList()
        val groups = filtered.groupBy { it.getString("type") }
        val dates = filtered.mapNotNull { event ->
            event.getLong("at").takeIf { it > 0L }?.let { Instant.ofEpochMilli(it).atZone(period.zone).toLocalDate() }
        }
        return CompoundTag().apply {
            putString("id", UUID.randomUUID().toString())
            putInt("version", SNAPSHOT_VERSION)
            putString("kind", period.kind)
            putString("selector", period.selector)
            putString("zone", period.zone.id)
            putLong("from", period.from)
            putLong("to", period.to)
            putLong("coverageFrom", coverageFrom)
            putLong("generatedAt", now)
            putLong("revision", revision)
            putLong("eventCount", filtered.size.toLong())
            putBoolean("sealed", now >= period.completeAt)
            putBoolean("partial", migrated && period.from < coverageFrom)
            period.gameTicks?.let { putLong("fromTick", it.first); putLong("toTick", it.last + 1) }
            period.subject?.let { putString("subject", it) }
            period.version?.let { putString("gameVersion", it) }
            put("counts", CompoundTag().apply {
                for ((type, group) in groups) putString(type, group.size.toString())
            })
            put("roleCounts", CompoundTag().apply {
                for ((type, group) in groups) put(type, CompoundTag().apply {
                    for ((role, count) in group.groupingBy { it.getString("role") }.eachCount()) putString(role, count.toString())
                })
            })
            putInt("recordedDays", dates.toSet().size)
            put("periodBreakdown", ListTag().apply {
                val buckets = dates.groupBy { date -> when (period.kind) {
                    "month" -> date.toString()
                    "annual" -> YearMonth.from(date).toString()
                    else -> Year.from(date).toString()
                } }
                for ((label, recorded) in buckets.toSortedMap()) add(CompoundTag().apply {
                    putString("period", label)
                    putInt("eventCount", recorded.size)
                    putInt("recordedDays", recorded.toSet().size)
                })
            })
            put("amounts", CompoundTag().apply {
                // A count recorded for one subject never stands in for a different item or unit.
                for ((type, group) in groups) {
                    val measured = group.filter { it.getString("amount").isNotEmpty() }.groupBy { it.getString("subject") }
                    if (measured.size in 1..128) put(type, CompoundTag().apply {
                        for ((subject, sameUnit) in measured) putString(subject, PersonnelEventJournal.sum(sameUnit).toString())
                    })
                }
            })
            put("events", ListTag().apply {
                val chronological = filtered.sortedBy { it.getLong("at") }
                val sample = if (chronological.size <= 112) chronological else chronological.take(16) + chronological.takeLast(96)
                for (event in sample) add(event.copy().apply { remove("receipt"); remove("privacy") })
            })
        }
    }

    private val reportBookkeeping = setOf("annual_report_generated")

    fun archivePage(profile: PersonnelProfile, query: String, requestedPage: Int): CompoundTag {
        val terms = query.lowercase(Locale.ROOT).split(Regex("\\s+")).filter(String::isNotEmpty)
        val reports = profile.reports.allKeys.asSequence().map(profile.reports::getCompound)
            .filter { terms.isEmpty() || matchesArchive(it, terms) }
            .sortedWith(compareByDescending<CompoundTag> { it.getLong("generatedAt") }.thenBy { it.getString("id") })
            .toList()
        val page = requestedPage.coerceIn(0, (reports.lastIndex / ARCHIVE_PAGE_SIZE).coerceAtLeast(0))
        return CompoundTag().apply {
            putInt("total", reports.size)
            putInt("page", page)
            putInt("pageCount", (reports.size + ARCHIVE_PAGE_SIZE - 1) / ARCHIVE_PAGE_SIZE)
            put("rows", ListTag().apply {
                reports.asSequence().drop(page * ARCHIVE_PAGE_SIZE).take(ARCHIVE_PAGE_SIZE).forEach { report ->
                    add(CompoundTag().apply {
                        for (key in listOf("id", "kind", "selector", "zone")) putString(key, report.getString(key))
                        for (key in listOf("from", "to", "generatedAt")) putLong(key, report.getLong(key))
                        putBoolean("sealed", report.getBoolean("sealed"))
                    })
                }
            })
        }
    }

    private fun matchesArchive(report: CompoundTag, terms: List<String>): Boolean {
        val zone = runCatching { ZoneId.of(report.getString("zone")) }.getOrDefault(ZoneId.of("UTC"))
        val fields = buildList {
            for (key in listOf("id", "selector", "kind", "gameVersion", "subject")) add(report.getString(key).lowercase(Locale.ROOT))
            report.getLong("generatedAt").takeIf { it > 0L }
                ?.let { add(Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toString()) }
        }
        val start = report.getLong("from")
        val end = report.getLong("to")
        val datedPeriod = report.getString("kind") in datedPeriods
        return terms.all { term ->
            fields.any { term in it } || (datedPeriod && end > start && overlapsArchiveDate(term, zone, start, end))
        }
    }

    private fun overlapsArchiveDate(term: String, zone: ZoneId, start: Long, end: Long): Boolean {
        if (!ARCHIVE_DATE.matches(term)) return false
        val (date, next) = try {
            when (term.length) {
                4 -> Year.parse(term).atDay(1).let { it to it.plusYears(1) }
                7 -> YearMonth.parse(term).atDay(1).let { it to it.plusMonths(1) }
                else -> LocalDate.parse(term).let { it to it.plusDays(1) }
            }
        } catch (_: DateTimeException) {
            return false
        }
        return date.atStartOfDay(zone).toInstant().toEpochMilli() < end &&
            next.atStartOfDay(zone).toInstant().toEpochMilli() > start
    }

    private val ARCHIVE_DATE = Regex("[0-9]{4}(?:-[0-9]{2}(?:-[0-9]{2})?)?")
    private val datedPeriods = setOf("annual", "month", "custom", "anniversary")
}
