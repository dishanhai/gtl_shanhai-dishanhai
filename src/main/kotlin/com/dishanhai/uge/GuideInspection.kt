package com.dishanhai.uge

import com.google.gson.GsonBuilder
import dev.harrel.jsonschema.ValidatorFactory
import dev.harrel.jsonschema.providers.GsonNode

internal object GuideInspection {
    enum class View { DOCUMENT, SOURCES, AST, IR, LINKS, DIAGNOSTICS }

    private val pretty = GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create()
    private val schemaId = GuideId("gt_shanhai", "guide/schemas/knowledge_document.schema.json")
    private val validator by lazy { ValidatorFactory().withJsonNodeFactory(GsonNode.Factory()) }

    fun inspect(build: GuideBuild, compiler: GuideCompiler, query: String, view: View): List<String> {
        val expression = query.substringBefore('#')
        val fragment = query.substringAfter('#', "")
        val id = runCatching { GuideId.parse(expression) }.getOrNull()
        val doc = build.library.documents[id]
        val origin = doc?.origin
        val files = build.resources
        val logical = doc?.id
        val sources = build.dependencies[logical].orEmpty()
        val resource = files[id ?: origin?.resource] ?: files[origin?.resource]
        fun resourceLine(file: GuideResource): String {
            val stack = build.overrides[file.id].orEmpty()
            val sourceId = GuideId(file.id.namespace, "guide/generated_sources/${file.id.path.removePrefix("guide/")}.json")
            val generated = files[sourceId]?.takeIf { it.provider == file.provider }?.let { record ->
                runCatching { GuideJson.mapping(GuideJson.parse(record.text())) }.getOrNull()
            }
            val registered = if (generated == null) "" else
                "  ${generated["event"]} ${generated["entry"]} ${generated["script"] ?: ""}:${generated["line"] ?: ""}"
            return "${file.id}  [${file.provider}]  SHA-256 ${file.hash}" +
                (if (stack.size > 1) "  ${stack.joinToString(" → ")}" else "") + registered
        }
        fun tree(node: GuideNode, depth: Int): Sequence<String> = sequence {
            yield("  ".repeat(depth) + listOfNotNull(node.kind.name, node.stableId(), node.component?.toString(),
                node.text.take(160).takeIf(String::isNotBlank), node.target.takeIf(String::isNotBlank),
                node.origin?.let { "${it.resource}${it.pointer}:${node.line}:${node.column}" },
                node.semantics.annotations.takeIf(List<*>::isNotEmpty)?.joinToString { "${it.id} [${it.type}]" })
                .joinToString("  "))
            node.children.forEach { yieldAll(tree(it, depth + 1)) }
        }
        return when (view) {
            View.DOCUMENT -> buildList {
                if (doc != null) {
                    add("${doc.id}  ${doc.title}")
                    origin?.let { add("${it.resource}  [${it.provider}]") }
                    addAll(doc.headings.map { "#${it.anchor}  ${it.title}" })
                    addAll(doc.componentAnchors.sorted().map { "#$it" })
                    addAll(doc.indexes.map { it.toString() })
                    val ranges = doc.metadata["annotationRanges"] ?: doc.metadata["annotation_ranges"]
                    if (ranges != null) addAll(pretty.toJson(ranges).lines())
                }
                add("↻  ${build.rebuilt.sorted().joinToString()}")
                if (doc == null) addAll(build.library.documents.keys.sorted().map(GuideId::toString))
            }
            View.SOURCES -> buildList {
                val referenced = build.dependencies.values.flatten().toSet()
                addAll(files.values.asSequence().filter { file ->
                    file.id in sources || file.id == id || file.id.toString().contains(expression) ||
                        origin?.resource == file.id
                }.sortedBy { it.id }.map { file ->
                    resourceLine(file) + if (file.id !in referenced && file.id.path.startsWith("guide/shared/")) "  ⚠" else ""
                }.toList())
                for (step in build.resolutions[logical].orEmpty()) {
                    add("${step.source}  ${step.expression} → ${step.destination}  [${step.expectedExtensions.joinToString()}]")
                }
            }
            View.AST -> if (resource == null) emptyList() else runCatching {
                when (resource.id.path.substringAfterLast('.')) {
                    "md", "ugm" -> compiler.inspectMarkdown(resource.text()).take(4000).toList()
                    "json" -> {
                        val json = GuideJson.parse(resource.text())
                        val result = if (fragment.isBlank()) json else GuideWorkspace.select(json, fragment)
                        val validation = if ((json as? Map<*, *>)?.containsKey("schemaVersion") == true &&
                            GuideResourceResolver.documentPath(resource.id) != null) {
                            files[schemaId]?.let { schema ->
                                val report = validator.validate(schema.text(), resource.text())
                                if (report.isValid) listOf("JSON Schema ✓  ${schema.id}") else report.errors.take(100).map {
                                    "JSON Schema ✗  ${it.instanceLocation} [${it.keyword}] ${it.error}"
                                }
                            }.orEmpty()
                        } else emptyList()
                        validation + pretty.toJson(result).lineSequence().take(4000).toList()
                    }
                    else -> listOf(resourceLine(resource))
                }
            }.getOrElse { listOf(resourceLine(resource), it.message.orEmpty()) }
            View.IR -> doc?.body.orEmpty().asSequence().flatMap { tree(it, 0) }.take(4000).toList()
            View.LINKS -> buildList {
                for (target in build.library.semanticTargets().sortedBy { it.toString() }) {
                    val peers = build.library.backlinks(target)
                    if (query.isNotBlank() && !target.id.toString().contains(query) &&
                        peers.none { it.source.document == logical }) continue
                    add("${target.type.protocol}:${target.id}${target.part?.let { "#$it" }.orEmpty()}")
                    addAll(peers.map { "  ← ${it.source.document}${it.source.anchor?.let { a -> "#$a" }.orEmpty()}  ${it.label}" })
                    build.library.annotationsFor(target).forEach { add("  ↔ ${it.id}  ${it.summary}") }
                }
            }
            View.DIAGNOSTICS -> build.diagnostics.asSequence().filter {
                query.isBlank() || it.origin?.resource in sources || it.origin?.resource?.toString()?.contains(query) == true ||
                    it.resolution?.context?.document == logical
            }.flatMap { issue -> sequence {
                val problem = issue.resolution
                yield("[${problem?.code ?: "validation"}] ${issue.origin?.resource ?: problem?.context?.resource}" +
                    "${issue.origin?.pointer.orEmpty()}:${issue.line}:${issue.column} [${issue.origin?.provider.orEmpty()}]")
                yield(issue.message)
                if (problem != null) {
                    yield("  ${problem.expression} → ${problem.normalized.orEmptyId()} [${problem.expected?.protocol.orEmpty()}]")
                    if (problem.trace.isNotEmpty()) yield("  ${problem.trace.joinToString(" → ")}")
                    problem.suggestedFix?.let { yield("  $it") }
                }
            } }.toList()
        }.take(4000)
    }

    private fun GuideId?.orEmptyId() = this?.toString().orEmpty()
}
