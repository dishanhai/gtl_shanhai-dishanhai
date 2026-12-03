package com.dishanhai.gt_shanhai.client.culture

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.api.pack.TextAssetPack
import com.dishanhai.gt_shanhai.config.CultureDisplayConfig
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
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
object CultureCatalog : SimplePreparableReloadListener<CultureCatalog.Data>() {
    data class Entry(val id: ResourceLocation, val title: String, val content: String, val department: String,
                     val category: String, val icon: String, val signature: String, val requiresArchive: ResourceLocation?)
    data class Department(val name: String, val color: Int)
    data class Data internal constructor(val sections: Map<String, List<Entry>>,
                                         val departments: Map<String, Department>, val loading: Map<String, List<String>>)

    private val path = ResourceLocation(GTDishanhaiMod.MOD_ID, "culture/catalog.json")
    private val bundled by lazy {
        try {
            TextAssetPack.openBuiltin(path.path)
                ?.bufferedReader(Charsets.UTF_8)?.use(::parse) ?: empty()
        } catch (error: JsonParseException) {
            GTDishanhaiMod.LOGGER.warn("Invalid bundled culture catalog {}", path, error)
            empty()
        } catch (error: IOException) {
            GTDishanhaiMod.LOGGER.warn("Could not read bundled culture catalog {}", path, error)
            empty()
        }
    }
    @Volatile private var assets: Data? = null
    internal val current: Data get() = assets ?: bundled
    private val seeds = java.util.concurrent.ConcurrentHashMap<String, Int>()

    @JvmStatic fun loadingKey(scene: String): String? {
        if (!CultureDisplayConfig.get().humor()) return null
        val lines = current.loading[scene] ?: return null
        if (lines.isEmpty()) return null
        val seed = seeds.computeIfAbsent(scene) { java.util.concurrent.ThreadLocalRandom.current().nextInt() }
        return lines[Math.floorMod(seed, lines.size)]
    }

    @JvmStatic @SubscribeEvent
    fun register(event: RegisterClientReloadListenersEvent) = event.registerReloadListener(this)

    override fun prepare(resources: ResourceManager, profiler: ProfilerFiller): Data {
        return try {
            resources.getResource(path).orElse(null)?.openAsReader()?.use(::parse) ?: bundled
        } catch (error: IOException) {
            GTDishanhaiMod.LOGGER.warn("Could not read culture catalog {}", path, error)
            assets ?: bundled
        } catch (error: JsonParseException) {
            GTDishanhaiMod.LOGGER.warn("Invalid culture catalog {}", path, error)
            assets ?: bundled
        }
    }

    override fun apply(data: Data, resources: ResourceManager, profiler: ProfilerFiller) {
        assets = data
    }

    internal fun parse(reader: Reader): Data {
        val root = JsonParser.parseReader(reader).takeIf(JsonElement::isJsonObject)?.asJsonObject
            ?: throw JsonParseException("Culture catalog must be an object")
        val sections = listOf("departments", "slogans", "announcements", "handbook", "archives", "achievements",
            "hidden_research", "care", "civilization")
            .associateWith { section ->
                root.items(section).mapNotNull { row ->
                    val key = row.string("id")
                    val id = if (':' in key) ResourceLocation.tryParse(key) else
                        ResourceLocation.tryParse("${path.namespace}:culture/$section/$key")
                    val title = row.string("title")
                    val content = row.string("content")
                    val requirement = row.string("requires_archive")
                    val archive = requirement.takeIf(String::isNotBlank)?.let(ResourceLocation::tryParse)
                    if (key.isEmpty() || id == null || title.isEmpty() || content.isEmpty() ||
                        (requirement.isNotBlank() && archive == null)) null
                    else Entry(id, title, content, row.string("department"), row.string("category"), row.string("icon"),
                        row.string("signature"), archive)
                }.distinctBy(Entry::id)
            }
        val departments = root.items("departments").associate { row ->
            val color = row.string("color").removePrefix("#").toIntOrNull(16) ?: 0x82c8e2
            row.string("id") to Department(row.string("title"), color or 0xff000000.toInt())
        }
        val loading = root.get("loading")?.takeIf(JsonElement::isJsonObject)?.asJsonObject?.entrySet()
            ?.filter { it.value.isJsonArray }
            ?.associate { (scene, items) -> scene to items.asJsonArray.mapNotNull(::string).filter(String::isNotBlank) }
            .orEmpty()
        return Data(sections, departments, loading)
    }

    private fun empty() = Data(emptyMap(), emptyMap(), emptyMap())
    private fun JsonObject.items(key: String): List<JsonObject> = get(key)?.takeIf(JsonElement::isJsonArray)
        ?.asJsonArray?.filter(JsonElement::isJsonObject)?.map(JsonElement::getAsJsonObject).orEmpty()
    private fun JsonObject.string(key: String): String = string(get(key)).orEmpty()
    private fun string(value: JsonElement?): String? = value?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
}
