package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.google.gson.JsonObject
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.StringTag
import net.minecraft.nbt.Tag
import java.math.BigInteger
import java.util.Locale

internal object StellarEngineeringCertification {
    private const val MAX_CONDITIONS_PER_NODE = 64
    private const val MAX_CUSTOM_CONDITIONS = 1024
    private const val MAX_TEXT_PER_NODE = 8192
    private const val MAX_CUSTOM_TEXT = 32768
    private const val MAX_EXACT_READING_DIGITS = 128
    private const val HISTORY_LIMIT = 4

    enum class Kind {
        RESEARCH, ENGINEERING, MANUFACTURING, STRUCTURE_CERTIFICATION, SYSTEM_CERTIFICATION,
        STAGE_ADVANCEMENT, OPERATION_PERMISSION;

        val engineeringNode get() = this >= STRUCTURE_CERTIFICATION
    }

    enum class State { LOCKED, AVAILABLE, SCANNING, VERIFYING, CERTIFIED, INVALIDATED, FAILED, REVALIDATING }
    enum class Operator { ALL, ANY, AT_LEAST, NOT }

    enum class Metric { FORMED, RESEARCH_STAGE, TECHNOLOGY, NODE, COVERAGE, COMPONENTS, PARALLEL, ENERGY, RESONANCE, POINTS }

    sealed interface Condition {
        fun check(matches: (Threshold) -> Boolean): Boolean
        fun thresholds(): List<Threshold>
    }

    data class Threshold(val metric: Metric, val reference: String, val target: BigInteger,
                         val useRoleMinimum: Boolean = false, val useNetworkSlots: Boolean = false) : Condition {
        override fun check(matches: (Threshold) -> Boolean) = matches(this)
        override fun thresholds() = listOf(this)
    }

    data class Group(val operator: Operator, val conditions: List<Condition>, val minimum: Int = 0) : Condition {
        init {
            require(operator != Operator.NOT || conditions.size == 1)
            require(operator != Operator.AT_LEAST || minimum in 1..conditions.size)
            require(operator != Operator.ANY || conditions.isNotEmpty())
        }

        override fun check(matches: (Threshold) -> Boolean): Boolean = when (operator) {
            Operator.ALL -> conditions.all { it.check(matches) }
            Operator.ANY -> conditions.any { it.check(matches) }
            Operator.AT_LEAST -> conditions.count { it.check(matches) } >= minimum
            Operator.NOT -> !conditions.single().check(matches)
        }

        override fun thresholds() = conditions.flatMap(Condition::thresholds)
    }

    data class Node(val id: String, val kind: Kind, val stage: Int, val tier: Int, val role: StellarStructureTiers.Role?,
                    val unlock: Condition, val condition: Condition) {
        val dependencies = (unlock.thresholds() + condition.thresholds()).filter {
            it.metric == Metric.NODE || it.metric == Metric.TECHNOLOGY
        }.map(Threshold::reference).distinct()
    }

    class Catalog(nodes: List<Node>, private val technologies: Set<String>) {
        val nodes = nodes.associateBy(Node::id)

        init {
            require(this.nodes.size == nodes.size && technologies.intersect(this.nodes.keys).isEmpty()) {
                "Duplicate stellar engineering node"
            }
            val complete = HashSet<String>()
            val path = LinkedHashSet<String>()
            fun visit(node: Node) {
                if (node.id in complete) return
                require(path.add(node.id)) { "Stellar engineering dependency cycle: ${path.joinToString(" -> ")} -> ${node.id}" }
                for (test in node.unlock.thresholds() + node.condition.thresholds()) {
                    when (test.metric) {
                        Metric.NODE -> visit(requireNotNull(this.nodes[test.reference]) {
                            "Unknown stellar engineering node ${test.reference} in ${node.id}"
                        })
                        Metric.TECHNOLOGY -> require(test.reference in technologies) {
                            "Unknown stellar technology ${test.reference} in ${node.id}"
                        }
                        Metric.COMPONENTS, Metric.COVERAGE -> StellarStructureTiers.Role.valueOf(test.reference)
                        else -> Unit
                    }
                }
                path.remove(node.id)
                complete.add(node.id)
            }
            nodes.forEach(::visit)
        }

        fun appendGraph(destination: ListTag) {
            for (node in nodes.values) {
                val tag = CompoundTag()
                tag.putString("id", node.id)
                tag.putString("kind", node.kind.name)
                tag.putInt("stage", node.stage)
                tag.putInt("tier", node.tier)
                node.role?.let { tag.putString("role", it.name.lowercase(Locale.ROOT)) }
                val dependencies = ListTag()
                node.dependencies.forEach { dependencies.add(StringTag.valueOf(it)) }
                tag.put("dependencies", dependencies)
                destination.add(tag)
            }
        }
    }

    data class Inputs(val progress: StellarEvolutionProgress, val structure: StellarStructureTiers,
                      val formed: Boolean, val parallel: Long, val energy: Boolean, val resonance: Boolean)

    class Assessment(private val catalog: Catalog, private val stages: List<StellarEvolutionRules.Stage>,
                     private val input: Inputs) {
        private val solved = HashMap<String, Boolean>()

        fun advanced(node: Node) = input.progress.stage() >= node.stage

        fun unlocked(node: Node) = matches(node, node.unlock)

        fun valid(node: Node): Boolean {
            solved[node.id]?.let { return it }
            val valid = node.kind == Kind.STAGE_ADVANCEMENT && input.progress.stage() >= node.stage ||
                unlocked(node) && matches(node, node.condition)
            solved[node.id] = valid
            return valid
        }

        private fun matches(node: Node, condition: Condition) = condition.check { value(node, it) >= target(it) }

        private fun target(threshold: Threshold): BigInteger = when {
            threshold.useNetworkSlots && threshold.metric == Metric.COMPONENTS ->
                input.structure.networkComponentsNeeded().toBigInteger()
            threshold.useRoleMinimum ->
                input.structure.needed(StellarStructureTiers.Role.valueOf(threshold.reference), 0).toBigInteger()
            else -> threshold.target
        }

        private fun value(node: Node, threshold: Threshold): BigInteger = with(input) {
            when (threshold.metric) {
                Metric.POINTS -> progress.ledger().available()
                Metric.RESEARCH_STAGE -> progress.stage().toBigInteger()
                Metric.TECHNOLOGY -> progress.level(threshold.reference).toBigInteger()
                Metric.NODE -> (if (valid(catalog.nodes.getValue(threshold.reference))) 1 else 0).toBigInteger()
                Metric.FORMED -> (if (formed) 1 else 0).toBigInteger()
                Metric.PARALLEL -> parallel.toBigInteger()
                Metric.ENERGY -> (if (energy) 1 else 0).toBigInteger()
                Metric.RESONANCE -> (if (resonance) 1 else 0).toBigInteger()
                Metric.COMPONENTS, Metric.COVERAGE -> {
                    val role = StellarStructureTiers.Role.valueOf(threshold.reference)
                    if (threshold.metric == Metric.COMPONENTS) structure.total(role).toBigInteger()
                    else if (threshold.useNetworkSlots) structure.networkSlotCoverage().toBigInteger()
                    else structure.coverage(role, node.tier).toBigInteger()
                }
            }
        }

        fun conditions(node: Node): ListTag {
            val rows = ListTag()
            fun write(condition: Condition, depth: Int) {
                val row = CompoundTag()
                row.putInt("depth", depth)
                row.putBoolean("met", matches(node, condition))
                when (condition) {
                    is Group -> {
                        row.putString("group", condition.operator.name.lowercase(Locale.ROOT))
                        row.putInt("minimum", condition.minimum)
                    }
                    is Threshold -> {
                        val current = value(node, condition)
                        val target = target(condition)
                        row.putString("metric", condition.metric.name.lowercase(Locale.ROOT))
                        row.putString("reference", condition.reference)
                        val reading = current.toString()
                        if (reading.length <= MAX_EXACT_READING_DIGITS) row.putString("current", reading)
                        else {
                            row.putString("current", reading.take(8))
                            row.putInt("currentExponent", reading.length - 1)
                        }
                        row.putString("target", target.toString())
                        row.putString("missing", (target - current).max(BigInteger.ZERO).toString())
                    }
                }
                rows.add(row)
                if (condition is Group) condition.conditions.forEach { write(it, depth + 1) }
            }
            for (condition in listOf(node.unlock, node.condition)) {
                if (condition is Group && condition.operator == Operator.ALL)
                    condition.conditions.forEach { write(it, 0) }
                else write(condition, 0)
            }
            return rows
        }

        fun recorded(node: Node, tick: Long, revision: Long, reason: String): CompoundTag = CompoundTag().apply {
            putLong("tick", tick)
            putLong("revision", revision)
            putString("reason", reason)
            putInt("stage", node.stage)
            putInt("tier", node.tier)
            put("conditions", conditions(node))
            if (input.formed) put("roles", StellarEvolutionTerminalData.certifiedRoles(input.structure, stages[node.stage]))
        }
    }

    data class Scan(val node: String, val revision: Long, val began: Long, val revalidate: Boolean)

    fun status(node: Node, assessment: Assessment, history: CompoundTag, scan: Scan?, tick: Long): State {
        if (scan?.node == node.id) return when {
            tick > scan.began -> State.VERIFYING
            scan.revalidate -> State.REVALIDATING
            else -> State.SCANNING
        }
        val valid = assessment.valid(node)
        if (!valid && history.contains("passed")) return State.INVALIDATED
        if (!assessment.unlocked(node)) return State.LOCKED
        if (valid && (history.contains("passed") || node.kind == Kind.OPERATION_PERMISSION ||
                node.kind == Kind.STAGE_ADVANCEMENT && assessment.advanced(node))) return State.CERTIFIED
        if (!valid && history.contains("last")) return State.FAILED
        return State.AVAILABLE
    }

    fun appendRecord(history: CompoundTag, record: CompoundTag, valid: Boolean) {
        history.put("last", record)
        if (valid) history.put("passed", record)
        val recent = history.getList("recent", Tag.TAG_COMPOUND.toInt())
        while (recent.size >= HISTORY_LIMIT) recent.removeAt(0)
        recent.add(record)
        history.put("recent", recent)
    }

    /** The terminal renders receipts and the current conditions separately. */
    @JvmStatic fun historyView(history: CompoundTag): CompoundTag = CompoundTag().apply {
        fun receipt(record: CompoundTag): CompoundTag = CompoundTag().apply {
            putLong("tick", record.getLong("tick"))
            putLong("revision", record.getLong("revision"))
            putString("reason", record.getString("reason").take(32))
        }
        for (key in listOf("last", "passed")) {
            if (history.contains(key, Tag.TAG_COMPOUND.toInt())) put(key, receipt(history.getCompound(key)))
        }
        val latest = history.getList("recent", Tag.TAG_COMPOUND.toInt())
        if (!latest.isEmpty()) put("recent", ListTag().apply {
            for (index in maxOf(0, latest.size - HISTORY_LIMIT) until latest.size) add(receipt(latest.getCompound(index)))
        })
    }

    @JvmStatic fun certificationId(stage: Int) = "certification_$stage"
    fun promotionId(stage: Int) = "advancement_$stage"
    fun permissionId(stage: Int) = "permission_$stage"
    fun roleId(stage: Int, role: StellarStructureTiers.Role) = "cert_${role.name.lowercase(Locale.ROOT)}_$stage"

    private fun all(vararg conditions: Condition) = Group(Operator.ALL, conditions.toList())
    fun test(metric: Metric, target: Int = 1, reference: String = "") = Threshold(metric, reference, target.toBigInteger())

    @JvmStatic fun parse(data: JsonObject, rules: StellarEvolutionRules): Catalog {
        val entries = data.getAsJsonObject("engineering_certifications")
        require(entries.size() <= 64) { "Too many additional stellar engineering certifications" }
        var customConditions = 0
        var customText = 0
        val custom = entries.entrySet().map { (id, value) ->
            require(id.matches(Regex("[a-z][a-z0-9_]{0,63}")))
            val json = value.asJsonObject
            var nodeConditions = 0
            var nodeText = 0
            fun condition(expression: JsonObject, depth: Int): Condition {
                require(depth <= 8) { "Engineering certification condition is too deeply nested" }
                require(++nodeConditions <= MAX_CONDITIONS_PER_NODE && ++customConditions <= MAX_CUSTOM_CONDITIONS) {
                    "Too many engineering certification conditions at $id"
                }
                if (expression.has("operator")) {
                    val children = expression.getAsJsonArray("conditions")
                    require(children.size() in 1..16)
                    val operator = Operator.valueOf(expression.get("operator").asString.uppercase(Locale.ROOT))
                    val minimum = expression.get("minimum")?.asBigDecimal?.intValueExact() ?: 0
                    return Group(operator, children.map { condition(it.asJsonObject, depth + 1) }, minimum)
                }
                val metric = Metric.valueOf(expression.get("metric").asString.uppercase(Locale.ROOT))
                val reference = expression.get("reference")?.asString.orEmpty()
                val target = expression.get("target")?.asString ?: "1"
                require(reference.length <= 64 && target.length <= MAX_TEXT_PER_NODE) {
                    "Engineering certification field exceeds its budget at $id"
                }
                nodeText += reference.length + target.length
                customText += reference.length + target.length
                require(nodeText <= MAX_TEXT_PER_NODE && customText <= MAX_CUSTOM_TEXT) {
                    "Engineering certification text exceeds its budget at $id"
                }
                return Threshold(metric, reference, StellarEvolutionSavedData.parseAmount(target))
            }
            val stage = json.get("stage").asBigDecimal.intValueExact()
            require(stage in rules.stages().indices)
            val tier = json.get("tier")?.asBigDecimal?.intValueExact() ?: rules.stages()[stage].tier()
            require(tier in 1..4)
            val kind = Kind.valueOf(json.get("kind").asString.uppercase(Locale.ROOT))
            require(kind == Kind.STRUCTURE_CERTIFICATION || kind == Kind.SYSTEM_CERTIFICATION)
            Node(id, kind, stage, tier, null, json.getAsJsonObject("unlock")?.let { condition(it, 0) } ?: all(),
                condition(json.getAsJsonObject("condition"), 0))
        }
        return generate(rules.stages(), rules.technologies(), custom)
    }

    @JvmStatic fun generate(stages: List<StellarEvolutionRules.Stage>, technologies: Map<String, StellarEvolutionRules.Technology>,
                           custom: List<Node>): Catalog {
        val nodes = buildList {
            add(Node("cert_foundation", Kind.STRUCTURE_CERTIFICATION, 0, 1, null, all(), test(Metric.FORMED)))
            add(Node("cert_power", Kind.SYSTEM_CERTIFICATION, 0, 1, null,
                test(Metric.NODE, reference = "cert_foundation"), test(Metric.ENERGY)))
            add(Node("cert_resonance", Kind.SYSTEM_CERTIFICATION, 0, 1, null,
                test(Metric.NODE, reference = "cert_foundation"), test(Metric.RESONANCE)))
            add(Node("cert_parallel", Kind.SYSTEM_CERTIFICATION, 0, 1, null,
                test(Metric.NODE, reference = "cert_foundation"), test(Metric.PARALLEL)))
            for ((stage, gate) in stages.withIndex()) {
                val unlock = if (stage == 0) all() else Group(Operator.ANY, listOf(test(Metric.RESEARCH_STAGE, stage),
                    all(test(Metric.RESEARCH_STAGE, stage - 1), test(Metric.TECHNOLOGY, reference = gate.prerequisite()))))
                for (role in StellarStructureTiers.Role.entries) {
                    val network = role == StellarStructureTiers.Role.NETWORK
                    add(Node(roleId(stage, role), Kind.STRUCTURE_CERTIFICATION, stage, gate.tier(), role, unlock,
                        all(test(Metric.NODE, reference = "cert_foundation"),
                            test(Metric.COMPONENTS, reference = role.name).copy(useRoleMinimum = true, useNetworkSlots = network),
                            test(Metric.COVERAGE, gate.coverage(), role.name).copy(useNetworkSlots = network))))
                }
                add(Node(certificationId(stage), Kind.SYSTEM_CERTIFICATION, stage, gate.tier(), null, unlock,
                    Group(Operator.ALL, StellarStructureTiers.Role.entries.map { test(Metric.NODE, reference = roleId(stage, it)) })))
                if (stage > 0) add(Node(promotionId(stage), Kind.STAGE_ADVANCEMENT, stage, gate.tier(), null, unlock,
                    Group(Operator.ALL, listOf(test(Metric.NODE, reference = certificationId(stage)),
                        Threshold(Metric.POINTS, "", gate.cost())) + technologies[gate.prerequisite()]?.prerequisites().orEmpty()
                        .map { test(Metric.TECHNOLOGY, reference = it) })))
                add(Node(permissionId(stage), Kind.OPERATION_PERMISSION, stage, gate.tier(), null,
                    if (stage == 0) test(Metric.RESEARCH_STAGE, 0) else test(Metric.NODE, reference = promotionId(stage)),
                    all(test(Metric.RESEARCH_STAGE, stage), test(Metric.NODE, reference = certificationId(stage)))))
            }
            addAll(custom)
        }
        return Catalog(nodes, technologies.keys)
    }

    @JvmStatic fun physical(structure: StellarStructureTiers, gate: StellarEvolutionRules.Stage): Boolean =
        StellarStructureTiers.Role.entries.all { structure.missing(it, gate) == 0 }
}
