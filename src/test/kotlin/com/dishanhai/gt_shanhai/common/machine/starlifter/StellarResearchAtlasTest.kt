package com.dishanhai.gt_shanhai.common.machine.starlifter

import java.io.IOException
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class StellarResearchAtlasTest {
    @Test
    fun acceptsBundledLayoutsAndRejectsOversizedIndicesBeforeRasterization() {
        fun ids(count: Int) = (1..count).map(Int::toString)
        val icons = listOf(32, 64, 128, 256)
        val drawings = listOf(256, 512, 1024)
        assertEquals(14, StellarResearchVectors.atlasRows(ids(108), 8, 1, icons))
        assertEquals(6, StellarResearchVectors.atlasRows(ids(24), 4, 2, drawings))
        assertThrows(IOException::class.java) { StellarResearchVectors.atlasRows(ids(129), 8, 1, icons) }
        assertThrows(IOException::class.java) { StellarResearchVectors.atlasRows(ids(32), 4, 2, drawings) }
        assertThrows(IOException::class.java) { StellarResearchVectors.atlasRows(listOf("x","x"), 8, 1, icons) }
        val bytes = byteArrayOf(0, 1, 2)
        assertArrayEquals(bytes, StellarResearchVectors.bounded(bytes.inputStream(), 3))
        assertThrows(IOException::class.java) { StellarResearchVectors.bounded(bytes.inputStream(), 2) }
    }

    @Test
    fun partialUploadReleasesOnlyTheCandidateAndSuccessfulRetryReplacesTheOldAtlas() {
        val slots = StellarResearchVectors.AtlasSlots()
        val released = mutableListOf<ResourceLocation>()
        val first = ResourceLocation("gt_shanhai", "first")
        val partial = ResourceLocation("gt_shanhai", "partial")
        val last = ResourceLocation("gt_shanhai", "last")
        slots.replace({ released.add(it) }) { _, registered -> registered(first) }
        val initial = slots.current
        assertThrows(IOException::class.java) {
            slots.replace({ released.add(it) }) { _, registered ->
                registered(partial)
                throw IOException("interrupted upload")
            }
        }
        assertEquals(initial, slots.current)
        assertEquals(listOf(partial), released)
        slots.replace({ released.add(it) }) { _, registered -> registered(last) }
        assertNotEquals(initial, slots.current)
        assertEquals(listOf(partial, first), released)
    }
}
