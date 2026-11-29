package com.dishanhai.gt_shanhai.common.branding

import com.dishanhai.gt_shanhai.GTDishanhaiMod.MOD_ID
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog
import com.google.gson.Gson
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation

/** The bundled manifest is the shared, client-independent source of affiliation. */
object BrandRegistry {
    const val FOLDER = "branding/cosmos_union/"
    private const val TEXT = "$MOD_ID.brand."

    enum class Asset(val file: String) {
        MARK("mark.svg"), COMPACT("mark-compact.svg"), CHINESE("wordmark-zh.svg"),
        ENGLISH("wordmark-en.svg"), HORIZONTAL("lockup-horizontal.svg"), VERTICAL("lockup-vertical.svg")
    }

    data class Brand(
        val id: String, val code: String, val zh: String, val tw: String, val en: String,
        val parent: String?, val primary: String, val accent: String, val machines: List<String>,
        val recipes: List<String>, val projects: List<String>, val machinePrefixes: List<String>?
    ) {
        val ink: Int get() = primary.substring(1).toInt(16)
        val highlight: Int get() = accent.substring(1).toInt(16)
        fun asset(asset: Asset) = resource(asset.file)
        fun animation() = resource("animation.json")
        fun label(): Component = Component.translatable(TEXT + id)
        fun affiliation(): Component = Component.translatable(TEXT + "affiliation", label(), code)
        private fun resource(file: String) = ResourceLocation(MOD_ID, "$FOLDER$id/$file")
    }

    data class Palette(val platinum: String, val white: String, val space: String)
    private data class Manifest(val version: Int, val palette: Palette, val brands: List<Brand>)

    private val manifest = requireNotNull(BrandRegistry::class.java.getResourceAsStream(
        "/assets/$MOD_ID/${FOLDER}brand_registry.json"
    )).bufferedReader(Charsets.UTF_8).use { Gson().fromJson(it, Manifest::class.java) }
    private val brands = manifest.brands.associateBy(Brand::id)
    private val byMachine = index(Brand::machines)
    private val byProject = index(Brand::projects)
    private val declaredRecipes = index(Brand::recipes).mapKeys { (id, _) -> ResourceLocation(id) }
    private val prefixes = manifest.brands.flatMap { brand -> brand.machinePrefixes.orEmpty().map { it to brand } }
        .sortedByDescending { (prefix, _) -> prefix.length }
    @Volatile private var machineRecipes: Map<ResourceLocation, Brand> = emptyMap()

    @JvmField val GROUP = brands.getValue("group")
    @JvmField val HEAVY_INDUSTRIES = brands.getValue("heavy_industries")
    @JvmField val IMAGINATION = brands.getValue("imagination_technology")
    @JvmField val STELLAR = brands.getValue("stellar_engineering")
    @JvmField val RESOURCES = brands.getValue("deep_space_resources")
    @JvmField val ORBITAL = brands.getValue("orbital_construction")
    @JvmField val HORIZON = brands.getValue("horizon_research")
    @JvmField val PALETTE = manifest.palette

    init {
        require(manifest.version == 1 && brands.size == manifest.brands.size)
        require(GROUP.parent == null && brands.values.all { it == GROUP || it.parent == GROUP.id })
        require(brands.values.map(Brand::code).distinct().size == brands.size)
        require(prefixes.map { it.first }.distinct().size == prefixes.size)
    }

    @JvmStatic fun all(): List<Brand> = manifest.brands.toList()
    @JvmStatic fun find(id: String): Brand? = brands[id]
    @JvmStatic fun forProject(id: String): Brand? = byProject[id]

    @JvmStatic fun forMachine(id: ResourceLocation?): Brand? {
        if (id == null || id.namespace != MOD_ID) return null
        return byMachine[id.path] ?: prefixes.firstOrNull { (prefix, _) -> id.path.startsWith(prefix) }?.second
            ?: EngineeringCatalog.product(id)?.let { byProject[it.project] ?: HEAVY_INDUSTRIES }
    }

    @JvmStatic fun forRecipe(id: ResourceLocation): Brand? = declaredRecipes[id] ?: machineRecipes[id]

    /** A shared recipe category only inherits an owner when its branded machines agree. */
    @JvmStatic fun bindRecipeOwners(owners: Map<ResourceLocation, Set<Brand>>) {
        machineRecipes = owners.mapNotNull { (id, sources) -> sources.singleOrNull()?.let { id to it } }.toMap()
    }

    private fun index(keys: (Brand) -> List<String>): Map<String, Brand> = buildMap {
        for (brand in manifest.brands) for (key in keys(brand)) {
            require(put(key, brand) == null) { "Duplicate brand assignment: $key" }
        }
    }
}
