// Author: dishanhai
package com.dishanhai.gt_shanhai.common.personnel

import com.dishanhai.gt_shanhai.common.culture.CultureEvents
import com.dishanhai.gt_shanhai.common.culture.CultureHistory
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarEvolutionSavedData
import com.gregtechceu.gtceu.api.gui.factory.MachineUIFactory
import net.minecraft.core.GlobalPos
import net.minecraft.nbt.CompoundTag
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerPlayer
import net.minecraft.stats.Stats
import net.minecraft.world.item.Items

/** Read-only projection of authoritative gameplay evidence into the employee record. */
internal object PersonnelProgress {
    data class Result(
        val rank: String,
        val department: String,
        val qualifications: Set<String>,
        val milestones: Set<String>,
        val honors: Set<String>,
        val stellarSite: GlobalPos?,
        val hasLegacyEvidence: Boolean
    )
    private val stellarTerminals = setOf("archive", "research", "terminal", "training")

    val ranks = listOf(
        "trainee", "junior_engineer", "engineer", "senior_engineer", "chief_engineer",
        "stellar_researcher", "imagination_researcher", "distinguished_engineer"
    )

    private val workshopFormed = ResourceLocation("gt_shanhai", "eternal_gregtech_workshop/formed")
    private val workshopRunning = ResourceLocation("gt_shanhai", "eternal_gregtech_workshop/running")
    private val guixuSignals = mapOf(
        "engine_linked" to "guixu_engine_linked",
        "nyarlathotep_linked" to "guixu_nyarlathotep_linked",
        "white_hole" to "guixu_horizon_inverted"
    )

    /** Route to the original machine menu after validating the requested node and physical access. */
    fun openStellarLink(player: ServerPlayer, target: String, synchronize: (CompoundTag) -> Unit): String? {
        val kind = target.substringBefore('.')
        val node = target.substringAfter('.', "")
        if (target !in stellarTerminals) {
            if (kind != "research" && kind != "certification") return "link_denied"
            val evidence = StellarEvolutionSavedData.personnelEvidence(player.serverLevel().server, player.uuid)
            val valid = if (kind == "research") evidence?.technologies()?.contains(node) else evidence?.certifications()?.contains(node)
            if (valid != true) return "link_denied"
        }
        val machine = StellarEvolutionSavedData.nearbyPersonnelTerminal(player, if (kind == "certification") node else "")
            ?: return "link_unavailable"
        synchronize(CompoundTag().apply {
            putString("kind", kind)
            putString("node", node)
            putString("dimension", player.serverLevel().dimension().location().toString())
            putLong("position", machine.pos.asLong())
        })
        return if (MachineUIFactory.INSTANCE.openUI(machine, player)) null else "link_unavailable"
    }

    fun inspect(player: ServerPlayer, recordedMilestones: Set<String> = emptySet()): Result {
        val server = player.serverLevel().server
        val stellar = StellarEvolutionSavedData.personnelEvidence(server, player.uuid)
        val culture = CultureHistory.get(server)
        fun observed(type: String, target: String) =
            culture.signalCount(player.uuid, CultureEvents.signal(type, target)) > 0L
        fun advancement(id: ResourceLocation) = server.advancements.getAdvancement(id)?.let {
            player.advancements.getOrStartProgress(it).isDone
        } == true

        val ironPickCrafted = player.stats.getValue(Stats.ITEM_CRAFTED, Items.IRON_PICKAXE) > 0
        val milestones = buildSet {
            addAll(recordedMilestones)
            if (ironPickCrafted) add("iron_pickaxe_crafted")
            if (advancement(workshopFormed)) add("workshop_formed")
            if (advancement(workshopRunning)) add("workshop_running")
            if (stellar?.site() != null) add("stellar_site")
            if (stellar?.started() == true) add("stellar_started")
            if (stellar?.researchComplete() == true) add("stellar_research_complete")
            if (stellar?.finalStageSettled() == true || observed("stellar_machine", "maximum_stage")) {
                add("stellar_complete")
            }
            for ((signal, id) in guixuSignals) if (observed("guixu_operation", signal)) add(id)
        }
        val guixuSpecialization = guixuSignals.values.all(milestones::contains)
        val qualifications = buildSet {
            stellar?.technologies()?.forEach { add("research.$it") }
            stellar?.certifications()?.forEach { add("certification.$it") }
            stellar?.certifiedTiers()?.forEach { add("structure_tier_$it") }
            if (guixuSpecialization) add("guixu_engineering")
        }
        val honors = buildSet {
            if (stellar?.legacyClaimed() == true) add("stellar_legacy")
        }
        val tier = stellar?.tier() ?: 0
        val hasResearchOrCertification = qualifications.any { it.startsWith("research.") || it.startsWith("certification.") }
        val rank = ranks[when {
            guixuSpecialization && "stellar_research_complete" in milestones && "stellar_complete" in milestones -> 7
            guixuSpecialization -> 6
            tier >= 4 -> 5
            tier >= 3 -> 4
            tier >= 2 -> 3
            hasResearchOrCertification -> 2
            ironPickCrafted -> 1
            else -> 0
        }]
        val department = when {
            guixuSpecialization -> "imagination_technology"
            stellar?.site() != null || hasResearchOrCertification -> "stellar_engineering"
            ironPickCrafted -> "heavy_industries"
            else -> "employee_services"
        }
        return Result(rank, department, qualifications, milestones, honors, stellar?.site(),
            milestones.isNotEmpty() || qualifications.isNotEmpty() || honors.isNotEmpty())
    }
}
