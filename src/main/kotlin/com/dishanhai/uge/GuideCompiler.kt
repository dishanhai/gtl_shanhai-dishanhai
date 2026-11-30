package com.dishanhai.uge

import com.dishanhai.sh_better_ui.kernel.api.UiId
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichTextMarkup
import org.commonmark.ext.footnotes.FootnoteDefinition
import org.commonmark.ext.footnotes.FootnoteReference
import org.commonmark.ext.footnotes.FootnotesExtension
import org.commonmark.ext.gfm.strikethrough.Strikethrough
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.*
import org.commonmark.ext.task.list.items.TaskListItemMarker
import org.commonmark.ext.task.list.items.TaskListItemsExtension
import org.commonmark.node.*
import org.commonmark.parser.IncludeSourceSpans
import org.commonmark.parser.Parser
import org.snakeyaml.engine.v2.api.Load
import org.snakeyaml.engine.v2.api.LoadSettings
import org.snakeyaml.engine.v2.exceptions.YamlEngineException
import java.util.Locale

/** Markdown and UGM lower into an immutable document before a client can present it. */
class GuideCompiler(private val components: Map<GuideId, GuideComponent>) {
    internal fun declaredLanguage(source: String): String? {
        val text = source.removePrefix("\uFEFF").replace("\r\n", "\n")
        if (!text.startsWith("---\n")) return null
        val closing = metadataEnd.find(text, 4) ?: return null
        val header = readMetadata(text.substring(4, closing.range.first), mutableListOf())
        return (header["default_language"] ?: header["defaultLanguage"]) as? String
    }

    fun compile(id: GuideId, source: String): GuideDocument = compileMarkdown(id, source, finalize = true)

    internal fun inspectMarkdown(source: String): Sequence<String> {
        require(source.length <= MAX_SOURCE) { "Guide source is too large" }
        val clean = source.removePrefix("\uFEFF").replace("\r\n", "\n")
        val offset = if (declaredHeader(clean)) metadataEnd.find(clean, 4)?.range?.last?.plus(1) ?: 0 else 0
        val lineOffset = clean.substring(0, offset).count { it == '\n' }
        fun tree(node: Node, depth: Int): Sequence<String> = sequence {
            val span = node.sourceSpans.firstOrNull()
            val where = span?.let { " @${it.lineIndex + lineOffset + 1}:${it.columnIndex + 1}" }.orEmpty()
            yield("  ".repeat(depth) + node.toString() + where)
            if (depth < 112) for (child in generateSequence(node.firstChild) { it.next }) yieldAll(tree(child, depth + 1))
        }
        return tree(parser.parse(clean.substring(offset)), 0)
    }

    private fun declaredHeader(source: String) = source.startsWith("---\n") && source.substring(4).lineSequence()
        .firstOrNull { it.isNotBlank() && !it.trimStart().startsWith('#') }
        ?.let { metadataKey.containsMatchIn(it) } == true

    internal fun compileMarkdown(id: GuideId, source: String, finalize: Boolean): GuideDocument {
        require(source.length <= MAX_SOURCE) { "Guide source is too large" }
        val clean = source.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        val hasMetadata = declaredHeader(clean)
        val closing = if (hasMetadata) metadataEnd.find(clean, 4) else null
        val diagnostics = mutableListOf<GuideDiagnostic>()
        val metadata = when {
            closing != null -> readMetadata(clean.substring(4, closing.range.first), diagnostics)
            hasMetadata -> invalidMetadata
            else -> emptyMap()
        }
        val bodyOffset = closing?.range?.last?.plus(1) ?: 0
        val offset = clean.substring(0, bodyOffset).count { it == '\n' }
        val sourceLines = clean.lines()
        if (hasMetadata && closing == null) {
            diagnostics += GuideDiagnostic(1, "Unclosed YAML front matter")
        }
        if ("id" in metadata && metadata["id"] != id.toString()) {
            diagnostics += GuideDiagnostic(1, "Document id must match resource path $id")
        }
        if ("title" in metadata && (metadata["title"] as? String).isNullOrBlank()) {
            diagnostics += GuideDiagnostic(1, "title must be a non-empty string")
        }
        for (key in listOf("tags", "aliases")) {
            val values = metadata[key]
            if (key in metadata && (values !is List<*> || values.any { it !is String })) {
                diagnostics += GuideDiagnostic(1, "$key must be a list of strings")
            }
        }

        val plannedAnchors = mutableSetOf<String>()
        fun richStyle(source: String, line: Int): GuideTextStyle = try {
            GuideTextStyle.read(UgmSyntax.arguments(source))
        } catch (error: IllegalArgumentException) {
            diagnostics += GuideDiagnostic(line, error.message ?: "Invalid rich text style")
            GuideTextStyle.EMPTY
        }
        var nodes = 0
        fun lower(node: Node, depth: Int): GuideNode? {
            require(depth <= 112 && ++nodes <= 60_000) { "Guide exceeds the document tree budget" }
            val span = node.sourceSpans.firstOrNull()
            val line = (span?.lineIndex ?: 0) + offset + 1
            val column = (span?.columnIndex ?: 0) + 1
            var rawChildren = generateSequence(node.firstChild) { it.next }.toList()
            var anchor = ""
            if (node is Heading) {
                val last = rawChildren.lastOrNull() as? Text
                val mark = last?.literal?.let { explicitAnchor.find(it) }
                if (mark != null) {
                    anchor = mark.groupValues[1]
                    val rest = last.literal.substring(0, mark.range.first)
                    if (rest.isBlank()) rawChildren = rawChildren.dropLast(1) else last.literal = rest
                }
            }
            val children = rawChildren.mapNotNull { lower(it, depth + 1) }
            fun typed(kind: GuideKind, text: String = "", number: Int = 0, target: String = "") =
                GuideNode(kind, text, number, target, children, line = line, column = column)
            fun component(name: String, inline: Boolean, supplied: Map<String, GuideValue>, text: String = ""): GuideNode? {
                val key = try { GuideId.parse(name) } catch (error: IllegalArgumentException) {
                    diagnostics += GuideDiagnostic(line, error.message ?: "Invalid component identifier")
                    return null
                }
                val schema = components[key] ?: builtInComponents[key]
                if (schema == null || schema.inline != inline) {
                    diagnostics += GuideDiagnostic(line, "Unknown ${if (inline) "inline" else "block"} component: $key")
                    return if (children.isEmpty()) null else typed(GuideKind.PARAGRAPH)
                }
                return GuideNode(GuideKind.COMPONENT, text = text, children = children, component = key,
                    arguments = componentArguments(key, schema, supplied) { diagnostics += GuideDiagnostic(line, it) },
                    line = line, column = column)
            }
            return when (node) {
                is UgmSyntax.Span -> try {
                    val values = UgmSyntax.arguments(node.source)
                    typed(GuideKind.SPAN).copy(richStyle = GuideTextStyle.read(values - GuideSemantics.attributes),
                        semantics = GuideSemantics.read(values))
                } catch (error: IllegalArgumentException) {
                    diagnostics += GuideDiagnostic(line, error.message ?: "Invalid rich text style")
                    typed(GuideKind.SPAN)
                }
                is UgmSyntax.Inline -> {
                    GuideSemantics.inline(node.id, (node.arguments["value"] as? GuideValue.Text)?.value.orEmpty())?.let {
                        return typed(GuideKind.SPAN, it.first).copy(semantics = it.second)
                    }
                    val compiled = component(node.id, true, node.arguments)
                    if (node.id != "uge:rich" || compiled == null) compiled
                    else {
                        val markup = (compiled.arguments["value"] as? GuideValue.Text)?.value.orEmpty()
                        try {
                            compiled.copy(embeddedText = RichTextMarkup.parse(UiId("cosmos", "guide/markup"), markup))
                        } catch (error: IllegalArgumentException) {
                            diagnostics += GuideDiagnostic(line, error.message ?: "Invalid rich text markup")
                            compiled.copy(text = markup)
                        }
                    }
                }
                is UgmSyntax.Container -> {
                    if (!node.closed) diagnostics += GuideDiagnostic(line, "Unclosed component ${node.id}")
                    if (node.id == "uge:richtext") {
                        return typed(GuideKind.RICH_TEXT).copy(richStyle = richStyle(node.source, line))
                    }
                    val arguments = runCatching { UgmSyntax.arguments(node.source) }.getOrElse {
                        diagnostics += GuideDiagnostic(line, it.message ?: "Invalid component parameters")
                        emptyMap()
                    }
                    val text = if (node.closed && node.id == "uge:flowchart" &&
                        sourceLines.getOrNull(line)?.trim() == "graph:") {
                        val marker = sourceLines[line - 1].trimStart().takeWhile { it == ':' }
                        val indentation = sourceLines[line - 1].indexOf(':')
                        sourceLines.asSequence().drop(line).takeWhile { it.trim() != marker }
                            .joinToString("\n") { if (it.take(indentation).isBlank()) it.drop(indentation) else it }
                    } else ""
                    component(node.id, false, arguments, text)
                }
                is Heading -> {
                    val title = children.joinToString("") { it.plainText() }.trim()
                    val base = anchor.ifEmpty {
                        title.lowercase(Locale.ROOT).replace(anchorSeparator, "-").trim('-').ifEmpty { "section" }
                    }
                    var unique = base
                    var copy = 2
                    while (!plannedAnchors.add(unique)) unique = "$base-${copy++}"
                    if (anchor.isNotEmpty() && unique != base) diagnostics += GuideDiagnostic(line, "Duplicate anchor: $base")
                    typed(GuideKind.HEADING, number = node.level, target = unique)
                }
                is Paragraph -> typed(GuideKind.PARAGRAPH)
                is BlockQuote -> typed(GuideKind.QUOTE)
                is BulletList -> typed(GuideKind.BULLETS)
                is OrderedList -> typed(GuideKind.ORDERED, number = node.markerStartNumber ?: 1)
                is ListItem -> typed(GuideKind.LIST_ITEM)
                is TaskListItemMarker -> typed(GuideKind.TASK, number = if (node.isChecked) 1 else 0)
                is FencedCodeBlock -> typed(GuideKind.CODE_BLOCK, node.literal, target = node.info.orEmpty())
                is IndentedCodeBlock -> typed(GuideKind.CODE_BLOCK, node.literal)
                is ThematicBreak -> typed(GuideKind.RULE)
                is TableBlock, is TableHead, is TableBody -> typed(GuideKind.TABLE)
                is TableRow -> typed(GuideKind.ROW)
                is TableCell -> typed(GuideKind.CELL, number = if (node.isHeader) 1 else 0, target = node.alignment?.name.orEmpty())
                is FootnoteDefinition -> typed(GuideKind.FOOTNOTE, target = node.label)
                is FootnoteReference -> typed(GuideKind.FOOTNOTE_REF, target = node.label)
                is Text -> typed(GuideKind.TEXT, node.literal)
                is SoftLineBreak -> typed(GuideKind.SOFT_BREAK, " ")
                is HardLineBreak -> typed(GuideKind.LINE_BREAK, "\n")
                is StrongEmphasis -> typed(GuideKind.STRONG)
                is Emphasis -> typed(GuideKind.EMPHASIS)
                is Strikethrough -> typed(GuideKind.STRIKE)
                is Code -> typed(GuideKind.CODE, node.literal)
                is Link -> {
                    val semantics = try {
                        if (node is UgmSyntax.SemanticLink) GuideSemantics.read(UgmSyntax.arguments(node.attributes), node.title)
                        else GuideSemantics(summary = node.title)
                    } catch (error: IllegalArgumentException) {
                        diagnostics += GuideDiagnostic(line, error.message ?: "Invalid link metadata")
                        GuideSemantics(summary = node.title)
                    }
                    typed(GuideKind.LINK, target = node.destination).copy(semantics = semantics)
                }
                is Image -> typed(GuideKind.IMAGE, target = node.destination)
                is HtmlBlock -> typed(GuideKind.CODE_BLOCK, node.literal)
                is HtmlInline -> typed(GuideKind.TEXT, node.literal)
                else -> null
            }
        }
        val root = parser.parse(clean.substring(bodyOffset))
        val body = generateSequence(root.firstChild) { it.next }.mapNotNull { lower(it, 0) }.toList()
        return finish(id, metadata, body, diagnostics, readIndexes = finalize)
    }

    internal fun schema(id: GuideId) = components[id] ?: builtInComponents[id]

    internal fun finish(id: GuideId, metadata: Map<String, Any?>, body: List<GuideNode>,
                        diagnostics: MutableList<GuideDiagnostic>, origin: GuideResourceOrigin? = null,
                        readIndexes: Boolean = true): GuideDocument {
        val headings = mutableListOf<GuideHeading>()
        val headingIds = linkedSetOf<String>()
        val footnotes = linkedMapOf<String, Int>()
        fun collectFootnotes(node: GuideNode) {
            if (node.kind == GuideKind.FOOTNOTE_REF) footnotes.getOrPut(node.target) { footnotes.size + 1 }
            node.children.forEach(::collectFootnotes)
        }
        fun numberFootnotes(node: GuideNode): GuideNode = node.copy(
            number = if (node.kind == GuideKind.FOOTNOTE_REF || node.kind == GuideKind.FOOTNOTE) {
                footnotes[node.target] ?: node.number
            } else node.number, children = node.children.map(::numberFootnotes))
        body.forEach(::collectFootnotes)
        val numbered = if (footnotes.isEmpty()) body else body.map(::numberFootnotes)
        val annotated = if (readIndexes) GuideAnnotationLayout.apply(id, metadata, numbered, diagnostics, origin) else numbered
        fun collectHeadings(node: GuideNode) {
            if (node.kind == GuideKind.HEADING) {
                if (!headingIds.add(node.target)) {
                    diagnostics += GuideDiagnostic(node.line, "Duplicate anchor: ${node.target}", node.origin)
                } else headings += GuideHeading(node.target, node.plainText().trim(), node.number)
            }
            node.children.forEach(::collectHeadings)
        }
        body.forEach(::collectHeadings)
        val title = metadata["title"] as? String ?: headings.firstOrNull()?.title ?: id.path
        val anchors = linkedSetOf<String>()
        val graphs = linkedMapOf<String, GraphDocument>()
        fun compileComponents(node: GuideNode) {
            val anchor = (node.arguments["id"] as? GuideValue.Text)?.value
            if (node.kind == GuideKind.FOOTNOTE) anchors.add("footnote-${node.target}")
            if (node.kind == GuideKind.COMPONENT && anchor != null) {
                if (!GraphDocument.idPattern.matches(anchor) || anchor in headingIds || !anchors.add(anchor)) {
                    diagnostics += GuideDiagnostic(node.line, "Invalid or duplicate component anchor: $anchor")
                } else if (node.component?.toString() in setOf("uge:mindmap", "uge:flowchart")) {
                    try {
                        graphs[anchor] = GraphDocument.read(node) { text ->
                            try {
                                Load(yamlSettings).loadFromString(text)
                            } catch (error: YamlEngineException) {
                                throw IllegalArgumentException("Invalid flowchart YAML", error)
                            }
                        }
                    } catch (error: IllegalArgumentException) {
                        anchors.remove(anchor)
                        diagnostics += GuideDiagnostic(node.line, error.message ?: "Invalid graph")
                    }
                }
            }
            node.children.forEach(::compileComponents)
        }
        body.forEach(::compileComponents)
        val theme = try {
            GuideTextTheme.read(metadata)
        } catch (error: IllegalArgumentException) {
            diagnostics += GuideDiagnostic(1, error.message ?: "Invalid rich text theme")
            GuideTextTheme.EMPTY
        }
        val document = GuideDocument(id, title, metadata, annotated, headings.toList(), emptyList(),
            componentAnchors = anchors.toSet(), graphs = graphs.toMap(), textTheme = theme, origin = origin)
        val indexes = if (readIndexes) KnowledgeLookup.read(document, diagnostics) else emptyList()
        return document.copy(indexes = indexes, diagnostics = diagnostics.toList())
    }

    private fun readMetadata(yaml: String, diagnostics: MutableList<GuideDiagnostic>): Map<String, Any?> {
        return try {
            val data = Load(yamlSettings).loadFromString(yaml) ?: return emptyMap()
            require(data is Map<*, *> && data.keys.all { it is String }) { "Expected YAML string keys" }
            data.entries.associate { (key, value) -> key.toString() to value }
        } catch (error: YamlEngineException) {
            diagnostics += GuideDiagnostic(1, error.message ?: "Invalid YAML")
            invalidMetadata
        } catch (error: IllegalArgumentException) {
            diagnostics += GuideDiagnostic(1, error.message ?: "Invalid metadata")
            invalidMetadata
        }
    }

    companion object {
        const val MAX_SOURCE = 262_144
        private val invalidMetadata = mapOf("classification" to "invalid")
        internal val INCLUDE = GuideId("uge", "include")
        internal val ANNOTATION = GuideId("uge", "annotation")
        private val textParameter = GuideParameter(GuideValue.Text::class.java)
        private val builtInComponents = mapOf(
            INCLUDE to GuideComponent(false, mapOf(
                "src" to GuideParameter(GuideValue.Text::class.java, required = true), "pointer" to textParameter)),
            ANNOTATION to GuideComponent(false, listOf("target", "author", "type", "placement").associateWith { textParameter })
        )

        internal fun componentArguments(id: GuideId, schema: GuideComponent, supplied: Map<String, GuideValue>,
                                        issue: (String) -> Unit): Map<String, GuideValue> {
            val parameters = componentParameters(schema)
            val source = supplied["src"] is GuideValue.Text && id != INCLUDE
            (supplied.keys - parameters.keys).forEach { issue("Unknown parameter $it on $id") }
            return buildMap {
                for ((key, rule) in parameters) {
                    val value = supplied[key] ?: rule.default
                    when {
                        value == null && rule.required && !source -> issue("Missing parameter $key on $id")
                        value != null && !rule.type.isInstance(value) -> issue("Invalid type for $key on $id")
                        value != null -> put(key, value)
                    }
                }
            }
        }

        internal fun componentParameters(schema: GuideComponent) = if (schema.inline) schema.parameters else
            mapOf("id" to textParameter, "src" to textParameter, "pointer" to textParameter) + schema.parameters

        internal fun anchor(text: String) =
            text.lowercase(Locale.ROOT).replace(anchorSeparator, "-").trim('-').ifEmpty { "section" }
        internal fun compileTheme(source: String): GuideTextTheme {
            require(source.length <= 16_384) { "Rich text theme is too large" }
            val mapping = Load(yamlSettings).loadFromString(source)
            require(mapping is Map<*, *>) { "Expected a rich text theme mapping" }
            return GuideTextTheme.read(mapping)
        }
        private val explicitAnchor = Regex("\\s+\\{#([\\p{L}\\p{N}_-]+)}$")
        private val anchorSeparator = Regex("[^\\p{L}\\p{N}_-]+")
        private val metadataKey = Regex("^[a-zA-Z_][a-zA-Z0-9_.-]*:(?:\\s|$)")
        private val metadataEnd = Regex("(?m)^---(?:\n|$)")
        private val yamlSettings = LoadSettings.builder().setAllowDuplicateKeys(false)
            .setAllowRecursiveKeys(false).setMaxAliasesForCollections(0).setCodePointLimit(16_384).build()
        private val parser = UgmSyntax.install(Parser.builder()
            .maxOpenBlockParsers(48).maxInlineNesting(48)
            .includeSourceSpans(IncludeSourceSpans.BLOCKS_AND_INLINES)
            .extensions(listOf(TablesExtension.create(), StrikethroughExtension.create(),
                TaskListItemsExtension.create(), FootnotesExtension.create()))).build()
    }
}
