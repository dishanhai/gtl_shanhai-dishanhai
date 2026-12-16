package com.dishanhai.gt_shanhai.client.gui.primordial

import com.dishanhai.gt_shanhai.client.gui.primordial.OmegaModulePage.Connection
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class OmegaModulePageTest {
    @Test fun onlyServerChoicesAreConfirmed() {
        assertEquals(Connection.SYNC, Connection.of(0))
        assertEquals(-1, Connection.choice(0))
        assertEquals(Connection.SYNC, Connection.of(7))
        val results = mutableSetOf<Int>()
        for (state in Connection.entries) for (pool in OmegaModulePage.Pool.entries) for (selection in -1..2) {
            val packed = state.snapshot(selection, pool)
            assertTrue(packed in 0..255 && results.add(packed))
            assertEquals(state, Connection.of(packed))
            assertEquals(pool, Connection.pool(packed))
            assertEquals(selection, Connection.choice(packed))
        }
    }

    @Test fun controllerChoicesKeepSeparateNativeHitTargetsBetweenTheTwoSlots() {
        for (modes in listOf(arrayOf("accept", "decline"), arrayOf("grid", "half", "broadcast"))) {
            val page = OmegaModulePage({ Connection.UNFORMED }, { OmegaModulePage.Pool.NONE })
            page.choices({ -1 }, *modes)
            modes.forEachIndexed { index, name -> page.option(index, name, {}) }
            assertEquals(modes.size, page.widgets.size)
            var previousEnd = 133
            for (button in page.widgets) {
                assertTrue(button.selfPositionX > previousEnd)
                assertTrue(button.sizeWidth >= 16 && button.sizeHeight >= 16)
                assertTrue(button.selfPositionY >= 37 + 18)
                assertTrue(button.selfPositionY + button.sizeHeight < 95)
                previousEnd = button.selfPositionX + button.sizeWidth
            }
            assertTrue(previousEnd <= 184)
        }
    }
}
