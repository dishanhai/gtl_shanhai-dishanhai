package com.dishanhai.gt_shanhai.common.machine.part;

import it.unimi.dsi.fastutil.objects.Object2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongMaps;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.ToLongBiFunction;
import java.util.function.ToLongFunction;

/** Reserve whole AE keys before committing a recipe's physical item inputs. */
final class StellarItemReservationPlan {
    static final int ALTERNATIVE_CANDIDATE_BUDGET = 1_024;

    private StellarItemReservationPlan() {}

    record Demand<D>(D requirement, long amount) {
        Demand {
            if (amount <= 0) throw new IllegalArgumentException("Expected a positive item demand");
        }
    }

    /**
     * SIMULATE is an observation, not a lock. Debit ME first, once per selected key, keeping its
     * actual replies until all requests succeed. No slot or recipe input is touched on a short pull.
     */
    static <D, K> boolean consume(Object2LongMap<D> left, Object2LongMap<K> internal,
            Function<D, Iterator<K>> candidates, ToLongFunction<K> available, ToLongBiFunction<K, Long> pull,
            Consumer<K> refresh, Consumer<Object2LongOpenHashMap<K>> refund) {
        var demands = new ArrayList<Demand<D>>(left.size());
        var iterator = Object2LongMaps.fastIterator(left);
        while (iterator.hasNext()) {
            var entry = iterator.next();
            if (entry.getLongValue() > 0) demands.add(new Demand<>(entry.getKey(), entry.getLongValue()));
        }
        var keys = select(demands, candidates, internal::getLong, available);
        if (keys == null) return false;

        var local = new Object2LongOpenHashMap<K>();
        var network = new Object2LongLinkedOpenHashMap<K>();
        for (int i = 0; i < keys.size(); i++) {
            K key = keys.get(i);
            long amount = demands.get(i).amount();
            long stock = Math.max(0, internal.getLong(key)) - local.getLong(key);
            if (stock < 0) return false;
            long used = Math.min(stock, amount);
            if (used > 0) local.addTo(key, used);
            long external = amount - used;
            if (external > Long.MAX_VALUE - network.getLong(key)) return false;
            if (external > 0) network.addTo(key, external);
        }

        if (!network.isEmpty()) {
            var pulled = new Object2LongOpenHashMap<K>();
            boolean ready = false;
            try {
                for (var request : network.object2LongEntrySet()) {
                    K key = request.getKey();
                    long actual = pull.applyAsLong(key, request.getLongValue());
                    if (actual > 0) pulled.put(key, actual);
                    refresh.accept(key);
                    if (actual != request.getLongValue()) return false;
                }
                // ME handlers may have re-entered the machine while accepting the requests.
                for (var debit : local.object2LongEntrySet()) {
                    if (internal.getLong(debit.getKey()) < debit.getLongValue()) return false;
                }
                ready = true;
            } finally {
                if (!ready && !pulled.isEmpty()) refund.accept(pulled);
            }
        }
        for (var debit : local.object2LongEntrySet()) {
            K key = debit.getKey();
            long remaining = internal.getLong(key) - debit.getLongValue();
            if (remaining == 0) internal.removeLong(key); else internal.put(key, remaining);
        }
        left.clear();
        return true;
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
