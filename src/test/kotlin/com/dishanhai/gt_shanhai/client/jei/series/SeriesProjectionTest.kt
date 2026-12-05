package com.dishanhai.gt_shanhai.client.jei.series

import com.google.gson.JsonParser
import mezz.jei.common.util.ImmutableRect2i
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO

class SeriesProjectionTest {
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
    fun `every shipped series has translated labels and transparent native size artwork`() {
        val assets = Path.of("src/main/resources/assets/gt_shanhai")
        val ids = setOf("star_harvester", "guixu", "aetherphase", "chaos_computation")
        val manifest = Files.newBufferedReader(assets.resolve("jei/series/collections.json")).use {
            JsonParser.parseReader(it).asJsonObject.getAsJsonArray("series")
        }
        assertEquals(ids, manifest.map { it.asJsonObject.get("id").asString.substringAfter(':') }.toSet())
        val languages = listOf("en_us", "zh_cn", "zh_tw").map { name ->
            Files.newBufferedReader(assets.resolve("lang/$name.json")).use { JsonParser.parseReader(it).asJsonObject }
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
            for (language in languages) assertTrue(keys.all(language::has))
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
