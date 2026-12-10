package com.dishanhai.gt_shanhai.common.machine.part;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class StellarItemReservationPlanTest {

    private static StellarItemReservationPlan.Demand<List<Integer>> need(long count, Integer... options) {
        return new StellarItemReservationPlan.Demand<>(List.of(options), count);
    }

    private static List<Integer> select(List<StellarItemReservationPlan.Demand<List<Integer>>> demands,
            Map<Integer, Long> internal, Map<Integer, Long> external) {
        return StellarItemReservationPlan.select(demands, List::iterator,
                key -> internal.getOrDefault(key, 0L), key -> external.getOrDefault(key, 0L));
    }

    @Test void sharedKeysAreBudgetedByQuantityWithoutMutatingEitherProvider() {
        var demands = List.of(need(1, 1, 2), need(1, 1));
        var internal = new HashMap<>(Map.of(1, 1L));
        assertNull(select(demands, internal, Map.of()));
        assertEquals(Map.of(1, 1L), internal);
        var network = new HashMap<>(Map.of(1, 1L));
        assertEquals(List.of(1, 1), select(demands, internal, network));
        assertEquals(Map.of(1, 1L), internal);
        assertEquals(Map.of(1, 1L), network);
        assertEquals(List.of(1, 1), select(demands, Map.of(1, 2L), Map.of()));
    }

    @Test void usesDifferentLegalKeysOnConflictAndKeepsGreedyChoiceWhenItWorks() {
        var capacity = Map.of(1, 1L, 2, 1L, 3, 1L);
        assertEquals(List.of(2, 1), select(List.of(need(1, 1, 2), need(1, 1)), capacity, Map.of()));
        assertEquals(List.of(1, 2), select(List.of(need(1, 1, 3), need(1, 2)), capacity, Map.of()));
        assertEquals(List.of(2, 3, 1),
                select(List.of(need(1, 1, 2), need(1, 2, 3), need(1, 1)), capacity, Map.of()));
        assertNull(select(List.of(need(2, 1, 2)), capacity, Map.of()), "one ingredient cannot blend unlike AE keys");
    }

    @Test void independentLongBucketsDoNotTruncateLegitimateSharedCapacity() {
        long max = Long.MAX_VALUE;
        var demands = List.of(need(max, 1), need(max, 1));
        assertEquals(List.of(1, 1), select(demands, Map.of(1, max), Map.of(1, max)));
        assertNull(select(demands, Map.of(1, max), Map.of(1, max - 1)));
        assertNull(select(List.of(need(max, 1), need(1, 1)), Map.of(1, max), Map.of()));
    }

    @Test void capacityIsSampledOncePerKeyEvenWhenABranchIsReconsidered() {
        var reads = new HashMap<Integer, Integer>();
        var keys = StellarItemReservationPlan.select(List.of(need(1, 1, 1, 2), need(1, 1)), List::iterator,
                key -> 0, key -> {
                    reads.merge(key, 1, Integer::sum);
                    return 1;
                });
        assertEquals(List.of(2, 1), keys);
        assertEquals(Map.of(1, 1, 2, 1), reads);
    }

    @Test void firstPassCanScanALargeTagButAlternateWorkIsCapped() {
        int extreme = 6_000;
        var items = IntStream.range(1, extreme + 1).boxed().toList();
        var total = new AtomicInteger();
        assertEquals(List.of(extreme), StellarItemReservationPlan.select(
                List.of(new StellarItemReservationPlan.Demand<>(items, 1)), keys -> counted(keys, total),
                key -> key == extreme ? 1 : 0, key -> 0));
        assertEquals(extreme, total.get());

        var alternatives = new AtomicInteger();
        assertNull(StellarItemReservationPlan.select(
                List.of(new StellarItemReservationPlan.Demand<>(items, 1), need(1, 0)),
                keys -> counted(keys, alternatives), key -> key > 0 ? 1 : 0, key -> 0));
        assertEquals(StellarItemReservationPlan.ALTERNATIVE_CANDIDATE_BUDGET + 2, alternatives.get());
    }

    @Test void exhaustiveSmallAllocationsAgreeWithIndependentFeasibilityCheck() {
        var choices = List.of(List.of(1), List.of(2), List.of(1, 2));
        for (int a = 0; a <= 2; a++) {
            for (int b = 0; b <= 2; b++) {
                for (int variant = 0; variant < 27; variant++) {
                    var keys = List.of(choices.get(variant % 3), choices.get(variant / 3 % 3), choices.get(variant / 9));
                    for (int weights = 0; weights < 8; weights++) {
                        var demands = List.of(
                                new StellarItemReservationPlan.Demand<>(keys.get(0), 1L + (weights & 1)),
                                new StellarItemReservationPlan.Demand<>(keys.get(1), 1L + ((weights >>> 1) & 1)),
                                new StellarItemReservationPlan.Demand<>(keys.get(2), 1L + ((weights >>> 2) & 1)));
                        boolean feasible = false;
                        for (int p : keys.get(0)) for (int q : keys.get(1)) for (int r : keys.get(2)) {
                            long costA = (p == 1 ? demands.get(0).amount() : 0)
                                       + (q == 1 ? demands.get(1).amount() : 0)
                                       + (r == 1 ? demands.get(2).amount() : 0);
                            long total = demands.get(0).amount() + demands.get(1).amount() + demands.get(2).amount();
                            if (costA <= a && total - costA <= b) feasible = true;
                        }
                        var result = select(demands, Map.of(1, (long) a), Map.of(2, (long) b));
                        assertEquals(feasible, result != null);
                        if (result == null) continue;
                        long[] spent = new long[3];
                        for (int row = 0; row < result.size(); row++) {
                            assertTrue(keys.get(row).contains(result.get(row)));
                            spent[result.get(row)] += demands.get(row).amount();
                        }
                        assertEquals(3, result.size());
                        assertTrue(spent[1] <= a && spent[2] <= b);
                    }
                }
            }
        }
    }

    private static Iterator<Integer> counted(List<Integer> keys, AtomicInteger count) {
        var delegate = keys.iterator();
        return new Iterator<>() {
            @Override public boolean hasNext() { return delegate.hasNext(); }
            @Override public Integer next() { count.incrementAndGet(); return delegate.next(); }
        };
    }
}
