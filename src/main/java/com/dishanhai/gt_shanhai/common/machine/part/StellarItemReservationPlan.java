package com.dishanhai.gt_shanhai.common.machine.part;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.ToLongFunction;

/** Plans an item debit against observed capacities without writing either inventory or the recipe's remaining inputs. */
final class StellarItemReservationPlan {
    static final int ALTERNATIVE_CANDIDATE_BUDGET = 1_024;

    private StellarItemReservationPlan() {}

    record Demand<D>(D requirement, long amount) {
        Demand {
            if (amount <= 0) throw new IllegalArgumentException("Expected a positive item demand");
        }
    }

    /**
     * Keep the old first-choice order while it works. After a conflict, try alternative assignments within
     * a fixed search budget. A result uses one key per demand (internal + ME for that key only).
     */
    static <D, K> @Nullable List<K> select(List<Demand<D>> demands, Function<D, Iterator<K>> candidates,
            ToLongFunction<K> internal, ToLongFunction<K> network) {
        var remaining = new HashMap<K, Balance>();
        var frames = new ArrayList<Choices<K>>(demands.size());
        var selections = new ArrayList<Selection<K>>(demands.size());
        int alternatives = -1; // The normal straight-line scan keeps its existing unbounded-by-search-budget order.

        search:
        while (selections.size() < demands.size()) {
            int index = selections.size();
            var demand = demands.get(index);
            if (frames.size() == index) {
                frames.add(new Choices<>(candidates.apply(demand.requirement()), new HashSet<>()));
            }
            var choices = frames.get(index);
            while (choices.keys().hasNext()) {
                if (alternatives == 0) return null;
                if (alternatives > 0) alternatives--;
                K key = choices.keys().next();
                if (!choices.tried().add(key)) continue;
                Balance before = remaining.computeIfAbsent(key, candidate ->
                        new Balance(Math.max(0, internal.applyAsLong(candidate)), Math.max(0, network.applyAsLong(candidate))));
                Balance after = before.reserve(demand.amount());
                if (after == null) continue;
                remaining.put(key, after);
                selections.add(new Selection<>(key, before));
                continue search;
            }

            if (index == 0) return null;
            if (alternatives < 0) alternatives = ALTERNATIVE_CANDIDATE_BUDGET;
            frames.removeLast();
            var previous = selections.removeLast();
            remaining.put(previous.key(), previous.before());
        }

        return selections.stream().map(Selection::key).toList();
    }

    private record Choices<K>(Iterator<K> keys, Set<K> tried) {}

    private record Selection<K>(K key, Balance before) {}

    private record Balance(long local, long stock) {
        @Nullable Balance reserve(long amount) {
            long fromLocal = Math.min(local, amount);
            long fromStock = amount - fromLocal;
            // Keep the two buckets separate: their combined capacity can exceed Long.MAX_VALUE.
            return fromStock > stock ? null : new Balance(local - fromLocal, stock - fromStock);
        }
    }
}
