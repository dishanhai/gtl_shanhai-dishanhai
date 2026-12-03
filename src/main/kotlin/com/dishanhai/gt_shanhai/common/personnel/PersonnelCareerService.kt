// Author: dishanhai
package com.dishanhai.gt_shanhai.common.personnel

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.common.time.replay.ReplaySaveGuard
import com.dishanhai.gt_shanhai.network.PersonnelNetwork
import net.minecraft.Util
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.Tag
import net.minecraft.network.chat.Component
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import java.time.LocalDate
import java.util.Locale
import java.util.UUID
import java.util.WeakHashMap
import java.util.concurrent.CompletableFuture

internal object PersonnelCareerService {
    private const val MAX_REPORT_JOBS = 8
    private const val MAX_MEMORIES = 128
    private val reportJobs = WeakHashMap<ServerPlayer, Boolean>()
    private val lastReportRequest = WeakHashMap<ServerPlayer, Long>()

    fun record(server: MinecraftServer, registry: PersonnelRegistry, profile: PersonnelProfile, type: String,
               subject: String, source: String, receipt: String, role: String = "direct", amount: String = "",
               evidence: String = "verified", occurredAt: Long? = null, project: String = "", commitHonors: Boolean = true): Boolean {
        val now = System.currentTimeMillis()
        val version = if (evidence == "historical") "" else GTDishanhaiMod.getVersion()
        val tick = if (evidence == "historical") -1L else server.overworld().gameTime
        val event = profile.journal.append(type, subject, source, receipt, now, tick,
            role, amount, evidence, occurredAt ?: now, version, project) ?: return false
        registry.setDirty()
        val awards = PersonnelHonors.apply(profile, event)
        for (award in awards) {
            profile.journal.append("honor_granted", award, "personnel", award, now, server.overworld().gameTime,
                evidence = evidence, occurredAt = now, gameVersion = GTDishanhaiMod.getVersion())
        }
        if (commitHonors && awards.isNotEmpty()) registry.commitArchive(server)
        return true
    }

    fun migrate(server: MinecraftServer, registry: PersonnelRegistry, profile: PersonnelProfile,
                progress: PersonnelProgress.Result, newProfile: Boolean = false) {
        if (profile.career.getBoolean("journalInitialized")) return
        profile.career.putBoolean("journalInitialized", true)
        val now = System.currentTimeMillis()
        val oldRecord = profile.legacy || !newProfile
        profile.career.putLong("coverageFrom", if (oldRecord) now else profile.firstEntry)
        profile.career.putBoolean("coverageIncomplete", oldRecord)
        registry.setDirty()
        if (!oldRecord) return

        fun historical(type: String, subject: String, source: String, receipt: String, at: Long = 0,
                       role: String = "direct") {
            record(server, registry, profile, type, subject, source, receipt, role, evidence = "historical",
                occurredAt = at, commitHonors = false)
        }
        if (profile.phase >= OnboardingPhase.IDENTITY_REGISTERED) historical("personnel_registered", "identity", "personnel",
            "identity", profile.history.getLong(OnboardingPhase.IDENTITY_REGISTERED.name))
        if (profile.trainedAt > 0) historical("training_completed", "onboarding", "personnel", "onboarding", profile.trainedAt)
        if ("iron_pickaxe_crafted" in progress.milestones) historical("item_crafted", "minecraft:iron_pickaxe", "forge", "minecraft:iron_pickaxe")
        for (qualification in progress.qualifications) {
            when {
                qualification.startsWith("research.") -> historical("research_completed", qualification.substringAfter('.'),
                    "stellar_research", "historical/$qualification", role = "owner")
                qualification.startsWith("certification.") -> historical("structure_certified", qualification.substringAfter('.'),
                    "stellar_certification", "historical/$qualification", role = "owner")
            }
        }
        if ("stellar_legacy" in progress.honors) historical("official_milestone", "stellar_legacy", "starlifter", "stellar_legacy", role = "owner")
        if ("guixu_engineering" in progress.qualifications) historical("official_milestone", "guixu_engineering", "guixu", "guixu_engineering")
        if (!profile.honors.isEmpty) registry.commitArchive(server)
    }

    fun snapshot(profile: PersonnelProfile, registry: PersonnelRegistry, output: CompoundTag) {
        output.putString("reportZone", PersonnelReportConfig.zoneId().id)
        output.putBoolean("archiveWritePending", !registry.archiveDurable)
        if (!registry.archiveDurable) return
        output.put("honorArchive", PersonnelHonors.snapshot(profile))
        output.put("honorCatalog", PersonnelHonors.catalog(profile))
        val archive = PersonnelReports.archivePage(profile, "", 0)
        output.put("reportArchive", archive.getList("rows", Tag.TAG_COMPOUND.toInt()))
        output.putInt("reportArchivePages", archive.getInt("pageCount"))
        val selected = profile.career.getString("selectedReport")
        if (profile.reports.contains(selected)) output.put("careerReport", profile.reports.getCompound(selected).copy())
        output.put("chronicle", ListTag().apply {
            val memories = profile.career.getCompound("memories")
            memories.allKeys.map(memories::getCompound).sortedByDescending { it.getLong("at") }.forEach { add(it.copy()) }
        })
        output.put("chronicleEvents", ListTag().apply {
            profile.journal.recent(56).forEach { event ->
                event.remove("receipt")
                event.remove("privacy")
                add(event)
            }
        })
    }

    fun handle(player: ServerPlayer, registry: PersonnelRegistry, profile: PersonnelProfile,
               action: String, value: String, sync: (ServerPlayer) -> Unit): Boolean {
        if (profile.phase < OnboardingPhase.IDENTITY_REGISTERED) return false
        val server = player.server
        when (action) {
            "report_archive" -> {
                val requestPage = value.substringBefore(':').toIntOrNull()?.takeIf { it >= 0 } ?: return false
                if (!registry.archiveDurable) return false
                val archive = PersonnelReports.archivePage(profile, value.substringAfter(':', ""), requestPage)
                archive.putString("request", value)
                PersonnelNetwork.sync(player, CompoundTag().apply { put("reportArchiveResult", archive) }, false)
                return true
            }
            "honor_favorite", "honor_feature" -> if (!PersonnelHonors.handle(profile, action, value)) return false
            "report_generate" -> {
                generate(player, registry, profile, value, sync)
                return true
            }
            "report_open" -> {
                if (!profile.reports.contains(value)) return false
                profile.career.putString("selectedReport", value)
            }
            "chronicle_add" -> {
                val body = value.trim()
                if (body.isEmpty() || body.any { it.isISOControl() || it == '§' || Character.getType(it) == Character.FORMAT.toInt() }) return false
                val memories = profile.career.getCompound("memories")
                if (memories.size() >= MAX_MEMORIES) {
                    feedback(player, "chronicle_limit")
                    return true
                }
                val id = UUID.randomUUID().toString()
                memories.put(id, CompoundTag().apply {
                    putString("id", id)
                    putString("text", body)
                    putLong("at", System.currentTimeMillis())
                })
                profile.career.put("memories", memories)
                record(server, registry, profile, "chronicle_saved", "private_entry", "personnel", "first_memory", evidence = "personal", commitHonors = false)
            }
            "chronicle_remove" -> {
                val memories = profile.career.getCompound("memories")
                if (!memories.contains(value)) return false
                memories.remove(value)
            }
            "chronicle_date" -> {
                val id = value.substringBefore(':')
                val date = value.substringAfter(':', "").trim()
                if (!value.contains(':') || !setMemorialDate(profile, id, date)) return false
            }
            else -> return false
        }
        registry.setDirty()
        if (action.startsWith("chronicle_") && !registry.commitArchive(server)) feedback(player, "write_pending")
        sync(player)
        return true
    }

    fun setMemorialDate(profile: PersonnelProfile, id: String, date: String): Boolean {
        val memories = profile.career.getCompound("memories")
        if (!memories.contains(id, Tag.TAG_COMPOUND.toInt())) return false
        val memory = memories.getCompound(id)
        if (date.isEmpty()) memory.remove("memorialDate")
        else {
            if (parseMemorialDate(date) == null) return false
            memory.putString("memorialDate", date)
        }
        return true
    }

    fun parseMemorialDate(value: String): LocalDate? = value.takeIf { it.length == 10 }
        ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.takeIf { it.year in 1..9999 }

    private fun generate(player: ServerPlayer, registry: PersonnelRegistry, profile: PersonnelProfile,
                         selector: String, sync: (ServerPlayer) -> Unit) {
        val now = System.currentTimeMillis()
        val server = player.server
        val period = PersonnelReports.period(selector, now, PersonnelReportConfig.zoneId(),
            profile.history.getLong(OnboardingPhase.IDENTITY_REGISTERED.name))
        if (period == null || (period.gameTicks != null && period.gameTicks.first > server.overworld().gameTime)) {
            feedback(player, "invalid_period")
            return
        }
        if (reportJobs.containsKey(player) || reportJobs.size >= MAX_REPORT_JOBS ||
            now - (lastReportRequest[player] ?: 0L) < 3_000L) {
            feedback(player, "report_busy")
            return
        }
        val revision = profile.journal.revision
        val reports = profile.reports
        val prior = profile.career.getString("selectedReport").takeIf(reports::contains)?.let(reports::getCompound)
        val sealed = now >= period.completeAt
        if (prior != null && prior.getInt("version") == PersonnelReports.SNAPSHOT_VERSION &&
            prior.getString("selector") == selector && prior.getString("zone") == period.zone.id &&
            prior.getBoolean("sealed") == sealed && prior.getLong("revision") == revision) {
            sync(player)
            return
        }
        val events = profile.journal.read(period.from, period.to, period.subject)
        val retainedFrom = profile.journal.retainedFrom
        val coverage = maxOf(profile.career.getLong("coverageFrom"), retainedFrom)
        val incomplete = profile.career.getBoolean("coverageIncomplete") || retainedFrom > 0
        val identity = profile.snapshot(registry.worldId).let { full -> CompoundTag().apply {
            for (key in listOf("employeeId", "name", "rank", "department")) putString(key, full.getString(key))
            putLong("firstEntry", full.getLong("firstEntry"))
        } }
        lastReportRequest[player] = now
        reportJobs[player] = true
        feedback(player, "report_working")
        CompletableFuture.supplyAsync({ PersonnelReports.summarize(period, events, coverage, incomplete, now, revision).apply {
            put("identity", identity)
        } },
            Util.backgroundExecutor()).whenComplete { result, failure ->
            server.execute {
                reportJobs.remove(player)
                if (server.playerList.getPlayer(player.uuid) !== player || !ReplaySaveGuard.allowsMutation()) return@execute
                if (failure != null) {
                    GTDishanhaiMod.LOGGER.error("Could not aggregate a personnel report", failure)
                    feedback(player, "report_failed")
                    return@execute
                }
                val id = result.getString("id")
                profile.reports.put(id, result)
                profile.career.putString("selectedReport", id)
                if (period.kind == "annual") record(server, registry, profile, "annual_report_generated", "annual", "personnel", "first_annual_report", commitHonors = false)
                registry.setDirty()
                if (!registry.commitArchive(server)) feedback(player, "write_pending")
                sync(player)
            }
        }
    }

    private fun feedback(player: ServerPlayer, key: String) =
        player.displayClientMessage(Component.translatable("gt_shanhai.personnel.career.$key"), false)

    fun stable(value: String) = value.lowercase(Locale.ROOT)
}
