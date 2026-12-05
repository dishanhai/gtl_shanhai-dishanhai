package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.NbtIo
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
import net.minecraftforge.fml.loading.FMLPaths
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Optional
import java.util.UUID

internal class StellarOrientation(private val account: UUID,
                                  directory: Path = FMLPaths.CONFIGDIR.get().resolve("gt_shanhai/stellar-orientation")) {
    enum class Predicate { MANUAL, ACTION, SELECT, RESEARCH, CERTIFICATE, PRACTICUM }
    enum class Display { BRIEF, WORKSPACE }

    data class Step(
        val id: String, val chapter: Int, val title: String, val description: String, val prerequisites: List<String>,
        val anchor: String, val predicate: Predicate, val target: String, val next: String, val fallback: String,
        val technology: String, val certification: String, val knowledge: String, val display: Display,
        val animation: String, val optional: Boolean, val quick: Boolean, val masteredStage: Int
    )

    class Course(val version: Int, val steps: List<Step>) {
        val byId = steps.associateBy(Step::id)
        val chapters = steps.groupBy(Step::chapter)

        init {
            require(version >= 1 && steps.size in 1..256 && byId.size == steps.size) { "Invalid orientation version or step count" }
            val visiting = mutableSetOf<String>()
            val visited = mutableSetOf<String>()
            fun validateCycle(step: Step, edges: (Step) -> List<String>) {
                if (step.id in visited) return
                require(visiting.add(step.id)) { "Orientation cycle at ${step.id}" }
                edges(step).forEach { validateCycle(byId[it] ?: error("Unknown orientation step $it"), edges) }
                visiting.remove(step.id)
                visited.add(step.id)
            }
            for (step in steps) validateCycle(step, Step::prerequisites)
            visited.clear()
            for (step in steps) validateCycle(step) { listOf(it.next, it.fallback).filter(String::isNotEmpty) }
        }

        companion object {
            fun parse(documents: List<JsonObject>): Course {
                val steps = LinkedHashMap<String, Step>()
                for (document in documents) for (value in document.getAsJsonArray("steps")) {
                    val row = value.asJsonObject
                    fun text(name: String) = row.get(name)?.asString.orEmpty()
                    val id = text("id")
                    require(id.matches(Regex("[a-z0-9_./-]{1,80}"))) { "Invalid orientation step id $id" }
                    val chapter = row.get("chapter").asInt
                    require(chapter > 0 && text("title").isNotBlank() && text("description").isNotBlank()) {
                        "Missing orientation chapter or translation for $id"
                    }
                    val predicate = Predicate.valueOf(text("completionPredicate").ifEmpty { "MANUAL" })
                    val target = text("target")
                    require(predicate !in setOf(Predicate.ACTION, Predicate.SELECT, Predicate.RESEARCH, Predicate.CERTIFICATE) ||
                        target.isNotEmpty()) { "Missing orientation target for $id" }
                    steps[id] = Step(id, chapter, text("title"), text("description"),
                        row.getAsJsonArray("prerequisites")?.map { it.asString }.orEmpty(), text("targetAnchor"), predicate,
                        target, text("nextStep"), text("fallbackStep"), text("relatedTech"), text("relatedCertification"),
                        text("knowledgeReference"), Display.valueOf(text("displayMode").ifEmpty { "BRIEF" }),
                        text("animationProfile"), row.get("optional")?.asBoolean ?: false,
                        row.get("quick")?.asBoolean ?: false, row.get("masteredStage")?.asInt ?: Int.MAX_VALUE)
                }
                return Course(documents.maxOf { it.get("version").asInt }, steps.values.sortedBy(Step::chapter))
            }
        }
    }

    class Progress {
        val completed = linkedSetOf<String>()
        val skipped = linkedSetOf<String>()
        var current = ""
        var quick = false
        var welcome = true
        var version = 0
        var graduatedAt = 0L
        val targets = linkedMapOf<UUID, Int>()

        fun pending(step: Step) = step.id !in completed && step.id !in skipped && (!quick || step.quick)
        fun available(step: Step, course: Course) = step.prerequisites.all {
            it in completed || it in skipped || quick && course.byId[it]?.quick == false
        }

        fun begin(course: Course, quick: Boolean, mastered: (Step) -> Boolean): Step? {
            this.quick = quick
            welcome = false
            version = course.version
            for (step in course.steps) {
                if (mastered(step)) markCompleted(step)
                if (!quick || step.quick) skipped.remove(step.id)
            }
            graduate(course)
            return course.steps.firstOrNull { pending(it) && available(it, course) }
        }

        fun chapterStep(steps: List<Step>, course: Course): Step? {
            val available = steps.filter { available(it, course) }
            return available.firstOrNull { !it.optional && it.id !in completed }
                ?: available.firstOrNull { it.id !in completed }
                ?: available.firstOrNull()
        }

        fun complete(step: Step, course: Course, skip: Boolean): Step? {
            if (!skip) markCompleted(step)
            else if (step.id !in completed) skipped.add(step.id)
            graduate(course)
            val branch = course.byId[if (skip) step.fallback else step.next]
            return branch?.takeIf { pending(it) && available(it, course) }
                ?: course.steps.firstOrNull { pending(it) && available(it, course) }
        }

        private fun markCompleted(step: Step) {
            skipped.remove(step.id)
            completed.add(step.id)
        }

        private fun graduate(course: Course) {
            if (graduatedAt == 0L && course.steps.all { it.optional || it.id in completed }) {
                graduatedAt = System.currentTimeMillis()
            }
        }

        fun toTag() = CompoundTag().also { tag ->
            tag.putInt("Version", version)
            tag.putString("Current", current)
            tag.putBoolean("Quick", quick)
            tag.putBoolean("Welcome", welcome)
            tag.putLong("GraduatedAt", graduatedAt)
            tag.put("Completed", ListTag().also { list -> completed.forEach { list.add(StringTag.valueOf(it)) } })
            tag.put("Skipped", ListTag().also { list -> skipped.forEach { list.add(StringTag.valueOf(it)) } })
            tag.put("Targets", CompoundTag().also { lookup -> targets.forEach { (id, stage) -> lookup.putInt(id.toString(), stage) } })
        }

        companion object {
            fun fromTag(tag: CompoundTag) = Progress().apply {
                version = tag.getInt("Version")
                current = tag.getString("Current")
                quick = tag.getBoolean("Quick")
                welcome = !tag.contains("Welcome") || tag.getBoolean("Welcome")
                graduatedAt = tag.getLong("GraduatedAt")
                for (field in listOf("Completed", "Skipped")) {
                    val destination = if (field == "Completed") completed else skipped
                    for (id in tag.getList(field, Tag.TAG_STRING.toInt())) destination.add(id.asString)
                }
                val lookup = tag.getCompound("Targets")
                for (key in lookup.allKeys) {
                    val id = runCatching { UUID.fromString(key) }.getOrNull() ?: continue
                    val stage = lookup.getInt(key)
                    if (stage in 0..14) targets[id] = stage
                }
            }
        }
    }

    private val file = directory.resolve("$account.dat")
    private val loadedProgress = try {
        if (Files.notExists(file, LinkOption.NOFOLLOW_LINKS)) Progress()
        else {
            val tag = checkNotNull(NbtIo.readCompressed(file.toFile()))
            require(tag.contains("Version", Tag.TAG_INT.toInt()) && tag.getInt("Version") >= 0) {
                "Invalid stellar orientation progress"
            }
            Progress.fromTag(tag)
        }
    } catch (error: Exception) {
        GTDishanhaiMod.LOGGER.warn("Unable to read stellar orientation for {}", account, error)
        null
    }
    val progress = loadedProgress ?: Progress()
    val loadFailed get() = loadedProgress == null
    var open = false
        private set
    var coaching = false
        private set
    private var offered = false
    val course get() = StellarOrientationResources.course
    val step get() = course?.byId?.get(progress.current)

    fun offer(first: Boolean) {
        if (first && !offered && progress.welcome && progress.current.isEmpty() && progress.graduatedAt == 0L) open = true
        offered = offered || first
    }

    fun show() { open = true }
    fun hide() { open = false }
    fun pause() { open = false; coaching = false }

    fun disableWelcome() {
        progress.welcome = false
        pause()
        save()
    }

    fun start(quick: Boolean, mastered: (Step) -> Boolean) {
        val course = course ?: return
        select(progress.begin(course, quick, mastered))
    }

    fun track() {
        if (step == null) return
        coaching = true
        open = false
    }

    fun select(step: Step?) {
        progress.current = step?.id.orEmpty()
        save()
    }

    fun complete(skip: Boolean = false) {
        val course = course ?: return
        val current = step ?: return
        val next = progress.complete(current, course, skip)
        select(next)
        if (next == null || next.display == Display.BRIEF) {
            coaching = false
            open = true
        }
    }

    fun observe(kind: Predicate, value: String = "") {
        val step = step ?: return
        if (!(open || coaching) || step.predicate != kind || step.target !in setOf("", "*", value)) return
        complete()
    }

    fun pin(device: UUID, stage: Int?) {
        if (stage == null) progress.targets.remove(device) else progress.targets[device] = stage
        save()
    }

    private fun save() {
        if (loadFailed) return
        try {
            Files.createDirectories(file.parent)
            val temp = Files.createTempFile(file.parent, "orientation-", ".tmp")
            try {
                NbtIo.writeCompressed(progress.toTag(), temp.toFile())
                try {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING)
                }
            } finally {
                Files.deleteIfExists(temp)
            }
        } catch (error: Exception) {
            GTDishanhaiMod.LOGGER.warn("Unable to save stellar orientation for {}", account, error)
        }
    }
}

internal class StellarOrientationNavigation {
    data class Blocker(val label: String, val node: String, val argument: String = node)
    data class Goal(val stage: Int, val blockers: List<Blocker>)
    private var previousGraph: StellarResearchGraph? = null
    private var previousState: CompoundTag? = null
    private var previousEngineering: CompoundTag? = null
    private var previousResearch: CompoundTag? = null
    private var previousCertificates: CompoundTag? = null
    private var previousPin: Int? = null
    private var goal: Goal? = null

    fun resolve(canvas: StellarResearchCanvas, state: CompoundTag, engineering: CompoundTag,
                research: CompoundTag, certificates: CompoundTag, pin: Int?): Goal? {
        if (!state.contains("stage") || !engineering.contains("stage") || canvas.graph.nodes.isEmpty()) return null
        if (canvas.graph === previousGraph && state === previousState && engineering === previousEngineering &&
            research === previousResearch && certificates === previousCertificates && pin == previousPin) return goal
        previousGraph = canvas.graph
        previousState = state
        previousEngineering = engineering
        previousResearch = research
        previousCertificates = certificates
        previousPin = pin
        val current = state.getInt("stage")
        val target = pin ?: engineering.getInt("stage")
        val certificate = StellarEngineeringCertification.certificationId(target)
        val blockers = arrayListOf<Blocker>()
        if (target > current && target == engineering.getInt("stage")) {
            val protocol = state.getString("nextTechnology")
            fun missingPrerequisite(id: String): String =
                canvas.graph.byId[id]?.dependencies?.firstOrNull { canvas.level(it) == 0 }?.let(::missingPrerequisite) ?: id
            if (protocol.isNotEmpty() && !state.getBoolean("nextResearched")) {
                blockers.add(Blocker("need_protocol", missingPrerequisite(protocol), protocol))
            }
            if (!engineering.getBoolean("certified")) {
                blockers.add(Blocker("need_structure", certificate))
            } else if (canvas.certificate(certificate) != StellarEngineeringCertification.State.CERTIFIED) {
                blockers.add(Blocker("need_certificate", certificate))
            }
            val advancement = "advancement_$target"
            val missing = engineering.getString("missingPoints")
            if (missing.isNotEmpty() && missing != "0") blockers.add(Blocker("need_srp", advancement, missing))
            if (blockers.isEmpty()) blockers.add(Blocker("need_promotion", advancement, target.toString()))
        } else {
            canvas.graph.nodes.firstOrNull {
                !it.engineeringNode && canvas.level(it.id) == 0 && canvas.status(it.id).available && !canvas.queued(it.id)
            }?.let { blockers.add(Blocker("optional_tech", it.id)) }
            if (certificate in canvas.graph.byId) blockers.add(Blocker("revalidate", certificate))
        }
        return Goal(target, blockers).also { goal = it }
    }

    fun clear() {
        previousGraph = null
        previousState = null
        previousEngineering = null
        previousResearch = null
        previousCertificates = null
        goal = null
    }
}

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT], bus = Mod.EventBusSubscriber.Bus.MOD)
internal object StellarOrientationResources : SimplePreparableReloadListener<Optional<StellarOrientation.Course>>() {
    private val base = ResourceLocation(GTDishanhaiMod.MOD_ID, "stellar_orientation/course.json")
    var course: StellarOrientation.Course? = null
        private set

    @JvmStatic
    @SubscribeEvent
    fun register(event: RegisterClientReloadListenersEvent) = event.registerReloadListener(this)

    override fun prepare(manager: ResourceManager, profiler: ProfilerFiller): Optional<StellarOrientation.Course> {
        val resources = manager.listResources("stellar_orientation") { it.path.endsWith(".json") }
        val default = manager.getResourceStack(base).firstOrNull() ?: return Optional.empty()
        val loaded = try {
            val documents = resources.entries.sortedWith(compareBy({ it.key != base }, { it.key.toString() }))
                .map { (_, resource) -> resource.openAsReader().use { JsonParser.parseReader(it).asJsonObject } }
            StellarOrientation.Course.parse(documents)
        } catch (error: Exception) {
            GTDishanhaiMod.LOGGER.warn("Unable to load extended stellar orientation course", error)
            try {
                StellarOrientation.Course.parse(listOf(default.openAsReader().use { JsonParser.parseReader(it).asJsonObject }))
            } catch (baseError: Exception) {
                GTDishanhaiMod.LOGGER.warn("Unable to load the stellar orientation course", baseError)
                null
            }
        }
        return Optional.ofNullable(loaded)
    }

    override fun apply(value: Optional<StellarOrientation.Course>, manager: ResourceManager, profiler: ProfilerFiller) {
        course = value.orElse(null)
    }
}
