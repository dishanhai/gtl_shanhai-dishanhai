package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftStatusSession.State
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftStatusSession.Time
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Target
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineStateTest
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftObservationTest
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.*
import net.minecraft.SharedConstants
import net.minecraft.network.Connection
import net.minecraft.network.protocol.PacketFlow
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.util.UUID

internal fun Detail.frame(
    id: Long, server: UUID = serverSession(), station: Binding = binding(), observation: Sample = sample(),
    ticket: Receipt? = receipt(), inventory: Map<String, Product> = products()
) = Detail(server, id, sampledAt(), station, enabled(), mode(), export(), refund(), controlReason(), totals(),
    calibration(), jobs(), observation, supply(), inventory, ports(), ticket)

class HelioliftStatusSessionTest {
    companion object {
        @JvmStatic @BeforeAll fun version() = SharedConstants.tryDetectVersion()
    }

    private class Wire : HelioliftStatusSession.Transport {
        val link = Connection(PacketFlow.CLIENTBOUND)
        val data = HelioliftObservationTest.example(Tier.STANDARD, true).detail()!!
        val home = data.binding()
        val site = HelioliftSurvey.Site(home.anchor(), home.center(), HelioliftLayout.of(home.tier()))
        var time = Time(0, 0)
        var valid = true
        var negotiated = true
        var sent = true
        var pending: Query? = null
        val calls = mutableListOf<Query>()
        val canceled = mutableListOf<Query>()
        val updates = mutableListOf<Detail?>()
        lateinit var receive: (Connection, HelioliftStatus) -> Unit

        fun open(target: HelioliftSurvey.Site = site, dim: ResourceLocation = home.dimension()) =
            HelioliftStatusSession(link, target.anchor(), dim, target, { valid }, { updates.add(it) }, this) { time }
        override fun supported(wire: Connection) = negotiated && wire === link
        override fun request(wire: Connection, query: Query, receive: (Connection, HelioliftStatus) -> Unit): Boolean {
            assertSame(link, wire)
            assertNull(pending)
            calls.add(query)
            pending = query
            this.receive = receive
            return sent
        }
        override fun cancel(wire: Connection, query: Query) {
            assertSame(link, wire)
            if (pending != null) assertEquals(pending, query) // The transport may already have released it.
            canceled.add(query)
            pending = null
        }
        fun reply(d: Detail? = data, view: View = View.FRESH) {
            val query = requireNotNull(pending)
            pending = null
            receive(link, HelioliftStatus(query, view, d))
        }
    }

    @Test fun pollingRequiresAnExplicitlySupportedConnectionAndCurrentSite() {
        for (negotiated in listOf(false,true)) with(Wire()) {
            this.negotiated = negotiated
            valid = !negotiated
            val s = open()
            s.check(true)
            assertEquals(if (valid) State.LOCAL_ONLY else State.UNAVAILABLE, s.state)
            valid = true
            this.negotiated = true
            s.check(true)
            assertTrue(calls.isEmpty())
        }
        with(Wire()) {
            sent = false
            val s = open()
            s.check(true)
            assertEquals(State.UNAVAILABLE, s.state)
            assertFalse(s.canQueryMachine)
            assertNull(pending)
            assertEquals(calls, canceled)
        }
    }

    @Test fun requestAndSampleHaveSeparateDeadlines() {
        for (delta in listOf(Time(39,0),Time(40,2000),Time(0,1999),Time(0,2000),Time(0,2001),Time(41,0))) {
            val expired = delta.tick > 40 || delta.millis > 2000
            with(Wire()) {
                val s = open()
                s.check(true)
                time = delta
                reply()
                assertEquals(if (expired) State.STALE else State.FRESH, s.state, delta.toString())
                assertEquals(!expired, s.detail != null)
            }
            with(Wire()) {
                val s = open()
                s.check(true)
                time = Time(25,1300)
                reply()
                time = Time(25+delta.tick,1300+delta.millis)
                s.check()
                assertEquals(if (expired) State.STALE else State.FRESH, s.state)
            }
        }
    }

    @Test fun oneInFlightAndOldWindowCannotReadOrRetractNewWindow() = with(Wire()) {
        time = Time(Int.MAX_VALUE-5, 0)
        val a = open()
        repeat(20) { a.check(true) }
        assertEquals(1, calls.size)
        val old = receive
        a.close()
        assertEquals(calls,canceled)
        val b = open()
        time = Time(Int.MIN_VALUE+3, 300)
        b.check(true)
        assertNull(pending)
        time = Time(Int.MIN_VALUE+6, 600)
        b.check(true)
        assertEquals(2, calls.size)
        val q = calls.last()
        assertNotEquals(calls.first().viewId(), q.viewId())
        assertNotEquals(calls.first().requestId(), q.requestId())
        assertEquals(site.anchor(), q.origin())
        old(link, HelioliftStatus(calls.first(), View.FRESH, data))
        receive(Connection(PacketFlow.CLIENTBOUND), HelioliftStatus(q, View.FRESH, data))
        for (other in listOf(q.copyOrigin(), Query(q.viewId()+10, q.requestId(), q.origin()), calls.first())) {
            receive(link, HelioliftStatus(other, View.RESTRICTED, null))
        }
        assertNull(a.detail)
        assertEquals(State.PENDING, b.state)
        reply()
        old(link, HelioliftStatus(calls.first(), View.RESTRICTED, null))
        assertSame(data, b.detail)
    }

    private fun Query.copyOrigin() = Query(viewId(), requestId(), origin().above())

    @Test fun timeoutCancelsBothOldPayloadAndYoungPendingAndRecoversWithANewNumber() = with(Wire()) {
        val s = open()
        s.check(true)
        reply()
        time = Time(20, 800)
        s.check(true)
        assertSame(data, s.detail)
        val second = calls.last()
        time = Time(40, 2000)
        s.check()
        assertSame(data, s.detail)
        assertEquals(40, s.receivedTicks)
        time = Time(41, 2000)
        s.check(true)
        assertEquals(41, s.receivedTicks)
        assertEquals(listOf(second), canceled)
        assertNull(s.detail)
        assertEquals(State.STALE, s.state)
        assertNotEquals(second.requestId(), pending!!.requestId())
        receive(link, HelioliftStatus(second, View.FRESH, data.frame(10)))
        assertNull(s.detail)
        reply(data.frame(3))
        assertEquals(3L, s.detail!!.frame())
        assertEquals(0, s.receivedTicks)
        s.close()
        assertNull(s.receivedTicks)
    }

    @Test fun aNewFrameAloneDoesNotRestartNarration() = with(Wire()) {
        val s = open()
        s.check(true)
        reply()
        assertTrue(s.statusChanged)
        time = Time(12, 500)
        s.check(true)
        reply(data.frame(3))
        assertFalse(s.statusChanged)
        assertEquals(0, s.receivedTicks)
        time = Time(24, 1000)
        s.check(true)
        reply(null, View.RESTRICTED)
        assertFalse(s.statusChanged)
        assertNull(s.receivedTicks)
    }

    @Test fun duplicateOrOlderFramesDoNotRenewEvenOnReopen() = with(Wire()) {
        val s = open()
        s.check(true)
        reply()
        for (i in 1..3) {
            time = Time(i*12, i*550L)
            s.check(true)
            reply(data.frame(if (i == 2) 1 else 2))
            assertSame(data, s.detail)
        }
        time = Time(41, 1900)
        s.check()
        assertEquals(State.STALE, s.state)
        s.close()
        val b = open()
        time = Time(51, 2100)
        b.check(true)
        reply()
        assertNull(b.detail)
        time = Time(64, 2600)
        b.check(true)
        reply(data.frame(3))
        assertEquals(3L, b.detail!!.frame())
    }

    @ParameterizedTest @EnumSource(View::class, names = ["FRESH"], mode = EnumSource.Mode.EXCLUDE)
    fun matchedMinimalRefusalRetractsWithoutFrameAndStopsFurtherPolling(view: View) = with(Wire()) {
        val s = open()
        s.check(true)
        reply()
        time = Time(15, 800)
        s.check(true)
        reply(null, view)
        assertNull(s.detail)
        assertNull(updates.last())
        assertEquals(view.name, s.state.name)
        assertEquals(view == View.UNAVAILABLE, s.canQueryMachine)
        time = Time(100, 5500)
        s.check(true)
        assertEquals(2, calls.size)
    }

    @Test fun fallbackCannotChangeSiteRenewAFrameOrOutliveTheWindow() = with(Wire()) {
        val s = open()
        fun frame(number: Long, server: UUID = data.serverSession(), project: UUID = home.project(),
                  connection: Long = home.connection()) = HelioliftMachineStateTest.classic(
            Target(server, project, home.generation(), home.dimension(), home.anchor()), connection,
            number, 30, home.revision() + 20
        )
        s.check(true)
        reply()
        assertFalse(s.canQueryMachine)
        assertFalse(s.acceptMachine(frame(6)))
        time = Time(14, 700)
        s.check(true)
        reply(null, View.UNAVAILABLE)
        assertTrue(s.canQueryMachine)
        assertFalse(s.acceptMachine(frame(7, server = UUID.randomUUID())))
        assertFalse(s.acceptMachine(frame(7, project = UUID.randomUUID())))
        assertFalse(s.acceptMachine(frame(7, connection = home.connection() + 1)))
        assertTrue(s.acceptMachine(frame(7)))
        assertFalse(s.acceptMachine(frame(7)))
        assertFalse(s.acceptMachine(frame(6)))
        valid = false
        assertFalse(s.acceptMachine(frame(8)))
        valid = true
        s.close()
        assertFalse(s.canQueryMachine)
        assertFalse(s.acceptMachine(frame(8)))
        val reopened = open()
        time = Time(29, 1450)
        reopened.check(true)
        reply(data.frame(7))
        assertNull(reopened.detail)
    }

    @Test fun expiryDoesNotAllowRebindingOnTheNextClassicRead() = with(Wire()) {
        val s = open()
        s.check(true)
        reply()
        time = Time(41, 2001)
        s.check(true)
        assertEquals(State.STALE, s.state)
        val next = with(home) {
            Binding(dimension(), tier(), center(), anchor(), system(), star(), spectrum(),
                UUID.randomUUID(), generation(), connection(), revision() + 1)
        }
        reply(data.frame(4, station = next))
        assertNull(s.detail)
        assertEquals(State.UNAVAILABLE, s.state)
        assertFalse(s.canQueryMachine)
    }

    @Test fun revokeOnLocalLossBeforeDeliveryOrRender() {
        for (onReceive in listOf(false,true)) for (local in listOf(false,true)) with(Wire()) {
            val s = open()
            s.check(true)
            reply()
            time = Time(13, 700)
            s.check(true)
            valid = !local
            negotiated = local
            if (onReceive) reply(data.frame(3)) else s.check()
            assertNull(s.detail)
            assertNull(updates.last())
            assertNull(pending)
            assertEquals(if (local) State.UNAVAILABLE else State.LOCAL_ONLY, s.state)
            assertFalse(s.canQueryMachine)
        }
    }

    @Test fun identityMustMatchStationAndSessionButOrdinaryRevisionChangesAreValid() {
        for (change in 0..6) with(Wire()) {
            val s = open()
            s.check(true)
            reply()
            time = Time(15, 700)
            s.check(true)
            val b = with(home) {
                Binding(dimension(),tier(),center(),anchor(),if (change == 0) "other" else system(),
                    if (change == 1) "remote" else star(),if (change == 2) (if (spectrum() == "F") "G" else "F") else spectrum(),
                    if (change == 3) UUID.randomUUID() else project(), generation(),
                    connection() + if (change == 4) 1 else 0, revision()+1)
            }
            val frame = if (change == 4) data.frame() else 3L
            reply(data.frame(frame, if (change == 5) UUID.randomUUID() else data.serverSession(), b))
            assertEquals(change == 6, s.detail != null, "identity " + change)
            assertEquals(if (change == 6) State.FRESH else State.UNAVAILABLE, s.state)
            assertFalse(s.canQueryMachine)
        }
        with(Wire()) {
            val s = open(dim = ResourceLocation.fromNamespaceAndPath("example", "elsewhere"))
            s.check(true)
            reply()
            assertEquals(State.UNAVAILABLE, s.state)
        }
    }
}
