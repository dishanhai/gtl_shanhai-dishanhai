package com.dishanhai.uge

import org.commonmark.node.Block
import org.commonmark.node.CustomBlock
import org.commonmark.node.CustomNode
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.HtmlBlock
import org.commonmark.node.Node
import org.commonmark.node.SourceSpan
import org.commonmark.internal.InlineParserImpl
import org.commonmark.parser.Parser
import org.commonmark.parser.SourceLine
import org.commonmark.parser.SourceLines
import org.commonmark.parser.beta.InlineContentParser
import org.commonmark.parser.beta.InlineContentParserFactory
import org.commonmark.parser.beta.LinkResult
import org.commonmark.parser.beta.ParsedInline
import org.commonmark.parser.beta.Scanner
import org.commonmark.parser.block.AbstractBlockParser
import org.commonmark.parser.block.BlockContinue
import org.commonmark.parser.block.BlockStart
import org.commonmark.parser.block.ParserState
import java.util.BitSet

internal object UgmSyntax {
    private const val spanMarker = '\u0001'
    private val name = Regex("[a-z][a-z0-9_:-]*")
    private val key = Regex("[a-z][a-z0-9_-]*")
    private val binding = Regex("[a-zA-Z_][a-zA-Z0-9_.]*")

    class Inline(val id: String, val arguments: Map<String, GuideValue>) : CustomNode()
    class Container(val id: String, var source: String) : CustomBlock() { var closed = false }
    class Span(val source: String) : CustomNode()
    class SemanticLink(destination: String, title: String?, val attributes: String) :
        org.commonmark.node.Link(destination, title)

    fun install(builder: Parser.Builder): Parser.Builder = builder
        .linkMarker(spanMarker)
        .inlineParserFactory { context ->
            val parser = InlineParserImpl(context)
            org.commonmark.parser.InlineParser { source, node ->
                val marked = markSpans(source)
                parser.parse(marked.source, node)
                if (marked.offsets.isNotEmpty()) restoreSpans(node, marked.offsets)
            }
        }
        .linkProcessor { link, scan, _ ->
            if (link.marker()?.literal == spanMarker.toString()) {
                scan.setPosition(link.afterTextBracket())
                val attributes = styleSuffix(scan)
                if (attributes == null) LinkResult.none()
                else LinkResult.wrapTextIn(Span(attributes), scan.position()).includeMarker()
            } else if (link.marker() == null && link.destination() != null) {
                val start = scan.position()
                val attributes = styleSuffix(scan)
                if (attributes == null) {
                    scan.setPosition(start)
                    LinkResult.none()
                } else LinkResult.wrapTextIn(SemanticLink(link.destination(), link.title(), attributes), scan.position())
            } else {
                LinkResult.none()
            }
        }
        .customBlockParserFactory { state, _ ->
            val line = state.line.content.subSequence(state.nextNonSpaceIndex, state.line.content.length).toString()
            val fence = line.takeWhile { it == ':' }.length
            val id = line.drop(fence).takeWhile { !it.isWhitespace() && it != '{' }
            if (state.indent >= 4 || fence < 3 || ':' !in id || !name.matches(id)) BlockStart.none()
            else BlockStart.of(ContainerParser(Container(id, line.drop(fence + id.length).trim()), fence))
                .atIndex(state.line.content.length)
        }
        .customInlineContentParserFactory(object : InlineContentParserFactory {
            override fun getTriggerCharacters() = setOf('@', '{')
            override fun create() = InlineContentParser { state ->
                val scan = state.scanner()
                val node = if (scan.next('@')) component(scan) else data(scan)
                if (node == null) ParsedInline.none() else ParsedInline.of(node, scan.position())
            }
        })

    private class ContainerParser(private val node: Container, private val fence: Int) : AbstractBlockParser() {
        private var header = node.id in listOf("uge:richtext", "uge:annotation") &&
            node.source.startsWith('{') && !node.source.endsWith('}')
        override fun isContainer() = true
        override fun canContain(block: Block) = true
        override fun getBlock() = node
        override fun tryContinue(state: ParserState): BlockContinue {
            val active = state.activeBlockParser.block
            if (state.indent < 4 && active !is FencedCodeBlock && active !is HtmlBlock) {
                val line = state.line.content.subSequence(state.nextNonSpaceIndex, state.line.content.length).trimEnd()
                if (line.length == fence && line.all { it == ':' }) {
                    node.closed = true
                    return BlockContinue.finished()
                }
            }
            if (header && node.source.length < 4096) {
                val line = state.line.content.toString().trim()
                node.source += "\n$line"
                header = !line.endsWith('}')
                return BlockContinue.atIndex(state.line.content.length)
            }
            return BlockContinue.atIndex(state.index)
        }
    }

    // Mark UGM openers so CommonMark keeps surrounding brackets active after a nested span or link.
    private data class Marked(val source: SourceLines, val offsets: Map<Int, MarkedLine> = emptyMap())
    private data class MarkedLine(val startColumn: Int, val markers: List<Int>)

    private fun markSpans(lines: SourceLines): Marked {
        val source = lines.content
        if ("]{" !in source) return Marked(lines)
        val open = ArrayDeque<Int>()
        val markers = BitSet()
        var index = 0
        while (index < source.length) {
            when (source[index]) {
                '\\' -> if (index + 1 < source.length) index++
                '`' -> {
                    val start = index
                    while (index + 1 < source.length && source[index + 1] == '`') index++
                    val length = index - start + 1
                    var end = index + 1
                    while (end < source.length) {
                        end = source.indexOf('`', end)
                        if (end < 0) break
                        val next = end
                        while (end < source.length && source[end] == '`') end++
                        if (end - next == length) { index = end - 1; break }
                    }
                }
                '[' -> open.addLast(index)
                ']' -> {
                    val start = open.removeLastOrNull()
                    if (start != null && (start == 0 || source[start - 1] != '!') && source.getOrNull(index + 1) == '{') {
                        val state = StyleSuffix()
                        val limit = minOf(index + 4097, source.length)
                        for (end in index + 2 until limit) if (state.read(source[end])) {
                            markers.set(start)
                            index = end
                            break
                        }
                    }
                }
            }
            index++
        }
        if (markers.isEmpty) return Marked(lines)
        var offset = 0
        val offsets = mutableMapOf<Int, MarkedLine>()
        val marked = SourceLines.of(lines.lines.map { line ->
            val columns = mutableListOf<Int>()
            val marked = buildString {
                line.content.forEach { c ->
                    if (markers[offset]) {
                        columns += length
                        append(spanMarker)
                    }
                    append(c)
                    offset++
                }
            }
            offset++
            val span = line.sourceSpan
            if (columns.isEmpty()) line
            else if (span == null) SourceLine.of(marked, null)
            else {
                offsets[span.lineIndex] = MarkedLine(span.columnIndex, columns)
                SourceLine.of(marked, SourceSpan.of(span.lineIndex, span.columnIndex, span.inputIndex, span.length + columns.size))
            }
        })
        return Marked(marked, offsets)
    }

    private fun restoreSpans(node: Node, offsets: Map<Int, MarkedLine>) {
        for (child in generateSequence(node.firstChild) { it.next }) {
            child.sourceSpans = child.sourceSpans.mapNotNull { span ->
                val line = offsets[span.lineIndex] ?: return@mapNotNull span
                val relative = span.columnIndex - line.startColumn
                val start = line.markers.count { it < relative }
                val end = line.markers.count { it < relative + span.length }
                val length = span.length + start - end
                if (length == 0) null else SourceSpan.of(span.lineIndex, span.columnIndex - start, span.inputIndex - start, length)
            }
            restoreSpans(child, offsets)
        }
    }

    private class StyleSuffix {
        private var quote = '\u0000'
        private var escape = false
        private var depth = 1

        fun read(c: Char): Boolean {
            when {
                escape -> escape = false
                quote != '\u0000' -> if (c == '\\') escape = true else if (c == quote) quote = '\u0000'
                c == '"' || c == '\'' -> quote = c
                c == '{' -> depth++
                c == '}' -> depth--
            }
            return depth == 0
        }
    }

    private fun styleSuffix(scan: Scanner): String? {
        val start = scan.position()
        if (!scan.next('{')) return null
        val suffix = StyleSuffix()
        repeat(4095) {
            if (!scan.hasNext()) return null
            val c = scan.peek()
            scan.next()
            if (suffix.read(c)) return scan.getSource(start, scan.position()).content
        }
        return null
    }

    private fun component(scan: Scanner): Inline? {
        val id = read(scan) { it in 'a'..'z' || it in '0'..'9' || it in "_:-" }
        if (!name.matches(id) || !scan.next('[')) return null
        val payload = StringBuilder()
        while (scan.hasNext() && scan.peek() != '\n' && payload.length < 4096) {
            if (scan.next(']')) return Inline(if (':' in id) id else "uge:$id",
                mapOf("value" to GuideValue.Text(payload.toString())))
            val c = scan.peek()
            scan.next()
            if (c == '\\' && (scan.peek() == ']' || scan.peek() == '\\')) {
                payload.append(scan.peek())
                scan.next()
            } else payload.append(c)
        }
        return null
    }

    private fun data(scan: Scanner): Inline? {
        if (!scan.next("{{")) return null
        val text = read(scan) { it != '}' && it != '\n' }
        if (!scan.next("}}")) return null
        val path = text.substringBefore('|').trim()
        val format = text.substringAfter('|', "").trim()
        if (!binding.matches(path) || format.isNotEmpty() && !key.matches(format)) return null
        return Inline("uge:value", mapOf("value" to GuideValue.Text(path), "format" to GuideValue.Text(format)))
    }

    private fun read(scan: Scanner, predicate: (Char) -> Boolean): String {
        val start = scan.position()
        repeat(4096) {
            if (!scan.hasNext() || !predicate(scan.peek())) return scan.getSource(start, scan.position()).content
            scan.next()
        }
        return scan.getSource(start, scan.position()).content
    }

    fun arguments(source: String): Map<String, GuideValue> {
        if (source.isEmpty()) return emptyMap()
        require(source.startsWith('{') && source.endsWith('}')) { "Expected {name=value} parameters" }
        var offset = 1
        val end = source.lastIndex
        return buildMap {
            fun spaces() { while (offset < end && source[offset].isWhitespace()) offset++ }
            spaces()
            while (offset < end) {
                val start = offset
                while (offset < end && !source[offset].isWhitespace() && source[offset] != '=') offset++
                val name = source.substring(start, offset)
                spaces()
                require(key.matches(name) && offset < end && source[offset++] == '=') { "Expected parameter name=value" }
                spaces()
                require(offset < end) { "Missing value for $name" }
                val value = if (source[offset] == '"' || source[offset] == '\'') {
                    val quote = source[offset++]
                    GuideValue.Text(buildString {
                        while (offset < end && source[offset] != quote) {
                            val c = source[offset++]
                            if (c == '\\') {
                                require(offset < end && (source[offset] == quote || source[offset] == '\\')) { "Invalid quoted escape" }
                                append(source[offset++])
                            } else append(c)
                        }
                        require(offset < end && source[offset++] == quote) { "Unterminated quoted value" }
                    })
                } else if (source[offset] == '[') {
                    val begin = offset++
                    var quoted = false
                    while (offset < end) {
                        val c = source[offset++]
                        if (c == '\\' && quoted) {
                            require(offset < end) { "Invalid JSON array escape" }
                            offset++
                        } else if (c == '"') quoted = !quoted
                        else if (c == ']' && !quoted) break
                    }
                    GuideValue.Text(source.substring(begin, offset))
                } else {
                    val begin = offset
                    while (offset < end && !source[offset].isWhitespace()) offset++
                    val raw = source.substring(begin, offset)
                    when (raw) {
                        "true", "false" -> GuideValue.Flag(raw == "true")
                        else -> raw.toBigDecimalOrNull()?.let(GuideValue::Number) ?: GuideValue.Text(raw)
                    }
                }
                require(offset == end || source[offset].isWhitespace()) { "Separate parameters with whitespace" }
                require(put(name, value) == null) { "Duplicate parameter $name" }
                spaces()
            }
        }
    }
}
