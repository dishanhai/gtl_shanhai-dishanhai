package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.MillenniumSkies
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
        val cycle = MillenniumSkyCycle(Random(9))
        val styles = mutableListOf<Int>()
        val visits = List(300) { i ->
            val now = i * 2_000L
            cycle.enter(now)
            val selected = cycle.update(7, now, reduced = false, busy = false)
            assertEquals(2, cycle.previous)
            assertEquals(0f, cycle.transition)
            styles += cycle.style
            selected
        }
        assertEquals(setOf(0, 1, 3, 4, 5, 6, 8, 9, 10, 11), visits.toSet())
        assertTrue(visits.zipWithNext().none { it.first == it.second })
        assertEquals((0..4).toSet(), styles.toSet())
        assertTrue(styles.zipWithNext().none { it.first == it.second })
    }

    @Test
    fun existingFixedModesSurviveVisitsAndIgnoreAutomaticRequests() {
        val order = generateSequence(MillenniumSkies.AUTO) { MillenniumSkies.next(it) }.take(13).toList()
        assertEquals(listOf(7, 0, 1, 3, 4, 5, 6, 8, 9, 10, 11, 2, 7), order)
        val cycle = MillenniumSkyCycle(Random(21))
        for ((i, mode) in order.drop(1).dropLast(1).withIndex()) {
            val at = i * 100_000L
            cycle.enter(at)
            assertEquals(mode, cycle.update(mode, at, false, false))
            assertEquals(2, cycle.previous)
            assertEquals(if (mode == 2) 1f else 0f, cycle.transition)
            cycle.change(at + 3_000L, true)
            cycle.change(at + 8_000L, false)
            assertEquals(mode, cycle.update(mode, at + 90_000L, false, false))
            assertEquals(1f, cycle.transition)
            assertEquals(mode, cycle.previous)
        }
    }

    @Test
    fun forcedVisitDuringEntryWaitsForTheCurrentEffectAndCollapsesRapidClicks() {
        val cycle = MillenniumSkyCycle(Random(37))
        fun frame(now: Long, busy: Boolean = false) = cycle.update(7, now, false, busy)
        cycle.enter(100)
        val first = frame(100)
        val style = cycle.style
        repeat(6) { cycle.change(120L + it, true) }
        assertEquals(first, frame(500))
        assertEquals(.15625f, cycle.transition)
        assertEquals(first, frame(900))
        assertEquals(.5f, cycle.transition)
        assertEquals(style, cycle.style)
        assertEquals(first, frame(1_700, true))
        assertEquals(1f, cycle.transition)
        val second = frame(1_705)
        assertNotEquals(first, second)
        assertNotEquals(style, cycle.style)
        assertEquals(first, cycle.previous)
        assertEquals(0f, cycle.transition)
        assertEquals(second, frame(3_305))
        assertEquals(1f, cycle.transition)
        assertEquals(second, frame(8_100))
    }

    @Test
    fun pageCooldownAndStableDwellUseDifferentOriginsAndBusyDefersTheSwitch() {
        val cycle = MillenniumSkyCycle(Random(15))
        fun frame(now: Long, busy: Boolean = false) = cycle.update(7, now, false, busy)
        cycle.enter(0)
        val first = frame(0)
        cycle.change(7_999, false)
        assertEquals(first, frame(8_000))
        cycle.change(8_000, false)
        val second = frame(8_000)
        assertNotEquals(first, second)
        assertEquals(first, cycle.previous)
        assertEquals(second, frame(9_600))
        assertEquals(second, frame(54_599))
        assertEquals(second, frame(54_600, true))
        assertEquals(second, frame(56_000, true))
        assertNotEquals(second, frame(56_001))
        assertEquals(second, cycle.previous)
        assertEquals(0f, cycle.transition)
    }

    @Test
    fun explicitChangesCoalesceAndDarkParticipatesInBothDirections() {
        val cycle = MillenniumSkyCycle(Random(39))
        assertEquals(0, cycle.update(0, 0, false, false))
        assertEquals(0, cycle.update(1, 100, false, false))
        assertEquals(0, cycle.update(6, 900, false, false))
        assertEquals(2, cycle.update(2, 1_600, false, false))
        val darkStyle = cycle.style
        assertEquals(0, cycle.previous)
        assertEquals(0f, cycle.transition)
        assertEquals(2, cycle.update(2, 2_400, false, false))
        assertEquals(.5f, cycle.transition)
        assertNotEquals(0, cycle.update(7, 3_200, false, false))
        assertEquals(2, cycle.previous)
        assertNotEquals(darkStyle, cycle.style)
    }

    @Test
    fun reducedMotionSettlesImmediatelyAndDisablesOnlyTimedRotation() {
        val cycle = MillenniumSkyCycle(Random(67))
        val first = cycle.update(7, 0, false, false)
        val openingStyle = cycle.style
        assertEquals(first, cycle.update(7, 500, true, false))
        assertEquals(1f, cycle.transition)
        assertEquals(first, cycle.previous)
        assertEquals(first, cycle.update(7, 90_000, true, false))
        cycle.change(90_001, true)
        val second = cycle.update(7, 90_001, true, false)
        assertNotEquals(first, second)
        assertEquals(1f, cycle.transition)
        assertEquals(openingStyle, cycle.style)
        assertEquals(second, cycle.update(7, 140_000, true, false))
        assertEquals(second, cycle.update(7, 140_001, false, false))
        assertNotEquals(second, cycle.update(7, 185_000, false, false))
        assertNotEquals(openingStyle, cycle.style)
        assertEquals(0f, cycle.transition)
        assertEquals(2, cycle.update(2, 185_100, true, false))
        assertEquals(2, cycle.previous)
        assertEquals(1f, cycle.transition)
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
    fun allResearchNodesHaveAnIconInTheTerminalAtlas() {
        val dir = Path.of("src/main/resources/assets/gt_shanhai/editorial_icons")
        val strokes = Files.readAllLines(dir.resolve("strokes.txt")).map { it.substringBefore(' ') }.toSet()
        val names = MillenniumTech.nodes().map { "ultimate_terminal/" + techIcon(it.id()) }
        assertEquals(19, names.toSet().size)
        for (name in names) {
            assertTrue(name in strokes, name)
            assertTrue(Files.isRegularFile(dir.resolve("static/$name.svg")), name)
        }
    }

    @Test
    fun allKeysAndVerifiedUpgradesResolveToTheExistingVorbisSamples() {
        val sounds = MillenniumTechSounds
        assertNull(sounds.receiptCue("research", "g7"))
        for (branch in "gcs") {
            assertEquals(branch + "2", sounds.receiptCue("research", branch + "5"))
            assertEquals(branch + "4", sounds.receiptCue("resume", branch + "6"))
        }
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
