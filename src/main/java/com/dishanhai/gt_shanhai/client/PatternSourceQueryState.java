package com.dishanhai.gt_shanhai.client;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** Main-thread cache for one crafting screen and selected CPU. */
final class PatternSourceQueryState<K, V> {
    private static final long REQUEST_INTERVAL = TimeUnit.MILLISECONDS.toNanos(350);
    private static final long REQUEST_TIMEOUT = TimeUnit.SECONDS.toNanos(2);
    private static final long MATCH_TTL = TimeUnit.SECONDS.toNanos(30);
    private static final long MISS_TTL = TimeUnit.SECONDS.toNanos(3);
    private static final int MAX_CACHE = 1024;
    private final Map<K, Result<V>> results = new LinkedHashMap<>();
    private List<K> pending = List.of();
    private long nextPoll;
    private boolean polled;
    private long expires;
    private long requestId;
    private long sequence;

    private record Result<V>(V value, long expires) {}

    void reset() {
        results.clear();
        pending = List.of();
        polled = false;
        // Never reuse a sequence when switching screens/CPU/world.
    }

    boolean shouldPoll(long now) {
        if (!pending.isEmpty() && now - expires < 0) return false;
        if (polled && now - nextPoll < 0) return false;
        pending = List.of();
        nextPoll = now + REQUEST_INTERVAL;
        polled = true;
        return true;
    }

    boolean known(K key, long now) {
        Result<V> r = results.get(key);
        if (r == null) return false;
        if (now - r.expires() < 0) return true;
        results.remove(key);
        return false;
    }

    V get(K key, long now) {
        return known(key, now) ? results.get(key).value() : null;
    }

    long start(List<K> keys, long now) {
        pending = List.copyOf(keys);
        expires = now + REQUEST_TIMEOUT;
        requestId = ++sequence;
        return requestId;
    }

    boolean accepts(long id, long now) {
        return !pending.isEmpty() && requestId == id && now - expires < 0;
    }

    void finish(long id, Map<K, V> matches, long now) {
        if (!accepts(id, now)) return;
        for (K key : pending) {
            V match = matches.get(key);
            results.remove(key);
            results.put(key, new Result<>(match, now + (match == null ? MISS_TTL : MATCH_TTL)));
        }
        pending = List.of();
        while (results.size() > MAX_CACHE) {
            var it = results.keySet().iterator();
            it.next();
            it.remove();
        }
    }
}
