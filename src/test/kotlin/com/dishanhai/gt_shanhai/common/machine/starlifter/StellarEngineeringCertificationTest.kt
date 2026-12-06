package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarEngineeringCertification.State
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.math.BigInteger

class StellarEngineeringCertificationTest {
    private val rules = javaClass.getResourceAsStream("/data/gt_shanhai/star_lifter/evolution.json")!!.reader().use {
        StellarEvolutionConfig.parse(JsonParser.parseReader(it).asJsonObject)
    }

    @Test
    fun `custom conditions share a node budget and receipt views omit old payloads`() {
        fun rule(condition: JsonObject): JsonObject = JsonObject().apply {
            add("engineering_certifications", JsonObject().apply {
                add("custom_test", JsonObject().apply {
                    addProperty("kind", "SYSTEM_CERTIFICATION")
                    addProperty("stage", 0)
                    add("condition", condition)
                })
            })
        }
        fun all(vararg children: JsonObject) = JsonObject().apply {
            addProperty("operator", "ALL")
            add("conditions", JsonArray().apply { children.forEach { add(it) } })
        }
        val threshold = JsonObject().apply { addProperty("metric", "POINTS") }
        val group = all(*Array(15) { threshold })
        val atLimit = all(group, group, group, all(*Array(14) { threshold }))
        assertNotNull(StellarEngineeringCertification.parse(rule(atLimit), rules).nodes["custom_test"])
        assertThrows(IllegalArgumentException::class.java) {
            StellarEngineeringCertification.parse(rule(all(group, group, group, group)), rules)
        }
        val longTarget = threshold.deepCopy().apply { addProperty("target", "1".repeat(3000)) }
        assertThrows(IllegalArgumentException::class.java) {
            StellarEngineeringCertification.parse(rule(all(longTarget, longTarget, longTarget)), rules)
        }

        val history = CompoundTag()
        val node = rules.engineering().nodes.getValue("certification_0")
        val assessment = assess(progress(0), structure(1))
        repeat(5) { StellarEngineeringCertification.appendRecord(history, assessment.recorded(node, it.toLong(), 4, "passed"), true) }
        val projected = StellarEngineeringCertification.historyView(history)
        assertTrue(history.getCompound("passed").contains("conditions"))
        assertFalse(projected.getCompound("passed").contains("conditions"))
        assertEquals(4L, projected.getCompound("passed").getLong("tick"))
        assertEquals(4, projected.getList("recent", Tag.TAG_COMPOUND.toInt()).size)
    }

    @Test
    fun `stage protocol and every physical role must pass before promotion`() {
        val required = rules.stages().indexOfFirst { it.tier() == 2 }
        val gate = rules.stages()[required]
        val integrated = rules.engineering().nodes.getValue("certification_$required")
        val qualified = structure(gate.tier())
        val dependencies = rules.technologies().getValue(gate.prerequisite()).prerequisites()
        val withProtocol = progress(required - 1, *(dependencies + gate.prerequisite()).toTypedArray())
        val missingProtocol = progress(required - 1)
        val incomplete = structure(gate.tier(), StellarStructureTiers.Role.COMPUTE)
        assertFalse(assess(missingProtocol, qualified).unlocked(integrated))
        assertTrue(assess(withProtocol, incomplete).unlocked(integrated))
        assertFalse(assess(withProtocol, incomplete).valid(integrated))
        assertFalse(withProtocol.promote(rules, incomplete, withProtocol.revision()))
        assertTrue(assess(withProtocol, qualified).valid(integrated))
        assertTrue(withProtocol.promote(rules, qualified, withProtocol.revision()))
        assertEquals(required, withProtocol.operatingStage(rules, qualified))
        assertTrue(withProtocol.operatingStage(rules, incomplete) < required)
        assertEquals(required, withProtocol.stage())
        assertEquals(1, withProtocol.level(gate.prerequisite()))
    }

    @Test
    fun `network hatches contribute to coverage but not components or capacity`() {
        val network = StellarStructureTiers.Role.NETWORK
        val built = StellarStructureTiers().apply {
            repeat(StarLifterStructure.templateCount('K') - 1) { markNetworkHatch() }
            add(network, 1)
            for (role in StellarStructureTiers.Role.entries) if (role != network) add(role, 1)
        }
        val fifty = rules.stages().first { it.tier() == 2 }
        val project = StellarModernizationProject(4, fifty.tier(), fifty.coverage(), null, 0,
            StellarModernizationProject.State.ACTIVE)
        assertEquals(1, built.total(network))
        assertEquals(1, built.qualified(network, 1))
        assertEquals(100, built.coverage(network, 1))
        assertEquals(1, built.needed(network, 50))
        assertEquals(0, built.upgradeMaterials(network, fifty).sum())
        assertEquals(BigInteger.valueOf(rules.tiers()[0]), built.capacity(network, 2, rules.tiers()))

        val atFifty = built.upgraded(fifty.tier(), fifty.coverage())
        assertTrue(atFifty.certifies(fifty))
        assertTrue(project.isComplete(atFifty, fifty))

        val seventyFive = rules.stages().first { it.coverage() == 75 }
        val atSeventyFive = built.upgraded(seventyFive.tier(), seventyFive.coverage())
        assertEquals(100, atSeventyFive.networkSlotCoverage())
        assertEquals(0, atSeventyFive.missing(network, seventyFive))
        assertTrue(atSeventyFive.certifies(seventyFive))

        for (coverage in listOf(90, 100)) {
            val gate = rules.stages().first { it.coverage() == coverage }
            assertEquals(0, built.missing(network, gate))
            assertArrayEquals(intArrayOf(0, 0, 0), built.upgradeMaterials(network, gate))
            val upgraded = built.upgraded(gate.tier(), gate.coverage())
            assertEquals(100, upgraded.networkSlotCoverage())
            assertTrue(upgraded.certifies(gate))
        }

        val allHatches = StellarStructureTiers().apply {
            repeat(StarLifterStructure.templateCount('K')) { markNetworkHatch() }
        }
        assertEquals(0, allHatches.needed(network, 0))
        assertEquals(100, allHatches.networkSlotCoverage())
        assertEquals(BigInteger.ZERO, allHatches.capacity(network, 4, rules.tiers()))

        val tierFour = rules.stages().first { it.coverage() == 90 }
        val allHatchStructure = StellarStructureTiers().apply {
            repeat(StarLifterStructure.templateCount('K')) { markNetworkHatch() }
            for (role in StellarStructureTiers.Role.entries) if (role != network) add(role, 4)
        }
        val mixedStructure = StellarStructureTiers().apply {
            repeat(StarLifterStructure.templateCount('K') - 1) { markNetworkHatch() }
            add(network, 1)
            for (role in StellarStructureTiers.Role.entries) if (role != network) add(role, 4)
        }
        assertTrue(allHatchStructure.certifies(tierFour))
        assertTrue(mixedStructure.certifies(tierFour))
        assertEquals(allHatchStructure.networkSlotCoverage(), mixedStructure.networkSlotCoverage())
        assertNotEquals(allHatchStructure.capacity(network, 4, rules.tiers()),
            mixedStructure.capacity(network, 4, rules.tiers()))

        val customCoverage = JsonParser.parseString("""
            {"engineering_certifications":{"network_tier_check":{"kind":"SYSTEM_CERTIFICATION","stage":12,
              "tier":4,"condition":{"metric":"COVERAGE","reference":"NETWORK","target":100}}}}
        """).asJsonObject
        val customNode = StellarEngineeringCertification.parse(customCoverage, rules).nodes.getValue("network_tier_check")
        val customAssessment = StellarEngineeringCertification.Assessment(
            StellarEngineeringCertification.parse(customCoverage, rules), rules.stages(),
            StellarEngineeringCertification.Inputs(progress(0), mixedStructure, true, 0, false, false))
        assertFalse(customAssessment.valid(customNode))
    }

    @Test
    fun `five compatible hatches leave one required network slot empty`() {
        val required = rules.stages().indexOfFirst { it.tier() == 2 }
        val gate = rules.stages()[required]
        val network = StellarStructureTiers.Role.NETWORK
        val built = StellarStructureTiers().apply {
            repeat(StarLifterStructure.templateCount('K') - 1) { markNetworkHatch() }
            for (role in StellarStructureTiers.Role.entries) if (role != network) add(role, gate.tier())
        }
        assertFalse(built.certifies(gate))
        assertEquals(1, built.missing(network, gate))
        assertEquals(1, built.needed(network, 0))
        assertEquals(BigInteger.ZERO, built.capacity(network, gate.tier(), rules.tiers()))
    }

    @Test
    fun `certification reports dedicated network count separately from hatch coverage`() {
        val required = rules.stages().indexOfFirst { it.tier() == 2 }
        val gate = rules.stages()[required]
        val network = StellarStructureTiers.Role.NETWORK
        val built = StellarStructureTiers().apply {
            repeat(StarLifterStructure.templateCount('K') - 1) { markNetworkHatch() }
            add(network, 1)
            for (role in StellarStructureTiers.Role.entries) if (role != network) add(role, 1)
        }
        val project = StellarModernizationProject(required, gate.tier(), gate.coverage(), null, 0,
            StellarModernizationProject.State.ACTIVE)
        assertFalse(project.isComplete(built, gate))
        assertTrue(project.copy(role = network).isComplete(built, gate))

        val upgraded = built.upgraded(gate.tier(), gate.coverage())
        assertTrue(project.isComplete(upgraded, gate))
        val dependencies = rules.technologies().getValue(gate.prerequisite()).prerequisites()
        val withProtocol = progress(required - 1, *(dependencies + gate.prerequisite()).toTypedArray())
        val assessment = assess(withProtocol, upgraded)
        val node = rules.engineering().nodes.getValue("certification_$required")
        assertTrue(assessment.valid(node))
        assertFalse(assess(withProtocol, upgraded, formed = false).valid(node))
        val networkNode = rules.engineering().nodes.getValue(StellarEngineeringCertification.roleId(required, network))
        val conditions = assessment.conditions(networkNode).filterIsInstance<CompoundTag>()
        val components = conditions.first { it.getString("metric") == "components" }
        assertTrue(components.getBoolean("met"))
        assertEquals("1", components.getString("current"))
        assertEquals("1", components.getString("target"))
        val coverage = conditions.first { it.getString("metric") == "coverage" }
        assertTrue(coverage.getBoolean("met"))
        assertEquals("100", coverage.getString("current"))
        val receipt = StellarEvolutionTerminalData.certifiedRoles(upgraded, gate).filterIsInstance<CompoundTag>()
            .first { it.getString("role") == "network" }
        assertEquals(1, receipt.getInt("qualified"))
        assertEquals(1, receipt.getInt("needed"))
        assertTrue(withProtocol.promote(rules, upgraded, withProtocol.revision()))
        assertEquals(required, withProtocol.operatingStage(rules, upgraded))
    }

    @Test
    fun `certification history survives damage and revalidation with saved project modes`() {
        val node = rules.engineering().nodes.getValue("certification_0")
        val history = CompoundTag()
        val formed = assess(progress(0), structure(1))
        val damaged = assess(progress(0), StellarStructureTiers(), false)
        assertEquals(State.AVAILABLE, StellarEngineeringCertification.status(node, formed, history, null, 0))
        val scan = StellarEngineeringCertification.Scan(node.id, 7, 10, false)
        assertEquals(State.SCANNING, StellarEngineeringCertification.status(node, formed, history, scan, 10))
        assertEquals(State.VERIFYING, StellarEngineeringCertification.status(node, formed, history, scan, 11))
        StellarEngineeringCertification.appendRecord(history, formed.recorded(node, 22, 7, "passed"), true)
        val restored = history.copy()
        assertEquals(State.CERTIFIED, StellarEngineeringCertification.status(node, formed, restored, null, 22))
        assertEquals(State.INVALIDATED, StellarEngineeringCertification.status(node, damaged, restored, null, 23))
        StellarEngineeringCertification.appendRecord(restored, damaged.recorded(node, 36, 8, "stale"), false)
        assertEquals(22L, restored.getCompound("passed").getLong("tick"))
        assertEquals("stale", restored.getCompound("last").getString("reason"))
        assertEquals(State.CERTIFIED, StellarEngineeringCertification.status(node, formed, restored, null, 38))
        val project = StellarModernizationProject(2, 2, 50, null, 6, StellarModernizationProject.State.PAUSED, true)
        assertEquals(project, StellarModernizationProject.load(project.save()))
        assertFalse(StellarModernizationProject.load(project.save().apply { remove("UseAe") }).useAe)
    }

    @Test
    fun `the same catalogue supports compound sensor and dependency conditions`() {
        val data = JsonParser.parseString("""
            {"engineering_certifications":{"test_cert":{"kind":"SYSTEM_CERTIFICATION","stage":0,
              "condition":{"operator":"ALL","conditions":[
                {"metric":"NODE","reference":"cert_foundation"},
                {"operator":"AT_LEAST","minimum":2,"conditions":[
                  {"metric":"ENERGY"},{"metric":"PARALLEL","target":4},
                  {"operator":"NOT","conditions":[{"metric":"RESONANCE"}]}]},
                {"operator":"ANY","conditions":[{"metric":"ENERGY"},{"metric":"PARALLEL","target":8}]}
              ]}}}}
        """).asJsonObject
        val catalog = StellarEngineeringCertification.parse(data, rules)
        val node = catalog.nodes.getValue("test_cert")
        val inputs = StellarEngineeringCertification.Inputs(progress(0), structure(1), true, 4, true, false)
        val assessment = StellarEngineeringCertification.Assessment(catalog, rules.stages(), inputs)
        assertTrue(assessment.valid(node))
        assertFalse(StellarEngineeringCertification.Assessment(catalog, rules.stages(),
            inputs.copy(energy = false, resonance = true)).valid(node))
        val energy = assessment.conditions(node).filterIsInstance<CompoundTag>().first { it.getString("metric") == "energy" }
        assertEquals("1", energy.getString("current"))
        val entry = data.getAsJsonObject("engineering_certifications").getAsJsonObject("test_cert")
        for (reference in listOf("missing_node", "test_cert")) {
            entry.add("condition", JsonParser.parseString("""{"metric":"NODE","reference":"$reference"}"""))
            assertThrows(IllegalArgumentException::class.java) { StellarEngineeringCertification.parse(data, rules) }
        }
    }

    @Test
    fun `published graph includes native types and valid references`() {
        val graph = StellarEvolutionTerminalData.graph(rules)
        val nodes = graph.getList("nodes", Tag.TAG_COMPOUND.toInt()).filterIsInstance<CompoundTag>()
        assertEquals(rules.technologies().size + rules.engineering().nodes.size, nodes.size)
        assertEquals(StellarEngineeringCertification.Kind.entries.map { it.name }.toSet(), nodes.map { it.getString("kind") }.toSet())
        val ids = nodes.map { it.getString("id") }.toSet()
        assertTrue(nodes.all { node -> node.getList("dependencies", Tag.TAG_STRING.toInt()).all { it.asString in ids } })
        assertFalse(nodes.first { it.getString("id") == "certification_0" }.contains("base"))
    }

    @Test
    fun `focused view keeps the promotion spine and direct local engineering links`() {
        val graph = StellarResearchGraph(StellarEvolutionTerminalData.graph(rules)).project(StellarResearchGraph.View.ENGINEERING)
        val focused = graph.focusEdges("certification_14", 14)
        assertTrue(focused.any { it.from.id == "cert_compute_14" && it.to.id == "certification_14" })
        assertTrue(focused.none { it.from.id == "cert_foundation" && it.to.id != "certification_14" })
        val guide = mutableListOf<StellarResearchGraph.Edge>()
        graph.visibleGuidedEdges(graph.bounds, guide, focused)
        assertTrue(guide.any { it.from.id == "certification_14" && it.to.id == "advancement_14" })
        assertTrue(guide.none { it.from.id == "cert_foundation" && it.to.id == "cert_compute_14" })
        assertTrue(guide.size < graph.allEdges().size / 3)
        val foundation = graph.focusEdges("cert_foundation", 14)
        assertTrue(foundation.size <= 12)
        assertTrue(foundation.count { it.to.stage == 14 } >= 8)
        val stellar = graph.project(StellarResearchGraph.View.STELLAR)
        val distant = stellar.focusEdges("fabrication_2", 4, true)
        assertTrue(distant.size <= 4)
        stellar.visibleGuidedEdges(stellar.bounds, guide, distant)
        assertTrue(guide.all { it.promotion || it in distant })
    }

    private fun assess(progress: StellarEvolutionProgress, structure: StellarStructureTiers, formed: Boolean = true) =
        StellarEngineeringCertification.Assessment(rules.engineering(), rules.stages(),
            StellarEngineeringCertification.Inputs(progress, structure, formed, 0, false, false))

    private fun structure(tier: Int, deficient: StellarStructureTiers.Role? = null): StellarStructureTiers {
        val result = StellarStructureTiers()
        for (role in StellarStructureTiers.Role.entries) {
            val componentTier = if (role == deficient) tier - 1 else tier
            val count = if (role == StellarStructureTiers.Role.NETWORK) StarLifterStructure.templateCount('K') else 1
            repeat(count) { result.add(role, componentTier) }
        }
        return result
    }

    private fun progress(stage: Int, vararg technologies: String) = StellarEvolutionProgress(
        StellarResearchLedger(BigInteger.TEN.pow(50), BigInteger.ZERO, BigInteger.ZERO),
        stage, technologies.associateWith { 1 }, 0)
}
