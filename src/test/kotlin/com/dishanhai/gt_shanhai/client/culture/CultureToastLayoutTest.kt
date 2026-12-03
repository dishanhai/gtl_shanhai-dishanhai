// Author: dishanhai
package com.dishanhai.gt_shanhai.client.culture

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class CultureToastLayoutTest {
    @Test
    fun `culture card stays outside the native advancement lane at normal gui scales`() {
        for (width in listOf(296, 320, 400, 640, 1920)) {
            val layout = requireNotNull(CultureToast.layout(width, 240, 9, worldHud = false))
            assertEquals(8, layout.x)
            assertEquals(8, layout.y)
            assertTrue(layout.x + layout.width <= width - 160 - 8)
            assertTrue(layout.width in 120..244)
            assertEquals(5, layout.bodyLines)
        }
    }

    @Test
    fun `narrow window reserves all five native toast slots and fits the slide animation`() {
        val layout = requireNotNull(CultureToast.layout(272, 240, 9, worldHud = false))
        assertEquals(168, layout.y)
        assertEquals(244, layout.width)
        assertEquals(2, layout.bodyLines)
        assertTrue(layout.y + layout.slide + layout.header + layout.bodyLines * 9 <= 240 - 8)
    }

    @Test
    fun `short window keeps a compact card clear of the native advancement lane`() {
        val layout = requireNotNull(CultureToast.layout(272, 220, 9, worldHud = false))
        assertEquals(8, layout.y)
        assertTrue(layout.x + layout.width <= 272 - 160 - 8)
        assertNull(CultureToast.layout(240, 220, 9, worldHud = false))
        assertNull(CultureToast.layout(320, 60, 9, worldHud = false))
    }

    @Test
    fun `world notice moves below the upper hud without crossing the hotbar or native stack`() {
        for ((width, height) in listOf(320 to 240, 426 to 240, 640 to 360, 960 to 540)) {
            val layout = requireNotNull(CultureToast.layout(width, height, 9, worldHud = true))
            assertTrue(layout.y > height / 2)
            assertTrue(layout.y >= 168 || layout.x + layout.width <= width - 160 - 8)
            assertTrue(layout.y + layout.slide + layout.header + layout.bodyLines * 9 <= height - 24)
            assertTrue(layout.bodyLines >= 3)
        }
    }

    @Test
    fun `three line world notice fits between player telemetry and chat at scale four`() {
        val layout = requireNotNull(CultureToast.layout(320, 240, 9, worldHud = true))
        assertEquals(0, layout.slide)
        assertEquals(124, layout.y)
        assertEquals(3, layout.bodyLines)
        assertTrue(layout.y + layout.header + layout.bodyLines * 9 <= 182)
    }
}
