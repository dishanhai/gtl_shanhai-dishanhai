package com.dishanhai.gt_shanhai.client.culture

import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.*
import com.dishanhai.gt_shanhai.common.easteregg.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap

class EasterEggEngineTest {
    private val data = requireNotNull(EasterEggManager.snapshot)
    private val session = EasterEggSession()
    private val saved = Array(Scope.entries.size) { Long2IntOpenHashMap() }
    private val store = object : EasterEggDiscoveryStore {
        override fun count(scope: Scope, id: Long) = saved[scope.ordinal].get(id)
        override fun record(scope: Scope, id: Long, count: Int) { saved[scope.ordinal].put(id, count) }
    }

    private fun terminal(name: String): Long = stableId("gt_shanhai:terminal/$name")
    private fun input(engine: EasterEggEventDispatcher, event: Event, time: Long, rule: Long,
                      target: String = "", forced: Long? = null, allow: Boolean = true) =
        engine.dispatch(data, event, EasterEggManager.parameter(target), 0, time, session, store, false,
            forced = forced) { allow && it.id() == rule }

    @Test
    fun `all terminal observation rules trigger from their compiled configuration`() {
        val terminal = data.catalog().entries().filter { it.actions().any { action -> action.effect() == Effect.RESPONSE } }
        assertEquals(21, terminal.size)
        for (rule in terminal) {
            val inputs = if (rule.events().size > 1) rule.events() else List(rule.count()) { rule.events().single() }
            val engine = EasterEggEventDispatcher { 0.0 }
            inputs.forEachIndexed { index, event ->
                val result = input(engine, event, index * 25L, rule.id(), "$index")
                assertEquals(if (index == inputs.lastIndex) rule else null, result)
            }
            val pool = data.catalog().responses().getValue(rule.actions().first().value())
            for (row in pool) for (locale in listOf("en_us", "zh_cn", "zh_tw")) {
                assertFalse(EasterEggManager.text(row.title(), locale).isNullOrBlank())
                assertFalse(EasterEggManager.text(row.content(), locale).isNullOrBlank())
            }
        }
    }

    @Test
    fun `star streak resets on another target and expires from its first click`() {
        val engine = EasterEggEventDispatcher { error("Deterministic rules do not use entropy") }
        val rule = terminal("stellar_touch")
        fun fire(event: Event, time: Long) = input(engine, event, time, rule)
        repeat(6) { assertNull(fire(Event.STAR, it.toLong())) }
        assertNull(fire(Event.RING, 50))
        repeat(6) { assertNull(fire(Event.STAR, 100 + it.toLong())) }
        assertNull(fire(Event.STAR, 5_110))
        repeat(5) { assertNull(fire(Event.STAR, 5_111 + it.toLong())) }
        assertEquals(rule, fire(Event.STAR, 5_120)?.id())
    }

    @Test
    fun `a ring must be distinct and disabling observations clears the streak`() {
        val engine = EasterEggEventDispatcher { 0.0 }
        val rule = terminal("rings")
        repeat(12) { assertNull(input(engine, Event.RING, it * 20L, rule, "0")) }
        assertNull(input(engine, Event.RING, 250, rule, "1", allow = false))
        repeat(3) { assertNull(input(engine, Event.RING, 300L + it, rule, "$it")) }
        assertEquals(rule, input(engine, Event.RING, 450, rule, "3")?.id())
    }

    @Test
    fun `random draws require matching input and forced observations still respect eligibility`() {
        var draws = 0
        val engine = EasterEggEventDispatcher { draws++; 1.0 }
        val rule = terminal("future")
        assertNull(input(engine, Event.PAGE, 0, rule))
        assertEquals(0, draws)
        assertNull(input(engine, Event.OBSERVATION, 1, rule))
        assertEquals(1, draws)
        assertNull(input(engine, Event.OBSERVATION, 2, rule, forced = rule, allow = false))
        assertEquals(rule, input(engine, Event.OBSERVATION, 3, rule, forced = rule)?.id())
        assertEquals(1, draws)
    }

    @Test
    fun `once survives a new dispatcher and a previous release discovery ID`() {
        val id = terminal("welcome")
        val first = EasterEggEventDispatcher()
        val entry = requireNotNull(input(first, Event.TERMINAL_JOIN, 0, id))
        assertTrue(first.commit(entry, 0, session, store))
        assertNull(input(EasterEggEventDispatcher(), Event.TERMINAL_JOIN, 60_001, id))
        saved.forEach { it.clear() }
        store.record(Scope.LOCAL, stableId("gt_shanhai:culture/local/terminal/welcome"), 1)
        assertNull(input(EasterEggEventDispatcher(), Event.TERMINAL_JOIN, 120_001, id))
    }

    @Test
    fun `cooldown and group lockout persist across screen dispatchers in one session`() {
        val id = terminal("rest")
        val first = EasterEggEventDispatcher()
        val entry = requireNotNull(input(first, Event.IDLE, 0, id))
        first.commit(entry, 0, session, store)
        assertNull(input(EasterEggEventDispatcher(), Event.IDLE, 3_599_999, id))
        assertNotNull(input(EasterEggEventDispatcher(), Event.IDLE, 3_600_000, id))
        val credential = stableId("gt_shanhai:interaction/personnel_credential")
        val restricted = stableId("gt_shanhai:interaction/personnel_restricted")
        repeat(4) { assertNull(input(first, Event.PERSONNEL_TAP, 4000L * it, credential, "credential")) }
        val person = requireNotNull(input(first, Event.PERSONNEL_TAP, 16_000, credential, "credential"))
        first.commit(person, 16_000, session, store)
        repeat(3) { assertNull(input(first, Event.PERSONNEL_TAP, 17_000L + it, restricted, "restricted")) }
        assertNull(input(first, Event.PERSONNEL_TAP, 136_000, restricted, "restricted"))
        assertNotNull(input(first, Event.PERSONNEL_TAP, 136_001, restricted, "restricted"))
    }

    @Test
    fun `scene keys resolve independently as the language changes`() {
        val id = stableId("gt_shanhai.culture.skeleton.voice_1")
        val english = EasterEggManager.text(id, "en_us")
        val simplified = EasterEggManager.text(id, "zh_cn")
        val traditional = EasterEggManager.text(id, "zh_tw")
        assertNotNull(english)
        assertNotNull(simplified)
        assertNotNull(traditional)
        assertNotEquals(english, simplified)
        assertNotEquals(simplified, traditional)
        assertEquals(english, EasterEggManager.text(id, "fr_fr"))
        assertEquals(english, EasterEggManager.text(id, "en_us"))
    }

    @Test
    fun `delayed actions reserve their slot and record only successful completion`() {
        val rule = data.catalog().entries().single { it.id() == stableId("gt_shanhai:meta/example_server") }
        val events = mutableListOf<String>()
        fun start(now: Long, valid: Boolean) {
            EasterEggActionExecutor.execute(rule, now, session, { valid }, {
                events += "complete:$it"
            }) { _, elapsed ->
                events += "action:$elapsed"
                true
            }
        }
        start(10, false)
        assertTrue(session.reserved(rule))
        session.tick(1009)
        assertTrue(session.reserved(rule))
        session.tick(1010)
        assertFalse(session.reserved(rule))
        assertTrue(events.isEmpty())
        start(1020, true)
        session.tick(2020)
        assertEquals(listOf("action:1000", "complete:1000"), events)
        assertFalse(session.reserved(rule))
    }

    @Test
    fun `dispatch throughput is measured for indexed events and misses`() {
        val engine = EasterEggEventDispatcher { 1.0 }
        val target = EasterEggManager.parameter("")
        val allow: (Entry) -> Boolean = { true }
        fun cycle(n: Int) {
            repeat(n) { i ->
                engine.dispatch(data, Event.KEY, target, 0, i.toLong(), session, store, false, allowed = allow)
                engine.dispatch(data, Event.OBSERVATION, target, 0, i.toLong(), session, store, false, allowed = allow)
            }
        }
        cycle(50_000)
        val os = java.lang.management.ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
        val first = os.currentThreadAllocatedBytes
        val start = System.nanoTime()
        cycle(500_000)
        val duration = System.nanoTime() - start
        val allocated = os.currentThreadAllocatedBytes - first
        println("EECC dispatch benchmark: 1,000,000 events; ${duration / 1e6} ms; $allocated thread-allocated bytes")
    }
}
