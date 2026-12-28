package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftBranchLayout.Chart
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades.Node
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchCamera.Pose
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import org.lwjgl.glfw.GLFW.*

/** Exercise the board's input contract without creating a Minecraft window or a render context. */
class HelioliftTreeBoardTest {
    private val layout = HelioliftBranchLayout(HelioliftDesk(427, 240))
    private val view = layout.view
    private val board = HelioliftTreeBoard()
    private val home = Pose(0.0, 0.0, 1.0)

    private fun zoomIn(): Pose {
        board.resize(layout.desk)
        assertTrue(board.zoom(view.cx, view.cy, 3.0))
        assertTrue(board.pose.scale > 1.0 && board.pose.scale < 2.5)
        return board.pose
    }

    @Test fun homeAndUninitializedBoardsLeaveNodeClicksAndKeyboardNavigationToThePanel() {
        assertFalse(board.zoom(view.cx, view.cy, 1.0))
        assertFalse(board.shortcut(GLFW_KEY_EQUAL))
        assertFalse(board.press(view.cx, view.cy, GLFW_MOUSE_BUTTON_MIDDLE, false))
        board.resize(layout.desk)
        assertEquals(home, board.pose)
        assertFalse(board.shortcut(GLFW_KEY_TAB))
        for (button in intArrayOf(GLFW_MOUSE_BUTTON_LEFT, GLFW_MOUSE_BUTTON_MIDDLE)) {
            assertFalse(board.press(view.cx, view.cy, button, true))
            assertFalse(board.drag(button, 15.0, 10.0))
            assertFalse(board.release(button))
        }
        assertFalse(board.cancel())
        assertEquals(home, board.pose)
    }

    @ParameterizedTest
    @CsvSource("320,174", "427,240", "640,400", "1280,800")
    fun wheelAndPanRespectHalfOpenChartBoundsAndLeaveFixedControlsAlone(width: Int, height: Int) {
        val a = HelioliftBranchLayout(HelioliftDesk(width, height))
        val v = a.view
        board.resize(a.desk)
        assertTrue(board.zoom(v.left, v.top, 1.0))
        val zoomed = board.pose
        assertTrue(zoomed.scale > 1.0)
        fun outside(x: Double, y: Double) {
            assertFalse(board.zoom(x, y, 1.0))
            assertFalse(board.press(x, y, GLFW_MOUSE_BUTTON_LEFT, true))
            assertFalse(board.press(x, y, GLFW_MOUSE_BUTTON_MIDDLE, false))
            assertEquals(zoomed, board.pose)
        }
        outside(v.left - .01, v.cy)
        outside(v.cx, v.top - .01)
        outside(v.right, v.cy)
        outside(v.cx, v.bottom)
        outside(Double.NaN, v.cy)
        outside(v.cx, Double.POSITIVE_INFINITY)
        for (area in listOfNotNull(a.tool(1), a.projection(0), a.rail, a.detail, a.expand))
            outside(area.cx.toDouble(), area.cy.toDouble())
        assertFalse(board.press(v.cx, v.cy, GLFW_MOUSE_BUTTON_LEFT, false))
        assertFalse(board.press(v.cx, v.cy, GLFW_MOUSE_BUTTON_RIGHT, true))
        assertTrue(board.press(v.left, v.top, GLFW_MOUSE_BUTTON_LEFT, true))
        assertTrue(board.cancel())
        assertTrue(board.press(v.right - .01, v.bottom - .01, GLFW_MOUSE_BUTTON_MIDDLE, false))
        assertTrue(board.cancel())
        assertEquals(zoomed, board.pose)
    }

    @ParameterizedTest
    @CsvSource("320,174", "427,240", "640,400", "1280,800")
    fun followingARequirementKeepsZoomAndStopsMovingOnceVisible(width: Int, height: Int) {
        val a = HelioliftBranchLayout(HelioliftDesk(width, height))
        board.resize(a.desk)
        repeat(3) { board.zoom(a.view.cx, a.view.cy, 3.0) }
        val scale = board.pose.scale
        assertEquals(2.5, scale)
        for (node in Node.entries) {
            val hit = board.reveal(node)
            val before = board.pose
            assertEquals(scale, before.scale)
            assertEquals(Chart(a.chart, a.desk, false, before).nodes.getValue(node).hit, hit, node.name)
            assertEquals(hit, board.reveal(node))
            assertEquals(before, board.pose)
        }
    }

    @Test fun wheelKeepsTheWorldPointUnderTheCursorThroughBothZoomLimits() {
        board.resize(layout.desk)
        val origin = Chart(layout.chart, layout.desk, false)
        val x = origin.cx + 24.25
        val y = origin.cy - 13.5
        for (delta in doubleArrayOf(0.0, Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY))
            assertFalse(board.zoom(x, y, delta))
        assertEquals(home, board.pose)
        for (delta in doubleArrayOf(3.0, -3.0)) {
            repeat(4) {
                assertTrue(board.zoom(x, y, delta))
                val current = Chart(layout.chart, layout.desk, false, board.pose)
                assertTrue(current.zoom in 1.0..2.5)
                assertEquals(x, current.cx + (x - origin.cx) * current.zoom, 1e-9)
                assertEquals(y, current.cy + (y - origin.cy) * current.zoom, 1e-9)
            }
            assertEquals(if (delta > 0.0) 2.5 else 1.0, board.pose.scale, 1e-9)
        }
    }

    @ParameterizedTest
    @ValueSource(ints = [GLFW_MOUSE_BUTTON_LEFT, GLFW_MOUSE_BUTTON_MIDDLE])
    fun additionalPressesAreConsumedWithoutStealingCaptureOrRestartingTheDrag(owner: Int) {
        val start = zoomIn()
        val left = GLFW_MOUSE_BUTTON_LEFT
        val other = if (owner == left) GLFW_MOUSE_BUTTON_MIDDLE else left
        assertTrue(board.press(view.cx, view.cy, owner, empty = owner == left))
        assertTrue(board.drag(owner, 7.0, -3.0))
        val moved = board.pose
        assertNotEquals(start, moved)
        assertTrue(board.press(view.cx, view.cy, other, empty = true))
        assertTrue(board.press(view.cx, view.cy, left, empty = false))
        assertTrue(board.press(view.right, view.bottom, other, empty = false))
        assertFalse(board.drag(other, 40.0, -50.0))
        assertFalse(board.release(other))
        assertFalse(board.zoom(view.cx, view.cy, 1.0))
        assertFalse(board.shortcut(GLFW_KEY_MINUS))
        assertEquals(moved, board.pose)
        assertTrue(board.drag(owner, 4.0, -5.0))
        assertEquals(start.x - 11.0 / start.scale, board.pose.x, 1e-9)
        assertEquals(start.y + 8.0 / start.scale, board.pose.y, 1e-9)
        val finalPose = board.pose
        assertTrue(board.release(owner))
        assertFalse(board.release(owner))
        assertFalse(board.cancel())
        assertEquals(finalPose, board.pose)
    }

    @Test fun escapeAndFocusLossRestoreTheOriginalPoseButResizeStartsFromHome() {
        val button = GLFW_MOUSE_BUTTON_MIDDLE
        val start = zoomIn()
        fun drag() {
            assertTrue(board.press(view.cx, view.cy, button, false))
            assertTrue(board.drag(button, -12.0, 16.0))
            assertNotEquals(start, board.pose)
        }
        drag()
        assertTrue(board.press(view.cx, view.cy, button, false))
        // Both Escape and an inactive panel call cancel(). The next Escape may leave the page.
        assertTrue(board.cancel())
        assertFalse(board.cancel())
        assertEquals(start, board.pose)
        assertFalse(board.drag(button, 10.0, 2.0))
        assertFalse(board.release(button))
        drag()
        val resized = HelioliftBranchLayout(HelioliftDesk(1280, 800))
        board.resize(resized.desk)
        assertEquals(home, board.pose)
        assertFalse(board.cancel())
        assertFalse(board.release(button))
        assertFalse(board.zoom(view.left, view.top, 1.0))
        assertTrue(board.zoom(resized.view.cx, resized.view.cy, 1.0))
    }

    @Test fun invalidMovementIsIgnoredAndReleasingAnOvershootStopsAtTheViewportEdge() {
        val button = GLFW_MOUSE_BUTTON_LEFT
        for (sign in doubleArrayOf(-1.0, 1.0)) {
            val start = zoomIn()
            assertTrue(board.press(view.cx, view.cy, button, true))
            assertTrue(board.drag(button, Double.NaN, 7.0))
            assertTrue(board.drag(button, 9.0, Double.POSITIVE_INFINITY))
            assertEquals(start, board.pose)
            assertTrue(board.drag(button, sign * Double.MAX_VALUE, -sign * Double.MAX_VALUE))
            assertEquals(start.x - sign * view.width / start.scale, board.pose.x, 1e-9)
            assertEquals(start.y + sign * view.height / start.scale, board.pose.y, 1e-9)
            assertTrue(board.release(button))
            val overflow = .5 * (1.0 - 1.0 / start.scale)
            assertEquals(-sign * view.width * overflow, board.pose.x, 1e-9)
            assertEquals(sign * view.height * overflow, board.pose.y, 1e-9)
            assertEquals(start.scale, board.pose.scale)
        }
    }

    @Test fun bothKeyboardPairsZoomAndHomeDropsAnActiveDrag() {
        board.resize(layout.desk)
        for ((plus, minus) in listOf(GLFW_KEY_EQUAL to GLFW_KEY_MINUS, GLFW_KEY_KP_ADD to GLFW_KEY_KP_SUBTRACT)) {
            assertTrue(board.shortcut(plus))
            val scale = board.pose.scale
            assertTrue(scale > 1.0)
            assertTrue(board.shortcut(minus))
            assertEquals(1.0, board.pose.scale, 1e-9)
        }
        assertTrue(board.shortcut(GLFW_KEY_EQUAL))
        assertTrue(board.press(view.cx, view.cy, GLFW_MOUSE_BUTTON_LEFT, true))
        assertTrue(board.drag(GLFW_MOUSE_BUTTON_LEFT, 9.0, 4.0))
        assertTrue(board.shortcut(GLFW_KEY_HOME))
        assertFalse(board.release(GLFW_MOUSE_BUTTON_LEFT))
        assertFalse(board.cancel())
        assertEquals(home, board.pose)
    }
}
