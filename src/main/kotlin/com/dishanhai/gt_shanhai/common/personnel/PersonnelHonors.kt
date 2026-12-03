// Author: dishanhai
package com.dishanhai.gt_shanhai.common.personnel

import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag

/** The same persisted award record backs the gallery, proof archive and employee credential. */
internal object PersonnelHonors {
    private data class Definition(val id: String, val tier: String, val series: String, val department: String,
                                  val event: String, val subject: String? = null, val knowledge: String = "",
                                  val acceptsObservation: Boolean = false)

    private val catalog = listOf(
        Definition("first_union", "r1", "growth", "employee_services", "personnel_registered"),
        Definition("civilization_first_step", "r1", "growth", "employee_services", "training_completed", "onboarding"),
        Definition("explorer", "r1", "research", "employee_services", "knowledge_viewed", acceptsObservation = true),
        Definition("love_of_knowledge", "r1", "research", "employee_services", "note_created", acceptsObservation = true),
        Definition("first_specialization", "r2", "growth", "employee_services", "certification_issued"),
        Definition("independent_engineer", "r2", "industrial", "heavy_industries", "certification_issued"),
        Definition("first_craft", "r1", "industrial", "heavy_industries", "item_crafted"),
        Definition("structure_beauty", "r2", "industrial", "heavy_industries", "structure_certified"),
        Definition("first_answer", "r2", "research", "stellar_engineering", "research_completed"),
        Definition("star_ring_beginning", "r2", "stellar", "stellar_engineering", "structure_certified", knowledge = "gt_shanhai:star_lifter"),
        Definition("first_starlight", "r3", "stellar", "stellar_engineering", "stellar_harvest_completed"),
        Definition("guixu_linkage", "r3", "guixu", "imagination_technology", "official_milestone", "guixu_engineering"),
        Definition("stellar_legacy", "r5", "stellar", "stellar_engineering", "official_milestone", "stellar_legacy"),
        Definition("annual_memory", "r7", "humanities", "employee_services", "annual_report_generated"),
        Definition("chronicle_memory", "r7", "humanities", "employee_services", "chronicle_saved")
    )

    fun apply(profile: PersonnelProfile, event: CompoundTag): List<String> {
        if (event.getString("role") in setOf("creative", "team", "unknown")) return emptyList()
        val type = event.getString("type")
        val subject = event.getString("subject")
        val evidence = event.getString("evidence")
        return buildList {
            for (definition in catalog) {
                if (definition.event != type || (definition.subject != null && definition.subject != subject) ||
                    (definition.id == "star_ring_beginning" && event.getString("source") != "stellar_certification") ||
                    (evidence == "observed" && !definition.acceptsObservation) || profile.honors.contains(definition.id)) continue
                profile.honors.put(definition.id, event.copy().apply {
                    putString("evidenceId", getString("id"))
                    putString("id", definition.id)
                    putString("tier", definition.tier)
                    putString("series", definition.series)
                    putString("department", definition.department)
                    putString("knowledge", definition.knowledge)
                    putBoolean("historical", evidence == "historical")
                })
                add(definition.id)
            }
        }
    }

    fun snapshot(profile: PersonnelProfile): ListTag = ListTag().apply {
        profile.honors.allKeys.map { profile.honors.getCompound(it) }
            .sortedByDescending { it.getLong("observedAt") }
            .forEach { award ->
                add(award.copy().apply {
                    putBoolean("representative", getString("id") == profile.career.getString("featuredHonor"))
                })
            }
    }

    fun catalog(profile: PersonnelProfile): ListTag = ListTag().apply {
        for (definition in catalog) {
            if (profile.honors.contains(definition.id) || definition.series in setOf("stellar", "guixu")) continue
            add(CompoundTag().apply {
                putString("id", definition.id)
                putString("tier", definition.tier)
                putString("series", definition.series)
                putString("department", definition.department)
                putString("knowledge", definition.knowledge)
                putInt("version", 1)
            })
        }
    }

    fun handle(profile: PersonnelProfile, action: String, id: String): Boolean {
        if (!profile.honors.contains(id)) return false
        when (action) {
            "honor_favorite" -> profile.honors.getCompound(id).let { it.putBoolean("favorite", !it.getBoolean("favorite")) }
            "honor_feature" -> profile.career.putString("featuredHonor", if (profile.career.getString("featuredHonor") == id) "" else id)
            else -> return false
        }
        return true
    }
}
