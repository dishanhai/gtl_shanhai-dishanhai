package com.dishanhai.gt_shanhai.common.engineering

import com.google.gson.Gson
import net.minecraft.resources.ResourceLocation
import java.io.Reader
import java.util.Locale

/** Release catalog. Product identities are independent of the machine, its save data and its renderer. */
object EngineeringCatalog {
    const val TEXT = "gt_shanhai.engineering."
    const val GROUP = "UUG"
    const val HEAVY_INDUSTRIES = "UUHI"

    data class Organization(val code: String, val parent: String? = null) {
        val textKey: String get() = TEXT + "organization." + code.lowercase(Locale.ROOT)
    }

    data class Series(val code: String, val division: String) {
        val textKey: String get() = TEXT + "series." + code.lowercase(Locale.ROOT)
    }

    data class Archive(
        val id: String, val project: String, val subject: String?, val document: String,
        val classification: String, val quote: String?, val manufacturer: String,
        val technologyProvider: String, val vector: String, val recipes: List<String> = emptyList()
    ) {
        val subjectId: ResourceLocation? get() = subject?.let(::ResourceLocation)
    }

    data class ArchiveExtension(val schemaVersion: Int, val archive: Archive)
    private data class ArchiveIndex(val byId: Map<String, Archive>) {
        val subjects = byId.values.mapNotNull { archive -> archive.subjectId?.let { it to archive } }.toMap()
        val recipes = byId.values.flatMap { archive -> archive.recipes.map { ResourceLocation(it) to archive } }.toMap()
        val projects = byId.values.groupBy(Archive::project)
        val manufacturers = byId.values.groupBy(Archive::manufacturer)
        val technologyProviders = byId.values.groupBy(Archive::technologyProvider)
    }

    data class Product(
        val item: String,
        val manufacturer: String,
        val series: String,
        val number: Int,
        val revision: Int,
        val category: String,
        val technicalGrade: Int,
        val license: String,
        val project: String,
        val related: List<Int>
    ) {
        val model: String get() = "%s-%s-%03d".format(Locale.ROOT, manufacturer, series, number)
        val revisionCode: String get() = "R%02d".format(Locale.ROOT, revision)
        val itemKey: ResourceLocation get() = ResourceLocation(item)
        val textKey: String get() = TEXT + "product." + itemKey.path
    }

    data class ProductRelations(val manufacturer: Organization, val series: Series, val seriesDivision: Organization,
                                val related: List<Product>, val archives: List<Archive>)

    enum class Certification(val key: String) {
        ENGINEERING_VERIFIED("engineering_verified"),
        STRUCTURE_CERTIFIED("structure_certified"),
        STELLAR_AUTHORIZED("stellar_authorized"),
        SPATIAL_CONTROL("spatial_control"),
        SINGULARITY_CLASS("singularity_class"),
        OMEGA_CLASS("omega_class");

        val textKey: String get() = TEXT + "certification." + key
    }

    private data class Manifest(
        val organizations: List<Organization>,
        val series: List<Series>,
        val products: List<Product>,
        val archiveSchema: Int,
        val archives: List<Archive>
    )

    private val manifest = EngineeringCatalog::class.java.getResourceAsStream("/assets/gt_shanhai/engineering/catalog.json")
        ?.bufferedReader(Charsets.UTF_8)?.use { Gson().fromJson(it, Manifest::class.java) }
        ?: error("Missing engineering catalog")
    private val organizations = manifest.organizations.associateBy(Organization::code)
    private val series = manifest.series.associateBy(Series::code)
    private val products = manifest.products.associateBy(Product::itemKey)
    private val numbered = manifest.products.associateBy(Product::model)
    private val archives = manifest.archives.associateBy(Archive::id)
    private val shipped = ArchiveIndex(archives)
    @Volatile private var displayed = shipped

    init {
        require(manifest.archiveSchema == 1 && archives.size == manifest.archives.size)
        require(shipped.subjects.size == manifest.archives.count { it.subject != null })
        require(shipped.recipes.size == manifest.archives.sumOf { it.recipes.size })
        for (archive in archives.values) {
            validate(archive)
        }
        require(organizations.size == manifest.organizations.size && series.size == manifest.series.size)
        require(products.size == manifest.products.size && numbered.size == products.size)
        require(organizations.getValue(GROUP).parent == null)
        for (organization in organizations.values) {
            val chain = mutableSetOf(organization.code)
            var parent = organization.parent
            while (parent != null) {
                require(chain.add(parent)) { "Circular engineering organization: ${organization.code}" }
                parent = organizations.getValue(parent).parent
            }
            require(GROUP in chain) { "Organization outside UUG: ${organization.code}" }
        }
        require(series.values.all { it.division in organizations })
        for (product in products.values) {
            require(product.manufacturer in organizations && product.series in series)
            require(product.revision in 1..99 && product.number in 1..999 && product.technicalGrade in 1..4)
            require(product.related.all { number ->
                "%s-%s-%03d".format(Locale.ROOT, product.manufacturer, product.series, number) in numbered
            }) { "Unknown engineering relation on ${product.model}" }
        }
    }

    private fun validate(archive: Archive) {
        require(archive.id.matches(Regex("[A-Z][A-Z0-9-]{2,47}")) && archive.project.isNotBlank())
        require(archive.manufacturer in organizations && ResourceLocation.isValidResourceLocation(archive.document))
        require(ResourceLocation.isValidResourceLocation(archive.vector) && archive.vector.endsWith(".svg"))
        require(archive.classification.isNotBlank() && archive.technologyProvider.isNotBlank())
        require(archive.subject == null || ResourceLocation.isValidResourceLocation(archive.subject))
        require(archive.recipes.distinct().size == archive.recipes.size && archive.recipes.all(ResourceLocation::isValidResourceLocation))
    }

    fun readExtension(reader: Reader): Archive {
        val entry = requireNotNull(Gson().fromJson(reader, ArchiveExtension::class.java))
        require(entry.schemaVersion == 1)
        return entry.archive.also(::validate)
    }

    /** Client visuals may add entries or update presentation without reassigning a shipped identity. */
    fun publishExtensions(extensions: Collection<Archive>, rejected: (Archive) -> Unit) {
        val merged = LinkedHashMap(archives)
        for (entry in extensions) {
            val old = merged[entry.id]
            val ownsOtherEntry = merged.values.any {
                it.id != entry.id && ((entry.subject != null && entry.subjectId == it.subjectId) ||
                    entry.recipes.any(it.recipes::contains))
            }
            if (ownsOtherEntry || old != null && (old.subject != entry.subject || old.recipes != entry.recipes)) rejected(entry)
            else merged[entry.id] = entry
        }
        displayed = ArchiveIndex(merged)
    }

    @JvmStatic fun organization(code: String): Organization = organizations.getValue(code)
    @JvmStatic fun series(code: String): Series = series.getValue(code)
    @JvmStatic fun organizations(): List<Organization> = manifest.organizations.toList()
    @JvmStatic fun products(): List<Product> = manifest.products.toList()
    @JvmStatic fun product(item: ResourceLocation?): Product? = products[item]
    @JvmStatic fun archives(): List<Archive> = displayed.byId.values.toList()
    @JvmStatic fun archiveByNumber(number: String): Archive? = displayed.byId[number.uppercase(Locale.ROOT)]
    @JvmStatic fun archivesMadeBy(code: String): List<Archive> = displayed.manufacturers[code].orEmpty()
    @JvmStatic fun archivesUsingTechnology(provider: String): List<Archive> = displayed.technologyProviders[provider].orEmpty()
    @JvmStatic fun productRelations(product: Product): ProductRelations {
        val index = displayed
        val series = series(product.series)
        return ProductRelations(organization(product.manufacturer), series, organization(series.division), related(product),
            index.projects[product.project].orEmpty())
    }
    @JvmStatic fun archive(subject: ResourceLocation?): Archive? = displayed.subjects[subject]
    @JvmStatic fun builtinArchive(subject: ResourceLocation?): Archive? = shipped.subjects[subject]
    @JvmStatic fun recipeArchive(type: ResourceLocation): Archive? = displayed.recipes[type]
    @JvmStatic fun related(product: Product): List<Product> = product.related.map {
        numbered.getValue("%s-%s-%03d".format(Locale.ROOT, product.manufacturer, product.series, it))
    }
}
