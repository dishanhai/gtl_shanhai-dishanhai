package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalSync.Command
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarEngineeringCertification.State
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTrainingEvent.Type
import com.google.gson.JsonParser
import net.minecraft.nbt.CompoundTag
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StellarTrainingSessionTest {
    private val rules = StellarTrainingSession.rules()
    private val scenario = StellarTrainingScenario("test", 1, 1, 17, 0, 200.toBigInteger(), 8192.toBigInteger(), emptyMap())
    private val protocol get() = rules.stages()[1].prerequisite()

    @Test
    fun `working ticks mark unsaved progress before settlement`() {
        val session = StellarTrainingSession(rules, scenario)
        val events = mutableListOf<StellarTrainingEvent>()
        session.onEvent = { events += it }
        assertTrue(session.setWorking(true))
        events.clear()
        val before = session.checkpointRevision

        repeat(3) { session.tick() }

        assertTrue(session.checkpointRevision > before)
        assertTrue(events.isEmpty())
        assertEquals(48, session.group("evolution").getInt("progress"))
        val restored = session.restoreReplay(session.checkpoint())
        assertEquals(48, restored.group("evolution").getInt("progress"))
        assertNull(restored.lastBatch)
    }

    @Test
    fun `restoring construction checkpoint preserves paid materials and the redo receipt`() {
        val layout = scenario.copy(faults = 1, faultTypes = setOf(StellarTrainingFault.WRONG_TYPE))
        val session = StellarTrainingSession(rules, layout)
        val pos = session.structure.faults.single()
        val target = requireNotNull(session.structure.target(pos))
        assertTrue(session.replace(listOf(pos), target.symbol, target.tier))
        assertTrue(session.replace(listOf(pos), target.symbol, target.tier + 1))
        assertTrue(session.undo())

        val restored = session.restoreReplay(session.checkpoint())
        assertEquals(target, restored.structure.actual(pos))
        assertEquals(layout.materials - 1, restored.materialsRemaining)
        assertTrue(restored.redo())
        assertEquals(target.copy(tier = target.tier + 1), restored.structure.actual(pos))
        assertEquals(target, session.structure.actual(pos))
        assertTrue(restored.scanStructure())
    }

    @Test
    fun `queue uses formal research costs and isolated reserve and checkpoint`() {
        val session = StellarTrainingSession(rules, scenario)
        val other = StellarTrainingSession(rules, scenario)
        val events = mutableListOf<StellarTrainingEvent>()
        session.onEvent = { events += it }
        assertTrue(session.submit(Command.EVOLUTION_QUEUE, false, protocol, 1))
        assertTrue(session.response(Command.EVOLUTION_QUEUE)!!.successful())
        assertTrue(session.setParallelLimit(2))
        assertTrue(session.setWorking(true))
        repeat(20) { session.tick() }

        assertEquals(1, session.researchLevels[protocol])
        assertEquals(rules.technologies().getValue(protocol).cost(0, 1).toString(),
            session.group("evolutionResearch").getString("spent"))
        assertEquals(2L, session.lastBatch!!.parallel())
        assertTrue(session.remaining < scenario.reserve)
        assertTrue(session.output.signum() > 0)
        assertEquals(scenario.points, other.points)
        assertEquals(scenario.reserve, other.remaining)
        assertTrue(other.researchLevels.isEmpty())
        assertTrue(events.any { it.type == Type.QUEUE_CHANGED })
        assertTrue(events.any { it.type == Type.RESEARCH && it.target == protocol })
        assertTrue(events.any { it.type == Type.HARVEST && it.amount == 2L })
        assertTrue(events.all { it.instance == session.id })
        assertNotEquals(other.id, session.id)

        val restored = StellarTrainingSession(rules, scenario, session.checkpoint())
        assertEquals(session.id, restored.id)
        assertEquals(session.points, restored.points)
        assertEquals(session.layers, restored.layers)
        assertEquals(session.researchLevels, restored.researchLevels)
        assertEquals(session.output, restored.output)
        assertEquals(2L, restored.parallelLimit)
        assertTrue(restored.working)
        val demo = restored.fork()
        assertNotEquals(restored.id, demo.id)
        assertTrue(demo.setWorking(false))
        assertTrue(restored.working)
    }

    @Test
    fun `certification rejects changed structure and records repair revalidation and promotion`() {
        val session = StellarTrainingSession(rules, scenario)
        val events = mutableListOf<StellarTrainingEvent>()
        session.onEvent = { events += it }
        assertTrue(session.submit(Command.EVOLUTION_PROMOTE, false, "", 0))
        assertFalse(session.response(Command.EVOLUTION_PROMOTE)!!.successful())
        assertEquals(0, session.stage)

        val cert = StellarEngineeringCertification.certificationId(0)
        assertTrue(session.submit(Command.EVOLUTION_CERTIFY, false, cert, 0))
        assertTrue(session.response(Command.EVOLUTION_CERTIFY)!!.pending())
        assertTrue(session.invalidateStructure())
        repeat(12) { session.tick() }
        assertEquals("stale", session.certificationHistory(cert).getCompound("last").getString("reason"))
        assertFalse(session.certified(cert))
        assertFalse(session.scanStructure())

        val pos = session.structure.faults.single()
        val correct = session.structure.target(pos)!!
        assertTrue(session.replace(listOf(pos), correct.symbol, correct.tier))
        assertTrue(session.scanStructure())
        repeat(20) { session.tick() }
        assertTrue(session.submit(Command.EVOLUTION_CERTIFY, false, cert, 0))
        repeat(12) { session.tick() }
        assertTrue(session.certified(cert))
        assertTrue(session.invalidateStructure())
        val status = session.group("evolutionCertification").getCompound("states").getByte(cert)
        assertEquals(State.INVALIDATED.ordinal.toByte(), status)
        assertTrue(session.certificationHistory(cert).contains("passed"))
        assertTrue(events.any { it.type == Type.CERTIFICATION_INVALIDATED && it.target == cert })

        session.structure.faults.forEach {
            val expected = session.structure.target(it)!!
            assertTrue(session.replace(listOf(it), expected.symbol, expected.tier))
        }
        assertTrue(session.submit(Command.EVOLUTION_RESEARCH, false, protocol, 1))
        assertTrue(session.response(Command.EVOLUTION_RESEARCH)!!.successful())
        assertTrue(session.submit(Command.EVOLUTION_PROMOTE, false, "", 0))
        assertTrue(session.response(Command.EVOLUTION_PROMOTE)!!.successful())
        assertEquals(1, session.operatingStage)
        assertTrue(session.certified(StellarEngineeringCertification.certificationId(1)))
        assertEquals(scenario.points - rules.technologies().getValue(protocol).cost(0, 1) - rules.stages()[1].cost(), session.points)
    }

    @Test
    fun `the four worksites and seeded faults use actual template cells`() {
        val baseline = StellarTrainingStructure(1)
        val sites = StarLifterGeometry.RINGS.indices.map(baseline::worksite)
        assertEquals(4, sites.toSet().size)
        assertTrue(sites.all { baseline.target(it) != null && baseline.section(it, 3).size > 1 })

        val fault = scenario.copy(faults = 4)
        val session = StellarTrainingSession(rules, fault)
        val other = StellarTrainingSession(rules, fault)
        assertEquals(4, session.structure.faults.size)
        assertEquals(session.structure.faults, other.structure.faults)
        assertFalse(session.setWorking(true))
        val pos = session.structure.faults.first()
        val wrong = session.structure.actual(pos)
        val expected = session.structure.target(pos)!!
        assertTrue(session.replace(listOf(pos), expected.symbol, expected.tier))
        assertFalse(pos in session.structure.faults)
        assertTrue(session.undo())
        assertEquals(wrong, session.structure.actual(pos))
        assertTrue(session.redo())
        assertEquals(expected, session.structure.actual(pos))
        assertTrue(pos in other.structure.faults)

        val restored = StellarTrainingSession(rules, fault, session.checkpoint())
        assertEquals(session.structure.faults, restored.structure.faults)
        assertEquals(expected, restored.structure.actual(pos))
        assertTrue(session.setComputeTier(2))
        val compute = StellarStructureTiers.Role.COMPUTE
        assertEquals(1, session.structure.tiers.count(compute, 2))
        assertEquals(0, other.structure.tiers.count(compute, 2))
    }

    @Test
    fun `reachability accounts for finite mineable reserve and research references`() {
        val noBudget = scenario.copy(points = 0.toBigInteger(), reserve = 1.toBigInteger())
        assertFalse(StellarTrainingSession.canReach(rules, noBudget))
        assertFalse(StellarTrainingSession.canReach(rules, noBudget.copy(targetStage = 0), setOf(protocol)))
        assertTrue(StellarTrainingSession.canReach(rules, noBudget.copy(reserve = 8192.toBigInteger())))
        assertTrue(StellarTrainingSession.canReach(rules, scenario, setOf(protocol), setOf("certification_1")))
        assertFalse(StellarTrainingSession.canReach(rules, scenario, requiredCertifications = setOf("missing")))
    }

    @Test
    fun `all bundled chapters validate and first research respects actual prerequisites`() {
        val course = javaClass.getResourceAsStream("/assets/gt_shanhai/stellar_training/course.json")!!.bufferedReader().use {
            StellarTrainingCourse.parse(listOf(JsonParser.parseReader(it).asJsonObject))
        }
        assertEquals((1..10).toList(), course.lessons.map { it.chapter })
        for (lesson in course.lessons) assertTrue(course.validate(lesson, rules), lesson.id)
        val lesson = course.byId.getValue("research")
        val actual = course.scenarios.getValue(lesson.scenario)
        val missingPrerequisite = actual.copy(levels = actual.levels - "basic_parallel")
        val blocked = StellarTrainingSession(rules, missingPrerequisite)
        assertTrue(blocked.submit(Command.EVOLUTION_RESEARCH, false, lesson.technology, 1))
        assertEquals("evolution.tree.dependencies", blocked.response(Command.EVOLUTION_RESEARCH)!!.message())
        val intended = StellarTrainingSession(rules, actual)
        assertTrue(intended.submit(Command.EVOLUTION_RESEARCH, false, lesson.technology, 1))
        assertTrue(intended.response(Command.EVOLUTION_RESEARCH)!!.successful())
    }

    @Test
    fun `online session waits for authority and sees custom costs in graph and research`() {
        assertNull(StellarTrainingSession.onlineRules(CompoundTag()))
        assertNull(StellarTrainingSession.onlineRules(CompoundTag().apply { putBoolean("ready", true) }))
        val custom = javaClass.getResourceAsStream("/data/gt_shanhai/star_lifter/evolution.json")!!.bufferedReader().use {
            JsonParser.parseReader(it).asJsonObject
        }
        custom.getAsJsonObject("technologies").getAsJsonObject(protocol).addProperty("cost", "500")
        val authority = CompoundTag().apply {
            putBoolean("ready", true)
            putByteArray("rules", custom.toString().toByteArray(Charsets.UTF_8))
        }
        val ruleSet = requireNotNull(StellarTrainingSession.onlineRules(authority))
        val session = StellarTrainingSession(ruleSet, scenario)
        assertEquals(500.toBigInteger(), ruleSet.technologies().getValue(protocol).cost(0, 1))
        assertFalse(StellarTrainingSession.canReach(ruleSet, scenario.copy(reserve = 1.toBigInteger())))
        assertTrue(session.submit(Command.EVOLUTION_RESEARCH, false, protocol, 1))
        assertEquals("evolution.tree.points", session.response(Command.EVOLUTION_RESEARCH)!!.message())
    }

    @Test
    fun `structure diagnostics uses real virtual energy and material budgets`() {
        val limited = scenario.copy(faults = 2, faultTypes = setOf(StellarTrainingFault.MISSING, StellarTrainingFault.ENERGY), materials = 1)
        val session = StellarTrainingSession(rules, limited)
        assertFalse(session.energyConnected)
        assertFalse(session.scanStructure())
        val fault = session.structure.faults.single()
        val replacement = session.structure.target(fault)!!
        assertTrue(session.replace(listOf(fault), replacement.symbol, replacement.tier))
        assertEquals(0, session.materialsRemaining)
        assertFalse(session.scanStructure())
        assertTrue(session.setEnergyConnected(true))
        assertTrue(session.scanStructure())
        assertTrue(session.undo())
        assertEquals(1, session.materialsRemaining)
        assertFalse(session.scanStructure())
        assertTrue(session.redo())
        assertEquals(0, session.materialsRemaining)
        val restored = StellarTrainingSession(rules, limited, session.checkpoint())
        assertEquals(0, restored.materialsRemaining)
        assertTrue(restored.scanStructure())
    }

    @Test
    fun `budget caps the admitted job and depleted layers hold settlement progress`() {
        val finite = scenario.copy(reserve = 10.toBigInteger(), levels = mapOf(StellarOperationalBudget.TECHNOLOGY to 1))
        val session = StellarTrainingSession(rules, finite)
        session.submit(Command.EVOLUTION_ENERGY_BUDGET, true, "", 0)
        assertTrue(session.response(Command.EVOLUTION_ENERGY_BUDGET)!!.successful())
        assertTrue(session.setWorking(true))
        repeat(5) { session.tick() }
        val budget = session.group("evolution")
        assertEquals("budget", budget.getString("limit"))
        assertEquals(1L, budget.getLong("parallel"))
        repeat(30) { session.tick() }
        val depleted = session.group("evolution")
        assertEquals("reserve", depleted.getString("limit"))
        assertEquals(0L, depleted.getLong("parallel"))
        assertEquals(1L, depleted.getLong("batch"))
        assertEquals(depleted.getInt("harvestDuration"), depleted.getInt("progress"))
        val resumed = StellarTrainingSession(rules, finite, session.checkpoint())
        assertEquals(depleted, resumed.group("evolution"))
        repeat(30) { resumed.tick() }
        assertEquals(depleted, resumed.group("evolution"))
    }
}
