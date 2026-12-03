package com.dishanhai.gt_shanhai.client.gui.guixu

import com.dishanhai.gt_shanhai.client.guide.GuideSvgScreen
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.dishanhai.uge.GuideId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GuixuWorkbenchTest {
    @Test fun `topology fits narrow and wide views with the same aspect and resets without clearing selection`() {
        val state = GuideSvgScreen.State(GuideId("gt_shanhai", "guide/shared/blueprints/guixu_topology.svg"))
        val ratio = 240.0 / 124
        val wide = state.fit(10, 26, 470, 155, ratio)
        val narrow = state.fit(10, 26, 110, 85, ratio)
        assertEquals(ratio, wide.width / wide.height, 1e-8)
        assertEquals(ratio, narrow.width / narrow.height, 1e-8)
        assertEquals(155.0, wide.height, 1e-8)
        assertEquals(110.0, narrow.width, 1e-8)
        state.selected = "slot-17"
        state.zoomAt(20.0, -5.0, 2.0)
        assertEquals(20.0, (20.0 * state.zoom) + state.panX, 1e-8)
        assertEquals(-5.0, (-5.0 * state.zoom) + state.panY, 1e-8)
        state.resetView()
        assertEquals(narrow, state.fit(10, 26, 110, 85, ratio))
        assertEquals("slot-17", state.selected)
    }

    @Test fun `rounded controls exclude cut corners from hover and click`() {
        for (material in listOf(GuixuMaterials.Type.CONTROL, GuixuMaterials.Type.ARCHIVE, GuixuMaterials.Type.RECESSED_SLOT)) {
            assertFalse(GuixuMaterials.contains(material, 10, 8, 20, 18, 10.0, 8.0))
            assertTrue(GuixuMaterials.contains(material, 10, 8, 20, 18, 20.0, 8.0))
            assertFalse(GuixuMaterials.contains(material, 10, 8, 20, 18, 30.0, 17.0))
            assertTrue(GuixuMaterials.contains(material, 10, 8, 20, 18, 20.0, 17.0))
        }
    }

    @Test fun `inventory motion rebases mid-flight and reduced motion reaches the new target`() {
        val track = InterruptibleAnimation(Spring.PANEL, 86f)
        track.animateTo(27f, 100L)
        val intermediate = track.sample(167L)
        assertTrue(intermediate in 27f..86f)
        track.animateTo(86f, 167L)
        assertEquals(intermediate, track.sample(167L), .001f)
        track.animateTo(27f, 175L)
        assertEquals(27f, track.sample(175L, true), .001f)
    }
}
