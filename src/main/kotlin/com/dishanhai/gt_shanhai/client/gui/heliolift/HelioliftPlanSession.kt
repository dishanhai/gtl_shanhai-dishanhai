package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftStatusSession.Time
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Target
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Offer
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Reply
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.View
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Plan
import com.dishanhai.gt_shanhai.network.HelioliftPlanNetwork
import com.dishanhai.gt_shanhai.network.HelioliftPlanNetwork.Request
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import net.minecraft.network.Connection
import net.minecraft.resources.ResourceLocation
import java.util.UUID
import java.util.WeakHashMap

/** Client thread only. Losing a write acknowledgement triggers a read, never a second write. */
internal class HelioliftPlanSession(
    anchor: BlockPos, private val tier: Tier, private val valid: () -> Boolean,
    private val transport: Transport, private val clock: () -> Long = { Util.getMillis() },
    private val received: (Request, View) -> Unit
) : AutoCloseable {
    interface Transport {
        fun supported(): Boolean
        fun extended() = false
        fun dimension(): ResourceLocation? = null
        fun tick(): Long? = null
        fun send(request: Request, receive: (Reply) -> Unit): Boolean
        fun cancel(id: Long)
    }

    class Channel @JvmOverloads constructor(
        val connection: Connection?, private val dimension: ResourceLocation? = null
    ) : Transport {
        override fun supported() = HelioliftPlanNetwork.supported(connection)
        override fun extended() = HelioliftPlanNetwork.extended(connection)
        override fun dimension() = dimension
        override fun tick() = Minecraft.getInstance().gui.guiTicks.toLong()
        override fun send(request: Request, receive: (Reply) -> Unit) =
            connection != null && HelioliftPlanNetwork.send(connection, request, receive)
        override fun cancel(id: Long) = HelioliftPlanNetwork.cancel(connection, id)
    }

    enum class State { LOADING, READY, UNSUPPORTED, UNAVAILABLE, TIMEOUT, WAITING, ACCEPTED, REJECTED, UNCERTAIN }

    // A later read on the same wire supersedes an earlier window's invitation.
    private class Cursor {
        var server: UUID? = null
        var frame = 0L
        var latest = 0L
    }

    private companion object {
        val cursors = WeakHashMap<Any, Cursor>()
        var next = 0L
        const val LEGACY_TIMEOUT = 5000L
    }

    private val anchor = anchor.immutable()
    private val cursor = cursors.getOrPut((transport as? Channel)?.connection ?: transport) { Cursor() }
    private var extended: Boolean? = null
    private var dimension: ResourceLocation? = null
    // Keep identity and ordering fences even when a denied/expired view is removed. Never rebind this window.
    private var target: Target? = null
    private var system: String? = null
    private var revision = 0L
    private var connection = 0L
    private var sampledAt = 0L
    private var closed = false
    private var suspended = false
    private var pending: Request? = null
    private var sentAt: Time? = null
    private var pollAfter = Long.MIN_VALUE
    private var freshAt: Time? = null
    private var offeredBy = 0L
    private var submitted: Offer? = null
    var offer: Offer? = null
        private set
    var state = State.LOADING
        private set
    var view: View? = null
        private set
    /** Drop cached text, selections and delayed actions before a replacement read can complete. */
    var withdrawn: (() -> Unit)? = null
    val awaitingReply get() = pending != null
    val ready get() = !closed && pending == null && view != null
    val ageTicks: Int?
        get() {
            if (view == null) return null
            val start = freshAt ?: return null
            val tick = transport.tick()?.toInt() ?: return null
            return (tick - start.tick).takeIf { it >= 0 }
        }

    private fun time() = Time(transport.tick()?.toInt() ?: 0, clock())

    private fun Time.expiredAt(now: Time) = if (extended == true) expired(now)
        else now.millis - millis !in 0L..LEGACY_TIMEOUT

    private fun clear(next: State, suspendPolling: Boolean = true) {
        val hadView = view != null || offer != null
        val old = pending
        pending = null
        sentAt = null
        freshAt = null
        view = null
        offer = null
        if (next != State.UNCERTAIN) submitted = null
        suspended = suspendPolling
        state = next
        if (old != null) transport.cancel(old.id())
        if (hadView) withdrawn?.invoke()
    }

    override fun close() {
        if (closed) return
        closed = true
        clear(State.UNAVAILABLE)
        withdrawn = null
        target = null
        system = null
    }

    private fun loss(otherwise: State) =
        if (state == State.WAITING || state == State.UNCERTAIN) State.UNCERTAIN else otherwise

    /** A negotiated extended session cannot silently fall back to sending unbound legacy writes. */
    private fun current(): Boolean {
        if (closed) return false
        if (!valid()) {
            clear(loss(State.UNAVAILABLE))
            return false
        }
        val supported = transport.supported()
        val machine = supported && transport.extended()
        if (!supported || extended != null && extended != machine) {
            clear(loss(State.UNSUPPORTED), suspendPolling = extended != null)
            return false
        }
        if (machine && (transport.dimension() == null || extended != null && dimension != transport.dimension())) {
            clear(loss(State.UNAVAILABLE))
            return false
        }
        val now = time()
        val issued = freshAt
        if (offer != null) {
            // A confirmation has its own reading time. Ordinary request/receipt limits still
            // apply on either side of it. The server also expires the single-use challenge.
            if (cursor.latest != offeredBy || issued == null) clear(State.UNAVAILABLE)
            else if (now.tick - issued.tick !in 0..600 || now.millis - issued.millis !in 0L..30_000L)
                clear(State.TIMEOUT)
        } else if (sentAt?.expiredAt(now) == true || issued?.expiredAt(now) == true) {
            clear(loss(State.TIMEOUT), suspendPolling = false)
            pollAfter = now.millis
        }
        return !closed
    }

    fun check(poll: Boolean = false) {
        if (current() && poll && !suspended && pending == null && clock() >= pollAfter) read()
    }

    /** A refusal stops automatic polls. Explicit retry only reads and never replaces an in-flight operation. */
    fun retry(): Boolean {
        if (!current() || pending != null) return false
        if (offer != null) clear(State.LOADING)
        suspended = false
        if (view == null && state != State.UNCERTAIN) state = State.LOADING
        return read()
    }

    private fun read(): Boolean {
        // Only a fresh, unbound read may open the commissioning dialog. Uncertain writes stay pinned.
        if (state == State.TIMEOUT && extended == true && target == null && tier == Tier.O) state = State.LOADING
        return send(Request(++next, anchor, -1, Action.VIEW, -1, null))
    }

    fun submit(revision: Long, action: Action, slot: Int = -1, plan: Plan? = null): Boolean {
        if (!current() || !ready || extended != true || revision != view?.revision()) return false
        if (action == Action.VIEW || action == Action.COMMISSION || !action.valid(slot, plan)) return false
        val bound = view?.machine()?.target() ?: return false
        return send(Request(++next, anchor, revision, action, slot, plan, bound))
    }

    /** Only the exact invitation shown in this window can authorize one confirmation. */
    fun commission(expected: Offer): Boolean {
        if (!current() || extended != true || pending != null || offer !== expected ||
            target != null || view != null || state != State.READY) return false
        offer = null
        freshAt = null
        suspended = false
        submitted = expected
        return send(Request(++next, anchor, 0, Action.COMMISSION, -1, null, expected.target()))
    }

    private fun send(request: Request): Boolean {
        if (extended == null) {
            extended = transport.extended()
            dimension = transport.dimension()
        }
        cursor.latest = request.id()
        pending = request
        val now = time()
        sentAt = now
        if (freshAt == null) freshAt = now
        pollAfter = now.millis + 1000
        if (request.action() != Action.VIEW) state = State.WAITING
        if (transport.send(request) { receive(request, it) }) return true
        if (pending === request) clear(loss(State.UNAVAILABLE))
        return false
    }

    private fun receive(request: Request, reply: Reply) {
        if (pending !== request) return
        // This check may cancel a young request because the older view it was based on expired.
        check()
        if (pending !== request) return
        pending = null
        sentAt = null
        val write = request.action() != Action.VIEW
        if (reply.uncertain()) {
            if (write) return clear(State.UNCERTAIN, suspendPolling = false)
            return clear(loss(State.UNAVAILABLE))
        }
        val invitation = reply.offer()
        if (invitation != null) {
            val key = invitation.target()
            if (write || extended != true || state != State.LOADING || tier != Tier.O ||
                view != null || target != null || submitted != null || cursor.latest != request.id() ||
                key.anchor() != anchor || key.dimension() != dimension ||
                cursor.server != null && cursor.server != key.serverSession()) return clear(loss(State.UNAVAILABLE))
            cursor.server = key.serverSession()
            offeredBy = request.id()
            offer = invitation
            freshAt = time()
            suspended = true
            state = State.READY
            return
        }
        val result = reply.view()
        if (result == null || !write && !reply.accepted()) {
            if (write) return clear(State.REJECTED)
            return clear(loss(State.UNAVAILABLE))
        }
        val machine = result.machine()
        if (result.tier() != tier || system != null && result.system() != system ||
            result.revision() < revision || (machine != null) != extended) return clear(loss(State.UNAVAILABLE))
        if (machine != null) {
            val key = machine.target() ?: return clear(loss(State.UNAVAILABLE))
            // The durable station receives a new UUID. Keep checking the challenge's identity
            // and generation even if the first receipt was lost and only a read comes back.
            val challenge = submitted?.target()
            if (challenge != null && (!reply.accepted() || !machine.unified() ||
                key.generation() != challenge.generation() || key.project() == challenge.project() ||
                key.serverSession() != challenge.serverSession())) return clear(State.UNCERTAIN)
            if (key.anchor() != anchor || key.dimension() != dimension || target != null && key != target ||
                cursor.server != null && cursor.server != key.serverSession() ||
                machine.connection() !in maxOf(key.generation(), connection)..result.revision() ||
                machine.sampledAt() < sampledAt) return clear(loss(State.UNAVAILABLE))
            // A replay cannot renew the old sample or acknowledge an action, even after closing and reopening.
            if (machine.frame() <= cursor.frame) {
                if (write) clear(State.UNCERTAIN, suspendPolling = false)
                return
            }
            cursor.server = key.serverSession()
            cursor.frame = machine.frame()
            submitted = null
            target = key
            connection = machine.connection()
            sampledAt = machine.sampledAt()
        }
        if (write && reply.accepted() && result.revision() <= request.revision())
            return clear(State.UNCERTAIN, suspendPolling = false)
        revision = result.revision()
        system = result.system()
        view = result
        freshAt = time()
        state = when {
            !reply.accepted() -> State.REJECTED
            write -> State.ACCEPTED
            state in setOf(State.ACCEPTED, State.REJECTED, State.UNCERTAIN) -> state
            else -> State.READY
        }
        if (reply.accepted()) received(request, result)
    }
}
