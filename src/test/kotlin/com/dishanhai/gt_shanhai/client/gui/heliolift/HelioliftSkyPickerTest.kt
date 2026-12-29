package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.SkyStyle.*
import com.dishanhai.gt_shanhai.client.gui.heliolift.StationPage.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class HelioliftSkyPickerTest {
    @Test fun previewDistinguishesPinnedAndAutomaticChoicesWithoutWriting(@TempDir dir: Path) {
        val path = dir.resolve("client/heliolift_sky.json")
        val picker = HelioliftSkyPicker(HelioliftSkyPreferences.load(path))
        picker.open(false)
        picker.preview(SITE, CLOUDS)
        assertTrue(picker.dirty)
        assertEquals(AUTO, picker.saved.style(SITE))
        assertEquals(CLOUDS, picker.saved.style(SITE).resolve(SITE))
        assertEquals(CLOUDS, picker.draft.style(SITE))
        picker.preview(PLAN, LIMB)
        picker.preview(SITE, AUTO)
        assertEquals(AUTO, picker.draft.style(SITE))
        assertEquals(LIMB, picker.draft.style(PLAN))
        picker.preview(PLAN, AUTO)
        assertFalse(picker.dirty)
        picker.toggleMotion(false)
        picker.preview(STARS, GRID)
        picker.cancel()
        assertEquals(HelioliftSkyPreferences(), picker.draft)
        assertFalse(picker.editing || picker.dirty || picker.restoreInspector)
        assertTrue(Files.notExists(path.parent))
    }

    @Test fun failedSaveCanRetryTheWholeDraftAndCancelReturnsToTheLastCommit(@TempDir dir: Path) {
        val path = dir.resolve("prefs.json")
        val initial = HelioliftSkyPreferences().withStyle(PATHS, GRID)
        assertTrue(initial.save(path))
        val before = Files.readAllBytes(path)
        val picker = HelioliftSkyPicker(HelioliftSkyPreferences.load(path))
        picker.open(false)
        picker.preview(PATHS, AUTO)
        picker.preview(THEORY, BANDS)
        picker.preview(PLAN, GRID)
        picker.toggleMotion(false)
        val draft = picker.draft
        assertFalse(picker.save { it.save(dir) })
        assertTrue(picker.failed && picker.editing && picker.dirty)
        assertEquals(initial, picker.saved)
        assertEquals(draft, picker.draft)
        assertArrayEquals(before, Files.readAllBytes(path))
        assertTrue(picker.save { it.save(path) })
        assertFalse(picker.failed || picker.editing || picker.dirty || picker.restoreInspector)
        assertEquals(draft, picker.saved)
        assertEquals(draft, HelioliftSkyPreferences.load(path))

        picker.open(true)
        picker.preview(STARS, CLOUDS)
        assertFalse(picker.save { false })
        picker.cancel()
        assertTrue(picker.restoreInspector)
        assertFalse(picker.failed || picker.editing || picker.dirty)
        assertEquals(draft, picker.draft)
        assertEquals(draft, HelioliftSkyPreferences.load(path))
    }

    @Test fun closedPickerIgnoresInputAndOpeningTwicePreservesTheInitialInspectorPosition() {
        val initial = HelioliftSkyPreferences()
        val picker = HelioliftSkyPicker(initial)
        for (inspecting in listOf(false, true)) {
            picker.preview(SITE, GRID)
            picker.cycle(PATHS, -1)
            picker.toggleMotion(false)
            assertFalse(picker.save { error("The closed picker cannot write preferences") })
            assertEquals(initial, picker.draft)
            picker.open(inspecting)
            picker.preview(PLAN, LIMB)
            picker.open(!inspecting)
            assertEquals(LIMB, picker.draft.style(PLAN))
            picker.cancel()
            assertEquals(inspecting, picker.restoreInspector)
        }
    }

    @Test fun globalReducedMotionForcesAStillPreviewWithoutOverwritingTheLocalChoice() {
        val picker = HelioliftSkyPicker(HelioliftSkyPreferences())
        picker.open(true)
        for (local in listOf(false, true)) {
            assertEquals(local, picker.quiet(false))
            assertTrue(picker.quiet(true))
            picker.toggleMotion(true)
            assertEquals(local, picker.draft.reducedMotion)
            picker.toggleMotion(false)
        }
        assertFalse(picker.dirty)
    }

    @Test fun cyclingWrapsInBothDirectionsWithoutEditingOtherPages() {
        val picker = HelioliftSkyPicker(HelioliftSkyPreferences())
        picker.open(true)
        for (page in StationPage.entries) {
            val order = listOf(CLOUDS, ARCS, GRID, BANDS, LIMB, FLUX, SHELL, FOCUS, WIND)
            for (step in listOf(-1, 1)) {
                for (choice in (if (step < 0) order.reversed() else order) + AUTO) {
                    picker.cycle(page, step)
                    assertEquals(HelioliftSkyPreferences().withStyle(page, choice), picker.draft)
                }
            }
        }
        assertFalse(picker.dirty)
    }

    @Test fun allStylesAndActionsFitBetweenTheHeaderAndTheBottomOfEitherInspector() {
        val widths = listOf(320, 351, 352, 435, 436, 480, 559, 560, 700, 923, 924, 960, 1920, 3440, 3840)
        val heights = listOf(174, 180, 184, 185, 186, 204, 205, 210, 222, 223, 240, 259, 260, 270, 305, 306, 333, 334, 501, 540, 551, 552, 1080, 2160)
        for (w in widths) for (h in heights) {
            val d = HelioliftDesk(w, h)
            val p = SkyPickerLayout(d)
            val size = "$w × $h"
            assertTrue(d.left > d.split && d.right <= w, size)
            assertTrue(d.skyTop >= 0 && p.top >= d.skyTop + d.u(16), size)
            assertTrue(p.column >= d.u(72) && p.rowH >= d.u(12) && p.actionH >= d.u(15), size)
            for (i in SkyStyle.entries.indices) {
                assertTrue(d.left + p.x(i) >= d.left && d.left + p.x(i) + p.column <= d.right, size)
                assertTrue(p.y(i) >= p.top && p.y(i) + p.rowH < p.noteY, size)
                if (i % 2 == 1) {
                    assertEquals(p.y(i - 1), p.y(i), size)
                    assertTrue(p.x(i - 1) + p.column < p.x(i), size)
                }
                if (i >= 2) assertTrue(p.y(i - 2) + p.rowH < p.y(i), size)
            }
            val end = p.noteY + d.u(9) + (if (p.showHint) d.u(13) else 0)
            assertTrue(end < p.motionY && p.motionY + p.actionH < p.actionY, size)
            assertTrue(p.actionY + p.actionH <= d.skyBottom && d.skyBottom <= h, size)
        }
        assertFalse(SkyPickerLayout(HelioliftDesk(320, 174)).showHint)
        assertTrue(SkyPickerLayout(HelioliftDesk(960, 540)).showHint)
    }

    @Test fun theInspectorTranslatesWithoutReflowingOrCoveringTheModelArea() {
        for ((w, h) in listOf(320 to 174, 320 to 240, 480 to 270, 960 to 540, 1920 to 1080)) {
            val d = HelioliftDesk(w, h)
            val open = SkyPickerLayout(d)
            for (step in 0..20) {
                d.positionInspector(step / 20f)
                val moving = SkyPickerLayout(d)
                assertEquals(open.column, moving.column)
                assertEquals(open.rowH, moving.rowH)
                assertEquals(open.motionY, moving.motionY)
                for (i in SkyStyle.entries.indices) {
                    // The floating inspector has a transparent gutter between the camera and glass.
                    assertEquals(d.split + d.gap + d.pad + open.x(i), d.left + moving.x(i))
                    assertTrue(d.left + moving.x(i) >= d.paneX + d.pad)
                    assertTrue(d.left + moving.x(i) + moving.column <= d.paneX + d.paneWidth - d.pad)
                    assertEquals(open.y(i), moving.y(i))
                    assertFalse(d.inScene(d.left + moving.x(i) + .5, moving.y(i) + .5))
                }
            }
        }
    }
}
