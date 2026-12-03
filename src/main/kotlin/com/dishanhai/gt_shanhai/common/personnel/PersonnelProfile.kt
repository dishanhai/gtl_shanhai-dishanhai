// Author: dishanhai
package com.dishanhai.gt_shanhai.common.personnel

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.common.time.replay.ReplaySaveGuard
import com.mojang.datafixers.DataFixer
import net.minecraft.SharedConstants
import net.minecraft.Util
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.NbtIo
import net.minecraft.nbt.NbtUtils
import net.minecraft.nbt.StringTag
import net.minecraft.nbt.Tag
import net.minecraft.server.MinecraftServer
import net.minecraft.world.level.saveddata.SavedData
import net.minecraft.world.level.storage.DimensionDataStorage
import net.minecraft.world.level.storage.LevelResource
import java.io.File
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.UUID
import java.util.WeakHashMap
import java.util.concurrent.CompletableFuture

internal enum class OnboardingPhase {
    WELCOME_PENDING, IDENTITY_REGISTERED, DECLARATION_CONFIRMED, CREDENTIAL_ISSUED,
    TERMINAL_INITIALIZED, TRAINING_IN_PROGRESS, ONBOARDING_COMPLETED
}

internal class PersonnelProfile(
    val playerId: UUID,
    var name: String,
    val firstEntry: Long,
    val entryKind: String,
    val legacy: Boolean
) {
    var phase = OnboardingPhase.WELCOME_PENDING
        private set
    var alias = ""
    var welcomed = false
    var deferred = false
    var paused = false
    var completedAt = 0L
    var trainedAt = 0L
    var trainingCarePending = false
    var lastExit = 0L
    var firstDeath = false
    var rank = "trainee"
    var department = "employee_services"
    val qualifications = linkedSetOf<String>()
    val milestones = CompoundTag()
    val history = CompoundTag()
    val training = CompoundTag()
    val trainingEvidence = CompoundTag()
    val trainingRuns = ListTag()
    val retries = CompoundTag()
    val promotions = ListTag()
    val courses = CompoundTag()
    val honors = CompoundTag()
    val reports = CompoundTag()
    val career = CompoundTag()
    private val journalData = CompoundTag()
    val journal by lazy(LazyThreadSafetyMode.NONE) { PersonnelEventJournal(journalData, playerId) }

    fun advance(target: OnboardingPhase, now: Long): Boolean {
        if (target.ordinal != phase.ordinal + 1) return false
        phase = target
        if (!history.contains(target.name)) history.putLong(target.name, now)
        if (target == OnboardingPhase.ONBOARDING_COMPLETED && completedAt == 0L) completedAt = now
        return true
    }

    fun resetTraining(now: Long): Boolean {
        if (phase != OnboardingPhase.ONBOARDING_COMPLETED && phase != OnboardingPhase.TRAINING_IN_PROGRESS) return false
        if (phase == OnboardingPhase.TRAINING_IN_PROGRESS && !paused && training.isEmpty) return false
        if (!training.isEmpty) {
            while (trainingRuns.size >= 8) trainingRuns.removeAt(0)
            trainingRuns.add(CompoundTag().apply {
                putLong("archivedAt", now)
                putBoolean("closed", phase == OnboardingPhase.ONBOARDING_COMPLETED)
                put("training", training.copy())
                put("trainingEvidence", trainingEvidence.copy())
                put("retries", retries.copy())
            })
        }
        phase = OnboardingPhase.TRAINING_IN_PROGRESS
        paused = false
        training.allKeys.toList().forEach(training::remove)
        trainingEvidence.allKeys.toList().forEach(trainingEvidence::remove)
        retries.allKeys.toList().forEach(retries::remove)
        return true
    }

    fun recordTraining(step: String, status: String, now: Long): Boolean {
        if (phase != OnboardingPhase.TRAINING_IN_PROGRESS || paused || isResolved(step)) return false
        training.putString(step, status)
        if (isResolved(step)) trainingEvidence.putLong(step, now)
        return true
    }

    fun skipTraining(step: String, now: Long): Boolean {
        if (phase != OnboardingPhase.TRAINING_IN_PROGRESS || isResolved(step)) return false
        training.putString(step, "SKIPPED")
        trainingEvidence.putLong(step, now)
        return true
    }

    fun isResolved(step: String) = training.getString(step) in RESOLVED

    fun finishTraining(steps: List<TrainingRuntime.Step>, now: Long): Boolean {
        if (phase != OnboardingPhase.TRAINING_IN_PROGRESS || steps.isEmpty() || steps.any { !isResolved(it.id) }) return false
        if (steps.any { it.authoritative } && steps.all {
                training.getString(it.id) == if (it.authoritative) "PASSED" else "OBSERVED"
            } && trainedAt == 0L) trainedAt = now
        advance(OnboardingPhase.ONBOARDING_COMPLETED, now)
        paused = false
        return true
    }

    fun snapshot(worldId: UUID): CompoundTag = CompoundTag().apply {
        putString("worldId", worldId.toString())
        putString("employeeId", if (phase >= OnboardingPhase.IDENTITY_REGISTERED)
            "UU-${worldId.toString().take(8)}-$playerId".uppercase(java.util.Locale.ROOT) else "")
        putString("name", name)
        putString("alias", alias)
        putString("phase", phase.name)
        putString("entryKind", entryKind)
        putLong("firstEntry", firstEntry)
        putBoolean("legacy", legacy)
        putBoolean("welcomed", welcomed)
        putBoolean("deferred", deferred)
        putBoolean("paused", paused)
        putLong("completedAt", completedAt)
        putLong("trainedAt", trainedAt)
        putString("rank", rank)
        putString("department", department)
        put("training", training.copy())
        put("trainingEvidence", trainingEvidence.copy())
        put("trainingRuns", trainingRuns.copy())
        put("retries", retries.copy())
        put("history", history.copy())
        put("promotions", promotions.copy())
        put("qualifications", strings(qualifications))
        put("milestones", strings(milestones.allKeys.sorted()))
        put("milestoneTimes", milestones.copy())
    }

    fun save(worldId: UUID): CompoundTag = snapshot(worldId).apply {
        remove("worldId")
        remove("employeeId")
        remove("milestones")
        putUUID("player", playerId)
        putLong("lastExit", lastExit)
        putBoolean("firstDeath", firstDeath)
        put("courses", courses.copy())
        put("honors", honors.copy())
        put("reports", reports.copy())
        put("career", career.copy())
        put("journal", journalData.copy())
    }

    companion object {
        private val RESOLVED = setOf("PASSED", "OBSERVED", "SKIPPED")
        private fun strings(items: Iterable<String>) = ListTag().apply { items.forEach { add(StringTag.valueOf(it)) } }

        fun load(tag: CompoundTag): PersonnelProfile? {
            if (!tag.hasUUID("player")) return null
            return PersonnelProfile(tag.getUUID("player"), tag.getString("name"), tag.getLong("firstEntry"),
                tag.getString("entryKind"), tag.getBoolean("legacy")).apply {
                history.merge(tag.getCompound("history"))
                phase = OnboardingPhase.entries.firstOrNull { it.name == tag.getString("phase") }
                    ?: OnboardingPhase.entries.lastOrNull { history.getLong(it.name) > 0L }
                    ?: OnboardingPhase.WELCOME_PENDING
                alias = tag.getString("alias").take(32)
                welcomed = tag.getBoolean("welcomed") || phase > OnboardingPhase.WELCOME_PENDING
                deferred = tag.getBoolean("deferred")
                paused = tag.getBoolean("paused")
                completedAt = tag.getLong("completedAt").coerceAtLeast(0)
                trainedAt = tag.getLong("trainedAt").coerceAtLeast(0)
                lastExit = tag.getLong("lastExit")
                firstDeath = tag.getBoolean("firstDeath")
                rank = tag.getString("rank").ifEmpty { rank }
                department = tag.getString("department").ifEmpty { department }
                qualifications.addAll(tag.getList("qualifications", Tag.TAG_STRING.toInt()).map { it.asString })
                milestones.merge(tag.getCompound("milestoneTimes"))
                training.merge(tag.getCompound("training"))
                trainingEvidence.merge(tag.getCompound("trainingEvidence"))
                trainingRuns.addAll(tag.getList("trainingRuns", Tag.TAG_COMPOUND.toInt()).takeLast(8))
                retries.merge(tag.getCompound("retries"))
                promotions.addAll(tag.getList("promotions", Tag.TAG_COMPOUND.toInt()).takeLast(48))
                courses.merge(tag.getCompound("courses"))
                honors.merge(tag.getCompound("honors"))
                reports.merge(tag.getCompound("reports"))
                career.merge(tag.getCompound("career"))
                journalData.merge(tag.getCompound("journal"))
                if (phase == OnboardingPhase.ONBOARDING_COMPLETED && completedAt == 0L) {
                    completedAt = history.getLong(phase.name).takeIf { it > 0 } ?: firstEntry.coerceAtLeast(1)
                }
            }
        }
    }
}

/** An overworld SavedData shared by all dimensions. Future formats stay read-only. */
internal class PersonnelRegistry(
    val worldId: UUID = UUID.randomUUID(),
    private val unreadable: CompoundTag? = null
) : SavedData() {
    val available get() = unreadable == null
    var archiveDurable = true
        private set
    val profiles = linkedMapOf<UUID, PersonnelProfile>()
    private var nextRecoveryTick = 0
    private val recoveryListeners = linkedMapOf<UUID, () -> Unit>()
    val recovering get() = recoveryListeners.isNotEmpty()

    fun commitArchive(server: MinecraftServer): Boolean {
        save(path(server))
        return archiveDurable
    }

    /** Read an externally restored archive off-thread, then install it into SavedData on the server thread. */
    fun recover(server: MinecraftServer, playerId: UUID, completed: () -> Unit): Boolean {
        if (recovering) {
            recoveryListeners[playerId] = completed
            return true
        }
        if (server.tickCount < nextRecoveryTick) return false
        nextRecoveryTick = server.tickCount + 100
        recoveryListeners[playerId] = completed
        val version = SharedConstants.getCurrentVersion().dataVersion.version
        val file = path(server)
        val fixer = server.fixerUpper
        Util.ioPool().execute {
            val restored = readArchive(file, fixer, version, createIfMissing = false).takeIf { it.available }
            server.execute {
                val listeners = recoveryListeners.values.toList()
                recoveryListeners.clear()
                if (server.isRunning) {
                    if (restored != null && ReplaySaveGuard.allowsMutation() && get(server) === this) {
                        server.overworld().dataStorage.set(ID, restored)
                    }
                    listeners.forEach { it() }
                }
            }
        }
        return true
    }

    override fun save(tag: CompoundTag): CompoundTag {
        unreadable?.let { return it.copy() }
        tag.putInt("schema", SCHEMA)
        tag.putUUID("world", worldId)
        tag.put("profiles", ListTag().apply { profiles.values.forEach { add(it.save(worldId)) } })
        return tag
    }

    override fun save(file: File) {
        if (!available || !isDirty || !ReplaySaveGuard.allowsMutation()) return
        archiveDurable = false
        val destination = file.toPath().toAbsolutePath()
        try {
            Files.createDirectories(destination.parent)
            val temporary = Files.createTempFile(destination.parent, ID, ".tmp")
            try {
                val root = CompoundTag()
                root.put("data", save(CompoundTag()))
                NbtUtils.addCurrentDataVersion(root)
                NbtIo.writeCompressed(root, temporary.toFile())
                FileChannel.open(temporary, StandardOpenOption.WRITE).use { it.force(true) }
                Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                setDirty(false)
            } finally {
                Files.deleteIfExists(temporary)
            }
            archiveDurable = true
        } catch (failure: IOException) {
            GTDishanhaiMod.LOGGER.error("Could not save personnel records to {}", destination, failure)
        } catch (failure: SecurityException) {
            GTDishanhaiMod.LOGGER.error("Access denied while saving personnel records to {}", destination, failure)
        }
    }

    companion object {
        const val SCHEMA = 2
        private const val ID = "gt_shanhai_personnel"
        private val startupLoads = WeakHashMap<MinecraftServer, CompletableFuture<PersonnelRegistry>>()

        private fun path(server: MinecraftServer) = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("$ID.dat").toFile()

        /** Workers own their reader and result until installation in the overworld's SavedData cache. */
        fun preload(server: MinecraftServer) {
            val file = path(server)
            val version = SharedConstants.getCurrentVersion().dataVersion.version
            val fixer = server.fixerUpper
            startupLoads[server] = CompletableFuture.supplyAsync(
                { readArchive(file, fixer, version, createIfMissing = true) }, Util.ioPool())
        }

        fun finishPreload(server: MinecraftServer, installed: () -> Unit) {
            val pending = startupLoads[server] ?: return
            pending.thenAccept { archive ->
                server.execute {
                    if (startupLoads[server] !== pending || !server.isRunning) return@execute
                    server.overworld().dataStorage.set(ID, archive)
                    startupLoads.remove(server)
                    installed()
                }
            }
        }

        fun discardPreload(server: MinecraftServer) {
            startupLoads.remove(server)
        }

        fun get(server: MinecraftServer): PersonnelRegistry? {
            if (startupLoads.containsKey(server)) return null
            return server.overworld().dataStorage.computeIfAbsent(::load, {
                val path = path(server).toPath()
                if (Files.notExists(path)) PersonnelRegistry() else {
                    GTDishanhaiMod.LOGGER.error("Personnel records could not be read from {}. Keeping the original file.", path)
                    PersonnelRegistry(unreadable = CompoundTag())
                }
            }, ID)
        }

        internal fun readArchive(file: File, fixer: DataFixer, version: Int, createIfMissing: Boolean): PersonnelRegistry {
            try {
                if (createIfMissing && Files.notExists(file.toPath())) return PersonnelRegistry()
                val storage = DimensionDataStorage(file.parentFile, fixer)
                return load(storage.readTagFromDisk(ID, version).getCompound("data"))
            } catch (failure: Exception) {
                GTDishanhaiMod.LOGGER.error("Personnel records could not be read from {}. Keeping the original file.", file, failure)
                return PersonnelRegistry(unreadable = CompoundTag())
            }
        }

        fun load(tag: CompoundTag): PersonnelRegistry {
            val schema = tag.getInt("schema")
            val entries = tag.get("profiles") as? ListTag
            val employeeIds = HashSet<UUID>()
            if (schema !in 0..SCHEMA || (tag.contains("schema") && !tag.contains("schema", Tag.TAG_ANY_NUMERIC.toInt())) ||
                (tag.contains("world") && !tag.hasUUID("world")) || entries == null ||
                entries.any { it !is CompoundTag || !it.hasUUID("player") || !employeeIds.add(it.getUUID("player")) }) {
                GTDishanhaiMod.LOGGER.error("Personnel records have an unsupported schema or invalid world/profile records.")
                return PersonnelRegistry(unreadable = tag.copy())
            }
            val sameWorld = tag.hasUUID("world")
            return PersonnelRegistry(if (sameWorld) tag.getUUID("world") else UUID.randomUUID()).apply {
                for (entry in entries) {
                    val profile = checkNotNull(PersonnelProfile.load(entry as CompoundTag))
                    profiles[profile.playerId] = profile
                }
                if (!sameWorld || schema < SCHEMA) setDirty()
            }
        }
    }
}
