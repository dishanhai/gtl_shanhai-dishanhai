package com.dishanhai.gt_shanhai.common.machine.part;

import it.unimi.dsi.fastutil.objects.Object2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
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

    @Test void shortSecondPullRefundsOnlyConfirmedAmountsAndPreservesLocalAndLeftForRetry() {
        var left = new Object2LongLinkedOpenHashMap<String>();
        left.put("a", 3L);
        left.put("b", 4L);
        var local = new Object2LongOpenHashMap<String>();
        local.put("a", 1L);
        var network = new Object2LongOpenHashMap<String>();
        network.put("a", 2L);
        network.put("b", 1L);
        var returns = new Object2LongOpenHashMap<String>();
        var refreshes = new java.util.ArrayList<String>();
        var original = left.clone();
        assertFalse(StellarItemReservationPlan.consume(left, local, k -> List.of(k).iterator(),
                k -> 4L, (k, amount) -> {
                    assertEquals(original, left);
                    assertEquals(1L, local.getLong("a"));
                    long supplied = Math.min(amount, network.getLong(k));
                    network.addTo(k, -supplied);
                    return supplied;
                }, refreshes::add, returns::putAll));
        assertEquals(Map.of("a", 2L, "b", 1L), returns);
        assertEquals(List.of("a", "b"), refreshes);
        assertEquals(0, network.getLong("a") + network.getLong("b"));
        assertEquals(original, left);
        assertEquals(Map.of("a", 1L), local);

        // A refused refund remains in the buffer, not in the slot and not in the ME snapshot.
        assertFalse(StellarItemReservationPlan.consume(left, local, k -> List.of(k).iterator(),
                network::getLong, (k, n) -> fail(), k -> fail(), unused -> fail()));
        assertEquals(original, left);
        network.putAll(returns);
        returns.clear();
        network.addTo("b", 3L);
        assertTrue(StellarItemReservationPlan.consume(left, local, k -> List.of(k).iterator(),
                network::getLong, (k, n) -> network.removeLong(k), refreshes::add, unused -> fail()));
        assertTrue(left.isEmpty());
        assertTrue(local.isEmpty());
        assertTrue(network.isEmpty());
    }

    @Test void partialReceiptIsRetainedIfARefreshIsInterruptedOrTheSlotChanges() {
        for (boolean interrupted : List.of(true, false)) {
            var left = new Object2LongOpenHashMap<String>();
            left.put("item", 5L);
            var local = new Object2LongOpenHashMap<String>();
            local.put("item", 2L);
            var returns = new Object2LongOpenHashMap<String>();
            java.util.function.BooleanSupplier run = () -> StellarItemReservationPlan.consume(
                    left, local, k -> List.of(k).iterator(), k -> 3L, (k, n) -> n, k -> {
                        if (interrupted) throw new IllegalStateException("grid unloaded");
                        local.removeLong(k);
                    }, returns::putAll);
            if (interrupted) assertThrows(IllegalStateException.class, run::getAsBoolean);
            else assertFalse(run.getAsBoolean());
            assertEquals(Map.of("item", 3L), returns);
            assertEquals(Map.of("item", 5L), left);
            assertEquals(interrupted ? 2L : 0L, local.getLong("item"));
        }
    }

    @Test void repeatedKeyUsesOneNetworkRequestAndIndependentLongSizedBuckets() {
        var left = new Object2LongLinkedOpenHashMap<String>();
        left.put("ore", Long.MAX_VALUE);
        left.put("dust", 2L);
        left.put("tag", Long.MAX_VALUE - 2);
        left.put("empty", 0L);
        var local = new Object2LongOpenHashMap<String>();
        local.put("key", Long.MAX_VALUE);
        var pulls = new AtomicInteger();
        assertTrue(StellarItemReservationPlan.consume(left, local, k -> List.of("key").iterator(), k -> Long.MAX_VALUE,
                (k, amount) -> {
                    assertEquals(1, pulls.incrementAndGet());
                    assertEquals(Long.MAX_VALUE, amount.longValue());
                    assertEquals(Long.MAX_VALUE, local.getLong(k));
                    return amount;
                }, k -> assertEquals("key", k), unused -> fail()));
        assertEquals(1, pulls.get());
        assertTrue(left.isEmpty());
        assertTrue(local.isEmpty());
    }

    @Test void inventoryShrinkDuringSimulationCannotOverflowACombinedRequest() {
        var left = new Object2LongLinkedOpenHashMap<String>();
        left.put("ore", Long.MAX_VALUE);
        left.put("tag", 1L);
        var local = new Object2LongOpenHashMap<String>();
        local.put("key", 1L);
        assertFalse(StellarItemReservationPlan.consume(left, local, k -> List.of("key").iterator(), k -> {
            local.removeLong(k);
            return Long.MAX_VALUE;
        }, (key, amount) -> fail("wrapped count reached ME"), key -> fail(), unused -> fail()));
        assertEquals(Map.of("ore", Long.MAX_VALUE, "tag", 1L), left);
    }

    @Test void failedPlanAndFailedPullNeverDebitTheLocalSide() {
        var left = new Object2LongLinkedOpenHashMap<String>();
        left.put("ore", 2L);
        left.put("tag", 2L);
        var local = new Object2LongOpenHashMap<String>();
        local.put("key", 3L);
        for (long observed : List.of(0L, 1L)) {
            var refreshes = new AtomicInteger();
            assertFalse(StellarItemReservationPlan.consume(left, local, k -> List.of("key").iterator(),
                    k -> observed, (k, amount) -> 0L, k -> refreshes.incrementAndGet(), unused -> fail()));
            assertEquals(observed, refreshes.get());
            assertEquals(Map.of("key", 3L), local);
            assertEquals(Map.of("ore", 2L, "tag", 2L), left);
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
