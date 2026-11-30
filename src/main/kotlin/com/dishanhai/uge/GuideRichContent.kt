package com.dishanhai.uge

import com.dishanhai.sh_better_ui.kernel.api.UiId
import com.dishanhai.sh_better_ui.kernel.api.richtext.*

/** UGE lowers text to UUK's document. Annotations identify actions owned by the host. */
internal data class GuideRichContent(
    val document: RichDocument,
    val annotations: Map<UiId, Annotation>,
    val values: Map<UiId, Any>
) {
    data class Annotation(val action: GuideTextAction?, val tooltip: String?, val origin: GuideResourceOrigin? = null,
                          val references: List<GuideAnnotationRef> = emptyList())
    data class Image(val texture: GuideId, val width: Int, val height: Int)

    companion object {
        private val keyPattern = Regex("[a-zA-Z_][a-zA-Z0-9_.]{0,95}")
        private val formatPattern = Regex("[a-z][a-z0-9_./:-]{0,95}")

        fun lower(node: GuideNode, initial: RichStyle, annotation: Annotation?, theme: GuideTextTheme,
                  values: Map<String, Any>, prefix: String, missing: String,
                  describe: (GuideNode, GuideTextAction?) -> String? = { _, _ -> null },
                  image: (GuideNode) -> Image? = { null },
                  documentTitle: (String) -> String?): GuideRichContent {
            val builder = RichText.document(UiId("uge", "paragraph"))
            val annotations = linkedMapOf<UiId, Annotation>()
            val referenced = linkedMapOf<UiId, Any>()
            var index = 0
            fun add(mark: Annotation?, create: (UiId) -> InlineNode) {
                val id = UiId("uge", "paragraph/run_${index++}")
                builder.add(create(id))
                if (mark != null) annotations[id] = mark
            }
            fun visit(source: GuideNode, inherited: RichStyle, parent: Annotation?) {
                val local = source.richStyle
                var style = local.resolve(inherited, theme, values)
                var action = local.action ?: parent?.action
                var content = source.text
                when (source.kind) {
                    GuideKind.STRONG, GuideKind.HEADING -> style = GuideTextStyle(bold = true).resolve(style, theme, values)
                    GuideKind.EMPHASIS -> style = GuideTextStyle(italic = true).resolve(style, theme, values)
                    GuideKind.STRIKE -> style = GuideTextStyle(strike = true).resolve(style, theme, values)
                    GuideKind.CODE, GuideKind.CODE_BLOCK -> style = GuideTextStyle(color = GuideTextStyle.Color.Variable("accent"))
                        .resolve(style, theme, values)
                    GuideKind.LINK -> action = GuideTextAction(GuideTextAction.Type.LINK, source.target)
                    GuideKind.FOOTNOTE_REF -> {
                        content = "[${source.number.takeIf { it > 0 } ?: source.target}]"
                        action = GuideTextAction(GuideTextAction.Type.LINK, "#footnote-${source.target}")
                    }
                    else -> Unit
                }
                val payload = (source.arguments["value"] as? GuideValue.Text)?.value.orEmpty()
                if (source.component?.toString() == "uge:doc") {
                    action = GuideTextAction(GuideTextAction.Type.DOCUMENT, payload)
                    content = documentTitle(payload) ?: payload
                }
                // Explicit annotations take precedence for hover. A link still owns the click.
                val tooltip = local.tooltip ?: describe(source, action.takeIf { it != parent?.action })
                    ?: source.semantics.summary ?: parent?.tooltip
                val origin = if (action == parent?.action) parent?.origin ?: source.origin else source.origin
                val refs = (parent?.references.orEmpty() + source.semantics.annotations).distinct()
                val mark = if (action == null && tooltip == null && refs.isEmpty()) null else Annotation(action, tooltip, origin, refs)
                val authoredRefs = refs.filterNot { it.id.namespace == "uge" && it.id.path.startsWith("private_notes/") }
                if (action != null || authoredRefs.isNotEmpty()) {
                    val type = authoredRefs.firstNotNullOfOrNull { GuideAnnotationTypes.find(it.type) }
                    val color = if (style.color() != null) null else
                        type?.color?.let { GuideTextStyle.Color.Rgb(it) } ?: GuideTextStyle.Color.Variable("accent")
                    style = GuideTextStyle(color = color, underline = local.underline ?: type?.underline ?: true,
                        italic = local.italic ?: type?.italic?.takeIf { it }).resolve(style, theme, values)
                }
                if (source.kind == GuideKind.IMAGE) {
                    val asset = image(source)
                    if (asset != null) {
                        val alt = source.plainText()
                        add(mark) { ImageNode(it, UiId(asset.texture.namespace, asset.texture.path), asset.width, asset.height, alt) }
                        return
                    }
                }
                val component = source.component
                when (component?.toString()) {
                    "uge:lang" -> if (payload.isNotBlank()) add(mark) { LocalizedText(it, payload, payload, emptyList(), style) }
                    "uge:value" -> {
                        val format = (source.arguments["format"] as? GuideValue.Text)?.value.orEmpty()
                            .ifEmpty { if (values[payload] is Number) "number" else "plain" }
                        if (keyPattern.matches(payload) && formatPattern.matches(format)) {
                            val key = UiId("uge", payload.lowercase(java.util.Locale.ROOT))
                            values[payload]?.let { referenced[key] = it }
                            add(mark) { BindingText(it, key, format, missing, style) }
                        } else add(mark) { TextRun(it, missing, style) }
                    }
                    "uge:item", "uge:block", "uge:fluid", "uge:entity" -> {
                        val resource = runCatching { UiId.parse(payload) }.getOrNull()
                        if (resource == null) add(mark) { TextRun(it, payload, style) }
                        else {
                            val objectContent = when (component.path) {
                                "item" -> RichObjectNode.Item(resource, 1)
                                "block" -> RichObjectNode.Block(resource)
                                "fluid" -> RichObjectNode.Fluid(resource)
                                else -> RichObjectNode.Entity(resource)
                            }
                            add(mark) { RichObjectNode(it, objectContent, 16, 16, 14, payload) }
                        }
                    }
                    "uge:badge" -> add(mark) { TextRun(it, "〔$payload〕", style) }
                    "uge:math" -> add(mark) { TextRun(it, payload, style) }
                    "uge:rich" -> {
                        // Legacy UUK markup keeps its existing node types and bindings.
                        val markup = source.embeddedText
                        if (markup == null) add(mark) { TextRun(it, payload, style) }
                        else for (embedded in markup.nodes()) {
                            when (embedded) {
                                is TextRun -> add(mark) { TextRun(it, embedded.text(), embedded.style()) }
                                is BindingText -> {
                                    values[embedded.source().path()]?.let { referenced[embedded.source()] = it }
                                    add(mark) { BindingText(it, embedded.source(), embedded.format(), embedded.fallback(), embedded.style()) }
                                }
                                is LocalizedText -> add(mark) { LocalizedText(it, embedded.key(), embedded.fallback(), embedded.arguments(), embedded.style()) }
                                is ParagraphBreak -> add(mark) { ParagraphBreak(it, embedded.spacing()) }
                                is ImageNode -> add(mark) { ImageNode(it, embedded.texture(), embedded.intrinsicWidth(), embedded.intrinsicHeight(), embedded.altText()) }
                                is RichObjectNode -> add(mark) { RichObjectNode(it, embedded.content(), embedded.intrinsicWidth(),
                                    embedded.intrinsicHeight(), embedded.logicalHeight(), embedded.altText()) }
                                is RichExtensionNode -> add(mark) { TextRun(it, embedded.altText(), style) }
                            }
                        }
                    }
                    else -> if (content.isNotEmpty()) add(mark) { TextRun(it, content, style) }
                }
                source.children.forEach { visit(it, style, mark) }
            }
            if (prefix.isNotEmpty()) add(null) { TextRun(it, prefix, initial) }
            visit(node, initial, annotation)
            return GuideRichContent(builder.build(), annotations.toMap(), referenced.toMap())
        }
    }
}
