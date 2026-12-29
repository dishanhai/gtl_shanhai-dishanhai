package com.dishanhai.gt_shanhai.common.machine.part.cloud;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/** 山海：每個 Session 獨立續掃。切換查詢只重置游標，不能補發本 tick 的解碼額度。 */
final class StellarCloudPreviewBudget {
    private static final int COLD = 16, ROWS = 512, STEPS = 64, ORIGINALS = 2;
    // Server ticks, not dimension time. The catalog keeps counters only, never UI or player references.
    static final class Shared {
        private long tick = Long.MIN_VALUE;
        private int observers, shares, cold, rows, steps, originals;

        private int join(long at) {
            if (tick != at) {
                shares = tick + 1 == at ? Math.max(1, observers) : 1;
                observers = 0;
                tick = at;
                cold = COLD;
                rows = ROWS;
                steps = STEPS;
                originals = ORIGINALS;
            }
            return observers++;
        }

        private int share(int total, int order) {
            // Rotate remainders when there are more sessions than originals per tick.
            return total / shares + (Math.floorMod(tick + order, shares) < total % shares ? 1 : 0);
        }
    }

    private final List<UUID> matches = new ArrayList<>();
    private long tick = Long.MIN_VALUE;
    private Shared shared;
    private int cold, rows, steps, originals, cursor, heldCold, heldSteps;

    void begin(Shared pool, long at) {
        if (tick == at && shared == pool) return;
        shared = pool;
        tick = at;
        int order = pool.join(at);
        cold = pool.share(COLD, order);
        rows = pool.share(ROWS, order);
        steps = pool.share(STEPS, order);
        originals = pool.share(ORIGINALS, order);
        holdForPage(false);
    }

    private void begin(long at) {
        if (tick != at || shared == null) begin(shared == null ? new Shared() : shared, at);
    }

    void holdForPage(boolean reserve) {
        heldCold = reserve ? cold / 2 : 0;
        heldSteps = reserve ? steps / 2 : 0;
    }

    boolean take(long at) {
        begin(at);
        if (cold <= heldCold || shared.cold == 0) return false;
        cold--;
        shared.cold--;
        return true;
    }

    boolean canStep() { return steps > heldSteps && shared.steps > 0; }

    boolean step() {
        if (!canStep()) return false;
        steps--;
        shared.steps--;
        return true;
    }

    boolean original() {
        if (originals == 0 || shared.originals == 0) return false;
        originals--;
        shared.originals--;
        return true;
    }

    void restart() {
        cursor = 0;
        matches.clear();
    }

    int scanned() { return cursor; }

    List<UUID> scan(long at, List<UUID> ids, Predicate<UUID> cached, Function<UUID, Boolean> accepts) {
        visit(at, ids, cached, id -> {
            Boolean accepted = accepts.apply(id);
            if (Boolean.TRUE.equals(accepted)) matches.add(id);
            return accepted != null;
        });
        return matches;
    }

    void visit(long at, List<UUID> ids, Predicate<UUID> cached, Predicate<UUID> complete) {
        begin(at);
        while (cursor < ids.size() && rows > 0 && shared.rows > 0) {
            UUID id = ids.get(cursor);
            if (!cached.test(id) && !take(at)) break;
            rows--;
            shared.rows--;
            if (!complete.test(id)) break; // Still decoding the same original: never skip or reorder it.
            cursor++;
        }
    }
}
