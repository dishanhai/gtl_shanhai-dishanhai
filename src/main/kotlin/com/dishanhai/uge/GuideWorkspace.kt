package com.dishanhai.uge

import com.dishanhai.uge.GuideJson.Companion.string
import java.security.MessageDigest

fun interface GuideResourceProvider {
    fun resources(language: String): Collection<GuideResource>
}

/** A resource pack entry. Construct owned snapshots on the loader's preparation thread. */
class GuideResource(val id: GuideId, val provider: String, payload: ByteArray) {
    private val bytes = payload.copyOf()
    val hash: String = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()
    val origin = GuideResourceOrigin(id, provider)
    init { require(bytes.size <= MAX_BYTES) { "Guide resource is too large: $id" } }
    fun open() = bytes.inputStream()
    internal fun text() = bytes.toString(Charsets.UTF_8)
    internal fun version() = provider to hash

    companion object {
        const val MAX_BYTES = GuideCompiler.MAX_SOURCE * 4
    }
}

data class GuideBuild(
    val library: GuideLibrary,
    val dependencies: Map<GuideId, Set<GuideId>>,
    val diagnostics: List<GuideDiagnostic>,
    val rebuilt: Set<GuideId>,
    val resources: Map<GuideId, GuideResource> = emptyMap(),
    val overrides: Map<GuideId, List<String>> = emptyMap(),
    val resolutions: Map<GuideId, List<GuideResourceStep>> = emptyMap()
)

data class GuideResourceStep(val source: GuideId, val expression: String, val destination: GuideId,
                             val expectedExtensions: Set<String>)

/** Retains compilation and dependency results across reloads. Published libraries are immutable snapshots. */
class GuideWorkspace(private val compiler: GuideCompiler) {
    private data class Input(val root: GuideId, val locale: String, val patches: List<GuideId> = emptyList())
    private data class Compiled(val input: Input, val document: GuideDocument?, val dependencies: Set<GuideId>,
                                val logical: Set<GuideId>, val diagnostics: List<GuideDiagnostic>,
                                val resolutions: List<GuideResourceStep>)
    private data class SourceKey(val id: GuideId, val version: Pair<String, String>)
    private val json = GuideJson(compiler)
    private val jsonCache = mutableMapOf<SourceKey, Result<Any?>>()
    private val localeCache = mutableMapOf<SourceKey, String>()
    private val markdownCache = mutableMapOf<Pair<SourceKey, GuideId>, Result<GuideDocument>>()
    private var previous = emptyMap<GuideId, Compiled>()
    private var previousLibrary = GuideLibrary.EMPTY
    private var versions = emptyMap<GuideId, Pair<String, String>>()
    private var selected = emptyMap<GuideId, Input>()

    @Synchronized
    fun reload(resources: Collection<GuideResource>, language: String, fallback: List<String> = emptyList(),
               themes: Map<GuideId, GuideTextTheme> = emptyMap()): GuideBuild {
        val files = resources.associateBy(GuideResource::id)
        require(files.size == resources.size) { "Duplicate physical guide resource" }
        val nextVersions = files.mapValues { it.value.version() }
        val changed = (versions.keys + nextVersions.keys).filterTo(hashSetOf()) { versions[it] != nextVersions[it] }
        localeCache.keys.removeIf { nextVersions[it.id] != it.version }
        jsonCache.keys.removeIf { nextVersions[it.id] != it.version }
        val candidates = files.keys.sorted().mapNotNull { path ->
            GuideResourceResolver.documentPath(path)?.let { (id, locale) -> id to Input(path, locale) }
        }.groupBy({ it.first }, { it.second })
        val duplicates = mutableListOf<GuideDiagnostic>()
        val patchTargets = files.keys.sorted().mapNotNull { file ->
            val path = file.path.removePrefix("guide/patches/")
            val parts = path.split('/')
            if (path == file.path || parts.size < 4 || !path.endsWith(".json")) null else {
                (GuideId(parts[1], parts.subList(2, parts.lastIndex).joinToString("/")) to parts[0]) to file
            }
        }.groupBy({ it.first }, { it.second })
        val nextSelected = candidates.mapNotNull { (id, entries) ->
            entries.groupBy(Input::locale).forEach { (locale, same) ->
                if (same.size > 1) duplicates += GuideDiagnostic(0,
                    "Duplicate document ID $id in $locale: ${same.joinToString { it.root.toString() }}",
                    files.getValue(same.first().root).origin)
            }
            val default = entries.asSequence().map { files.getValue(it.root) }.mapNotNull(::declaredLocale).firstOrNull()
            val locales = GuideResourceResolver.locales(language, default, fallback)
            entries.filter { it.locale in locales }.minWithOrNull(compareBy<Input> { locales.indexOf(it.locale) }
                .thenBy { GuideResourceResolver.documentExtensions.indexOf(it.root.path.substringAfterLast('.')) })
                ?.let { id to it.copy(patches = patchTargets[id to it.locale].orEmpty()) }
        }.toMap()
        val changedLogical = (selected.keys + nextSelected.keys).filterTo(hashSetOf()) { selected[it] != nextSelected[it] }
        markdownCache.keys.removeIf { (key, _) -> nextVersions[key.id] != key.version }
        val rebuilt = linkedSetOf<GuideId>()
        val compiled = nextSelected.mapValues { (id, input) ->
            val prior = previous[id]
            if (prior != null && prior.input == input && prior.dependencies.none { it in changed }
                && prior.logical.none { it in changedLogical }) prior
            else {
                rebuilt += id
                Assembly(id, files, nextSelected).compile(input)
            }
        }
        val library = GuideLibrary(compiled.mapNotNull { (id, result) -> result.document?.let { id to it } }.toMap(),
            themes, previousLibrary)
        versions = nextVersions
        selected = nextSelected
        previous = compiled
        previousLibrary = library
        return GuideBuild(library, compiled.mapValues { it.value.dependencies },
            duplicates + compiled.values.flatMap(Compiled::diagnostics) + library.linkDiagnostics, rebuilt, files,
            resolutions = compiled.mapValues { it.value.resolutions })
    }

    private fun declaredLocale(resource: GuideResource): String? =
        localeCache.getOrPut(SourceKey(resource.id, resource.version())) {
            when (resource.id.path.substringAfterLast('.')) {
                "md", "ugm" -> compiler.declaredLanguage(resource.text())
                "json" -> (readJson(resource).getOrNull() as? Map<*, *>)?.get("defaultLanguage") as? String
                else -> null
            }.orEmpty()
        }.ifEmpty { null }

    private fun readJson(file: GuideResource) =
        jsonCache.getOrPut(SourceKey(file.id, file.version())) { runCatching { GuideJson.parse(file.text()) } }

    private inner class Assembly(
        val id: GuideId, val files: Map<GuideId, GuideResource>, val documents: Map<GuideId, Input>
    ) {
        val dependencies = linkedSetOf<GuideId>()
        val logical = linkedSetOf<GuideId>()
        val issues = mutableListOf<GuideDiagnostic>()
        private val resolutions = linkedSetOf<GuideResourceStep>()
        private val stack = ArrayDeque<Pair<GuideId, String?>>()
        private var expanded = 0

        fun compile(input: Input): Compiled {
            val resource = files.getValue(input.root)
            val context = ResolveContext(id, input.root, language = input.locale)
            val document = attempt(resource.origin, context) {
                val source = loadDocument(id, resource)
                val body = scoped(resource.id, null, context) { expand(source.body, context) }
                val (metadata, patched) = patch(source.metadata, body, input.patches, context)
                for (definition in (metadata["annotations"] as? Map<*, *>)?.values.orEmpty()) {
                    for (target in ((definition as? Map<*, *>)?.get("targets") as? List<*>).orEmpty().take(64)) {
                        attempt(resource.origin, context) {
                            require(target is String) { "Expected a semantic target reference" }
                            val reference = GuideResourceResolver.parse(target, context)
                            if (reference.type == ResourceReference.Type.SVG) {
                                val svg = requireNotNull(reference.id)
                                require(svg.path.startsWith("guide/") && svg.path.substringAfterLast('.') in GuideResourceResolver.vectorExtensions) {
                                    "An SVG annotation must use an SVG resource inside guide/"
                                }
                                locate(reference.copy(type = ResourceReference.Type.RESOURCE), target, context, GuideResourceResolver.vectorExtensions)
                            }
                        }
                    }
                }
                compiler.finish(id, metadata, patched, issues, resource.origin)
            }
            return Compiled(input, document, dependencies.toSet(), logical.toSet(), issues.toList(), resolutions.toList())
        }

        private fun loadDocument(document: GuideId, resource: GuideResource): GuideDocument {
            dependencies += resource.id
            val parsed = when (resource.id.path.substringAfterLast('.')) {
                "md", "ugm" -> {
                    val key = SourceKey(resource.id, resource.version()) to document
                    markdownCache.getOrPut(key) { runCatching {
                        compiler.compileMarkdown(document, resource.text(), finalize = false)
                    } }.getOrThrow()
                        .let { it.copy(body = it.body.map { node -> withOrigin(node, resource.origin) }) }
                }
                "json" -> json.document(document, GuideJson.mapping(readJson(resource)), resource.origin) { node, pointer ->
                    template(node, ResolveContext(document, resource.id), pointer)
                }
                "ugb" -> resource.open().use { GuideBinary.read(document, it, resource.origin, compiler) }
                else -> throw IllegalArgumentException("Unsupported guide document format")
            }
            issues += parsed.diagnostics.filterNot { it.message.startsWith("indexes[") }
                .map { if (it.origin == null) it.copy(origin = resource.origin) else it }
            return parsed
        }

        private fun withOrigin(node: GuideNode, origin: GuideResourceOrigin): GuideNode =
            node.copy(origin = origin, children = node.children.map { withOrigin(it, origin) })

        private fun patch(metadata: Map<String, Any?>, source: List<GuideNode>, patches: List<GuideId>,
                          context: ResolveContext): Pair<Map<String, Any?>, List<GuideNode>> {
            val parsed = patches.mapNotNull { key ->
                val file = files.getValue(key)
                attempt(file.origin, context.copy(resource = key)) {
                    val patch = GuideJson.mapping(readJson(file))
                    require(patch["schemaVersion"] == 1) { "Expected guide patch schemaVersion 1" }
                    val priority = patch["priority"] ?: 0
                    require(priority is Int) { "Expected integer patch priority" }
                    Triple(file, patch, priority)
                }
            }.sortedWith(compareBy({ it.third }, { it.first.id }))
            var body = source
            var fields = metadata
            val modified = mutableMapOf<Pair<Int, String>, GuideId>()
            for ((file, patch, priority) in parsed) {
                val local = context.copy(resource = file.id)
                val result = attempt(file.origin, local) {
                    var next = body
                    val touched = linkedSetOf<String>()
                    val edits = patch["operations"] as? List<*> ?: throw IllegalArgumentException("Expected patch operations")
                    for ((index, entry) in edits.withIndex()) {
                        val edit = GuideJson.mapping(entry)
                        val op = edit.string("op", required = true)
                        if (op == "append-markdown") {
                            val markup = compiler.compile(id, edit.string("markdown", required = true))
                            next += expand(markup.body.map { withOrigin(it, file.origin) }, local)
                            continue
                        }
                        val inserted = if (op == "remove") emptyList() else {
                            val origin = file.origin.copy(pointer = "/operations/$index/content")
                            expand(json.nodes(edit["content"], origin, issues, origin.pointer) { node, path ->
                                template(node, local, path)
                            }, local)
                        }
                        when (op) {
                            "append" -> next += inserted
                            "insert-before", "insert-after", "replace", "remove" -> {
                                val anchor = edit.string("target", required = true)
                                val owners = modified[priority to anchor]
                                require(owners == null) { "Patch conflict on $anchor with $owners at priority $priority" }
                                touched += anchor
                                var count = 0
                                fun rewrite(nodes: List<GuideNode>): List<GuideNode> = nodes.flatMap { node ->
                                    val nodeId = if (node.kind == GuideKind.HEADING) node.target
                                    else (node.arguments["id"] as? GuideValue.Text)?.value ?: node.structured["id"]
                                    if (nodeId != anchor) listOf(node.copy(children = rewrite(node.children)))
                                    else {
                                        count++
                                        when (op) {
                                            "insert-before" -> inserted + node
                                            "insert-after" -> listOf(node) + inserted
                                            else -> inserted
                                        }
                                    }
                                }
                                next = rewrite(next)
                                require(count == 1) { "Patch target $anchor must identify one node, found $count" }
                            }
                            else -> throw IllegalArgumentException("Unknown guide patch operation $op")
                        }
                    }
                    val overrides = patch["metadata"]?.let(GuideJson::mapping).orEmpty()
                    require(overrides.keys.all { it in patchableMetadata }) { "Unsupported patch metadata field" }
                    val indexes = patch["indexes"]?.let { require(it is List<*>); it }.orEmpty()
                    val nextFields = fields + overrides + ("indexes" to ((fields["indexes"] as? List<*>).orEmpty() + indexes))
                    touched.forEach { modified[priority to it] = file.id }
                    nextFields to next
                }
                if (result != null) {
                    fields = result.first
                    body = result.second
                }
            }
            return fields to body
        }

        private fun expand(nodes: List<GuideNode>, context: ResolveContext, depth: Int = 0): List<GuideNode> {
            require(depth <= 128) { "Expanded guide exceeds the tree depth budget" }
            return nodes.flatMap { node ->
                require(++expanded <= 60_000) { "Expanded knowledge document exceeds the node budget" }
                val local = node.origin?.let { context.copy(resource = it.resource) } ?: context
                val source = (node.arguments["src"] as? GuideValue.Text)?.value
                val pointer = (node.arguments["pointer"] as? GuideValue.Text)?.value
                when {
                    node.component == GuideCompiler.INCLUDE -> {
                        if (source == null) emptyList() else attempt(node.origin, local, node.line, node.column) {
                            include(source, pointer, local, depth + 1)
                        }.orEmpty()
                    }
                    node.kind == GuideKind.CODE_BLOCK && node.target == "uge:json" ->
                        attempt(node.origin, local, node.line, node.column) {
                            val parsed = json.nodes(GuideJson.parse(node.text), node.origin, issues, "") { value, path ->
                                template(value, local, path)
                            }
                            expand(parsed, local, depth + 1)
                        }.orEmpty()
                    node.component == vectorComponent && source != null ->
                        attempt(node.origin, local, node.line, node.column) {
                            val reference = GuideResourceResolver.parse(source, local)
                            require(reference.type in setOf(ResourceReference.Type.RESOURCE, ResourceReference.Type.SVG)) {
                                "Expected a local SVG resource"
                            }
                            val file = locate(reference.copy(type = ResourceReference.Type.RESOURCE), source, local,
                                GuideResourceResolver.vectorExtensions)
                            listOf(node.copy(arguments = node.arguments + ("src" to GuideValue.Text(file.id.toString())),
                                target = reference.fragment.orEmpty()))
                        }.orEmpty()
                    node.component != null && source != null ->
                        attempt(node.origin, local, node.line, node.column) {
                            component(node, source, pointer, local, depth + 1)
                        }.orEmpty()
                    else -> listOf(node.copy(children = expand(node.children, local, depth + 1)))
                }
            }
        }

        private fun component(node: GuideNode, expression: String, pointer: String?, context: ResolveContext,
                              depth: Int): List<GuideNode> {
            val id = requireNotNull(node.component)
            val reference = GuideResourceResolver.parse(expression, context)
            val file = locate(reference, expression, context, setOf("json"))
            val fragment = pointer ?: reference.fragment
            require(pointer == null || reference.fragment == null) { "Specify a fragment or pointer once" }
            return scoped(file.id, fragment, context) {
                val root = readJson(file)
                guardAccess((root as? Map<*, *>)?.get("classification"), expression, context, file.id)
                val raw = GuideJson.mapping(select(root, fragment.orEmpty()))
                require(raw["type"] == null || raw["type"] == id.toString()) { "Component resource type must be $id" }
                val arguments = (node.arguments - "src" - "pointer").mapValues { (_, v) ->
                    when (v) {
                        is GuideValue.Text -> v.value
                        is GuideValue.Number -> v.value
                        is GuideValue.Flag -> v.value
                    }
                }
                val data = if ("nodes" in raw && id.toString() in graphComponents) mapOf("graph" to raw) else raw
                val overrides = data["parameters"]?.let(GuideJson::mapping).orEmpty() + arguments
                val local = context.copy(resource = file.id)
                val definition = data + ("parameters" to overrides) + ("type" to id.toString())
                val loaded = json.nodes(definition, file.origin, issues, fragment.orEmpty()) { row, path ->
                    template(row, local, path)
                }.single()
                expand(listOf(loaded.copy(children = loaded.children + node.children)), local, depth)
            }
        }

        private fun include(expression: String, pointer: String?, context: ResolveContext, depth: Int): List<GuideNode> {
            val reference = GuideResourceResolver.parse(expression, context)
            val file = locate(reference, expression, context)
            val fragment = pointer ?: reference.fragment
            require(pointer == null || reference.fragment == null) { "Specify a fragment or pointer once" }
            val local = context.copy(resource = file.id)
            return scoped(file.id, fragment, context) {
                val extension = file.id.path.substringAfterLast('.')
                val body = if (extension == "json") {
                    val root = readJson(file)
                    guardAccess((root as? Map<*, *>)?.get("classification"), expression, context, file.id)
                    val selected = if (fragment?.startsWith('/') == true || pointer != null) {
                        select(root, fragment.orEmpty())
                    } else root
                    if (selected is Map<*, *> && "content" in selected && "schemaVersion" in selected) {
                        json.document(GuideResourceResolver.documentPath(file.id)?.first ?: id, GuideJson.mapping(selected),
                            file.origin) { node, path -> template(node, local, path) }.body
                    } else json.nodes(selected, file.origin, issues, if (selected === root) "" else fragment.orEmpty()) { node, path ->
                        template(node, local, path)
                    }
                } else {
                    require(pointer == null && fragment?.startsWith('/') != true) { "JSON Pointer requires a JSON resource" }
                    val document = loadDocument(GuideResourceResolver.documentPath(file.id)?.first ?: id, file)
                    guardAccess(document.metadata["classification"], expression, context, file.id)
                    document.body
                }
                if (fragment == null || fragment.startsWith('/') || pointer != null) expand(body, local, depth)
                else if (body.any { it.kind == GuideKind.HEADING && it.target == fragment }) {
                    expand(section(body, fragment, expression, local), local, depth)
                } else section(expand(body, local, depth), fragment, expression, local)
            }
        }

        private fun section(body: List<GuideNode>, anchor: String, expression: String, context: ResolveContext): List<GuideNode> {
            val at = body.indexOfFirst { it.kind == GuideKind.HEADING && it.target == anchor }
            if (at < 0) fail("missing-anchor", expression, context, context.resource, "Unknown included heading $anchor")
            return listOf(body[at]) + body.drop(at + 1).takeWhile {
                it.kind != GuideKind.HEADING || it.number > body[at].number
            }
        }

        private fun template(node: Map<String, Any?>, context: ResolveContext, pointer: String): Map<String, Any?> {
            val key = if ("template" in node) "template" else if ("preset" in node) "preset" else return node
            val expression = node.string(key, required = true)
            val reference = GuideResourceResolver.parse(expression, context)
            val file = locate(reference, expression, context, setOf("json"))
            return scoped(file.id, reference.fragment, context) {
                val root = readJson(file)
                guardAccess((root as? Map<*, *>)?.get("classification"), expression, context, file.id)
                val raw = GuideJson.mapping(select(root, reference.fragment.orEmpty()))
                val inherited = template(raw, context.copy(resource = file.id), reference.fragment.orEmpty())
                val defaults = inherited["defaults"]?.let(GuideJson::mapping).orEmpty()
                val parameters = node["parameters"]?.let(GuideJson::mapping).orEmpty()
                val values = defaults + parameters
                fun substitute(value: Any?): Any? = when (value) {
                    is Map<*, *> -> if (value.keys == setOf("\$param")) {
                        val name = value["\$param"]
                        require(name in values) { "Missing template parameter $name at $pointer" }
                        values[name]
                    } else value.mapValues { substitute(it.value) }
                    is List<*> -> value.map(::substitute)
                    else -> value
                }
                val base = GuideJson.mapping(substitute(inherited - "defaults" - "classification"))
                val merged = (base + (node - key - "parameters" - "\$append" - "\$remove")).toMutableMap()
                node["\$append"]?.let(GuideJson::mapping)?.forEach { (field, value) ->
                    val existing = merged[field]
                    require(existing is List<*> && value is List<*>) { "Expected arrays to append at $pointer/$field" }
                    merged[field] = existing + value
                }
                node["\$remove"]?.let { fields ->
                    require(fields is List<*> && fields.all { it is String }) { "Expected field names to remove at $pointer" }
                    fields.filterIsInstance<String>().forEach(merged::remove)
                }
                merged
            }
        }

        private fun locate(reference: ResourceReference, expression: String, context: ResolveContext,
                           extensions: Set<String> = GuideResourceResolver.documentExtensions): GuideResource {
            val target = when (reference.type) {
                ResourceReference.Type.DOCUMENT, ResourceReference.Type.KNOWLEDGE -> {
                    val logicalId = requireNotNull(reference.id)
                    logical += logicalId
                    documents[logicalId]?.root ?: fail("missing-document", expression, context, logicalId, "Unknown document $logicalId")
                }
                ResourceReference.Type.RESOURCE -> requireNotNull(reference.id)
                else -> fail("type-mismatch", expression, context, reference.id, "Expected a document or guide resource")
            }
            val last = target.path.substringAfterLast('/')
            val candidates = if ('.' in last) listOf(target)
            else extensions.map { GuideId(target.namespace, "${target.path}.$it") }
            val allowed = candidates.filter { it.path.substringAfterLast('.') in extensions }
            if (allowed.isEmpty()) fail("type-mismatch", expression, context, target, "Unexpected guide resource extension")
            dependencies += allowed
            val found = allowed.firstNotNullOfOrNull(files::get)
                ?: fail("missing-resource", expression, context, target, "Guide resource not found: $target")
            resolutions += GuideResourceStep(context.resource, expression, found.id, extensions)
            return found
        }

        private fun guardAccess(classification: Any?, expression: String, context: ResolveContext, target: GuideId) {
            if (classification != null && classification != "public") {
                fail("access-denied", expression, context, target, "Guide resource is restricted")
            }
        }

        private fun readJson(file: GuideResource): Any? {
            dependencies += file.id
            return this@GuideWorkspace.readJson(file).getOrThrow()
        }

        private fun <T> scoped(file: GuideId, pointer: String?, context: ResolveContext, block: () -> T): T {
            val key = file to pointer
            if (key in stack) fail("resource-cycle", "$file#${pointer.orEmpty()}", context, file, "Circular guide resource reference")
            require(stack.size < 32) { "Guide resource nesting exceeds 32 at $file" }
            stack.addLast(key)
            return try { block() } finally { stack.removeLast() }
        }

        private fun <T> attempt(origin: GuideResourceOrigin?, context: ResolveContext, line: Int = 0, column: Int = 0,
                                block: () -> T): T? = try {
            block()
        } catch (error: IllegalArgumentException) {
            val failure = (error as? GuideResolutionException)?.failure
                ?: GuideResolutionFailure("invalid-source", origin?.pointer.orEmpty(), context)
            issues += GuideDiagnostic(line, error.message ?: "Invalid guide resource", origin, failure, column)
            null
        }

        private fun fail(code: String, expression: String, context: ResolveContext, target: GuideId?, detail: String): Nothing =
            throw GuideResolutionException(GuideResolutionFailure(code, expression, context, target,
                ResourceReference.Type.RESOURCE, stack.map { it.first }), detail)
    }

    companion object {
        private val vectorComponent = GuideId("uge", "svg")
        private val graphComponents = setOf("uge:flowchart", "uge:mindmap")
        private val patchableMetadata = setOf("title", "subtitle", "theme", "annotations", "tags", "aliases")
        @JvmStatic fun select(root: Any?, pointer: String): Any? {
            if (pointer.isEmpty()) return root
            require(pointer.startsWith('/')) { "Expected an RFC 6901 JSON Pointer" }
            return pointer.substring(1).split('/').fold(root) { current, raw ->
                require(!Regex("~(?![01])").containsMatchIn(raw)) { "Invalid escape in JSON Pointer $pointer" }
                val key = raw.replace("~1", "/").replace("~0", "~")
                when (current) {
                    is Map<*, *> -> {
                        require(key in current) { "Unknown member $key in JSON Pointer $pointer" }
                        current[key]
                    }
                    is List<*> -> {
                        val index = key.toIntOrNull()
                        require(index != null && index.toString() == key && index in current.indices) {
                            "Invalid array index $key in JSON Pointer $pointer"
                        }
                        current[index]
                    }
                    else -> throw IllegalArgumentException("Cannot descend into $key in JSON Pointer $pointer")
                }
            }
        }
    }
}
