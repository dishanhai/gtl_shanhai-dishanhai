package com.dishanhai.gt_shanhai.common.engineering

import com.google.gson.Gson
import net.minecraft.resources.ResourceLocation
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
        val products: List<Product>
    )

    private val manifest = EngineeringCatalog::class.java.getResourceAsStream("/assets/gt_shanhai/engineering/catalog.json")
        ?.bufferedReader(Charsets.UTF_8)?.use { Gson().fromJson(it, Manifest::class.java) }
        ?: error("Missing engineering catalog")
    private val organizations = manifest.organizations.associateBy(Organization::code)
    private val series = manifest.series.associateBy(Series::code)
    private val products = manifest.products.associateBy(Product::itemKey)
    private val numbered = manifest.products.associateBy(Product::model)

    init {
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

    @JvmStatic fun organization(code: String): Organization = organizations.getValue(code)
    @JvmStatic fun series(code: String): Series = series.getValue(code)
    @JvmStatic fun organizations(): List<Organization> = manifest.organizations.toList()
    @JvmStatic fun products(): List<Product> = manifest.products.toList()
    @JvmStatic fun product(item: ResourceLocation?): Product? = products[item]
    @JvmStatic fun related(product: Product): List<Product> = product.related.map {
        numbered.getValue("%s-%s-%03d".format(Locale.ROOT, product.manufacturer, product.series, it))
    }
}
