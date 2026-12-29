package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.google.gson.JsonParser
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class HelioliftSkyPreferencesTest {
    @Test fun eachPageAcceptsAllStylesAndAutoResolvesToItsOriginalScene() {
        val defaults = HelioliftSkyPreferences()
        assertEquals(mapOf("auto" to -1, "clouds" to 0, "arcs" to 1, "grid" to 2, "bands" to 3, "limb" to 4,
            "flux" to 5, "shell" to 6, "focus" to 7, "wind" to 8),
            SkyStyle.entries.associate { it.key to it.id })
        assertFalse(defaults.reducedMotion)
        for (page in StationPage.entries) {
            assertEquals(SkyStyle.AUTO, defaults.style(page))
            assertEquals(page.sky, SkyStyle.AUTO.resolve(page).id)
            for (choice in SkyStyle.entries) {
                val preview = defaults.withStyle(page, choice)
                assertEquals(choice, preview.style(page))
                assertEquals(if (choice == SkyStyle.AUTO) page.sky else choice.id, preview.style(page).resolve(page).id)
                for (other in StationPage.entries - page) assertEquals(SkyStyle.AUTO, preview.style(other))
                assertEquals(defaults, preview.withStyle(page, SkyStyle.AUTO))
            }
        }
    }

    @Test fun previewStaysInMemoryAndOnlyAnExplicitSaveReplacesLocalChoices(@TempDir dir: Path) {
        val path = dir.resolve("client/heliolift_sky.json")
        val saved = HelioliftSkyPreferences.load(path)
        val draft = saved.withStyle(StationPage.SITE, SkyStyle.LIMB)
            .withStyle(StationPage.PATHS, SkyStyle.GRID)
            .withStyle(StationPage.PLAN, SkyStyle.BANDS)
            .withStyle(StationPage.STARS, SkyStyle.ARCS)
            .withStyle(StationPage.THEORY, SkyStyle.CLOUDS)
            .copy(reducedMotion = true)
        assertEquals(HelioliftSkyPreferences(), saved)
        assertTrue(Files.notExists(path.parent))
        assertTrue(draft.save(path))
        assertEquals(draft, HelioliftSkyPreferences.load(path))
        val root = JsonParser.parseString(Files.readString(path)).asJsonObject
        assertTrue(root["reducedMotion"].asBoolean)
        assertEquals(mapOf("site" to "limb", "paths" to "grid", "plan" to "bands", "stars" to "arcs", "theory" to "clouds"),
            root.getAsJsonObject("pages").entrySet().associate { it.key to it.value.asString })

        val next = draft.withStyle(StationPage.PLAN, SkyStyle.AUTO)
            .withStyle(StationPage.SITE, SkyStyle.FLUX)
            .withStyle(StationPage.PATHS, SkyStyle.FOCUS)
            .withStyle(StationPage.STARS, SkyStyle.SHELL)
            .withStyle(StationPage.THEORY, SkyStyle.WIND)
            .copy(reducedMotion = false)
        assertEquals(draft, HelioliftSkyPreferences.load(path))
        assertTrue(next.save(path))
        assertEquals(next, HelioliftSkyPreferences.load(path))
        assertEquals(listOf(path), Files.list(path.parent).use { it.toList() })
    }

    @Test fun unknownOrMalformedFieldsOnlyAffectTheirOwnChoice(@TempDir dir: Path) {
        val path = dir.resolve("prefs.json")
        Files.writeString(path, """{"pages":{"site":"future","paths":"bands","plan":["arcs"],"stars":1,
            "theory":null,"future":"grid"},"reducedMotion":"true"}""")
        assertEquals(HelioliftSkyPreferences().withStyle(StationPage.PATHS, SkyStyle.BANDS),
            HelioliftSkyPreferences.load(path))
        Files.writeString(path, """{"pages":false,"reducedMotion":true}""")
        assertEquals(HelioliftSkyPreferences(reducedMotion = true), HelioliftSkyPreferences.load(path))
    }

    @Test fun malformedOrOversizedInputDoesNotRewriteTheSource(@TempDir dir: Path) {
        val path = dir.resolve("prefs.json")
        for (bytes in listOf(
            "{".toByteArray(), "null".toByteArray(), "[]".toByteArray(),
            "{\"reducedMotion\":true,\"x\":\"".toByteArray() + byteArrayOf(-1) + "\"}".toByteArray(),
            ("""{"reducedMotion":true}""" + " ".repeat(8192)).toByteArray()
        )) {
            Files.write(path, bytes)
            assertEquals(HelioliftSkyPreferences(), HelioliftSkyPreferences.load(path))
            assertArrayEquals(bytes, Files.readAllBytes(path))
        }
        val repaired = HelioliftSkyPreferences(reducedMotion = true)
        assertTrue(repaired.save(path))
        assertEquals(repaired, HelioliftSkyPreferences.load(path))
    }

    @Test fun unavailablePathDoesNotBreakPreviewOrReportSuccessfulPersistence(@TempDir dir: Path) {
        for (unavailable in listOf(null, dir)) {
            assertEquals(HelioliftSkyPreferences(), HelioliftSkyPreferences.load(unavailable))
            assertFalse(HelioliftSkyPreferences(reducedMotion = true).save(unavailable))
        }
        assertEquals(0L, Files.list(dir).use { it.count() })
    }

    @Test fun failedSavePreservesTheDraftAndCanBeRetried(@TempDir dir: Path) {
        val path = dir.resolve("client/prefs.json")
        val original = HelioliftSkyPreferences().withStyle(StationPage.THEORY, SkyStyle.ARCS)
        val draft = original.withStyle(StationPage.PLAN, SkyStyle.CLOUDS)
        assertTrue(original.save(path))
        val backup = Files.move(path.parent, dir.resolve("old"))
        Files.createFile(path.parent)
        assertFalse(draft.save(path))
        assertTrue(Files.isRegularFile(path.parent))
        assertEquals(original, HelioliftSkyPreferences.load(backup.resolve(path.fileName)))
        Files.move(path.parent, dir.resolve("blocker"))
        Files.move(backup, path.parent)
        assertTrue(draft.save(path))
        assertEquals(draft, HelioliftSkyPreferences.load(path))
        assertEquals(SkyStyle.ARCS, draft.style(StationPage.THEORY))
    }
}
