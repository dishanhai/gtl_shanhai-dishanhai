package com.dishanhai.gt_shanhai.common.machine.primordial;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.*;

class OmegaTelemetryBalanceTest {
    @Test
    void exactFieldStaysCompatibleThroughBoundary() {
        for (var balance : new BigInteger[]{BigInteger.ZERO, BigInteger.valueOf(-1), BigInteger.ONE.shiftLeft(1023)}) {
            var tag = new CompoundTag();
            OmegaTelemetry.putBalance(tag, balance);
            assertFalse(tag.contains("balanceBits"));
            assertTrue(tag.getByteArray("balance").length <= 129);
            assertEquals(balance, OmegaPrecision.fromCopy(tag.getByteArray("balance")).value());
        }
    }

    @Test
    void largeBalanceSendsOnlySizeNotAmount() {
        var tag = new CompoundTag();
        var balance = BigInteger.ONE.shiftLeft(1024);
        OmegaTelemetry.putBalance(tag, balance);
        assertFalse(tag.contains("balance"));
        assertEquals(1025, tag.getInt("balanceBits"));
        assertFalse(OmegaTelemetry.formatBalance(tag, null, 4).getString().equals("—"));
        assertEquals(1025, balance.bitLength());
    }

    @Test
    void absentBalanceIsNotReportedAsZero() {
        var tag = new CompoundTag();
        OmegaTelemetry.putBalance(tag, null);
        assertTrue(tag.isEmpty());
        assertEquals("—", OmegaTelemetry.formatBalance(tag, null, 4).getString());
    }
}
