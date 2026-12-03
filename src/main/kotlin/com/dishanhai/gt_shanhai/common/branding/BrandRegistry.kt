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
        ENGLISH("wordmark-en.svg"), HORIZONTAL("lockup-horizontal.svg"), VERTICAL("lockup-vertical.svg"),
        CEREMONIAL("mark-ceremonial.svg"), ENGINEERING("mark-engineering.svg"),
        MONOCHROME("mark-monochrome.svg"), FOUNDING("mark-founding.svg"), COLLECTION("full_collection.svg")
    }

    enum class Category { H0, H1, G0, G1, G2, G3, U }

    data class Brand(
        val id: String, val code: String, val zh: String, val tw: String, val en: String,
        val parent: String?, val primary: String, val accent: String, val machines: List<String>,
        val recipes: List<String>, val projects: List<String>, val machinePrefixes: List<String>?,
        val category: Category, val collection: Int, val visualParent: String?, val document: String?,
        val worldline: String?, val source: String, val status: String, val assetVersion: Int
    ) {
        val ink: Int get() = primary.substring(1).toInt(16)
        val highlight: Int get() = accent.substring(1).toInt(16)
        fun asset(asset: Asset): ResourceLocation {
            if (asset == Asset.COLLECTION) return ResourceLocation(MOD_ID, FOLDER + asset.file)
            return resource(when (asset) {
            Asset.CEREMONIAL, Asset.FOUNDING -> if (id == "group") asset.file else Asset.MARK.file
            Asset.ENGINEERING -> if (id == "group") asset.file else Asset.COMPACT.file
            Asset.MONOCHROME -> if (assetVersion >= 2) asset.file else Asset.MARK.file
            else -> asset.file
            })
        }
        fun animation() = resource("animation.json")
        fun label(): Component = Component.translatable(TEXT + id)
        fun affiliation(): Component = Component.translatable(TEXT + "affiliation", label(), code)
        private fun resource(file: String) = ResourceLocation(MOD_ID, "$FOLDER$id/$file")
    }

    data class Palette(val platinum: String, val white: String, val space: String)
    data class CollectionLayout(val inner: Float, val outer: Float, val boundary: Float, val center: Float,
                                val innerMark: Float, val outerMark: Float)

    private data class Manifest(val version: Int, val palette: Palette, val brands: List<Brand>,
                                val collectionLayout: CollectionLayout, val projectMarks: Map<String, String>,
                                val machineMarks: Map<String, String>, val machinePrefixMarks: Map<String, String>)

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
    @JvmField val LAYOUT = manifest.collectionLayout
    @JvmField val COMMUNITY = brands.getValue("community")
    @JvmField val BLUE_STAR = brands.getValue("blue_star")
    @JvmField val ANONYMOUS = brands.getValue("anonymous_starfire")
    @JvmField val STAR_HARVESTER = brands.getValue("star_harvester")
    @JvmField val PRIMORDIAL = brands.getValue("primordial_machine")
    @JvmField val GUIXU = brands.getValue("guixu")
    @JvmField val OBSERVATORY = brands.getValue("deep_space_observatory")
    @JvmField val NEXUS = brands.getValue("knowledge_nexus")

    init {
        require(manifest.version == 2 && brands.size == manifest.brands.size)
        require(GROUP.parent == null && GROUP.category == Category.G0)
        require(brands.values.map(Brand::code).distinct().size == brands.size)
        require(prefixes.map { it.first }.distinct().size == prefixes.size)
        for (brand in brands.values) {
            require(brand.collection in 0..2 && (brand.collection == 0 || brand.category in Category.G1..Category.G3))
            checkChain(brand, Brand::parent)
            checkChain(brand, Brand::visualParent)
            require(brand.source != "original_archive" || brand.category == Category.H0 || brand.category == Category.H1)
        }
        require((manifest.projectMarks.values + manifest.machineMarks.values + manifest.machinePrefixMarks.values)
            .all { brands.getValue(it).category in Category.G2..Category.G3 })
    }

    @JvmStatic fun all(): List<Brand> = manifest.brands.toList()
    @JvmStatic fun find(id: String): Brand? = brands[id]
    @JvmStatic fun forProject(id: String): Brand? = byProject[id]
    @JvmStatic fun markForProject(id: String): Brand? = manifest.projectMarks[id]?.let(brands::getValue) ?: byProject[id]

    @JvmStatic fun markForMachine(id: ResourceLocation?): Brand? {
        val owner = forMachine(id) ?: return null
        return id?.path?.let { path ->
            manifest.machineMarks[path]?.let(brands::getValue)
                ?: manifest.machinePrefixMarks.entries.firstOrNull { path.startsWith(it.key) }?.value?.let(brands::getValue)
                ?: EngineeringCatalog.product(id)?.let { markForProject(it.project) }
        } ?: owner
    }

    @JvmStatic fun members(root: Brand): List<Brand> = when (root.category) {
        Category.G0 -> collection
        else -> collection.filter { child -> generateSequence(child.visualParent) { brands.getValue(it).visualParent }
            .any { it == root.id } }
    }

    @JvmStatic fun subsidiaries(root: Brand): List<Brand> = collection.filter { it.visualParent == root.id }
    @JvmStatic fun departments(): List<Brand> = collection.filter { it.category == Category.G1 }
    @JvmStatic fun genesisArchives(): List<Brand> = manifest.brands.filter { it.worldline == "genesis" }
    private val collection = manifest.brands.filter { it.collection > 0 }

    private fun checkChain(start: Brand, parent: (Brand) -> String?) {
        val visited = hashSetOf(start.id)
        var next = parent(start)
        while (next != null) {
            require(visited.add(next)) { "Brand hierarchy cycle: ${start.id}" }
            next = parent(brands.getValue(next))
        }
    }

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
