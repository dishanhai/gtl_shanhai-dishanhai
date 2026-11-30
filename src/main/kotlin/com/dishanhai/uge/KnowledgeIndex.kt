package com.dishanhai.uge

/** Namespaced kinds are available to extensions in addition to the built-in kinds. */
data class ContextKey(val type: String, val target: GuideId) {
    init {
        require(type in BUILTIN || ':' in type && runCatching { GuideId.parse(type) }.isSuccess) {
            "Unknown context type: $type"
        }
    }

    companion object {
        private val BUILTIN = setOf("item", "block", "block_entity", "machine", "recipe", "entity", "fluid",
            "tag", "structure", "technology", "research", "semantic", "component", "scene", "svg")
    }
}

data class GuideDestination(val document: GuideId, val anchor: String? = null) {
    override fun toString() = anchor?.let { "$document#$it" } ?: document.toString()
}

data class KnowledgeIndex(
    val key: ContextKey,
    val destination: GuideDestination,
    val category: String,
    val priority: Int = 0
) {
    init {
        require(category.matches(Regex("[a-z0-9_.:-]{1,80}"))) { "Invalid knowledge index category" }
    }
}

class KnowledgeLookup(entries: Iterable<KnowledgeIndex>) {
    private val byKey = entries.groupBy(KnowledgeIndex::key).mapValues { (_, values) -> merge(values) }

    fun candidates(keys: Iterable<ContextKey>) = keys.flatMap { byKey[it].orEmpty() }

    companion object {
        fun merge(entries: Iterable<KnowledgeIndex>) = entries.sortedWith(
            compareByDescending<KnowledgeIndex> { it.priority }
                .thenBy { it.destination.document }.thenBy { it.destination.anchor.orEmpty() }.thenBy { it.category }
        ).distinctBy(KnowledgeIndex::destination)

        internal fun read(document: GuideDocument, diagnostics: MutableList<GuideDiagnostic>): List<KnowledgeIndex> {
            val source = document.metadata["indexes"] ?: return emptyList()
            if (source !is List<*>) {
                diagnostics += GuideDiagnostic(1, "indexes must be a list")
                return emptyList()
            }
            return source.mapIndexedNotNull { index, row ->
                try {
                    require(row is Map<*, *>) { "Expected a mapping" }
                    val type = row["type"] as? String ?: error("Missing type")
                    val target = row["target"] as? String ?: error("Missing target")
                    val category = row["category"] as? String ?: error("Missing category")
                    val anchor = row["anchor"]?.let { it as? String ?: error("Invalid anchor") }
                    require(anchor == null || document.hasAnchor(anchor)) { "Unknown anchor: $anchor" }
                    val priority = row["priority"]?.let { it as? Int ?: error("Invalid priority") } ?: 0
                    KnowledgeIndex(ContextKey(type, GuideId.parse(target)), GuideDestination(document.id, anchor), category, priority)
                } catch (error: IllegalArgumentException) {
                    diagnostics += GuideDiagnostic(1, "indexes[$index]: ${error.message}")
                    null
                } catch (error: IllegalStateException) {
                    diagnostics += GuideDiagnostic(1, "indexes[$index]: ${error.message}")
                    null
                }
            }
        }
    }
}
