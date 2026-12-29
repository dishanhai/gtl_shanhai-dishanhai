package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlanSession.State
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Target
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineStateTest.classic
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Offer
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Reply
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.View
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanServiceTest.initial
import com.dishanhai.gt_shanhai.network.HelioliftPlanNetwork.Request
import net.minecraft.SharedConstants
import net.minecraft.core.BlockPos
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.lwjgl.glfw.GLFW.*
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

    private class MachineWire(tier: Tier = Tier.STANDARD) : TestWire(tier) {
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

        fun invitation(target: Target = home) = Reply(false, null, false, Offer(target, 691200))

        fun invite(): Offer {
            session.check(true)
            val reply = invitation()
            answer(reply)
            assertSame(reply.offer(), session.offer)
            return requireNotNull(session.offer)
        }

        fun station() = Target(home.serverSession(), UUID.randomUUID(), home.generation(), home.dimension(), home.anchor())

        fun bind() {
            session.check(true)
            assertEquals(Action.VIEW, sent.single().action())
            assertNull(sent.single().target())
            answer(Reply(true, frame(1)))
            assertEquals(State.READY, session.state)
            assertTrue(session.ready)
        }
    }

    /** Use real keyboard, pointer and poll paths without creating a Minecraft window. */
    private class Input(private val session: HelioliftPlanSession) : HelioliftPlanPanel({}, { true }) {
        override fun back() = Unit
        override fun content(canvas: HelioliftCanvas) = Unit
        override fun beforeInput() = session.check()
        override fun header() = emptyList<Cell>()
        override fun status() = plain("")

        fun tick(active: Boolean = true) = session.check(poll = tickInput(active))
        fun press(key: Int) = keyDown(key, 0, 0)
        fun tap(key: Int) { press(key); keyUp(key) }

        fun recipe(index: Int, action: () -> Unit): Boolean {
            resetInput(keepFocus = true)
            val name = plain("分选")
            val cell = Cell(name, ordinal = plain(channelId(index)), action = action)
            assertEquals("${channelId(index)}   分选", cell.label.string)
            assertEquals("分选", cell.title.string)
            return register(HelioliftPlanGrid.Area(0, 0, 120, 18), cell)
        }

        fun controls(confirm: Boolean = true, action: () -> Unit): Boolean {
            resetInput(keepFocus = true)
            register(HelioliftPlanGrid.Area(0, 0, 10, 10), Cell(plain("back")) {})
            return register(HelioliftPlanGrid.Area(10, 0, 10, 10),
                Cell(plain(if (confirm) "confirm" else "branch"), enabled = !confirm || session.ready,
                    confirmation = confirm, action = action))
        }
    }

    @Test fun catalogueGutterAndTitleShareOneTargetButKeepNumberedFocus() {
        with(MachineWire()) {
            bind()
            val panel = Input(session)
            var visits = 0
            assertFalse(panel.recipe(0) { visits++ })
            panel.click(4.0, 9.0, GLFW_MOUSE_BUTTON_LEFT)
            panel.release(70.0, 9.0, GLFW_MOUSE_BUTTON_LEFT)
            assertEquals(1, visits)
            assertTrue(panel.recipe(0) { visits++ })
            assertFalse(panel.recipe(12) { visits++ })
            panel.tap(GLFW_KEY_ENTER)
            assertEquals(1, visits)
        }
    }

    @Test fun pressingAcrossAPollBoundaryCommitsOnlyOnTheMatchingRelease() {
        for (pointer in listOf(true, false)) with(MachineWire()) {
            bind()
            val panel = Input(session)
            panel.controls { assertTrue(session.submit(7, Action.EXPORT_ON)) }
            if (pointer) panel.click(15.0, 5.0, GLFW_MOUSE_BUTTON_LEFT) else {
                repeat(2) { panel.tap(GLFW_KEY_TAB) }
                panel.press(GLFW_KEY_ENTER)
            }
            now = 1001
            repeat(3) { panel.tick() }
            assertEquals(1, sent.size)
            repeat(2) {
                if (pointer) panel.release(15.0, 5.0, GLFW_MOUSE_BUTTON_LEFT) else panel.keyUp(GLFW_KEY_ENTER)
            }
            assertEquals(listOf(Action.VIEW, Action.EXPORT_ON), sent.map { it.action() })
            assertEquals(State.WAITING, session.state)
        }
    }

    @Test fun focusSurvivesTreeSelectionAndAPendingReadCannotArmOrReplayConfirmation() {
        with(MachineWire()) {
            bind()
            val panel = Input(session)
            var selected = false
            panel.controls(false) { selected = true }
            repeat(2) { panel.tap(GLFW_KEY_TAB) }
            panel.tap(GLFW_KEY_ENTER)
            assertTrue(selected)
            assertTrue(panel.controls(false) {})
            assertFalse(panel.controls { fail<Unit>() })
            repeat(2) { panel.tap(GLFW_KEY_TAB) }
            now = 1001
            panel.tick()
            assertFalse(session.ready)
            assertTrue(panel.controls { fail<Unit>() })
            panel.press(GLFW_KEY_ENTER)
            answer(Reply(true, frame(2)))
            panel.keyUp(GLFW_KEY_ENTER)
            assertEquals(listOf(Action.VIEW, Action.VIEW), sent.map { it.action() })
            assertTrue(panel.controls { assertTrue(session.submit(7, Action.EXPORT_ON)) })
            panel.tap(GLFW_KEY_ENTER)
            assertEquals(listOf(Action.VIEW, Action.VIEW, Action.EXPORT_ON), sent.map { it.action() })
        }
    }

    @Test fun holdingDoesNotExtendFreshnessOrSurviveLossOfFocus() {
        for (expired in listOf(true, false)) with(MachineWire()) {
            bind()
            val panel = Input(session)
            panel.controls { session.submit(7, Action.EXPORT_ON) }
            panel.click(15.0, 5.0, GLFW_MOUSE_BUTTON_LEFT)
            if (expired) ticks = 41
            panel.tick(active = expired)
            panel.release(15.0, 5.0, GLFW_MOUSE_BUTTON_LEFT)
            assertEquals(if (expired) State.TIMEOUT else State.READY, session.state)
            assertEquals(1, sent.size)
        }
    }

    @Test fun onlyTheDisplayedInvitationMayBeConfirmedOnceAndSuccessRequiresTheBoundStation() {
        with(MachineWire(Tier.O)) {
            val offer = invite()
            assertEquals(State.READY, session.state)
            assertFalse(session.ready)
            assertNull(session.view)
            assertFalse(session.submit(0, Action.COMMISSION))
            assertFalse(session.commission(Offer(home, offer.quota())))
            ticks = 600
            now = 30_000
            repeat(4) { session.check(true) }
            assertEquals(Action.VIEW, sent.single().action())
            assertTrue(session.commission(offer))
            assertNull(session.offer)
            assertEquals(State.WAITING, session.state)
            assertFalse(session.commission(offer))
            assertFalse(session.retry())
            assertTrue(received.isEmpty())
            val write = sent.last()
            assertEquals(Request(write.id(), BlockPos.ZERO, 0, Action.COMMISSION, -1, null, home), write)
            val key = station()
            answer(Reply(true, initial(key, 1, true)))
            assertEquals(listOf(Action.COMMISSION), received)
            assertEquals(State.ACCEPTED, session.state)
            assertTrue(session.ready)
            assertEquals(key, session.view!!.machine()!!.target())
            assertFalse(session.commission(offer))
            assertTrue(session.submit(7, Action.CAP, 3))
            assertEquals(key, sent.last().target())
        }
    }

    @Test fun initialReadRequiresTheCurrentWindowCorrectTierChannelAnchorDimensionAndServer() {
        for (change in 0..6) with(MachineWire(if (change == 0) Tier.STANDARD else Tier.O)) {
            if (change == 1) machine = false
            session.check(true)
            val old = answer
            val key = Target(home.serverSession(), home.project(), home.generation(),
                if (change == 2) ResourceLocation.fromNamespaceAndPath("minecraft", "the_end") else home.dimension(),
                if (change == 3) home.anchor().above() else home.anchor())
            if (change == 4) open().check(true)
            if (change == 5) session.close()
            if (change == 6) ticks = 41
            old(invitation(key))
            assertNull(session.offer, "change $change")
            assertTrue(received.isEmpty())
            assertFalse(session.commission(Offer(key, 1)))
        }
        with(MachineWire(Tier.O)) {
            val offer = invite()
            val second = open()
            second.check(true)
            assertFalse(session.commission(offer))
            val other = Target(UUID.randomUUID(), home.project(), home.generation(), home.dimension(), home.anchor())
            answer(invitation(other))
            assertNull(second.offer)
        }
        with(MachineWire(Tier.O)) {
            session.check(true)
            answer(Reply(true, initial(station(), 1, true)))
            assertTrue(session.retry())
            answer(invitation())
            assertNull(session.offer)
            assertNull(session.view)
            assertTrue(session.retry())
            answer(invitation())
            assertNull(session.offer)
        }
    }

    @Test fun automaticRetryOfTheInitialReadAcceptsOnlyTheNewInvitation() {
        for ((tick, ms) in listOf(41L to 1L, 0L to 2001L)) with(MachineWire(Tier.O)) {
            session.check(true)
            val late = answer
            ticks = tick
            now = ms
            session.check(true)
            assertEquals(listOf(Action.VIEW, Action.VIEW), sent.map { it.action() })
            assertEquals(listOf(sent.first().id()), canceled)
            late(invitation())
            assertNull(session.offer)
            val fresh = invitation(station())
            answer(fresh)
            assertSame(fresh.offer(), session.offer)
            assertEquals(State.READY, session.state)
            assertTrue(session.commission(fresh.offer()!!))
            assertEquals(fresh.offer()!!.target(), sent.last().target())
        }
    }

    @Test fun invitationExpiresOnEitherClockOrDetachmentAndRetryCancelsTheOriginalDialog() {
        for (change in 0..8) with(MachineWire(Tier.O)) {
            val offer = invite()
            var withdrawn = 0
            session.withdrawn = { withdrawn++ }
            when (change) {
                0 -> ticks = 601
                1 -> now = 30_001
                2 -> ticks = -1
                3 -> now = -1
                4 -> attached = false
                5 -> connected = false
                6 -> machine = false
                7 -> dimension = ResourceLocation.fromNamespaceAndPath("minecraft", "the_end")
                8 -> session.close()
            }
            assertFalse(session.commission(offer), "change $change")
            assertNull(session.offer)
            repeat(3) { session.check(true) }
            assertEquals(1, withdrawn)
            assertEquals(Action.VIEW, sent.single().action())
            if (change < 4) assertEquals(State.TIMEOUT, session.state)
        }
        with(MachineWire(Tier.O)) {
            val first = invite()
            val late = answer
            assertTrue(session.retry())
            late(invitation())
            assertNull(session.offer)
            val next = invitation(station())
            answer(next)
            assertFalse(session.commission(first))
            assertTrue(session.commission(next.offer()!!))
        }
    }

    @Test fun aCommissionReceiptCannotReplaceTheChallengeWithAnotherServerOrGenerationOrALegacyStation() {
        for (change in 0..5) with(MachineWire(Tier.O)) {
            assertTrue(session.commission(invite()))
            val key = Target(
                if (change == 0) UUID.randomUUID() else home.serverSession(),
                if (change == 1) home.project() else UUID.randomUUID(),
                if (change == 2) home.generation() + 1 else home.generation(),
                if (change == 3) ResourceLocation.fromNamespaceAndPath("minecraft", "the_end") else home.dimension(),
                if (change == 4) home.anchor().above() else home.anchor())
            answer(Reply(true, initial(key, 1, change != 5)))
            assertNull(session.view)
            assertNull(session.offer)
            assertEquals(State.UNCERTAIN, session.state)
            assertTrue(received.isEmpty())
        }
    }

    @Test fun refusalOrLostReceiptNeverResubmitsTheCommissionAndRecoveryOnlyReadsTheSameGeneration() {
        with(MachineWire(Tier.O)) {
            val offer = invite()
            assertTrue(session.commission(offer))
            answer(Reply(false, null))
            assertEquals(State.REJECTED, session.state)
            assertFalse(session.commission(offer))
            now = 3000
            session.check(true)
            assertEquals(2, sent.size)
            assertTrue(received.isEmpty())
        }
        for (timeout in listOf(true, false)) with(MachineWire(Tier.O)) {
            val offer = invite()
            assertTrue(session.commission(offer))
            val late = answer
            if (timeout) ticks = 41 else answer(Reply(false, null, true))
            now = 1000
            repeat(3) { session.check(true) }
            assertFalse(session.commission(offer))
            assertEquals(State.UNCERTAIN, session.state)
            late(Reply(true, initial(station(), 1, true)))
            assertNull(session.view)
            answer(Reply(true, initial(home, 2, true)))
            assertTrue(received.isEmpty())
            assertNull(session.view)
            assertFalse(session.awaitingReply)
            assertTrue(session.retry())
            assertTrue(session.awaitingReply)
            assertFalse(session.retry())
            val key = station()
            answer(Reply(true, initial(key, 3, true)))
            assertFalse(session.awaitingReply)
            assertEquals(listOf(Action.VIEW, Action.COMMISSION, Action.VIEW, Action.VIEW), sent.map { it.action() })
            assertEquals(listOf(Action.VIEW), received)
            assertEquals(key, session.view!!.machine()!!.target())
            assertEquals(State.UNCERTAIN, session.state)
        }
    }

    @Test fun requestNeedsCurrentRevisionAndAnExplicitReceipt() {
        with(MachineWire()) {
            bind()
            assertFalse(session.submit(6, Action.RUN))
            assertFalse(session.submit(7, Action.VIEW))
            assertTrue(session.submit(7, Action.RUN))
            assertEquals(State.WAITING, session.state)
            assertFalse(session.submit(7, Action.RUN))
            assertEquals(listOf(Action.VIEW), received)
            answer(Reply(false, frame(2, 8)))
            assertEquals(State.REJECTED, session.state)
            assertEquals(listOf(Action.VIEW), received)
            assertFalse(session.submit(7, Action.RUN))
            assertTrue(session.submit(8, Action.RUN))
            answer(Reply(true, frame(3, 9)))
            assertEquals(State.ACCEPTED, session.state)
            assertEquals(listOf(Action.VIEW, Action.RUN), received)
        }
    }

    @Test fun timedOutWriteIsNeverReplayedAndLateReceiptCannotReplaceTheRead() {
        with(MachineWire()) {
            bind()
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
            answer(Reply(true, frame(2, 8)))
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
        with(MachineWire()) {
            bind()
            assertTrue(session.submit(7, Action.RUN))
            answer(Reply(true, frame(2)))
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
            assertFalse(session.submit(7, Action.RUN))
            assertFalse(session.submit(7, Action.COMMISSION))
            assertEquals(Action.VIEW, sent.single().action())
        }
        with(MachineWire()) {
            bind()
            assertFalse(session.submit(7, Action.CAP, 97))
            assertFalse(session.submit(7, Action.UPGRADE, 0))
            assertFalse(session.submit(7, Action.RELINK, 0))
            assertFalse(session.submit(7, Action.COMMISSION))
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
