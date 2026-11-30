package com.dishanhai.uge

/** Node ids are local to a graph. Anchors link the same subject across the document's views. */
data class GraphDocument(
    val id: String,
    val title: String,
    val layout: Layout,
    val nodes: List<Node>,
    val edges: List<Edge>
) {
    enum class Layout { LAYERED, RADIAL }
    data class Node(val id: String, val title: String, val anchor: String? = null, val decision: Boolean = false,
                    val richLabel: GuideNode? = null)
    data class Edge(val from: Int, val to: Int, val label: String = "")

    companion object {
        private val label = Regex("""([a-zA-Z0-9_-]+)(?:\[([^\]]+)\]|\{([^}]+)\})?""")
        private val arrow = Regex("""\s*-->(?:\|([^|]+)\|)?\s*""")
        internal val idPattern = Regex("[a-zA-Z0-9_-]{1,80}")

        internal fun read(component: GuideNode, yaml: (String) -> Any?): GraphDocument {
            fun argument(key: String) = (component.arguments[key] as? GuideValue.Text)?.value
            val id = requireNotNull(argument("id")) { "Missing graph id" }
            require(idPattern.matches(id)) { "Invalid graph id: $id" }
            require(argument("direction") in listOf(null, "LR")) { "Only left-to-right flowchart direction is currently supported" }
            val title = argument("title").orEmpty()
            val nodes = mutableListOf<Node>()
            val edges = mutableListOf<Edge>()
            val byId = mutableMapOf<String, Int>()
            fun node(subject: Node): Int {
                val index = byId[subject.id]
                if (index != null) {
                    if (subject.title != subject.id) nodes[index] = subject
                    return index
                }
                require(nodes.size < 512) { "Graph exceeds 512 nodes" }
                byId[subject.id] = nodes.size
                nodes += subject
                return nodes.lastIndex
            }
            fun edge(from: Int, to: Int, caption: String = "") {
                require(edges.size < 2048) { "Graph exceeds 2048 edges" }
                edges += Edge(from, to, caption.take(200))
            }
            fun subject(key: String, text: String, decision: Boolean = false): Node {
                val separator = text.lastIndexOf(" {#")
                if (separator >= 0 && text.endsWith('}')) {
                    return Node(key, text.substring(0, separator).take(200),
                        text.substring(separator + 3, text.lastIndex), decision)
                }
                return Node(key, text.take(200), decision = decision)
            }
            fun tree(list: GuideNode, parent: Int?) {
                for (row in list.children) {
                    val paragraph = row.children.firstOrNull { it.kind == GuideKind.PARAGRAPH } ?: continue
                    val content = paragraph.plainText().trim()
                    val subject = subject("n${nodes.size}", content)
                    val last = paragraph.children.lastOrNull()
                    val children = if (subject.anchor != null && last?.kind == GuideKind.TEXT) {
                        paragraph.children.dropLast(1) + last.copy(text = last.text.trimEnd().removeSuffix(" {#${subject.anchor}}"))
                    } else paragraph.children
                    val label = paragraph.copy(children = children).takeIf { it.plainText().trim() == subject.title }
                    val key = subject.anchor?.takeIf { idPattern.matches(it) && it !in byId } ?: subject.id
                    val current = node(subject.copy(id = key, richLabel = label))
                    parent?.let { edge(it, current) }
                    row.children.filter { it.kind == GuideKind.BULLETS || it.kind == GuideKind.ORDERED }
                        .forEach { tree(it, current) }
                }
            }
            val structured = component.structured["graph"]
            val layout = if (component.component?.path == "mindmap" && structured == null) {
                component.children.filter { it.kind == GuideKind.BULLETS || it.kind == GuideKind.ORDERED }
                    .forEach { tree(it, null) }
                if (argument("layout") == "tree") Layout.LAYERED else Layout.RADIAL
            } else if (component.text.isNotBlank() || structured != null) {
                val parsed = (structured ?: (yaml(component.text) as? Map<*, *>)?.get("graph")) as? Map<*, *>
                requireNotNull(parsed) { "Expected graph mapping" }
                fun rows(name: String) = requireNotNull(parsed[name] as? List<*>) { "Expected graph.$name list" }
                for (row in rows("nodes")) {
                    require(row is Map<*, *>) { "Expected graph node mapping" }
                    val key = requireNotNull(row["id"] as? String) { "Missing node id" }
                    val label = requireNotNull(row["label"] as? String) { "Missing node label: $key" }
                    require(idPattern.matches(key) && key !in byId) { "Invalid or duplicate node id: $key" }
                    val subject = subject(key, label, row["type"] == "decision")
                    val styled = row["class"]?.let {
                        require(it is String) { "Expected a rich text class for $key" }
                        val style = GuideTextStyle.read(mapOf("class" to GuideValue.Text(it)))
                        GuideNode(GuideKind.TEXT, subject.title, richStyle = style)
                    }
                    node(subject.copy(anchor = row["anchor"] as? String ?: subject.anchor, richLabel = styled))
                }
                for (row in rows("edges")) {
                    require(row is Map<*, *>) { "Expected graph edge mapping" }
                    val fromKey = requireNotNull(row["from"] as? String) { "Missing edge start" }
                    val toKey = requireNotNull(row["to"] as? String) { "Missing edge destination" }
                    val from = requireNotNull(byId[fromKey]) { "Unknown edge start: $fromKey" }
                    val to = requireNotNull(byId[toKey]) { "Unknown edge destination: $toKey" }
                    edge(from, to, row["label"] as? String ?: "")
                }
                if (component.component?.path == "mindmap" && argument("layout") != "tree") Layout.RADIAL else Layout.LAYERED
            } else {
                val code = component.children.singleOrNull { it.kind == GuideKind.CODE_BLOCK }
                require(code?.target == "mermaid") { "Expected a fenced Mermaid flowchart" }
                fun endpoint(text: String): Int {
                    val match = requireNotNull(label.matchEntire(text.trim())) { "Invalid Mermaid node: $text" }
                    val (key, process, decision) = match.destructured
                    return node(subject(key, process.ifBlank { decision.ifBlank { key } }.trim('"'), decision.isNotBlank()))
                }
                for (raw in code.text.lineSequence()) {
                    val line = raw.trim().removeSuffix(";")
                    if (line.isEmpty() || line.startsWith("%%") || line.matches(Regex("(?:flowchart|graph) LR"))) continue
                    val links = arrow.findAll(line).toList()
                    if (links.isEmpty()) {
                        endpoint(line)
                        continue
                    }
                    var previous = endpoint(line.substring(0, links.first().range.first))
                    links.forEachIndexed { index, link ->
                        val next = endpoint(line.substring(link.range.last + 1, links.getOrNull(index + 1)?.range?.first ?: line.length))
                        edge(previous, next, link.groupValues[1])
                        previous = next
                    }
                }
                Layout.LAYERED
            }
            require(nodes.isNotEmpty()) { "Graph $id has no nodes" }
            return GraphDocument(id, title.ifBlank { nodes.first().title }, layout, nodes.toList(), edges.distinct())
        }
    }
}
