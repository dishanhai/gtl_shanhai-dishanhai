package com.dishanhai.uge

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.invariantSeparatorsPathString

class WorldviewGraphTest {
    @Test
    fun `localized maps preserve worldlines and link to public archives`() {
        val assets = Path.of("src/main/resources/assets/gt_shanhai")
        val resources = Files.walk(assets.resolve("guide")).use { paths ->
            paths.filter { Files.isRegularFile(it) && it.fileName.toString().substringAfterLast('.') in setOf("md", "json", "svg") }
                .map { path ->
                    GuideResource(GuideId("gt_shanhai", assets.relativize(path).invariantSeparatorsPathString),
                        "worldview-test", Files.readAllBytes(path))
                }.toList()
        }
        val id = GuideId("gt_shanhai", "worldview_index")
        val compiler = GuideCompiler(GuideComponents.standard())
        val workspace = GuideWorkspace(compiler)
        var baseline: Map<String, GraphDocument>? = null
        for (locale in listOf("zh_cn", "zh_tw", "en_us")) {
            val build = workspace.reload(resources, locale)
            val index = build.library.documents.getValue(id)
            val origin = checkNotNull(index.origin)
            assertEquals("guide/documents/$locale/worldview_index.md", origin.resource.path)
            val diagnostics = build.diagnostics.filter { it.origin?.resource == origin.resource }
            assertTrue(diagnostics.isEmpty(), diagnostics.joinToString("\n"))
            val graphs = index.graphs
            assertEquals(setOf("worldline_map", "cosmology_map"), graphs.keys)
            for ((name, graph) in graphs) {
                assertTrue(build.library.canOpen(GuideDestination(id, name)))
                for (node in graph.nodes) {
                    val target = build.library.resolveLink(checkNotNull(node.reference), id).destinations.single()
                    assertTrue(build.library.canOpen(target), "$locale: ${node.id} → $target")
                    assertEquals(locale, build.library.documents.getValue(target.document).origin?.resource?.path?.split('/')?.get(2))
                }
            }
            val structuralGraphs = graphs.mapValues { (_, graph) ->
                graph.copy(title = "", nodes = graph.nodes.map { it.copy(title = "", details = emptyMap()) },
                    edges = graph.edges.map { it.copy(label = "") })
            }
            baseline?.let { assertEquals(it, structuralGraphs, locale) }
            baseline = structuralGraphs

            val bytes = ByteArrayOutputStream().also { GuideBinary.write(index, it) }.toByteArray()
            val binary = GuideBinary.read(id, bytes.inputStream(), origin, compiler)
            assertEquals(graphs, binary.graphs)
            assertTrue(build.library.searchEntries().any { it.id == id && it.anchor == "worldline_map" })
        }

        val maps = checkNotNull(baseline)
        val worldlines = maps.getValue("worldline_map")
        val outgoing = worldlines.edges.groupBy({ worldlines.nodes[it.from].id }, { worldlines.nodes[it.to].id })
        assertEquals(setOf("great_rip", "genesis", "great_recoil", "bridge_and_gate", "gate_and_bridge"),
            outgoing.getValue("voyage").toSet())
        assertEquals(listOf("genesis_pre"), outgoing["genesis"])
        assertEquals(listOf("blue_star_collective"), outgoing["great_recoil"])
        assertEquals(listOf("starfire"), outgoing["bridge_and_gate"])
        assertEquals(listOf("council_order"), outgoing["gate_and_bridge"])
        assertEquals(listOf("rollback"), outgoing["great_rip"])
        val feedback = worldlines.edges.single { it.relation == GraphDocument.Relation.FEEDBACK }
        assertEquals("rollback", worldlines.nodes[feedback.from].id)
        assertEquals("voyage", worldlines.nodes[feedback.to].id)

        val cosmology = maps.getValue("cosmology_map")
        val transit = cosmology.edges.filter { it.bidirectional }
            .map { cosmology.nodes[it.from].id to cosmology.nodes[it.to].id }
        assertEquals(listOf("positive" to "positive_center", "positive_center" to "bridge",
            "bridge" to "negative_center", "negative_center" to "negative"), transit)
        assertTrue(cosmology.edges.any { cosmology.nodes[it.from].id == "gate" && cosmology.nodes[it.to].id == "bridge" })
    }
}
