package com.dishanhai.uge

import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArchiveReadouts as Readouts
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuHostGeometry
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuVisionCoreMachine
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.io.path.invariantSeparatorsPathString

class GuixuArchiveIntegrationTest {
    private val assets = Path.of("src/main/resources/assets/gt_shanhai")

    @Test
    fun `catalog distinguishes manufacturer technical provider and related products`() {
        val archive = requireNotNull(EngineeringCatalog.archiveByNumber("itc-gx-005"))
        assertEquals("gt_shanhai:guixu_auxiliary", archive.document)
        assertTrue(archive in EngineeringCatalog.archivesMadeBy("UUHI"))
        assertTrue(archive in EngineeringCatalog.archivesUsingTechnology("imagination_technology"))
        assertTrue(EngineeringCatalog.archivesUsingTechnology("heavy_industries").isEmpty())

        val starLifter = requireNotNull(EngineeringCatalog.product(ResourceLocation("gt_shanhai:star_lifter")))
        val relations = EngineeringCatalog.productRelations(starLifter)
        assertEquals("UUHI", relations.manufacturer.code)
        assertEquals("STC", relations.series.code)
        assertEquals(relations.manufacturer, relations.seriesDivision)
        assertTrue(relations.related.any { it.item == "gt_shanhai:star_lifter_terminal" })
        assertFalse(relations.archives.any { it.project == "guixu" })
    }

    @Test
    fun `all localized archives and their indexed devices, recipes and vectors resolve`() {
        val resources = Files.walk(assets.resolve("guide")).use { paths ->
            paths.filter { Files.isRegularFile(it) && it.fileName.toString().substringAfterLast('.') in setOf("json", "md", "svg") }
                .map { GuideResource(GuideId("gt_shanhai", assets.relativize(it).invariantSeparatorsPathString),
                    "source", Files.readAllBytes(it)) }.toList()
        }
        val workspace = GuideWorkspace(GuideCompiler(GuideComponents.standard()))
        for (locale in listOf("zh_cn", "zh_tw", "en_us")) {
            val result = workspace.reload(resources, locale)
            val guixuDiagnostics = result.diagnostics.filter { it.origin?.resource?.path?.contains("guixu") == true }
            assertTrue(guixuDiagnostics.isEmpty(), guixuDiagnostics.joinToString("\n"))
            val docs = result.library.documents
            for (archive in EngineeringCatalog.archives().filter { it.project == "guixu" }) {
                val document = docs.getValue(GuideId.parse(archive.document))
                assertTrue(document.publiclyReadable)
                assertEquals(locale, document.origin!!.resource.path.split('/')[2])
                assertTrue(GuideId.parse(archive.vector) in result.resources)
                archive.subject?.let {
                    val entries = result.library.knowledge.candidates(listOf(ContextKey("item", GuideId.parse(it))))
                    assertTrue(entries.any { index -> index.destination.document == document.id }, "$locale: $it")
                }
                for (recipe in archive.recipes) {
                    val entries = result.library.knowledge.candidates(listOf(ContextKey("recipe", GuideId.parse(recipe))))
                    assertEquals("guixu_processes", entries.single().destination.document.path)
                }
            }
            val project = docs.getValue(GuideId("gt_shanhai", "guixu"))
            assertEquals(9, project.graphs.getValue("engineering_tree").nodes.size)
            val core = docs.getValue(GuideId("gt_shanhai", "guixu_vision_core"))
            assertTrue(core.body.any { it.component == GuideId("gt_shanhai", "structure-preview") })
        }
    }

    @Test
    fun `numeric readouts and live topology retain the full machine domain`() {
        assertEquals(24, Readouts.localSlots)
        assertEquals(16, Readouts.remoteSlots)
        assertEquals(40, Readouts.knowledgeValues.getValue("guixu.linked_slots"))
        assertEquals(41, Readouts.knowledgeValues.getValue("guixu.all_slots"))
        assertEquals(6, Readouts.baseYield)
        assertEquals(23, Readouts.matterYield)
        assertEquals(28, Readouts.knowledgeValues.getValue("guixu.full_field_yield"))
        assertEquals(48, Readouts.knowledgeValues.getValue("guixu.full_matrix_yield"))
        val graph = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(assets.resolve("guide/shared/blueprints/guixu_topology.svg").toFile())
        val groups = graph.getElementsByTagName("g")
        val ids = (0 until groups.length).mapNotNull { groups.item(it).attributes.getNamedItem("id")?.nodeValue }
        assertEquals((1..GuixuVisionCoreMachine.SNAP_SLOTS).map { "slot-$it" }, ids)
        assertEquals(GuixuHostGeometry.SLOT_COUNT, GuixuHostGeometry.slots().size)
    }
}

