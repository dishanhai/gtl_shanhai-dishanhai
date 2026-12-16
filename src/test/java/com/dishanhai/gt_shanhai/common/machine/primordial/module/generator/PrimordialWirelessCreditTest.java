package com.dishanhai.gt_shanhai.common.machine.primordial.module.generator;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.util.HashMap;
import java.util.UUID;

import static com.dishanhai.gt_shanhai.common.machine.primordial.module.generator.PrimordialWirelessCredit.*;
import static java.math.BigInteger.*;
import static org.junit.jupiter.api.Assertions.*;

class PrimordialWirelessCreditTest {
    private static final BigInteger LAST = TEN.pow(65_535).subtract(ONE);
    private static final UUID TEAM = new UUID(0L, 1L);

    @Test
    void singleTickCheckDoesNotBuildOversizedPowers() {
        for (int circuit = 1; circuit <= OmegaArmatureCircuit.MAX_CIRCUIT; circuit++) {
            assertEquals(circuit <= 11, fitsPowerOfTwo(OmegaArmatureCircuit.exponent(circuit) + 20));
        }
        assertTrue(fitsPowerOfTwo(LAST.bitLength() - 1));
        assertFalse(fitsPowerOfTwo(LAST.bitLength()));
        assertFalse(fitsPowerOfTwo(-1));
        assertFalse(fitsPowerOfTwo(Integer.MAX_VALUE));
    }

    @Test
    void bothSameBitLengthSidesOfDecimalLimitAreDistinguished() {
        assertEquals(LAST.bitLength(), LAST.add(ONE).bitLength());
        assertNull(check(ZERO, LAST));
        assertEquals(Block.FULL, check(ZERO, LAST.add(ONE)));
        assertNull(check(LAST.subtract(ONE), ONE));
        assertEquals(Block.FULL, check(LAST, ONE));
        assertEquals(Block.FULL, check(LAST.add(ONE), ONE));
        assertEquals(Block.FULL, check(LAST.shiftLeft(2), ONE));
    }

    @Test
    void noWriteForInvalidDeltasOrPreExistingInvalidBalance() {
        var balances = new HashMap<UUID, BigInteger>();
        for (BigInteger old : new BigInteger[]{null, ONE.negate(), LAST.add(ONE)}) {
            balances.put(TEAM, old);
            assertNotNull(deposit(balances, TEAM, ONE, () -> fail("writer called")));
            assertSame(old, balances.get(TEAM));
        }
        balances.put(TEAM, TEN);
        for (BigInteger amount : new BigInteger[]{null, ZERO, ONE.negate()}) {
            assertEquals(Block.UNAVAILABLE, deposit(balances, TEAM, amount, () -> fail("writer called")));
        }
        assertSame(TEN, balances.get(TEAM));
    }

    @Test
    void twoGeneratorsWithEarlierApprovalShareOneLimitAndResumeAfterDebit() {
        BigInteger arm = ONE.shiftLeft(OmegaArmatureCircuit.exponent(1) + 20);
        BigInteger mass = BigInteger.valueOf(64).shiftLeft(20);
        var balances = new HashMap<UUID, BigInteger>();
        balances.put(TEAM, LAST.subtract(arm));
        assertNull(check(balances.get(TEAM), arm));
        assertNull(check(balances.get(TEAM), mass));
        assertNull(deposit(balances, TEAM, arm, () -> balances.merge(TEAM, arm, BigInteger::add) != null));
        assertEquals(Block.FULL, deposit(balances, TEAM, mass, () -> fail("stale approval")));
        assertEquals(LAST, balances.get(TEAM));
        UUID other = new UUID(0L, 2L);
        assertNull(deposit(balances, other, mass, () -> balances.merge(other, mass, BigInteger::add) != null));
        balances.put(TEAM, LAST.subtract(mass));
        assertNull(deposit(balances, TEAM, mass, () -> balances.merge(TEAM, mass, BigInteger::add) != null));
        assertEquals(LAST, balances.get(TEAM));
        assertEquals(mass, balances.get(other));
    }

    @Test
    void callbackFailureIsNotAReceiptUnlessTheExpectedCreditWasActuallyApplied() {
        var balances = new HashMap<UUID, BigInteger>();
        balances.put(TEAM, ONE);
        assertEquals(Block.UNAVAILABLE, deposit(balances, TEAM, TEN, () -> false));
        assertEquals(Block.UNAVAILABLE, deposit(balances, TEAM, TEN, () -> { throw new IllegalStateException("before"); }));
        assertEquals(ONE, balances.get(TEAM));
        assertNull(deposit(balances, TEAM, TEN, () -> {
            balances.merge(TEAM, TEN, BigInteger::add);
            throw new IllegalStateException("after");
        }));
        assertEquals(ONE.add(TEN), balances.get(TEAM));
    }

    @Test
    void exactAcceptedBoundaryRoundTripsThroughCompressedMinecraftNbt() throws IOException {
        CompoundTag tag = new CompoundTag();
        tag.putString("energy", LAST.toString());
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        NbtIo.writeCompressed(tag, bytes);
        var restored = NbtIo.readCompressed(new ByteArrayInputStream(bytes.toByteArray()));
        assertEquals(LAST, new BigInteger(restored.getString("energy")));
    }
}
