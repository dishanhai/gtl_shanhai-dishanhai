// Author: dishanhai
package com.dishanhai.gt_shanhai.common.personnel

import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.Tag
import java.math.BigInteger
import java.nio.charset.StandardCharsets
import java.util.TreeMap
import java.util.UUID

/** The owning profile and world supply the journal's player and server scope. */
internal class PersonnelEventJournal(private val data: CompoundTag, private val owner: UUID) {
    private val entries = data.getList("events", Tag.TAG_COMPOUND.toInt())
    private val receipts = data.getCompound("receipts")
    private val days by lazy(LazyThreadSafetyMode.NONE) {
        TreeMap<Long, MutableList<CompoundTag>>().apply {
            for (entry in this@PersonnelEventJournal.entries) {
                val event = entry as CompoundTag
                val at = event.getLong("at")
                if (at > 0) getOrPut(at / DAY_MILLIS, ::mutableListOf).add(event)
            }
        }
    }

    val revision: Long get() = data.getLong("revision")
    val retainedFrom: Long get() = data.getLong("retainedFrom")

    fun append(type: String, subject: String, source: String, receipt: String, observedAt: Long, tick: Long,
               role: String = "direct", amount: String = "", evidence: String = "verified", occurredAt: Long = observedAt,
               gameVersion: String = "", project: String = ""): CompoundTag? {
        if (type !in TYPES || !SUBJECT.matches(subject) || !ID.matches(source) || !RECEIPT.matches(receipt) ||
            role !in ROLES || evidence !in EVIDENCE || !AMOUNT.matches(amount) || observedAt <= 0 || occurredAt < 0 ||
            (occurredAt == 0L && evidence != "historical") || (project.isNotEmpty() && !ID.matches(project))) return null

        val eventId = UUID.nameUUIDFromBytes("$owner/$type/$source/$receipt".toByteArray(StandardCharsets.UTF_8)).toString()
        if (receipts.contains(eventId)) return null
        receipts.putBoolean(eventId, true)
        data.put("receipts", receipts)

        val event = CompoundTag().apply {
            putString("id", eventId)
            putInt("version", 1)
            putString("type", type)
            putString("subject", subject)
            putString("source", source)
            putString("receipt", receipt)
            putLong("at", occurredAt)
            putLong("observedAt", observedAt)
            putLong("tick", tick)
            putString("role", role)
            putString("evidence", evidence)
            putString("amount", amount)
            putString("privacy", "private")
            if (gameVersion.isNotEmpty()) putString("gameVersion", gameVersion)
            if (project.isNotEmpty()) putString("project", project)
        }
        val dayIndex = days
        if (entries.size >= MAX_ENTRIES) {
            val retired = entries.removeAt(0) as CompoundTag
            val at = retired.getLong("at")
            if (at > 0) {
                data.putLong("retainedFrom", maxOf(retainedFrom, at + 1))
                dayIndex.computeIfPresent(at / DAY_MILLIS) { _, day -> day.apply { remove(retired) }.takeIf { it.isNotEmpty() } }
            }
        }
        entries.add(event)
        if (occurredAt > 0) dayIndex.getOrPut(occurredAt / DAY_MILLIS, ::mutableListOf).add(event)
        data.put("events", entries)
        data.putLong("revision", revision + 1)
        return event
    }

    /** Copy only relevant entries on the owning thread before background computation. */
    fun read(from: Long, to: Long, subject: String? = null): List<CompoundTag> {
        val lower = maxOf(from, 1L)
        if (to <= lower) return emptyList()
        return days.subMap(lower / DAY_MILLIS, true, (to - 1) / DAY_MILLIS, true).values.asSequence()
            .flatten()
            .filter { it.getLong("at") in lower until to &&
                (subject == null || subject == it.getString("project") || subject == it.getString("subject")) }
            .map(CompoundTag::copy)
            .toList()
    }

    fun recent(limit: Int): List<CompoundTag> = entries.takeLast(limit).map { (it as CompoundTag).copy() }

    companion object {
        private const val MAX_ENTRIES = 4096
        private const val DAY_MILLIS = 86_400_000L
        private val ID = Regex("[a-z0-9_./:-]{1,128}")
        private val SUBJECT = Regex("[a-z0-9_./:-]{1,266}")
        private val RECEIPT = Regex("[a-z0-9_./:-]{1,256}")
        private val AMOUNT = Regex("[0-9]{0,4096}")
        private val ROLES = setOf("direct", "owner", "team", "creative", "unknown")
        private val EVIDENCE = setOf("verified", "historical", "observed", "personal")
        private val TYPES = setOf(
            "world_joined", "personnel_registered", "onboarding_completed", "training_started", "training_step_verified",
            "training_completed", "training_skipped", "certification_issued", "knowledge_viewed", "note_created", "research_completed",
            "item_crafted", "machine_constructed", "structure_certified", "engineering_started", "engineering_milestone_reached", "stellar_harvest_completed",
            "rank_changed", "honor_granted", "annual_report_generated", "chronicle_saved", "official_milestone", "engineering_fault_resolved"
        )

        fun sum(events: Iterable<CompoundTag>): BigInteger = events.fold(BigInteger.ZERO) { total, event ->
            total + (event.getString("amount").toBigIntegerOrNull() ?: BigInteger.ZERO)
        }
    }
}
