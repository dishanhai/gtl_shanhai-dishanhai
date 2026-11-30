package com.dishanhai.uge

import java.security.MessageDigest
import java.util.Locale

data class SemanticObjectRef(val type: ResourceReference.Type, val id: GuideId, val part: String? = null)

enum class GuideRelation {
    REFERENCE, DEFINITION, CITATION, RELATED, PREREQUISITE, DERIVED_FROM, ENGINEERING,
    RECIPE, SIMULATION, DEPRECATED, EXTERNAL
}

data class GuideAnnotationRef(val id: GuideId, val type: String = "note")

data class GuideSemantics(
    val annotations: List<GuideAnnotationRef> = emptyList(),
    val relation: GuideRelation? = null,
    val summary: String? = null,
    val preview: Boolean = true,
    val metadata: Map<String, GuideValue> = emptyMap()
) {
    companion object {
        private val inlineTypes = setOf("cite", "ref", "note", "term", "abbr", "definition", "warning", "theory", "source")
        internal val attributes = setOf("annotation", "annotations", "annotation-type", "relation", "title",
            "description", "preview", "presentation", "department", "icon", "knowledge-level", "version")

        internal fun read(arguments: Map<String, GuideValue>, fallbackTitle: String? = null): GuideSemantics {
            fun text(key: String): String? = arguments[key]?.let {
                require(it is GuideValue.Text) { "Expected text for $key" }
                it.value
            }
            val type = text("annotation-type") ?: "note"
            val selected = text("annotations")?.let {
                require(it.length <= 4096) { "Annotation list is too large" }
                GuideJson.parse(it).let { ids ->
                    require(ids is List<*> && ids.size <= 16 && ids.all { id -> id is String }) { "Expected annotation IDs" }
                    ids.filterIsInstance<String>()
                }
            }.orEmpty()
            val preview = arguments["preview"]?.let {
                require(it is GuideValue.Flag) { "Expected true or false for preview" }
                it.value
            } ?: true
            return GuideSemantics((listOfNotNull(text("annotation")) + selected).distinct().map {
                GuideAnnotationRef(GuideId.parse(it), type)
            }, text("relation")?.let { GuideRelation.valueOf(it.uppercase(Locale.ROOT).replace('-', '_')) },
                text("description") ?: text("title") ?: fallbackTitle, preview, arguments.filterKeys { it in attributes })
        }

        internal fun inline(component: String, value: String): Pair<String, GuideSemantics>? {
            val type = component.removePrefix("uge:")
            if (type !in inlineTypes) return null
            val label = value.substringBefore(';')
            val target = runCatching { GuideId.parse(value.substringAfter(';').trim()) }.getOrNull()
                ?: return null
            val relation = when (type) {
                "cite", "source" -> GuideRelation.CITATION
                "ref" -> GuideRelation.REFERENCE
                else -> null
            }
            return label to GuideSemantics(listOf(GuideAnnotationRef(target, type)), relation)
        }
    }
}

/** Offsets count Unicode extended grapheme clusters within a stable semantic node. */
data class AnnotationRange(
    val document: GuideId, val node: String, val start: Int, val end: Int,
    val fingerprint: String, val annotation: GuideAnnotationRef
) {
    fun resolve(text: String): IntRange? {
        val boundaries = graphemes.findAll(text).map { it.range.first }.toList() + text.length
        if (start !in 0 until end || end >= boundaries.size) return null
        val range = boundaries[start] until boundaries[end]
        return range.takeIf { fingerprint == fingerprint(text.substring(range.first, range.last + 1)) }
    }

    companion object {
        private val graphemes = Regex("\\X")
        @JvmStatic fun fingerprint(text: String) = MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8)).toHexString()
    }
}
