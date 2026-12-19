// Author: dishanhai
package com.dishanhai.gt_shanhai.common.personnel

import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.UUID

class TrainingCoursesTest {
    private val terminal = "UUG-IND-002"
    private val research = "UUG-IND-004"
    private val production = "UUG-IND-006"
    private val structure = "UUG-IND-007"
    private val stellar = "UUG-ADV-001"
    private val guixu = "UUG-ADV-002"
    private val craft = TrainingRuntime.industrialCraft
    private val certification = TrainingRuntime.steps.single { it.id == "structure_certify" }
    private val world = UUID.randomUUID()

    @Test
    fun `an old recipe lookup session yields to other courses and keeps its receipts`() {
        val recipe = "UUG-IND-005"
        val profile = employee()
        val oldProgress = CompoundTag().apply {
            put("1", CompoundTag().apply {
                putString("selected", "guided")
                put("guided", CompoundTag().apply {
                    putUUID("session", UUID.randomUUID())
                    put("receipts", CompoundTag().apply {
                        put("recipe_open", CompoundTag().apply { putString("type", "observed") })
                    })
                })
            })
        }
        profile.courses.putString("active", recipe)
        profile.courses.put("progress", CompoundTag().apply { put(recipe, oldProgress) })

        val restored = PersonnelProfile.load(profile.save(world))!!
        assertEquals("", TrainingCourses.snapshot(restored).getString("active"))
        assertFalse(catalog(restored).any { it.getString("id") == recipe })
        assertFalse(TrainingCourses.handle(restored, "course_start", recipe, 12))
        assertFalse(TrainingRuntime.acceptsObservation("recipe_open"))
        assertTrue(TrainingCourses.handle(restored, "course_start", production, 13))
        assertEquals("industrial_craft", TrainingCourses.snapshot(restored).getString("next"))
        assertEquals(oldProgress, restored.courses.getCompound("progress").getCompound(recipe))
    }

    @Test
    fun `only the correct running session and expected step accept observations`() {
        val profile = employee(signed = false)
        assertFalse(TrainingCourses.handle(profile, "course_start", terminal, 12))
        assertEquals("identity", course(profile, terminal).getString("lockReason"))
        sign(profile)
        assertTrue(TrainingCourses.handle(profile, "course_start", terminal, 13))
        val session = TrainingCourses.snapshot(profile).getString("session")
        assertFalse(TrainingCourses.handle(profile, "course_observe", "${UUID.randomUUID()}/terminal_open", 14))
        assertFalse(observe(profile, "terminal_profile", 15))
        assertTrue(observe(profile, "terminal_open", 16))
        assertFalse(observe(profile, "terminal_open", 17))
        assertTrue(TrainingCourses.handle(profile, "course_pause", terminal, 18))
        assertFalse(observe(profile, "terminal_profile", 19))

        val restored = PersonnelProfile.load(profile.save(world))!!
        assertEquals("PAUSED", course(restored, terminal).getString("status"))
        assertEquals(session, TrainingCourses.snapshot(restored).getString("session"))
        assertTrue(TrainingCourses.handle(restored, "course_resume", terminal, 20))
        assertTrue(observe(restored, "terminal_profile", 21))
        assertTrue(observe(restored, "terminal_switch", 22))
        assertTrue(observe(restored, "terminal_exit", 23))
        assertTrue(TrainingCourses.synchronize(restored, 23).isEmpty())
        assertEquals("OBSERVATION_COMPLETE", course(restored, terminal).getString("status"))
        assertEquals(0L, course(restored, terminal).getLong("certifiedAt"))
    }

    @Test
    fun `demonstrations and guided crafting cannot issue a certificate`() {
        val profile = employee()
        assertEquals(craft, TrainingRuntime.definition(craft.id))
        assertFalse(TrainingRuntime.steps.contains(craft))
        assertEquals("recipe_target", course(profile, production, craftingAvailable = false).getString("lockReason"))
        assertFalse(TrainingCourses.handle(profile, "course_start", production, 12, craftingAvailable = false))
        assertTrue(TrainingCourses.handle(profile, "course_start", production, 13))
        val session = TrainingCourses.snapshot(profile).getString("session")
        assertTrue(TrainingCourses.handle(profile, "course_demonstrate", "$session/industrial_craft", 14))
        assertFalse(observe(profile, "industrial_craft", 15))
        assertTrue(TrainingCourses.synchronize(profile, 15).isEmpty())
        assertEquals("industrial_craft", TrainingCourses.snapshot(profile).getString("next"))
        assertTrue(TrainingCourses.record(profile, craft, 16, "minecraft:furnace"))
        assertTrue(TrainingCourses.synchronize(profile, 16).isEmpty())
        assertEquals("AWAITING_ASSESSMENT", course(profile, production).getString("status"))
        assertEquals(0L, course(profile, production).getLong("certifiedAt"))
        assertEquals(14L, course(profile, production).getCompound("guided")
            .getCompound("demonstrations").getLong("industrial_craft"))
    }

    @Test
    fun `only fresh matching game evidence in an assessment issues a versioned certificate once`() {
        val profile = employee()
        assertFalse(TrainingCourses.record(profile, craft, 12, "minecraft:furnace"))
        assertTrue(TrainingCourses.handle(profile, "course_assistance", "full", 13))
        assertTrue(TrainingCourses.handle(profile, "course_assess", production, 14))
        assertFalse(TrainingCourses.handle(profile, "course_assess", production, 15))
        assertFalse(observe(profile, craft.id, 16))
        assertFalse(TrainingCourses.record(profile, certification, 17))
        assertTrue(TrainingCourses.record(profile, craft, 18, "minecraft:furnace"))
        assertEquals(listOf(production), TrainingCourses.synchronize(profile, 18))
        assertTrue(TrainingCourses.synchronize(profile, 19).isEmpty())
        val certificate = course(profile, production).getCompound("certificate")
        assertEquals(1, certificate.getInt("courseVersion"))
        assertEquals("heavy_industries", certificate.getString("department"))
        assertEquals("minecraft:furnace", certificate.getCompound("receipts")
            .getCompound("industrial_craft").getString("proof"))

        val restored = PersonnelProfile.load(profile.save(world))!!
        assertEquals(certificate, course(restored, production).getCompound("certificate"))
        assertTrue(TrainingCourses.handle(restored, "course_assess", production, 20))
        assertTrue(TrainingCourses.record(restored, craft, 21, "minecraft:furnace"))
        assertTrue(TrainingCourses.synchronize(restored, 21).isEmpty())
        assertEquals(certificate, course(restored, production).getCompound("certificate"))
    }

    @Test
    fun `research already unlocked satisfies historical step without inventing time or granting an exam certificate`() {
        val profile = employee()
        profile.qualifications += "research.example"
        assertTrue(TrainingCourses.handle(profile, "course_start", research, 12))
        listOf("research_open", "research_zoom", "research_pan", "research_node", "research_dependency")
            .forEachIndexed { index, step -> assertTrue(observe(profile, step, 13L + index)) }
        assertEquals("research_verified", TrainingCourses.snapshot(profile).getString("next"))
        assertTrue(TrainingCourses.synchronize(profile, 20).isEmpty())
        val receipt = course(profile, research).getCompound("guided")
            .getCompound("receipts").getCompound("research_verified")
        assertEquals("historical", receipt.getString("type"))
        assertEquals("example", receipt.getString("proof"))
        assertEquals(20L, receipt.getLong("at"))
        assertEquals("AWAITING_ASSESSMENT", course(profile, research).getString("status"))
        assertEquals(0L, course(profile, research).getLong("certifiedAt"))
    }

    @Test
    fun `research assessment requires a new research transaction by the employee after resume`() {
        val profile = employee()
        profile.qualifications += "research.historical"
        assertTrue(TrainingCourses.handle(profile, "course_assess", research, 12))
        assertFalse(observe(profile, "research_committed", 13))
        assertTrue(TrainingCourses.synchronize(profile, 14).isEmpty())
        assertTrue(TrainingCourses.handle(profile, "course_pause", research, 15))
        val restored = PersonnelProfile.load(profile.save(world))!!
        val receipt = "stellar_research:optics:1"
        val project = "stellar_site_" + UUID.randomUUID()
        fun purchase(role: String, now: Long, committed: String = receipt) = TrainingCourses.recordContribution(
            restored, "research_completed", "optics", "stellar_research", role, project, now, committed)
        assertFalse(purchase("direct", 16))
        assertTrue(TrainingCourses.handle(restored, "course_resume", research, 17))
        assertFalse(purchase("owner", 18))
        assertFalse(purchase("creative", 19))
        assertFalse(purchase("direct", 20, ""))
        assertTrue(purchase("direct", 21))
        assertEquals(listOf(research), TrainingCourses.synchronize(restored, 21))
        val proof = course(restored, research).getCompound("certificate").getCompound("receipts").getCompound("research_committed")
        assertEquals(receipt, proof.getString("proof"))
        assertEquals(project, proof.getString("project"))
        assertFalse(purchase("direct", 22))
    }

    @Test
    fun `switching courses pauses the original and skipping an assessment never passes it`() {
        val profile = employee()
        assertTrue(TrainingCourses.handle(profile, "course_start", terminal, 12))
        assertTrue(observe(profile, "terminal_open", 13))
        assertTrue(TrainingCourses.handle(profile, "course_assess", structure, 14))
        assertEquals("PAUSED", course(profile, terminal).getString("status"))
        assertTrue(TrainingCourses.handle(profile, "course_skip", structure, 15))
        assertTrue(TrainingCourses.synchronize(profile, 15).isEmpty())
        assertEquals("SKIPPED", course(profile, structure).getString("status"))
        assertTrue(TrainingCourses.handle(profile, "course_resume", terminal, 16))
        assertEquals("terminal_profile", TrainingCourses.snapshot(profile).getString("next"))
        assertFalse(TrainingCourses.record(profile, certification, 17))
    }

    @Test
    fun `stellar assessment needs a direct start and a settled harvest at the certified site`() {
        val profile = employee()
        assertFalse(catalog(profile).any { it.getString("id") == stellar })
        profile.milestones.putLong("stellar_site", 0)
        assertTrue(TrainingCourses.handle(profile, "course_assess", stellar, 12))
        val certified = "stellar_site_" + UUID.randomUUID()
        val different = "stellar_site_" + UUID.randomUUID()
        assertFalse(TrainingCourses.recordContribution(profile, "stellar_harvest_completed", "example:harvest",
            "stellar_harvest", "owner", certified, 13))
        assertFalse(TrainingCourses.recordContribution(profile, "structure_certified", "certification_1",
            "stellar_certification", "owner", certified, 14))
        assertTrue(TrainingCourses.recordContribution(profile, "structure_certified", "certification_1",
            "stellar_certification", "direct", certified, 15))
        assertFalse(TrainingCourses.recordContribution(profile, "engineering_work_enabled", "stellar_harvesting",
            "stellar_control", "direct", different, 16))
        assertTrue(TrainingCourses.recordContribution(profile, "engineering_work_enabled", "stellar_harvesting",
            "stellar_control", "creative", certified, 17))
        assertFalse(TrainingCourses.recordContribution(profile, "stellar_harvest_completed", "example:harvest",
            "stellar_harvest", "owner", different, 18))
        assertTrue(TrainingCourses.synchronize(profile, 18).isEmpty())
        assertTrue(TrainingCourses.recordContribution(profile, "stellar_harvest_completed", "example:harvest",
            "stellar_harvest", "owner", certified, 19))
        assertEquals(listOf(stellar), TrainingCourses.synchronize(profile, 19))
        assertEquals("PASSED", course(profile, stellar).getString("status"))
        assertEquals("creative", course(profile, stellar).getCompound("certificate").getString("role"))
    }

    @Test
    fun `Guixu practice preserves confirmed historical milestones and does not award independent exam credit`() {
        val profile = employee()
        assertFalse(catalog(profile).any { it.getString("id") == guixu })
        profile.milestones.putLong("guixu_horizon_inverted", 21)
        profile.milestones.putLong("guixu_nyarlathotep_linked", 0)
        assertTrue(TrainingCourses.handle(profile, "course_start", guixu, 32))
        assertTrue(TrainingCourses.synchronize(profile, 32).isEmpty())
        assertEquals("guixu_engine_linked", course(profile, guixu).getString("next"))
        profile.milestones.putLong("guixu_engine_linked", 35)
        assertTrue(TrainingCourses.synchronize(profile, 35).isEmpty())
        val item = course(profile, guixu)
        assertEquals("PRACTICE_COMPLETE", item.getString("status"))
        assertFalse(item.getBoolean("assessment"))
        assertEquals(0L, item.getLong("certifiedAt"))
        val receipts = item.getCompound("guided").getCompound("receipts")
        assertEquals(21L, receipts.getCompound("guixu_horizon_inverted").getLong("occurredAt"))
        assertFalse(receipts.getCompound("guixu_nyarlathotep_linked").contains("occurredAt"))
    }

    private fun observe(profile: PersonnelProfile, step: String, now: Long): Boolean {
        val session = TrainingCourses.snapshot(profile).getString("session")
        return TrainingCourses.handle(profile, "course_observe", "$session/$step", now)
    }

    private fun catalog(profile: PersonnelProfile, craftingAvailable: Boolean = true) =
        TrainingCourses.snapshot(profile, craftingAvailable).getList("catalog", Tag.TAG_COMPOUND.toInt())
            .map { it as CompoundTag }

    private fun course(profile: PersonnelProfile, id: String, craftingAvailable: Boolean = true) =
        catalog(profile, craftingAvailable).single { it.getString("id") == id }

    private fun employee(signed: Boolean = true) = PersonnelProfile(UUID.randomUUID(), "Employee", 1, "new_world", false)
        .apply { if (signed) sign(this) }

    private fun sign(profile: PersonnelProfile) {
        OnboardingPhase.entries.drop(1).takeWhile { it <= OnboardingPhase.CREDENTIAL_ISSUED }
            .forEach { assertTrue(profile.advance(it, 10)) }
    }
}
