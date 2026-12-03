package com.dishanhai.uge

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream

class GuideContinuationTest {
    @Test fun `anchor survives changes before a passage but refuses unrelated occurrences`() {
        val source = "校验完成后记录组装状态。记录必须包含授权情况和环境数据。"
        val start = source.indexOf("组装")
        val end = start + 4
        val quote = requireNotNull(GuideNoteQuote.capture(source, start, end))
        val anchor = GuideTextAnchor("id:fixture", "operation", start, end, quote)
        assertEquals(start until end, anchor.resolve(source, true))
        val revised = "版本二：$source"
        assertEquals(start + 4 until end + 4, anchor.resolve(revised, false))
        assertNull(anchor.resolve("与组装状态无关", false))
        assertNull(anchor.resolve("$source / $source", false))
        assertNull(anchor.copy(quote = quote.copy(fingerprint = "x")).resolve(source, true))
    }
    private fun resource(id: String, text: String) =
        GuideResource(GuideId.parse(id), "fixture", text.trimIndent().toByteArray())

    @Test fun `private note matches stable text with context and refuses ambiguous offsets`() {
        val text = "word ✨ä then word"
        val start = text.indexOf("✨")
        val quote = requireNotNull(GuideNoteQuote.capture(text, start, start + "✨ä".length))
        val edited = "prefix $text, revised"
        assertEquals(edited.indexOf("✨") until edited.indexOf(" then"), quote.resolve(edited))
        assertNull(GuideNoteQuote.capture(text, start + 2, start + 3))
        assertNull(quote.resolve("✨ä … ✨ä"))
        assertNull(quote.resolve("Unrelated ✨ä paragraph", requireContext = true))
        assertEquals(edited.indexOf("✨") until edited.indexOf(" then"), quote.resolve(edited, requireContext = true))
        assertNull(quote.resolve("word no longer present"))
        assertNull(quote.copy(fingerprint = "damaged").resolve(text))
    }

    @Test fun `stable node permits one edited context edge but rejects ambiguous and unrelated matches`() {
        val source = "Before the reference 👩‍🔬芯片 unchanged context after the reference"
        val phrase = "👩‍🔬芯片"
        val start = source.indexOf(phrase)
        val quote = requireNotNull(GuideNoteQuote.capture(source, start, start + phrase.length))
        val anchor = GuideTextAnchor("id:reference", "heading", start, start + phrase.length, quote)
        val edited = "已修订：$phrase unchanged context after the reference"
        val at = edited.indexOf(phrase)
        assertEquals(at until at + phrase.length, anchor.resolveInStableBlock(edited))
        assertNull(anchor.resolveInStableBlock("$edited / $edited"))
        assertNull(anchor.resolveInStableBlock("unrelated $phrase other context"))
        assertNull(GuideNoteQuote.capture(source, start, start + 2))
    }

    @Test fun `mixed language search extracts late matches and highlights normalized whole graphemes`() {
        val id = GuideId("test", "search")
        val doc = GuideCompiler(emptyMap()).compile(id, "# Search\n\n${"通用数据 ".repeat(80)}芯片 ＡＢＣ e\u0301")
        val library = GuideLibrary(mapOf(id to doc))
        val excerpt = library.search("芯片 abc é").single().excerpt
        assertTrue(excerpt.startsWith("…") && excerpt.contains("芯片 ＡＢＣ e\u0301"), excerpt)
        val highlights = guideSearchMatches(excerpt, listOf("芯片", "abc", "é")).map { excerpt.substring(it) }
        assertEquals(listOf("芯片", "ＡＢＣ", "e\u0301"), highlights)
    }

    @Test fun `incremental search keeps unchanged entries and replaces removed postings`() {
        val changed = "test:guide/documents/en_us/changed.md"
        val retained = "test:guide/documents/en_us/retained.md"
        val removed = "test:guide/documents/en_us/removed.md"
        val stable = resource(retained, "# Stable\n\nresearchcommon telescope")
        val workspace = GuideWorkspace(GuideCompiler(emptyMap()))
        val first = workspace.reload(listOf(stable, resource(changed, "# Changed\n\nresearchcommon torus"),
            resource(removed, "# Removed\n\nresearchcommon nebula")), "en_us").library
        val next = workspace.reload(listOf(stable, resource(changed, "# Changed\n\nresearchcommon plasma")), "en_us").library
        val id = GuideId("test", "retained")
        assertSame(first.searchEntries().first { it.id == id }, next.searchEntries().first { it.id == id })
        assertTrue(next.searchExact("torus").isEmpty())
        assertTrue(next.searchExact("nebula").isEmpty())
        assertEquals(2, next.searchExact("researchcommon").size)
        assertEquals(GuideId("test", "changed"), next.searchExact("plasma").single().id)
        assertEquals(GuideId("test", "changed"), first.searchExact("torus").single().id)
    }

    @Test fun `search scopes exact and corrected matches before taking the requested limit`() {
        val compiler = GuideCompiler(emptyMap())
        val accepted = GuideId("test", "zz_selected")
        val ids = (1..35).map { GuideId("test", "other_$it") } + accepted
        val library = GuideLibrary(ids.associateWith { id -> compiler.compile(id, "# Plasma\n\nResearch telescope.") })
        assertEquals(30, library.searchExact("plasma").size)
        assertFalse(library.searchExact("plasma").any { it.id == accepted })
        assertEquals(accepted, library.searchExact("plasma", 1, setOf(accepted)).single().id)
        assertEquals(accepted, library.searchScoped("plamsa", 1, setOf(accepted)).single().id)
        assertEquals(ids.toSet(), library.searchExactDocuments("telescope"))
        assertTrue(library.searchExact("plasma", 1, emptySet()).isEmpty())
    }

    @Test fun `public search distinguishes archive numbers aliases pinyin and body references`() {
        val compiler = GuideCompiler(emptyMap())
        val article = GuideId("test", "archive")
        val reference = GuideId("test", "reference")
        val restricted = GuideId("test", "restricted")
        val department = GuideId("test", "research")
        val owner = compiler.compile(article, "# 铁锭\n\nMaterial specification").copy(metadata = mapOf(
            "archive" to "TST-005", "aliases" to listOf("Foundry ingot", "RI"), "department" to department.toString()))
        val mention = compiler.compile(reference, "# Reference\n\nTST-005, Foundry ingot and comparison measurements")
        val concealed = compiler.compile(restricted, "# 铁锭\n\nTST-005").copy(metadata =
            owner.metadata + ("classification" to "restricted"))
        val library = GuideLibrary(listOf(owner, mention, concealed).associateBy(GuideDocument::id))

        assertEquals(article, library.searchPublic("ＴＳＴ－００５", 1).hits.single().id)
        assertEquals(article, library.searchPublic("Foundry ingot", 1).hits.single().id)
        assertEquals(article, library.searchPublic("tieding", 1).hits.single().id)
        val scoped = library.searchPublic("tst-005", 1, setOf(reference))
        assertEquals(reference, scoped.hits.single().id)
        assertEquals(setOf(article, reference), scoped.matchingDocuments)
        assertTrue(library.searchPublic("tieding", 1, setOf(restricted)).hits.isEmpty())
        assertEquals(article, library.searchPublic("alt-0001", 1, registeredNumberMatch =
            GuideDestination(article)).hits.single().id)
        assertTrue(library.searchPublic("alt-0002", 1, registeredNumberMatch = GuideDestination(restricted)).hits.isEmpty())
        assertEquals(listOf(article), library.documentsForDepartment(department).map(GuideDocument::id))
    }

    @Test fun `bindings share IDs across media and appear in inspector with reusable source provenance`() {
        val main = GuideId.parse("test:main")
        val annotation = GuideId.parse("test:terms/joint")
        val svgId = GuideId.parse("test:guide/shared/joints.svg")
        val svg = resource(svgId.toString(), """
            <svg xmlns="http://www.w3.org/2000/svg">
              <circle id="joint" cx="30" cy="25" r="10"/>
            </svg>
        """)
        val compiler = GuideCompiler(emptyMap())
        val document = resource("test:guide/documents/en_us/main.json", """
            {"schemaVersion":1,"annotations":{"$annotation":{"summary":"Joint","targets":[
               "svg:$svgId#joint","model:test:machine#ring-1/socket","flow:test:main/assembly#joint"]}},
             "content":[{"type":"heading","id":"overview","text":"Overview"},
              {"type":"paragraph","children":[{"type":"text","text":"Joint","annotations":["$annotation"]}]}]}
        """)
        val workspace = GuideWorkspace(compiler)
        val build = workspace.reload(listOf(document, svg), "en_us")
        val target = SemanticObjectRef(ResourceReference.Type.SVG, svgId, "joint")
        assertTrue(build.diagnostics.isEmpty(), build.diagnostics.toString())
        assertEquals(setOf(main), build.rebuilt)
        assertTrue(svgId in build.dependencies.getValue(main))
        assertEquals(annotation, build.library.annotationsFor(target).single().id)
        assertEquals(3, build.library.annotationDetails(annotation)?.targets?.size)
        assertEquals(GuideDestination(main, "overview"),
            build.library.backlinks(SemanticObjectRef(ResourceReference.Type.ANNOTATION, annotation)).single().source)
        assertTrue(GuideInspection.inspect(build, compiler, main.toString(), GuideInspection.View.IR)
            .any { it.contains("/content/1/children/0") })
        assertTrue(GuideInspection.inspect(build, compiler, main.toString(), GuideInspection.View.SOURCES)
            .any { it.contains(svgId.toString()) })
        val missing = workspace.reload(listOf(document), "en_us")
        assertEquals(setOf(main), missing.rebuilt)
        assertTrue(missing.diagnostics.any { it.resolution?.code == "missing-resource" })
    }

    @Test fun `UGB preserves foreign component origins and embedded UUK markup`() {
        val main = GuideId.parse("test:main")
        val compiler = GuideCompiler(mapOf(GuideId.parse("uge:rich") to GuideComponent(true,
            mapOf("value" to GuideParameter(GuideValue.Text::class.java, required = true)))))
        val root = resource("test:guide/documents/en_us/main.md", """
            # Main

            :::uge:include {src="/shared/chapter.md"}
            :::
        """)
        val chapter = resource("test:guide/shared/chapter.md", "This is @rich[portable text].")
        val doc = GuideWorkspace(compiler).reload(listOf(root, chapter), "en_us").library.documents.getValue(main)
        val bytes = ByteArrayOutputStream().also { GuideBinary.write(doc, it) }.toByteArray()
        assertEquals(2.toByte(), bytes[3])
        val packed = GuideResource(GuideId.parse("test:guide/documents/en_us/main.ugb"), "compiled", bytes)
        val replay = GuideWorkspace(compiler).reload(listOf(packed), "en_us").library.documents.getValue(main)
        val rich = replay.body.flatMap { it.children }.single { it.component?.path == "rich" }
        assertNotNull(rich.embeddedText)
        assertEquals(chapter.origin, rich.origin)
    }

    @Test fun `third party registers a namespaced annotation style`() {
        val id = GuideId.parse("test:maintenance")
        val type = GuideAnnotationTypes.Type(0x45c3d1, italic = true)
        GuideAnnotationTypes.register(id, type)
        assertEquals(type, GuideAnnotationTypes.find(id.toString()))
        assertThrows(IllegalArgumentException::class.java) { GuideAnnotationTypes.register(id, type) }
    }

    @Test fun `inspector reports JSON schema and resolves an explicit pointer`() {
        val root = GuideId.parse("test:main")
        val schema = GuideResource(GuideId.parse("gt_shanhai:guide/schemas/knowledge_document.schema.json"), "fixture",
            requireNotNull(javaClass.getResourceAsStream("/assets/gt_shanhai/guide/schemas/knowledge_document.schema.json"))
                .use { it.readAllBytes() })
        val compiler = GuideCompiler(GuideComponents.standard())
        val valid = resource("test:guide/documents/en_us/main.json",
            """{"schemaVersion":1,"title":"Main","content":[{"type":"paragraph","text":"hello"}]}""")
        val invalid = resource(valid.id.toString(),
            """{"schemaVersion":1,"title":"Main","tags":[2],"content":[{"type":"paragraph","text":"hello"}]}""")
        val workspace = GuideWorkspace(compiler)
        val first = workspace.reload(listOf(schema, valid), "en_us")
        val result = GuideInspection.inspect(first, compiler, "$root#/content/0/text", GuideInspection.View.AST)
        assertTrue(result.first().startsWith("JSON Schema ✓"), result.toString())
        assertEquals("\"hello\"", result.last())
        val second = workspace.reload(listOf(schema, invalid), "en_us")
        assertTrue(GuideInspection.inspect(second, compiler, root.toString(), GuideInspection.View.AST)
            .any { it.startsWith("JSON Schema ✗") && it.contains("/tags/0") })
    }

    @Test fun `footnote numbering and structured citation metadata share compiled guide links`() {
        val root = GuideId.parse("test:main")
        val compiler = GuideCompiler(GuideComponents.standard())
        val guide = resource("test:guide/documents/en_us/main.md", """
            ---
            title: Field guide
            annotations:
              test:citations/field:
                summary: Revision used by the installation.
                citation:
                  author: Engineering
                  title: Field specification
                  year: 2026
                  locator: Page 4
            ---
            # Operation {#operation}

            See @cite[Field specification;test:citations/field] and the footnote.[^work]

            [^work]: Stop the machine before adjustment.
        """)
        val build = GuideWorkspace(compiler).reload(listOf(guide), "en_us")
        assertTrue(build.diagnostics.isEmpty(), build.diagnostics.toString())
        val id = GuideId.parse("test:citations/field")
        assertEquals("Page 4", build.library.annotationDetails(id)?.citation?.locator)
        assertTrue(build.library.annotation(id).orEmpty().contains("Engineering · Field specification · 2026"))
        assertTrue(build.library.documents.getValue(root).hasAnchor("footnote-work"))
        assertEquals(GuideDestination(root, "operation"),
            build.library.backlinks(SemanticObjectRef(ResourceReference.Type.ANNOTATION, id)).single().source)
    }
}
