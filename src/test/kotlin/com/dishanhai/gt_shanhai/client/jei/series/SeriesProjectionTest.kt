package com.dishanhai.gt_shanhai.client.jei.series

import com.google.gson.JsonParser
import mezz.jei.common.util.ImmutableRect2i
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO

class SeriesProjectionTest {
    private val packCounts = mapOf(
        "matter_modules" to 17, "parallel_threads" to 11, "worldline_circuits" to 20,
        "worldline_materials" to 8, "gt_coins" to 22, "proxy_cores" to 18, "endings" to 5,
        "space_mining" to 6, "gravity" to 6, "taixu" to 6, "light_voyage" to 5
    )

    @Test
    fun `counts follow current matches while the visible total survives filtering`() {
        val slot = SeriesGridSource.SeriesSlot(SeriesRegistry.definitions.first())
        slot.update(sequenceOf("structure", "structure", "controller"), 3, false)
        assertEquals(3, slot.matched)
        assertEquals(mapOf("structure" to 2, "controller" to 1), slot.counts)
        slot.update(sequenceOf("structure"), 3, true)
        assertTrue(slot.searching)
        assertEquals(1, slot.matched)
        assertEquals(mapOf("structure" to 1), slot.counts)
        assertEquals(3, slot.total)
        slot.update(emptySequence(), 3, true)
        assertEquals(0, slot.matched)
        assertTrue(slot.counts.isEmpty())
        assertEquals(3, slot.total)
    }

    @Test
    fun `exact unwrap accepts names and registry ids but not partial searches`() {
        fun matches(query: String) = SeriesGridSource.exactQuery(query, "Stellar Core", "gt_shanhai:stellar_core")
        assertTrue(matches(" \"stellar core\" "))
        assertTrue(matches("GT_SHANHAI:stellar_core"))
        assertFalse(matches("stellar"))
        assertFalse(matches("@gt_shanhai"))
        assertFalse(matches(""))
        assertTrue(SeriesGridSource.exactQuery("dishanhai:wl_board_ulv", "世线胚芽板", "dishanhai:wl_board_ulv"))
        assertFalse(SeriesGridSource.exactQuery("世线", "世线胚芽板", "dishanhai:wl_board_ulv"))
    }

    @Test
    fun `inline exclusions use exactly the visible controls`() {
        val area = ImmutableRect2i(0, 0, 160, 140)
        val edge = setOf(ImmutableRect2i(0, 65, 32, 1))
        assertTrue(SeriesLayout.full(92, 108))
        assertFalse(SeriesLayout.full(91, 108))
        assertFalse(SeriesLayout.full(92, 107))
        assertEquals(66, SeriesLayout.header(true, true, true))
        assertEquals(21, SeriesLayout.header(false, true, true))
        assertEquals(32, SeriesLayout.inline(area, edge).x)
        assertEquals(0, SeriesLayout.inline(area, edge, search = false).x)
        assertEquals(0, SeriesLayout.inline(area, edge, tabs = false).x)
        assertEquals(32, SeriesLayout.inline(area, setOf(ImmutableRect2i(0, 118, 32, 2))).x)
    }

    @Test
    fun `folds at the first native position without moving shared ingredients`() {
        val native = listOf("fluid", "a beam", "shared", "b port", "a controller", "unclaimed", "b controller")
        val projection = SeriesGridSource.fold(native) {
            when {
                it.startsWith("a ") -> "series a"
                it.startsWith("b ") -> "series b"
                else -> null
            }
        }
        assertEquals(listOf("fluid", "series a", "shared", "series b", "unclaimed"), projection)
        assertEquals(listOf("shared", "a controller"), SeriesGridSource.fold(listOf("shared", "a controller")) { null })
        assertTrue(SeriesGridSource.fold(emptyList<String>()) { "unused" }.isEmpty())
    }

    @Test
    fun `drawer placement avoids exclusions and occupied bookmark margin`() {
        val main = ImmutableRect2i(360, 0, 240, 500)
        val withoutBookmarks = SeriesLayout.drawer(main, 230, 180, 126, 170, 600, 500, emptySet(), false)
        assertTrue(withoutBookmarks.x + withoutBookmarks.width < 230)
        val withBookmarks = SeriesLayout.drawer(main, 230, 180, 126, 170, 600, 500, emptySet(), true)
        assertTrue(withBookmarks.y + withBookmarks.height <= 180)
        val nearGrid = SeriesLayout.drawer(ImmutableRect2i(855, 4, 180, 500),
            420, 180, 176, 170, 1040, 560, emptySet(), true)
        assertEquals(851, nearGrid.x + nearGrid.width)
        val blocked = setOf(ImmutableRect2i(0, 0, 358, 500))
        assertTrue(SeriesLayout.drawer(main, 230, 180, 126, 170, 600, 500, blocked, true).isEmpty)
        val inline = SeriesLayout.inline(main, setOf(ImmutableRect2i(360, 0, 100, 48)))
        assertEquals(460, inline.x)
        assertTrue(SeriesLayout.inline(ImmutableRect2i(0, 0, 31, 24), emptySet()).isEmpty)
    }

    @Test
    fun `dedicated engineering blocks appear once and shared items retain both owners`() {
        val names = Files.newBufferedReader(Path.of("src/main/resources/assets/gt_shanhai/lang/en_us.json")).use {
            JsonParser.parseReader(it).asJsonObject.keySet()
        }
        val definitions = SeriesRegistry.definitions
        val exclusive = definitions.flatMap { series -> series.categories.flatMap { it.items.orEmpty() + it.optional.orEmpty() } }
        assertEquals(exclusive.distinct(), exclusive)
        val harvester = definitions.single { it.id == "gtsh:star_harvester" }
        assertEquals("star_lifter", harvester.source)
        assertEquals(listOf("gt_shanhai:star_lifter_miniature"), harvester.categories.single { it.id == "model" }.items)
        val primordial = definitions.single { it.id == "gtsh:primordial" }.categories
        assertEquals(listOf("gt_shanhai:primordial_coin_forge"), primordial.flatMap { it.optional.orEmpty() })
        val industrial = names.filter { it.matches(Regex("block\\.gt_shanhai\\.primordial_[a-z_]+")) }
            .map { "gt_shanhai:" + it.substringAfterLast('.') }.toSet() + "gt_shanhai:taixu_smelting_furnace"
        assertEquals(industrial, primordial.flatMap { it.items.orEmpty() + it.optional.orEmpty() }.toSet())
        assertEquals(setOf("gt_shanhai:nyarlathoteps_echo", "gt_shanhai:nyarlathoteps_tentacle_preview",
            "gt_shanhai:nyarlathotep_echo_link_module"), definitions.single { it.id == "gtsh:nyarlathotep" }
            .categories.flatMap { it.items.orEmpty() }.toSet())
        for (family in listOf("millennium", "asteria")) {
            val expected = names.filter { it.matches(Regex("block\\.gt_shanhai\\.${family}(_[a-z_]+)?")) }
                .map { "gt_shanhai:" + it.substringAfterLast('.') }.toSet()
            val series = definitions.single { it.id == "gtsh:$family" }
            assertEquals(if (family == "millennium") 15 else 25, expected.size)
            val extra = if (family == "millennium") {
                assertTrue("item.gt_shanhai.millennium_miner_board" in names)
                assertEquals(listOf("gt_shanhai:millennium_miner_hatch", "gt_shanhai:millennium_miner_board"),
                    series.categories.single { it.id == "mining" }.items)
                setOf("gt_shanhai:millennium_miner_board")
            } else emptySet()
            assertEquals(expected + extra, series.categories.flatMap { it.items.orEmpty() }.toSet())
        }
        val structure = definitions.single { it.id == "gtsh:chaos_computation" }.categories.single { it.id == "structure" }
        assertTrue(structure.items.orEmpty().containsAll(listOf("gt_shanhai:chaos_service_ladder", "gt_shanhai:chaos_industrial_stairs")))
        val core = "gt_shanhai:stellar_abyss_resonance_core"
        assertFalse(core in exclusive)
        assertEquals(setOf("gtsh:star_harvester", "gtsh:guixu"),
            definitions.filter { series -> series.categories.any { core in it.shared.orEmpty() } }.map { it.id }.toSet())
    }

    @Test
    fun `pack series require only migrated items and keep script families separate`() {
        val assets = Path.of("src/main/resources/assets")
        fun models(path: String) = Files.newDirectoryStream(assets.resolve(path), "*.json").use { files ->
            files.map { "dishanhai:" + it.fileName.toString().removeSuffix(".json") }.toSet()
        }
        val categories = packCounts.keys.associateWith { key ->
            SeriesRegistry.definitions.single { it.id == "gtsh:$key" }.categories
        }
        val required = categories.mapValues { (_, groups) -> groups.flatMap { it.items.orEmpty() }.toSet() }
        val migrated = models("dishanhai/models/item")
        assertEquals(migrated, required.values.flatten().toSet())
        assertEquals(migrated.filter { it.endsWith("_coin") }.toSet(), required.getValue("gt_coins"))
        assertEquals(migrated.filter { it.startsWith("dishanhai:taixu_") }.toSet(), required.getValue("taixu"))
        assertEquals(6, required.getValue("gravity").size)
        val families = categories.mapValues { (key, groups) ->
            assertEquals(groups.size, groups.distinctBy { it.id }.size, key)
            assertTrue(groups.all { it.shared.isNullOrEmpty() }, key)
            val ids = required.getValue(key) + groups.flatMap { it.optional.orEmpty() }
            assertTrue(ids.all { it.startsWith("dishanhai:") }, key)
            assertEquals(packCounts.getValue(key), ids.size, key)
            ids
        }
        assertEquals(models("gt_shanhai/models/item/matter_module"), families.getValue("matter_modules"))
        assertEquals((1..6).flatMap { mk -> listOf("", "a", "b").map { "dishanhai:proxy_resonance_core_mk$mk$it" } }
            .toSet(), families.getValue("proxy_cores"))
        assertEquals((1..6).map { "dishanhai:space_elevator_miner_module_mk$it" }.toSet(), families.getValue("space_mining"))
        assertTrue((1..7).all { "dishanhai:thread_shard_$it" in families.getValue("parallel_threads") })
        val circuits = families.getValue("worldline_circuits")
        assertTrue((1..4).all { "dishanhai:wem_$it" in circuits })
        assertTrue("dishanhai:wl_board_ulv" in circuits && "dishanhai:wl_board_eternal" in circuits)
        val coins = families.getValue("gt_coins")
        val coinGroups = categories.getValue("gt_coins")
        assertEquals(listOf("copper", "cupronickel", "silver", "gold", "platinum").map { "dishanhai:${it}_coin" },
            coinGroups.single { it.id == "base_coins" }.items)
        assertEquals("dishanhai:osmium_coin", coinGroups.single { it.id == "advanced_coins" }.items?.first())
        assertTrue(coins.containsAll(listOf("dishanhai:neutronium_coin", "dishanhai:neutron_coin", "dishanhai:coin_secondary")))
        assertFalse("dishanhai:dog_coins" in coins || "dishanhai:stupid_coin" in coins)
        assertEquals(setOf("dishanhai:gate_and_bridg", "dishanhai:bridge_and_gate", "dishanhai:big_tear",
            "dishanhai:csj", "dishanhai:collapse_tear"), families.getValue("endings"))
    }

    @Test
    fun `every shipped series has translated labels and transparent native size artwork`() {
        val assets = Path.of("src/main/resources/assets/gt_shanhai")
        val ids = setOf("star_harvester", "guixu", "aetherphase", "chaos_computation", "millennium", "asteria",
            "primordial", "nyarlathotep") + packCounts.keys
        val manifest = Files.newBufferedReader(assets.resolve("jei/series/collections.json")).use {
            JsonParser.parseReader(it).asJsonObject.getAsJsonArray("series")
        }
        assertEquals(ids, manifest.map { it.asJsonObject.get("id").asString.substringAfter(':') }.toSet())
        val languages = listOf("en_us", "zh_cn", "zh_tw").map { name ->
            Files.newBufferedReader(assets.resolve("lang/$name.json")).use { JsonParser.parseReader(it).asJsonObject }
        }
        val core = "item.gt_shanhai.stellar_abyss_resonance_core"
        for (language in languages) {
            assertEquals(languages.first().get(core), language.get("$core.dossier.english"))
            for (label in listOf("total", "filtered", "left_open", "left_close", "right_menu", "toggle_key", "empty")) {
                assertTrue(language.has("gt_shanhai.jei.series.$label"), label)
            }
        }
        for (entry in manifest) {
            val definition = entry.asJsonObject
            val path = definition.get("id").asString.substringAfter(':')
            val key = "gt_shanhai.jei.series.$path"
            val categories = definition.getAsJsonArray("categories").map {
                "gt_shanhai.jei.series.category." + it.asJsonObject.get("id").asString
            }
            val keys = listOf(key, "$key.description", "$key.short", "$key.department") +
                definition.getAsJsonArray("aliases").map { it.asString } + categories
            assertTrue(definition.getAsJsonArray("aliases").size() > 0, path)
            for (language in languages) for (label in keys) {
                assertFalse(language.get(label)?.asString.isNullOrBlank(), label)
            }
            val textures = assets.resolve("textures/gui/jei/series")
            for ((file, size) in listOf("$path.png" to 16, "${path}_32.png" to 32,
                "themes/${definition.get("theme").asString}.png" to 64)) {
                val image = ImageIO.read(textures.resolve(file).toFile())
                assertEquals(size, image.width)
                assertEquals(size, image.height)
                val pixels = image.getRGB(0, 0, size, size, null, 0, size)
                assertTrue(pixels.any { it ushr 24 == 0 })
                assertTrue(pixels.any { it ushr 24 > 0 })
            }
        }
    }
}
