package com.dishanhai.uge.neoforge

import com.dishanhai.uge.*
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation

/** A guide-only installation has the same documents, but may not have the referenced mod objects. */
internal fun GuideNode.forStandaloneReader(): GuideNode {
    val type = component?.takeIf { it.namespace == "uge" }?.path
    val registry = when (type) {
        "block" -> BuiltInRegistries.BLOCK
        "item" -> BuiltInRegistries.ITEM
        "fluid" -> BuiltInRegistries.FLUID
        "entity" -> BuiltInRegistries.ENTITY_TYPE
        else -> null
    }
    if (registry != null) {
        val id = (arguments["value"] as? GuideValue.Text)?.value?.let(ResourceLocation::tryParse)
        if (id != null && !registry.containsKey(id)) {
            val key = "$type.${id.namespace}.${id.path.replace('/', '.')}"
            val name = Component.translatableWithFallback(key, id.toString()).string
            return copy(kind = GuideKind.TEXT, text = name, component = null, arguments = emptyMap())
        }
    }
    if (children.isEmpty()) return this
    val converted = children.map { it.forStandaloneReader() }
    return if (converted.indices.all { converted[it] === children[it] }) this else copy(children = converted)
}

/** Use the compiled topology and original destinations, including labels and engineering notes. */
internal fun graphParagraphs(doc: GuideDocument, graph: GraphDocument, resolve: (String) -> String?,
                             emit: (GuideNode, String?) -> Unit) {
    emit(GuideNode(GuideKind.HEADING, graph.title.ifBlank { graph.id }), null)
    val outgoing = graph.edges.groupBy { it.from }
    val incoming = graph.edges.mapTo(hashSetOf()) { it.to }
    fun text(value: String) = GuideNode(GuideKind.TEXT, value)
    fun label(node: GraphDocument.Node): GuideNode {
        val target = node.anchor?.takeIf(doc::hasAnchor)?.let { "#$it" }
            ?: node.reference?.takeIf { resolve(it) != null }
        return if (target == null) text(node.title) else GuideNode(GuideKind.LINK, node.title, target = target)
    }
    for ((index, node) in graph.nodes.withIndex()) {
        val branches = outgoing[index].orEmpty()
        // A simple leaf has already been rendered as the target of its incoming branch.
        if (branches.isEmpty() && index in incoming && node.details.isEmpty() && node.reference == null) continue
        val parts = buildList {
            add(label(node))
            for ((branch, edge) in branches.withIndex()) {
                if (branch > 0) add(text("    │  "))
                val relation = edge.relation.takeUnless { it == GraphDocument.Relation.NORMAL }?.let {
                    Component.translatable("gt_shanhai.ukn.graph.relation.${it.name.lowercase()}").string
                }
                val hint = listOfNotNull(edge.label, edge.condition, relation).filter(String::isNotBlank).distinct()
                if (hint.isNotEmpty()) add(text("  [${hint.joinToString(" · ")}]"))
                add(text(if (edge.bidirectional) "  ↔  " else "  →  "))
                add(label(graph.nodes[edge.to]))
            }
        }
        emit(GuideNode(GuideKind.PARAGRAPH, children = parts), node.id)
        for ((key, value) in node.details) {
            val caption = Component.translatableWithFallback("gt_shanhai.ukn.graph.detail.$key", key)
            val line = Component.translatable("gt_shanhai.ukn.graph.node.detail", caption, value).string
            emit(GuideNode(GuideKind.PARAGRAPH, "   $line"), null)
        }
        node.reference?.let { target ->
            val caption = Component.translatable("gt_shanhai.ukn.graph.type.reference").string
            val title = resolve(target)
            val reference = if (title == null) text(target) else GuideNode(GuideKind.LINK, title, target = target)
            emit(GuideNode(GuideKind.PARAGRAPH, children = listOf(text("   $caption  "), reference)), null)
        }
    }
}
