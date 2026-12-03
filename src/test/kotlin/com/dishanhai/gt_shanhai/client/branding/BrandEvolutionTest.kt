package com.dishanhai.gt_shanhai.client.branding

import com.dishanhai.gt_shanhai.api.pack.TextAssetBinary
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.google.gson.JsonParser
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import javax.xml.parsers.DocumentBuilderFactory

class BrandEvolutionTest {
    @Test fun `every sequence uses the same ordered film timeline`() {
        val starts = listOf(0f, 1500f, 4000f, 6500f, 8500f, 10500f, 12500f, 14500f)
        assertEquals((0..7).toList(), starts.map(BrandEvolution::act))
        assertEquals(0f, BrandEvolution.handoff(14500f))
        assertEquals(.5f, BrandEvolution.handoff(15250f))
        assertEquals(1f, BrandEvolution.handoff(16000f))
        assertEquals(16000f, BrandEvolution.duration)
        val durations = listOf(16000L, 6000L, 2600L, 260L, 250L)
        for ((index, preset) in BrandEvolution.Preset.entries.withIndex()) {
            BrandEvolution.clock(preset).use { clock ->
                clock.restart(250)
                assertEquals(durations[index], clock.durationMs())
                val first = clock.value()
                assertTrue(clock.sample(250 + clock.durationMs() / 2) > first)
                assertTrue(clock.sample(250 + clock.durationMs()) in 14500f..16000f)
            }
        }
    }

    @Test fun `formal geometry and archive paths agree with the registry`() {
        val prefix = "/assets/gt_shanhai/${BrandRegistry.FOLDER}"
        val parser = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        fun doc(name: String) = requireNotNull(javaClass.getResourceAsStream(prefix + name)).use(parser::parse)
        fun elements(name: String) = doc(name).getElementsByTagName("*").let { list ->
            List(list.length) { list.item(it) as org.w3c.dom.Element }
        }
        val group = elements("group/mark-ceremonial.svg")
        assertEquals(24, group.single { it.getAttribute("id") == "hope_sequence" }.getElementsByTagName("path").length)
        assertTrue(elements("group/mark-compact.svg").none { it.getAttribute("id") == "hope_sequence" })
        assertEquals(4, elements("star_harvester/mark.svg").count {
            it.getAttribute("id").startsWith("harvester_ring_")
        })
        val graph = BrandCollection.graph(BrandRegistry.GROUP)
        val guixu = graph.edges.filter { it.from.brand == BrandRegistry.GUIXU }
        assertEquals(setOf("guixu_kerr", "guixu_white", "guixu_dual"), guixu.map { it.to.brand.id }.toSet())
        assertTrue(graph.edges.none { it.to.brand.id == "aetherophasic_engine" })
        assertEquals(BrandRegistry.GROUP, BrandCollection.joint(BrandRegistry.GUIXU).core.brand)

        val translations = requireNotNull(javaClass.getResourceAsStream("/assets/gt_shanhai/text_binary/lang.bin"))
            .use { TextAssetBinary.read(it, TextAssetBinary.LANG) }
        for (locale in listOf("zh_cn", "zh_tw", "en_us")) {
            val language = JsonParser.parseString(translations.getValue("lang/$locale.json").toString(Charsets.UTF_8))
                .asJsonObject
            for (brand in BrandRegistry.all()) {
                assertTrue(language.has("gt_shanhai.brand.${brand.id}"), "$locale / ${brand.id}")
                for (asset in BrandRegistry.Asset.entries)
                    assertNotNull(javaClass.getResource("/assets/gt_shanhai/${brand.asset(asset).path}"))
            }
        }
    }
}
