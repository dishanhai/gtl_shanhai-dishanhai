package com.dishanhai.gt_shanhai.client.gui.starlifter

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.google.gson.Gson
import com.google.gson.JsonParseException
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.resources.ResourceManager
import net.minecraft.server.packs.resources.SimplePreparableReloadListener
import net.minecraft.util.profiling.ProfilerFiller
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import java.io.IOException
import java.io.Reader

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT], bus = Mod.EventBusSubscriber.Bus.MOD)
object CivilizationArchives : SimplePreparableReloadListener<List<CivilizationArchives.Chapter>>() {
    const val TEXT = "gt_shanhai.civilization."
    private const val DIRECTORY = "engineering/civilization"
    private val gson = Gson()
    private val keyPattern = Regex("[a-z0-9_]+")

    enum class Status(val textKey: String) {
        PUBLIC("public"), ARCHIVED("archived"), RESEARCH("research"), THEORY("theory"), VERIFIED("verified"),
        INCOMPLETE("incomplete"), PARTIAL("partial"), UNKNOWN("unknown");
    }

    enum class Gate(val textKey: String) {
        PUBLIC("public"), FORMED("formed"), EXTRACTED("extracted"), LINKED("linked"), LEGACY("legacy");

        fun isOpen(formed: Boolean, extracted: Boolean, linked: Boolean, legacy: Boolean): Boolean = when (this) {
            PUBLIC -> true
            FORMED -> formed || extracted
            EXTRACTED -> extracted
            LINKED -> linked
            LEGACY -> legacy
        }
    }

    data class Entry(val code: String, val key: String, val status: Status, val gate: Gate)
    data class Chapter(val resource: ResourceLocation, val entries: List<Entry>) {
        val textKey: String get() = "${resource.namespace}.civilization.chapter.${resource.path.substringAfterLast('/').removeSuffix(".json")}"
        fun entryKey(entry: Entry): String = "${resource.namespace}.civilization.entry.${entry.key}"
    }

    private data class Manifest(val entries: List<ManifestEntry?>?)
    private data class ManifestEntry(val code: String?, val key: String?, val status: Status?, val gate: Gate?)

    @get:JvmStatic
    var chapters: List<Chapter> = emptyList()
        private set

    @JvmStatic
    @SubscribeEvent
    fun register(event: RegisterClientReloadListenersEvent) = event.registerReloadListener(this)

    override fun prepare(resources: ResourceManager, profiler: ProfilerFiller): List<Chapter> {
        val codes = mutableSetOf<String>()
        val keys = mutableSetOf<String>()
        return resources.listResources(DIRECTORY) {
            val name = it.path.substringAfter("$DIRECTORY/")
            name.endsWith(".json") && keyPattern.matches(name.removeSuffix(".json"))
        }.toSortedMap(compareBy<ResourceLocation>({ it.namespace != GTDishanhaiMod.MOD_ID }, { it.path }, { it.namespace }))
            .mapNotNull { (id, resource) ->
                try {
                    val chapter = resource.openAsReader().use { readChapter(id, it) }
                    require(chapter.entries.none { it.code in codes || chapter.entryKey(it) in keys }) { "Duplicate archive entry" }
                    codes.addAll(chapter.entries.map(Entry::code))
                    keys.addAll(chapter.entries.map(chapter::entryKey))
                    chapter
                } catch (error: IllegalArgumentException) {
                    GTDishanhaiMod.LOGGER.warn("Invalid civilization archive {}", id, error)
                    null
                } catch (error: JsonParseException) {
                    GTDishanhaiMod.LOGGER.warn("Invalid civilization archive JSON {}", id, error)
                    null
                } catch (error: IOException) {
                    GTDishanhaiMod.LOGGER.warn("Unable to read civilization archive {}", id, error)
                    null
                }
            }
    }

    override fun apply(prepared: List<Chapter>, resources: ResourceManager, profiler: ProfilerFiller) {
        chapters = prepared
    }

    @JvmStatic
    fun readChapter(id: ResourceLocation, reader: Reader): Chapter {
        val entries = requireNotNull(gson.fromJson(reader, Manifest::class.java)?.entries) { "Missing entries" }
        require(entries.isNotEmpty()) { "Empty chapter" }
        val records = entries.map { record ->
            requireNotNull(record) { "Missing archive record" }
            val code = requireNotNull(record.code?.takeIf { it.isNotBlank() }) { "Missing archive code" }
            val key = requireNotNull(record.key?.takeIf(keyPattern::matches)) { "Invalid archive key for $code" }
            Entry(code, key, requireNotNull(record.status) { "Unknown status for $code" },
                requireNotNull(record.gate) { "Unknown unlock condition for $code" })
        }
        require(records.distinctBy(Entry::code).size == records.size) { "Duplicate archive code" }
        require(records.distinctBy(Entry::key).size == records.size) { "Duplicate archive key" }
        return Chapter(id, records)
    }
}
