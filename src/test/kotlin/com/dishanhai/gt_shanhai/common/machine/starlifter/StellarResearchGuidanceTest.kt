package com.dishanhai.gt_shanhai.common.machine.starlifter

import net.minecraft.nbt.CompoundTag
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class StellarResearchGuidanceTest {
    @Test
    fun `search ranks exact titles and matches stage queries without spaces`() {
        val title = "运算模块 · T4 认证"
        assertEquals(0, StellarResearchGuidance.matchScore("cert_compute_4", "cert_compute_4", title))
        assertEquals(1, StellarResearchGuidance.matchScore("运算", "cert_compute_4", title))
        assertEquals(3, StellarResearchGuidance.matchScore("运算 t4", "cert_compute_4", title))
        assertEquals(3, StellarResearchGuidance.matchScore("运算t4", "cert_compute_4", title))
        assertNull(StellarResearchGuidance.matchScore("运算 t3", "cert_compute_4", title))
        assertEquals(5, StellarResearchGuidance.matchScore("恒星核心", "stellar_core_matrix", "星核矩阵", "恒星核心矩阵"))
    }

    @Test
    fun `a satisfied alternative does not become an outstanding condition`() {
        val rows = listOf(
            row(0, true, "any"),
            row(1, false),
            row(1, true, "all"),
            row(2, true),
            row(0, false),
            row(0, false),
            row(0, true)
        )
        assertEquals(setOf(4, 5), StellarResearchGuidance.blockingRows(rows))
    }

    @Test
    fun `unmet group surfaces only relevant thresholds and failed negation is its own condition`() {
        val rows = listOf(
            row(0, false, "any"),
            row(1, false, "all"),
            row(2, true),
            row(2, false),
            row(1, false),
            row(0, false, "not"),
            row(1, true)
        )
        assertEquals(setOf(0, 1, 3, 4, 5), StellarResearchGuidance.blockingRows(rows))
    }

    private fun row(depth: Int, met: Boolean, group: String = "") = CompoundTag().apply {
        putInt("depth", depth)
        putBoolean("met", met)
        putString("group", group)
    }
}
