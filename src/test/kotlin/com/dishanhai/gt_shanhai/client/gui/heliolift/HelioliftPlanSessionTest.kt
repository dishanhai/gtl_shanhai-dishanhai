package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlanSession.State
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Target
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineStateTest.classic
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Reply
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.View
import com.dishanhai.gt_shanhai.network.HelioliftPlanNetwork.Request
import net.minecraft.SharedConstants
import net.minecraft.core.BlockPos
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.util.UUID

class HelioliftPlanSessionTest {
    companion object {
        @JvmStatic @BeforeAll fun version() = SharedConstants.tryDetectVersion()
    }

    private open class TestWire(private val tier: Tier = Tier.O) : HelioliftPlanSession.Transport {
        var connected = true
        var attached = true
        var now = 0L
        val sent = mutableListOf<Request>()
        val received = mutableListOf<Action>()
        val canceled = mutableListOf<Long>()
        lateinit var answer: (Reply) -> Unit
        val session = open()
        fun open() = HelioliftPlanSession(BlockPos.ZERO, tier, { attached }, this, { now }) { query, _ ->
            received.add(query.action())
        }

        override fun supported() = connected
        override fun send(request: Request, receive: (Reply) -> Unit): Boolean {
            sent.add(request)
            answer = receive
            return true
        }
        override fun cancel(id: Long) { canceled.add(id) }

        fun reply(revision: Long, accepted: Boolean = true, tier: Tier = this.tier) {
            answer(Reply(accepted, View("sol", revision, tier, 6, 6, 10, false, "PAUSED", -1, emptyMap(),
                emptyList(), emptyList(), emptyList(), "", 0L)))
        }

        fun ready() {
            session.check(true)
            reply(7)
            assertEquals(State.READY, session.state)
            assertTrue(session.ready)
        }
    }

    private class MachineWire : TestWire(Tier.STANDARD) {
        val home = Target(UUID.randomUUID(), UUID.randomUUID(), 1,
            ResourceLocation.fromNamespaceAndPath("minecraft", "overworld"), BlockPos.ZERO)
        var dimension: ResourceLocation? = home.dimension()
        var machine = true
        var ticks = 0L
        override fun dimension() = dimension
        override fun extended() = machine
        override fun tick() = ticks

        fun frame(id: Long, revision: Long = 7, connection: Long = 3, sampled: Long = 30, target: Target = home) =
            classic(target, connection, id, sampled, revision)

        fun bind() {
            session.check(true)
            assertEquals(Action.VIEW, sent.single().action())
            assertNull(sent.single().target())
            answer(Reply(true, frame(1)))
            assertEquals(State.READY, session.state)
            assertTrue(session.ready)
        }
    }

    @Test fun requestNeedsCurrentRevisionAndAnExplicitReceipt() {
        with(TestWire()) {
            ready()
            assertFalse(session.submit(6, Action.RUN))
            assertFalse(session.submit(7, Action.VIEW))
            assertTrue(session.submit(7, Action.RUN))
            assertEquals(State.WAITING, session.state)
            assertFalse(session.submit(7, Action.RUN))
            assertEquals(listOf(Action.VIEW), received)
            reply(8, accepted = false)
            assertEquals(State.REJECTED, session.state)
            assertEquals(listOf(Action.VIEW), received)
            assertFalse(session.submit(7, Action.RUN))
            assertTrue(session.submit(8, Action.RUN))
            reply(9)
            assertEquals(State.ACCEPTED, session.state)
            assertEquals(listOf(Action.VIEW, Action.RUN), received)
        }
    }

    @Test fun timedOutWriteIsNeverReplayedAndLateReceiptCannotReplaceTheRead() {
        with(TestWire()) {
            ready()
            assertTrue(session.submit(7, Action.EXPORT_ON))
            val late = answer
            val id = sent.last().id()
            now = 5001
            repeat(10) { session.check(true) }
            assertEquals(listOf(id), canceled)
            assertEquals(listOf(Action.VIEW, Action.EXPORT_ON, Action.VIEW), sent.map { it.action() })
            assertEquals(State.UNCERTAIN, session.state)
            assertNull(session.view)
            late(Reply(false, null))
            reply(8)
            assertEquals(8L, session.view!!.revision())
            assertEquals(State.UNCERTAIN, session.state)
            assertEquals(listOf(Action.VIEW, Action.VIEW), received)
        }
    }

    @Test fun oldSessionWrongTierAndStaleResponsesCannotAuthorizeNewChanges() {
        with(TestWire()) {
            session.check(true)
            session.close()
            reply(7)
            assertNull(session.view)
            assertTrue(received.isEmpty())
        }
        with(TestWire()) {
            session.check(true)
            reply(7, tier = Tier.AB)
            assertNull(session.view)
            assertFalse(session.submit(7, Action.RUN))
        }
        with(TestWire()) {
            ready()
            assertTrue(session.submit(7, Action.RUN))
            reply(7)
            assertEquals(State.UNCERTAIN, session.state)
            assertNull(session.view)
        }
        with(TestWire()) {
            ready()
            now = 1001
            session.check(true)
            reply(6)
            assertNull(session.view)
            assertFalse(session.submit(6, Action.RUN))
        }
    }

    @Test fun lossOfSitePermissionOrNegotiationWithdrawsTheView() {
        with(TestWire()) {
            connected = false
            session.check(true)
            assertTrue(sent.isEmpty())
            assertEquals(State.UNSUPPORTED, session.state)
            connected = true
            ready()
            attached = false
            assertFalse(session.submit(7, Action.SELECT, 2))
            assertNull(session.view)
        }
        with(TestWire()) {
            ready()
            now = 1000
            session.check(true)
            answer(Reply(false, null))
            assertNull(session.view)
            assertEquals(State.UNAVAILABLE, session.state)
        }
    }

    @Test fun onlyNegotiatedClientsCanSendExtendedActionsAndAllTheirWritesAreBound() {
        val actions = mapOf(Action.CAP to 0, Action.UPGRADE to 6, Action.REFUND_ON to -1,
            Action.REFUND_OFF to -1, Action.RELINK to -1)
        with(TestWire()) {
            ready()
            for ((action, slot) in actions) assertFalse(session.submit(7, action, slot))
            assertEquals(1, sent.size)
            assertTrue(session.submit(7, Action.RUN))
            assertNull(sent.last().target())
        }
        with(MachineWire()) {
            bind()
            assertFalse(session.submit(7, Action.CAP, 97))
            assertFalse(session.submit(7, Action.UPGRADE, 0))
            assertFalse(session.submit(7, Action.RELINK, 0))
            assertEquals(1, sent.size)
        }
        for ((action, slot) in actions + (Action.RUN to -1)) with(MachineWire()) {
            bind()
            assertTrue(session.submit(7, action, slot))
            assertEquals(home, sent.last().target())
            assertEquals(slot, sent.last().slot())
            assertFalse(session.retry())
            assertFalse(session.submit(7, action, slot))
            answer(Reply(true, frame(2, 8, connection = if (action == Action.RELINK) 8 else 3)))
            assertEquals(State.ACCEPTED, session.state)
            assertEquals(listOf(Action.VIEW, action), received)
        }
    }

    @Test fun aNegotiatedSessionNeverFallsBackToLegacyWritesOrAcceptsTheWrongChannel() {
        with(MachineWire()) {
            bind()
            machine = false
            assertFalse(session.submit(7, Action.RUN))
            assertFalse(session.retry())
            assertNull(session.view)
            assertEquals(1, sent.size)
        }
        with(MachineWire()) {
            session.check(true)
            reply(7)
            assertNull(session.view)
            assertFalse(session.submit(7, Action.CAP, 1))
        }
        with(MachineWire()) {
            machine = false
            session.check(true)
            answer(Reply(true, frame(1)))
            assertNull(session.view)
        }
        with(MachineWire()) {
            dimension = null
            session.check(true)
            assertTrue(sent.isEmpty())
        }
    }

    @Test fun identityAndRevisionStayPinnedEvenAfterWithdrawalAndManualRetry() {
        for (change in 0..7) with(MachineWire()) {
            bind()
            assertTrue(session.retry())
            answer(Reply(false, null))
            assertEquals(State.UNAVAILABLE, session.state)
            assertNull(session.ageTicks)
            repeat(8) {
                now += 1000
                session.check(true)
            }
            assertEquals(2, sent.size)
            assertTrue(session.retry())
            assertEquals(Action.VIEW, sent.last().action())
            val other = Target(
                if (change == 0) UUID.randomUUID() else home.serverSession(),
                if (change == 1) UUID.randomUUID() else home.project(),
                if (change == 2) 2 else home.generation(),
                if (change == 3) ResourceLocation.fromNamespaceAndPath("minecraft", "the_end") else home.dimension(),
                if (change == 4) home.anchor().above() else home.anchor()
            )
            answer(Reply(true, frame(2, if (change == 5) 6 else 7, if (change == 6) 2 else 3,
                if (change == 7) 29 else 30, other)))
            assertNull(session.view, "identity/order change $change")
            assertFalse(session.submit(7, Action.RELINK))
            assertEquals(listOf(Action.VIEW), received)
            assertTrue(session.retry())
            answer(Reply(true, frame(3)))
            assertEquals(State.READY, session.state)
        }
    }

    @Test fun localWithdrawalClearsCachesBeforeRetryAndIgnoresTheLateCallback() {
        with(MachineWire()) {
            var withdrawals = 0
            session.withdrawn = {
                assertNull(session.view)
                assertNull(session.ageTicks)
                assertFalse(session.ready)
                withdrawals++
            }
            bind()
            assertTrue(session.retry())
            val late = answer
            val id = sent.last().id()
            attached = false
            repeat(3) { session.check(true) }
            assertEquals(listOf(id), canceled)
            assertEquals(1, withdrawals)
            assertFalse(session.retry())
            attached = true
            now = 3000
            session.check(true)
            assertEquals(2, sent.size)
            assertTrue(session.retry())
            late(Reply(true, frame(4)))
            assertNull(session.view)
            answer(Reply(true, frame(2)))
            assertTrue(session.ready)
            session.close()
            session.close()
            assertEquals(2, withdrawals)
            assertFalse(session.retry())
        }
        with(MachineWire()) {
            session.check(true)
            val id = sent.single().id()
            dimension = ResourceLocation.fromNamespaceAndPath("minecraft", "the_nether")
            answer(Reply(true, frame(1)))
            assertNull(session.view)
            assertEquals(listOf(id), canceled)
            assertFalse(session.retry())
        }
    }

    @Test fun requestAndFreshViewUseTheSameDualClockBoundaryAsD1() {
        for ((tick, ms) in listOf(40L to 2000L, 0L to 2001L, 41L to 1L, -1L to 1L, 1L to -1L)) {
            val valid = tick in 0L..40L && ms in 0L..2000L
            with(MachineWire()) {
                session.check(true)
                ticks = tick
                now = ms
                answer(Reply(true, frame(1)))
                assertEquals(valid, session.ready)
                assertEquals(if (valid) 0 else null, session.ageTicks)
            }
            with(MachineWire()) {
                bind()
                ticks = tick
                now = ms
                session.check()
                assertEquals(valid, session.ready)
                assertEquals(if (valid) tick.toInt() else null, session.ageTicks)
                assertEquals(valid, session.submit(7, Action.RELINK))
            }
        }
        with(MachineWire()) {
            ticks = Int.MAX_VALUE.toLong() - 4
            bind()
            ticks = Int.MIN_VALUE.toLong() + 3
            session.check()
            assertEquals(8, session.ageTicks)
        }
    }

    @Test fun aReplayCannotExtendFreshnessOrReappearAfterMovingBetweenReadingsAndControls() {
        with(MachineWire()) {
            bind()
            ticks = 20
            now = 1000
            session.check(true)
            answer(Reply(true, frame(1, 8)))
            assertEquals(20, session.ageTicks)
            assertEquals(7L, session.view!!.revision())
            ticks = 41
            now = 2000
            session.check(true)
            assertNull(session.view)
            answer(Reply(true, frame(2, 8)))
            assertEquals(8L, session.view!!.revision())
            session.close()
            val second = open()
            second.check(true)
            answer(Reply(true, frame(2, 8)))
            assertFalse(second.ready)
            assertNull(second.view)
            assertTrue(second.retry())
            answer(Reply(true, frame(3, 8)))
            assertTrue(second.ready)
        }
    }

    @Test fun lateOrLostWritesNeverRefreshTheViewAndOnlyTriggerReads() {
        with(MachineWire()) {
            bind()
            ticks = 39
            now = 1900
            assertTrue(session.submit(7, Action.CAP, 3))
            val late = answer
            val sentId = sent.last().id()
            ticks = 41
            session.check(true)
            assertEquals(State.UNCERTAIN, session.state)
            assertEquals(listOf(sentId), canceled)
            assertNull(session.view)
            late(Reply(true, frame(2, 8)))
            assertNull(session.view)
            answer(Reply(true, frame(3, 8)))
            assertEquals(State.UNCERTAIN, session.state)
            assertEquals(listOf(Action.VIEW, Action.CAP, Action.VIEW), sent.map { it.action() })
            assertEquals(listOf(Action.VIEW, Action.VIEW), received)
        }
        for (kind in 0..2) with(MachineWire()) {
            bind()
            assertTrue(session.submit(7, Action.UPGRADE, 6))
            answer(when (kind) {
                0 -> Reply(false, null, true)
                1 -> Reply(true, frame(1, 8))
                else -> Reply(true, frame(2, 7))
            })
            assertEquals(State.UNCERTAIN, session.state)
            assertNull(session.view)
            now = 1000
            repeat(5) { session.check(true) }
            assertEquals(listOf(Action.VIEW, Action.UPGRADE, Action.VIEW), sent.map { it.action() })
            assertEquals(listOf(Action.VIEW), received)
        }
    }

    @Test fun relinkMayAdvanceTheConnectionButAnOldConnectionCannotRestoreAuthority() {
        with(MachineWire()) {
            bind()
            assertTrue(session.submit(7, Action.RELINK))
            answer(Reply(true, frame(2, 8, connection = 8)))
            assertTrue(session.retry())
            answer(Reply(true, frame(3, 9, connection = 7)))
            assertNull(session.view)
            assertFalse(session.submit(9, Action.REFUND_ON))
        }
        with(MachineWire()) {
            bind()
            assertTrue(session.submit(7, Action.RELINK))
            answer(Reply(false, null))
            assertEquals(State.REJECTED, session.state)
            assertNull(session.view)
            now = 3000
            session.check(true)
            assertEquals(2, sent.size)
            assertEquals(listOf(Action.VIEW), received)
        }
    }

    @Test fun anAcknowledgementForAnotherProjectCannotCompleteAPendingWrite() {
        with(MachineWire()) {
            bind()
            assertTrue(session.submit(7, Action.REFUND_ON))
            val wrong = Target(home.serverSession(), UUID.randomUUID(), home.generation(), home.dimension(), home.anchor())
            answer(Reply(true, frame(2, 8, target = wrong)))
            assertEquals(State.UNCERTAIN, session.state)
            assertNull(session.view)
            assertEquals(listOf(Action.VIEW), received)
            assertFalse(session.submit(8, Action.RUN))
            assertTrue(session.retry())
            answer(Reply(true, frame(3, 8)))
            assertEquals(State.UNCERTAIN, session.state)
            assertEquals(home, session.view!!.machine()!!.target())
            assertEquals(listOf(Action.VIEW, Action.REFUND_ON, Action.VIEW), sent.map { it.action() })
        }
    }
}
