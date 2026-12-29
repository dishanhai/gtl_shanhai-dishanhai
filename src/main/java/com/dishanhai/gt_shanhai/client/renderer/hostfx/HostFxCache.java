package com.dishanhai.gt_shanhai.client.renderer.hostfx;

import net.minecraft.core.Direction;

import java.util.LinkedHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Render-thread LRU. Mutating a ledger invalidates only that controller. */
final class HostFxCache<T> {
    private record Entry<T>(Direction facing, T value) {}

    private final LinkedHashMap<Long, Entry<T>> entries = new LinkedHashMap<>(8, .75f, true);
    private final int limit;
    private final Consumer<T> release;

    HostFxCache(int limit, Consumer<T> release) {
        if (limit < 1) throw new IllegalArgumentException("limit");
        this.limit = limit;
        this.release = release;
    }

    /** Check before hiding real blocks. Live ledgers retain their slots until the controller disappears. */
    boolean admits(long host) {
        return entries.size() < limit || entries.containsKey(host);
    }

    T acquire(long host, Direction facing, Supplier<T> bake) {
        var old = entries.get(host);
        if (old != null && old.facing() == facing) return old.value();
        invalidate(host);
        if (entries.size() >= limit) invalidate(entries.firstEntry().getKey());
        var value = bake.get();
        entries.put(host, new Entry<>(facing, value));
        return value;
    }

    void invalidate(long host) {
        var previous = entries.remove(host);
        if (previous != null) release.accept(previous.value());
    }

    void clear() {
        while (!entries.isEmpty()) invalidate(entries.firstEntry().getKey());
    }
}
