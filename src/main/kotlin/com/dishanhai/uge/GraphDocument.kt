package com.dishanhai.uge

import java.util.Locale

/** Authored graph data. Node ids are local to a graph and survive relayout and localization. */
data class GraphDocument(
    val id: String,
    val title: String,
    val layout: Layout,
    val nodes: List<Node>,
    val edges: List<Edge>,
    val kind: Kind = Kind.PROCESS
) {
    enum class Layout { LAYERED, RADIAL, VERTICAL, TREE, GRID, SWIMLANE, GROUPED, MANUAL }
    enum class Kind { PROCESS, MINDMAP, STATE_MACHINE, DEPENDENCY, TECH_TREE, STRUCTURE, MATERIAL, ENERGY, ARCHIVE, ORGANIZATION }
    enum class Line { STRAIGHT, ORTHOGONAL, ROUNDED, BEZIER }
    enum class Relation { NORMAL, FEEDBACK, WAITING, ASYNC, OPTIONAL, MATERIAL, ENERGY }

    data class Port(val id: String, val side: String, val offset: Double = .5)
    data class Position(val x: Double, val y: Double)
    data class Node(val id: String, val title: String, val anchor: String? = null, val decision: Boolean = false,
                    val richLabel: GuideNode? = null, val type: String = if (decision) "decision" else "process",
                    val details: Map<String, String> = emptyMap(), val reference: String? = null,
                    val group: String = "", val position: Position? = null, val ports: List<Port> = emptyList())
    data class Edge(val from: Int, val to: Int, val label: String = "", val fromPort: String? = null,
                    val toPort: String? = null, val style: Line = Line.ROUNDED, val relation: Relation = Relation.NORMAL,
                    val bidirectional: Boolean = false, val condition: String? = null)

    /** The portable authoring schema also accepts this mapping directly. */
    fun schema(): Map<String, Any> = mapOf("schemaVersion" to SCHEMA_VERSION, "kind" to kind.name, "layout" to layout.name,
        "nodes" to nodes.map { node -> buildMap {
            put("id", node.id)
            put("label", node.title)
            put("type", node.type)
            node.anchor?.let { put("anchor", it) }
            node.reference?.let { put("reference", it) }
            if (node.details.isNotEmpty()) put("details", node.details)
            if (node.group.isNotEmpty()) put("group", node.group)
            node.position?.let { put("position", mapOf("x" to it.x, "y" to it.y)) }
            if (node.ports.isNotEmpty()) put("ports", node.ports.map { mapOf("id" to it.id, "side" to it.side, "offset" to it.offset) })
            node.richLabel?.richStyle?.classes?.takeIf { it.isNotEmpty() }?.let { put("class", it.joinToString(" ")) }
        } }, "edges" to edges.map { edge -> buildMap {
            put("from", nodes[edge.from].id)
            put("to", nodes[edge.to].id)
            if (edge.label.isNotEmpty()) put("label", edge.label)
            edge.fromPort?.let { put("fromPort", it) }
            edge.toPort?.let { put("toPort", it) }
            put("style", edge.style.name)
            put("relation", edge.relation.name)
            if (edge.bidirectional) put("bidirectional", true)
            edge.condition?.let { put("condition", it) }
        } })

    companion object {
        const val SCHEMA_VERSION = 1
        private val label = Regex("""([a-zA-Z0-9_-]+)(?:\[([^\]]+)\]|\{([^}]+)\})?""")
        private val arrow = Regex("""\s*-->(?:\|([^|]+)\|)?\s*""")
        private val declaration = Regex("(?:flowchart|graph) (LR|TD|TB)")
        internal val idPattern = Regex("[a-zA-Z0-9_-]{1,80}")
        private val typePattern = Regex("[a-z][a-z0-9_:.-]{0,79}")

        internal fun read(component: GuideNode, yaml: (String) -> Any?): GraphDocument {
            fun argument(key: String) = (component.arguments[key] as? GuideValue.Text)?.value
            val id = requireNotNull(argument("id")) { "Missing graph id" }
            require(idPattern.matches(id)) { "Invalid graph id: $id" }
            var direction = argument("direction")
            require(direction in listOf(null, "LR", "TD", "TB")) { "Unsupported flowchart direction: $direction" }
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
                require(nodes.size < 4096) { "Graph exceeds 4096 nodes" }
                byId[subject.id] = nodes.size
                nodes += subject
                return nodes.lastIndex
            }
            fun edge(value: Edge) {
                require(edges.size < 16384) { "Graph exceeds 16384 edges" }
                edges += value
            }
            fun subject(key: String, text: String, decision: Boolean = false): Node {
                val separator = text.lastIndexOf(" {#")
                if (separator >= 0 && text.endsWith('}')) {
                    return Node(key, text.substring(0, separator), text.substring(separator + 3, text.lastIndex), decision)
                }
                return Node(key, text, decision = decision)
            }
            fun mindmap() {
                data class Row(val paragraph: GuideNode, val subject: Node, val parent: Int?)
                val rows = mutableListOf<Row>()
                fun tree(list: GuideNode, parent: Int?) {
                    for (row in list.children) {
                        val paragraph = row.children.firstOrNull { it.kind == GuideKind.PARAGRAPH } ?: continue
                        val index = rows.size
                        require(index < 4096) { "Graph exceeds 4096 nodes" }
                        rows += Row(paragraph, subject("n$index", paragraph.plainText().trim()), parent)
                        row.children.filter { it.kind == GuideKind.BULLETS || it.kind == GuideKind.ORDERED }
                            .forEach { tree(it, index) }
                    }
                }
                component.children.filter { it.kind == GuideKind.BULLETS || it.kind == GuideKind.ORDERED }
                    .forEach { tree(it, null) }
                val anchors = rows.mapNotNullTo(hashSetOf()) { it.subject.anchor?.takeIf(idPattern::matches) }
                for ((paragraph, subject, parent) in rows) {
                    val last = paragraph.children.lastOrNull()
                    val children = if (subject.anchor != null && last?.kind == GuideKind.TEXT) {
                        paragraph.children.dropLast(1) + last.copy(text = last.text.trimEnd().removeSuffix(" {#${subject.anchor}}"))
                    } else paragraph.children
                    val rich = paragraph.copy(children = children).takeIf { it.plainText().trim() == subject.title }
                    val anchorKey = subject.anchor?.takeIf { it in anchors && it !in byId }
                    var key = anchorKey ?: subject.id
                    if (anchorKey == null) {
                        var suffix = 1
                        while (key in anchors || key in byId) key = "${subject.id}_${suffix++}"
                    }
                    val current = node(subject.copy(id = key, richLabel = rich))
                    parent?.let { edge(Edge(it, current)) }
                }
            }

            val isMindmap = component.component?.path == "mindmap"
            val structured = component.structured["graph"]
            val kind = if (isMindmap) Kind.MINDMAP else Kind.PROCESS
            if (isMindmap && structured == null) {
                mindmap()
            } else if (component.text.isNotBlank() || structured != null) {
                val parsed = (structured ?: (yaml(component.text) as? Map<*, *>)?.get("graph")) as? Map<*, *>
                return fromSchema(id, title, requireNotNull(parsed) { "Expected graph mapping" },
                    direction?.let { if (it == "LR") Layout.LAYERED else Layout.VERTICAL }
                        ?: argument("layout")?.let { enum<Layout>(it, Layout.LAYERED) }, kind)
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
                    if (line.isEmpty() || line.startsWith("%%")) continue
                    val header = declaration.matchEntire(line)
                    if (header != null) {
                        if (direction == null) direction = header.groupValues[1]
                        continue
                    }
                    val links = arrow.findAll(line).toList()
                    if (links.isEmpty()) {
                        endpoint(line)
                        continue
                    }
                    var previous = endpoint(line.substring(0, links.first().range.first))
                    links.forEachIndexed { index, link ->
                        val next = endpoint(line.substring(link.range.last + 1, links.getOrNull(index + 1)?.range?.first ?: line.length))
                        edge(Edge(previous, next, link.groupValues[1]))
                        previous = next
                    }
                }
            }
            require(nodes.isNotEmpty()) { "Graph $id has no nodes" }
            val mode = argument("layout")?.let { enum<Layout>(it, Layout.LAYERED) } ?: when (direction) {
                "TD", "TB" -> Layout.VERTICAL
                "LR" -> Layout.LAYERED
                else -> defaultLayout(kind)
            }
            return GraphDocument(id, title.ifBlank { nodes.first().title }, mode, nodes.toList(), edges.distinct(), kind)
        }

        /** Missing versions use the original node/edge field names. Unsupported versions fail during guide compilation. */
        @JvmStatic
        @JvmOverloads
        fun fromSchema(id: String, title: String, data: Map<*, *>, layout: Layout? = null, kind: Kind = Kind.PROCESS): GraphDocument {
            require(idPattern.matches(id)) { "Invalid graph id: $id" }
            val version = data["schemaVersion"]
            require(version == null || version is Number && version.toDouble() in setOf(0.0, SCHEMA_VERSION.toDouble())) {
                "Unsupported graph schema version: $version"
            }
            val semantic = enum(data["kind"], kind)
            val mode = enum(data["layout"], layout ?: defaultLayout(semantic))
            fun rows(name: String, limit: Int): List<Map<*, *>> {
                val items = requireNotNull(data[name] as? List<*>) { "Expected graph.$name list" }
                require(items.size <= limit) { "Graph exceeds $limit $name" }
                return items.map { requireNotNull(it as? Map<*, *>) { "Expected graph $name mapping" } }
            }
            val byId = mutableMapOf<String, Int>()
            val nodes = rows("nodes", 4096).mapIndexed { index, row ->
                val key = requireNotNull(row["id"] as? String) { "Missing node id" }
                require(idPattern.matches(key) && byId.putIfAbsent(key, index) == null) { "Invalid or duplicate node id: $key" }
                val rawLabel = requireNotNull(row["label"] as? String) { "Missing node label: $key" }
                val separator = rawLabel.lastIndexOf(" {#").takeIf { it >= 0 && rawLabel.endsWith('}') }
                val caption = separator?.let { rawLabel.substring(0, it) } ?: rawLabel
                require(caption.isNotBlank()) { "Empty node label: $key" }
                val anchor = row["anchor"] as? String ?: separator?.let { rawLabel.substring(it + 3, rawLabel.lastIndex) }
                val type = (row["type"] as? String ?: "process").lowercase(Locale.ROOT)
                require(typePattern.matches(type)) { "Invalid node type: $type" }
                val rich = (row["class"] as? String)?.let {
                    val style = GuideTextStyle.read(mapOf("class" to GuideValue.Text(it)))
                    GuideNode(GuideKind.TEXT, caption, richStyle = style)
                }
                val ports = (row["ports"] as? List<*>)?.map { definition ->
                    val port = requireNotNull(definition as? Map<*, *>) { "Invalid port: $key" }
                    val portId = requireNotNull(port["id"] as? String) { "Missing port id: $key" }
                    val side = (port["side"] as? String)?.uppercase(Locale.ROOT)
                    val offset = (port["offset"] as? Number)?.toDouble() ?: .5
                    require(idPattern.matches(portId) && side in setOf("TOP", "BOTTOM", "LEFT", "RIGHT") && offset in 0.0..1.0) {
                        "Invalid port $portId on $key"
                    }
                    Port(portId, requireNotNull(side), offset)
                }.orEmpty()
                require(ports.distinctBy(Port::id).size == ports.size) { "Duplicate port on $key" }
                val position = (row["position"] as? Map<*, *>)?.let {
                    val x = (it["x"] as? Number)?.toDouble()
                    val y = (it["y"] as? Number)?.toDouble()
                    require(x != null && y != null && x in -1_000_000.0..1_000_000.0 && y in -1_000_000.0..1_000_000.0) {
                        "Invalid node position: $key"
                    }
                    Position(x, y)
                }
                val details = (row["details"] as? Map<*, *>)?.entries?.associate { (name, value) ->
                    require(name is String && value is String) { "Expected textual node detail: $key" }
                    name to value
                }.orEmpty()
                Node(key, caption, anchor, type == "decision", rich, type, details, row["reference"] as? String,
                    row["group"] as? String ?: "", position, ports)
            }
            require(nodes.isNotEmpty()) { "Graph $id has no nodes" }
            val edges = rows("edges", 16384).map { row ->
                val from = requireNotNull(byId[row["from"]]) { "Unknown edge start: ${row["from"]}" }
                val to = requireNotNull(byId[row["to"]]) { "Unknown edge destination: ${row["to"]}" }
                fun port(index: Int, name: String): String? = (row[name] as? String)?.also { wanted ->
                    require(nodes[index].ports.any { it.id == wanted }) { "Unknown port $wanted on ${nodes[index].id}" }
                }
                Edge(from, to, row["label"] as? String ?: "", port(from, "fromPort"), port(to, "toPort"),
                    enum(row["style"], Line.ROUNDED), enum(row["relation"], Relation.NORMAL), row["bidirectional"] == true,
                    row["condition"] as? String)
            }
            return GraphDocument(id, title.ifBlank { nodes.first().title }, mode, nodes, edges, semantic)
        }

        private inline fun <reified E : Enum<E>> enum(value: Any?, default: E): E =
            if (value == null) default else enumValues<E>().firstOrNull { it.name.equals(value.toString(), ignoreCase = true) }
                ?: throw IllegalArgumentException("Unsupported graph setting: $value")

        private fun defaultLayout(kind: Kind) = when (kind) {
            Kind.MINDMAP, Kind.ARCHIVE -> Layout.RADIAL
            Kind.TECH_TREE, Kind.ORGANIZATION -> Layout.TREE
            Kind.STRUCTURE -> Layout.GROUPED
            else -> Layout.LAYERED
        }
    }
}
