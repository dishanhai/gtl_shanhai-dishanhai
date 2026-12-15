package com.dishanhai.uge

import com.dishanhai.gt_shanhai.client.guide.GuideResources
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.invariantSeparatorsPathString

class GuideCompilerTest {
    private val id = GuideId.parse("gt_shanhai:star_lifter")
    private val compiler = GuideCompiler(mapOf(
        GuideId("uge", "item") to GuideComponent(true, mapOf("value" to GuideParameter(GuideValue.Text::class.java, true))),
        GuideId("uge", "value") to GuideComponent(true, mapOf("value" to GuideParameter(GuideValue.Text::class.java, true),
            "format" to GuideParameter(GuideValue.Text::class.java))),
        GuideId("uge", "group") to GuideComponent(false, mapOf("quota" to GuideParameter(GuideValue.Number::class.java)))
    ))

    @Test fun externalRecipeIdsKeepStrictGuideIdentityWithoutThrowing() {
        val path = "cosmos_simulation/creator_God_home"
        assertNull(GuideId.fromExternal("dishanhai", path))
        assertThrows(IllegalArgumentException::class.java) { GuideId.parse("dishanhai:$path") }

        val canonical = "cosmos_simulation/creator_god_home"
        assertEquals(GuideId.parse("dishanhai:$canonical"), GuideId.fromExternal("dishanhai", canonical))
        assertNull(GuideId.fromExternal("Dishanhai", canonical))
        for (invalid in listOf("", "/entry", "entry/", "entry//sub", "entry/./sub", "entry/../sub", "entry#anchor")) {
            assertNull(GuideId.fromExternal("dishanhai", invalid), invalid)
        }
    }

    @Test fun compilesNestedMarkdownWithoutInterpretingEscapesOrCode() {
        val doc = compiler.compile(id, """
            ---
            title: 摘星者
            aliases: [Star Lifter, 恒星采集器]
            ---
            ## 星环 {#rings}

            :::uge:group {quota=9223372036854775807}
            ::::uge:group
            > **说明**： @item[minecraft:stone] / \@item[minecraft:glass] / `@item[minecraft:gold_ingot]`

            ```text
            ::::
            {{ machine.parallel | number }}
            ```
            ::::
            :::

            {{ machine.parallel | number }}
        """.trimIndent())
        assertEquals("摘星者", doc.title)
        assertEquals(listOf(GuideHeading("rings", "星环", 2)), doc.headings)
        assertTrue(doc.diagnostics.isEmpty(), doc.diagnostics.toString())
        val nodes = flatten(doc.body)
        assertEquals(2, nodes.count { it.component == GuideId("uge", "group") })
        assertEquals(GuideValue.Number(BigDecimal(Long.MAX_VALUE)), doc.body[1].arguments["quota"])
        assertEquals(1, nodes.count { it.component == GuideId("uge", "item") })
        assertEquals(1, nodes.count { it.component == GuideId("uge", "value") })
        assertTrue(nodes.any { it.kind == GuideKind.CODE_BLOCK && it.text.startsWith("::::") })
        assertTrue(nodes.any { it.kind == GuideKind.STRONG && it.plainText() == "说明" })
    }

    @Test fun preservesTablesTasksFootnotesAndSectionSearch() {
        val doc = compiler.compile(id, """
            ---
            title: Star Lifter
            aliases: [摘星者]
            ---
            ## 材质 {#materials}

            | grade | ring |
            | :--- | ---: |
            | II | 中继 |

            - [x] check ~~draft~~

            Archive verification[^proof].

            [^proof]: verification from the live registry
        """.trimIndent())
        val nodes = flatten(doc.body)
        assertTrue(nodes.any { it.kind == GuideKind.CELL && it.target == "RIGHT" })
        assertTrue(nodes.any { it.kind == GuideKind.TASK && it.number == 1 })
        assertTrue(nodes.any { it.kind == GuideKind.STRIKE })
        assertTrue(nodes.any { it.kind == GuideKind.FOOTNOTE_REF && it.target == "proof" })
        assertTrue(nodes.any { it.kind == GuideKind.FOOTNOTE && it.target == "proof" })
        val library = GuideLibrary(mapOf(doc.id to doc))
        assertEquals("materials", library.search("中继").single().anchor)
        assertEquals("", library.search("摘星者").single().anchor)
        assertEquals("materials", library.search("live registry").single().anchor)
        assertTrue(library.search("missing").isEmpty())
    }

    @Test fun reportsComponentAndMetadataErrorsWithSourceLines() {
        val doc = compiler.compile(id, """
            ---
            title: 7
            aliases: bad
            ---
            :::uge:group {quota="wrong" unknown=true}
            Normal text
        """.trimIndent())
        assertTrue(doc.diagnostics.any { it.line == 1 && "title" in it.message })
        assertTrue(doc.diagnostics.any { it.line == 5 && "Unclosed" in it.message })
        assertTrue(doc.diagnostics.any { it.line == 5 && "Invalid type" in it.message })
        assertTrue(doc.diagnostics.any { it.line == 5 && "Unknown parameter" in it.message })
    }

    @Test fun distinguishesThematicRulesFromFrontMatter() {
        val markdown = compiler.compile(id, "---\n\n**文本**\n\n---\n")
        assertEquals(listOf(GuideKind.RULE, GuideKind.PARAGRAPH, GuideKind.RULE), markdown.body.map { it.kind })
        assertTrue(markdown.diagnostics.isEmpty())

        val yaml = compiler.compile(id, "---\n# publication metadata\ntitle: 摘星者\n---")
        assertEquals("摘星者", yaml.title)
        assertTrue(yaml.body.isEmpty())
    }

    @Test fun migratedResourcesCompileWithMatchingSections() {
        val expected = listOf("overview", "history", "structure", "materials", "magnetic-coupling", "process", "energy",
            "research", "orientation", "telemetry", "records", "civilization")
        for (locale in listOf("en_us", "zh_cn", "zh_tw")) {
            val source = checkNotNull(com.dishanhai.gt_shanhai.api.pack.TextAssetPack.openBuiltin("guide/documents/$locale/star_lifter.md"))
                .bufferedReader().use { it.readText() }
            val document = GuideResources.compiler().compile(id, source)
            assertTrue(document.diagnostics.isEmpty(), "$locale: ${document.diagnostics}")
            assertEquals(expected, document.headings.map { it.anchor }, locale)
            assertEquals("UUHI-STC-001", document.metadata["archive"])
            val bindings = flatten(document.body).flatMap { node ->
                if (node.component == GuideId("uge", "value")) listOf((node.arguments["value"] as GuideValue.Text).value)
                else node.embeddedText?.nodes()?.filterIsInstance<com.dishanhai.sh_better_ui.kernel.api.richtext.BindingText>()
                    ?.map { it.source().path() }.orEmpty()
            }.toSet()
            assertEquals(setOf("stellar.state", "stellar.reserve", "stellar.parallel", "stellar.batches", "stellar.research"), bindings)
            assertEquals(setOf("stellar_knowledge", "stellar_operation", "stellar_evolution_operation", "stellar_power"), document.graphs.keys)
            assertTrue(document.hasAnchor("stellar_capture_demo"))
            assertEquals(8, document.graphs.getValue("stellar_knowledge").nodes.size)
            assertTrue(document.graphs.getValue("stellar_operation").nodes.any { it.decision })
            assertTrue(document.graphs.values.flatMap { it.nodes }.mapNotNull { it.anchor }.all(document::hasAnchor))
            val library = GuideLibrary(mapOf(id to document))
            val telemetry = checkNotNull(library.preview(GuideDestination(id, "telemetry")))
            assertTrue(telemetry.excerpt.isNotBlank(), locale)
            for (key in bindings) {
                assertFalse(telemetry.excerpt.contains(key), telemetry.excerpt)
                val hit = library.searchExact(key).single { it.anchor == "telemetry" }
                assertEquals(telemetry.excerpt, hit.excerpt, locale)
            }
            val controller = library.knowledge.candidates(listOf(ContextKey("block", id), ContextKey("item", id)))
            assertEquals(listOf("overview", "structure", "stellar_knowledge"),
                KnowledgeLookup.merge(controller).map { it.destination.anchor })
            assertTrue(library.canOpen(GuideDestination(id, "stellar_operation")))
            assertEquals("materials", library.knowledge.candidates(listOf(
                ContextKey("block", GuideId.parse("gt_shanhai:star_lifter_beam")))).single().destination.anchor)
        }
    }

    @Test fun humanisticArchivesLoadThroughLocalizedGuideWorkspace() {
        val assets = Path.of("src/main/resources/assets/gt_shanhai")
        val resources = Files.walk(assets.resolve("guide")).use { files ->
            files.filter { Files.isRegularFile(it) && it.fileName.toString().substringAfterLast('.') in setOf("json", "md", "svg") }
                .map { GuideResource(GuideId("gt_shanhai", assets.relativize(it).invariantSeparatorsPathString),
                    "source", Files.readAllBytes(it)) }.toList()
        }
        val declaration = GuideId.parse("gt_shanhai:humanistic_declaration")
        val values = GuideId.parse("gt_shanhai:civilization_values")
        val employee = GuideId.parse("gt_shanhai:terms/employee")
        val workspace = GuideWorkspace(GuideResources.compiler())
        for ((locale, query) in mapOf("zh_cn" to "尊严", "zh_tw" to "尊嚴", "en_us" to "dignity")) {
            val result = workspace.reload(resources, locale)
            val diagnostics = result.diagnostics.filter {
                val file = it.origin?.resource?.path?.substringAfterLast('/')
                file == "humanistic_declaration.md" || file == "civilization_values.md" || file == "humanistic_terms.json"
            }
            assertTrue(diagnostics.isEmpty(), "$locale: $diagnostics")
            val library = result.library
            val document = library.documents.getValue(declaration)
            assertEquals(locale, document.origin!!.resource.path.split('/')[2])
            assertEquals(listOf("declaration-cover", "themes", "theme-life", "theme-knowledge", "theme-dignity",
                "theme-responsibility", "theme-civilization", "theme-future", "preamble", "life", "freedom", "knowledge", "labor", "failure",
                "technology", "civilization", "time", "history", "future", "to-members", "reading-note", "references"),
                document.headings.map { it.anchor })
            assertEquals(6, flatten(document.body).count { it.component == GuideId("uge", "svg") })
            assertEquals(13, library.documents.getValue(values).headings.size)
            assertTrue(library.canOpen(GuideDestination(declaration, "technology")))
            assertTrue(library.canOpen(GuideDestination(values, "responsibility")))
            assertTrue(library.search(query).any { it.id == values })
            assertEquals(2, library.annotationDetails(employee)?.targets?.size)
        }
    }

    @Test fun diagnosesBrokenIndexesAndFiltersClassifiedDestinations() {
        val doc = compiler.compile(id, """
            ---
            classification: restricted
            indexes:
              - type: item
                target: minecraft:stone
                anchor: missing
                category: materials
              - type: ourmod:probe
                target: minecraft:stone
                anchor: inspected
                category: materials
                priority: 9
            ---
            ## Inspected stone {#inspected}
        """.trimIndent())
        assertEquals(1, doc.indexes.size)
        assertTrue(doc.diagnostics.single().message.contains("Unknown anchor"))
        val library = GuideLibrary(mapOf(id to doc))
        assertFalse(library.canOpen(doc.indexes.single().destination))
        assertTrue(library.search("inspected").isEmpty())
    }

    @Test fun nativeFlowchartKeepsNodeIdentityAndAnchor() {
        val document = GuideResources.compiler().compile(id, """
            ## Standby {#standby}

            :::uge:flowchart {id="startup" direction="LR"}
            graph:
              nodes:
                - id: standby
                  type: decision
                  label: "Is power present?"
                  anchor: standby
                - id: working
                  type: process
                  label: Begin recipe work
              edges:
                - from: standby
                  to: working
                  label: "Yes"
            :::
        """.trimIndent())
        assertTrue(document.diagnostics.isEmpty(), document.diagnostics.toString())
        val graph = document.graphs.getValue("startup")
        assertEquals(GraphDocument.Node("standby", "Is power present?", "standby", true), graph.nodes.first())
        assertEquals(GraphDocument.Edge(0, 1, "Yes"), graph.edges.single())
        val library = GuideLibrary(mapOf(id to document))
        val summary = "Is power present? · Begin recipe work"
        assertEquals(summary, library.preview(GuideDestination(id, "startup"))?.excerpt)
        assertEquals(graph.title, library.preview(GuideDestination(id, "standby"))?.excerpt)
        assertEquals(listOf("startup", "standby"), library.searchExact("power").map { it.anchor })
        val yamlMatch = library.searchExact("decision").single()
        assertEquals("standby", yamlMatch.anchor)
        assertEquals(graph.title, yamlMatch.excerpt)
    }

    @Test fun sectionPreviewKeepsProseAndCodeAroundGraph() {
        val document = GuideResources.compiler().compile(id, """
            ## Controls {#controls}

            Before.

            :::uge:flowchart {id="cycle" title="Power cycle"}
            ```mermaid
            flowchart LR
            idle[Idle] --> active[Active]
            ```
            :::

            After.

            ```text
            schemaVersion: 2
            ```
        """.trimIndent())
        assertTrue(document.diagnostics.isEmpty(), document.diagnostics.toString())
        val library = GuideLibrary(mapOf(id to document))
        val section = library.searchPublic("flowchart", documents = setOf(id)).hits.single()
        assertEquals("controls", section.anchor)
        assertTrue(section.excerpt.contains("Before. Power cycle After."), section.excerpt)
        assertTrue(section.excerpt.contains("schemaVersion: 2"), section.excerpt)
        assertFalse(section.excerpt.contains("flowchart LR"), section.excerpt)
        assertEquals("Idle · Active", library.preview(GuideDestination(id, "cycle"))?.excerpt)
    }

    @Test fun bindingsStaySearchableWithoutLeakingIntoStaticParagraphs() {
        val document = compiler.compile(id, """
            ## Report {#readings}

            Power {{ machine.watts | number }} W

            `machine.actual` is a documented key.
        """.trimIndent())
        assertTrue(document.diagnostics.isEmpty(), document.diagnostics.toString())
        val result = GuideLibrary(mapOf(id to document)).searchExact("machine.watts").single()
        assertEquals("Power … W machine.actual is a documented key.", result.excerpt)
    }

    private fun flatten(nodes: List<GuideNode>): List<GuideNode> =
        nodes.flatMap { listOf(it) + flatten(it.children) }
}
