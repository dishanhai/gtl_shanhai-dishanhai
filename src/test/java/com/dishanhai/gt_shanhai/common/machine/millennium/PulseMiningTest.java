package com.dishanhai.gt_shanhai.common.machine.millennium;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Consumer;

import static com.dishanhai.gt_shanhai.common.machine.millennium.PulseMining.*;
import static org.junit.jupiter.api.Assertions.*;

class PulseMiningTest {
    private static final long UNLIMITED = Long.MAX_VALUE;

    @Test
    void unlockingHardwareDoesNotCreateAnUnboundedConversionFromGtPower() {
        assertEquals(0, slots(MillenniumTech.empty()));
        int count = 0;
        for (String node : List.of("c1", "c4", "c5", "c6")) {
            var tech = MillenniumTech.before(node).research(node);
            assertEquals(++count, slots(tech));
            assertEquals(count / 2, maxTier(tech));
        }
        var m = new PulseMining();
        var max = m.quote(TRACE, 2, 4, UNLIMITED, UNLIMITED);
        assertEquals(256, max.hashes());
        assertEquals(4_194_304, max.cwu());
        assertEquals(134_217_728, max.eu());
        var available = m.quote(FAST, 0, 1, 1024 - 64, UNLIMITED);
        assertEquals(15, available.hashes());
        assertEquals(960, available.cwu());
        assertEquals(1_966_080, available.eu());
        assertEquals(0, m.progress());
        for (var idle : List.of(m.quote(-1, 0, 1, 1024, UNLIMITED), m.quote(3, 0, 1, 1024, UNLIMITED),
                m.quote(FAST, -1, 1, 1024, UNLIMITED), m.quote(FAST, 3, 1, 1024, UNLIMITED),
                m.quote(FAST, 0, 0, 1024, UNLIMITED), m.quote(FAST, 0, 5, 1024, UNLIMITED),
                m.quote(FAST, 0, 1, 63, UNLIMITED), m.quote(FAST, 0, 1, 1024, 131_071))) {
            assertEquals(0, idle.hashes());
            assertEquals(0, idle.cwu());
            assertEquals(0, idle.eu());
            assertEquals(0, m.advance(idle, 0).coins());
        }
        assertEquals(0, m.progress());
    }

    @Test
    void quotesAreOneShotCellEndRemaindersAreNotBilledTwice() {
        var m = new PulseMining();
        var stale = m.quote(FAST, 0, 1, 1024, UNLIMITED);
        var first = m.quote(FAST, 2, 4, UNLIMITED, UNLIMITED);
        assertThrows(IllegalArgumentException.class, () -> new PulseMining().advance(first, 0));
        assertThrows(IllegalArgumentException.class, () -> m.advance(first, 3));
        m.advance(first, 0);
        assertThrows(IllegalArgumentException.class, () -> m.advance(first, 0));
        assertThrows(IllegalArgumentException.class, () -> m.advance(stale, 0));
        for (int i = 1; i < 6; i++) m.advance(m.quote(FAST, 2, 4, UNLIMITED, UNLIMITED), 0);
        var tail = m.quote(FAST, 2, 4, UNLIMITED, UNLIMITED);
        assertEquals(64, tail.hashes());
        assertEquals(64 * 16_384L, tail.cwu());
        assertEquals(64 * 524_288L, tail.eu());
        m.advance(tail, 0);
        assertEquals(2, m.cell());
        assertEquals(0, m.progress());
    }

    @Test
    void defaultSimulationMatchesAllThreePoliciesFromPaidTicksAcrossReloads() {
        for (int strategy : List.of(SAVE, FAST, TRACE)) {
            var m = new PulseMining();
            long energy = 0;
            int ticks = 0, hashes = 0;
            Result result;
            do {
                if (ticks % 17 == 0) m = load(m.save());
                var step = m.quote(strategy, 1, 2, 131_072, 33_554_432);
                assertTrue(step.hashes() > 0 && step.cwu() <= 131_072 && step.eu() <= 33_554_432);
                if (step.enhanced()) assertTrue(strategy == TRACE || m.cell() == 11 && strategy == FAST);
                energy += step.eu();
                hashes += step.hashes();
                result = m.advance(step, m.cell() / 4 % 3);
                ++ticks;
            } while (result.coins() == 0 && ticks <= 350);
            assertEquals(1, result.block());
            assertEquals(19_200, hashes);
            assertEquals(strategy == TRACE ? 350 : 300, ticks);
            assertEquals(List.of(12, 13, 15).get(strategy).intValue(), result.coins());
            assertEquals(List.of(5_033_164_800L, 5_452_595_200L, 6_710_886_400L).get(strategy).longValue(), energy);
            assertEquals(strategy == TRACE ? 5 : -1, result.chart());
            assertEquals(0, m.bonus());
            assertEquals(0, m.carry());
            assertEquals(1, m.cell());
            assertEquals(0, m.progress());
            assertEquals(-1, m.source(0));
        }
    }

    private static void until(PulseMining m, int target) {
        for (int i = 0; i < 84 && m.cell() != target; i++) {
            m.advance(m.quote(SAVE, 2, 4, UNLIMITED, UNLIMITED), 0);
        }
        assertEquals(target, m.cell());
    }

    private static void strengthen(PulseMining m, int source, int quantity) {
        int factor = switch (m.cell()) {
            case 3 -> 4;
            case 7 -> 1;
            case 11 -> 2;
            default -> throw new AssertionError();
        };
        while (quantity > 0) {
            var step = m.quote(TRACE, 2, 4, (long) quantity * cwuPerHash(2) * factor, UNLIMITED);
            assertTrue(step.enhanced() && step.hashes() > 0 && step.hashes() <= quantity);
            m.advance(step, source);
            quantity -= step.hashes();
        }
    }

    private static Result finish(PulseMining m) {
        until(m, 12);
        Result result = null;
        for (int i = 0; i < 7; i++) result = m.advance(m.quote(SAVE, 2, 4, UNLIMITED, UNLIMITED), 1);
        assertNotNull(result);
        return result;
    }

    @Test
    void partialPulsesCarryAcrossBlocksAndFallbackDoesNotClaimAColour() {
        var m = new PulseMining();
        until(m, 3);
        var low = m.quote(TRACE, 0, 1, 64, UNLIMITED);
        assertFalse(low.enhanced());
        assertEquals(1, low.hashes());
        m.advance(low, 1);
        assertEquals(-1, m.source(0));
        strengthen(m, 0, 1_599);
        assertEquals(new Result(12, -1, 1), finish(m));
        m = load(m.save());
        assertEquals(1_599, m.carry());
        until(m, 7);
        strengthen(m, 2, 1);
        assertEquals(1, m.bonus());
        assertEquals(0, m.carry());
        assertEquals(new Result(13, -1, 2), finish(load(m.save())));
    }

    @Test
    void chartRequiresEightyPercentOfEachPulseWithIndependentWeightedColoursAndStableTies() {
        for (int threshold : List.of(1_279, 1_280)) {
            var m = new PulseMining();
            until(m, 3);
            strengthen(m, 2, 800);
            strengthen(m, 1, 800);
            assertEquals(1, m.source(0));
            until(m, 7);
            strengthen(m, 2, 1_000);
            strengthen(m, 0, 280);
            m = load(m.save());
            assertEquals(2, m.source(1));
            assertEquals(1_280, m.enhanced(1));
            until(m, 11);
            strengthen(m, 0, threshold);
            assertEquals(new Result(14, threshold == 1_280 ? 15 : -1, 1), finish(m));
        }
    }

    @Test
    void incompatibleAndImpossibleProgressIsPreservedAndFrozen() {
        var machine = new PulseMining();
        var state = machine.save();
        assertEquals(state, load(state).save());
        for (var change : List.<Consumer<CompoundTag>>of(t -> t.remove("Series"), t -> t.putInt("Schema", 2),
                t -> t.putLong("Blocks", -1), t -> t.putInt("InitialCarry", 1), t -> t.putInt("Cell", 13),
                t -> t.putInt("Progress", 1_600), t -> t.putIntArray("Weights", new int[8]),
                t -> t.getIntArray("Weights")[0] = 1, t -> t.getIntArray("Weights")[1] = -1,
                t -> t.putString("Future", "preserve"))) {
            var broken = state.copy();
            change.accept(broken);
            var restored = load(broken);
            assertFalse(restored.valid());
            assertEquals(0, restored.quote(FAST, 2, 4, UNLIMITED, UNLIMITED).hashes());
            assertEquals(broken, restored.save());
        }
    }
}
