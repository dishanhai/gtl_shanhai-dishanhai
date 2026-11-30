package com.dishanhai.uge

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.IOException
import java.io.StringReader
import java.math.BigDecimal
import java.util.Locale

/** The structured format lowers directly to the same node model as UGM. */
internal class GuideJson(private val compiler: GuideCompiler) {
    fun document(id: GuideId, raw: Map<String, Any?>, origin: GuideResourceOrigin?,
                 expand: (Map<String, Any?>, String) -> Map<String, Any?> = { node, _ -> node }): GuideDocument {
        require(raw["schemaVersion"] == 1) { "Expected knowledge document schemaVersion 1" }
        require(raw["id"] == null || raw["id"] == id.toString()) { "Document id must match resource ID $id" }
        require(raw["title"] == null || raw["title"] is String && (raw["title"] as String).isNotBlank()) {
            "Expected a non-empty document title"
        }
        require(raw["classification"] == null || raw["classification"] is String) { "Expected classification text" }
        require(raw["content"] is List<*>) { "Expected a document content array" }
        val metadata = raw.toMutableMap()
        listOf("\$schema", "content", "id").forEach(metadata::remove)
        raw["knowledgeLevel"]?.let { metadata["knowledge_level"] = it }
        (raw["indexes"] as? List<*>)?.let { indexes ->
            metadata["indexes"] = indexes.map { entry ->
                val index = mapping(entry)
                if ("category" in index) index else index + ("category" to "overview")
            }
        }
        val issues = mutableListOf<GuideDiagnostic>()
        val body = nodes(raw["content"], origin, issues, "/content", expand)
        return compiler.finish(id, metadata, body, issues, origin, readIndexes = false)
    }

    fun nodes(raw: Any?, origin: GuideResourceOrigin?, issues: MutableList<GuideDiagnostic>, pointer: String,
              expand: (Map<String, Any?>, String) -> Map<String, Any?>): List<GuideNode> {
        var count = 0
        fun lower(value: Any?, path: String, depth: Int): GuideNode {
            require(depth <= 96 && ++count <= 60_000) { "Guide exceeds the document tree budget at $path" }
            val nodeOrigin = origin?.copy(pointer = path)
            if (value is String) return GuideNode(GuideKind.TEXT, value, origin = nodeOrigin)
            val node = expand(mapping(value), path)
            val type = node.string("type", required = true)
            val children = node["children"]?.let { rawChildren ->
                require(rawChildren is List<*>) { "Expected children array at $path" }
                rawChildren.mapIndexed { index, child -> lower(child, "$path/children/$index", depth + 1) }
            }.orEmpty()
            val annotations = when (val entries = node["annotations"] ?: node["annotation"]) {
                null -> emptyList()
                is String -> listOf(entries)
                is List<*> -> entries.also { require(it.size <= 16) { "Too many annotation IDs at $path" } }.map {
                    require(it is String) { "Expected annotation ID at $path" }
                    it
                }
                else -> throw IllegalArgumentException("Expected annotation IDs at $path")
            }.map { GuideAnnotationRef(GuideId.parse(it), node.string("annotationType").ifEmpty { "note" }) }
            val semantics = GuideSemantics(annotations,
                node["relation"]?.let { GuideRelation.valueOf(node.string("relation").uppercase(Locale.ROOT)) },
                node["summary"]?.let { node.string("summary") },
                node["preview"]?.let { require(it is Boolean); it } ?: true)
            val style = node["style"]?.let { GuideTextStyle.read(mapping(it).mapValues { (_, v) -> parameter(v) }) }
                ?: GuideTextStyle.EMPTY
            val id = node.string("id")
            var text = node.string(if (type == "text" && "value" in node) "value" else "text")
            if (type == "annotation" && text.isEmpty() && children.isEmpty()) text = node.string("target")
            val kind = when {
                ':' in type -> GuideKind.COMPONENT
                type == "annotation" -> GuideKind.SPAN
                else -> types[type] ?: throw IllegalArgumentException("Unknown knowledge node type $type at $path")
            }
            val component = if (kind == GuideKind.COMPONENT) GuideId.parse(type) else null
            val arguments = if (component == null) emptyMap() else {
                val schema = compiler.schema(component)
                requireNotNull(schema) { "Unregistered guide component $component at $path" }
                val explicit = node["parameters"]?.let(::mapping).orEmpty()
                val names = GuideCompiler.componentParameters(schema).keys
                val supplied = (node.filterKeys { it != "type" && it in names } + explicit)
                    .mapValues { (_, value) -> parameter(value) }
                GuideCompiler.componentArguments(component, schema, supplied) { issues += GuideDiagnostic(0, it, nodeOrigin) }
            }
            val level = when (kind) {
                GuideKind.HEADING -> (node["level"] ?: 1).let {
                    require(it is Int && it in 1..6) { "Expected heading level from 1 to 6 at $path" }
                    it
                }
                else -> (node["number"] ?: 0).let { require(it is Int) { "Expected an integer at $path" }; it }
            }
            val target = when (kind) {
                GuideKind.HEADING -> id.ifEmpty { GuideCompiler.anchor(text + children.joinToString("") { it.plainText() }) }
                GuideKind.LINK -> node.string("target", required = true)
                else -> node.string("target")
            }
            return GuideNode(kind, text, level, target, children, component, arguments, richStyle = style,
                origin = nodeOrigin, semantics = if (type == "annotation" && semantics.annotations.isEmpty()) {
                    semantics.copy(annotations = listOf(GuideAnnotationRef(GuideId.parse(target))))
                } else semantics, structured = node.filterKeys { it !in coreFields } + if (component == null && id.isNotEmpty()) {
                    mapOf("id" to id)
                } else emptyMap())
        }
        return if (raw is List<*>) raw.mapIndexed { index, value -> lower(value, "$pointer/$index", 0) }
        else listOf(lower(raw, pointer, 0))
    }

    companion object {
        private val types = GuideKind.entries.filter { it != GuideKind.COMPONENT }
            .associateBy { it.name.lowercase(Locale.ROOT).replace('_', '-') }
        private val coreFields = setOf("type", "text", "value", "id", "level", "number", "target", "children", "parameters",
            "style", "annotations", "annotation", "annotationType", "summary", "preview", "relation")

        fun parse(source: String): Any? {
            require(source.length <= GuideCompiler.MAX_SOURCE) { "Guide JSON is too large" }
            var count = 0
            try {
                JsonReader(StringReader(source.removePrefix("\uFEFF"))).use { reader ->
                    fun read(depth: Int): Any? {
                        require(depth <= 96 && ++count <= 100_000) { "JSON exceeds the tree budget at ${reader.path}" }
                        return when (reader.peek()) {
                            JsonToken.BEGIN_OBJECT -> {
                                reader.beginObject()
                                val result = buildMap {
                                    while (reader.hasNext()) {
                                        val name = reader.nextName()
                                        require(name !in this) { "Duplicate JSON property at ${reader.path}" }
                                        put(name, read(depth + 1))
                                    }
                                }
                                reader.endObject()
                                result
                            }
                            JsonToken.BEGIN_ARRAY -> {
                                reader.beginArray()
                                val result = buildList { while (reader.hasNext()) add(read(depth + 1)) }
                                reader.endArray()
                                result
                            }
                            JsonToken.STRING -> reader.nextString()
                            JsonToken.NUMBER -> reader.nextString().let { it.toIntOrNull() ?: it.toBigDecimal() }
                            JsonToken.BOOLEAN -> reader.nextBoolean()
                            JsonToken.NULL -> { reader.nextNull(); null }
                            else -> throw IllegalArgumentException("Expected JSON value at ${reader.path}")
                        }
                    }
                    return read(0).also { require(reader.peek() == JsonToken.END_DOCUMENT) { "Unexpected JSON input" } }
                }
            } catch (error: IOException) {
                throw IllegalArgumentException(error.message ?: "Invalid JSON", error)
            }
        }

        @Suppress("UNCHECKED_CAST")
        fun mapping(value: Any?): Map<String, Any?> {
            require(value is Map<*, *> && value.keys.all { it is String }) { "Expected JSON object" }
            return value as Map<String, Any?>
        }

        fun Map<String, Any?>.string(key: String, required: Boolean = false): String {
            if (key !in this && !required) return ""
            val value = this[key]
            require(value is String && (!required || value.isNotBlank())) { "Expected text for $key" }
            return value
        }

        private fun parameter(value: Any?) = when (value) {
            is String -> GuideValue.Text(value)
            is Int -> GuideValue.Number(value.toBigDecimal())
            is BigDecimal -> GuideValue.Number(value)
            is Boolean -> GuideValue.Flag(value)
            else -> throw IllegalArgumentException("Expected a scalar guide parameter")
        }
    }
}
