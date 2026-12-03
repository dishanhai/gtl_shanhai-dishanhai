// Author: dishanhai
package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.common.machine.starlifter.NexusVisits
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig as Config
import com.dishanhai.uge.GuideDestination
import com.dishanhai.uge.GuideId
import com.google.gson.GsonBuilder
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.resolver.ServerAddress
import net.minecraft.network.Connection
import net.minecraft.world.level.storage.LevelResource
import net.minecraftforge.fml.loading.FMLPaths
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.WeakHashMap
import java.lang.ref.WeakReference
import java.util.concurrent.CompletableFuture

internal object NexusPersonalWorkspace {
    internal data class Scope(val account: UUID, val key: String, val durable: Boolean = true) {
        companion object {
            fun world(account: UUID, path: Path) = Scope(account, "world-${digest(path.toAbsolutePath().normalize().toString())}")

            fun server(account: UUID, address: String): Scope {
                val parsed = ServerAddress.parseString(address)
                return Scope(account, "server-${digest("${parsed.host.lowercase(Locale.ROOT)}:${parsed.port}")}")
            }

            private fun digest(value: String) = MessageDigest.getInstance("SHA-256")
                .digest(value.toByteArray(Charsets.UTF_8)).toHexString()
        }
    }

    internal data class Position(val target: String, val locale: String, val view: String, val pixels: Double,
                                 val block: String? = null, val textHash: Int? = null, val character: Int = 0,
                                 val displacement: Double = 0.0, val progress: Float? = null)
    internal data class Folder(val id: String, val name: String, val entries: List<String> = emptyList())
    internal data class Entries(val recent: List<String> = emptyList(), val favorites: List<String> = emptyList(),
                                val positions: List<Position> = emptyList(), val folders: List<Folder> = emptyList(),
                                val queries: List<String> = emptyList(), val last: String? = null,
                                val legacyImported: Boolean = false) {
        fun withVisit(target: String) = copy(recent = (listOf(target) + recent.filterNot { it == target }).take(MAX_RECENT))

        fun withPosition(position: Position): Entries {
            val same = samePosition(position.target, position.locale, position.view)
            if (positions.firstOrNull(same) == position) return this
            return copy(positions = (listOf(position) + positions.filterNot(same)).take(MAX_POSITIONS))
        }

        fun withLegacy(legacy: Entries) = copy(
            recent = (recent + legacy.recent).distinct().take(MAX_RECENT),
            favorites = (legacy.favorites + favorites).distinct().takeLast(MAX_FAVORITES),
            positions = (positions + legacy.positions).distinctBy { Triple(it.target, it.locale, it.view) }.take(MAX_POSITIONS),
            last = last ?: legacy.last,
            legacyImported = true
        )
    }

    private data class Store(val version: Int, val entries: Entries)
    private val gson = GsonBuilder().disableHtmlEscaping().create()
    private val empty = Entries()
    private val profiles = WeakHashMap<Scope, WeakReference<Profile>>()
    private val connectedScopes = WeakHashMap<Connection, Scope>()
    private var active: Profile? = null

    internal class Profile(val scope: Scope, private val path: Path?) {
        @Volatile private var entries: Entries? = null
        @Volatile private var revision = 0L
        @Volatile private var readFailed = false
        @Volatile private var writeFailed = false
        private var pending = CompletableFuture.completedFuture<Void>(null)
        private val beforeLoad = mutableListOf<(Entries) -> Entries>()

        init {
            CompletableFuture.runAsync({
                val loaded = try {
                    path?.let(::read) ?: empty
                } catch (error: Exception) {
                    GTDishanhaiMod.LOGGER.warn("Unable to read UKN personal workspace {}", path, error)
                    readFailed = true
                    empty
                }
                synchronized(this) {
                    val updated = if (readFailed) loaded else beforeLoad.fold(loaded) { value, edit -> edit(value) }
                    beforeLoad.clear()
                    entries = updated
                    revision++
                    if (loaded != updated) enqueueWrite(updated)
                }
            }, Util.ioPool())
        }

        fun revision() = revision
        fun loading() = entries == null
        fun failed() = readFailed || writeFailed
        fun state() = entries ?: empty
        fun recent() = state().recent.mapNotNull(::destination)
        fun favorites() = state().favorites.mapNotNull(::destination)
        fun continueReading() = sequenceOf(state().last).filterNotNull().plus(state().recent.asSequence())
            .mapNotNull(::destination).firstOrNull(GuideResources.library::canOpen)

        @Synchronized
        fun edit(change: (Entries) -> Entries) {
            if (readFailed) return
            val before = entries
            if (before == null) {
                beforeLoad += change
                return
            }
            val updated = change(before)
            if (updated == before) return
            entries = updated
            revision++
            enqueueWrite(updated)
        }

        private fun enqueueWrite(snapshot: Entries) {
            if (path != null) pending = pending.thenRunAsync({ write(snapshot) }, Util.ioPool())
        }

        private fun write(snapshot: Entries) {
            val file = requireNotNull(path)
            try {
                Files.createDirectories(file.parent)
                val temp = Files.createTempFile(file.parent, "ukn-", ".json")
                try {
                    Files.newBufferedWriter(temp).use { gson.toJson(Store(VERSION, snapshot), it) }
                    try {
                        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                    } catch (_: AtomicMoveNotSupportedException) {
                        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING)
                    }
                } finally {
                    Files.deleteIfExists(temp)
                }
                writeFailed = false
            } catch (error: Exception) {
                GTDishanhaiMod.LOGGER.warn("Unable to save UKN personal workspace {}", file, error)
                writeFailed = true
            }
        }

        @Synchronized
        fun retry() {
            if (writeFailed) enqueueWrite(state())
        }

        @Synchronized
        fun afterSave(done: (Boolean) -> Unit) {
            pending.whenCompleteAsync({ _, error -> done(error == null && !failed()) }, Minecraft.getInstance())
        }

        fun retryable() = writeFailed

        fun toggleFavorite(key: String) {
            if (destination(key) == null) return
            edit { value -> value.copy(favorites = if (key in value.favorites) value.favorites - key
                else (value.favorites + key).takeLast(MAX_FAVORITES)) }
        }

        fun createFolder(name: String): Boolean {
            val label = name.trim().take(40)
            val prior = state().folders
            if (label.isEmpty() || loading() || failed()) return false
            edit { value ->
                if (value.folders.size >= MAX_FOLDERS || value.folders.any { it.name.equals(label, true) }) value
                else value.copy(folders = value.folders + Folder(UUID.randomUUID().toString(), label))
            }
            return state().folders != prior
        }

        fun renameFolder(id: String, name: String) {
            val label = name.trim().take(40)
            if (label.isEmpty()) return
            edit { value ->
                if (value.folders.any { it.id != id && it.name.equals(label, true) }) value
                else value.copy(folders = value.folders.map { if (it.id == id) it.copy(name = label) else it })
            }
        }

        fun toggleMember(id: String, key: String) {
            if (destination(key) == null) return
            edit { value ->
                value.copy(folders = value.folders.map { folder ->
                    if (folder.id != id) folder else folder.copy(entries = if (key in folder.entries) folder.entries - key
                        else (folder.entries + key).takeLast(MAX_FAVORITES))
                })
            }
        }

        fun removeFolder(id: String) = edit { value -> value.copy(folders = value.folders.filterNot { it.id == id }) }
    }

    fun current(): Profile {
        val client = Minecraft.getInstance()
        val account = NexusVisits.account()
        val network = client.connection?.connection
        val world = client.singleplayerServer?.takeIf { client.level != null }?.getWorldPath(LevelResource.ROOT)
        val remote = client.currentServer?.ip?.takeIf { it.isNotBlank() }
        val scope = when {
            world != null -> Scope.world(account, world)
            network != null && remote != null -> Scope.server(account, remote)
            network != null -> connectedScopes.getOrPut(network) { Scope(account, "session-${UUID.randomUUID()}", false) }
            else -> Scope(account, "offline")
        }
        if (active?.scope == scope) return requireNotNull(active)
        return (profiles[scope]?.get() ?: Profile(scope, if (scope.durable) FMLPaths.CONFIGDIR.get()
            .resolve("gt_shanhai/ukn-workspaces/${scope.account}/${scope.key}.json") else null).also {
            profiles[scope] = WeakReference(it)
        }).also { active = it }
    }

    fun recent() = current().recent()
    fun favorites() = current().favorites()
    fun continueReading() = current().continueReading()
    fun loading() = current().loading()

    fun destination(raw: String): GuideDestination? = runCatching {
        require(raw.length <= 512)
        GuideDestination(GuideId.parse(raw.substringBefore('#')),
            raw.substringAfter('#', "").ifEmpty { null })
    }.getOrNull()

    fun samePosition(target: String, locale: String, view: String): (Position) -> Boolean =
        { it.target == target && it.locale == locale && it.view == view }

    fun legacy(profile: Profile): Entries {
        val last = Config.nexusAccounts().firstOrNull { it.startsWith("${profile.scope.account}|") }
            ?.split('|', limit = 3)?.getOrNull(2)?.takeIf { destination(it) != null }
        return Entries(Config.knowledgeHistory().filter { destination(it) != null },
            Config.knowledgeFavorites().filter { destination(it) != null },
            Config.knowledgeReadingOffsets().mapNotNull(::legacyPosition), last = last)
    }

    internal fun legacyPosition(raw: String): Position? {
        val key = raw.substringBefore('=')
        val parts = key.split('|', limit = 3)
        if (parts.size !in 2..3) return null
        val target = parts.last()
        if (destination(target) == null) return null
        val fields = raw.substringAfter('=', "").split('|', limit = 5)
        val pixels = fields.first().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 } ?: return null
        return Position(target, parts[parts.lastIndex - 1], if (parts.size == 3) parts.first() else "STANDARD", pixels,
            fields.getOrNull(1)?.ifBlank { null }, fields.getOrNull(2)?.toIntOrNull(),
            fields.getOrNull(3)?.toIntOrNull()?.coerceAtLeast(0) ?: 0,
            fields.getOrNull(4)?.toDoubleOrNull()?.takeIf(Double::isFinite) ?: 0.0)
    }

    private fun read(path: Path): Entries {
        if (!Files.exists(path)) return empty
        require(Files.size(path) <= 16 * 1024 * 1024) { "Workspace file exceeds the storage limit" }
        val store = Files.newBufferedReader(path).use { gson.fromJson(it, Store::class.java) }
        require(store.version == VERSION) { "Unsupported workspace version" }
        val value = store.entries
        require(value.recent.size <= MAX_RECENT && value.favorites.size <= MAX_FAVORITES &&
            value.positions.size <= MAX_POSITIONS && value.folders.size <= MAX_FOLDERS && value.queries.size <= 8)
        return value.copy(
            recent = value.recent.filter { destination(it) != null },
            favorites = value.favorites.filter { destination(it) != null },
            positions = value.positions.filter { destination(it.target) != null && it.pixels.isFinite() &&
                it.pixels >= 0 && it.displacement.isFinite() && it.character >= 0 &&
                (it.progress == null || it.progress in 0f..1f) },
            folders = value.folders.map { it.copy(entries = it.entries.take(MAX_FAVORITES).filter { entry -> destination(entry) != null }) }
        )
    }

    private const val VERSION = 1
    private const val MAX_RECENT = 128
    private const val MAX_FAVORITES = 256
    private const val MAX_POSITIONS = 128
    private const val MAX_FOLDERS = 32
}
