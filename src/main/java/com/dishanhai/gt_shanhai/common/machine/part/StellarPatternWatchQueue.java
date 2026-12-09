package com.dishanhai.gt_shanhai.common.machine.part;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/** A replacement is removed from its old tick bucket immediately; no stale watches or idle full scans. */
final class StellarPatternWatchQueue<K, T> {
    private final Map<K, Long> ticks = new HashMap<>();
    private final NavigableMap<Long, Map<K, T>> byTick = new TreeMap<>();

    synchronized void put(K key, T value, long dueTick) {
        Long previous = ticks.put(key, dueTick);
        if (previous != null && previous != dueTick) {
            var bucket = byTick.get(previous);
            bucket.remove(key);
            if (bucket.isEmpty()) byTick.remove(previous);
        }
        byTick.computeIfAbsent(dueTick, ignored -> new LinkedHashMap<>()).put(key, value);
    }

    synchronized void putIfAbsent(K key, T value, long dueTick) {
        if (!ticks.containsKey(key)) put(key, value, dueTick);
    }

    synchronized List<T> ready(long now) {
        if (byTick.isEmpty() || byTick.firstKey() > now) return List.of();
        List<T> ready = new ArrayList<>();
        while (!byTick.isEmpty() && byTick.firstKey() <= now) {
            var bucket = byTick.pollFirstEntry().getValue();
            bucket.forEach((key, value) -> { ticks.remove(key); ready.add(value); });
        }
        return ready;
    }

    synchronized void clear() { ticks.clear(); byTick.clear(); }
}
