package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.View as MachineView
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Binding
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Detail
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Query
import com.dishanhai.gt_shanhai.network.HelioliftStatusNetwork
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import net.minecraft.network.Connection
import net.minecraft.resources.ResourceLocation
import java.util.UUID
import java.util.WeakHashMap

/** Client thread only. One instance per visible inspection, never a subscription to a station. */
internal class HelioliftStatusSession(
    private val wire: Connection?,
    private val origin: BlockPos,
    private val dimension: ResourceLocation,
    private val site: HelioliftSurvey.Site,
    private val valid: () -> Boolean,
    private val changed: (Detail?) -> Unit,
    private val transport: Transport = Network,
    private val clock: () -> Time = { Time(Minecraft.getInstance().gui.guiTicks, Util.getMillis()) }
) : AutoCloseable {
    enum class State { LOCAL_ONLY, PENDING, FRESH, STALE, UNAVAILABLE, RESTRICTED, QUARANTINED }

    data class Time(val tick: Int, val millis: Long) {
        // Subtraction also handles the GUI counter crossing Int.MAX_VALUE.
        fun expired(now: Time) = now.tick - tick !in 0..40 || now.millis - millis !in 0L..2000L
    }

    interface Transport {
        fun supported(wire: Connection): Boolean
        fun request(wire: Connection, query: Query, receive: (Connection, HelioliftStatus) -> Unit): Boolean
        fun cancel(wire: Connection, query: Query)
    }

    private object Network : Transport {
        override fun supported(wire: Connection) = HelioliftStatusNetwork.supported(wire)
        override fun request(wire: Connection, query: Query, receive: (Connection, HelioliftStatus) -> Unit) =
            HelioliftStatusNetwork.request(wire, query, receive)
        override fun cancel(wire: Connection, query: Query) = HelioliftStatusNetwork.cancel(wire, query)
    }

    // The only state carried across P, resize and reopen. No level, owner, site, binding or payload.
    private class Cursor {
        var sent: Int? = null
        var session: UUID? = null
        var frame = 0L
    }

    private companion object {
        val cursors = WeakHashMap<Connection, Cursor>()
        var serial = 0L
        fun nextId() = ++serial
    }

    private val viewId = nextId()
    private var pending: Query? = null
    private var sentAt: Time? = null
    // Until the first valid response the first attempt starts the clock, even on duplicates.
    private var freshSince: Time? = null
    // Expiry can disclose the age of the last reception, never an identity or a bill.
    private var lastReceivedAt: Time? = null
    private var binding: Binding? = null
    private var closed = false
    // Only an applicable server UNAVAILABLE permits a separate, owner-authenticated machine read.
    var canQueryMachine = false
        private set
    var state = State.PENDING
        private set
    var detail: Detail? = null
        private set
    var statusChanged = false
        private set

    /** Local receive age only. Server time, control revision and issue age are unrelated clocks. */
    val receivedTicks: Int?
        get() {
            val received = lastReceivedAt ?: return null
            return (clock().tick - received.tick).takeIf { it >= 0 }
        }

    private fun cancel() {
        val old = pending
        pending = null
        sentAt = null
        if (old != null && wire != null) transport.cancel(wire, old)
    }

    private fun clear(next: State) {
        state = next
        detail = null
        freshSince = null
        if (next != State.STALE) lastReceivedAt = null
        statusChanged = false
        if (next != State.STALE && !canQueryMachine) binding = null
        cancel()
        changed(null)
    }

    private fun stop(next: State) {
        closed = true
        clear(next)
    }

    override fun close() {
        canQueryMachine = false
        binding = null
        if (!closed) stop(State.LOCAL_ONLY)
    }

    /** D1 and machine frames use the same server clock. Never cross a project boundary on a mode switch. */
    fun acceptMachine(view: MachineView): Boolean {
        if (!canQueryMachine || wire == null || !transport.supported(wire) || !valid()) return false
        val machine = view.machine() ?: return false
        val target = machine.target()
        val cursor = cursors[wire] ?: return false
        val prior = binding
        if (target.dimension() != dimension || target.anchor() != site.anchor() || view.tier() != site.layout().tier() ||
            cursor.session != null && cursor.session != target.serverSession() || cursor.frame >= machine.frame() ||
            prior != null && (prior.project() != target.project() || prior.generation() != target.generation() ||
                prior.system() != view.system() || prior.connection() != machine.connection())) return false
        cursor.session = target.serverSession()
        cursor.frame = machine.frame()
        return true
    }

    /** Called before rendering, input, narration and receive. Only a client tick can initiate a request. */
    fun check(poll: Boolean = false) {
        if (closed) return
        if (wire == null || !transport.supported(wire)) return stop(State.LOCAL_ONLY)
        if (!valid()) return stop(State.UNAVAILABLE)
        val now = clock()
        if (freshSince?.expired(now) == true || sentAt?.expired(now) == true) clear(State.STALE)
        if (!poll || pending != null) return
        val cursor = cursors.getOrPut(wire) { Cursor() }
        // Two spare ticks keep ordinary scheduling jitter away from the server’s 10-tick gate.
        if (cursor.sent?.let { now.tick - it in 0..11 } == true) return
        val query = Query(viewId, nextId(), origin)
        pending = query
        sentAt = now
        if (freshSince == null) freshSince = now
        cursor.sent = now.tick
        if (!transport.request(wire, query, ::receive) && pending === query) {
            cancel()
            if (detail == null) stop(if (transport.supported(wire)) State.UNAVAILABLE else State.LOCAL_ONLY)
        }
    }

    private fun receive(from: Connection, status: HelioliftStatus) {
        if (closed || from !== wire || pending != status.query()) return
        val now = clock()
        if (!transport.supported(from)) return stop(State.LOCAL_ONLY)
        if (!valid()) return stop(State.UNAVAILABLE)
        if (sentAt?.expired(now) != false) return clear(State.STALE)
        pending = null
        sentAt = null
        // Negative answers carry no frame. An applicable denial always retracts the entire display.
        val next = status.detail()
        if (next == null) {
            canQueryMachine = status.view() == HelioliftStatus.View.UNAVAILABLE && freshSince?.expired(now) == false
            return stop(when (status.view()) {
                HelioliftStatus.View.RESTRICTED -> State.RESTRICTED
                HelioliftStatus.View.QUARANTINED -> State.QUARANTINED
                else -> State.UNAVAILABLE
            })
        }
        if (freshSince?.expired(now) == true) return clear(State.STALE)
        val cursor = cursors.getValue(from)
        if (cursor.session != null && cursor.session != next.serverSession()) {
            cursor.session = next.serverSession()
            cursor.frame = next.frame()
            return stop(State.UNAVAILABLE)
        }
        val b = next.binding()
        val prior = binding
        if (b.dimension() != dimension || b.tier() != site.layout().tier() || b.center() != site.center() ||
            b.anchor() != site.anchor() || prior != null && !sameProject(prior, b)) return stop(State.UNAVAILABLE)
        if (next.frame() <= cursor.frame) return
        cursor.session = next.serverSession()
        cursor.frame = next.frame()
        binding = b
        freshSince = now
        lastReceivedAt = now
        val old = detail
        // Announce changes of state once, not each new frame, clock, bill or progress increment.
        statusChanged = old == null || old.enabled() != next.enabled() || old.mode() != next.mode() ||
            old.export() != next.export() || old.refund() != next.refund() ||
            old.controlReason() != next.controlReason() || old.receipt()?.state() != next.receipt()?.state() ||
            old.sample().condition() != next.sample().condition() || old.sample().limits() != next.sample().limits() ||
            old.sample().step()?.kind() != next.sample().step()?.kind()
        detail = next
        state = State.FRESH
        changed(next)
    }

    private fun sameProject(old: Binding, next: Binding) =
        old.project() == next.project() && old.generation() == next.generation() &&
            old.connection() == next.connection() && old.system() == next.system() &&
            old.star() == next.star() && old.spectrum() == next.spectrum() && old.revision() <= next.revision()
}
