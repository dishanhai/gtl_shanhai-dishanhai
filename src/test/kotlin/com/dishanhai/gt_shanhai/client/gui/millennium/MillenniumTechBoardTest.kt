package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalScroll
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Flow
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Job
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Research
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Snapshot
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWork
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.google.gson.JsonParser
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path

class MillenniumTechBoardTest {
    private val before = MillenniumTech.before("c2")
    private val after = before.research("c2")
    private val proposal = MillenniumProposal("research", "c2", before.revision())

    private fun sample(current: MillenniumTech = before, access: String = "write", request: Int = 0,
                       result: String = "", tick: Long = 10, job: Job? = null, formed: Boolean = true,
                       work: MillenniumWork = MillenniumWork.idle(
                           MillenniumWork.gradeFor(Integer.bitCount(current.mask())), current.profile())) =
        Snapshot(tick, formed, true, if (!formed) "unformed" else if (job == null) "idle" else "working", 0, true, job,
            emptyList(), -1, -1, 0, null, null, false, emptyList(), false, true,
            Research(current, if (job == null) current else before, access, request, result, work))

    private fun order(state: String = "running", ticks: Int = 7, id: Long = 19L) =
        MillenniumWork(2, 2, "c2", ticks, 30, state, id,
            if (state == "material") "block.gt_shanhai.millennium_core" else "",
            if (state == "material") 5 else 0, "off")

    @Test
    fun exactChartLabelsAndFullNamesSelectTheSameNodeOnEnterInEveryLocale() {
        val dir = Path.of("src/main/resources/assets/gt_shanhai/lang")
        val ids = MillenniumTech.nodes().map { it.id() }
        for (locale in listOf("zh_cn", "zh_tw", "en_us")) {
            val table = JsonParser.parseString(Files.readString(dir.resolve("$locale.json"))).asJsonObject
            fun label(key: String) = table.get("gt_shanhai.millennium.ui.research.$key").asString
            assertEquals(ids, researchMatches(" ", ::label))
            for (id in ids) {
                for (value in listOf(label("node.$id"), label("short.$id"), id.uppercase())) {
                    val query = researchQuery(value)
                    assertEquals(value, query, "$locale / $id")
                    assertEquals(id, researchMatches(query, ::label).firstOrNull(), "$locale / $value")
                }
            }
        }
    }

    @Test
    fun tickingReadoutsKeepTheirHoverDelayUntilTheTargetChangesOrCaptureStarts() {
        val delay = MillenniumHintDelay()
        for (time in 0L..300L step 100L) assertFalse(delay.ready("task:19", time))
        assertFalse(delay.ready("task:19", 389L))
        assertTrue(delay.ready("task:19", 390L))
        assertTrue(delay.ready("task:19", 500L))
        assertFalse(delay.ready("task:20", 550L))
        assertFalse(delay.ready(null, 940L))
        assertFalse(delay.ready("task:20", 950L))
        assertTrue(delay.ready("task:20", 1340L))
        delay.reset()
        assertFalse(delay.ready("task:20", 1350L))
    }

    @Test
    fun detailAndReportTracksRollBackCancelledDragsAndRetireHiddenTargets() {
        val track = TerminalScroll()
        val bar = WorkbenchArea(180, 20, 6, 120)
        assertEquals(0, track.bind(bar, 0, 120, 180))
        assertFalse(track.press(179.0, 23.0))
        assertTrue(track.press(182.0, 23.0))
        assertTrue(track.drag(70.0) > 0)
        assertEquals(0, track.cancel())
        assertTrue(track.press(182.0, 23.0))
        assertEquals(180, track.drag(170.0, release = true))
        assertFalse(track.dragging)
        track.hide()
        assertFalse(track.press(182.0, 125.0))
    }

    @Test
    fun admissionIsNotCompletionAndRemainsTrackedAcrossAHoldAndLongDisconnect() {
        val plan = MillenniumTechPlan()
        plan.review(proposal, sample().research())
        plan.confirm(10, 0) { 5 }
        val running = sample(request = 5, result = "accepted", work = order())
        plan.update(running, 100)
        assertEquals("receipt.accepted", plan.takeMessage())
        assertFalse(plan.pending)
        assertTrue(plan.tracking)
        assertFalse(proposal.valid(running.research()))
        plan.update(sample(request = 5, result = "accepted", work = order("offline")), 1_000)
        plan.update(null, 80_000)
        assertTrue(plan.tracking)
        assertNull(plan.takeMessage())
        val done = sample(after, request = 5, result = "success")
        plan.update(done, 81_000)
        assertEquals("success", plan.takeMessage())
        assertFalse(plan.tracking)
        plan.update(done, 81_500)
        assertNull(plan.takeMessage())
    }

    @Test
    fun lastRevisionOffersResumeButNeverAnotherPauseOrNewOrder() {
        val last = Long.MAX_VALUE - 1
        val tech = MillenniumTech(before.mask(), before.points(), before.carry(), before.profile(), last, before.jobs())
        val pause = MillenniumProposal("pause", "c2", last, 19L)
        assertFalse(pause.valid(sample(tech, work = order()).research()))
        assertFalse(pause.valid(sample(tech, work = order("material")).research()))
        assertFalse(proposal.copy(revision = last).valid(sample(tech).research()))
        for (state in listOf("paused", "material", "blocked")) {
            val held = sample(tech, work = order(state)).research()
            assertTrue(pause.copy(action = "resume").valid(held))
        }
    }

    @Test
    fun holdCommandsAreScopedToTheOwnerNodeRevisionAndJobAndResumeGetsItsOwnReceipt() {
        val pause = MillenniumProposal("pause", "c2", before.revision(), 19L)
        val resume = pause.copy(action = "resume")
        val running = sample(request = 1, result = "accepted", work = order())
        val paused = sample(request = 2, result = "paused", work = order("paused"))
        assertTrue(pause.valid(running.research()))
        assertFalse(resume.valid(running.research()))
        assertFalse(pause.valid(paused.research()))
        val offline = sample(work = order("offline"), formed = false)
        assertTrue(pause.valid(offline.research()))
        assertTrue(pause.available(offline))
        assertFalse(resume.available(offline))
        assertFalse(proposal.available(offline))
        for (state in listOf("paused", "material", "blocked")) {
            val held = sample(work = order(state)).research()
            assertTrue(resume.valid(held))
            assertFalse(resume.copy(target = "c3").valid(held))
            assertFalse(resume.copy(revision = before.revision() + 1).valid(held))
            assertFalse(resume.copy(workId = 20L).valid(held))
            assertFalse(resume.valid(sample(access = "read", work = order(state)).research()))
        }
        assertFalse(resume.valid(sample(work = order("offline")).research()))
        val plan = MillenniumTechPlan()
        plan.review(pause, running.research())
        plan.confirm(12, 0) { 2 }
        plan.update(paused, 120)
        assertEquals("receipt.paused", plan.takeMessage())
        assertFalse(plan.tracking)
        plan.review(resume, paused.research())
        plan.confirm(13, 220) { 3 }
        plan.update(sample(after, request = 1, result = "success"), 230)
        assertNull(plan.takeMessage())
        plan.update(sample(request = 3, result = "accepted", work = order()), 240)
        assertEquals("receipt.accepted", plan.takeMessage())
        plan.update(sample(after, request = 3, result = "success"), 1_500)
        assertEquals("success", plan.takeMessage())
        assertEquals("c2", MillenniumTechSounds.receiptCue("resume", "c2"))
        assertNull(MillenniumTechSounds.receiptCue("pause", "c2"))
    }

    @Test
    fun forecastingUsesTheExistingGradeEvenWhenTheLegacyArchiveIsEmpty() {
        val fresh = MillenniumEvolution(sample(MillenniumTech.empty()).research())
        assertEquals(1, fresh.grade)
        assertEquals(2, fresh.target)
        assertEquals(60, fresh.duration)
        val legacy = MillenniumEvolution(sample(MillenniumTech.empty(), work = MillenniumWork.idle(5, "off")).research())
        assertEquals(5, legacy.grade)
        assertEquals(5, legacy.target)
        assertEquals(30, legacy.duration)
        assertFalse(legacy.building)
        assertTrue(legacy.materials.isEmpty())
        val last = MillenniumEvolution(sample(MillenniumTech.before("x")).research())
        assertEquals(6, last.target)
        assertEquals(100, last.duration)
        val tuned = MillenniumEvolution(sample(MillenniumTech.before("x").research("x")).research())
        assertFalse(tuned.complete)
        assertEquals(30, tuned.duration)
        assertFalse(tuned.building)
        val full = MillenniumTech(0x7ffff, 0, 0, "off", 19, MillenniumTech.before("g6").jobs())
        val complete = MillenniumEvolution(sample(full).research())
        assertEquals(6, complete.grade)
        assertEquals(0, complete.duration)
        assertTrue(complete.complete)
    }

    @Test
    fun starUsesOnlyCommittedGradesAndTheActualWorkOrder() {
        val fresh = MillenniumEvolution(sample(MillenniumTech.empty()).research())
        assertTrue(fresh.building)
        assertNull(fresh.star.destination)
        assertNull(fresh.star.change())
        val legacy = MillenniumEvolution(sample(MillenniumTech.empty(), work = MillenniumWork.idle(5, "off")).research())
        assertEquals(5, legacy.star.grade)
        assertTrue(legacy.star.shielded)
        assertNull(legacy.star.profile)
        assertNull(legacy.star.change())
        for (state in listOf("running", "offline", "material", "blocked", "paused")) {
            val ordinary = MillenniumStar(order(state))
            assertNull(ordinary.destination)
            assertNull(ordinary.change())
            val last = MillenniumStar(MillenniumWork(3, 4, "g4", 59, 60, state, 23L,
                if (state == "material") "block.gt_shanhai.millennium_core" else "",
                if (state == "material") 3 else 0, "off"))
            assertEquals(3, last.grade)
            assertEquals(4, last.destination)
            assertFalse(last.shielded)
            assertEquals(state != "running", last.held)
            assertNotNull(last.change())
        }
        assertTrue(MillenniumStar(MillenniumWork.idle(4, "off")).shielded)
        val beforeTuning = MillenniumStar(MillenniumWork(5, 6, "x", 99, 100, "running", 24L, "", 0, "off"))
        assertNull(beforeTuning.profile)
        for (profile in listOf("off", "g", "c", "s")) {
            val complete = MillenniumStar(MillenniumWork.idle(6, profile))
            assertNull(complete.destination)
            assertEquals(profile, complete.profile)
            assertNotNull(complete.tuning())
        }
    }

    @Test
    fun theVisualTimelineCannotExtrapolateACompletionOrContinueDuringAHold() {
        val motion = MillenniumTechMotion()
        val idle = MillenniumWork.idle(1, "off")
        motion.select(50)
        assertEquals(1, motion.frame(idle, "g1", 180, false)?.grade)
        assertNull(motion.frame(idle, "g1", 2_000, false))
        val current = order(ticks = 10)
        assertEquals("c2", motion.frame(current, "s2", 2_100, false)?.id)
        val next = order(ticks = 20)
        val first = requireNotNull(motion.frame(next, "s2", 2_300, false))
        val interpolated = requireNotNull(motion.frame(next, "s2", 2_400, false))
        val last = requireNotNull(motion.frame(next, "s2", 8_000, false))
        assertTrue(first.phase < interpolated.phase && interpolated.phase < last.phase)
        assertEquals(next.fraction().toDouble(), last.phase, 0.0001)
        for (state in listOf("paused", "blocked", "material", "offline"))
            assertNull(motion.frame(order(state), "s1", 9_000, false))
        assertNull(motion.frame(current, "s1", 10_000, true))
        assertNull(motion.frame(null, "s1", 10_100, false))
    }

    @Test
    fun pulsesFollowTheInstalledStageWithoutCompletingUnrelatedNodes() {
        for (level in 1..2) {
            val local = MillenniumPulse(level, "g2", .5)
            assertEquals(1.0, local.light("g2"))
            assertEquals(0.0, local.light("g1"))
            assertNull(local.flow("g1", "g2"))
        }
        val parents = MillenniumPulse(3, "c4", .2)
        assertNotNull(parents.flow("c2", "c4"))
        assertNull(parents.flow("c1", "c2"))
        val branch = MillenniumPulse(4, "s2", .55)
        assertNotNull(branch.flow("s3", "s4"))
        assertNull(branch.flow("c3", "c4"))
        val merge = MillenniumPulse(5, "g3", .4)
        for (id in listOf("g4", "c4", "s4")) assertNotNull(merge.flow(id, "x"))
        val core = MillenniumPulse(6, "x", .06)
        assertTrue(requireNotNull(core.flow("c4", "x")) > requireNotNull(core.copy(phase = .24).flow("c4", "x")))
        assertNull(core.flow("c1", "c2"))
    }

    @Test
    fun proposalSurvivesIncomeButNotLosingOwnershipOrChangesToTheTree() {
        val plan = MillenniumTechPlan()
        val sample = sample()
        plan.review(proposal, sample.research())
        plan.update(sample(before.work()), 100)
        assertSame(proposal, plan.quote)
        plan.update(sample(formed = false), 110)
        assertNull(plan.quote)
        assertEquals("receipt.offline", plan.takeMessage())
        for (changed in listOf(sample(after), sample(access = "read"), sample(access = "damaged"), null)) {
            plan.review(proposal, sample.research())
            plan.update(changed, 200)
            assertNull(plan.quote)
            assertEquals("stale", plan.result)
        }
        plan.review(proposal, sample.research())
        plan.cancel()
        plan.confirm(10, 0) { error("Cancellation dispatched a research request") }
        assertFalse(plan.pending)
    }

    @Test
    fun onlyTheMatchingResponseCanSettleOneRequest() {
        val plan = MillenniumTechPlan()
        plan.review(proposal, sample().research())
        plan.confirm(10, 0) { assertEquals(proposal, it); 7 }
        plan.confirm(10, 1) { error("Duplicate confirmation") }
        plan.update(sample(after, request = 6, result = "success"), 1_000)
        assertTrue(plan.pending)
        assertEquals("", plan.result)
        plan.update(sample(request = 7, result = "denied"), 2_000)
        assertFalse(plan.pending)
        assertEquals("denied", plan.result)
        plan.update(sample(after, request = 7, result = "success"), 2_500)
        assertEquals("denied", plan.result)
        plan.review(proposal, sample().research())
        plan.confirm(10, 3_000) { 8 }
        plan.update(sample(after, request = 8, result = "success"), 3_001)
        assertEquals("success", plan.result)
        assertFalse(plan.pending)
    }

    @Test
    fun timeoutDoesNotAuthorizeRetryWithoutFreshEvidence() {
        val plan = MillenniumTechPlan()
        plan.review(proposal, sample().research())
        plan.confirm(10, 0) { 13 }
        plan.update(null, 6_000)
        assertTrue(plan.pending)
        assertEquals("timeout", plan.result)
        plan.update(sample(), 6_100)
        assertTrue(plan.pending)
        plan.update(sample(tick = 11), 6_200)
        assertFalse(plan.pending)
        assertEquals("timeout", plan.result)
        plan.review(proposal, sample().research())
        plan.confirm(11, 6_300) { 0 }
        assertFalse(plan.pending)
        assertEquals("unsent", plan.result)
    }

    @Test
    fun lateReceiptIsAnnouncedOnceUntilANewReviewSupersedesIt() {
        val plan = MillenniumTechPlan()
        plan.review(proposal, sample().research())
        plan.confirm(10, 0) { 14 }
        plan.update(sample(tick = 11), 6_000)
        assertFalse(plan.pending)
        assertEquals("receipt.timeout", plan.takeMessage())
        assertTrue(plan.tracking)
        plan.update(sample(request = 13, result = "success", tick = 12), 6_500)
        assertNull(plan.takeMessage())
        val late = sample(after, request = 14, result = "success", tick = 13)
        plan.update(late, 7_000)
        plan.update(late, 7_500)
        assertTrue(plan.tracking)
        assertEquals("success", plan.takeMessage())
        assertSame(proposal, plan.submitted)
        assertFalse(plan.tracking)
        plan.update(late, 8_000)
        assertNull(plan.takeMessage())

        val next = MillenniumProposal("research", "c3", after.revision())
        val funded = MillenniumTech(after.mask(), 36, 0, "off", after.revision(), after.jobs())
        plan.review(next, sample(funded).research())
        plan.confirm(14, 8_100) { 15 }
        plan.update(sample(funded, request = 14, result = "success", tick = 15), 8_200)
        assertNull(plan.takeMessage())
        plan.update(sample(funded.research("c3"), request = 15, result = "success", tick = 16), 8_300)
        assertEquals("success", plan.takeMessage())
        assertSame(next, plan.submitted)
        assertNull(plan.takeMessage())
    }

    @Test
    fun lateSuccessAfterReviewMustNotAnnounceThePreviousOperation() {
        val plan = MillenniumTechPlan()
        plan.review(proposal, sample().research())
        plan.confirm(10, 0) { 20 }
        plan.update(sample(tick = 11), 5_001)
        val other = proposal.copy(target = "c3")
        plan.review(other, sample().research())
        assertSame(other, plan.quote)
        assertNull(plan.submitted)
        assertFalse(plan.tracking)
        plan.update(sample(after, request = 20, result = "success", tick = 12), 5_010)
        assertNull(plan.quote)
        assertEquals("receipt.stale", plan.takeMessage())
        assertNull(plan.takeMessage())
    }

    @Test
    fun narrationDistinguishesAStaleViewAndDamagedArchiveFromARejectedRequest() {
        val plan = MillenniumTechPlan()
        val live = sample().research()
        assertNull(live.techIssue(false))
        assertEquals("stale", live.techIssue(true))
        assertEquals("damaged", sample(access = "damaged").research().techIssue(false))
        assertEquals("refresh", (null as Research?).techIssue(false))
        for (access in listOf("damaged", "unbound", "read", null)) {
            plan.review(proposal, live)
            plan.update(access?.let { sample(access = it) }, 250)
            assertEquals(access ?: "stale", plan.takeMessage())
            assertNull(plan.quote)
            assertNull(plan.takeMessage())
        }
        plan.review(proposal, live)
        plan.confirm(10, 500) { 31 }
        plan.update(sample(access = "damaged", request = 31, result = "damaged"), 900)
        assertEquals("receipt.damaged", plan.takeMessage())
    }

    @Test
    fun bindingAndTuningRequireDifferentAccessAndExplicitTargets() {
        val claim = MillenniumProposal("bind", "", before.revision())
        assertTrue(claim.valid(sample(access = "bind").research()))
        assertFalse(claim.copy(target = "g").valid(sample(access = "bind").research()))
        assertFalse(proposal.valid(sample(access = "bind").research()))
        for (mode in listOf("read", "unbound", "damaged", "write"))
            assertFalse(claim.valid(sample(access = mode).research()))
        val complete = MillenniumTech.before("x").research("x")
        val tune = MillenniumProposal("tune", "c", complete.revision())
        assertTrue(tune.valid(sample(complete).research()))
        assertFalse(tune.copy(target = "off").valid(sample(complete).research()))
        assertFalse(tune.copy(target = "bad").valid(sample(complete).research()))
        assertFalse(tune.valid(sample(complete, "read").research()))
        assertFalse(tune.valid(sample(complete.tune("g")).research()))
    }

    @Test
    fun comparisonUsesOnlyThePaidRowsAfterARuleChange() {
        fun batch(path: String, mode: Int, ticks: Int, gas: String, amount: Long, progress: Int = 0,
                  namespace: String = "gt_shanhai") =
            Job(ResourceLocation(namespace, path), mode, progress, ticks, 0L,
                listOf(Flow("fluid", ResourceLocation("gtceu", gas + "_plasma"), amount, -1)), emptyList())

        fun check(tech: MillenniumTech, job: Job?, vararg changed: Pair<MillenniumMetric, Long>) {
            val overrides = changed.toMap()
            for (metric in MillenniumMetric.entries)
                assertEquals(overrides[metric] ?: metric.read(tech), metric.readActive(tech, job), metric.key)
        }
        val generator = MillenniumTech.before("g2").research("g2")
        val helium = "millennium_generation/helium"
        check(generator, batch(helium, 0, 160, "helium", 14_848), MillenniumMetric.HELIUM to 14_848L)
        check(MillenniumTech.before("g3").research("g3"), batch("millennium_generation/oxygen", 0, 192, "oxygen", 14_848),
            MillenniumMetric.OXYGEN to 14_848L)
        check(MillenniumTech.before("s2"), batch("millennium_synthesis/deuterium", 1, 90, "helium", 4_096, 90),
            MillenniumMetric.DEUTERIUM to 90L)
        check(MillenniumTech.before("x").research("x").tune("s"),
            batch("millennium_synthesis/tritium", 1, 72, "oxygen", 3_584, 63),
            MillenniumMetric.TRITIUM to 72L, MillenniumMetric.PLASMA to 3_584L)

        check(generator, null)
        check(generator, batch(helium, 0, 160, "helium", 14_848, -1))
        check(generator, batch(helium, 1, 160, "helium", 14_848))
        check(generator, batch(helium, 0, 160, "oxygen", 14_848))
        check(generator, batch(helium, 0, 160, "helium", 14_848, namespace = "other"))
        check(before, batch("millennium_generation/compute_helium", 0, 200, "helium", 4_096))
        check(before, batch("millennium_synthesis/research_hatch", 1, 200, "helium", 8_192))
    }

    @Test
    fun effectsUseOnlyTransitivePrerequisitesAndTheSharedRuleTable() {
        for (node in MillenniumTech.nodes()) {
            val id = node.id()
            if (id == "x") {
                assertNull(MillenniumMetric.effect(id))
                continue
            }
            val (metric, base, next) = requireNotNull(MillenniumMetric.effect(id))
            val current = MillenniumTech.before(id)
            assertEquals(base, metric.read(current))
            assertEquals(next, metric.read(current.research(id)))
            assertNotEquals(base, next)
        }
        assertEquals(Triple(MillenniumMetric.GENERATION, 256L, 1_024L), MillenniumMetric.effect("c1"))
        assertEquals(Triple(MillenniumMetric.GENERATION, 1_024L, 8_192L), MillenniumMetric.effect("c2"))
        assertEquals(Triple(MillenniumMetric.SYNTHESIS, 1_024L, 8_192L), MillenniumMetric.effect("c3"))
        assertEquals(Triple(MillenniumMetric.GENERATION, 8_192L, 131_072L), MillenniumMetric.effect("c4"))
        assertEquals(Triple(MillenniumMetric.TRITIUM, 92L, 80L), MillenniumMetric.effect("s3"))
        assertEquals(Triple(MillenniumMetric.HELIUM, 13_824L, 12_288L), MillenniumMetric.effect("g4"))
        assertEquals(Triple(MillenniumMetric.PLASMA, 4_096L, 3_328L), MillenniumMetric.effect("s4"))
        assertEquals(Triple(MillenniumMetric.CHAOS, 1_728L, 1_600L), MillenniumMetric.effect("g5"))
        assertEquals(Triple(MillenniumMetric.CHAOS, 1_600L, 1_472L), MillenniumMetric.effect("g6"))
        assertEquals(Triple(MillenniumMetric.GENERATION, 524_288L, 2_097_152L), MillenniumMetric.effect("c6"))
        assertEquals(Triple(MillenniumMetric.PLASMA, 3_072L, 2_560L), MillenniumMetric.effect("s6"))
        val job = Job(ResourceLocation("gt_shanhai", "helium"), 0, 7, 160, 0, emptyList(), emptyList())
        assertEquals(1_024L, sample(after, job = job).ratedCwu())
        assertEquals(8_192L, sample(after).ratedCwu())
        val tuned = MillenniumTech.before("x").research("x").tune("c")
        assertEquals(Long.MAX_VALUE, sample(tuned).ratedCwu())
        assertEquals(Long.MAX_VALUE, MillenniumMetric.SYNTHESIS.read(tuned))
    }

    @Test
    fun progressUsesTheActualOrderAndCannotBeConfusedWithInsufficientPoints() {
        assertEquals("unknown", chartState(null, null, "c2"))
        assertEquals("ready", chartState(before, null, "c2"))
        assertEquals("working", chartState(before, order(), "c2"))
        assertEquals("done", chartState(before, order(), "c1"))
        for (state in listOf("paused", "material", "offline", "blocked")) {
            assertEquals("held", chartState(before, order(state), "c2"))
        }
        assertEquals(3, listOf("working", "held", "short").map(::techMark).distinct().size)
    }

    @Test
    fun partialForksNavigateToTheUnfinishedStudyAndOnlyCycleReadyOptions() {
        val tech = MillenniumTech(0x15, 3, 21, "off", 3, MillenniumTech.Jobs(0, 4, 0, 0, 0, 1))
        assertEquals(MillenniumMetric.OXYGEN, MillenniumMetric.overview('g', "c2", tech))
        assertEquals(MillenniumMetric.HELIUM, MillenniumMetric.overview('g', "g2", tech))
        assertEquals(MillenniumMetric.SYNTHESIS, MillenniumMetric.overview('c', "c3", tech))
        assertEquals(MillenniumMetric.TRITIUM, MillenniumMetric.overview('s', "s3", tech))
        assertNull(MillenniumMetric.overview('*', "x", tech))
        assertEquals("g2", tech.branchFocus('g', null))
        assertEquals("c2", tech.branchFocus('c', null))
        assertEquals("s1", tech.branchFocus('s', null))
        assertEquals("c2", tech.suggestion("x")?.id())
        assertEquals(6_579L, tech.missingUnits(requireNotNull(tech.suggestion("c4"))))
        val funded = MillenniumTech(tech.mask(), 36, 21, "off", 3, MillenniumTech.before("x").jobs())
        assertEquals("c3", funded.branchFocus('c', "c3"))
        assertEquals("c2", funded.suggestion("c4", cycle = true)?.id())
        assertEquals("c3", funded.suggestion("c2", cycle = true)?.id())
        assertEquals("s1", funded.suggestion("c3", cycle = true)?.id())
        assertEquals("g2", funded.suggestion("s1", cycle = true)?.id())
        assertEquals("g4", MillenniumTech.before("x").branchFocus('g', null))
    }

    @Test
    fun singleRecommendationPrioritizesTheInspectedPathAndPreservesFractionalProgress() {
        val node = requireNotNull(MillenniumTech.node("g1"))
        var state = MillenniumTech.empty().finish("helium", true)
        assertEquals(2_400L, state.missingUnits(node))
        repeat(199) { state = state.work() }
        assertEquals(2_201L, state.missingUnits(node))
        assertEquals("c1", state.suggestion("c4")?.id())
        assertEquals("c2", before.suggestion("c4")?.id())
        assertEquals("g5", MillenniumTech.before("x").research("x").suggestion("g1")?.id())
        val full = MillenniumTech(0x7ffff, 0, 0, "off", 19, MillenniumTech.before("g6").jobs())
        assertNull(full.suggestion("g1"))
        assertEquals(0L, MillenniumTech(0, Long.MAX_VALUE, 0, "off", 0, state.jobs()).missingUnits(node))
    }

    @Test
    fun desktopAndListTargetsRemainDistinctAndInsideTheCurrentLayer() {
        for ((w, h) in listOf(320 to 240, 480 to 270, 598 to 332, 640 to 360, 640 to 480,
            960 to 540, 1200 to 340, 720 to 920, 1920 to 1080)) {
            for (filter in "*gcs") for (toast in listOf(null, WorkbenchArea(w - 165, 0, 165, 32))) {
                val a = MillenniumTechLayout(w, h, toast, filter)
                if (a.deferred) continue
                if (toast != null) assertFalse(a.frame.overlaps(toast))
                assertEquals(if (filter == '*') 19 else 7, a.nodes.size)
                assertFalse(a.header.overlaps(a.tabs))
                val key = "$w × $h / $filter"
                for (node in a.nodes) {
                    assertTrue(a.graph.contains(node.cell), "$key / $node")
                    if (a.wide) assertFalse(a.detail.overlaps(node.cell))
                    assertTrue(node.cell.contains(node.x.toDouble(), node.y.toDouble()))
                    assertTrue(node.cell.height >= 11)
                    for (other in a.nodes) if (other !== node)
                        assertFalse(node.cell.overlaps(other.cell), "$key / $node / $other")
                }
            }
        }
    }
}
