package com.dishanhai.gt_shanhai.common.machine.starlifter

import java.math.BigInteger
import net.minecraft.nbt.CompoundTag
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class StellarKnowledgeReserveTest {
    @Test
    fun liveReadoutPreservesExactReserveAndDistinguishesZeroFromMissing() {
        val legacy = CompoundTag().apply { putLong("remaining", Long.MAX_VALUE) }
        val evolution = CompoundTag()
        assertNull(StellarEngineeringArchive.guideReserve(evolution, CompoundTag()))
        assertEquals(BigInteger.valueOf(Long.MAX_VALUE), StellarEngineeringArchive.guideReserve(evolution, legacy))
        evolution.putString("remaining", "1000000000000000000000000")
        assertEquals(BigInteger.TEN.pow(24), StellarEngineeringArchive.guideReserve(evolution, legacy))
        evolution.putString("remaining", "0")
        assertEquals(BigInteger.ZERO, StellarEngineeringArchive.guideReserve(evolution, legacy))
        evolution.putString("remaining", "broken")
        assertNull(StellarEngineeringArchive.guideReserve(evolution, legacy))
    }
}
