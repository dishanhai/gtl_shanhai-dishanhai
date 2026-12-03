package com.dishanhai.gt_shanhai.common.easteregg

import com.dishanhai.gt_shanhai.api.easteregg.EasterEggBinary
import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat
import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.*
import com.mojang.logging.LogUtils
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap
import it.unimi.dsi.fastutil.longs.LongOpenHashSet
import java.io.IOException
import java.io.InputStream
import java.util.PriorityQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ThreadLocalRandom

internal object EasterEggManager {
    private val logger = LogUtils.getLogger()
    private val initial by lazy { load(EasterEggBinary::class.java.getResourceAsStream("/" + EasterEggFormat.RESOURCE)) }
    val snapshot: EasterEggBinary.Snapshot? get() = if (disabled) null else initial
    @Volatile private var disabled = false

    internal fun load(source: InputStream?): EasterEggBinary.Snapshot? = try {
        source?.use(EasterEggBinary::read) ?: throw IOException("missing resource")
    } catch (_: IOException) {
        logger.warn("EECC resource unavailable or incompatible. Easter egg configuration is disabled.")
        null
    }

    fun text(id: Long, locale: String): String? {
        val data = snapshot ?: return null
        val translations = data.catalog().translations()[id] ?: return null
        val index = translations[parameter(locale)] ?: translations[english] ?: return null
        return string(data, index)
    }

    fun string(data: EasterEggBinary.Snapshot, index: Int): String? = try {
        data.strings().get(index)
    } catch (_: IllegalStateException) {
        if (!disabled) logger.warn("EECC string data rejected. Easter egg configuration is disabled.")
        disabled = true
        null
    }

    private val parameters = ConcurrentHashMap<String, Long>()
    private val english = stableId("en_us")
    fun parameter(value: String): Long {
        parameters[value]?.let { return it }
        val id = stableId(value)
        if (parameters.size < 4096) parameters.putIfAbsent(value, id)
        return id
    }
}

internal interface EasterEggDiscoveryStore {
    fun count(scope: Scope, id: Long): Int
    fun record(scope: Scope, id: Long, count: Int)
    fun until(scope: Scope, id: Long): Long = Long.MIN_VALUE
    fun coolDown(scope: Scope, id: Long, until: Long) {}
}

internal class EasterEggSession {
    internal val timers = Long2LongOpenHashMap().apply { defaultReturnValue(Long.MIN_VALUE) }
    internal val counts = Long2IntOpenHashMap()
    private data class Scheduled(val time: Long, val order: Long, val run: () -> Unit)
    private val reservations = LongOpenHashSet()
    private val pending = PriorityQueue(compareBy<Scheduled> { it.time }.thenBy { it.order })
    private var order = 0L
    private var chainDepth = 0

    fun reserved(rule: Entry) = reservations.contains(rule.id()) || rule.group() != 0L && reservations.contains(rule.group())

    fun reserve(rule: Entry) {
        reservations.add(rule.id())
        if (rule.group() != 0L) reservations.add(rule.group())
    }

    fun release(rule: Entry) {
        reservations.remove(rule.id())
        if (rule.group() != 0L) reservations.remove(rule.group())
    }

    fun canSchedule(count: Int) = pending.size + count <= 128

    fun schedule(at: Long, action: () -> Unit) {
        pending.add(Scheduled(at, order++, action))
    }

    fun tick(now: Long) {
        while (pending.peek()?.time?.let { it <= now } == true) pending.remove().run()
    }

    fun discovery(emit: () -> Unit) {
        if (chainDepth >= 16) return
        chainDepth++
        try {
            emit()
        } finally {
            chainDepth--
        }
    }

    fun clear() {
        timers.clear()
        counts.clear()
        pending.clear()
        reservations.clear()
    }
}

internal class EasterEggEventDispatcher(private val random: () -> Double = { ThreadLocalRandom.current().nextDouble() }) {
    private class Progress {
        val matches = ArrayDeque<Match>()
        var last = Long.MIN_VALUE
        var target = 0L
        data class Match(val time: Long, val target: Long, val event: Event)

        fun match(rule: Entry, event: Event, now: Long, target: Long): Boolean {
            val size = maxOf(rule.events().size, rule.count())
            if (rule.slidingGap() && matches.isNotEmpty() && now - last > rule.window() ||
                rule.resetOnTarget() && this.target != target || now < last) matches.clear()
            last = now
            this.target = target
            if (!rule.slidingGap()) while (matches.firstOrNull()?.let { now - it.time > rule.window() } == true)
                matches.removeFirst()
            if (rule.distinct()) matches.removeAll { it.target == target }
            if (matches.size == size) matches.removeFirst()
            matches.addLast(Match(now, target, event))
            if (matches.size < size || rule.events().size > 1 && rule.events().indices.any {
                    matches[it].event != rule.events()[it]
                }) return false
            matches.clear()
            return true
        }
    }

    internal val screen = EasterEggSession()
    private var loaded: EasterEggBinary.Snapshot? = null
    private val progress = Long2ObjectOpenHashMap<Progress>()

    fun clearProgress() = progress.clear()

    fun reset() {
        screen.clear()
        clearProgress()
    }


    private fun count(rule: Entry, session: EasterEggSession, store: EasterEggDiscoveryStore): Int {
        val id = rule.id()
        return when (rule.scope()) {
            Scope.SCREEN -> screen.counts.get(id)
            Scope.SESSION -> session.counts.get(id)
            else -> {
                var found = store.count(rule.scope(), id)
                val aliases = rule.aliases()
                for (i in aliases.indices) found = maxOf(found, store.count(rule.scope(), aliases[i]))
                found
            }
        }
    }

    private fun discovered(data: EasterEggBinary.Snapshot, id: Long, session: EasterEggSession,
                           store: EasterEggDiscoveryStore): Boolean =
        data.byId()[id]?.let { count(it, session, store) > 0 } == true

    private fun evaluate(condition: Condition, target: Long, number: Long, attributes: Map<String, *>,
                         data: EasterEggBinary.Snapshot, session: EasterEggSession,
                         store: EasterEggDiscoveryStore): Boolean = when (condition.test()) {
        Test.ALL -> condition.children().all { evaluate(it, target, number, attributes, data, session, store) }
        Test.ANY -> condition.children().any { evaluate(it, target, number, attributes, data, session, store) }
        Test.NOT -> !evaluate(condition.children().single(), target, number, attributes, data, session, store)
        Test.TARGET -> target == condition.first()
        Test.NUMBER_IS -> number == condition.first()
        Test.NUMBER_AT_LEAST -> number >= condition.first()
        Test.ATTRIBUTE -> attributes.any { (key, value) ->
            EasterEggManager.parameter(key) == condition.first() && value != null &&
                EasterEggManager.parameter(value.toString()) == condition.second()
        }
        Test.DISCOVERED -> discovered(data, condition.first(), session, store)
    }

    fun dispatch(data: EasterEggBinary.Snapshot, event: Event, target: Long, number: Long, now: Long,
                 session: EasterEggSession, store: EasterEggDiscoveryStore, server: Boolean,
                 attributes: Map<String, *> = emptyMap<String, Any>(),
                 forced: Long? = null, allowed: (Entry) -> Boolean): Entry? {
        val candidates = data.index()[event] ?: return null
        if (loaded !== data) {
            loaded = data
            reset()
        }
        var winner: Entry? = null
        var weights = 0
        for (i in candidates.indices) {
            val rule = candidates[i]
            if (rule.server() != server) continue
            if (session.reserved(rule)) continue
            val id = rule.id()
            val timers = if (rule.scope() == Scope.SCREEN) screen.timers else session.timers
            if (!allowed(rule) || event in rule.interrupts() || now < timers.get(id) ||
                rule.server() && rule.cooldown() != 0L && now < store.until(rule.scope(), id)) {
                progress.remove(id)
                continue
            }
            // Group lockout leaves partial progress intact. Independent targets keep their streaks.
            if (rule.group() != 0L && now < session.timers.get(rule.group())) continue
            if (!evaluate(rule.condition(), target, number, attributes, data, session, store)) continue
            if (rule.limit() > 0 && count(rule, session, store) >= rule.limit() ||
                rule.requires().any { !discovered(data, it, session, store) }) continue
            val matched = rule.count() == 1 && rule.events().size == 1 ||
                (progress.get(id) ?: Progress().also { progress.put(id, it) }).match(rule, event, now, target)
            if (!matched || winner?.id() == forced && forced != null) continue
            if (id == forced) {
                winner = rule
                continue
            }
            if (winner != null && rule.priority() < winner.priority()) continue
            if (rule.probability() <= 0 || rule.probability() < 1 && random() >= rule.probability()) continue
            if (winner == null) {
                weights = rule.weight()
                winner = rule
            } else {
                weights += rule.weight()
                if (random() * weights < rule.weight()) winner = rule
            }
        }
        return winner
    }

    fun commit(rule: Entry, now: Long, session: EasterEggSession, store: EasterEggDiscoveryStore): Boolean {
        val timers = if (rule.scope() == Scope.SCREEN) screen.timers else session.timers
        if (rule.cooldown() > 0) {
            val until = now + rule.cooldown()
            timers.put(rule.id(), until)
            if (rule.server()) store.coolDown(rule.scope(), rule.id(), until)
        }
        if (rule.group() != 0L && rule.groupCooldown() > 0) session.timers.put(rule.group(), now + rule.groupCooldown())
        if (!rule.record() && rule.limit() == 0) return false
        val old = count(rule, session, store)
        val next = if (old == Int.MAX_VALUE) old else old + 1
        when (rule.scope()) {
            Scope.SCREEN -> screen.counts.put(rule.id(), next)
            Scope.SESSION -> session.counts.put(rule.id(), next)
            else -> store.record(rule.scope(), rule.id(), next)
        }
        return old == 0 && rule.record()
    }
}

/** Ordered whitelist dispatch with cancellation on session unload and on stale delayed context. */
internal object EasterEggActionExecutor {
    fun execute(rule: Entry, now: Long, session: EasterEggSession,
                valid: () -> Boolean, complete: (Long) -> Unit, effect: (Action, Long) -> Boolean) {
        val deferred = rule.actions().count { it.delay() != 0L }
        if (!session.canSchedule(deferred)) return
        for (action in rule.actions()) {
            if (action.delay() == 0L && !effect(action, 0)) return
        }
        if (deferred == 0) {
            complete(0)
            return
        }
        session.reserve(rule)
        var success = true
        var remaining = deferred
        for (action in rule.actions()) {
            if (action.delay() == 0L) continue
            session.schedule(now + action.delay()) {
                success = success && valid() && effect(action, action.delay())
                if (--remaining == 0) {
                    session.release(rule)
                    if (success) complete(action.delay())
                }
            }
        }
    }
}
