package com.dishanhai.uge

import com.dishanhai.sh_better_ui.kernel.api.UiId
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichTextMarkup
import com.dishanhai.uge.GuideJson.Companion.string
import com.google.gson.Gson
import java.io.DataInputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.FilterOutputStream
import java.math.BigDecimal
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * UGB stores portable guide IR in a bounded, compressed envelope.
 * Raw resources and world-dependent data providers remain owned by the loader.
 */
object GuideBinary {
    private val magic = byteArrayOf('U'.code.toByte(), 'G'.code.toByte(), 'B'.code.toByte())
    private const val version = 2

    @JvmStatic
    fun write(document: GuideDocument, target: OutputStream) {
        fun encode(node: GuideNode): Map<String, Any?> {
            val richMarkup = if (node.embeddedText == null) null else {
                requireNotNull((node.arguments["value"] as? GuideValue.Text)?.value) {
                    "Missing portable rich markup at line ${node.line}"
                }
            }
            return mapOf("kind" to node.kind.name, "text" to node.text, "number" to node.number,
                "target" to node.target, "children" to node.children.map(::encode),
                "component" to node.component?.toString(), "arguments" to node.arguments.mapValues { (_, v) ->
                    when (v) {
                        is GuideValue.Text -> v.value
                        is GuideValue.Number -> v.value
                        is GuideValue.Flag -> v.value
                    }
                }, "line" to node.line, "column" to node.column, "style" to style(node.richStyle),
                "annotations" to node.semantics.annotations.map { mapOf("id" to it.id.toString(), "type" to it.type) },
                "summary" to node.semantics.summary, "relation" to node.semantics.relation?.name,
                "semantics" to node.semantics.metadata.mapValues { (_, v) -> when (v) {
                    is GuideValue.Text -> v.value
                    is GuideValue.Number -> v.value
                    is GuideValue.Flag -> v.value
                } },
                "preview" to node.semantics.preview, "structured" to node.structured, "markup" to richMarkup,
                "source" to node.origin?.let {
                    mapOf("resource" to it.resource.toString(), "provider" to it.provider, "pointer" to it.pointer)
                })
        }
        val payload = Gson().toJson(mapOf("id" to document.id.toString(), "metadata" to document.metadata,
            "body" to document.body.map(::encode)))
        require(payload.length <= GuideCompiler.MAX_SOURCE) { "UGB IR exceeds the document budget" }
        target.write(magic)
        target.write(version)
        val owned = object : FilterOutputStream(target) {
            override fun close() = flush()
        }
        GZIPOutputStream(owned).use { it.write(payload.toByteArray(Charsets.UTF_8)) }
    }

    @JvmStatic
    fun read(id: GuideId, source: InputStream, origin: GuideResourceOrigin?, compiler: GuideCompiler): GuideDocument {
        val input = DataInputStream(source)
        try {
            require(input.readNBytes(magic.size).contentEquals(magic)) { "Unknown UGB signature or version" }
            val format = input.readUnsignedByte()
            require(format in 1..version) { "Unsupported UGB version $format" }
            val bytes = GZIPInputStream(input).use { it.readNBytes(GuideResource.MAX_BYTES + 1) }
            require(bytes.size <= GuideResource.MAX_BYTES) { "UGB IR exceeds the document budget" }
            val tree = GuideJson.mapping(GuideJson.parse(bytes.toString(Charsets.UTF_8)))
            require(tree["id"] == id.toString()) { "UGB logical ID must match $id" }
            val issues = mutableListOf<GuideDiagnostic>()
            fun decode(raw: Any?): GuideNode {
                val value = GuideJson.mapping(raw)
                val kind = GuideKind.valueOf(value.string("kind", required = true))
                val line = (value["line"] as? Int ?: 0).coerceAtLeast(0)
                val component = value["component"]?.let { GuideId.parse(value.string("component")) }
                require((kind == GuideKind.COMPONENT) == (component != null)) { "Invalid UGB component node" }
                val arguments = if (component == null) emptyMap() else GuideCompiler.componentArguments(component,
                    requireNotNull(compiler.schema(component)) { "Unregistered component $component" },
                    GuideJson.mapping(value["arguments"]).mapValues { (_, parameter) -> scalar(parameter) }) {
                    issues += GuideDiagnostic(line, it, origin)
                }
                val parameters = GuideJson.mapping(value["style"]).mapValues { (_, parameter) -> scalar(parameter) }
                val annotations = (value["annotations"] as? List<*>).orEmpty().map { entry ->
                    val annotation = GuideJson.mapping(entry)
                    GuideAnnotationRef(GuideId.parse(annotation.string("id", required = true)), annotation.string("type", required = true))
                }
                val sourceOrigin = if (format == 1 || value["source"] == null) origin else {
                    val source = GuideJson.mapping(value["source"])
                    val resource = GuideId.parse(source.string("resource", required = true))
                    require(resource.path.startsWith("guide/")) { "UGB node references a resource outside guide/" }
                    GuideResourceOrigin(resource, source.string("provider", required = true), source.string("pointer"))
                }
                val markup = if (format == 1) null else (value["markup"] as? String)?.let {
                    require(component?.toString() == "uge:rich") { "Invalid embedded UGB rich markup" }
                    RichTextMarkup.parse(UiId("cosmos", "guide/markup"), it)
                }
                return GuideNode(kind, value.string("text"), value["number"] as? Int ?: 0, value.string("target"),
                    (value["children"] as? List<*>).orEmpty().map(::decode), component, arguments, line,
                    GuideTextStyle.read(parameters), embeddedText = markup, origin = sourceOrigin, semantics = GuideSemantics(annotations,
                        value["relation"]?.let { GuideRelation.valueOf(value.string("relation")) },
                        value["summary"]?.let { value.string("summary") }, value["preview"] as? Boolean ?: true,
                        GuideJson.mapping(value["semantics"]).mapValues { (_, attribute) -> scalar(attribute) }),
                    structured = GuideJson.mapping(value["structured"]), column = value["column"] as? Int ?: 0)
            }
            val body = (tree["body"] as? List<*>)?.map(::decode) ?: throw IllegalArgumentException("Missing UGB body")
            return compiler.finish(id, GuideJson.mapping(tree["metadata"]), body, issues, origin, readIndexes = false)
        } catch (error: java.io.IOException) {
            throw IllegalArgumentException("Invalid UGB payload", error)
        }
    }

    private fun style(style: GuideTextStyle) = buildMap<String, Any?> {
        style.classes.takeIf { it.isNotEmpty() }?.let { put("class", it.joinToString(" ")) }
        when (val color = style.color) {
            is GuideTextStyle.Color.Rgb -> put("color", "#%06x".format(color.value))
            is GuideTextStyle.Color.Variable -> put("color", "\$theme.${color.name}")
            is GuideTextStyle.Color.Conditional -> put("color", "{{ ${color.field} ? theme.${color.yes} : theme.${color.no} }}")
            null -> Unit
        }
        style.font?.let { put("font", it.toString()) }
        style.bold?.let { put("bold", it) }
        style.italic?.let { put("italic", it) }
        style.underline?.let { put("underline", it) }
        style.strike?.let { put("strike", it) }
        style.obfuscated?.let { put("obfuscated", it) }
        style.alignment?.let { put("align", it.name) }
        style.action?.let { put("action", it.type.id); put("target", it.target) }
        style.tooltip?.let { put("tooltip", it) }
    }

    private fun scalar(value: Any?) = when (value) {
        is String -> GuideValue.Text(value)
        is Int -> GuideValue.Number(value.toBigDecimal())
        is BigDecimal -> GuideValue.Number(value)
        is Boolean -> GuideValue.Flag(value)
        else -> throw IllegalArgumentException("Invalid UGB scalar")
    }
}
