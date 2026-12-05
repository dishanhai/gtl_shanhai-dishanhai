package com.dishanhai.gt_shanhai.common.machine.starlifter

import appeng.api.stacks.AEFluidKey
import com.google.gson.JsonParser
import com.gregtechceu.gtceu.api.recipe.GTRecipe
import net.minecraft.Util
import net.minecraft.core.BlockPos
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.StringTag
import net.minecraft.nbt.Tag
import net.minecraft.world.item.crafting.RecipeManager
import java.math.BigInteger
import java.util.EnumMap
import java.util.Locale
import java.util.UUID
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalSync.Command
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalSync.Response
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTrainingEvent.Type

/** An isolated, client-driven engineering exercise. No site, machine, menu, world or player inventory is owned. */
internal class StellarTrainingSession private constructor(
    val rules: StellarEvolutionRules,
    val scenario: StellarTrainingScenario,
    checkpoint: CompoundTag?,
    private val harvest: StellarHarvestRecipe?
) {
    constructor(rules: StellarEvolutionRules, scenario: StellarTrainingScenario,
                checkpoint: CompoundTag? = null, recipes: RecipeManager? = null) :
        this(rules, scenario, checkpoint, harvest(recipes))

    private val saved = checkpoint?.takeIf {
        it.getInt("version") == VERSION && it.getString("scenario") == scenario.id && it.getLong("seed") == scenario.seed
    }
    val id: UUID = saved?.takeIf { it.hasUUID("instance") }?.getUUID("instance") ?: UUID.randomUUID()
    val structure = StellarTrainingStructure(scenario.tier, scenario.materials)
    private val emptyStructure = StellarStructureTiers()
    private val progress = createProgress(saved)
    private val reserve = StellarReserve(scenario.reserve, rules.depths()).let { initial ->
        if (saved == null) initial else StellarReserve(initial.originalLayers(), amounts(saved, "layers"))
    }
    val layers: List<BigInteger> get() = reserve.remainingLayers()
    val points: BigInteger get() = progress.ledger().available()
    val stage: Int get() = progress.stage()
    val operatingStage: Int get() = configuration().stage
    val theoreticalParallel: Long get() = configuration().parallel
    val remaining: BigInteger get() = reserve.remaining()
    val originalReserve: BigInteger get() = reserve.original()
    val output: BigInteger get() = outputAmount
    val researchLevels: Map<String, Int> get() = progress.technologies()
    val materialsRemaining: Int get() = structure.materialsRemaining
    val diagnosticsClear: Boolean get() = !structure.hasFaults && energyConnected && resonant

    var parallelLimit = saved?.getLong("parallelLimit")?.takeIf { it > 0 } ?: scenario.parallelLimit
        private set
    var working = saved?.getBoolean("working") ?: false
        private set
    var energyConnected = saved?.getBoolean("energy") ?: true
        private set
    var resonant = saved?.getBoolean("resonance") ?: true
        private set
    var lastBatch: StellarBatchLedger.Result? = saved?.getCompound("lastBatch")?.let { data ->
        StellarBatchLedger.Limit.entries.firstOrNull { it.name == data.getString("limit") }?.let { limit ->
            StellarBatchLedger.Result(data.getLong("parallel"), limit, amount(data, "research"), amount(data, "extracted"))
        }
    }
        private set
    var onEvent: (StellarTrainingEvent) -> Unit = {}
    var authorize: (Type) -> Boolean = { true }
    var checkpointRevision = 0L
        private set
    private var tick = saved?.getLong("tick") ?: 0L
    private var observation = StarLifterVisualState.IDLE
    private var experimentTime = saved?.getLong("experimentTime") ?: 0L
    private var batchSequence = saved?.getLong("batch") ?: 0L
    private var lastLimit = saved?.getString("lastLimit")?.takeIf(String::isNotEmpty) ?: "request"
    private var work = saved?.getInt("work") ?: 0
    private var outputAmount = saved?.let { amount(it, "outputs") } ?: BigInteger.ZERO
    private var energyBudget = saved?.let { amount(it, "budget") } ?: BigInteger.ZERO
    private val certificateHistory = saved?.getCompound("certificates")?.copy() ?: CompoundTag()
    private val certStates = mutableMapOf<String, Boolean>()
    private var scan: StellarEngineeringCertification.Scan? = null
    private var selectedNode = ""
    private var detailed = false
    private var evaluation: StellarEngineeringCertification.Assessment? = null
    private val responses = EnumMap<Command, Response>(Command::class.java)
    private var sequence = 0
    private val graph by lazy { StellarEvolutionTerminalData.graph(rules) }
    private val groups = mutableMapOf<String, CompoundTag>()
    private var workingRecipe: HarvestPlan? = null
    private val tasks = saved?.getCompound("tasks")?.copy() ?: CompoundTag()
    private val experiments = saved?.let { StellarExperimentBook.load(it.getCompound("experiments")) }
        ?: StellarExperimentBook()

    private data class HarvestPlan(
        val revision: Long, val structureRevision: Long, val stage: Int, val parallel: Long,
        val duration: Int, val recipe: StellarBatchLedger.Recipe<Any>, val outputCapacity: BigInteger
    )

    init {
        require(scenario.initialStage in 0..scenario.targetStage && scenario.targetStage in rules.stages().indices)
        require(scenario.points.signum() >= 0 && scenario.reserve.signum() > 0)
        require(scenario.faults in 0..64)
        require(scenario.parallelLimit > 0)
        require(scenario.levels.all { (id, level) -> level in 1..64 && id in rules.technologies() })
        if (saved == null) {
            val types = injectedTypes(scenario)
            val initialCertifications = if (StellarTrainingFault.CERTIFICATION in types)
                scenario.certifications + "cert_foundation" else scenario.certifications
            for (certificate in initialCertifications) {
                val node = rules.engineering().nodes.getValue(certificate)
                val assessment = assessment()
                require(assessment.valid(node))
                record(node, assessment, "passed", true, -20)
            }
            val physical = types.filterNot { it == StellarTrainingFault.ENERGY || it == StellarTrainingFault.RESONANCE }
            val seeded = structure.seedFaults(scenario.seed, physical.size, physical)
            require(seeded.size == physical.size && scenario.materials >= seeded.size)
            structure.inject(seeded)
            energyConnected = StellarTrainingFault.ENERGY !in types
            resonant = StellarTrainingFault.RESONANCE !in types
            evaluation = null
        } else {
            structure.restore(saved.getCompound("blocks"))
            structure.restorePaid(saved.getLongArray("paid"))
            structure.restoreHistory(saved.getCompound("edits"))
        }
        refreshCertifications(emit = false)
    }

    fun group(key: String): CompoundTag = when (key) {
        "evolutionGraph" -> graph
        "evolution" -> groups.getOrPut(key, ::summary)
        "evolutionResearch" -> groups.getOrPut(key) {
            StellarEvolutionTerminalData.research(progress).apply {
                put("tasks", rules.tasks().snapshot(rules, progress, effectiveStructure(), tasks, experiments))
            }
        }
        "evolutionEngineering" -> groups.getOrPut(key, ::engineering)
        "evolutionCertification" -> groups.getOrPut(key, ::certifications)
        "evolutionComparison" -> groups.getOrPut(key) {
            StellarEvolutionTerminalData.comparison(rules, progress, effectiveStructure(), harvest, selectedNode, detailed)
        }
        "evolutionCeremonies" -> groups.getOrPut(key) { CompoundTag().apply { put("promotions", progress.promotions()) } }
        "evolutionExperiments" -> groups.getOrPut(key) { experiments.snapshot() }
        "status" -> groups.getOrPut(key) {
            CompoundTag().apply {
                putBoolean("formed", structure.formed)
                putBoolean("work", working)
                putBoolean("energy", energyConnected)
                putBoolean("resonance", resonant)
                putBoolean("canControl", true)
                putString("state", when {
                    !structure.formed -> "unformed"
                    working -> "working"
                    else -> "standby"
                })
                merge(observation().save())
            }
        }
        "reserve" -> groups.getOrPut(key) { CompoundTag().apply { putString("remaining", remaining.toString()) } }
        else -> CompoundTag()
    }

    fun observationTick(): Double = tick.toDouble()

    fun observation(): StarLifterVisualState {
        val state = group("evolution")
        val phase = when {
            remaining.signum() == 0 -> StarLifterVisualState.Mode.DEPLETED
            !diagnosticsClear -> StarLifterVisualState.Mode.FAULT
            working && state.getInt("progress") > 0 -> StarLifterVisualState.Mode.RUNNING
            else -> StarLifterVisualState.Mode.IDLE
        }
        val extracting = phase.extracting()
        val duration = state.getInt("harvestDuration")
        val reserve = state.getInt("starReservePermille") * StarLifterVisualState.FULL_RESERVE / 1000
        observation = observation.update(phase, tick, resonant, reserve, if (extracting) 8 else 0,
            if (energyConnected) StarLifterVisualState.TELEMETRY_LEVELS else 0,
            StarLifterVisualState.telemetryLevel(state.getInt("progress").toLong(), duration.toLong()),
            state.getInt("operatingTier").coerceIn(1, 4))
        return observation
    }

    fun inspectNode(node: String, detailed: Boolean = false) {
        if (selectedNode == node && this.detailed == detailed) return
        selectedNode = node
        this.detailed = detailed
        groups.remove("evolutionCertification")
        groups.remove("evolutionComparison")
    }

    fun response(command: Command): Response? = responses[command]

    /** Matches the formal workspace's submit/acknowledgement contract, with local-only commands. */
    fun submit(command: Command, priority: Boolean, id: String, amount: Int, position: Long = 0): Boolean {
        if (responses[command]?.pending() == true) return false
        val applied = when (command) {
            Command.WORK -> setWorking(priority)
            Command.EVOLUTION_RESEARCH -> research(id, amount)
            Command.EVOLUTION_QUEUE -> queue(id, amount, priority)
            Command.EVOLUTION_QUEUE_PAUSE -> progress.setQueuePaused(priority, progress.revision()).also { if (it) updated() }
            Command.EVOLUTION_PROMOTE -> promote()
            Command.EVOLUTION_CERTIFY -> requestCertification(id)
            Command.EVOLUTION_UPGRADE -> {
                val pos = BlockPos.of(position)
                val actual = structure.actual(pos)
                actual != null && amount in 1 until StellarReserve.DEPTHS && actual.tier == amount &&
                    rules.stages().getOrNull(operatingStage)?.tier()?.let { it >= amount } == true &&
                    progress.level("fabrication_" + (amount + 1)) > 0 &&
                    replace(listOf(pos), actual.symbol, amount + 1)
            }
            Command.EVOLUTION_ENERGY_BUDGET -> setBudget(if (priority) configuration().recipe.energy() else BigInteger.ZERO)
            Command.EVOLUTION_EXPERIMENT -> changeExperiment(id, amount)
            else -> false
        }
        val message = when {
            applied && command == Command.EVOLUTION_CERTIFY -> "action.pending"
            applied -> "action.applied"
            command == Command.EVOLUTION_RESEARCH -> StarLifterTerminalSync.researchRejection(
                progress, rules, effectiveStructure(), id, progress.revision(), experiments
            )
            else -> "action.rejected"
        }
        responses[command] = Response(command, ++sequence, message, Util.getMillis())
        if (!applied) event(Type.FAILURE, message)
        return true
    }

    fun setWorking(value: Boolean): Boolean {
        val type = if (value) Type.START else Type.STOP
        if (!permit(type)) return false
        if (value == working || value && (!structure.formed || operatingStage < 0)) return false
        working = value
        if (!value) experiments.interrupt()
        updated()
        event(type)
        return true
    }

    fun setParallelLimit(limit: Long): Boolean {
        if (!permit(Type.PARALLEL_CHANGED)) return false
        if (limit <= 0 || limit == parallelLimit) return false
        parallelLimit = limit
        updated()
        event(Type.PARALLEL_CHANGED, limit.toString(), limit)
        return true
    }

    fun setComputeTier(tier: Int): Boolean {
        if (!permit(Type.PARALLEL_CHANGED)) return false
        val bay = structure.componentSite('J') ?: return false
        if (!place(listOf(bay), 'J', tier)) return false
        event(Type.PARALLEL_CHANGED, "compute_$tier", tier.toLong())
        return true
    }

    fun setEnergyConnected(value: Boolean): Boolean {
        if (!permit(Type.BLOCK_REPLACED)) return false
        if (energyConnected == value) return false
        val prior = diagnosticsClear
        energyConnected = value
        if (!value) experiments.interrupt()
        updated()
        emitRepair(prior)
        return true
    }

    fun setResonance(value: Boolean): Boolean {
        if (!permit(Type.BLOCK_REPLACED)) return false
        if (resonant == value) return false
        val prior = diagnosticsClear
        resonant = value
        updated()
        emitRepair(prior)
        return true
    }

    private fun setBudget(value: BigInteger): Boolean {
        val operating = operatingStage
        if (!StellarEvolutionRuntime.applies(rules, progress, operating, StellarOperationalBudget.TECHNOLOGY) ||
            energyBudget == value) return false
        energyBudget = value
        updated()
        return true
    }

    private fun changeExperiment(id: String, action: Int): Boolean {
        val result = when (StellarExperimentBook.Action.entries.getOrNull(action)) {
            StellarExperimentBook.Action.START -> StellarExperimentBook.Protocol.fromId(id)?.let {
                StellarEvolutionRuntime.applies(rules, progress, operatingStage, it.technology) &&
                    experiments.start(it, StellarHarvestRecipe.ID.toString())
            } ?: false
            StellarExperimentBook.Action.PAUSE -> experiments.pause()
            StellarExperimentBook.Action.RESUME -> experiments.resume()
            StellarExperimentBook.Action.CANCEL -> experiments.cancel()
            null -> false
        }
        groups.remove("evolutionExperiments")
        if (result) checkpointRevision++
        return result
    }

    fun scanStructure(): Boolean {
        if (!permit(Type.SCANNED)) return false
        val clear = diagnosticsClear
        event(Type.SCANNED, if (clear) "clear" else "fault")
        return clear
    }

    fun invalidateStructure(): Boolean {
        val fault = structure.seedFaults(scenario.seed + structure.revision, 1)
        if (fault.isEmpty()) return false
        structure.inject(fault)
        updated()
        return true
    }

    fun replace(positions: Collection<BlockPos>, symbol: Char, tier: Int): Boolean =
        permit(Type.BLOCK_REPLACED) && place(positions, symbol, tier)

    private fun place(positions: Collection<BlockPos>, symbol: Char, tier: Int): Boolean {
        val wasClear = diagnosticsClear
        val result = structure.replace(positions, if (symbol.code == 0) null else StellarTrainingStructure.Part(symbol, tier))
            ?: return false
        updated()
        if (result.upgraded > 0) event(Type.BLOCK_REPLACED, "upgrade", result.upgraded.toLong())
        if (result.changed > result.upgraded) event(Type.BLOCK_REPLACED, "replace", (result.changed - result.upgraded).toLong())
        emitRepair(wasClear)
        return true
    }

    fun undo() = replayStructure(Type.UNDO, structure::undo)
    fun redo() = replayStructure(Type.REDO, structure::redo)

    private fun replayStructure(type: Type, action: () -> Boolean): Boolean {
        if (!permit(type)) return false
        val wasClear = diagnosticsClear
        if (!action()) return false
        updated()
        event(type)
        emitRepair(wasClear)
        return true
    }

    private fun emitRepair(wasClear: Boolean) {
        if (!wasClear && diagnosticsClear) event(Type.FAULT_REPAIRED)
    }

    private fun research(id: String, requested: Int): Boolean {
        if (!permit(Type.RESEARCH)) return false
        val count = progress.research(rules, effectiveStructure(), id, requested, progress.revision(), experiments)
        if (count == 0) return false
        updated()
        event(Type.RESEARCH, id, count.toLong())
        return true
    }

    private fun queue(id: String, amount: Int, priority: Boolean): Boolean {
        if (!permit(Type.QUEUE_CHANGED)) return false
        if (!progress.changeQueue(rules, id, amount, priority, progress.revision())) return false
        updated()
        event(Type.QUEUE_CHANGED, id, amount.toLong())
        return true
    }

    private fun advanceQueue() {
        if (progress.queuePaused() || progress.queue().isEmpty()) return
        val before = progress.queue().associate { it.id() to progress.level(it.id()) }
        if (!progress.processQueue(rules, effectiveStructure(), experiments)) return
        updated()
        for ((id, level) in before) {
            val bought = progress.level(id) - level
            if (bought > 0) event(Type.RESEARCH, id, bought.toLong())
        }
        event(Type.QUEUE_CHANGED)
    }

    private fun promote(): Boolean {
        if (!permit(Type.PROMOTED)) return false
        val target = progress.stage() + 1
        val node = rules.engineering().nodes[StellarEngineeringCertification.certificationId(target)] ?: return false
        val assessment = assessment()
        if (!assessment.valid(node) || !progress.promote(rules, effectiveStructure(), progress.revision())) return false
        record(node, assessment, "passed", true)
        updated()
        event(Type.PROMOTED, target.toString())
        return true
    }

    private fun requestCertification(id: String): Boolean {
        if (!permit(Type.CERTIFIED)) return false
        val node = rules.engineering().nodes[id] ?: return false
        if (scan != null || node.kind == StellarEngineeringCertification.Kind.STAGE_ADVANCEMENT ||
            node.kind == StellarEngineeringCertification.Kind.OPERATION_PERMISSION || !assessment().unlocked(node)) return false
        val prior = certificateHistory.getCompound(id)
        if (prior.contains("last") && tick - prior.getCompound("last").getLong("tick") < 20) return false
        scan = StellarEngineeringCertification.Scan(id, structure.revision, tick, prior.contains("passed"))
        groups.remove("evolutionCertification")
        return true
    }

    private fun advanceCertification() {
        val current = scan ?: return
        if (tick == current.began + 1) groups.remove("evolutionCertification")
        if (tick - current.began < 12) return
        scan = null
        val node = rules.engineering().nodes.getValue(current.node)
        val evaluation = assessment()
        val stale = structure.revision != current.revision
        val valid = !stale && evaluation.valid(node)
        record(node, evaluation, when {
            stale -> "stale"
            valid -> "passed"
            else -> "failed"
        }, valid)
        responses[Command.EVOLUTION_CERTIFY]?.let {
            responses[Command.EVOLUTION_CERTIFY] = Response(it.command(), it.request(),
                if (valid) "action.applied" else "action.rejected", Util.getMillis())
        }
        updated()
        if (valid) event(Type.CERTIFIED, node.id)
        else event(Type.FAILURE, if (stale) "changed" else "action.rejected")
    }

    fun certified(id: String): Boolean =
        certificateHistory.getCompound(id).contains("passed") &&
            rules.engineering().nodes[id]?.let { assessment().valid(it) } == true

    fun certificationHistory(id: String): CompoundTag = certificateHistory.getCompound(id).copy()

    private fun record(node: StellarEngineeringCertification.Node, assessment: StellarEngineeringCertification.Assessment,
                       reason: String, valid: Boolean, at: Long = tick) {
        val history = certificateHistory.getCompound(node.id)
        val result = assessment.recorded(node, at, structure.revision, reason)
        StellarEngineeringCertification.appendRecord(history, result, valid)
        certificateHistory.put(node.id, history)
    }

    private fun assessment(): StellarEngineeringCertification.Assessment = evaluation ?: StellarEngineeringCertification.Assessment(
        rules.engineering(), rules.stages(), StellarEngineeringCertification.Inputs(progress, structure.tiers, structure.formed,
            theoreticalParallel, energyConnected && structure.formed, resonant && structure.formed)
    ).also { evaluation = it }

    private fun refreshCertifications(emit: Boolean = true) {
        for (id in certificateHistory.allKeys) {
            val valid = certified(id)
            val old = certStates.put(id, valid)
            if (emit && old == true && !valid) event(Type.CERTIFICATION_INVALIDATED, id)
        }
    }

    private fun effectiveStructure() = if (structure.formed) structure.tiers else emptyStructure

    private fun updated() {
        checkpointRevision++
        groups.clear()
        evaluation = null
        rules.tasks().observe(rules, progress, effectiveStructure(), tasks, tick, experiments)
        refreshCertifications()
    }

    private fun event(type: Type, target: String = "", amount: Long = 1) = onEvent(StellarTrainingEvent(id, type, target, amount))

    private fun permit(type: Type): Boolean = authorize(type).also {
        if (!it) event(Type.FAILURE, type.name.lowercase(Locale.ROOT))
    }

    fun tick() {
        tick++
        advanceCertification()
        if (tick % 20L == 0L && working) advanceQueue()
        if (!working || !energyConnected) return
        val plan = configuration()
        if (plan.stage < 0) {
            experiments.interrupt()
            return
        }
        val prior = (work.toLong() * TIME_ACCELERATION).coerceAtMost(plan.duration.toLong())
        if (prior < plan.duration) {
            work++
            checkpointRevision++
            groups.remove("evolution")
        }
        val current = minOf(work.toLong() * TIME_ACCELERATION, plan.duration.toLong())
        val protocol = experiments.activeProtocol(StellarHarvestRecipe.ID)
        if (protocol != null && StellarEvolutionRuntime.applies(rules, progress, plan.stage, protocol.technology)) {
            for (step in (prior + 1)..current) experiments.advance(++experimentTime, step.toInt(), plan.duration)
        }
        if (current >= plan.duration && (prior < plan.duration || tick % 4L == 0L)) {
            settle(plan)
        }
    }

    private fun configuration(): HarvestPlan {
        val revision = progress.revision()
        val structureRevision = structure.revision
        workingRecipe?.takeIf { it.revision == revision && it.structureRevision == structureRevision }?.let { return it }
        val stage = progress.operatingStage(rules, effectiveStructure())
        val plan = if (harvest != null) {
            val source = StellarEvolutionRuntime.evaluate(rules, effectiveStructure(), progress, harvest, stage)
            val recipe = source.recipe()
            HarvestPlan(revision, structureRevision, stage, source.parallel(), source.duration(), StellarBatchLedger.Recipe(
                recipe.inputs().mapKeys { it.key as Any }, recipe.outputs().mapKeys { it.key as Any },
                recipe.energy(), recipe.reserve(), recipe.researchRate(), recipe.reserveCost()), source.outputCapacity())
        } else {
            val parallel = StellarEvolutionRuntime.theoretical(rules, progress, effectiveStructure(), stage)
            val rate = if (stage < 0) BigInteger.ZERO else StellarEvolutionRuntime.researchRate(rules, effectiveStructure(),
                progress, stage, StellarResearchLedger.SCALE, null)
            val outputs = if (stage < 0) BigInteger.ONE else progress.applyEffect(rules, stage, "yield", BigInteger.ONE)
            val capacity = if (stage < 0) BigInteger.ZERO else progress.applyEffect(rules, stage, "transfer",
                outputs * parallel.toBigInteger())
            HarvestPlan(revision, structureRevision, stage, parallel, 80,
                StellarBatchLedger.Recipe(emptyMap(), mapOf("matter" to outputs), BigInteger.ONE, BigInteger.ONE, rate,
                    rules.reserveCost()), capacity)
        }
        workingRecipe = plan
        return plan
    }

    private fun settle(plan: HarvestPlan) {
        val request = StellarOperationalBudget.request(plan.parallel, parallelLimit, energyBudget, plan.recipe.energy())
        val jobs = request.budgeted.toBigInteger()
        val stock = StellarBatchLedger(plan.recipe.inputs().mapValues { it.value * jobs }.filterValues { it.signum() > 0 },
            emptyMap<Any, BigInteger>(), plan.recipe.energy() * jobs, 0)
        val tier = rules.stages()[plan.stage].tier()
        val target = StellarBatchLedger.Target(reserve, tier, rules.starTypes().first().researchFactor())
        val result = stock.execute(1, plan.recipe, request.budgeted, plan.outputCapacity, listOf(target), progress.ledger())
        if (experiments.activeProtocol(StellarHarvestRecipe.ID) != null) {
            val fluid = stock.outputs().filterKeys { it is AEFluidKey }.values.fold(BigInteger.ZERO, BigInteger::add)
            experiments.settle(experimentTime, result.parallel(), plan.recipe.energy() * result.parallel().toBigInteger(),
                stock.outputStored() - fluid, fluid, result.research())
        }
        val limit = request.limit(result.limit())
        if (lastBatch != result || lastLimit != limit) {
            checkpointRevision++
            groups.remove("evolution")
        }
        lastBatch = result
        lastLimit = limit
        if (result.parallel() > 0) {
            work = 0
            batchSequence++
            outputAmount += stock.outputStored()
            updated()
            event(Type.HARVEST, "stellar_harvest", result.parallel())
        }
    }

    private fun summary(): CompoundTag {
        val plan = configuration()
        val operating = plan.stage
        val layer = if (operating < 0) 0 else rules.stages()[operating].tier()
        val certifiedStage = rules.stages().indices.reversed().firstOrNull { structure.formed &&
            structure.tiers.certifies(rules.stages()[it]) } ?: -1
        return CompoundTag().apply {
            putBoolean("canManage", true)
            putBoolean("online", structure.formed)
            putBoolean("working", working)
            putBoolean("missingEnergyHatch", !energyConnected)
            putInt("stage", progress.stage())
            putInt("tier", layer)
            putInt("operating", operating)
            putInt("operatingTier", layer)
            putInt("certifiedStage", certifiedStage)
            putInt("authorizationStage", progress.stage())
            putInt("structureTier", if (certifiedStage < 0) 0 else rules.stages()[certifiedStage].tier())
            putLong("revision", progress.revision())
            putLong("theoretical", plan.parallel)
            putLong("parallelCap", if (operating < 0) 0 else rules.stages()[operating].parallel())
            putLong("parallel", lastBatch?.parallel() ?: 0)
            putLong("batch", batchSequence)
            putString("limit", when {
                !structure.formed -> "structure"
                !energyConnected -> "energy"
                else -> lastLimit
            })
            putString("research", points.toString())
            putString("remaining", remaining.toString())
            putString("accessible", if (layer == 0) "0" else reserve.accessible(layer).toString())
            putString("rate", (lastBatch?.research() ?: BigInteger.ZERO).toString())
            putString("energyBudget", energyBudget.toString())
            putString("energyPerJob", plan.recipe.energy().toString())
            putBoolean("energyBudgetAvailable", StellarEvolutionRuntime.applies(rules, progress, operating, StellarOperationalBudget.TECHNOLOGY))
            putString("energyBuffered", if (energyConnected) plan.recipe.energy().toString() else "0")
            putString("outputBuffered", outputAmount.toString())
            putInt("progress", (work.toLong() * TIME_ACCELERATION).coerceAtMost(plan.duration.toLong()).toInt())
            putInt("harvestDuration", plan.duration)
            putString("harvestId", StellarHarvestRecipe.ID.toString())
            putString("harvestName", harvest?.source()?.data?.getString("channel").orEmpty())
            putInt("targets", 1)
            putInt("connections", if (operating < 0) 0 else StellarEvolutionRuntime.connectionLimit(progress, rules, operating))
            putInt("inputKeys", plan.recipe.inputs().size)
            putInt("starReservePermille", (remaining * 1000.toBigInteger() / originalReserve).toInt())
            put("layers", ListTag().also { list ->
                for (index in layers.indices) list.add(CompoundTag().apply {
                    putString("remaining", layers[index].toString())
                    putString("original", reserve.originalLayers()[index].toString())
                })
            })
            rules.stages().getOrNull(progress.stage() + 1)?.let { next ->
                putString("nextTechnology", next.prerequisite())
                putBoolean("nextResearched", progress.hasPromotionResearch(rules, next))
            }
            putUUID("star", this@StellarTrainingSession.id)
        }
    }

    private fun engineering(): CompoundTag {
        val target = minOf(progress.stage() + 1, rules.stages().lastIndex)
        val gate = rules.stages()[target]
        val tiers = structure.tiers
        val projected = tiers.upgraded(gate.tier(), gate.coverage())
        val operating = operatingStage
        val node = rules.engineering().nodes.getValue(StellarEngineeringCertification.certificationId(target))
        return CompoundTag().apply {
            putInt("stage", target)
            putInt("tier", gate.tier())
            putInt("coverage", gate.coverage())
            putString("cost", gate.cost().toString())
            putString("missingPoints", (gate.cost() - points).max(BigInteger.ZERO).toString())
            putString("prerequisite", gate.prerequisite())
            putBoolean("formed", structure.formed)
            putBoolean("certified", structure.formed && tiers.certifies(gate))
            putBoolean("promote", progress.canPromote(rules, tiers) && assessment().valid(node))
            putLong("capacity", gate.parallel())
            putLong("parallel", StellarEvolutionRuntime.theoretical(rules, progress, projected, target))
            putInt("energy", projected.average(StellarStructureTiers.Role.ENERGY, gate.tier(), rules.energyPermille()))
            putInt("research", projected.average(StellarStructureTiers.Role.EXTRACTION, gate.tier(), rules.researchPermille()))
            put("benefits", StellarEvolutionTerminalData.stageEffects(rules, target, operating))
            if (operating >= 0) {
                putInt("operatingCoverage", rules.stages()[operating].coverage())
                put("operatingBenefits", StellarEvolutionTerminalData.stageEffects(rules, operating, operating - 1))
            }
            val rows = StellarEvolutionTerminalData.certifiedRoles(tiers, gate)
            for (role in StellarStructureTiers.Role.entries) {
                rows.getCompound(role.ordinal).apply {
                    putInt("missing", tiers.missing(role, gate))
                    putInt("coverage", (tiers.qualified(role, gate.tier()) * 100L / maxOf(1, tiers.total(role))).toInt())
                }
            }
            put("roles", rows)
        }
    }

    private fun certifications(): CompoundTag {
        val assessment = assessment()
        val states = CompoundTag()
        for ((key, node) in rules.engineering().nodes) {
            val state = StellarEngineeringCertification.status(node, assessment, certificateHistory.getCompound(key), scan, tick)
            states.putByte(key, state.ordinal.toByte())
        }
        return CompoundTag().apply {
            putLong("revision", structure.revision)
            put("states", states)
            rules.engineering().nodes[selectedNode]?.let { node ->
                putString("selected", selectedNode)
                put("conditions", assessment.conditions(node))
                put("history", StellarEngineeringCertification.historyView(certificateHistory.getCompound(selectedNode)))
            }
        }
    }

    fun checkpoint(): CompoundTag = CompoundTag().apply {
        putInt("version", VERSION)
        putString("scenario", scenario.id)
        putLong("seed", scenario.seed)
        putUUID("instance", this@StellarTrainingSession.id)
        putInt("stage", progress.stage())
        putLong("revision", progress.revision())
        putInt("work", work)
        putLong("tick", tick)
        putLong("experimentTime", experimentTime)
        putLong("batch", batchSequence)
        putString("lastLimit", lastLimit)
        lastBatch?.let { batch ->
            put("lastBatch", CompoundTag().apply {
                putLong("parallel", batch.parallel())
                putString("limit", batch.limit().name)
                putString("research", batch.research().toString())
                putString("extracted", batch.extracted().toString())
            })
        }
        putBoolean("working", working)
        putBoolean("energy", energyConnected)
        putBoolean("resonance", resonant)
        putLong("parallelLimit", parallelLimit)
        putString("earned", progress.ledger().earned().toString())
        putString("spent", progress.ledger().spent().toString())
        putString("remainder", progress.ledger().remainder().toString())
        putString("outputs", outputAmount.toString())
        putString("budget", energyBudget.toString())
        put("research", StellarEvolutionTerminalData.research(progress))
        put("promotions", progress.promotions().copy())
        put("blocks", structure.save())
        putLongArray("paid", structure.savePaid())
        put("edits", structure.saveHistory())
        put("certificates", certificateHistory.copy())
        put("experiments", experiments.save())
        put("tasks", tasks.copy())
        put("layers", ListTag().apply { layers.forEach { add(StringTag.valueOf(it.toString())) } })
    }

    /** A temporary demonstration may mutate this copy without affecting the learner's checkpoint or events. */
    fun fork(): StellarTrainingSession = StellarTrainingSession(rules, scenario, checkpoint().apply { remove("instance") }, harvest)

    fun restoreReplay(saved: CompoundTag): StellarTrainingSession = StellarTrainingSession(rules, scenario, saved, harvest)

    private fun createProgress(data: CompoundTag?): StellarEvolutionProgress {
        if (data == null) return StellarEvolutionProgress(
            StellarResearchLedger(scenario.points, BigInteger.ZERO, BigInteger.ZERO), scenario.initialStage, scenario.levels, 0
        )
        val stage = data.getInt("stage")
        require(stage in scenario.initialStage..rules.stages().lastIndex)
        val research = data.getCompound("research")
        val levels = research.getCompound("levels")
        val technologies = levels.allKeys.associateWith(levels::getInt).filterKeys { it in rules.technologies() }
        val ledger = StellarResearchLedger(amount(data, "earned"), amount(data, "spent"), amount(data, "remainder"))
        return StellarEvolutionProgress(ledger, stage, technologies, data.getLong("revision")).apply {
            restorePromotions(data.getCompound("promotions").copy())
            restoreQueuePause(research.getBoolean("paused"))
            restoreQueueReserve(amount(research, "reserve"))
            for (entry in research.getList("queue", Tag.TAG_COMPOUND.toInt()).filterIsInstance<CompoundTag>()) {
                val id = entry.getString("id")
                if (id in rules.technologies()) restoreQueue(StellarEvolutionProgress.ResearchOrder(id, entry.getInt("levels")))
            }
        }
    }

    companion object {
        private const val VERSION = 1
        private const val TIME_ACCELERATION = 16
        private val bundledRules by lazy {
            val path = "/data/gt_shanhai/star_lifter/evolution.json"
            requireNotNull(StellarTrainingSession::class.java.getResourceAsStream(path)).bufferedReader(Charsets.UTF_8).use {
                StellarEvolutionConfig.parse(JsonParser.parseReader(it).asJsonObject)
            }
        }

        fun rules(data: CompoundTag = CompoundTag()): StellarEvolutionRules {
            val source = data.getByteArray("rules")
            require(!data.getBoolean("ready") || source.isNotEmpty()) { "Server stellar training rules exceed the packet budget" }
            return if (source.isEmpty()) bundledRules else StellarEvolutionConfig.parse(
                JsonParser.parseString(source.toString(Charsets.UTF_8)).asJsonObject)
        }

        fun onlineRules(data: CompoundTag): StellarEvolutionRules? =
            if (!data.getBoolean("ready")) null else runCatching { rules(data) }.getOrNull()

        private fun harvest(recipes: RecipeManager?): StellarHarvestRecipe? {
            val recipe = recipes?.byKey(StellarHarvestRecipe.ID)?.orElse(null) as? GTRecipe ?: return null
            return runCatching { StellarHarvestRecipe.compile(recipe) }.getOrNull()
        }

        /** Proves a repair-first route through the real prerequisites, formal stage checks and finite stellar reserve. */
        fun canReach(rules: StellarEvolutionRules, scenario: StellarTrainingScenario,
                     requiredResearch: Set<String> = emptySet(),
                     requiredCertifications: Set<String> = emptySet()): Boolean = runCatching {
            val stage = scenario.initialStage
            val physical = injectedTypes(scenario).count { it != StellarTrainingFault.ENERGY && it != StellarTrainingFault.RESONANCE }
            require(scenario.materials >= physical && scenario.parallelLimit > 0)
            val structure = StellarTrainingStructure(scenario.tier, scenario.materials).tiers
            val ledger = StellarResearchLedger(scenario.points, BigInteger.ZERO, BigInteger.ZERO)
            val progress = StellarEvolutionProgress(ledger, stage, scenario.levels, 0)
            val reserve = StellarReserve(scenario.reserve, rules.depths())
            val factor = rules.starTypes().first().researchFactor()
            require(stage in 0..scenario.targetStage && scenario.targetStage in rules.stages().indices)

            fun afford(cost: BigInteger): Boolean {
                val need = cost - ledger.available()
                if (need.signum() <= 0) return true
                val operating = progress.operatingStage(rules, structure)
                if (operating < 0 || StellarEvolutionRuntime.theoretical(rules, progress, structure, operating) == 0L) return false
                val rate = StellarEvolutionRuntime.researchRate(rules, structure, progress, operating, StellarResearchLedger.SCALE, null)
                    .multiply(factor)
                if (rate.signum() == 0) return false
                val scaled = need * StellarResearchLedger.SCALE - ledger.remainder()
                val units = (scaled + rate - BigInteger.ONE) / rate
                val depth = rules.stages()[operating].tier()
                if (units > reserve.accessible(depth)) return false
                reserve.extract(depth, units)
                ledger.credit(rate * units)
                return true
            }

            fun unlock(id: String): Boolean {
                val technology = rules.technologies()[id] ?: return false
                if (!technology.prerequisites().all(::unlock)) return false
                if (progress.level(id) > 0) return true
                return technology.stage() <= progress.stage() &&
                    afford(technology.cost(0, 1)) && progress.research(rules, structure, id, 1, progress.revision()) == 1
            }

            fun assess() = StellarEngineeringCertification.Assessment(rules.engineering(), rules.stages(),
                StellarEngineeringCertification.Inputs(progress, structure, true,
                    StellarEvolutionRuntime.theoretical(rules, progress, structure, progress.operatingStage(rules, structure)),
                    true, true))

            val promotions = (stage + 1..scenario.targetStage).all { target ->
                val gate = rules.stages()[target]
                val node = rules.engineering().nodes.getValue(StellarEngineeringCertification.certificationId(target))
                structure.certifies(gate) && unlock(gate.prerequisite()) && afford(gate.cost()) &&
                    assess().valid(node) && progress.promote(rules, structure, progress.revision())
            }
            promotions && requiredResearch.all(::unlock) && requiredCertifications.all { id ->
                rules.engineering().nodes[id]?.let { assess().valid(it) } == true
            }
        }.getOrDefault(false)

        private fun injectedTypes(scenario: StellarTrainingScenario): List<StellarTrainingFault> {
            val types = scenario.faultTypes.sortedBy { it.ordinal }.ifEmpty {
                listOf(StellarTrainingFault.MISSING, StellarTrainingFault.WRONG_TYPE)
            }
            return List(scenario.faults) { types[it % types.size] }
        }

        private fun amount(tag: CompoundTag, key: String): BigInteger =
            tag.getString(key).toBigIntegerOrNull()?.takeIf { it.signum() >= 0 && it.bitLength() <= 16384 } ?: BigInteger.ZERO

        private fun amounts(tag: CompoundTag, key: String): List<BigInteger> =
            tag.getList(key, Tag.TAG_STRING.toInt()).map { it.asString.toBigInteger() }
    }
}
