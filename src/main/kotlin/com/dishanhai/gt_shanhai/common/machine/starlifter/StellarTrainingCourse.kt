package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.StringTag
import net.minecraft.nbt.Tag
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.resources.ResourceManager
import net.minecraft.server.packs.resources.SimplePreparableReloadListener
import net.minecraft.util.profiling.ProfilerFiller
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import java.math.BigInteger
import java.util.Locale
import java.util.Optional
import java.util.UUID

internal const val STELLAR_TRAINING_TEXT = "gt_shanhai.star_lifter.terminal.training."

internal enum class StellarTrainingMode { GUIDED, FREE, SPECIALIZED, ASSESSMENT }

internal data class StellarTrainingScenario(
    val id: String, val targetStage: Int, val tier: Int, val seed: Long, val faults: Int,
    val points: BigInteger, val reserve: BigInteger, val levels: Map<String, Int>, val initialStage: Int = 0,
    val faultTypes: Set<StellarTrainingFault> = emptySet(), val parallelLimit: Long = Long.MAX_VALUE,
    val certifications: Set<String> = emptySet(), val materials: Int = 8192
)

internal data class StellarTrainingEvent(val instance: UUID, val type: Type, val target: String = "", val amount: Long = 1) {
    enum class Type {
        VIEW, SELECT, SEARCH, FILTER, FAVORITE, ZOOM, PAN, DEPENDENCY, SELF_TEST, INSPECT,
        START, STOP, HARVEST, QUEUE_CHANGED, RESEARCH, PARALLEL_CHANGED, BLOCK_REPLACED, SCANNED,
        FAULT_REPAIRED, CERTIFIED, CERTIFICATION_INVALIDATED, PROMOTED, UNDO, REDO, FAILURE
    }
}

internal data class StellarTrainingGoal(
    val id: String, val type: StellarTrainingEvent.Type, val target: String, val amount: Long, val anchor: String,
    val title: String, val hints: List<String>, val after: List<String>, val distinct: Boolean,
    val related: List<String> = emptyList()
)

internal data class StellarTrainingLesson(
    val id: String, val chapter: Int, val title: String, val description: String, val scenario: String,
    val knowledge: String, val technology: String, val certification: String, val goals: List<StellarTrainingGoal>,
    val prerequisites: List<String>, val animation: String, val demonstration: List<String>,
    val allowed: Set<StellarTrainingEvent.Type>, val failures: Set<String>, val hintPenalty: Int,
    val assessment: Boolean, val requireOperatingStage: Boolean, val reset: Reset
) {
    enum class Reset { SCENARIO, CHECKPOINT }
}

internal class StellarTrainingCourse(
    val version: Int, val lessons: List<StellarTrainingLesson>, val scenarios: Map<String, StellarTrainingScenario>
) {
    val byId = lessons.associateBy(StellarTrainingLesson::id)

    init {
        require(version >= 1 && lessons.size in 1..128 && byId.size == lessons.size && scenarios.size in 1..128)
        validateDAG(lessons, StellarTrainingLesson::id, StellarTrainingLesson::prerequisites)
        for (lesson in lessons) {
            require(lesson.scenario in scenarios) { "Unknown stellar training scenario " + lesson.scenario }
            require(lesson.goals.size in 1..32)
            validateDAG(lesson.goals, StellarTrainingGoal::id, StellarTrainingGoal::after)
            require(lesson.goals.none { it.type == StellarTrainingEvent.Type.FAILURE ||
                it.distinct && (it.amount > 128 || it.target.isNotEmpty() && it.amount > 1) })
            require(lesson.allowed.isEmpty() || lesson.goals.all { it.type in lesson.allowed }) {
                "A training goal needs a disabled operation: " + lesson.id
            }
        }
    }

    fun nextGuided(completed: Set<String>) = lessons.firstOrNull {
        it.id !in completed && completed.containsAll(it.prerequisites)
    }

    fun validate(lesson: StellarTrainingLesson, rules: StellarEvolutionRules): Boolean {
        val scenario = scenarios.getValue(lesson.scenario)
        val technologies = rules.technologies()
        val certifications = rules.engineering().nodes
        if (lesson.technology.isNotEmpty() && lesson.technology !in technologies ||
            lesson.certification.isNotEmpty() && lesson.certification !in certifications ||
            scenario.certifications.any { it !in certifications }) return false
        for (goal in lesson.goals) {
            if (goal.target.isEmpty()) continue
            when (goal.type) {
                StellarTrainingEvent.Type.RESEARCH, StellarTrainingEvent.Type.QUEUE_CHANGED ->
                    if (goal.target !in technologies) return false
                StellarTrainingEvent.Type.CERTIFIED, StellarTrainingEvent.Type.CERTIFICATION_INVALIDATED ->
                    if (goal.target !in certifications) return false
                StellarTrainingEvent.Type.PROMOTED ->
                    if (goal.target.toIntOrNull()?.let { it in scenario.initialStage + 1..scenario.targetStage } != true) return false
                else -> Unit
            }
        }
        val requiredResearch = lesson.goals.filter { it.type == StellarTrainingEvent.Type.RESEARCH && it.target.isNotEmpty() }
            .mapTo(linkedSetOf(), StellarTrainingGoal::target)
        val requiredCertifications = lesson.goals.filter { it.type == StellarTrainingEvent.Type.CERTIFIED && it.target.isNotEmpty() }
            .mapTo(linkedSetOf(), StellarTrainingGoal::target)
        return StellarTrainingSession.canReach(rules, scenario, requiredResearch, requiredCertifications)
    }

    companion object {
        fun parse(documents: List<JsonObject>): StellarTrainingCourse {
            require(documents.isNotEmpty())
            val scenarios = linkedMapOf<String, StellarTrainingScenario>()
            val lessons = linkedMapOf<String, StellarTrainingLesson>()
            for (document in documents) {
                require(document.integer("format", 1) == 1) { "Unsupported stellar training document format" }
                for (value in document.getAsJsonArray("scenarios") ?: emptyList()) {
                    val row = value.asJsonObject
                    val scenario = StellarTrainingScenario(
                        row.id("id"), row.integer("targetStage", 0), row.integer("tier", 1),
                        row.get("seed")?.asBigDecimal?.longValueExact() ?: 0, row.integer("faults", 0),
                        row.amount("points", BigInteger.ZERO), row.amount("reserve", BigInteger.valueOf(4096)),
                        row.getAsJsonObject("technologies")?.entrySet()?.associate { (key, level) ->
                            validId(key) to level.asBigDecimal.intValueExact()
                        }.orEmpty(), row.integer("initialStage", 0),
                        row.strings("faultTypes").mapTo(linkedSetOf(), StellarTrainingFault::valueOf),
                        row.get("parallelLimit")?.asBigDecimal?.longValueExact() ?: Long.MAX_VALUE,
                        row.strings("certifications").mapTo(linkedSetOf(), ::validId), row.integer("materials", 8192)
                    )
                    require(scenario.targetStage in scenario.initialStage..14 && scenario.initialStage >= 0 &&
                        scenario.tier in 1..4 && scenario.faults in 0..32 && scenario.reserve.signum() > 0 &&
                        scenario.levels.size <= 256 && scenario.levels.values.all { it in 1..64 } &&
                        scenario.parallelLimit > 0 && scenario.materials in scenario.faults..8192 &&
                        scenario.certifications.size <= 256) {
                        "Invalid training scenario " + scenario.id
                    }
                    scenarios[scenario.id] = scenario
                }
                for (value in document.getAsJsonArray("lessons") ?: emptyList()) {
                    val row = value.asJsonObject
                    val id = row.id("id")
                    val goals = row.getAsJsonArray("goals").map { value ->
                        val goal = value.asJsonObject
                        val type = goal.event("event")
                        val amount = goal.get("amount")?.asBigDecimal?.longValueExact() ?: 1L
                        val target = goal.text("target")
                        require(amount in 1..1_000_000_000L && target.length <= 128)
                        val kind = type.name.lowercase(Locale.ROOT)
                        val hints = goal.strings("hints").ifEmpty {
                            listOf("system", "condition", "location", "demo").map { STELLAR_TRAINING_TEXT + "hints." + it }
                        }
                        require(hints.size <= 4 && hints.all { it.isNotBlank() })
                        val related = goal.strings("related").distinct().map(::validId)
                        require(related.size <= 8)
                        StellarTrainingGoal(goal.id("id"), type, target, amount, goal.text("anchor"),
                            goal.text("title").ifEmpty { STELLAR_TRAINING_TEXT + "goal." + kind }, hints,
                            goal.strings("after"), goal.flag("distinct"), related)
                    }
                    val lesson = StellarTrainingLesson(id, row.integer("chapter", 0),
                        row.text("title").ifEmpty { STELLAR_TRAINING_TEXT + "lesson." + id + ".title" },
                        row.text("description").ifEmpty { STELLAR_TRAINING_TEXT + "lesson." + id + ".body" },
                        row.id("scenario"), row.text("knowledge"), row.text("technology"), row.text("certification"),
                        goals, row.strings("prerequisites"), row.text("animation"), row.strings("demonstration"),
                        row.strings("allowed").mapTo(linkedSetOf(), StellarTrainingEvent.Type::valueOf),
                        row.strings("failures").toSet(), row.integer("hintPenalty", 5), row.flag("assessment"),
                        row.flag("requireOperatingStage"),
                        StellarTrainingLesson.Reset.valueOf(row.text("reset").ifEmpty { "SCENARIO" }))
                    require(lesson.chapter in 1..128 && lesson.hintPenalty in 0..100 && lesson.demonstration.size <= 32)
                    lessons[id] = lesson
                }
            }
            val version = documents.maxOf { it.integer("version", 1).also { version -> require(version >= 1) } }
            return StellarTrainingCourse(version, lessons.values.sortedBy(StellarTrainingLesson::chapter), scenarios)
        }

        private fun <T> validateDAG(rows: List<T>, id: (T) -> String, edges: (T) -> List<String>) {
            val lookup = rows.associateBy(id)
            require(lookup.size == rows.size) { "Duplicate stellar training ID" }
            val visiting = hashSetOf<String>()
            val visited = hashSetOf<String>()
            fun visit(row: T) {
                val key = id(row)
                if (key in visited) return
                require(visiting.add(key)) { "Stellar training prerequisite cycle at " + key }
                for (parent in edges(row)) visit(requireNotNull(lookup[parent]) { "Unknown training prerequisite " + parent })
                visiting.remove(key)
                visited.add(key)
            }
            rows.forEach(::visit)
        }

        private val validId = Regex("[a-z0-9_./:-]{1,80}")
        private fun validId(id: String) = id.also { require(validId.matches(it)) { "Invalid stellar training ID " + it } }
        private fun JsonObject.id(key: String) = validId(text(key))
        private fun JsonObject.text(key: String) = get(key)?.asString.orEmpty().also { require(it.length <= 256) }
        private fun JsonObject.flag(key: String) = get(key)?.asBoolean ?: false
        private fun JsonObject.strings(key: String) = getAsJsonArray(key)?.map {
            it.asString.also { value -> require(value.length in 1..256) }
        }.orEmpty()
        private fun JsonObject.integer(key: String, default: Int) = get(key)?.asBigDecimal?.intValueExact() ?: default
        private fun JsonObject.amount(key: String, default: BigInteger) = get(key)?.asString?.let {
            require(it.length in 1..96)
            it.toBigInteger().also { value -> require(value.signum() >= 0) }
        } ?: default
        private fun JsonObject.event(key: String) = StellarTrainingEvent.Type.valueOf(text(key))
    }
}

internal class StellarTrainingEngine(
    private val instance: UUID, private val lesson: StellarTrainingLesson,
    val mode: StellarTrainingMode, checkpoint: CompoundTag? = null
) {
    enum class Phase { PREPARING, INTRODUCING, FOCUSING, DEMONSTRATING, WAITING_FOR_ACTION, VALIDATING,
        CORRECTING, COMPLETED, PAUSED, RESTORING }

    private val byEvent = lesson.goals.groupBy(StellarTrainingGoal::type)
    private val counts = hashMapOf<String, Long>()
    private val distinct = hashMapOf<String, MutableSet<String>>()
    private val finished = linkedSetOf<String>()
    val completed: Set<String> get() = finished
    var failed = false
        private set
    var hintsUsed = 0
        private set
    var hintLevel = 0
        private set
    var phase = if (checkpoint == null) Phase.PREPARING else Phase.RESTORING
        private set
    private val failures = linkedMapOf<String, Int>()
    val errors: Map<String, Int> get() = failures
    var corrections = 0
        private set
    var demonstrations = 0
        private set
    var verifiedOperations = 0
        private set
    private var recentFailure = false
    val needsCorrection get() = recentFailure
    var idleTicks = 0
        private set
    val complete get() = !failed && finished.size == lesson.goals.size
    val pending get() = lesson.goals.firstOrNull { it.id !in finished && finished.containsAll(it.after) }
    val score get() = (100L - hintsUsed.toLong() * lesson.hintPenalty).coerceAtLeast(0).toInt()

    init {
        if (checkpoint != null) {
            hintLevel = checkpoint.getInt("HintLevel").coerceIn(0, 4)
            hintsUsed = checkpoint.getInt("Hints").coerceIn(0, lesson.goals.size * MAX_HINTS)
            failed = checkpoint.getBoolean("Failed")
            corrections = checkpoint.getInt("Corrections").coerceAtLeast(0)
            demonstrations = checkpoint.getInt("Demonstrations").coerceIn(0, lesson.goals.size * MAX_HINTS)
            verifiedOperations = checkpoint.getInt("VerifiedOperations").coerceIn(0, 100_000)
            recentFailure = checkpoint.getBoolean("RecentFailure")
            val errors = checkpoint.getCompound("Errors")
            errors.allKeys.sorted().take(MAX_ERRORS).forEach { failures[it] = errors.getInt(it).coerceAtLeast(1) }
            val saved = checkpoint.getCompound("Counts")
            val targets = checkpoint.getCompound("Distinct")
            for (goal in lesson.goals) {
                val count = saved.getLong(goal.id).coerceIn(0, goal.amount)
                if (goal.distinct) {
                    distinct[goal.id] = targets.getList(goal.id, Tag.TAG_STRING.toInt()).asSequence()
                        .map { it.asString }.filter { it.length in 1..128 }.take(MAX_DISTINCT).toCollection(linkedSetOf())
                    counts[goal.id] = minOf(count, distinct.getValue(goal.id).size.toLong())
                } else counts[goal.id] = count
            }
            // Restore prerequisite order even when a resource author lists goals in another order.
            repeat(lesson.goals.size) {
                for (goal in lesson.goals) if (counts.getValue(goal.id) >= goal.amount && finished.containsAll(goal.after)) {
                    finished.add(goal.id)
                }
            }
        }
    }

    fun allows(type: StellarTrainingEvent.Type) = lesson.allowed.isEmpty() || type in lesson.allowed

    fun suspend(forDemo: Boolean = false) {
        phase = if (forDemo) Phase.DEMONSTRATING else Phase.PAUSED
    }

    fun resume() {
        phase = when {
            complete -> Phase.COMPLETED
            failed || recentFailure -> Phase.CORRECTING
            else -> Phase.FOCUSING
        }
    }

    fun tick() {
        phase = when (phase) {
            Phase.PREPARING, Phase.RESTORING -> Phase.INTRODUCING
            Phase.INTRODUCING -> Phase.FOCUSING
            Phase.FOCUSING, Phase.VALIDATING -> Phase.WAITING_FOR_ACTION
            else -> phase
        }
        if (phase == Phase.WAITING_FOR_ACTION || phase == Phase.CORRECTING)
            idleTicks = (idleTicks + 1).coerceAtMost(1200)
    }

    fun reject(reason: String) {
        val key = if (reason in failures || failures.size < MAX_ERRORS - 1) reason.take(128) else "other"
        failures[key] = (failures.getOrDefault(key, 0) + 1).coerceAtMost(100_000)
        phase = Phase.CORRECTING
        recentFailure = true
        idleTicks = 0
    }

    fun observe(event: StellarTrainingEvent): Boolean {
        if (event.instance != instance || event.amount <= 0 || failed || complete ||
            phase == Phase.PAUSED || phase == Phase.DEMONSTRATING) return false
        if (event.type == StellarTrainingEvent.Type.FAILURE) {
            reject(event.target)
            failed = event.target in lesson.failures
            return failed
        }
        if (event.type in VERIFIED_OPERATIONS || event.type == StellarTrainingEvent.Type.QUEUE_CHANGED && event.target.isNotBlank())
            verifiedOperations = (verifiedOperations + 1).coerceAtMost(100_000)
        if (event.type == StellarTrainingEvent.Type.SCANNED && event.target == "fault") reject("structure")
        if (recentFailure && (event.type == StellarTrainingEvent.Type.FAULT_REPAIRED ||
                event.type == StellarTrainingEvent.Type.SCANNED && event.target == "clear")) recover()
        val eligible = byEvent[event.type].orEmpty().filter { goal ->
            goal.id !in finished && finished.containsAll(goal.after) && (goal.target.isEmpty() || goal.target == event.target)
        }
        val before = pending
        var changed = false
        for (goal in eligible) {
            val increment = if (!goal.distinct) event.amount else {
                val targets = distinct.getOrPut(goal.id) { linkedSetOf() }
                if (event.target.length !in 1..128 || targets.size >= MAX_DISTINCT || !targets.add(event.target)) continue
                1
            }
            val count = counts.getOrDefault(goal.id, 0)
            val completed = count + increment.coerceAtMost(goal.amount - count)
            if (completed == count) continue
            counts[goal.id] = completed
            if (completed == goal.amount) finished.add(goal.id)
            changed = true
        }
        if (pending != before) hintLevel = 0
        if (changed) {
            idleTicks = 0
            if (recentFailure && event.type != StellarTrainingEvent.Type.SCANNED &&
                event.type !in INSPECTION_EVENTS) recover()
            phase = when {
                complete -> Phase.COMPLETED
                recentFailure -> Phase.CORRECTING
                else -> Phase.VALIDATING
            }
        }
        return changed
    }

    private fun recover() {
        corrections++
        recentFailure = false
        phase = Phase.VALIDATING
    }

    fun hint(): Int {
        val count = pending?.hints?.size ?: 0
        if (hintLevel >= count) return hintLevel
        hintsUsed++
        return ++hintLevel
    }

    fun useDemonstration() {
        demonstrations = (demonstrations + 1).coerceAtMost(lesson.goals.size * MAX_HINTS)
        hintsUsed = (hintsUsed + 1).coerceAtMost(lesson.goals.size * MAX_HINTS)
    }

    fun checkpoint() = CompoundTag().also { tag ->
        tag.putInt("HintLevel", hintLevel)
        tag.putInt("Hints", hintsUsed)
        tag.putBoolean("Failed", failed)
        tag.putInt("Corrections", corrections)
        tag.putInt("Demonstrations", demonstrations)
        tag.putInt("VerifiedOperations", verifiedOperations)
        tag.putBoolean("RecentFailure", recentFailure)
        tag.put("Errors", CompoundTag().also { data -> failures.forEach(data::putInt) })
        tag.put("Counts", CompoundTag().also { data -> counts.forEach(data::putLong) })
        tag.put("Distinct", CompoundTag().also { data -> distinct.forEach { (id, targets) ->
            data.put(id, ListTag().also { list -> targets.forEach { list.add(StringTag.valueOf(it)) } })
        } })
    }

    private companion object {
        const val MAX_DISTINCT = 128
        const val MAX_HINTS = 4
        const val MAX_ERRORS = 16
        val INSPECTION_EVENTS = setOf(StellarTrainingEvent.Type.VIEW, StellarTrainingEvent.Type.SELECT,
            StellarTrainingEvent.Type.INSPECT, StellarTrainingEvent.Type.SEARCH, StellarTrainingEvent.Type.FILTER)
        val VERIFIED_OPERATIONS = setOf(StellarTrainingEvent.Type.START, StellarTrainingEvent.Type.STOP,
            StellarTrainingEvent.Type.RESEARCH, StellarTrainingEvent.Type.PARALLEL_CHANGED, StellarTrainingEvent.Type.SCANNED,
            StellarTrainingEvent.Type.CERTIFIED, StellarTrainingEvent.Type.PROMOTED, StellarTrainingEvent.Type.UNDO,
            StellarTrainingEvent.Type.REDO)
    }
}

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT], bus = Mod.EventBusSubscriber.Bus.MOD)
internal object StellarTrainingCourseResources : SimplePreparableReloadListener<Optional<StellarTrainingCourse>>() {
    private val base = ResourceLocation(GTDishanhaiMod.MOD_ID, "stellar_training/course.json")
    var course: StellarTrainingCourse? = null
        private set

    @JvmStatic
    @SubscribeEvent
    fun register(event: RegisterClientReloadListenersEvent) = event.registerReloadListener(this)

    override fun prepare(manager: ResourceManager, profiler: ProfilerFiller): Optional<StellarTrainingCourse> {
        val resources = manager.listResources("stellar_training") { it.path.endsWith(".json") }
        val default = manager.getResourceStack(base).firstOrNull() ?: return Optional.empty()
        val loaded = try {
            val documents = resources.entries.sortedWith(compareBy({ it.key != base }, { it.key.toString() }))
                .map { (_, resource) -> resource.openAsReader().use { JsonParser.parseReader(it).asJsonObject } }
            StellarTrainingCourse.parse(documents)
        } catch (error: Exception) {
            GTDishanhaiMod.LOGGER.warn("Unable to load extended stellar training courses", error)
            try {
                StellarTrainingCourse.parse(listOf(default.openAsReader().use { JsonParser.parseReader(it).asJsonObject }))
            } catch (baseError: Exception) {
                GTDishanhaiMod.LOGGER.warn("Unable to load built-in stellar training courses", baseError)
                null
            }
        }
        return Optional.ofNullable(loaded)
    }

    override fun apply(value: Optional<StellarTrainingCourse>, manager: ResourceManager, profiler: ProfilerFiller) {
        course = value.orElse(null)
    }
}
