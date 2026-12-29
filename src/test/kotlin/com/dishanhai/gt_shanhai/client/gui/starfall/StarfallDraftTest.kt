package com.dishanhai.gt_shanhai.client.gui.starfall

import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Action
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Program
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Target
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.*
import net.minecraft.core.BlockPos
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class StarfallDraftTest {
    private val first = Target(0, 0)
    private val second = Target(1, 2)
    private val allResearch = Tech.values().map { Research(it, it.max(), 0, it == Tech.RANGE) }

    private fun node(i: Int, locked: Boolean = false, fate: Fate = Fate.NORMAL, fleet: Boolean = true,
                     sealed: Boolean = false, broken: Int = 0, protected: Int = 0, planets: Int = 3,
                     crisis: Boolean = false) =
        Node(i, 0, 0, planets, broken, protected, fleet, crisis, sealed, 0, locked, fate)

    private fun view(serial: Long = 0, revision: Long = 10, session: Long = 100, sector: Int = 1,
                     pos: BlockPos = BlockPos.ZERO, notice: Notice = Notice.NONE, blocked: Notice = Notice.NONE,
                     editable: Boolean = true, phase: Phase = Phase.IDLE, pulse: Int = 0, plan: Plan? = null,
                     nodes: List<Node> = listOf(node(0), node(1), node(2)),
                     research: List<Research> = emptyList(), receipt: Plan? = null,
                     archiveBlocked: Notice = Notice.FINISH, remoteLocks: List<Int> = emptyList(),
                     formed: Boolean = true, linked: Boolean = true) =
        StarfallView(pos, session, revision, serial, false, editable, formed, linked, sector, 1, 2,
            2, 1, phase, 0, pulse, 0, notice, blocked, nodes, research, emptyList(), plan, receipt,
            archiveBlocked, remoteLocks)

    private fun quote(vararg targets: Target, program: Program = Program.CRACK, range: Int = 0) =
        Plan(program, range, targets.toList(), targets.map { Hit(it, false, 0, Fate.NORMAL, null, 0) },
            64, 64000, 0, 360, 360)

    @Test fun onlyAnAcknowledgedMatchingQuoteCanLaunch() {
        val plan = quote(second, first)
        val d = StarfallDraft(view())
        assertNull(d.request(Action.PREVIEW))
        d.toggle(second)
        d.toggle(first)
        d.toggle(Target(2, 1))
        assertEquals(plan.targets(), d.targets.toList())
        assertNull(d.request(Action.FIRE))
        val q = d.request(Action.PREVIEW)!!
        assertEquals(plan.targets(), q.targets())
        assertFalse(d.planning)
        assertNull(d.request(Action.PREVIEW))
        d.changeProgram(Program.SHOCK)
        d.toggle(first)
        assertEquals(Program.CRACK, d.program)
        assertEquals(plan.targets(), d.targets.toList())
        assertTrue(d.accept(view(notice = Notice.PREVIEW, plan = plan)))
        assertEquals(q, d.pending)
        assertFalse(d.quoted)
        assertTrue(d.accept(view(1, notice = Notice.PREVIEW, plan = plan, blocked = Notice.POWER)))
        assertNull(d.pending)
        assertTrue(d.quoted)
        assertNull(d.request(Action.FIRE))
        assertTrue(d.accept(view(1, notice = Notice.PREVIEW, plan = plan)))
        assertTrue(d.canFire)
        val fire = d.request(Action.FIRE)!!
        assertEquals(q.program(), fire.program())
        assertEquals(q.range(), fire.range())
        assertEquals(q.targets(), fire.targets())
        assertNull(d.request(Action.FIRE))
        assertTrue(d.accept(view(2, 11, notice = Notice.STARTED, phase = Phase.CHARGING, plan = plan)))
        assertNull(d.pending)
        assertFalse(d.quoted)
        assertTrue(d.targets.isEmpty())
        assertFalse(d.planning)
    }

    @Test fun wrongSessionStationOrOlderDataCannotAcknowledgeARequest() {
        val d = StarfallDraft(view(2))
        val order = d.request(Action.SURVEY)
        assertFalse(d.accept(view(3, session = 101)))
        assertFalse(d.accept(view(3, pos = BlockPos(1, 0, 0))))
        assertFalse(d.accept(view(3, 9)))
        assertFalse(d.accept(view(1, 11)))
        assertEquals(order, d.pending)
        assertTrue(d.accept(view(3, notice = Notice.DENIED, editable = false)))
        assertNull(d.pending)
        assertNull(d.request(Action.SURVEY))
        assertFalse(d.available(first))
    }

    @Test fun neverReuseAnUnsolicitedStaleOrDifferentPlan() {
        val p = quote(first, second)
        for (wrong in listOf(quote(second, first), quote(first, second, program = Program.SHIELD),
            quote(first), quote(first, second, range = 1))) {
            val d = StarfallDraft(view())
            d.toggle(first)
            d.toggle(second)
            d.request(Action.PREVIEW)
            d.accept(view(1, notice = Notice.PREVIEW, plan = wrong))
            assertNull(d.request(Action.FIRE))
        }
        val d = StarfallDraft(view())
        d.toggle(first)
        d.toggle(second)
        d.accept(view(1, notice = Notice.PREVIEW, plan = p))
        assertFalse(d.quoted)
        d.request(Action.PREVIEW)
        d.accept(view(2, notice = Notice.STALE, plan = p))
        assertFalse(d.quoted)
        d.request(Action.PREVIEW)
        d.accept(view(3, notice = Notice.PREVIEW, plan = p))
        assertTrue(d.canFire)
        d.accept(view(3, 11, notice = Notice.PREVIEW, plan = p))
        assertNull(d.request(Action.FIRE))
        d.accept(view(3, 12, sector = 2))
        assertTrue(d.targets.isEmpty())
    }

    @Test fun programSwitchingPrunesUnavailableTargetsAndRestrictsRange() {
        val d = StarfallDraft(view(nodes = listOf(node(0, broken = 1, protected = 2),
            node(1, locked = true), node(2, fate = Fate.PULSAR), node(3, planets = 0),
            node(4, fleet = false), node(5, sealed = true))))
        for (t in listOf(first, Target(0, 1), Target(0, 3), Target(0, -1), second, Target(2, 1),
            Target(3, 0), Target(6, 0), Target(-1, 0))) assertFalse(d.available(t), t.toString())
        d.toggle(Target(0, 2))
        d.changeProgram(Program.SHIELD)
        assertEquals(setOf(Target(0, 2)), d.targets)
        d.changeProgram(Program.STRANGE)
        assertEquals(Program.SHIELD, d.program)
        assertEquals(Tech.SUPERNOVA, d.prerequisite(Program.STRANGE))
        assertEquals(Tech.SHROUD, d.prerequisite(Program.SACRIFICE))
        d.changeProgram(Program.ISOLATE)
        assertTrue(d.targets.isEmpty())
        assertFalse(d.available(Target(5, -1)))
        d.toggle(Target(4, -1))
        assertFalse(d.available(Target(0, -1)))
        d.changeProgram(Program.SHOCK)
        assertTrue(d.targets.isEmpty())
        assertFalse(d.available(Target(4, -1)))
        d.changeRange(1)
        assertEquals(0, d.range)
        d.accept(view(research = allResearch))
        assertNull(d.prerequisite(Program.SACRIFICE))
        d.changeRange(5)
        d.changeRange(6)
        d.changeRange(-1)
        assertEquals(5, d.range)
        d.toggle(Target(0, -1))
        d.changeProgram(Program.STRANGE)
        assertEquals(Program.STRANGE, d.program)
        assertEquals(0, d.range)
        assertEquals(setOf(Target(0, -1)), d.targets)
        d.accept(view(1, 11, nodes = listOf(node(0, locked = true)), research = allResearch))
        assertTrue(d.targets.isEmpty())
    }

    @Test fun pauseResumeAndGateUseTheServerClock() {
        val d = StarfallDraft(view(phase = Phase.CHARGING))
        assertNull(d.request(Action.RESUME))
        assertNotNull(d.request(Action.PAUSE))
        assertFalse(d.canCancel)
        d.accept(view(1, 11, phase = Phase.PAUSED))
        assertTrue(d.canCancel)
        assertNull(d.request(Action.PAUSE))
        assertNotNull(d.request(Action.RESUME))
        d.accept(view(2, 12, phase = Phase.PULSE, pulse = 29))
        assertTrue(d.canCancel)
        assertNull(d.request(Action.PAUSE))
        d.accept(view(2, 12, phase = Phase.PULSE, pulse = 30))
        assertNull(d.request(Action.CANCEL))
        for (phase in listOf(Phase.TRANSIT, Phase.COOLING, Phase.IDLE)) {
            d.accept(view(2, 12, phase = phase))
            assertNull(d.request(Action.CANCEL))
        }
        assertNull(d.request(Action.CLOSE))
    }

    @Test fun reopeningDuringFlightShowsTheActiveTargetsUntilAnActualReceiptArrives() {
        val current = quote(second, first, program = Program.SHIELD)
        val previous = quote(first)
        for ((phase, tick) in listOf(Phase.CHARGING to 0, Phase.PAUSED to 0, Phase.PULSE to 29,
            Phase.TRANSIT to 30, Phase.TRANSIT to 89)) {
            val d = StarfallDraft(view(phase = phase, pulse = tick, plan = current, receipt = previous))
            assertEquals(current, d.activePlan)
            assertEquals(listOf(second, first), d.activePlan!!.targets())
            assertEquals(previous, d.view.receipt())
            assertFalse(d.impacted)
            assertFalse(d.canFire)
            assertTrue(d.accept(view(revision = 11, phase = Phase.TRANSIT, pulse = 90,
                plan = current, receipt = current, notice = Notice.IMPACT)))
            assertTrue(d.impacted)
            assertNull(d.activePlan)
            assertEquals(current, d.view.receipt())
        }
        assertFalse(StarfallDraft(view(phase = Phase.TRANSIT, pulse = 90, plan = current)).impacted)
        assertFalse(StarfallDraft(view(phase = Phase.TRANSIT, pulse = 90, plan = current, receipt = previous)).impacted)
        assertTrue(StarfallDraft(view(phase = Phase.TRANSIT, pulse = 95, plan = current, receipt = current)).impacted)
        assertNull(StarfallDraft(view(phase = Phase.COOLING, pulse = 100, plan = current, receipt = current)).activePlan)
        assertNull(StarfallDraft(view(plan = current, notice = Notice.PREVIEW)).activePlan)
    }

    @Test fun archiveWaitsForOtherSpearsEvenAfterEverySystemWasReleased() {
        val chart = List(9) { node(it) }
        val d = StarfallDraft(view())
        assertFalse(d.chartComplete)
        assertNull(d.request(Action.ARCHIVE))
        d.accept(view(revision = 11, nodes = chart, archiveBlocked = Notice.BUSY))
        assertTrue(d.chartComplete)
        assertFalse(d.reserved)
        assertFalse(d.canArchive)
        assertNull(d.request(Action.ARCHIVE))
        d.accept(view(revision = 12, nodes = chart, archiveBlocked = Notice.NONE))
        assertTrue(d.canArchive)
        assertNotNull(d.request(Action.ARCHIVE))
        assertNull(d.request(Action.ARCHIVE))
        d.accept(view(1, 13, sector = 2, notice = Notice.ARCHIVED))
        assertFalse(d.canArchive)
        assertTrue(d.canSurvey)
    }

    @Test fun crisisOnlyStopsSurveysAtTheFirstSystemAndKeepsClearanceActionsReachable() {
        val d = StarfallDraft(view(nodes = listOf(node(0), node(1, crisis = true))))
        assertTrue(d.canSurvey)
        d.accept(view(revision = 11, nodes = listOf(node(0, crisis = true), node(1, crisis = true))))
        assertEquals(0, d.surveyCrisis!!.id())
        assertNull(d.request(Action.SURVEY))
        d.changeProgram(Program.SHIELD)
        assertTrue(d.available(first))
        d.accept(view(revision = 12, nodes = listOf(node(0, broken = 7, crisis = true), node(1))))
        assertEquals(0, d.surveyCrisis!!.intact())
        assertFalse(d.available(first))
        for (program in listOf(Program.ISOLATE, Program.STORM)) {
            d.changeProgram(program)
            assertTrue(d.available(Target(0, -1)))
        }
        d.accept(view(revision = 13, nodes = listOf(node(0, sealed = true), node(1))))
        assertNull(d.surveyCrisis)
        assertNotNull(d.request(Action.SURVEY))
    }

    @Test fun actionReceiptsStayOnTheirPageWhileTheMapShowsTheJobBlocker() {
        for (action in listOf(Action.CLAIM, Action.RESEARCH)) {
            val claim = action == Action.CLAIM
            val page = if (claim) Page.RESULTS else Page.RESEARCH
            val other = if (claim) Page.RESEARCH else Page.RESULTS
            val blocked = if (claim) Notice.POWER else Notice.DEMO
            val phase = if (claim) Phase.CHARGING else Phase.IDLE
            val plan = if (claim) quote(first) else null
            val responses = if (claim) listOf(Notice.CLAIMED, Notice.INVENTORY, Notice.BUSY)
                else listOf(Notice.LEARNED, Notice.PREDICTION, Notice.POINTS, Notice.BUSY)
            for (notice in responses) {
                val d = StarfallDraft(view(phase = phase, blocked = blocked, plan = plan))
                assertNotNull(d.request(action))
                d.accept(view(phase = phase, notice = notice, blocked = blocked, plan = plan))
                assertNotNull(d.pending)
                assertEquals(blocked, d.priorityNotice(page))
                d.accept(view(1, phase = phase, notice = notice, blocked = blocked, plan = plan))
                assertNull(d.pending)
                assertEquals(notice, d.priorityNotice(page))
                assertEquals(blocked, d.priorityNotice(Page.MAP))
                assertEquals(blocked, d.priorityNotice(other))
                d.accept(view(1, phase = phase, notice = notice, blocked = Notice.COMPUTE, plan = plan))
                assertEquals(notice, d.priorityNotice(page))
                assertEquals(Notice.COMPUTE, d.priorityNotice(Page.MAP))
                d.accept(view(1, 11, phase = phase, notice = Notice.CHANGED, blocked = blocked, plan = plan))
                assertEquals(blocked, d.priorityNotice(page))
            }
        }
    }

    @Test fun anIncompleteOwnedConsoleCanRecallExactlyTheReviewedRemoteGroup() {
        val nodes = List(3) { node(it, locked = true) }
        fun snapshot(serial: Long = 0, notice: Notice = Notice.NONE) =
            view(serial, nodes = nodes, remoteLocks = listOf(5, 2), formed = false, linked = false,
                blocked = Notice.CONSOLE, notice = notice)
        val d = StarfallDraft(snapshot())
        val remote = d.remoteOrder(2)!!
        assertEquals(listOf(0, 2), remote.systems)
        assertEquals(5, remote.mask)
        assertEquals(2, d.remoteOrder(1)!!.mask)
        assertNull(d.request(Action.RECALL, 5))
        assertTrue(d.reviewRecall(remote))
        assertFalse(d.reviewRecall(d.remoteOrder(1)!!))
        assertNull(d.request(Action.RECALL, 4))
        assertNull(d.request(Action.RECALL, 2))
        assertNull(d.request(Action.RECALL, 7))
        assertNull(d.request(Action.CANCEL))
        d.dismissRecall()
        assertNull(d.request(Action.RECALL, 5))
        assertTrue(d.reviewRecall(remote))
        val request = d.request(Action.RECALL, 5)!!
        assertEquals(5, request.value())
        assertEquals(Action.RECALL, request.action())
        assertTrue(request.targets().isEmpty())
        assertNull(d.recall)
        assertNull(d.request(Action.RECALL, 5))
        assertTrue(d.accept(snapshot(notice = Notice.CANCELLED)))
        assertNotNull(d.pending)
        assertEquals(Notice.CONSOLE, d.priorityNotice(Page.MAP))
        assertTrue(d.accept(view(1, 11, nodes = listOf(node(0), node(1, locked = true), node(2)),
            remoteLocks = listOf(2), formed = false, linked = false, blocked = Notice.CONSOLE, notice = Notice.CANCELLED)))
        assertNull(d.pending)
        assertEquals(Notice.CANCELLED, d.priorityNotice(Page.MAP))
        assertEquals(Notice.CONSOLE, d.priorityNotice(Page.RESEARCH))
        assertNull(d.remoteOrder(0))
        assertEquals(2, d.remoteOrder(1)!!.mask)
        assertTrue(d.reviewRecall(d.remoteOrder(1)!!))
        assertNotNull(d.request(Action.RECALL, 2))
        assertTrue(d.accept(view(2, 12, notice = Notice.STALE, formed = false, linked = false,
            blocked = Notice.CONSOLE)))
        assertEquals(Notice.STALE, d.priorityNotice(Page.MAP))
        assertNull(d.pending)
        assertNull(d.recall)
    }

    @Test fun refreshNeverRetargetsAnOpenRecallOrRearmsAStaleConfirmation() {
        val nodes = List(3) { node(it, locked = true) }
        val original = view(nodes = nodes, remoteLocks = listOf(3))
        for (next in listOf(
            view(revision = 11, nodes = nodes, remoteLocks = listOf(3)),
            view(serial = 1, nodes = nodes, remoteLocks = listOf(3)),
            view(nodes = nodes, remoteLocks = listOf(5)),
            view(nodes = nodes, remoteLocks = emptyList()),
            view(nodes = nodes, remoteLocks = listOf(3), editable = false),
            view(nodes = nodes, remoteLocks = listOf(3), phase = Phase.PAUSED),
            view(nodes = nodes, remoteLocks = listOf(3), sector = 2),
            view(nodes = listOf(node(0, locked = true), node(1)), remoteLocks = listOf(3))
        )) {
            val d = StarfallDraft(original)
            val order = d.remoteOrder(0)!!
            assertTrue(d.reviewRecall(order))
            assertTrue(d.accept(view(nodes = nodes, remoteLocks = listOf(3), blocked = Notice.SPEAR)))
            assertEquals(order, d.recall)
            assertTrue(d.accept(next))
            assertNull(d.recall)
            assertFalse(d.reviewRecall(order))
            assertNull(d.request(Action.RECALL, 3))
            assertNull(d.request(Action.RECALL, 5))
        }
        val d = StarfallDraft(original)
        assertTrue(d.reviewRecall(d.remoteOrder(0)!!))
        d.accept(view(nodes = nodes))
        d.accept(original)
        assertNull(d.recall)
        assertNull(d.request(Action.RECALL, 3))
    }

    @Test fun onlyKnownLockedRemoteOrdersAreOfferedAndAnOldSessionCannotConfirm() {
        val nodes = List(9) { node(it, locked = true) }
        val full = StarfallDraft(view(nodes = nodes, remoteLocks = listOf(511)))
        assertEquals((0..8).toList(), full.remoteOrder(8)!!.systems)
        assertNull(full.remoteOrder(-1))
        assertNull(full.remoteOrder(9))
        val fresh = StarfallDraft(view(session = 101, nodes = nodes, remoteLocks = listOf(511)))
        assertFalse(fresh.reviewRecall(full.remoteOrder(8)!!))
        for (masks in listOf(emptyList(), listOf(-1), listOf(0), listOf(513), listOf(1, 1), listOf(3, 6))) {
            val d = StarfallDraft(view(nodes = nodes, remoteLocks = masks))
            assertNull(d.remoteOrder(0))
            assertNull(d.request(Action.RECALL, 1))
        }
        val hidden = listOf(node(0, locked = true), node(1, locked = true, planets = 0))
        assertNull(StarfallDraft(view(nodes = hidden, remoteLocks = listOf(3))).remoteOrder(0))
        for (phase in Phase.values().filterNot { it == Phase.IDLE }) {
            val d = StarfallDraft(view(nodes = nodes, phase = phase, remoteLocks = listOf(1)))
            assertNull(d.remoteOrder(0))
        }
    }
}
