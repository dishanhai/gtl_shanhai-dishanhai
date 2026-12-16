package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech
import com.google.gson.JsonParser
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import kotlin.random.Random

class MillenniumTechMediaTest {
    @Test
    fun neverRepeatsTheLastBackgroundOrPicksTheOffSetting() {
        val random = Random(9)
        val visits = List(300) { MillenniumResearchSky.next(random) }
        assertEquals(setOf(0, 1, 3), visits.toSet())
        assertTrue(visits.zipWithNext().none { it.first == it.second })
    }

    @Test
    fun threeLocalesCoverEveryNodeAndKeepTheSamePlaceholders() {
        val dir = Path.of("src/main/resources/assets/gt_shanhai/lang")
        val parameters = Regex("""%[0-9]+[$][sdf]""")
        val prefix = "gt_shanhai.millennium.ui.research."
        val locales = listOf("zh_cn", "zh_tw", "en_us").map { lang ->
            val table = JsonParser.parseString(Files.readString(dir.resolve("$lang.json"))).asJsonObject
            val keys = table.keySet().filter { it.startsWith(prefix) }.toMutableSet()
            assertTrue(keys.isNotEmpty())
            keys.add("gt_shanhai.millennium.ui.work.research")
            keys.add("gt_shanhai.multiblock.millennium_stars.compute")
            for (grade in 1..6) {
                assertTrue(prefix + "stellar.name.$grade" in keys)
                assertTrue(prefix + "stellar.form.$grade" in keys)
                if (grade > 1) assertTrue(prefix + "stellar.flow.$grade" in keys)
            }
            for (device in 1..4) assertTrue(prefix + "stellar.device.$device" in keys)
            for (mode in listOf("off", "g", "c", "s")) assertTrue(prefix + "stellar.tone.$mode" in keys)
            for (key in listOf("current", "change", "hold", "tuning")) {
                val value = table[prefix + "stellar.$key"].asString
                assertEquals(listOf("%1\$s", "%2\$s"), parameters.findAll(value).map { it.value }.sorted().toList())
            }
            MillenniumTech.nodes().forEach { node ->
                assertTrue(prefix + "node." + node.id() in keys)
                assertTrue(prefix + "effect." + node.id() in keys)
                if (node.gate().isNotEmpty()) assertTrue(prefix + "gate." + node.gate() in keys)
            }
            keys.associateWith { key ->
                val value = table[key].asString
                assertFalse(value.isBlank(), "$lang / $key")
                parameters.findAll(value).map { it.value }.sorted().toList()
            }
        }
        assertEquals(locales.first(), locales[1])
        assertEquals(locales.first(), locales[2])
    }

    @Test
    fun eachKeyAndVerifiedUpgradeHasItsOwnVorbisSample() {
        val sounds = MillenniumTechSounds
        assertNull(sounds.receiptCue("research", "g5"))
        assertNull(sounds.receiptCue("tune", "x"))
        assertNull(sounds.receiptCue("bind", "g"))
        val cues = sounds.keys.toList() + MillenniumTech.nodes().map { sounds.receiptCue("research", it.id()) } +
            listOf("off", "g", "c", "s").map { sounds.receiptCue("tune", it) } + sounds.receiptCue("bind", "")
        val root = Path.of("src/main/resources/assets/gt_shanhai")
        val registry = JsonParser.parseString(Files.readString(root.resolve("sounds.json"))).asJsonObject
        val hashes = cues.map { cue ->
            val entry = registry.getAsJsonObject("millennium.tech.$cue").getAsJsonArray("sounds").single().asString
            assertEquals("gt_shanhai:millennium/tech/$cue", entry)
            val sample = Files.readAllBytes(root.resolve("sounds/millennium/tech/$cue.ogg"))
            assertEquals("OggS", String(sample, 0, 4, Charsets.US_ASCII))
            assertEquals("vorbis", String(sample, 29, 6, Charsets.US_ASCII))
            assertEquals(1, sample[39].toInt())
            MessageDigest.getInstance("SHA-256").digest(sample).toList()
        }
        assertEquals(27, hashes.distinct().size)
    }
}
