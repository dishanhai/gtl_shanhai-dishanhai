package com.dishanhai.uge

import com.dishanhai.gt_shanhai.api.pack.TextAssetPack
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class GuideGraphDocumentTest {
    @Test fun structuredSchemaPreservesLongTextPortsAndReferences() {
        val title = "条件 Current reserve ≥ 8×10²⁴ · 👩‍💻 ".repeat(60)
        val nodes = (0 until 1000).map { i -> mapOf("id" to "n$i", "label" to if (i == 0) title else "Stage $i") }
            .toMutableList<Map<String, Any>>()
        nodes[0] = nodes.first() + mapOf("type" to "subgraph", "reference" to "flow:test:archive/sub",
            "ports" to listOf(mapOf("id" to "feed", "side" to "bottom", "offset" to .72)), "position" to mapOf("x" to 4, "y" to 19))
        val edges = (1 until 1000).map { i -> mapOf("from" to "n${i - 1}", "to" to "n$i") }
            .toMutableList<Map<String, Any>>()
        edges[0] = edges.first() + mapOf("fromPort" to "feed", "label" to "是", "condition" to "amount ≥ 1",
            "bidirectional" to true, "style" to "bezier")
        val data = mapOf("schemaVersion" to 1, "kind" to "energy", "layout" to "vertical", "nodes" to nodes, "edges" to edges)
        val graph = GraphDocument.fromSchema("large", "Large", data)
        assertEquals(title, graph.nodes.first().title)
        assertEquals(1000, graph.nodes.size)
        assertEquals(GraphDocument.Layout.VERTICAL, graph.layout)
        assertEquals("BOTTOM", graph.nodes.first().ports.single().side)
        assertEquals(graph, GraphDocument.fromSchema(graph.id, graph.title, graph.schema()))
        assertThrows(IllegalArgumentException::class.java) { GraphDocument.fromSchema("large", "Large", data + ("schemaVersion" to 2)) }
        assertThrows(IllegalArgumentException::class.java) {
            GraphDocument.fromSchema("large", "Large", data + ("edges" to listOf(edges.first() + ("fromPort" to "missing"))))
        }
    }

    @Test fun legacyMarkdownAndVerticalMermaidCompile() {
        val document = GuideCompiler(GuideComponents.standard()).compile(GuideId("test", "archive"), """
            :::uge:flowchart {id="vertical"}
            ```mermaid
            flowchart TD
                first[Start] --> check{Proceed?}
                check -->|Yes| first
            ```
            :::

            :::uge:mindmap {id="map" layout="tree"}
            - Root
              - **长文本** with an [inline link](#vertical)
            :::
        """.trimIndent())
        assertTrue(document.diagnostics.isEmpty(), document.diagnostics.toString())
        assertEquals(GraphDocument.Layout.VERTICAL, document.graphs.getValue("vertical").layout)
        assertEquals("decision", document.graphs.getValue("vertical").nodes[1].type)
        assertEquals(GraphDocument.Kind.MINDMAP, document.graphs.getValue("map").kind)
        assertNotNull(document.graphs.getValue("map").nodes.last().richLabel)
    }

    @Test fun mindmapKeepsExplicitAnchorsWhenAutomaticIdsCollide() {
        val document = GuideCompiler(GuideComponents.standard()).compile(GuideId("test", "archive"), """
            :::uge:mindmap {id="map"}
            - Parent {#n1}
              - Child
            - Unanchored root
            - Late anchor {#n2}
            - Another entry for the same section {#n2}
            :::
        """.trimIndent())

        val graph = document.graphs.getValue("map")
        assertEquals(listOf("Parent", "Child", "Unanchored root", "Late anchor", "Another entry for the same section"),
            graph.nodes.map { it.title })
        assertEquals(graph.nodes.size, graph.nodes.map { it.id }.distinct().size)
        assertEquals("n1", graph.nodes.first().id)
        assertEquals("n2", graph.nodes[3].id)
        assertEquals("n2", graph.nodes[4].anchor)
        assertEquals(listOf(0 to 1), graph.edges.map { it.from to it.to })
    }

    @Test fun starLifterFlowsCompileInAllLocalesWithMatchingTopology() {
        var previous: List<List<Triple<String, String, GraphDocument.Relation>>>? = null
        for (locale in listOf("zh_cn", "zh_tw", "en_us")) {
            val source = checkNotNull(TextAssetPack.openBuiltin("guide/documents/$locale/star_lifter.md"))
                .bufferedReader().use { it.readText() }
            val doc = GuideCompiler(GuideComponents.standard()).compile(GuideId("gt_shanhai", "star_lifter"), source)
            assertTrue(doc.diagnostics.none { it.message.contains("graph", ignoreCase = true) }, doc.diagnostics.toString())
            val ordered = listOf("stellar_operation", "stellar_evolution_operation", "stellar_power").map(doc.graphs::getValue)
            val edges = ordered.map { graph -> graph.edges.map { Triple(graph.nodes[it.from].id, graph.nodes[it.to].id, it.relation) } }
            previous?.let { assertEquals(it, edges) }
            previous = edges
            assertTrue(ordered.first().nodes.any { it.id == "natural" && it.type == "subgraph" && it.reference != null })
            assertTrue(edges[0].contains(Triple("blocked_output", "output_route", GraphDocument.Relation.FEEDBACK)))
            assertTrue(edges[2].contains(Triple("remaining", "wireless", GraphDocument.Relation.NORMAL)))
            assertFalse(edges[0].any { it.first == "blocked_io" && it.second == "debit" })
        }
    }
}
