package com.dishanhai.gt_shanhai.client.holo;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ShanhaiHoloVisibilityTest {
    @Test
    void invisibleBackSideCannotActivateThePanel() {
        var boards = new ShanhaiHoloMenuLayout.Board[]{new ShanhaiHoloMenuLayout.Board(0, 0, 0, 0, 0, 0, 1)};
        assertEquals(1, ShanhaiHoloMenuHitTest.allHitsFor(boards, 0, 0, 0, 0,
                0, 0, 2, 0, 0, -1).size());
        assertTrue(ShanhaiHoloMenuHitTest.allHitsFor(boards, 0, 0, 0, 0,
                0, 0, -2, 0, 0, 1).isEmpty());
    }

    @Test
    void rotatedPanelUsesItsOwnVisibleFace() {
        var boards = new ShanhaiHoloMenuLayout.Board[]{new ShanhaiHoloMenuLayout.Board(0, 0, 0, 0, 0, 180, 1)};
        assertEquals(1, ShanhaiHoloMenuHitTest.allHitsFor(boards, 0, 0, 0, 0,
                0, 0, -2, 0, 0, 1).size());
        assertTrue(ShanhaiHoloMenuHitTest.allHitsFor(boards, 0, 0, 0, 0,
                0, 0, 2, 0, 0, -1).isEmpty());
    }

    @Test
    void existingLayoutRayContractsStillHold() {
        assertFalse(ShanhaiHoloMenuHitTest.selfTestLine().contains("FAILED"));
    }

    @Test
    void visibleBoardCentersAndInsetCornersRoundTripAtEveryDistance() {
        for (String layout : new String[]{"ring", "column", "row", "panel"}) {
            // The panel is a mode with its own origin and yaw, not a menu layout (which defaults to ring).
            boolean panel = layout.equals("panel");
            for (float d : new float[]{.8f, 2.8f, 8f}) {
                var boards = panel ? ShanhaiHoloMenuPanel.rows(d)
                        : ShanhaiHoloMenuLayout.boardsOf(layout, d);
                for (float yaw : new float[]{47, -135}) {
                    var anchor = panel ? ShanhaiHoloMenuPanel.centerOf(10, 64, -3, yaw, d)
                            : ShanhaiHoloMenuLayout.centerOf(layout, 10, 64, -3, yaw, d);
                    float frame = panel ? ShanhaiHoloMenuPanel.frameYaw(yaw)
                            : ShanhaiHoloMenuLayout.frameYawOf(layout, yaw);
                    if (panel) {
                        assertEquals(d, Math.hypot(anchor[0] - 10, anchor[2] + 3), 1e-6);
                        assertEquals(180f - yaw, frame);
                    }
                    for (var b : boards) {
                        var p = ShanhaiHoloMenuLayout.worldPosOf(panel ? "column" : layout, yaw, anchor, b);
                        double ry = Math.toRadians(frame + b.rotY()), rx = Math.toRadians(b.rotX());
                        double unit = ShanhaiHoloMenuTuning.BLOCKS_PER_BU * b.scale();
                        for (double a : new double[]{-.499, 0, .499}) {
                            for (double k : new double[]{-.499, 0, .499}) {
                                double x = a * b.widthBu(), y = k * b.heightBu();
                                double dx = p[0] - 10 + (x * Math.cos(ry) + y * Math.sin(rx) * Math.sin(ry)) * unit;
                                double dy = p[1] - 64 + y * Math.cos(rx) * unit;
                                double dz = p[2] + 3 + (-x * Math.sin(ry) + y * Math.sin(rx) * Math.cos(ry)) * unit;
                                var hit = ShanhaiHoloMenuHitTest.raycastRows(boards,
                                        anchor[0], anchor[1], anchor[2], frame, 10, 64, -3, dx, dy, dz);
                                String sample = layout + " d=" + d + " yaw=" + yaw + " frame=" + frame
                                        + " board=" + b.index() + " x=" + x + " y=" + y;
                                assertNotNull(hit, sample);
                                assertEquals(b.index(), hit.index(), sample);
                                assertEquals(x, hit.localX(), .001, sample);
                                assertEquals(y, hit.localY(), .001, sample);
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    void narrowBoardDoesNotUseTheOldWiderOrShorterHitBox() {
        var b = ShanhaiHoloMenuLayout.of(2, true);
        var boards = new ShanhaiHoloMenuLayout.Board[]{b};
        double scale = b.scale() * ShanhaiHoloMenuTuning.BLOCKS_PER_BU;
        assertNull(ShanhaiHoloMenuHitTest.raycastRows(boards, 0, 0, 0, 0, 0, 0, 2,
                scale * (b.widthBu() * .5 + 1), 0, -2));
        assertNotNull(ShanhaiHoloMenuHitTest.raycastRows(boards, 0, 0, 0, 0, 0, 0, 2,
                0, scale * (b.heightBu() * .5 - 1), -2));
        assertNull(ShanhaiHoloMenuHitTest.raycastRows(boards, 0, 0, 0, 0, 0, 0, 10, 0, 0, -1));
        assertNull(ShanhaiHoloMenuHitTest.raycastRows(boards, 0, 0, 0, 0, 0, 0, 2, 0, 0, 0));
        assertNull(ShanhaiHoloMenuHitTest.raycastRows(boards, 0, 0, 0, 0, 0, 0, 2, 0, 0, Double.NaN));
    }

    @Test
    void editorWaitIsSingleFlightAndOnlyForARealEditor() {
        ShanhaiHoloMenuPending.clear();
        try {
            for (int i : new int[]{-1, 0, 2, 3, 4, 5}) assertFalse(ShanhaiHoloMenuPending.begin(i, 0));
            assertTrue(ShanhaiHoloMenuPending.begin(1, 0));
            assertFalse(ShanhaiHoloMenuPending.begin(1, 1));
            assertEquals(ShanhaiHoloMenuPending.REASON_NONE, ShanhaiHoloMenuPending.onTick(false, true, 2));
            assertEquals(ShanhaiHoloMenuPending.REASON_TIMEOUT,
                    ShanhaiHoloMenuPending.onTick(false, true, ShanhaiHoloMenuPending.TIMEOUT_NANOS));
            assertTrue(ShanhaiHoloMenuPending.begin(1, 3));
            assertEquals(ShanhaiHoloMenuPending.REASON_SCREEN_OPENED, ShanhaiHoloMenuPending.onTick(true, true, 4));
            assertTrue(ShanhaiHoloMenuPending.begin(1, 5));
            assertEquals(ShanhaiHoloMenuPending.REASON_MENU_CLOSED, ShanhaiHoloMenuPending.onTick(false, false, 6));
            assertFalse(ShanhaiHoloMenuPending.isPending());
        } finally {
            ShanhaiHoloMenuPending.clear();
        }
    }

    @Test
    void keyboardStopsOnlyOnActionableCellsAndWholeRowsOnce() {
        int mode = ShanhaiHoloMenuPanel.MODE_COMMAND;
        for (int cell = 0; cell < 4; cell++) {
            assertEquals(4, ShanhaiHoloMenuInput.target(mode, 1, cell));
            assertEquals(8, ShanhaiHoloMenuInput.target(mode, 2, cell));
            assertEquals(-1, ShanhaiHoloMenuInput.target(mode, 0, cell));
            assertFalse(ShanhaiHoloMenuInput.actionEnabled(mode, 3, cell));
        }
        assertEquals(8, ShanhaiHoloMenuInput.move(mode, 4, 1, false, i -> true));
        assertEquals(4, ShanhaiHoloMenuInput.move(mode, 8, 1, true, i -> true));
        assertEquals(-1, ShanhaiHoloMenuInput.move(mode, 4, 1, false, i -> false));
        int settings = ShanhaiHoloMenuPanel.MODE_SETTINGS;
        java.util.function.IntPredicate active = i -> ShanhaiHoloMenuInput.actionEnabled(settings, i / 4, i % 4);
        assertEquals(3, ShanhaiHoloMenuInput.move(settings, 1, 1, false, active));
        assertEquals(7, ShanhaiHoloMenuInput.move(settings, 3, 1, true, active));
        assertEquals(12, ShanhaiHoloMenuInput.move(settings, 11, 1, true, active));
        assertEquals(16, ShanhaiHoloMenuInput.move(settings, 12, 1, true, active));
        assertEquals(1, ShanhaiHoloMenuInput.move(settings, 16, 1, true, active));
    }

    @Test
    void pageDistanceAndShellLimitsDisableOnlyTheBlockedDirection() {
        int advanced = ShanhaiHoloMenuPanel.MODE_ADVANCED;
        int settings = ShanhaiHoloMenuPanel.MODE_SETTINGS;
        try {
            ShanhaiHoloMenuState.setDistance(.8f);
            assertFalse(ShanhaiHoloMenuInput.actionEnabled(settings, 0, 1));
            assertTrue(ShanhaiHoloMenuInput.actionEnabled(settings, 0, 3));
            ShanhaiHoloMenuState.setDistance(8f);
            assertFalse(ShanhaiHoloMenuInput.actionEnabled(settings, 0, 3));
            ShanhaiHoloMenuPanel.setAdvPage(0);
            assertFalse(ShanhaiHoloMenuInput.actionEnabled(advanced, 4, 0));
            assertTrue(ShanhaiHoloMenuInput.actionEnabled(advanced, 4, 2));
            ShanhaiHoloMenuPanel.setAdvPage(3);
            assertFalse(ShanhaiHoloMenuInput.actionEnabled(advanced, 4, 2));
            assertTrue(ShanhaiHoloMenuInput.actionEnabled(advanced, 4, 0));
            assertFalse(ShanhaiHoloMenuInput.actionEnabled(advanced, 3, 1));
            assertFalse(ShanhaiHoloMenuInput.actionEnabled(advanced, 3, 3));
            ShanhaiHoloMenuPanel.setAdvPage(2);
            ShanhaiHoloSurroundTuning.setParam(ShanhaiHoloSurroundTuning.P_FIELD_INNER, 4);
            ShanhaiHoloSurroundTuning.setParam(ShanhaiHoloSurroundTuning.P_FIELD_OUTER, 2);
            assertFalse(ShanhaiHoloMenuInput.actionEnabled(advanced, 0, 1));
            assertTrue(ShanhaiHoloMenuInput.actionEnabled(advanced, 0, 3));
        } finally {
            ShanhaiHoloMenuPanel.setAdvPage(0);
            ShanhaiHoloMenuState.resetForTest();
            ShanhaiHoloSurroundTuning.resetTuning();
        }
    }

    @Test
    void animatedAndReversingBoardsAreNeverLiveUntilSettled() {
        ShanhaiHoloMenuAnim.resetScene();
        try {
            ShanhaiHoloMenuInput.setEnabled(true);
            ShanhaiHoloMenuAnim.frame(true, 100, false);
            ShanhaiHoloMenuAnim.frame(true, 100_000_100, false);
            float partial = ShanhaiHoloMenuAnim.open01();
            assertTrue(partial > 0 && partial < 1);
            assertFalse(ShanhaiHoloMenuInput.interactive());
            ShanhaiHoloMenuInput.setEnabled(false);
            ShanhaiHoloMenuAnim.frame(false, 100_000_100, false);
            assertEquals(partial, ShanhaiHoloMenuAnim.open01());
            assertFalse(ShanhaiHoloMenuInput.interactive());
            ShanhaiHoloMenuInput.setEnabled(true);
            ShanhaiHoloMenuAnim.frame(true, 100_000_100, false);
            assertEquals(partial, ShanhaiHoloMenuAnim.open01());
            assertFalse(ShanhaiHoloMenuInput.interactive());
            ShanhaiHoloMenuAnim.frame(true, 100_000_101, true);
            assertTrue(ShanhaiHoloMenuInput.interactive());
            ShanhaiHoloMenuState.focus(4, 0, true);
            assertEquals(4, ShanhaiHoloMenuState.focusBoard());
            ShanhaiHoloMenuInput.navigate(ShanhaiHoloMenuPanel.MODE_SETTINGS, -1);
            assertEquals(-1, ShanhaiHoloMenuState.focusBoard());
            ShanhaiHoloMenuState.focus(3, 0, true);
            assertTrue(ShanhaiHoloMenuState.keyboardFocus());
            ShanhaiHoloMenuInput.setEnabled(false);
            assertFalse(ShanhaiHoloMenuState.keyboardFocus());
            assertEquals(-1, ShanhaiHoloMenuState.panelHoverRow());
        } finally {
            ShanhaiHoloMenuState.resetForTest();
            ShanhaiHoloMenuAnim.resetScene();
        }
    }

    @Test
    void longCommandWindowPreservesCursorAndCodePoints() {
        String text = "甲".repeat(25) + "🚀" + "乙".repeat(40);
        for (int i = 0; i <= text.length(); i++) {
            if (i < text.length() && Character.isLowSurrogate(text.charAt(i))) continue;
            String window = ShanhaiHoloCommandScreen.window(text, i, i);
            assertTrue(window.contains("|"));
            assertTrue(java.nio.charset.StandardCharsets.UTF_8.newEncoder().canEncode(window));
            assertTrue(window.codePointCount(0, window.length()) <= ShanhaiHoloMenuPanel.VISIBLE_COMMAND_CHARS);
        }
    }

    @Test
    void originalArithmeticAndMenuContractsRemainValid() {
        assertTrue(ShanhaiHoloMenuPanel.selfTest().ok());
        assertTrue(ShanhaiHoloMenuPending.selfTest().ok());
        assertTrue(ShanhaiHoloMenuAnim.selfTest().ok());
        assertNull(ShanhaiHoloMenuState.selfTest());
        assertTrue(com.dishanhai.gt_shanhai.common.holo.ShanhaiHoloMenuInputRules.selfTest().ok());
    }

    @Test
    void sideViewsUnprojectPrintedTitlesToTheirOriginalIdsWithoutMirroring() {
        for (String layout : new String[]{"row", "column"}) {
            boolean row = layout.equals("row");
            for (float distance : new float[]{.8f, 2.8f, 8f}) {
                for (int side : new int[]{-1, 1}) {
                    float yaw = 47;
                    float frameYaw = ShanhaiHoloMenuLayout.frameYawOf(layout, yaw);
                    double[] a = ShanhaiHoloMenuLayout.centerOf(layout, 0, 0, 0, yaw, distance);
                    var boards = ShanhaiHoloMenuLayout.boardsOf(layout, distance);
                    float cameraYaw = (float) Math.toRadians(yaw + side * 16);
                    var view = new org.joml.Matrix4f().lookAt(0, 0, 0,
                            -(float) Math.sin(cameraYaw), 0, (float) Math.cos(cameraYaw), 0, 1, 0);
                    var vp = new org.joml.Matrix4f().perspective((float) Math.toRadians(70), 16f / 9, .05f, 100).mul(view);
                    var inverse = new org.joml.Matrix4f(vp).invert();
                    var frame = new org.joml.Matrix4f().translation((float) a[0], (float) a[1], (float) a[2])
                            .rotateY((float) Math.toRadians(frameYaw));
                    float previous = Float.NEGATIVE_INFINITY;
                    for (var board : boards) {
                        var model = new org.joml.Matrix4f();
                        ShanhaiHoloSurroundView.mount(model, frame, board, 0);
                        // Title centers from plateText(). Distinct labels 01..05 include both disabled boards.
                        var point = model.transformPosition(new org.joml.Vector3f(row ? 0 : -80, row ? -34 : 0,
                                ShanhaiHoloMenuTuning.LAYER_TEXT_BU));
                        assertTrue(ShanhaiHoloMenuInput.cameraFaces(board, frameYaw, point.x, point.y, point.z));
                        assertFalse(ShanhaiHoloMenuInput.cameraFaces(board, frameYaw, -point.x, -point.y, -point.z));
                        var screen = vp.transformProject(point);
                        assertTrue(Math.abs(screen.x) < 1 && Math.abs(screen.y) < 1);
                        float order = row ? screen.x : -screen.y;
                        assertTrue(order > previous, layout + " mirrored");
                        previous = order;
                        // Pixel centers at 480x270 rather than exact mathematical rays.
                        float x = ((float) Math.floor((screen.x + 1) * 240) + .5f) / 240 - 1;
                        float y = ((float) Math.floor((screen.y + 1) * 135) + .5f) / 135 - 1;
                        var dir = inverse.transformProject(new org.joml.Vector3f(x, y, 0));
                        var hit = ShanhaiHoloMenuHitTest.raycastRows(boards, a[0], a[1], a[2], frameYaw,
                                0, 0, 0, dir.x, dir.y, dir.z);
                        assertNotNull(hit);
                        assertEquals(board.index(), hit.index());
                        assertEquals("0" + (board.index() + 1), ShanhaiHoloMenuTuning.LABEL_INDEX[hit.index()]);
                        String expected = switch (board.index()) {
                            case 1 -> "board.recipe";
                            case 3 -> "board.command";
                            case 4 -> "board.settings";
                            default -> "board.locked";
                        };
                        assertEquals(expected, ShanhaiHoloMenuTuning.TITLE_KEYS[hit.index()]);
                    }
                }
            }
        }
    }
}
