package com.dishanhai.gt_shanhai.common.culture

import com.mojang.logging.LogUtils
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.NbtIo
import net.minecraft.nbt.NbtUtils
import net.minecraft.nbt.StringTag
import net.minecraft.nbt.Tag
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.MinecraftServer
import net.minecraft.world.level.saveddata.SavedData
import net.minecraft.world.level.storage.LevelResource
import java.io.File
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.UUID

internal class CultureHistory : SavedData() {
    data class Stamp(val count: Long, val first: Long, val last: Long, val until: Long) {
        fun advance(now: Long, cooldown: Int) = Stamp(increment(count), first, now, now + cooldown)
    }

    data class Device(val dimension: ResourceLocation, val position: Long)
    data class Awards(val archives: Set<ResourceLocation>, val achievements: Set<ResourceLocation>)
    data class Receipt(val stamp: Stamp, val awards: Awards)

    private class Person {
        val discoveries = linkedMapOf<ResourceLocation, Stamp>()
        val signals = linkedMapOf<String, Stamp>()
        val groups = linkedMapOf<String, Long>()
        val archives = linkedSetOf<ResourceLocation>()
        val achievements = linkedSetOf<ResourceLocation>()
        val memorial = ArrayDeque<GuixuMemorial.Row>()
        var unreadableMemorial: Tag? = null
    }

    private val people = linkedMapOf<UUID, Person>()
    private val world = linkedMapOf<ResourceLocation, Stamp>()
    private val devices = linkedMapOf<Device, MutableMap<ResourceLocation, Stamp>>()
    var writable = true
        private set

    fun admit(player: UUID, signal: String, tick: Long, interval: Int): Long? {
        if (!writable) return null
        val person = people.getOrPut(player, ::Person)
        val before = person.signals[signal]
        if (before != null && (tick < before.until || tick - before.last < interval)) return null
        if (before == null && person.signals.size >= MAX_SIGNALS) return null
        val after = before?.advance(tick, interval) ?: Stamp(1, tick, tick, tick + interval)
        person.signals[signal] = after
        setDirty()
        return after.count
    }

    fun signalStamp(player: UUID, signal: String): Stamp? = people[player]?.signals?.get(signal)

    fun signalCount(player: UUID, signal: String) = signalStamp(player, signal)?.count ?: 0

    /** Called after the existing signal has been admitted. The signal already marked the save dirty. */
    fun recordMemorial(player: UUID, row: GuixuMemorial.Row) {
        val person = people.getValue(player)
        if (person.unreadableMemorial != null) return
        if (person.memorial.size == GuixuMemorial.LIMIT) person.memorial.removeFirst()
        person.memorial.addLast(row)
    }

    fun signalUntil(player: UUID, signal: String, interval: Int): Long {
        val stamp = people[player]?.signals?.get(signal) ?: return 0
        return maxOf(stamp.until, stamp.last + interval)
    }

    fun stamp(scope: CultureScope, player: UUID, device: Device?, id: ResourceLocation): Stamp? =
        when (scope) {
            CultureScope.PLAYER -> people[player]?.discoveries?.get(id)
            CultureScope.DEVICE -> devices[device]?.get(id)
            CultureScope.WORLD -> world[id]
        }

    fun groupUntil(player: UUID, group: String) = people[player]?.groups?.get(group) ?: 0

    fun discoveries(player: UUID): Map<ResourceLocation, Stamp> =
        people[player]?.discoveries?.toMap() ?: emptyMap()

    fun awards(player: UUID): Awards = people[player]?.let {
        Awards(it.archives.toSet(), it.achievements.toSet())
    } ?: Awards(emptySet(), emptySet())

    fun hasArchive(player: UUID, id: ResourceLocation) = people[player]?.archives?.contains(id) == true
    fun hasAchievement(player: UUID, id: ResourceLocation) = people[player]?.achievements?.contains(id) == true

    fun complete(entry: CultureEntry, player: UUID, device: Device?, tick: Long): Receipt? {
        if (!writable) return null
        val person = people.getOrPut(player, ::Person)
        if (entry.id !in person.discoveries && person.discoveries.size >= MAX_DISCOVERIES) return null
        val scoped = when (entry.scope) {
            CultureScope.PLAYER -> person.discoveries
            CultureScope.WORLD -> world
            CultureScope.DEVICE -> {
                val key = device ?: return null
                if (key !in devices && devices.size >= MAX_DEVICES) return null
                devices[key] ?: linkedMapOf()
            }
        }
        val before = scoped[entry.id]
        if (before != null && (entry.once || tick < before.until || tick - before.last < entry.cooldown)) return null
        if (before == null && scoped.size >= MAX_DISCOVERIES) return null
        val group = entry.group
        if (group != null && groupUntil(player, group) > tick) return null

        val archives = entry.archives - person.archives
        val achievements = entry.achievements - person.achievements
        if (person.archives.size + archives.size > MAX_AWARDS ||
            person.achievements.size + achievements.size > MAX_AWARDS) return null

        if (group != null) {
            if (group !in person.groups && person.groups.size >= MAX_GROUPS) {
                person.groups.entries.removeIf { it.value <= tick }
            }
            if (group !in person.groups && person.groups.size >= MAX_GROUPS) return null
            person.groups[group] = tick + entry.groupCooldown
        }
        val after = before?.advance(tick, entry.cooldown) ?: Stamp(1, tick, tick, tick + entry.cooldown)
        scoped[entry.id] = after
        if (entry.scope == CultureScope.DEVICE) devices.putIfAbsent(requireNotNull(device), scoped)
        val personal = if (scoped === person.discoveries) after else {
            val personalStamp = person.discoveries[entry.id]?.advance(tick, entry.cooldown) ?: after.copy(count = 1)
            person.discoveries[entry.id] = personalStamp
            personalStamp
        }
        person.archives.addAll(archives)
        person.achievements.addAll(achievements)
        setDirty()
        return Receipt(personal, Awards(archives, achievements))
    }

    override fun save(tag: CompoundTag): CompoundTag {
        tag.putInt("version", VERSION)
        tag.put("world", writeStamps(world) { it.toString() })
        tag.put("devices", ListTag().apply {
            devices.forEach { (key, entries) ->
                add(CompoundTag().apply {
                    putString("dimension", key.dimension.toString())
                    putLong("position", key.position)
                    put("events", writeStamps(entries) { it.toString() })
                })
            }
        })
        tag.put("players", ListTag().apply {
            people.forEach { (id, person) ->
                add(CompoundTag().apply {
                    putUUID("player", id)
                    put("events", writeStamps(person.discoveries) { it.toString() })
                    put("signals", writeStamps(person.signals) { it })
                    put("archives", writeIds(person.archives))
                    put("achievements", writeIds(person.achievements))
                    put("groups", CompoundTag().apply { person.groups.forEach { (key, value) -> putLong(key, value) } })
                    val memorial = person.unreadableMemorial?.copy()
                        ?: person.memorial.takeIf { it.isNotEmpty() }?.let(GuixuMemorial::write)
                    if (memorial != null) put(GuixuMemorial.FIELD, memorial)
                })
            }
        })
        return tag
    }

    override fun save(file: File) {
        if (!writable || !isDirty) return
        val destination = file.toPath().toAbsolutePath()
        try {
            val temporary = Files.createTempFile(destination.parent, "$NAME-", ".tmp")
            try {
                val tag = CompoundTag()
                tag.put("data", save(CompoundTag()))
                NbtUtils.addCurrentDataVersion(tag)
                NbtIo.writeCompressed(tag, temporary.toFile())
                FileChannel.open(temporary, StandardOpenOption.WRITE).use { it.force(true) }
                Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                setDirty(false)
            } finally {
                Files.deleteIfExists(temporary)
            }
        } catch (error: IOException) {
            LOGGER.error("Could not save culture progress to {}", destination, error)
        } catch (error: SecurityException) {
            LOGGER.error("Access denied while saving culture progress to {}", destination, error)
        }
    }

    companion object {
        private val LOGGER = LogUtils.getLogger()
        private const val VERSION = 1
        private const val NAME = "gt_shanhai_culture"
        private const val MAX_SIGNALS = 4096
        private const val MAX_DISCOVERIES = 4096
        private const val MAX_GROUPS = 1024
        private const val MAX_DEVICES = 65_536
        const val MAX_AWARDS = 1024

        fun get(server: MinecraftServer): CultureHistory =
            server.overworld().dataStorage.computeIfAbsent(::load, {
                val destination = file(server).toPath()
                CultureHistory().also {
                    if (!Files.notExists(destination)) {
                        LOGGER.error("Culture save {} could not be loaded; progress is read-only", destination)
                        it.writable = false
                    }
                }
            }, NAME)

        fun file(server: MinecraftServer): File =
            server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("$NAME.dat").toFile()

        /** Read only the committed file, off the server and client threads. */
        fun readMemorial(file: File, player: UUID): GuixuMemorial.Snapshot = try {
            if (Files.notExists(file.toPath())) GuixuMemorial.Snapshot(GuixuMemorial.State.MISSING)
            else {
                val root = NbtIo.readCompressed(file).get("data") as? CompoundTag
                if (root == null) GuixuMemorial.Snapshot(GuixuMemorial.State.FAILED)
                else memorialFromTag(root, player)
            }
        } catch (failure: IOException) {
            LOGGER.warn("Could not read the Guixu memorial from {}", file, failure)
            GuixuMemorial.Snapshot(GuixuMemorial.State.FAILED)
        } catch (failure: RuntimeException) {
            LOGGER.warn("Invalid Guixu memorial source {}", file, failure)
            GuixuMemorial.Snapshot(GuixuMemorial.State.FAILED)
        }

        fun memorialFromTag(root: CompoundTag, player: UUID): GuixuMemorial.Snapshot {
            val failed = GuixuMemorial.Snapshot(GuixuMemorial.State.FAILED)
            if (!root.contains("version", Tag.TAG_INT.toInt())) return failed
            if (root.getInt("version") != VERSION) return GuixuMemorial.Snapshot(GuixuMemorial.State.INCOMPATIBLE)
            val players = root.get("players") as? ListTag ?: return failed
            if (players.isNotEmpty() && players.elementType != Tag.TAG_COMPOUND) return failed
            val person = players.asSequence().filterIsInstance<CompoundTag>()
                .firstOrNull { it.hasUUID("player") && it.getUUID("player") == player }
                ?: return GuixuMemorial.Snapshot(GuixuMemorial.State.EMPTY)
            val signals = hashMapOf<String, Stamp>()
            val discoveries = hashMapOf<ResourceLocation, Stamp>()
            val archives = hashSetOf<ResourceLocation>()
            val signalIds = GuixuMemorial.Kind.entries.map { CultureEvents.signal("guixu_operation", it.key) }.toSet()
            val discoveryIds = GuixuMemorial.Kind.entries.mapNotNull { it.discoveryId }.associateBy(ResourceLocation::toString)
            val signalsComplete = readStamps(person, "signals", MAX_SIGNALS, signals, strict = true) { it.takeIf(signalIds::contains) }
            val discoveriesComplete = readStamps(person, "events", MAX_DISCOVERIES, discoveries, strict = true, key = discoveryIds::get)
            val archivesComplete = readIds(person, "archives", archives)
            val journal = readJournal(person)
            val readable = if (journal.failure == null && !(signalsComplete && discoveriesComplete && archivesComplete))
                journal.copy(failure = GuixuMemorial.State.FAILED) else journal
            return GuixuMemorial.project(readable, signals, discoveries, archives)
        }

        private fun readJournal(person: CompoundTag): GuixuMemorial.Journal {
            val entry = person.get(GuixuMemorial.FIELD) ?: return GuixuMemorial.Journal()
            return if (entry is CompoundTag) GuixuMemorial.read(entry)
                else GuixuMemorial.Journal(failure = GuixuMemorial.State.FAILED)
        }

        fun load(tag: CompoundTag): CultureHistory {
            val result = CultureHistory()
            if (tag.getInt("version") != VERSION) {
                LOGGER.error("Unsupported culture save version {} in {}; culture progress is read-only", tag.getInt("version"), NAME)
                result.writable = false
                return result
            }
            if (listOf("world", "devices", "players").any { !tag.contains(it, Tag.TAG_LIST.toInt()) }) {
                LOGGER.error("Culture save {} has invalid sections; progress is read-only", NAME)
                result.writable = false
                return result
            }
            readStamps(tag, "world", MAX_DISCOVERIES, result.world, key = ::savedId)
            val devices = tag.getList("devices", Tag.TAG_COMPOUND.toInt())
            for (index in 0 until minOf(devices.size, MAX_DEVICES)) {
                val source = devices.getCompound(index)
                val dimension = savedId(source.getString("dimension")) ?: continue
                if (!source.contains("position", Tag.TAG_LONG.toInt())) continue
                val events = linkedMapOf<ResourceLocation, Stamp>()
                readStamps(source, "events", MAX_DISCOVERIES, events, key = ::savedId)
                if (events.isNotEmpty()) result.devices[Device(dimension, source.getLong("position"))] = events
            }
            val players = tag.getList("players", Tag.TAG_COMPOUND.toInt())
            for (index in players.indices) {
                val source = players.getCompound(index)
                if (!source.hasUUID("player")) continue
                val person = Person()
                readStamps(source, "events", MAX_DISCOVERIES, person.discoveries, key = ::savedId)
                readStamps(source, "signals", MAX_SIGNALS, person.signals) { it.takeIf { key -> key.isNotEmpty() && key.length <= 384 } }
                readIds(source, "archives", person.archives)
                readIds(source, "achievements", person.achievements)
                val memorial = readJournal(source)
                if (memorial.failure == null) person.memorial.addAll(memorial.rows)
                else person.unreadableMemorial = source.get(GuixuMemorial.FIELD)?.copy()
                val groups = source.getCompound("groups")
                groups.allKeys.asSequence().filter { it.length in 1..160 }.take(MAX_GROUPS)
                    .forEach { person.groups[it] = groups.getLong(it).coerceAtLeast(0) }
                result.people[source.getUUID("player")] = person
            }
            return result
        }

        private fun increment(value: Long): Long = if (value == Long.MAX_VALUE) value else value + 1

        private fun savedId(value: String): ResourceLocation? =
            if (value.length in 1..192 && ':' in value) ResourceLocation.tryParse(value) else null

        private fun <K> writeStamps(entries: Map<K, Stamp>, key: (K) -> String) = ListTag().apply {
            entries.forEach { (id, stamp) ->
                add(CompoundTag().apply {
                    putString("id", key(id))
                    putLong("count", stamp.count)
                    putLong("first", stamp.first)
                    putLong("last", stamp.last)
                    putLong("until", stamp.until)
                })
            }
        }

        private fun <K> readStamps(tag: CompoundTag, field: String, cap: Int, output: MutableMap<K, Stamp>,
                                   strict: Boolean = false, key: (String) -> K?): Boolean {
            val source = tag.get(field) ?: return true
            val list = source as? ListTag ?: return false
            if (list.isNotEmpty() && list.elementType != Tag.TAG_COMPOUND) return false
            var complete = list.size <= cap
            val seen = if (strict) HashSet<K>() else null
            for (index in 0 until minOf(list.size, cap)) {
                val entry = list.getCompound(index)
                val id = key(entry.getString("id")) ?: continue
                if (seen?.add(id) == false) {
                    output.remove(id)
                    complete = false
                    continue
                }
                val hasTimestamps = entry.contains("count", Tag.TAG_LONG.toInt()) &&
                    entry.contains("first", Tag.TAG_LONG.toInt()) && entry.contains("last", Tag.TAG_LONG.toInt())
                val count = entry.getLong("count")
                val first = entry.getLong("first")
                val last = entry.getLong("last")
                if (!hasTimestamps || count <= 0 || first < 0 || last < first || (strict && count == 1L && first != last)) {
                    complete = false
                    continue
                }
                val previous = output[id]
                if (previous == null || count > previous.count) {
                    output[id] = Stamp(count, first, last, maxOf(last, entry.getLong("until")))
                }
            }
            return complete
        }

        private fun writeIds(ids: Set<ResourceLocation>) = ListTag().apply {
            ids.forEach { add(StringTag.valueOf(it.toString())) }
        }

        private fun readIds(tag: CompoundTag, field: String, output: MutableSet<ResourceLocation>): Boolean {
            val source = tag.get(field) ?: return true
            val list = source as? ListTag ?: return false
            if (list.isNotEmpty() && list.elementType != Tag.TAG_STRING) return false
            var complete = list.size <= MAX_AWARDS
            for (index in 0 until minOf(list.size, MAX_AWARDS)) {
                val id = savedId(list.getString(index))
                if (id == null) complete = false else output.add(id)
            }
            return complete
        }
    }
}
