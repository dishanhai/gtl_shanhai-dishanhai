package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.NbtIo
import net.minecraft.nbt.Tag
import net.minecraftforge.fml.loading.FMLPaths
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID

internal class StellarTrainingArchive(
    private val account: UUID, directory: Path = FMLPaths.CONFIGDIR.get().resolve("gt_shanhai/stellar-training")
) {
    data class Checkpoint(val version: Int, val lesson: String, val mode: StellarTrainingMode,
                          val session: CompoundTag, val engine: CompoundTag)

    data class Record(val lesson: String, val mode: StellarTrainingMode, val version: Int,
                      val hints: Int, val score: Int, val passedAt: Long, val verifiedGoals: Int = 0,
                      val goalCount: Int = 0, val corrections: Int = 0, val errors: Map<String, Int> = emptyMap(),
                      val demonstrations: Int = 0, val passed: Boolean = true, val verifiedOperations: Int = 0) {
        val independent get() = mode == StellarTrainingMode.ASSESSMENT && hints == 0 && demonstrations == 0
        val operationAccuracy: Int? get() {
            val denied = errors.filterKeys { it != "structure" && it != "other" }.values.sum()
            val total = denied + verifiedOperations
            return if (total == 0) null else verifiedOperations * 100 / total
        }
    }

    class Progress {
        var welcome = true
            internal set
        var started = false
            internal set
        var skippedUntilFailure = false
            internal set
        var checkpoint: Checkpoint? = null
            internal set
        var graduatedAt = 0L
            internal set
        var notices = ListTag()
            internal set
        internal val results = linkedMapOf<String, Record>()
        val records: Map<String, Record> get() = results
        internal val attempts = ArrayDeque<Record>()
        val history: List<Record> get() = attempts.toList().asReversed()
        val completed: Set<String> get() = records.values.mapTo(linkedSetOf(), Record::lesson)
        internal val targets = linkedMapOf<UUID, Int>()
        val practice: Map<UUID, Int> get() = targets

        internal fun save() = CompoundTag().also { data ->
            data.putInt("Format", FORMAT)
            data.putBoolean("Welcome", welcome)
            data.putBoolean("Started", started)
            data.putBoolean("SkippedUntilFailure", skippedUntilFailure)
            data.putLong("GraduatedAt", graduatedAt)
            data.put("Notices", notices.copy())
            checkpoint?.let { saved ->
                data.put("Checkpoint", CompoundTag().also {
                    it.putInt("Version", saved.version)
                    it.putString("Lesson", saved.lesson)
                    it.putString("Mode", saved.mode.name)
                    it.put("Session", saved.session)
                    it.put("Engine", saved.engine)
                })
            }
            val history = ListTag()
            fun encoded(result: Record) = CompoundTag().also {
                    it.putString("Lesson", result.lesson)
                    it.putString("Mode", result.mode.name)
                    it.putInt("Version", result.version)
                    it.putInt("Hints", result.hints)
                    it.putInt("Score", result.score)
                    it.putLong("PassedAt", result.passedAt)
                    it.putInt("VerifiedGoals", result.verifiedGoals)
                    it.putInt("GoalCount", result.goalCount)
                    it.putInt("Corrections", result.corrections)
                    it.putInt("Demonstrations", result.demonstrations)
                    it.putInt("VerifiedOperations", result.verifiedOperations)
                    it.putBoolean("Passed", result.passed)
                    it.put("Errors", CompoundTag().also { data -> result.errors.forEach(data::putInt) })
            }
            records.values.forEach { history.add(encoded(it)) }
            data.put("Records", history)
            data.put("Attempts", ListTag().also { list -> attempts.forEach { list.add(encoded(it)) } })
            data.put("Practice", CompoundTag().also { tag -> targets.forEach { (id, stage) -> tag.putInt(id.toString(), stage) } })
        }

        companion object {
            internal fun load(data: CompoundTag): Progress {
                require(!data.contains("Format") ||
                    (data.contains("Format", Tag.TAG_INT.toInt()) && data.getInt("Format") in 0..FORMAT)) {
                    "Unsupported stellar training archive format"
                }
                return Progress().apply {
                    welcome = !data.contains("Welcome") || data.getBoolean("Welcome")
                    started = if (data.contains("Started")) data.getBoolean("Started") else !welcome
                    skippedUntilFailure = data.getBoolean("SkippedUntilFailure")
                    graduatedAt = data.getLong("GraduatedAt").coerceAtLeast(0)
                    notices = data.getList("Notices", Tag.TAG_COMPOUND.toInt())
                    if (data.contains("Checkpoint", Tag.TAG_COMPOUND.toInt())) {
                        val saved = data.getCompound("Checkpoint")
                        val lesson = saved.getString("Lesson")
                        val version = saved.getInt("Version")
                        mode(saved.getString("Mode"))?.let {
                            if (lesson.length in 1..80 && version > 0 && saved.contains("Session", Tag.TAG_COMPOUND.toInt())) {
                                checkpoint = Checkpoint(version, lesson, it, saved.getCompound("Session"), saved.getCompound("Engine"))
                            }
                        }
                    }
                    fun decode(entry: CompoundTag): Record? {
                        val lesson = entry.getString("Lesson")
                        val mode = mode(entry.getString("Mode")) ?: return null
                        if (lesson.length !in 1..80 || entry.getInt("Version") <= 0 || entry.getLong("PassedAt") <= 0) return null
                        val errors = entry.getCompound("Errors")
                        return Record(lesson, mode, entry.getInt("Version"), entry.getInt("Hints").coerceAtLeast(0),
                            entry.getInt("Score").coerceIn(0, 100), entry.getLong("PassedAt"),
                            entry.getInt("VerifiedGoals").coerceAtLeast(0), entry.getInt("GoalCount").coerceAtLeast(0),
                            entry.getInt("Corrections").coerceAtLeast(0),
                            errors.allKeys.sorted().take(16).associateWith { errors.getInt(it).coerceIn(1, 100_000) },
                            entry.getInt("Demonstrations").coerceAtLeast(0), !entry.contains("Passed") || entry.getBoolean("Passed"),
                            entry.getInt("VerifiedOperations").coerceIn(0, 100_000))
                    }
                    for (entry in data.getList("Records", Tag.TAG_COMPOUND.toInt()).takeLast(MAX_RECORDS)) {
                        decode(entry as CompoundTag)?.let { results[key(it.lesson, it.mode)] = it }
                    }
                    for (entry in data.getList("Attempts", Tag.TAG_COMPOUND.toInt()).takeLast(MAX_ATTEMPTS)) {
                        decode(entry as CompoundTag)?.let(attempts::addLast)
                    }
                    val practice = data.getCompound("Practice")
                    for (name in practice.allKeys.take(MAX_RECORDS)) {
                        val device = runCatching { UUID.fromString(name) }.getOrNull() ?: continue
                        val stage = practice.getInt(name)
                        if (stage in 0..14) targets[device] = stage
                    }
                }
            }

            private fun mode(name: String) = StellarTrainingMode.entries.firstOrNull { it.name == name }
        }
    }

    private val file = directory.resolve(account.toString() + ".dat")
    val loadFailed: Boolean
    var progress: Progress
        private set

    init {
        val loaded = try {
            if (Files.notExists(file, LinkOption.NOFOLLOW_LINKS)) Progress()
            else Progress.load(NbtIo.readCompressed(file.toFile()))
        } catch (error: Exception) {
            GTDishanhaiMod.LOGGER.warn("Unable to load stellar training archive for {}", account, error)
            null
        }
        loadFailed = loaded == null
        progress = loaded ?: Progress()
    }

    fun dismissWelcome(): Boolean {
        if (!progress.welcome) return false
        progress.welcome = false
        val skipped = !progress.started
        progress.skippedUntilFailure = skipped
        if (save()) return skipped
        progress.welcome = true
        progress.skippedUntilFailure = false
        return false
    }

    fun recordFirstFailureAfterSkip(): Boolean {
        if (!progress.skippedUntilFailure) return false
        progress.skippedUntilFailure = false
        if (save()) return true
        progress.skippedUntilFailure = true
        return false
    }

    fun beginPractice(): Boolean {
        if (loadFailed || progress.started) return false
        progress.started = true
        return true
    }

    fun restore(course: StellarTrainingCourse): Checkpoint? = progress.checkpoint?.takeIf {
        it.version == course.version && it.lesson in course.byId
    }?.let { it.copy(session = it.session.copy(), engine = it.engine.copy()) }

    fun checkpoint(course: StellarTrainingCourse, lesson: StellarTrainingLesson, engine: StellarTrainingEngine,
                   session: CompoundTag): Boolean {
        val state = Checkpoint(course.version, lesson.id, engine.mode, session.copy(), engine.checkpoint())
        if (!progress.welcome && progress.checkpoint == state) return true
        val previousWelcome = progress.welcome
        val previousCheckpoint = progress.checkpoint
        progress.welcome = false
        progress.checkpoint = state
        if (save()) return true
        progress.welcome = previousWelcome
        progress.checkpoint = previousCheckpoint
        return false
    }

    fun clearCheckpoint(): Boolean {
        if (progress.checkpoint == null) return !loadFailed
        return update { checkpoint = null }
    }

    fun rememberNotices(notices: ListTag): Boolean {
        if (progress.notices == notices) return !loadFailed
        return update { this.notices = notices.copy() }
    }

    fun complete(course: StellarTrainingCourse, lesson: StellarTrainingLesson, engine: StellarTrainingEngine,
                 verified: Boolean = false): Boolean {
        if (!engine.complete || (engine.mode == StellarTrainingMode.ASSESSMENT && (!lesson.assessment || !verified))) return false
        return update {
            val record = log(this, course, lesson, engine, true)
            val key = key(lesson.id, engine.mode)
            val old = results[key]
            if (old == null && results.size >= MAX_RECORDS) results.remove(results.keys.first())
            if (old == null || old.version != record.version || old.score <= record.score) results[key] = record
            if (engine.mode == StellarTrainingMode.ASSESSMENT && record.independent && graduatedAt == 0L)
                graduatedAt = record.passedAt
            welcome = false
            started = true
            checkpoint = null
        }
    }

    private fun update(change: Progress.() -> Unit): Boolean {
        if (loadFailed) return false
        val next = Progress.load(progress.save())
        next.change()
        if (!save(next)) return false
        progress = next
        return true
    }

    fun attempt(course: StellarTrainingCourse, lesson: StellarTrainingLesson, engine: StellarTrainingEngine) =
        update { log(this, course, lesson, engine, false) }

    private fun log(progress: Progress, course: StellarTrainingCourse, lesson: StellarTrainingLesson,
                    engine: StellarTrainingEngine, passed: Boolean): Record {
        val record = Record(lesson.id, engine.mode, course.version, engine.hintsUsed, engine.score, System.currentTimeMillis(),
            engine.completed.size, lesson.goals.size, engine.corrections, engine.errors.toMap(), engine.demonstrations,
            passed, engine.verifiedOperations)
        val last = progress.attempts.lastOrNull()
        if (!passed && last != null && record.passedAt - last.passedAt in 0..5000 &&
            last.copy(passedAt = record.passedAt) == record) return last
        if (progress.attempts.size == MAX_ATTEMPTS) progress.attempts.removeFirst()
        progress.attempts.addLast(record)
        return record
    }

    fun pinPractice(device: UUID, stage: Int?): Boolean {
        if (loadFailed) return false
        require(stage == null || stage in 0..14)
        if (progress.targets[device] == stage) return true
        if (stage != null && device !in progress.targets && progress.targets.size >= MAX_RECORDS) return false
        return update {
            if (stage == null) targets.remove(device) else targets[device] = stage
        }
    }

    private fun save(progress: Progress = this.progress): Boolean {
        if (loadFailed) return false
        try {
            Files.createDirectories(file.parent)
            val temp = Files.createTempFile(file.parent, "training-", ".tmp")
            try {
                NbtIo.writeCompressed(progress.save(), temp.toFile())
                try {
                    Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING)
                }
            } finally {
                Files.deleteIfExists(temp)
            }
        } catch (error: Exception) {
            GTDishanhaiMod.LOGGER.warn("Unable to save stellar training archive for {}", account, error)
            return false
        }
        return true
    }

    private companion object {
        const val MAX_ATTEMPTS = 64
        const val FORMAT = 1
        const val MAX_RECORDS = 512
        fun key(lesson: String, mode: StellarTrainingMode) = mode.name + "/" + lesson
    }
}
