package com.dishanhai.gt_shanhai.client.jei.series

import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog
import com.dishanhai.gt_shanhai.common.machine.chaos.ChaosDeviceBlock
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import mezz.jei.api.registration.IIngredientAliasRegistration
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraftforge.registries.ForgeRegistries
import java.util.Locale

/** Membership declarations name registered items or an existing engineering product source. */
object SeriesRegistry {
    const val TEXT = "gt_shanhai.jei.series."

    data class Theme(val accent: Int, val light: Int, val muted: Int, val background: Int, val duration: Long)
    data class Category(val id: String, val items: List<String>?, val shared: List<String>?,
                        val optional: List<String>? = null) {
        val title: Component get() = Component.translatable(TEXT + "category." + id)
    }
    data class Definition(
        val id: String, val theme: String, val priority: Int, val source: String?,
        val aliases: List<String>, val categories: List<Category>
    ) {
        val key: String get() = TEXT + id.substringAfter(':')
        val title: Component get() = Component.translatable(key)
        val shortTitle: Component get() = Component.translatable("$key.short")
        @Transient val icon: ResourceLocation = texture(id.substringAfter(':'))
        @Transient val icon32: ResourceLocation = texture(id.substringAfter(':') + "_32")
        @Transient val pattern: ResourceLocation = texture("themes/" + theme)
    }
    data class Membership(val series: Definition, val category: String, val rank: Int, val shared: Boolean)
    private data class Manifest(val series: List<Definition>)

    private val manifest = read<Manifest>("collections.json")
    private val themes = read<Map<String, Theme>>("themes.json")
    val definitions: List<Definition> = manifest.series.map { it.copy() }.sortedBy(Definition::priority)
    private val byId = definitions.associateBy(Definition::id)

    init {
        require(byId.size == definitions.size)
        require(definitions.all { ResourceLocation.isValidResourceLocation(it.id) && it.theme in themes })
    }

    private val members: Map<ResourceLocation, List<Membership>> by lazy {
        val result = LinkedHashMap<ResourceLocation, MutableList<Membership>>()
        for (series in definitions) {
            val catalog = when (series.source) {
                null -> emptyList()
                "star_lifter" -> EngineeringCatalog.products().filter { it.project == series.source }
                    .map { Triple(it.itemKey, it.category, it.technicalGrade) }
                "chaos_devices" -> ChaosDeviceBlock.Device.values().map {
                    Triple(ResourceLocation("gt_shanhai", "chaos_" + it.id()), it.family.id(), 0)
                }
                else -> error("Unknown engineering membership source: " + series.source)
            }
            fun add(id: ResourceLocation, entry: Membership) {
                require(ForgeRegistries.ITEMS.containsKey(id)) { "Unknown ESC item $id" }
                val memberships = result.getOrPut(id, ::ArrayList)
                require(memberships.none { it.series == entry.series }) { "Duplicate ESC item $id in ${series.id}" }
                memberships.add(entry)
            }
            for ((rank, category) in series.categories.withIndex()) {
                catalog.filter { it.second == category.id }.forEach { (id, _, grade) ->
                    add(id, Membership(series, category.id, rank * 100 + grade, false))
                }
                category.items.orEmpty().forEach { add(ResourceLocation(it), Membership(series, category.id, rank * 100, false)) }
                // A disabled coin forge has no item registration. Required IDs still fail fast in add().
                for (name in category.optional.orEmpty()) {
                    val id = ResourceLocation(name)
                    if (ForgeRegistries.ITEMS.containsKey(id)) add(id, Membership(series, category.id, rank * 100, false))
                }
                category.shared.orEmpty().forEach { add(ResourceLocation(it), Membership(series, category.id, rank * 100, true)) }
            }
            require(catalog.all { (id) -> result[id].orEmpty().any { it.series == series } })
        }
        result.mapValues { (_, entries) ->
            if (entries.size > 1) entries.map { it.copy(shared = true) } else entries.toList()
        }
    }

    fun find(id: String): Definition? = byId[id]
    fun memberships(id: ResourceLocation): List<Membership> = members[id].orEmpty()
    fun theme(definition: Definition): Theme = themes.getValue(definition.theme)

    @JvmStatic
    fun registerAliases(registration: IIngredientAliasRegistration) {
        for ((id, entries) in members) {
            val entry = entries.singleOrNull()?.takeUnless(Membership::shared) ?: continue
            val series = entry.series
            val item = ForgeRegistries.ITEMS.getValue(id) ?: continue
            // JEI translates alias keys when building its index, including after a language change.
            registration.addAliases(item, listOf(series.key) + series.aliases)
        }
    }

    private inline fun <reified T> read(name: String): T =
        SeriesRegistry::class.java.getResourceAsStream("/assets/gt_shanhai/jei/series/$name")!!
            .bufferedReader(Charsets.UTF_8).use { Gson().fromJson(it, object : TypeToken<T>() {}.type) }

    private fun texture(path: String) = ResourceLocation("gt_shanhai", "textures/gui/jei/series/$path.png")
    fun normalize(text: String): String = text.trim().lowercase(Locale.ROOT)
}
