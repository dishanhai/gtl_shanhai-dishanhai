package com.dishanhai.gt_shanhai.client.holo;

import static com.dishanhai.gt_shanhai.client.holo.ShanhaiHoloMenuPanel.*;
import static com.dishanhai.gt_shanhai.client.holo.ShanhaiHoloMenuTuning.BLOCKS_PER_BU;
import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.function.IntPredicate;

import org.junit.jupiter.api.Test;

final class ShanhaiHoloPrismTest {
    @Test
    void noHiddenPanelHitsAndNoGapsInsideControlsAtEveryDistance() {
        int saved = advPage();
        try {
            for (int page = 0; page < advPageCount(); page++) {
                setAdvPage(page);
                for (int mode : new int[]{MODE_COMMAND, MODE_SETTINGS, MODE_ADVANCED}) {
                    for (int i = 4; i <= 40; i++) {
                        float d = i / 5f;
                        var rows = ShanhaiHoloMenuLayout.panelRows(d, mode, visibleRowCount(mode));
                        double priorBottom = Double.POSITIVE_INFINITY;
                        for (var b : rows) {
                            assertEquals(rowVisible(mode, b.index()), b.scale() > 0);
                            if (b.scale() == 0) continue;
                            double unit = b.scale() * BLOCKS_PER_BU;
                            double top = b.y() + b.heightBu() * .5 * unit;
                            assertTrue(priorBottom - top > 0, "overlap");
                            priorBottom = b.y() - b.heightBu() * .5 * unit;
                            for (int cell = 0; cell < CELLS; cell++) {
                                double x = (cellLeftBu(cell) + CELL_W_BU * .5) * unit;
                                for (float offset : new float[]{-.49f, 0, .49f}) {
                                    double y = b.y() + offset * b.heightBu() * unit;
                                    var hit = ShanhaiHoloMenuHitTest.raycastRows(rows, 0, 0, 0, 0,
                                            0, .1, d, x, y - .1, -d);
                                    assertNotNull(hit);
                                    assertEquals(b.index(), hit.index());
                                    assertEquals(cell, cellOf(hit.localX()));
                                }
                            }
                        }
                    }
                }
            }
        } finally {
            setAdvPage(saved);
        }
    }

    @Test
    void lastPageCompactsFooterButKeepsItsActionAndSettingsCacheSeparate() {
        var settings = ShanhaiHoloMenuLayout.panelRows(2.8f, MODE_SETTINGS, 5);
        var shortPage = ShanhaiHoloMenuLayout.panelRows(2.8f, MODE_ADVANCED, 4);
        assertEquals(0, shortPage[3].scale());
        assertEquals(ADV_NAV_ROW, shortPage[4].index());
        assertEquals(-shortPage[0].y(), shortPage[4].y());
        assertEquals(shortPage[0].y() - shortPage[1].y(), shortPage[2].y() - shortPage[4].y(), 1e-5);
        assertTrue(settings[3].scale() > 0);
        var command = ShanhaiHoloMenuLayout.panelRows(2.8f, MODE_COMMAND, 2);
        assertTrue(command[COMMAND_INPUT_ROW].heightBu() > 4 * command[COMMAND_BACK_ROW].heightBu());
        assertSame(command, ShanhaiHoloMenuLayout.panelRows(2.8f, MODE_COMMAND, 2));
        assertEquals(settings[3], ShanhaiHoloMenuLayout.panelRows(2.8f)[3]);
    }

    @Test
    void reviewNeverDropsInteriorCharactersOrSplitsUnicode() {
        for (String raw : new String[]{"", "/time query day", "a".repeat(31) + "🌠" + "  后半 ",
                "木".repeat(255) + "末", "0123456789abcdef".repeat(16)}) {
            var lines = ShanhaiHoloCommandScreen.reviewLines(raw);
            assertTrue(lines.length <= 8);
            assertEquals(raw, String.join("", lines));
            for (String s : lines) {
                assertTrue(StandardCharsets.UTF_8.newEncoder().canEncode(s));
                assertTrue(s.codePointCount(0, s.length()) <= 32);
            }
        }
    }

    @Test
    void fallbackKeysDoNotConflictAndVisitInteractiveCellsExactlyOnce() {
        int[] first = ShanhaiHoloMenuInput.choosePair(k -> true);
        assertNotNull(first);
        int[] second = ShanhaiHoloMenuInput.choosePair(k -> k != first[1]);
        assertNotNull(second);
        assertNotEquals(first[0], second[0]);
        assertNotEquals(first[1], second[1]);
        // Client pack binds Home, Page Up, the brackets and keypad 4. Both Ins/Del remain free.
        assertArrayEquals(new int[]{260, 261}, ShanhaiHoloMenuInput.choosePair(k -> k == 260 || k == 261));
        assertNull(ShanhaiHoloMenuInput.choosePair(k -> false));
        assertEquals(4, ShanhaiHoloMenuInput.cycle(MODE_COMMAND, 8, 1, k -> true));
        assertEquals(8, ShanhaiHoloMenuInput.cycle(MODE_COMMAND, 4, -1, k -> true));
        assertEquals(-1, ShanhaiHoloMenuInput.cycle(MODE_COMMAND, -1, 1, k -> false));
        IntPredicate usable = id -> ShanhaiHoloMenuInput.actionEnabled(MODE_SETTINGS, id / CELLS, id % CELLS);
        int cursor = -1;
        for (int expected : new int[]{1, 3, 5, 6, 7, 8, 9, 10, 11, 12, 16, 1}) {
            cursor = ShanhaiHoloMenuInput.cycle(MODE_SETTINGS, cursor, 1, usable);
            assertEquals(expected, cursor);
        }
    }

    @Test
    void lightMotionDoesNotRearmOnRedrawOrPersistAcrossPages() {
        ShanhaiHoloMenuAnim.resetScene();
        try {
            ShanhaiHoloMenuAnim.accents(MODE_ADVANCED, 0, 7, 0);
            ShanhaiHoloMenuAnim.press(7, 0);
            assertEquals(1f, ShanhaiHoloMenuAnim.pulseAt(7, 0, false));
            assertEquals(0f, ShanhaiHoloMenuAnim.pulseAt(7, 0, true));
            assertEquals(0f, ShanhaiHoloMenuAnim.focusAt(0, false));
            assertEquals(1f, ShanhaiHoloMenuAnim.sweepAt(0, true));
            ShanhaiHoloMenuAnim.accents(MODE_ADVANCED, 0, 7, 150_000_000);
            assertEquals(1f, ShanhaiHoloMenuAnim.focusAt(150_000_000, false));
            assertTrue(ShanhaiHoloMenuAnim.sweepAt(150_000_000, false) > .5f);
            ShanhaiHoloMenuAnim.accents(MODE_ADVANCED, 1, 7, 150_000_000);
            assertEquals(0f, ShanhaiHoloMenuAnim.sweepAt(150_000_000, false));
            assertEquals(0f, ShanhaiHoloMenuAnim.pulseAt(7, 150_000_000, false));
        } finally {
            ShanhaiHoloMenuAnim.resetScene();
        }
    }

    @Test
    void minimumWindowReservesThePlayerHudAndUsesTheDrawnSurfaceForPicking() {
        int saved = advPage();
        try {
            setAdvPage(3);
            for (int i = 4; i <= 40; i++) {
                float d = i / 5f;
                var ring = ShanhaiHoloMenuLayout.ringAll(d);
                assertSame(ring, ShanhaiHoloMenuLayout.fit(ring, d, 320, 240));
                for (var source : new ShanhaiHoloMenuLayout.Board[][]{
                        ShanhaiHoloMenuLayout.boardsOf("row", d), ShanhaiHoloMenuLayout.boardsOf("column", d),
                        ShanhaiHoloMenuLayout.panelRows(d), ShanhaiHoloMenuLayout.panelRows(d, MODE_COMMAND, 2),
                        ShanhaiHoloMenuLayout.panelRows(d, MODE_ADVANCED, 4)}) {
                    var rows = ShanhaiHoloMenuLayout.fit(source, d, 320, 240);
                    assertSame(rows, ShanhaiHoloMenuLayout.fit(source, d, 320, 240));
                    assertSame(source, ShanhaiHoloMenuLayout.fit(source, d, 640, 480));
                    for (var b : rows) {
                        if (b.scale() == 0) continue;
                        double a = Math.toRadians(b.rotY()), p = Math.toRadians(b.rotX());
                        double lens = 120 / Math.tan(Math.toRadians(35));
                        for (double k : new double[]{-.49, .49}) {
                            for (double j : new double[]{-.49, .49}) {
                                double x = k * b.scale() * BLOCKS_PER_BU * b.widthBu();
                                double y = j * b.scale() * BLOCKS_PER_BU * b.heightBu();
                                double dx = b.x() + Math.cos(a) * x, dy = b.y() + Math.cos(p) * y - .1;
                                double dz = b.z() - d + Math.sin(p) * y - Math.sin(a) * x;
                                double screenX = 160 - lens * dx / dz;
                                assertTrue(screenX > 102 && screenX < 320, "HUD occlusion: " + screenX);
                                var hit = ShanhaiHoloMenuHitTest.raycastRows(rows, 0, 0, 0, 0,
                                        0, .1, d, dx, dy, dz);
                                assertNotNull(hit);
                                assertEquals(b.index(), hit.index());
                            }
                        }
                    }
                }
            }
        } finally {
            setAdvPage(saved);
        }
    }
}
