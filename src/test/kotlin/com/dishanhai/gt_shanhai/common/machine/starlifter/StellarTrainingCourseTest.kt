package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.api.pack.TextAssetPack
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalSync.Command
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTrainingEvent.Type
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.NbtIo
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import kotlin.system.measureNanoTime

class StellarTrainingCourseTest {
    private fun json(path: String): JsonObject = javaClass.getResourceAsStream(path)!!.bufferedReader().use {
        JsonParser.parseReader(it).asJsonObject
    }

    private fun resource() = json("/assets/gt_shanhai/stellar_training/course.json")
    private fun course() = StellarTrainingCourse.parse(listOf(resource()))

    @Test
    fun constructionRequiresFifteenOrderedReceipts() {
        val lesson = course().byId.getValue("construction")
        assertEquals(15, lesson.goals.size)
        val instance = UUID.randomUUID()
        val engine = StellarTrainingEngine(instance, lesson, StellarTrainingMode.GUIDED)
        val events = lesson.goals.map { StellarTrainingEvent(instance, it.type, it.target) }
        assertFalse(engine.observe(events.last()))
        events.zip(lesson.goals).forEach { (event, goal) ->
            assertEquals(goal.id, engine.pending?.id)
            assertTrue(engine.observe(event), goal.id)
        }
        assertTrue(engine.complete)
    }

    @Test
    fun tenLessonsReferenceReachableProductionRulesAndLocalizedLabels() {
        val course = course()
        val rules = StellarEvolutionConfig.parse(json("/data/gt_shanhai/star_lifter/evolution.json"))
        assertEquals((1..10).toList(), course.lessons.map(StellarTrainingLesson::chapter))
        course.lessons.forEach { lesson -> assertTrue(course.validate(lesson, rules), lesson.id) }
        for (locale in listOf("en_us", "zh_cn", "zh_tw")) {
            val language = checkNotNull(TextAssetPack.openBuiltin("lang/$locale.json")).bufferedReader().use {
                JsonParser.parseReader(it).asJsonObject
            }
            for (key in listOf("search_node", "search_example", "find_node", "select_node")) {
                val translation = language.get("gt_shanhai.star_lifter.terminal.training.guide.$key")
                assertTrue(translation?.asString?.contains("%1\$s") == true, "$locale: $key")
            }
            for (lesson in course.lessons) {
                assertTrue(language.has(lesson.title), lesson.title)
                assertTrue(language.has(lesson.description), lesson.description)
                for (goal in lesson.goals) {
                    assertTrue(language.has(goal.title), goal.title)
                    goal.hints.forEach { assertTrue(language.has(it), it) }
                }
            }
        }
    }

    @Test
    fun eventsCannotAdvanceAnotherInstanceOrSatisfyLaterOrderedGoals() {
        val lesson = course().byId.getValue("certification")
        val first = UUID.randomUUID()
        val second = UUID.randomUUID()
        val engine = StellarTrainingEngine(first, lesson, StellarTrainingMode.GUIDED)
        fun send(type: Type, target: String, instance: UUID = first) = engine.observe(StellarTrainingEvent(instance, type, target))
        assertFalse(send(Type.SELECT, "certification_0", second))
        assertFalse(send(Type.CERTIFIED, "certification_0"))
        assertTrue(send(Type.SELECT, "certification_0"))
        assertTrue(send(Type.INSPECT, "certification_0"))
        assertTrue(send(Type.SCANNED, "clear"))
        assertTrue(send(Type.CERTIFIED, "certification_0"))
        assertEquals("invalidate", engine.pending?.id)
        assertTrue(send(Type.CERTIFICATION_INVALIDATED, "certification_0"))
        assertTrue(send(Type.FAULT_REPAIRED, ""))
        assertFalse(send(Type.CERTIFIED, "certification_0"))
        assertTrue(send(Type.SCANNED, "clear"))
        assertTrue(send(Type.CERTIFIED, "certification_0"))
        assertTrue(engine.complete)
    }

    @Test
    fun restoresCountsDistinctTargetsAndHintScoreWithoutRestoringEventAuthority() {
        val lesson = course().byId.getValue("parallel")
        val initial = UUID.randomUUID()
        val engine = StellarTrainingEngine(initial, lesson, StellarTrainingMode.SPECIALIZED)
        assertTrue(engine.observe(StellarTrainingEvent(initial, Type.PARALLEL_CHANGED, "1", Long.MAX_VALUE)))
        assertFalse(engine.observe(StellarTrainingEvent(initial, Type.PARALLEL_CHANGED, "1")))
        assertEquals(1, engine.hint())
        val next = UUID.randomUUID()
        val resumed = StellarTrainingEngine(next, lesson, StellarTrainingMode.SPECIALIZED, engine.checkpoint())
        assertEquals(95, resumed.score)
        assertFalse(resumed.observe(StellarTrainingEvent(initial, Type.PARALLEL_CHANGED, "2")))
        assertFalse(resumed.observe(StellarTrainingEvent(next, Type.PARALLEL_CHANGED, "1")))
        assertTrue(resumed.observe(StellarTrainingEvent(next, Type.PARALLEL_CHANGED, "2")))
        assertEquals("extract", resumed.pending?.id)
        assertEquals(0, resumed.hintLevel)
    }

    @Test
    fun firstFailureAfterExplicitSkipIsStoredOnce(@TempDir root: Path) {
        val account = UUID.randomUUID()
        val original = StellarTrainingArchive(account, root)
        val file = root.resolve("$account.dat")
        assertFalse(original.loadFailed)
        assertFalse(Files.exists(file))
        assertFalse(original.recordFirstFailureAfterSkip())
        assertTrue(original.dismissWelcome())
        assertEquals(1, NbtIo.readCompressed(file.toFile()).getInt("Format"))
        assertFalse(original.dismissWelcome())
        val resumed = StellarTrainingArchive(account, root)
        assertFalse(resumed.progress.welcome)
        assertTrue(resumed.recordFirstFailureAfterSkip())
        assertFalse(StellarTrainingArchive(account, root).recordFirstFailureAfterSkip())

        val participating = StellarTrainingArchive(UUID.randomUUID(), root)
        assertTrue(participating.beginPractice())
        assertFalse(participating.dismissWelcome())
        assertFalse(participating.recordFirstFailureAfterSkip())
    }

    @Test
    fun unreadableOrUnsupportedArchivesKeepTheirOriginalBytesUntilReopened(@TempDir root: Path) {
        val account = UUID.randomUUID()
        val file = root.resolve("$account.dat")
        NbtIo.writeCompressed(CompoundTag().apply {
            putInt("Format", 2)
            putString("FutureField", "keep")
        }, file.toFile())
        val unsupported = Files.readAllBytes(file)
        NbtIo.writeCompressed(CompoundTag().apply { putString("Format", "unknown") }, file.toFile())
        val invalidFormat = Files.readAllBytes(file)

        for (original in listOf(unsupported, invalidFormat, byteArrayOf(1, 2, 3))) {
            Files.write(file, original)
            val archive = StellarTrainingArchive(account, root)
            assertTrue(archive.loadFailed)
            assertFalse(archive.dismissWelcome())
            assertFalse(archive.beginPractice())
            archive.pinPractice(UUID.randomUUID(), 1)
            assertTrue(archive.progress.practice.isEmpty())
            assertArrayEquals(original, Files.readAllBytes(file))
        }

        NbtIo.writeCompressed(CompoundTag().apply { putInt("Format", 1) }, file.toFile())
        val recovered = StellarTrainingArchive(account, root)
        assertFalse(recovered.loadFailed)
        assertTrue(recovered.dismissWelcome())
    }

    @Test
    fun readableLegacyArchivesMigrateWithProgress(@TempDir root: Path) {
        for (format in listOf(null, 0)) {
            val account = UUID.randomUUID()
            val file = root.resolve("$account.dat")
            NbtIo.writeCompressed(CompoundTag().apply {
                if (format != null) putInt("Format", format)
                putBoolean("Welcome", false)
                putBoolean("SkippedUntilFailure", true)
                putLong("GraduatedAt", 42L)
            }, file.toFile())
            val archive = StellarTrainingArchive(account, root)
            assertFalse(archive.loadFailed)
            assertTrue(archive.progress.started)
            assertTrue(archive.recordFirstFailureAfterSkip())
            val migrated = NbtIo.readCompressed(file.toFile())
            assertEquals(1, migrated.getInt("Format"))
            assertEquals(42L, migrated.getLong("GraduatedAt"))
            assertFalse(migrated.getBoolean("Welcome"))
        }
    }

    @Test
    fun archiveChangesPublishOnlyAfterSuccessfulWriteAndCanBeRetried(@TempDir root: Path) {
        val directory = root.resolve("profile")
        val backup = root.resolve("saved")
        val account = UUID.randomUUID()
        val device = UUID.randomUUID()
        val archive = StellarTrainingArchive(account, directory)
        val course = course()
        val lesson = course.byId.getValue("construction")
        val engine = StellarTrainingEngine(UUID.randomUUID(), lesson, StellarTrainingMode.GUIDED)
        val notices = ListTag().apply { add(CompoundTag().apply { putInt("Seen", 1) }) }
        assertTrue(archive.checkpoint(course, lesson, engine, CompoundTag()))
        Files.move(directory, backup)
        Files.createFile(directory)
        assertFalse(archive.clearCheckpoint())
        assertFalse(archive.rememberNotices(notices))
        assertFalse(archive.attempt(course, lesson, engine))
        assertFalse(archive.pinPractice(device, 2))
        assertNotNull(archive.restore(course))
        assertTrue(archive.progress.notices.isEmpty())
        assertTrue(archive.progress.history.isEmpty())
        assertTrue(archive.progress.practice.isEmpty())

        Files.delete(directory)
        Files.move(backup, directory)
        assertTrue(archive.clearCheckpoint())
        assertTrue(archive.rememberNotices(notices))
        assertTrue(archive.attempt(course, lesson, engine))
        assertTrue(archive.pinPractice(device, 2))
        val reopened = StellarTrainingArchive(account, directory)
        assertNull(reopened.restore(course))
        assertEquals(notices, reopened.progress.notices)
        assertEquals(1, reopened.progress.history.size)
        assertEquals(2, reopened.progress.practice[device])
        notices.clear()
        assertFalse(archive.progress.notices.isEmpty())
    }

    @Test
    fun checkpointVersionsAndAssessmentRecordsArePerPlayer(@TempDir root: Path) {
        val course = course()
        val lesson = course.byId.getValue("practicum")
        val account = UUID.randomUUID()
        val other = UUID.randomUUID()
        val instance = UUID.randomUUID()
        val archive = StellarTrainingArchive(account, root)
        val engine = StellarTrainingEngine(instance, lesson, StellarTrainingMode.ASSESSMENT)
        archive.dismissWelcome()
        assertTrue(archive.beginPractice())
        assertFalse(archive.beginPractice())
        val checkpoint = CompoundTag().apply { putString("scenario", "assessment") }
        assertTrue(archive.checkpoint(course, lesson, engine, checkpoint))
        assertNull(StellarTrainingArchive(other, root).restore(course))
        val resumed = StellarTrainingArchive(account, root)
        assertFalse(resumed.beginPractice())
        assertEquals("assessment", resumed.restore(course)?.session?.getString("scenario"))
        val updated = StellarTrainingCourse(course.version + 1, course.lessons, course.scenarios)
        assertNull(resumed.restore(updated))
        assertFalse(resumed.complete(course, lesson, engine, verified = true))
        resumed.attempt(course, lesson, engine)
        engine.observe(StellarTrainingEvent(instance, Type.SCANNED, "fault"))
        engine.observe(StellarTrainingEvent(instance, Type.FAULT_REPAIRED))
        engine.observe(StellarTrainingEvent(instance, Type.SCANNED, "clear"))
        engine.observe(StellarTrainingEvent(instance, Type.RESEARCH, "stage_1"))
        engine.observe(StellarTrainingEvent(instance, Type.PROMOTED, "1"))
        engine.observe(StellarTrainingEvent(instance, Type.CERTIFIED, "certification_1"))
        assertFalse(resumed.complete(course, lesson, engine, verified = true))
        engine.observe(StellarTrainingEvent(instance, Type.START))
        engine.observe(StellarTrainingEvent(instance, Type.HARVEST))
        engine.observe(StellarTrainingEvent(instance, Type.STOP))
        assertFalse(resumed.complete(course, lesson, engine))
        val blockedPath = root.resolve("blocked")
        val unwritable = StellarTrainingArchive(account, blockedPath)
        Files.createFile(blockedPath)
        assertFalse(unwritable.checkpoint(course, lesson, engine, checkpoint))
        assertNull(unwritable.progress.checkpoint)
        assertFalse(unwritable.complete(course, lesson, engine, verified = true))
        assertEquals(0L, unwritable.progress.graduatedAt)
        assertTrue(unwritable.progress.records.isEmpty())
        Files.delete(blockedPath)
        assertTrue(unwritable.checkpoint(course, lesson, engine, checkpoint))
        assertTrue(unwritable.complete(course, lesson, engine, verified = true))
        assertNotEquals(0L, StellarTrainingArchive(account, blockedPath).progress.graduatedAt)
        assertTrue(resumed.complete(course, lesson, engine, verified = true))
        val result = StellarTrainingArchive(account, root)
        assertNull(result.restore(course))
        assertNotEquals(0L, result.progress.graduatedAt)
        assertNotNull(result.progress.records["ASSESSMENT/practicum"])
        assertEquals(listOf(true, false), result.progress.history.map { it.passed })
        assertEquals(mapOf("structure" to 1), result.progress.history.first().errors)
        assertEquals(1, result.progress.history.first().corrections)
        assertTrue(result.progress.history.first().independent)
        assertTrue(StellarTrainingArchive(other, root).progress.records.isEmpty())
    }

    @Test
    fun rejectsBrokenReferencesPrerequisiteCyclesAndNonnumericLimits() {
        val missing = resource()
        missing.getAsJsonArray("lessons")[0].asJsonObject.addProperty("scenario", "missing")
        assertThrows(IllegalArgumentException::class.java) { StellarTrainingCourse.parse(listOf(missing)) }
        val cycle = resource()
        cycle.getAsJsonArray("lessons")[0].asJsonObject.add("prerequisites", JsonParser.parseString("[\"mining\"]"))
        assertThrows(IllegalArgumentException::class.java) { StellarTrainingCourse.parse(listOf(cycle)) }
        val fraction = resource()
        fraction.getAsJsonArray("scenarios")[0].asJsonObject.addProperty("faults", 1.1)
        assertThrows(ArithmeticException::class.java) { StellarTrainingCourse.parse(listOf(fraction)) }
    }

    @Test
    fun validatesResearchStillRequiredWhenTheInitialAndTargetStagesMatch() {
        val data = resource()
        val research = data.getAsJsonArray("scenarios").map { it.asJsonObject }.first { it.get("id").asString == "research" }
        research.addProperty("points", 0)
        research.addProperty("reserve", 1)
        val course = StellarTrainingCourse.parse(listOf(data))
        val rules = StellarEvolutionConfig.parse(json("/data/gt_shanhai/star_lifter/evolution.json"))
        assertFalse(course.validate(course.byId.getValue("research"), rules))
    }

    @Test
    fun assessmentAcceptsBothDirectAndQueuedResearchThroughSimulatedOperations() {
        val course = course()
        val lesson = course.byId.getValue("practicum")
        val rules = StellarEvolutionConfig.parse(json("/data/gt_shanhai/star_lifter/evolution.json"))
        val scenario = course.scenarios.getValue(lesson.scenario)
        val certificate = lesson.certification
        val first = StellarTrainingSession(rules, scenario)
        val second = StellarTrainingSession(rules, scenario)
        assertNotEquals(first.id, second.id)
        assertEquals(first.structure.faults, second.structure.faults)
        for ((session, queued) in listOf(first to false, second to true)) {
            val engine = StellarTrainingEngine(session.id, lesson, StellarTrainingMode.ASSESSMENT)
            session.onEvent = { engine.observe(it) }
            assertFalse(session.scanStructure())
            for (fault in session.structure.faults) {
                val target = requireNotNull(session.structure.target(fault))
                assertTrue(session.replace(listOf(fault), target.symbol, target.tier))
            }
            assertTrue(session.scanStructure())
            val protocol = rules.stages()[scenario.targetStage].prerequisite()
            if (queued) {
                // Leave enough reserve for an extra operating pass before queuing research.
                assertTrue(session.setWorking(true))
                repeat(80) { session.tick() }
                assertNotNull(session.lastBatch)
                assertTrue(session.setWorking(false))
            }
            if (queued) session.submit(Command.EVOLUTION_QUEUE, false, protocol, 1)
            else session.submit(Command.EVOLUTION_RESEARCH, false, protocol, 1)
            assertTrue(session.setWorking(true))
            repeat(60) { session.tick() }
            assertEquals(1, session.researchLevels[protocol])
            if (queued) {
                session.submit(Command.EVOLUTION_PROMOTE, false, "", 0)
                assertEquals(scenario.targetStage, session.stage)
                assertTrue(session.certified(certificate))
                assertFalse(engine.complete)
                // Promotion writes a formal certificate receipt. A fresh scan has the same 20-tick cooldown.
                repeat(20) { session.tick() }
            }
            session.submit(Command.EVOLUTION_CERTIFY, false, certificate, 0)
            assertEquals("action.pending", session.response(Command.EVOLUTION_CERTIFY)?.message())
            repeat(16) { session.tick() }
            assertTrue(session.certified(certificate))
            if (!queued) session.submit(Command.EVOLUTION_PROMOTE, false, "", 0)
            assertFalse(engine.complete)
            assertTrue(session.setWorking(false))
            assertTrue(session.setWorking(true))
            repeat(60) { session.tick() }
            assertFalse(engine.complete)
            assertTrue(session.setWorking(false))
            assertTrue(engine.complete) {
                "Queued=$queued, pending=${engine.pending?.id}, verified=${engine.completed}, " +
                    "remaining=${session.remaining}, batch=${session.lastBatch}"
            }
            assertEquals(scenario.targetStage, session.operatingStage)
            assertTrue(session.remaining.signum() > 0)
            assertTrue(session.materialsRemaining > scenario.faults)
        }
    }

    @Test
    fun playbackAndPauseCannotAdvancePracticeAndTechnicalRecoveryIsCheckpointed() {
        val lesson = course().byId.getValue("diagnosis")
        val id = UUID.randomUUID()
        val driver = StellarTrainingEngine(id, lesson, StellarTrainingMode.GUIDED)
        fun event(type: Type, target: String = "") = driver.observe(StellarTrainingEvent(id, type, target))
        driver.tick()
        assertEquals(StellarTrainingEngine.Phase.INTRODUCING, driver.phase)
        driver.suspend(forDemo = true)
        assertFalse(event(Type.VIEW, "diagnostics"))
        driver.suspend()
        assertFalse(event(Type.SCANNED, "fault"))
        driver.resume()
        assertTrue(event(Type.VIEW, "diagnostics"))
        assertTrue(event(Type.SCANNED, "fault"))
        assertEquals(StellarTrainingEngine.Phase.CORRECTING, driver.phase)
        val resumed = StellarTrainingEngine(id, lesson, StellarTrainingMode.GUIDED, driver.checkpoint())
        resumed.resume()
        assertEquals(StellarTrainingEngine.Phase.CORRECTING, resumed.phase)
        assertTrue(resumed.observe(StellarTrainingEvent(id, Type.FAULT_REPAIRED)))
        assertEquals(1, resumed.corrections)
        assertTrue(resumed.observe(StellarTrainingEvent(id, Type.SCANNED, "clear")))
        assertEquals(StellarTrainingEngine.Phase.COMPLETED, resumed.phase)
    }

    @Test
    fun narrativeRotatesAfterCooldownAndCanBeReviewedAfterReload() {
        val kind = StellarTrainingNarrative.Moment.RETURN
        val narrative = StellarTrainingNarrative()
        narrative.post(kind, 10)
        narrative.post(kind, 80)
        assertEquals(listOf(1), narrative.review().map { it.variant })
        narrative.post(kind, 170)
        assertEquals(listOf(2, 1), narrative.review().map { it.variant })
        val restored = StellarTrainingNarrative()
        restored.restore(narrative.snapshot())
        assertEquals(listOf(2, 1), restored.review().map { it.variant })
        restored.post(kind, 0)
        assertEquals(listOf(1, 2, 1), restored.review().map { it.variant })
    }

    @Test
    fun samplesSimulationTickCostWithAnActiveCourse() {
        val course = course()
        val lesson = course.byId.getValue("mining")
        val rules = StellarEvolutionConfig.parse(json("/data/gt_shanhai/star_lifter/evolution.json"))
        val scenario = course.scenarios.getValue(lesson.scenario).let { it.copy(reserve = it.reserve * 256.toBigInteger()) }
        val session = StellarTrainingSession(rules, scenario)
        val engine = StellarTrainingEngine(session.id, lesson, StellarTrainingMode.FREE)
        var batches = 0
        session.onEvent = {
            if (it.type == Type.HARVEST) batches++
            engine.observe(it)
        }
        assertTrue(session.setWorking(true))
        repeat(100) { session.tick() }
        val ticks = 4000
        val duration = measureNanoTime { repeat(ticks) { session.tick() } }
        assertTrue(batches > 100)
        assertTrue(session.points.signum() > 0)
        assertTrue("extract" in engine.completed)
        println("Training headless performance: " + ticks + " active ticks, " + batches + " batches including warm-up, " +
            duration / 1_000_000.0 + " ms measured")
    }
}
