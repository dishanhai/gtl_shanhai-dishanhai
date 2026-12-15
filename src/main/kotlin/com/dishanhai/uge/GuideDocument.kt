package com.dishanhai.uge

import java.math.BigDecimal

/** Loader-independent identifier using Minecraft's resource naming rules. */
data class GuideId(val namespace: String, val path: String) : Comparable<GuideId> {
    init {
        require(valid(namespace, path)) { "Invalid guide identifier: $namespace:$path" }
    }

    override fun compareTo(other: GuideId): Int = compareValuesBy(this, other, GuideId::namespace, GuideId::path)
    override fun toString() = "$namespace:$path"

    companion object {
        private val NAMESPACE = Regex("[a-z0-9_.-]+")
        private val PATH = Regex("[a-z0-9_./-]+")
        private fun valid(namespace: String, path: String) = NAMESPACE.matches(namespace) && PATH.matches(path) &&
            path.split('/').none { it.isEmpty() || it == "." || it == ".." }

        @JvmStatic fun fromExternal(namespace: String, path: String): GuideId? =
            if (valid(namespace, path)) GuideId(namespace, path) else null

        @JvmStatic fun parse(value: String): GuideId {
            val separator = value.indexOf(':')
            require(separator > 0) { "Expected a namespaced identifier: $value" }
            return GuideId(value.substring(0, separator), value.substring(separator + 1))
        }
    }
}

enum class GuideKind {
    PARAGRAPH, HEADING, QUOTE, BULLETS, ORDERED, LIST_ITEM, TASK,
    CODE_BLOCK, RULE, TABLE, ROW, CELL, FOOTNOTE, FOOTNOTE_REF,
    TEXT, SOFT_BREAK, LINE_BREAK, STRONG, EMPHASIS, STRIKE, CODE, LINK, IMAGE, COMPONENT, SPAN, RICH_TEXT
}

data class GuideNode(
    val kind: GuideKind,
    val text: String = "",
    val number: Int = 0,
    val target: String = "",
    val children: List<GuideNode> = emptyList(),
    val component: GuideId? = null,
    val arguments: Map<String, GuideValue> = emptyMap(),
    val line: Int = 0,
    val richStyle: GuideTextStyle = GuideTextStyle.EMPTY,
    val embeddedText: com.dishanhai.sh_better_ui.kernel.api.richtext.RichDocument? = null,
    val origin: GuideResourceOrigin? = null,
    val semantics: GuideSemantics = GuideSemantics(),
    val structured: Map<String, Any?> = emptyMap(),
    val column: Int = 0
) {
    fun plainText(): String = text + children.joinToString("") { it.plainText() }
}

sealed interface GuideValue {
    data class Text(val value: String) : GuideValue
    data class Number(val value: BigDecimal) : GuideValue
    data class Flag(val value: Boolean) : GuideValue
}

data class GuideHeading(val anchor: String, val title: String, val level: Int)
data class GuideDiagnostic @JvmOverloads constructor(
    val line: Int, val message: String, val origin: GuideResourceOrigin? = null,
    val resolution: GuideResolutionFailure? = null, val column: Int = 0
)
data class GuideDocument(
    val id: GuideId,
    val title: String,
    val metadata: Map<String, Any?>,
    val body: List<GuideNode>,
    val headings: List<GuideHeading>,
    val diagnostics: List<GuideDiagnostic>,
    val indexes: List<KnowledgeIndex> = emptyList(),
    val componentAnchors: Set<String> = emptySet(),
    val graphs: Map<String, GraphDocument> = emptyMap(),
    val textTheme: GuideTextTheme = GuideTextTheme.EMPTY,
    val origin: GuideResourceOrigin? = null
) {
    val publiclyReadable get() = metadata["classification"] == null || metadata["classification"] == "public"

    fun hasAnchor(anchor: String) = headings.any { it.anchor == anchor } || anchor in componentAnchors
}

/** Component contracts can be provided by any namespaced contributor. */
data class GuideParameter(val type: Class<out GuideValue>, val required: Boolean = false, val default: GuideValue? = null)
data class GuideComponent(
    val inline: Boolean,
    val parameters: Map<String, GuideParameter>
)
