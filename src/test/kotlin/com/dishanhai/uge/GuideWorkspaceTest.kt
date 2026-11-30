package com.dishanhai.uge

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream

class GuideWorkspaceTest {
    private val main = GuideId("test", "main")
    private val part = GuideId("other", "part")
    private val compiler = GuideCompiler(emptyMap())

    private fun resource(path: String, text: String, provider: String = "base") =
        GuideResource(GuideId.parse(path), provider, text.trimIndent().toByteArray())

    @Test
    fun `SVG component resolves from Markdown and JSON through the resource pack`() {
        val root = resource("test:guide/documents/en_us/main.md", """
            # Main

            :::uge:svg {src="../../shared/parts/drawing.svg#joint"}
            :::

            ```uge:json
            {"type":"uge:svg","src":"svg:test:guide/shared/parts/drawing.svg#joint"}
            ```
        """)
        fun drawing(text: String, provider: String) = resource("test:guide/shared/parts/drawing.svg", text, provider)
        val id = GuideId("test", "guide/shared/parts/drawing.svg")
        val workspace = GuideWorkspace(GuideCompiler(GuideComponents.standard()))
        val first = workspace.reload(listOf(root, drawing("<svg/>", "base")), "en_us")
        assertTrue(first.diagnostics.isEmpty(), first.diagnostics.toString())
        val vectors = first.library.documents.getValue(main).body.filter { it.component == GuideId("uge", "svg") }
        assertEquals(2, vectors.size)
        assertTrue(vectors.all { it.target == "joint" && it.arguments["src"] == GuideValue.Text(id.toString()) })
        assertTrue(id in first.dependencies.getValue(main))
        val replaced = workspace.reload(listOf(root, drawing("<svg><g/></svg>", "override")), "en_us")
        assertEquals(setOf(main), replaced.rebuilt)
        assertEquals("override", replaced.resources.getValue(id).provider)
    }

    @Test
    fun `search ranks exact hits first and corrects one typo in public semantic labels`() {
        val primary = resource("test:guide/documents/en_us/main.md", """
            ---
            title: Magnetic coupling
            department: test:plasma_controls
            aliases: [Coupling core]
            ---
            ## Flux calibration {#calibration}

            Unobtanium is a fictional material.

            @value[stellar.reserve]

            @rich[[value=cosmos:stellar.running;plain;—\]]
        """)
        val literal = resource("test:guide/documents/en_us/z_literal.md", """
            ---
            title: Magentic coupling
            ---
            Service record.
        """)
        val restricted = resource("test:guide/documents/en_us/private.md", """
            ---
            title: Confidential magnetic coupling
            classification: staff
            ---
            Confidential readout.
        """)
        val build = GuideWorkspace(GuideCompiler(GuideComponents.standard())).reload(listOf(primary, literal, restricted), "en_us")
        val library = build.library

        assertEquals(listOf("z_literal", "main"), library.search("magentic coupling", 2).map { it.id.path })
        assertEquals(listOf("z_literal"), library.search("magentic coupling", 1).map { it.id.path })
        assertEquals("calibration", library.search("flux calbration").single().anchor)
        assertTrue(library.search("plasma_controls").any { it.id == main })
        assertEquals("", library.search("plamsa controls").single().anchor)
        assertEquals("calibration", library.search("stellar.reserve").single().anchor)
        assertEquals("calibration", library.search("stellar resreve").single().anchor)
        assertEquals("calibration", library.search("stellar.running").single().anchor)
        assertTrue(library.search("confidneital").isEmpty())
        assertTrue(library.search("unobtainium").isEmpty())
        assertTrue(library.search("flxu calibraion").isEmpty())
    }

    @Test
    fun `mixed formats keep nested origin and follow transitive edits`() {
        val root = resource("test:guide/documents/en_us/main.md", """
            # Main {#overview}

            :::uge:include {src="/shared/first.json" pointer="/sections/a~1b"}
            :::

            ```uge:json
            {"type":"paragraph","text":"inline JSON"}
            ```
        """)
        val fragment = resource("test:guide/shared/first.json", """
            {"sections":{"a/b":{"type":"uge:include","src":"./parts/chapter.md"}}}
        """)
        fun chapter(text: String, pack: String = "base") = resource("test:guide/shared/parts/chapter.md", """
            ## Chapter {#chapter}

            $text [Part](doc:other:part#stable)

            :::uge:include {src="../last.fragment.json"}
            :::
        """, pack)
        val last = resource("test:guide/shared/last.fragment.json", """{"type":"paragraph","text":"shared value"}""")
        val independent = resource("other:guide/documents/en_us/part.json", """
            {"schemaVersion":1,"title":"Technical data","content":[
              {"type":"heading","id":"stable","text":"Stable heading"},
              {"type":"paragraph","text":"Independent"}]}
        """)
        val workspace = GuideWorkspace(compiler)
        val initial = workspace.reload(listOf(root, fragment, chapter("Original"), last, independent), "en_us")
        assertTrue(initial.diagnostics.isEmpty(), initial.diagnostics.toString())
        val first = initial.library.documents.getValue(main)
        assertTrue(first.hasAnchor("chapter"))
        assertTrue(initial.library.search("shared value").any { it.id == main })
        assertTrue(first.body.any { it.plainText() == "inline JSON" })
        assertEquals("guide/shared/parts/chapter.md", first.body.first { it.target == "chapter" }.origin?.resource?.path)
        assertEquals(listOf(GuideDestination(part, "stable")),
            initial.library.resolveLink("doc:other:part#stable", main).destinations)
        assertEquals(GuideDestination(main, "chapter"), initial.library.backlinks(
            SemanticObjectRef(ResourceReference.Type.DOCUMENT, part, "stable")).single().source)
        val override = workspace.reload(listOf(root, fragment, chapter("Override", "custom-pack"), last, independent), "en_us")
        assertEquals(setOf(main), override.rebuilt)
        assertSame(initial.library.documents[part], override.library.documents[part])
        assertTrue(override.library.search("Override").any { it.id == main })
        assertEquals("custom-pack", override.library.documents.getValue(main).body.first { it.target == "chapter" }.origin?.provider)
    }

    @Test
    fun `JSON includes markdown and respects language and access`() {
        val json = resource("test:guide/documents/en_us/main.json", """
            {"schemaVersion":1,"content":[
              {"type":"uge:include","src":"doc:other:part#stable"},
              {"type":"uge:include","src":"./private.md"},
              {"type":"uge:include","src":"./invalid_classification.md"}]}
        """)
        fun localized(locale: String, text: String) = resource("other:guide/documents/$locale/part.md", """
            # $text {#stable}

            $text
        """)
        val restricted = resource("test:guide/documents/en_us/private.md", """
            ---
            classification: staff
            ---
            # Private

            Unavailable content.
        """)
        val malformed = resource("test:guide/documents/en_us/invalid_classification.md", """
            ---
            classification: staff
            classification: public
            ---
            Unavailable content.
        """)
        val build = GuideWorkspace(compiler)
            .reload(listOf(json, restricted, malformed, localized("zh_cn", "技术资料"), localized("en_us", "English")), "zh_cn")
        val doc = build.library.documents.getValue(main)
        assertEquals("技术资料", doc.headings.single().title)
        assertEquals("stable", doc.headings.single().anchor)
        assertFalse(build.library.search("Unavailable").any())
        assertEquals(2, build.diagnostics.count { it.resolution?.code == "access-denied" })
    }

    @Test
    fun `invalid paths and circular includes are reported with their source`() {
        val root = resource("test:guide/documents/en_us/main.md", """
            # Test

            :::uge:include {src="../../../outside.md"}
            :::

            :::uge:include {src="/shared/cycle.json"}
            :::
        """)
        val cycle = resource("test:guide/shared/cycle.json", """
            {"type":"uge:include","src":"./cycle.json"}
        """)
        val build = GuideWorkspace(compiler).reload(listOf(root, cycle), "en_us")
        assertEquals(setOf("outside-root", "resource-cycle"), build.diagnostics.mapNotNull { it.resolution?.code }.toSet())
        val escaped = build.diagnostics.first { it.resolution?.code == "outside-root" }
        assertEquals(3, escaped.line)
        assertEquals(root.id, escaped.origin?.resource)
        assertThrows(IllegalArgumentException::class.java) { GuideWorkspace.select(listOf("one"), "/01") }
        assertThrows(IllegalArgumentException::class.java) { GuideWorkspace.select(mapOf("x" to 1), "/~2") }
        val context = ResolveContext(main, root.id)
        assertThrows(GuideResolutionException::class.java) { GuideResourceResolver.parse("C:/outside.md", context) }
        assertThrows(GuideResolutionException::class.java) { GuideResourceResolver.parse("file:///etc/passwd", context) }
    }

    @Test
    fun `template defaults and explicit array edits compose with ordered patches`() {
        val root = resource("test:guide/documents/en_us/main.json", """
            {"schemaVersion":1,"content":[
              {"type":"heading","id":"engine","text":"Old title"},
              {"template":"/templates/card.json","parameters":{"caption":"override"},"${'$'}append":{"children":[" extra"]}},
              {"type":"uge:include","src":"/shared/bad.json"}]}
        """)
        val template = resource("test:guide/templates/card.json", """
            {"type":"paragraph","defaults":{"caption":"default"},"children":[{"${'$'}param":"caption"}]}
        """)
        val bad = resource("test:guide/shared/bad.json", """{"template":"./bad.json"}""")
        val patch = resource("addon:guide/patches/en_us/test/main/engine.json", """
            {"schemaVersion":1,"operations":[{"op":"replace","target":"engine",
              "content":{"type":"heading","id":"engine","text":"Patched title"}}]}
        """)
        val conflict = resource("zaddon:guide/patches/en_us/test/main/engine.json", """
            {"schemaVersion":1,"operations":[{"op":"remove","target":"engine"}]}
        """)
        val build = GuideWorkspace(compiler).reload(listOf(root, template, bad, patch, conflict), "en_us")
        val document = build.library.documents.getValue(main)
        assertEquals("Patched title", document.headings.single().title)
        assertEquals("override extra", document.body[1].plainText())
        assertTrue(build.diagnostics.any { it.resolution?.code == "resource-cycle" })
        assertTrue(build.diagnostics.any { it.message.contains("Patch conflict") })
    }

    @Test
    fun `semantic styles and anchors survive UGB round trip`() {
        val content = GuideJson(compiler).document(main, GuideJson.mapping(GuideJson.parse("""
            {"schemaVersion":1,"title":"Portable","content":[
              {"type":"heading","id":"magnetic","text":"Magnetic"},
              {"type":"paragraph","children":[{"type":"span","text":"中文","style":{"color":"#72D9FF"},
                "annotations":["test:terms/component"]},{"type":"link","target":"#magnetic","text":"Link",
                "relation":"engineering"}]}]}
        """.trimIndent())), null)
        val bytes = ByteArrayOutputStream().also { GuideBinary.write(content, it) }.toByteArray()
        val physical = GuideId("test", "guide/documents/en_us/main.ugb")
        val build = GuideWorkspace(compiler).reload(listOf(GuideResource(physical, "UGB", bytes)), "en_us")
        assertTrue(build.diagnostics.isEmpty(), build.diagnostics.toString())
        val document = build.library.documents.getValue(main)
        assertEquals(content.headings, document.headings)
        assertEquals(content.body[1].children[0].richStyle, document.body[1].children[0].richStyle)
        assertEquals(content.body[1].children[0].semantics, document.body[1].children[0].semantics)
        assertEquals(GuideRelation.ENGINEERING, build.library.backlinks(
            SemanticObjectRef(ResourceReference.Type.DOCUMENT, main, "magnetic")).single().relation)
        val range = AnnotationRange(main, "magnetic", 1, 2, AnnotationRange.fingerprint("👩‍🔬"),
            GuideAnnotationRef(GuideId("test", "terms/component")))
        assertEquals("👩‍🔬", "A👩‍🔬é".substring(range.resolve("A👩‍🔬é")!!))
        assertNull(range.resolve("A👨‍🔬é"))
    }

    @Test
    fun `UGM link attributes and overlapping term references use the same semantics`() {
        val page = compiler.compile(main, """
            [Guide](doc:other:part){title="Summary" relation="engineering" preview=false}
            [Term]{annotations=["test:terms/one", "test:terms/two"]}
            @term[Magnetic;test:terms/three]
        """.trimIndent())
        val inline = page.body.single().children
        val link = inline.single { it.kind == GuideKind.LINK }
        assertEquals(GuideRelation.ENGINEERING, link.semantics.relation)
        assertFalse(link.semantics.preview)
        assertEquals("Summary", link.semantics.summary)
        assertEquals(listOf("terms/one", "terms/two"), inline.single { it.plainText() == "Term" }
            .semantics.annotations.map { it.id.path })
        assertEquals("terms/three", inline.single { it.plainText() == "Magnetic" }.semantics.annotations.single().id.path)
    }

    @Test
    fun `annotation ranges span styled runs and stale fingerprints stay detached`() {
        val fingerprint = AnnotationRange.fingerprint("👩‍🔬B")
        val root = resource("test:guide/documents/en_us/main.json", """
            {"schemaVersion":1,"annotationRanges":[
              {"node":"engine","start":1,"end":3,"fingerprint":"$fingerprint","annotation":"test:terms/engine"},
              {"node":"engine","start":0,"end":1,"fingerprint":"stale","annotation":"test:terms/obsolete"}
            ],"content":[{"type":"paragraph","id":"engine","children":[
                {"type":"span","text":"A👩‍🔬","style":{"bold":true}},
                {"type":"span","text":"BC","style":{"italic":true}}]}]}
        """)
        val build = GuideWorkspace(compiler).reload(listOf(root), "en_us")
        val body = build.library.documents.getValue(main).body.single()
        assertEquals("A👩‍🔬BC", body.plainText())
        assertEquals(listOf("👩‍🔬", "B"), body.children.flatMap { it.children }.filter {
            it.semantics.annotations.any { annotation -> annotation.id.path == "terms/engine" }
        }.map(GuideNode::plainText))
        assertTrue(build.diagnostics.single().message.contains("reassociation"))
    }

    @Test
    fun `component JSON and default language share the document loader`() {
        val graphCompiler = GuideCompiler(mapOf(GuideId("uge", "flowchart") to GuideComponent(false,
            mapOf("id" to GuideParameter(GuideValue.Text::class.java, required = true),
                "title" to GuideParameter(GuideValue.Text::class.java)))))
        val root = resource("test:guide/documents/zh_tw/main.md", """
            ---
            title: 組件
            default_language: zh_tw
            ---
            :::uge:flowchart {src="/graphs/coupling.json" title="組件圖"}
            :::
        """)
        val fallback = resource("test:guide/documents/en_us/main.md", "# Wrong localization")
        val graph = resource("test:guide/graphs/coupling.json", """
            {"type":"uge:flowchart","id":"coupling","title":"Base title","graph":{
              "nodes":[{"id":"one","label":"First"},{"id":"two","label":"Second"}],
              "edges":[{"from":"one","to":"two"}]
            }}
        """)
        val build = GuideWorkspace(graphCompiler).reload(listOf(root, fallback, graph), "ja_jp")
        assertTrue(build.diagnostics.isEmpty(), build.diagnostics.toString())
        val document = build.library.documents.getValue(main)
        assertEquals("組件", document.title)
        assertEquals("組件圖", document.graphs.getValue("coupling").title)
        assertEquals(listOf(GraphDocument.Edge(0, 1)), document.graphs.getValue("coupling").edges)
    }
}
