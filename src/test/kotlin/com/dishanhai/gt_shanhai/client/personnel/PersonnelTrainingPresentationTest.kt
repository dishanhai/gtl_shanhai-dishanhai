// Author: dishanhai
package com.dishanhai.gt_shanhai.client.personnel

import com.dishanhai.gt_shanhai.common.personnel.TrainingRuntime
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.util.UUID

class PersonnelTrainingPresentationTest {
    private val courseId = "UUG-IND-006"
    private val session = UUID.randomUUID()

    @Test
    fun onboardingGoalUsesOnlyOnboardingProgress() {
        val profile = CompoundTag().apply {
            putString("phase", "TRAINING_IN_PROGRESS")
            put("training", CompoundTag().apply { putString("terminal_open", "OBSERVED") })
            put("courses", attempt())
        }

        assertEquals(courseId, PersonnelTraining.activeCourseId(profile))
        assertEquals("terminal_profile", PersonnelTraining.onboardingNext(profile))
        profile.putBoolean("paused", true)
        assertNull(PersonnelTraining.onboardingNext(profile))
    }

    @Test
    fun onboardingMovesFromResearchToStructurePreviewWithoutAnyCraftingSteps() {
        val progress = CompoundTag().apply {
            TrainingRuntime.steps.takeWhile { it.id != "research_dependency" }.forEach {
                putString(it.id, "OBSERVED")
            }
            putString("research_dependency", "OBSERVED")
        }
        val profile = CompoundTag().apply {
            putString("phase", "TRAINING_IN_PROGRESS")
            put("training", progress)
        }

        assertEquals("structure_preview", PersonnelTraining.onboardingNext(profile))
        assertNull(PersonnelTraining.worldHintStep(profile))
        progress.putString("recipe_open", "OBSERVED")
        progress.putString("industrial_craft", "PASSED")
        assertEquals("structure_preview", PersonnelTraining.onboardingNext(profile))
        assertNull(PersonnelTraining.worldHintStep(profile))
        progress.putString("structure_preview", "OBSERVED")
        assertEquals("structure_scan", PersonnelTraining.worldHintStep(profile))
    }

    @Test
    fun optionalCraftingCourseDoesNotShowAWorldHintDuringPracticeOrAssessment() {
        val course = attempt().apply {
            putBoolean("running", true)
            putBoolean("assessing", false)
            putString("assistance", "full")
            putString("next", "industrial_craft")
        }
        val profile = CompoundTag().apply { put("courses", course) }

        assertNull(PersonnelTraining.worldHintStep(profile))
        course.putBoolean("assessing", true)
        assertNull(PersonnelTraining.worldHintStep(profile))
    }

    @Test
    fun onlyANewCertificateTriggersTheIssuanceCue() {
        val before = snapshot("", session, finished = false)
        val issued = snapshot("new-certificate", session, finished = true)

        assertEquals(PersonnelClient.Cue.TRAINING_COMPLETE, PersonnelTraining.completionCue(attempt(), before, issued))
        assertEquals(PersonnelClient.Cue.SUCCESS, PersonnelTraining.completionCue(attempt(), issued, issued))
        issued.putBoolean("archiveWritePending", true)
        assertNull(PersonnelTraining.completionCue(attempt(), before, issued))
        issued.putBoolean("archiveWritePending", false)
        assertEquals(PersonnelClient.Cue.TRAINING_COMPLETE, PersonnelTraining.completionCue(attempt(), before, issued))
    }

    @Test
    fun skippedOrDifferentAttemptsPlayNoCompletionCue() {
        val before = snapshot("existing-certificate", session, finished = false)
        val skipped = snapshot("existing-certificate", session, finished = true, receipt = "skipped")
        val unrelated = snapshot("new-certificate", UUID.randomUUID(), finished = true)

        assertNull(PersonnelTraining.completionCue(attempt(), before, skipped))
        assertNull(PersonnelTraining.completionCue(attempt(), before, unrelated))
    }

    private fun attempt() = CompoundTag().apply {
        putString("active", courseId)
        putString("session", session.toString())
        putBoolean("assessing", true)
    }

    private fun snapshot(certificate: String, attemptId: UUID, finished: Boolean, receipt: String = "verified") =
        CompoundTag().apply {
            put("courses", CompoundTag().apply {
                put("catalog", ListTag().apply {
                    add(CompoundTag().apply {
                        putString("id", courseId)
                        putString("certificateId", certificate)
                        put("exam", CompoundTag().apply {
                            putUUID("session", attemptId)
                            if (finished) putLong("finishedAt", 1L)
                            put("receipts", CompoundTag().apply {
                                put("industrial_craft", CompoundTag().apply { putString("type", receipt) })
                            })
                        })
                    })
                })
            })
        }
}
