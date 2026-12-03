// Author: dishanhai
package com.dishanhai.gt_shanhai.client.personnel

import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchCanvas
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarStructureTiers
import net.minecraft.locale.Language
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import net.minecraft.network.chat.Component
import java.util.Locale

internal object PersonnelEngineering {
    enum class Category(val key: String, val icon: String) {
        RESEARCH("research", "ukn_document"), CERTIFICATION("certification", "certification_1"),
        MILESTONE("milestones", "star_live"), HONOR("honors", "certification_4")
    }

    data class Record(
        val id: String, val subject: String, val category: Category, val at: Long,
        val event: CompoundTag? = null
    ) {
        val stellarNode get() = when {
            event == null && category in setOf(Category.RESEARCH, Category.CERTIFICATION) -> subject
            event?.getString("source") in setOf("stellar_research", "stellar_certification") -> subject
            else -> null
        }
        val historical get() = event?.getString("evidence") == "historical"
        val siteHistory get() = event == null && category == Category.CERTIFICATION
    }

    fun records(snapshot: CompoundTag?): List<Record> {
        if (snapshot == null || snapshot.getBoolean("archiveWritePending") || snapshot.getBoolean("unavailable")) return emptyList()
        val journal = snapshot.records("chronicleEvents").mapNotNull { event ->
            val category = when (event.getString("type")) {
                "research_completed" -> Category.RESEARCH
                "structure_certified", "stellar_structure_certified", "guixu_certified" -> Category.CERTIFICATION
                "engineering_started", "engineering_milestone_reached", "official_milestone", "stellar_harvest_completed",
                "stellar_started", "stellar_complete", "guixu_engine_linked", "guixu_horizon_inverted",
                "joint_project_completed" -> Category.MILESTONE
                "honor_granted" -> Category.HONOR
                else -> return@mapNotNull null
            }
            val id = event.getString("id").ifBlank { return@mapNotNull null }
            Record("journal.$id", event.getString("subject"), category, event.getLong("at"), event)
        }
        val times = snapshot.getCompound("milestoneTimes")
        val archive = buildList {
            for ((field, category) in listOf("qualifications" to Category.MILESTONE,
                "milestones" to Category.MILESTONE, "honors" to Category.HONOR)) {
                for (value in snapshot.getList(field, Tag.TAG_STRING.toInt()).map(Tag::getAsString)) {
                    val record = when {
                        value.startsWith("research.") -> Record("$field.$value", value.substringAfter('.'), Category.RESEARCH, 0)
                        value.startsWith("certification.") ->
                            Record("$field.$value", value.substringAfter('.'), Category.CERTIFICATION, 0)
                        else -> Record("$field.$value", value, category, times.getLong(value))
                    }
                    // The snapshot shows site certifications separately from journal evidence of individual actions.
                    if (record.siteHistory || journal.none { it.category == record.category && it.subject == record.subject }) add(record)
                }
            }
        }
        return (journal + archive).sortedWith(compareByDescending<Record> { it.at }.thenBy { it.id })
    }

    fun name(record: Record): Component {
        record.stellarNode?.takeIf(String::isNotBlank)?.let { return stellarName(it, record.category) }
        val subject = record.subject
        val keys = when {
            record.category == Category.HONOR -> listOf("honor.$subject.name", "honor.$subject")
            record.id.startsWith("qualifications.") -> listOf("qualification.$subject")
            else -> listOf("milestone.$subject")
        }
        keys.map { "gt_shanhai.personnel.$it" }.firstOrNull(Language.getInstance()::has)?.let {
            return Component.translatable(it)
        }
        return record.event?.getString("type")?.let(::eventLabel) ?: label("unknown_record")
    }

    fun stellarName(id: String, category: Category): Component {
        val kind = certificationKind(id)
        val dynamic = kind != null
        val key = "gt_shanhai.star_lifter.terminal.evolution.tech.$id"
        return if (dynamic || Language.getInstance().has(key)) StellarResearchCanvas.name(id)
        else label(if (category == Category.CERTIFICATION) "unknown_certificate" else "unknown_research")
    }

    fun certificationKind(id: String): String? {
        val stage = id.substringAfterLast('_').toIntOrNull() ?: return null
        if (stage !in 0..14) return null
        val kind = id.substringBeforeLast('_')
        return when {
            kind == "certification" -> "stage"
            kind == "advancement" || kind == "permission" -> kind
            kind.startsWith("cert_") && StellarStructureTiers.Role.entries.any {
                it.name.lowercase(Locale.ROOT) == kind.removePrefix("cert_")
            } -> "role"
            else -> null
        }
    }

    fun label(key: String, vararg values: Any): Component =
        Component.translatable("gt_shanhai.personnel.engineering.$key", *values)
}
