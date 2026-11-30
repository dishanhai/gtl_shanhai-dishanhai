package com.dishanhai.uge

import com.dishanhai.uge.GuideJson.Companion.string

/** Applies authored ranges to logical runs before UUK wraps and measures them. */
internal object GuideAnnotationLayout {
    fun apply(document: GuideId, metadata: Map<String, Any?>, body: List<GuideNode>,
              issues: MutableList<GuideDiagnostic>, origin: GuideResourceOrigin?): List<GuideNode> {
        val data = metadata["annotationRanges"] ?: metadata["annotation_ranges"] ?: return body
        if (data !is List<*> || data.size > 256) {
            issues += GuideDiagnostic(1, "Expected at most 256 annotation ranges", origin)
            return body
        }
        val ranges = data.mapIndexedNotNull { index, raw ->
            try {
                val row = GuideJson.mapping(raw)
                val start = row["start"] as? Int
                val end = row["end"] as? Int
                require(start != null && end != null && start in 0 until end) { "Invalid grapheme offsets" }
                AnnotationRange(document, row.string("node", required = true), start, end,
                    row.string("fingerprint", required = true),
                    GuideAnnotationRef(GuideId.parse(row.string("annotation", required = true)),
                        row.string("annotationType").ifEmpty { "note" }))
            } catch (error: IllegalArgumentException) {
                issues += GuideDiagnostic(1, "annotationRanges[$index]: ${error.message}", origin)
                null
            }
        }.groupBy(AnnotationRange::node)
        val visited = hashSetOf<String>()
        fun nodeId(node: GuideNode) = when (node.kind) {
            GuideKind.HEADING -> node.target
            else -> node.structured["id"] as? String
        }
        fun count(nodes: List<GuideNode>, ids: MutableMap<String, Int>) {
            for (node in nodes) {
                nodeId(node)?.let { ids[it] = (ids[it] ?: 0) + 1 }
                count(node.children, ids)
            }
        }
        val ids = mutableMapOf<String, Int>()
        count(body, ids)
        fun visit(node: GuideNode): GuideNode {
            val content = node.copy(children = node.children.map(::visit))
            val id = nodeId(node) ?: return content
            val pending = ranges[id] ?: return content
            visited += id
            if (ids[id] != 1) {
                issues += GuideDiagnostic(node.line, "Ambiguous range anchor: $id", node.origin ?: origin)
                return content
            }
            val text = content.plainText()
            val resolved = pending.mapNotNull { range ->
                val offsets = if (range.end <= text.length) range.resolve(text) else null
                if (offsets == null) {
                    issues += GuideDiagnostic(node.line, "Annotation range needs reassociation: ${range.annotation.id}",
                        node.origin ?: origin)
                    null
                } else offsets to range.annotation
            }
            return mark(content, resolved)
        }
        val updated = body.map(::visit)
        for (missing in ranges.keys - visited) issues += GuideDiagnostic(1, "Unknown annotation range anchor: $missing", origin)
        return updated
    }

    fun mark(content: GuideNode, resolved: List<Pair<IntRange, GuideAnnotationRef>>): GuideNode {
        if (resolved.isEmpty()) return content
        var offset = 0
        fun visit(run: GuideNode): GuideNode {
            val from = offset
            offset += run.text.length
            val end = offset
            val relevant = resolved.filter { (span, _) -> span.first < end && span.last >= from }
            val parts = if (relevant.isEmpty() || run.text.isEmpty()) emptyList() else {
                val cuts = (listOf(from, end) + relevant.flatMap { (span, _) ->
                    listOf(span.first.coerceAtLeast(from), (span.last + 1).coerceAtMost(end))
                }).distinct().sorted()
                cuts.zipWithNext().map { (start, stop) ->
                    val annotations = relevant.filter { start in it.first }.map { it.second }.distinct()
                    GuideNode(GuideKind.TEXT, run.text.substring(start - from, stop - from),
                        line = run.line, origin = run.origin, column = run.column, semantics = GuideSemantics(annotations))
                }
            }
            val children = run.children.map(::visit)
            return if (parts.isEmpty()) run.copy(children = children)
            else run.copy(text = "", children = parts + children)
        }
        return visit(content)
    }
}
