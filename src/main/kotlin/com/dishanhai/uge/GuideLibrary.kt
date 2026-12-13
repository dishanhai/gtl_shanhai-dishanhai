package com.dishanhai.uge

import com.dishanhai.sh_better_ui.client.gui.search.SearchIndex
import com.dishanhai.sh_better_ui.kernel.api.richtext.BindingText
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichTextGraphemes
import java.text.Normalizer
import java.util.Locale

/** Keep original graphemes in summaries and highlight complete clusters after normalization. */
internal fun guideSearchMatches(source: String, terms: List<String>): List<IntRange> {
    val normalized = StringBuilder(source.length)
    val starts = ArrayList<Int>(source.length)
    val ends = ArrayList<Int>(source.length)
    var start = 0
    for (end in RichTextGraphemes.ends(source)) {
        val cluster = Normalizer.normalize(source.substring(start, end), Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        normalized.append(cluster)
        repeat(cluster.length) {
            starts.add(start)
            ends.add(end)
        }
        start = end
    }
    val text = normalized.toString()
    val hits = terms.filter(String::isNotBlank).flatMap { term ->
        val word = Normalizer.normalize(term, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        generateSequence(text.indexOf(word).takeIf { it >= 0 }) { offset ->
            text.indexOf(word, offset + word.length).takeIf { it >= 0 }
        }.map { starts[it] until ends[it + word.length - 1] }.toList()
    }.sortedBy { it.first }
    return buildList {
        for (hit in hits) {
            val last = lastOrNull()
            if (last != null && hit.first <= last.last) set(lastIndex, last.first..maxOf(last.last, hit.last))
            else add(hit)
        }
    }
}

internal fun searchExcerpt(source: String, terms: List<String>): String {
    if (source.length <= 180) return source
    val firstHit = terms.mapNotNull { term -> source.indexOf(term, ignoreCase = true).takeIf { it >= 0 } }.minOrNull()
        ?: guideSearchMatches(source, terms).firstOrNull()?.first ?: 0
    val desiredStart = (firstHit - 42).coerceAtLeast(0)
    val boundaries = RichTextGraphemes.ends(source)
    val start = boundaries.lastOrNull { it <= desiredStart } ?: 0
    val end = boundaries.lastOrNull { it in (start + 1)..(start + 180) } ?: boundaries.first { it > start }
    return (if (start > 0) "…" else "") + source.substring(start, end) + if (end < source.length) "…" else ""
}

/** Created on resource reload and shared by all views until the next successful reload. */
class GuideLibrary internal constructor(val documents: Map<GuideId, GuideDocument>,
                                        private val textThemes: Map<GuideId, GuideTextTheme>, previous: GuideLibrary?) {
    constructor(documents: Map<GuideId, GuideDocument>,
                textThemes: Map<GuideId, GuideTextTheme> = emptyMap()) : this(documents, textThemes, null)

    data class Result(val id: GuideId, val anchor: String, val title: String, val excerpt: String)
    data class SearchResults(val hits: List<Result>, val matchingDocuments: Set<GuideId>)
    data class Link(val reference: ResourceReference, val destinations: List<GuideDestination>)
    data class Backlink(val source: GuideDestination, val label: String, val relation: GuideRelation?)
    data class Citation(val title: String, val author: String?, val year: String?, val locator: String?) {
        fun display(): String = listOfNotNull(author, title, year, locator).joinToString(" · ")
    }

    data class Annotation(val id: GuideId, val summary: String, val targets: Set<SemanticObjectRef>,
                          val citation: Citation? = null) {
        fun display() = listOfNotNull(summary, citation?.display()).joinToString("\n")
    }
    private class Indexed(val result: Result, val title: String, val ids: List<String>, val aliases: List<String>,
                          val tags: List<String>, val text: String, val spelling: String, val excerptSource: String) {
        val grams = grams(text)
    }
    private data class SearchDocument(val document: GuideDocument, val pages: List<Indexed>)
    private data class Keyword(val word: String, val pages: List<Int>)
    private data class LinkKey(val document: GuideId, val resource: GuideId?, val expression: String)

    private val searchDocuments: Map<GuideId, SearchDocument> =
        documents.toSortedMap().values.filter(GuideDocument::publiclyReadable).associate { doc ->
            doc.id to (previous?.searchDocuments?.get(doc.id)?.takeIf { it.document === doc }
                ?: SearchDocument(doc, sections(doc)))
        }
    private val pages = searchDocuments.values.flatMap(SearchDocument::pages)
    private val labels by lazy {
        SearchIndex(pages.map { page ->
            SearchIndex.Entry(page, page.result.title.ifBlank { page.result.id.toString() },
                (listOf(page.result.id.toString()) + page.ids).distinct(), page.aliases, "", page.tags)
        })
    }
    private val departments = searchDocuments.values.map(SearchDocument::document)
        .groupBy { it.metadata["department"] as? String ?: "" }
    private val destinations = pages.associateBy { GuideDestination(it.result.id, it.result.anchor.ifEmpty { null }) }
    val knowledge = KnowledgeLookup(documents.values.filter(GuideDocument::publiclyReadable).flatMap { it.indexes })
    private val links = java.util.concurrent.ConcurrentHashMap<LinkKey, kotlin.Result<Link>>()
    private val annotations = documents.values.asSequence().filter(GuideDocument::publiclyReadable).flatMap { doc ->
        (doc.metadata["annotations"] as? Map<*, *>)?.entries.orEmpty().asSequence().mapNotNull { (key, value) ->
            val origin = doc.origin ?: return@mapNotNull null
            val annotation = runCatching { GuideId.parse(key as? String ?: return@mapNotNull null) }.getOrNull()
                ?: return@mapNotNull null
            if (annotation.namespace != origin.resource.namespace) return@mapNotNull null
            val summary = when (value) {
                is String -> value
                is Map<*, *> -> value["summary"] as? String ?: return@mapNotNull null
                else -> return@mapNotNull null
            }
            val context = ResolveContext(doc.id, origin.resource)
            val targets = ((value as? Map<*, *>)?.get("targets") as? List<*>).orEmpty().take(64)
                .mapNotNull { target ->
                    val expression = target as? String ?: return@mapNotNull null
                    runCatching { GuideResourceResolver.parse(expression, context) }.getOrNull()?.let { ref ->
                        ref.id?.takeIf { ref.type != ResourceReference.Type.RESOURCE }?.let {
                            SemanticObjectRef(ref.type, it, ref.fragment)
                        }
                    }
                }.toSet()
            val citation = ((value as? Map<*, *>)?.get("citation") as? Map<*, *>)?.let { fields ->
                (fields["title"] as? String)?.let { title ->
                    Citation(title, fields["author"] as? String, fields["year"]?.toString(), fields["locator"] as? String)
                }
            }
            annotation to Annotation(annotation, summary, targets, citation)
        }
    }.toMap()
    private val annotationsByTarget = annotations.values.flatMap { mark -> mark.targets.map { it to mark } }
        .groupBy({ it.first }, { it.second })
    val linkDiagnostics: List<GuideDiagnostic>
    private val reverse: Map<SemanticObjectRef, List<Backlink>>
    internal data class Relation(val destination: GuideDestination, val kind: GuideRelation?)
    private val outgoing: Map<GuideId, List<Relation>>

    init {
        val diagnostics = mutableListOf<GuideDiagnostic>()
        val related = mutableMapOf<GuideId, MutableList<Relation>>()
        reverse = buildMap<SemanticObjectRef, MutableList<Backlink>> {
            for (document in documents.toSortedMap().values.filter(GuideDocument::publiclyReadable)) {
                var anchor: String? = null
                fun inspect(node: GuideNode) {
                    if (node.kind == GuideKind.HEADING) anchor = node.target
                    val source = GuideDestination(document.id, anchor)
                    val expression = when {
                        node.kind == GuideKind.LINK -> node.target
                        node.component?.toString() == "uge:doc" -> (node.arguments["value"] as? GuideValue.Text)?.value
                        else -> node.richStyle.action?.takeIf { it.type in textLinks }?.target
                    }
                    if (expression != null) {
                        try {
                            val link = resolveLink(expression, document.id, node.origin?.resource)
                            for (target in link.destinations.filter { it.document != document.id }) {
                                related.getOrPut(document.id, ::arrayListOf).add(Relation(target, node.semantics.relation))
                            }
                            val reference = link.reference
                            val semantic = when (reference.type) {
                                ResourceReference.Type.RESOURCE, ResourceReference.Type.DOCUMENT, ResourceReference.Type.KNOWLEDGE ->
                                    link.destinations.firstOrNull()?.let {
                                        SemanticObjectRef(ResourceReference.Type.DOCUMENT, it.document, it.anchor)
                                    }
                                else -> reference.id?.let { SemanticObjectRef(reference.type, it, reference.fragment) }
                            }
                            if (semantic != null) getOrPut(semantic) { mutableListOf() }
                                .add(Backlink(source, node.plainText(), node.semantics.relation))
                        } catch (error: GuideResolutionException) {
                            diagnostics += GuideDiagnostic(node.line, error.message.orEmpty(), node.origin, error.failure, node.column)
                        }
                    }
                    for (reference in node.semantics.annotations) {
                        getOrPut(SemanticObjectRef(ResourceReference.Type.ANNOTATION, reference.id)) { mutableListOf() }
                            .add(Backlink(source, node.plainText(), node.semantics.relation))
                    }
                    node.children.forEach(::inspect)
                }
                document.body.forEach(::inspect)
            }
        }.mapValues { (_, values) -> values.distinct() }
        outgoing = related.mapValues { (_, values) -> values.distinct() }
        linkDiagnostics = diagnostics.toList()
    }

    fun backlinks(target: SemanticObjectRef): List<Backlink> = (reverse[target].orEmpty() +
        annotationsFor(target).flatMap { reverse[SemanticObjectRef(ResourceReference.Type.ANNOTATION, it.id)].orEmpty() })
        .distinct()
    internal fun relationsFrom(document: GuideId): List<Relation> = outgoing[document].orEmpty()
    fun documentsForDepartment(department: GuideId): List<GuideDocument> = departments[department.toString()].orEmpty()

    fun relatedDestinations(document: GuideId, kind: GuideRelation): List<GuideDestination> =
        relationsFrom(document).filter { it.kind == kind && canOpen(it.destination) }.map(Relation::destination)
    fun annotation(id: GuideId): String? = annotations[id]?.display()
    fun annotationDetails(id: GuideId): Annotation? = annotations[id]
    fun annotationsFor(target: SemanticObjectRef): List<Annotation> = annotationsByTarget[target].orEmpty()
    fun annotationTargets(type: ResourceReference.Type, id: GuideId): Map<SemanticObjectRef, List<Annotation>> =
        annotationsByTarget.filterKeys { it.type == type && it.id == id }
    fun semanticTargets(): Set<SemanticObjectRef> = reverse.keys + annotationsByTarget.keys

    fun relatedIndexes(keys: Iterable<ContextKey>, primary: List<KnowledgeIndex>): List<KnowledgeIndex> {
        val direct = primary.mapTo(hashSetOf(), KnowledgeIndex::destination)
        return keys.asSequence().flatMap { key ->
            val type = ResourceReference.Type.entries.firstOrNull { it.protocol == key.type }
                ?: if (key.type == "technology") ResourceReference.Type.TECHNOLOGY else return@flatMap emptySequence()
            backlinks(SemanticObjectRef(type, key.target)).asSequence().map { it.source }
                .filter { canOpen(it) && direct.add(it) }.map { KnowledgeIndex(key, it, "backlink", Int.MIN_VALUE) }
        }.take(3).toList()
    }
    fun preview(destination: GuideDestination): Result? = destinations[destination]?.result
    fun searchEntries(): List<Result> = pages.map(Indexed::result)

    @JvmOverloads
    fun resolveLink(expression: String, document: GuideId, resource: GuideId? = null): Link {
        val key = LinkKey(document, resource, expression)
        return links[key]?.getOrThrow() ?: run {
            val result = runCatching { resolve(key) }
            // Document links are populated during snapshot construction. Bound the additional API cache.
            if (links.size < 100_000) links.putIfAbsent(key, result)
            result.getOrThrow()
        }
    }

    private fun resolve(key: LinkKey): Link {
        val (document, resource, expression) = key
        val current = resource ?: documents[document]?.origin?.resource
            ?: GuideId(document.namespace, "guide/documents/en_us/${document.path}.md")
        val context = ResolveContext(document, current)
        val path = expression.substringBefore('#')
        val legacy = path.removePrefix("uge:").removeSuffix(".md")
        val normalized = if (path.count { it == ':' } == 1 && '/' !in path.substringBefore(':')
            && !path.substringAfter(':').startsWith("guide/")) {
            runCatching { GuideId.parse(legacy) }.getOrNull()?.takeIf { it in documents }?.let {
                "doc:$it" + expression.removePrefix(path)
            } ?: expression
        } else expression
        val ref = GuideResourceResolver.parse(normalized, context)
        fun fail(code: String, target: GuideId?, message: String): Nothing = throw GuideResolutionException(
            GuideResolutionFailure(code, expression, context, target, ResourceReference.Type.DOCUMENT), message)
        val destination = when (ref.type) {
            ResourceReference.Type.DOCUMENT, ResourceReference.Type.KNOWLEDGE -> GuideDestination(requireNotNull(ref.id), ref.fragment)
            ResourceReference.Type.RESOURCE -> {
                val target = requireNotNull(ref.id)
                val physical = GuideResourceResolver.documentPath(target)?.first
                val id = when {
                    path.isEmpty() -> document
                    physical != null -> physical
                    else -> fail("missing-document", target, "Guide document target not found: $target")
                }
                GuideDestination(id, ref.fragment)
            }
            else -> null
        }
        if (destination != null) {
            val target = documents[destination.document] ?: fail("missing-document", destination.document,
                "Guide document target not found: ${destination.document}")
            if (!target.publiclyReadable) fail("access-denied", target.id, "Guide destination is restricted")
            if (destination.anchor != null && !target.hasAnchor(destination.anchor)) {
                fail("missing-anchor", target.id, "Unknown guide anchor: ${destination.anchor}")
            }
            return Link(ref, listOf(destination))
        }
        val contextType = when (ref.type) {
            ResourceReference.Type.ITEM, ResourceReference.Type.BLOCK, ResourceReference.Type.FLUID,
            ResourceReference.Type.ENTITY, ResourceReference.Type.RECIPE, ResourceReference.Type.MACHINE,
            ResourceReference.Type.STRUCTURE, ResourceReference.Type.COMPONENT, ResourceReference.Type.SCENE -> ref.type.protocol
            ResourceReference.Type.TECHNOLOGY -> "technology"
            ResourceReference.Type.GRAPH_NODE, ResourceReference.Type.FLOW_NODE -> "semantic"
            else -> null
        }
        val options = if (contextType == null || ref.id == null) emptyList() else knowledge
            .candidates(listOf(ContextKey(contextType, ref.id))).map { it.destination }.filter(::canOpen)
        return Link(ref, options)
    }

    fun textTheme(document: GuideDocument, highContrast: Boolean): GuideTextTheme {
        fun theme(id: GuideId): GuideTextTheme {
            val base = textThemes[id] ?: GuideTextTheme.EMPTY
            return if (highContrast) base.overlay(textThemes[GuideId(id.namespace, "${id.path}/high_contrast")]
                ?: GuideTextTheme.EMPTY) else base
        }
        val department = (document.metadata["theme"] as? String ?: document.metadata["department"] as? String)
            ?.let { runCatching { GuideId.parse(it) }.getOrNull() }
        return theme(GuideId("gt_shanhai", "global")).overlay(department?.let(::theme) ?: GuideTextTheme.EMPTY)
            .overlay(document.textTheme)
    }

    fun canOpen(destination: GuideDestination): Boolean {
        val doc = documents[destination.document] ?: return false
        return doc.publiclyReadable && (destination.anchor == null || doc.hasAnchor(destination.anchor))
    }
    private val postings = updatePostings(previous)

    private fun updatePostings(previous: GuideLibrary?): Map<Long, List<Indexed>> {
        val prior = previous?.searchDocuments.orEmpty()
        val changed = (prior.keys + searchDocuments.keys).filterTo(hashSetOf()) { prior[it] !== searchDocuments[it] }
        val old = previous?.postings.orEmpty()
        if (changed.isEmpty()) return old
        val updates = HashMap<Long, MutableList<Indexed>>()
        fun posting(key: Long) = updates.getOrPut(key) {
            old[key].orEmpty().filterTo(arrayListOf()) { it.result.id !in changed }
        }
        for (id in changed) {
            for (page in prior[id]?.pages.orEmpty()) for (key in page.grams) posting(key)
            for (page in searchDocuments[id]?.pages.orEmpty()) for (key in page.grams) posting(key).add(page)
        }
        return old.toMutableMap().also { next ->
            for ((key, hits) in updates) {
                if (hits.isEmpty()) next.remove(key) else next[key] = hits
            }
        }
    }
    private val spellingPostings by lazy {
        val words = buildMap<String, MutableList<Int>> {
            pages.forEachIndexed { index, page ->
                page.spelling.splitToSequence(nonWord).filter { it.length in SPELLING_LENGTH }.distinct()
                    .take(MAX_SPELLING_WORDS).forEach { word ->
                        getOrPut(word) { mutableListOf() }.add(index)
                    }
            }
        }
        buildMap<String, MutableList<Keyword>> {
            for ((word, indexes) in words) {
                val keyword = Keyword(word, indexes)
                spellingKeys(word).distinct().forEach { key -> getOrPut(key) { mutableListOf() }.add(keyword) }
            }
        }
    }

    fun search(raw: String, limit: Int = 30): List<Result> = search(raw, limit, spelling = true)

    /** Shared by reader entry points. Build the phonetic index on its first background query per snapshot. */
    fun searchPublic(raw: String, limit: Int = 30, documents: Set<GuideId>? = null,
                     registeredNumberMatch: GuideDestination? = null): SearchResults {
        val input = raw.take(96)
        val query = normalize(input)
        if (query.isEmpty() || limit <= 0) return SearchResults(emptyList(), emptySet())
        val terms = query.split(' ')
        val labelMatches = labels.search(input).mapTo(hashSetOf()) { it.value() }
        val registered = destinations[registeredNumberMatch]
        val matches = matchingExact(terms).toMutableSet().apply {
            addAll(labelMatches)
            if (registered != null) add(registered)
        }
        val scoped = matches.asSequence().filter { documents == null || it.result.id in documents }
            .sortedWith(searchOrder(query, terms, labelMatches, registered)).take(limit).map { hit(it, terms) }.toList()
        val hits = scoped.ifEmpty { searchScoped(input, limit, documents) }
        return SearchResults(hits, matches.mapTo(linkedSetOf()) { it.result.id } + hits.map { it.id })
    }

    internal fun searchExact(raw: String, limit: Int = 30, documents: Set<GuideId>? = null): List<Result> =
        search(raw, limit, spelling = false, documents)

    internal fun searchScoped(raw: String, limit: Int, documents: Set<GuideId>?): List<Result> =
        search(raw, limit, spelling = true, documents)

    internal fun searchExactDocuments(raw: String): Set<GuideId> {
        val query = normalize(raw.take(96))
        if (query.isEmpty()) return emptySet()
        return matchingExact(query.split(' ')).mapTo(hashSetOf()) { it.result.id }
    }

    private fun search(raw: String, limit: Int, spelling: Boolean, documents: Set<GuideId>? = null): List<Result> {
        val query = normalize(raw.take(96))
        if (query.isEmpty() || limit <= 0) return emptyList()
        val terms = query.split(' ')
        val order = searchOrder(query, terms)
        fun includes(page: Indexed) = documents == null || page.result.id in documents
        val exact = matchingExact(terms).filter(::includes)
            .sortedWith(order).take(limit).toList()
        if (!spelling || exact.size == limit) return exact.map { hit(it, terms) }

        val found = exact.mapTo(hashSetOf()) { it.result }
        val corrected = terms.indices.asSequence().flatMap { typo ->
            val word = terms[typo]
            if (word.length !in SPELLING_LENGTH || word.any { !it.isLetterOrDigit() }) return@flatMap emptySequence()
            val other = terms.filterIndexed { index, _ -> index != typo }
            spellingKeys(word).flatMap { spellingPostings[it].orEmpty().asSequence() }
                .distinctBy(Keyword::word).filter { isSingleTypo(word, it.word) }
                .flatMap { it.pages.asSequence() }.filter { page -> other.all { it in pages[page].text } }
        }.distinct().map { pages[it] }.filter { includes(it) && it.result !in found }
            .sortedWith(order).take(limit - exact.size)
        return (exact.asSequence() + corrected).map { hit(it, terms) }.toList()
    }

    private fun hit(page: Indexed, terms: List<String>): Result =
        page.result.copy(excerpt = searchExcerpt(page.excerptSource, terms))

    private fun searchOrder(query: String, terms: List<String>, labelMatches: Set<Indexed> = emptySet(),
                            registered: Indexed? = null) =
        compareBy<Indexed> {
            when {
                query == it.title -> 0
                it === registered -> 1
                query in it.ids -> 2
                query in it.aliases -> 3
                it.title.startsWith(query) -> 4
                terms.all { term -> term in it.title } -> 5
                it in labelMatches || it.aliases.any { name -> terms.all { term -> term in name } } -> 6
                else -> 7
            }
        }.thenBy { it.result.id }.thenBy { it.result.anchor }

    private fun matchingExact(terms: List<String>): Sequence<Indexed> =
        exactCandidates(terms).filter { page -> terms.all { it in page.text } }

    private fun exactCandidates(terms: List<String>): Sequence<Indexed> {
        val keys = terms.flatMap { term ->
            if (term.length == 1) listOf(term[0].code.toLong())
            else (0 until term.lastIndex).map { pairKey(term[it], term[it + 1]) }
        }.distinct()
        val lists = keys.map { postings[it] ?: return emptySequence() }.sortedBy { it.size }
        val candidates = lists.first().toMutableSet()
        lists.drop(1).forEach { candidates.retainAll(it.toSet()) }
        return candidates.asSequence()
    }

    private fun sections(document: GuideDocument): List<Indexed> = buildList {
        var anchor = ""
        var title = document.title
        val body = StringBuilder()
        // Only diverge from the searchable text for diagrams and live values.
        val preview = StringBuilder()
        var copied = 0
        val semanticKeys = linkedSetOf<String>()
        val indexesByAnchor = document.indexes.groupBy { it.destination.anchor.orEmpty() }
        val department = (document.metadata["department"] as? String)?.let(::normalize).orEmpty()
        val aliases = ((document.metadata["aliases"] as? List<*>)?.filterIsInstance<String>().orEmpty() +
            listOf(department, department.substringAfter(':'))).map(::normalize).filter(String::isNotBlank).distinct()
        val tags = ((document.metadata["tags"] as? List<*>)?.filterIsInstance<String>().orEmpty() +
            listOfNotNull(document.metadata["knowledge_level"] as? String)).map(::normalize).distinct()
        val archive = (document.metadata["archive"] as? String)?.let(::normalize)
        val rootIds = listOfNotNull(document.id.toString(), archive)
        fun indexed(anchor: String, title: String, excerpt: String, ids: List<String>, names: List<String>, kind: String,
                    keys: String = "", searchable: String = excerpt): Indexed {
            val fields = "${normalize(title)} $anchor ${ids.joinToString(" ")} ${names.joinToString(" ")} $keys"
            val text = normalize("$fields ${if (kind == "document") tags.joinToString(" ") else ""} $searchable")
            return Indexed(Result(document.id, anchor, title, excerpt.take(180)), normalize(title), ids, names,
                tags + kind, text, normalize("$fields $department"), excerpt)
        }
        fun parameter(key: String) {
            if (key.isBlank()) return
            body.append(' ').append(key).append(' ')
            if (semanticKeys.size < MAX_SPELLING_WORDS) semanticKeys += key
        }
        fun flush() {
            val searchable = body.toString().trim()
            val excerpt = if (copied == 0 && preview.isEmpty()) searchable else preview.append(body, copied, body.length).toString().trim()
            val ids = indexesByAnchor[anchor].orEmpty().map { it.key.target.toString() }
            val keys = semanticKeys.joinToString(" ")
            add(if (anchor.isEmpty()) indexed(anchor, title, excerpt, (rootIds + ids).distinct(), aliases, "document", keys, searchable)
                else indexed(anchor, title, excerpt, ids, emptyList(), "section", keys, searchable))
            body.clear()
            preview.clear()
            copied = 0
            semanticKeys.clear()
        }
        fun append(node: GuideNode, visible: Boolean) {
            if (node.kind == GuideKind.HEADING) {
                flush()
                anchor = node.target
                title = node.plainText().trim()
                return
            }
            val start = body.length
            val graph = if (visible && node.kind == GuideKind.COMPONENT)
                (node.arguments["id"] as? GuideValue.Text)?.value?.let(document.graphs::get) else null
            var binding = false
            if (node.kind == GuideKind.COMPONENT) {
                val component = node.component?.toString()
                if (component in searchableComponents)
                    parameter((node.arguments["value"] as? GuideValue.Text)?.value.orEmpty())
                binding = component == "uge:value"
                node.embeddedText?.nodes()?.forEach {
                    if (it is BindingText) {
                        binding = true
                        parameter(it.source().path())
                    }
                }
            } else if (node.kind == GuideKind.SOFT_BREAK || node.kind == GuideKind.LINE_BREAK) {
                body.append(' ')
            } else {
                body.append(node.text)
                if (node.kind == GuideKind.LINK && semanticKeys.size < MAX_SPELLING_WORDS)
                    semanticKeys += node.target
            }
            val replace = visible && (graph != null || binding)
            node.children.forEach { append(it, visible && !replace) }
            if (replace) {
                preview.append(body, copied, start)
                when {
                    graph != null -> preview.append(graph.title).append(' ')
                    // A labelled reading contributes its caption. A value in prose leaves a placeholder.
                    preview.endsWith(" · ") -> preview.setLength(preview.length - 3)
                    else -> preview.append('…')
                }
                copied = body.length
            }
            if (node.kind == GuideKind.PARAGRAPH || node.kind == GuideKind.ROW) body.append(' ')
        }
        document.body.forEach { append(it, true) }
        flush()
        for (graph in document.graphs.values) {
            val heading = graph.title.ifBlank { graph.id }
            val summary = graph.nodes.joinToString(" · ") { it.title }
            add(indexed(graph.id, heading, summary, emptyList(), emptyList(), "graph"))
        }
    }

    private fun spellingKeys(word: String): Sequence<String> =
        sequenceOf(word) + word.indices.asSequence().map { word.removeRange(it, it + 1) }

    // Shared deletion keys only nominate candidates. Verify one edit or an adjacent transposition.
    private fun isSingleTypo(query: String, word: String): Boolean {
        val prefix = (0 until minOf(query.length, word.length)).firstOrNull { query[it] != word[it] }
            ?: minOf(query.length, word.length)
        if (query.length + 1 == word.length) return query.regionMatches(prefix, word, prefix + 1, query.length - prefix)
        if (word.length + 1 == query.length) return word.regionMatches(prefix, query, prefix + 1, word.length - prefix)
        if (word.length != query.length || prefix == query.length) return false
        return query.regionMatches(prefix + 1, word, prefix + 1, query.length - prefix - 1) ||
            prefix + 1 < query.length && query[prefix] == word[prefix + 1] && query[prefix + 1] == word[prefix] &&
            query.regionMatches(prefix + 2, word, prefix + 2, query.length - prefix - 2)
    }

    private fun normalize(text: String) =
        Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT).trim().replace(spaces, " ")

    companion object {
        /** Unigrams occupy the first 65536 values. Bigrams use two UTF-16 code units above that range. */
        private fun pairKey(first: Char, second: Char) = 65536L + (first.code.toLong() shl 16) + second.code

        private fun grams(value: String): LongArray {
            if (value.isEmpty()) return LongArray(0)
            val keys = LongArray(value.length * 2)
            var count = 0
            for (index in value.indices) {
                val char = value[index]
                if (char == ' ') continue
                keys[count++] = char.code.toLong()
                if (index < value.lastIndex && value[index + 1] != ' ') keys[count++] = pairKey(char, value[index + 1])
            }
            java.util.Arrays.sort(keys, 0, count)
            var unique = 0
            for (index in 0 until count) {
                if (unique == 0 || keys[index] != keys[unique - 1]) keys[unique++] = keys[index]
            }
            return keys.copyOf(unique)
        }

        private const val MAX_SPELLING_WORDS = 32
        private val SPELLING_LENGTH = 4..32
        private val nonWord = Regex("""[^\p{L}\p{N}]+""")
        private val searchableComponents = setOf("uge:item", "uge:block", "uge:doc", "uge:value", "uge:fluid", "uge:entity")
        private val textLinks = setOf(GuideTextAction.Type.LINK, GuideTextAction.Type.DOCUMENT)
        private val spaces = Regex("\\s+")
        val EMPTY = GuideLibrary(emptyMap())
    }
}
