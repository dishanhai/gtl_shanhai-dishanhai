package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.google.gson.JsonParser
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.UUID

class StellarOrientationTest {
    @Test
    fun defaultCourseCoversTenChaptersAndQuickCourseCanReachPracticum() {
        val course = javaClass.getResourceAsStream("/assets/gt_shanhai/stellar_orientation/course.json")!!
            .bufferedReader().use { StellarOrientation.Course.parse(listOf(JsonParser.parseReader(it).asJsonObject)) }
        assertEquals((1..10).toList(), course.steps.map(StellarOrientation.Step::chapter).distinct())
        val progress = StellarOrientation.Progress().apply { quick = true }
        val completed = mutableListOf<String>()
        while (true) {
            val next = course.steps.firstOrNull { progress.pending(it) && progress.available(it, course) } ?: break
            completed.add(next.id)
            progress.completed.add(next.id)
        }
        assertEquals(listOf("induction", "structure", "research", "graph", "diagnosis", "practicum"), completed)
        assertTrue(progress.skipped.isEmpty())
    }

    @Test
    fun migratedProgressPreservesUnknownStepsAndTracksEachInstallationSeparately() {
        val first = UUID.randomUUID()
        val second = UUID.randomUUID()
        val old = StellarOrientation.Progress().apply {
            version = 1
            current = "previous_step"
            completed.add("removed_step")
            skipped.add("optional")
            welcome = false
            graduatedAt = 12500
            targets[first] = 4
            targets[second] = 7
        }
        val loaded = StellarOrientation.Progress.fromTag(old.toTag())
        assertEquals(old.toTag(), loaded.toTag())
        assertEquals(4, loaded.targets[first])
        assertEquals(7, loaded.targets[second])
    }

    @Test
    fun courseRejectsMissingLinksAndBothKindsOfCycle() {
        fun course(first: String, second: String) = StellarOrientation.Course.parse(listOf(JsonParser.parseString("""
            {"version":1,"steps":[
              {"id":"one","chapter":1,"title":"one.title","description":"one.body",$first},
              {"id":"two","chapter":2,"title":"two.title","description":"two.body",$second}
            ]}
        """).asJsonObject))
        assertThrows(IllegalStateException::class.java) { course("\"nextStep\":\"absent\"", "\"optional\":true") }
        assertThrows(IllegalArgumentException::class.java) { course("\"nextStep\":\"two\"", "\"fallbackStep\":\"one\"") }
        assertThrows(IllegalArgumentException::class.java) { course("\"prerequisites\":[\"two\"]", "\"prerequisites\":[\"one\"]") }
    }
}
