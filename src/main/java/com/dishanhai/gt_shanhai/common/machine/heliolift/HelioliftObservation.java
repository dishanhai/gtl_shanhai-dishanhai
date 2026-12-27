package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftInspection.Condition;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.*;

import java.util.EnumSet;
import java.util.List;

/** Ephemeral per-project evidence, never part of the account, journal or selection algorithm. */
final class HelioliftObservation {
    private Sample current;
    private Step lastPaid;

    void invalidate() { current = null; }

    Sample read(long now, int all) {
        if (current == null || current.step().tick() > now || now - current.step().tick() > 1)
            return barrier(Condition.UNCHECKED, all);
        return current;
    }

    Sample barrier(Condition condition, int all) {
        return new Sample(condition.name(), 0, all, List.of(), null, lastPaid, null, null,
                List.of(reason(condition)));
    }

    static Limit reason(Condition condition) {
        return condition == Condition.RECOVERY ? Limit.RECEIPT : Limit.valueOf(condition.name());
    }

    void idle(long tick, Condition condition, int all, boolean paused) {
        var step = new Step(tick, Kind.NONE, 0, 0, 0, 0, 0, 0);
        current = new Sample(condition.name(), 0, all, List.of(), step, lastPaid, null, null,
                List.of(paused ? Limit.PAUSED : reason(condition)));
    }

    void settle(long tick, HelioliftStore store, HelioliftLedger.Station station, int mask, int unknown,
                List<Issue> issues, boolean registered, HelioliftWork.Computation source) {
        var a = station.account;
        var before = a.getMode();
        int starts = a.getStarted(), finished = a.getDone();
        long paid = a.getProductionTicks(), computation = a.getComputationSpent();
        var limits = EnumSet.noneOf(Limit.class);
        long eu = 0;
        if (mask == 0) {
            limits.add(unknown == 0 ? Limit.NO_OPEN_PATH : Limit.PATH_UNKNOWN);
        } else if (!registered) {
            limits.add(Limit.REGISTRY);
        } else {
            eu = HelioliftWork.advance(store, station, store.sequence() + 1, mask, source, limits);
            if (unknown != 0) limits.add(Limit.PATH_UNKNOWN);
            if (before == Mode.UPGRADE && mask != station.site.all) limits.add(Limit.NEED_ALL_PATHS);
            if (before != Mode.UPGRADE && (mask & ((1 << Math.min(a.getUnlocked(), a.getPrice().getBeams())) - 1)) == 0)
                limits.add(Limit.NO_OPEN_PATH);
        }
        int parallel = Math.toIntExact(a.getProductionTicks() - paid);
        var kind = eu == 0 ? Kind.NONE : parallel > 0 ? Kind.WORK : Kind.BUILD;
        var step = new Step(tick, kind, parallel, a.getStarted() - starts, a.getDone() - finished,
                eu, parallel == 0 ? 0 : eu / HelioliftTariff.UNIT, a.getComputationSpent() - computation);
        if (kind != Kind.NONE) lastPaid = step;
        else if (limits.isEmpty()) limits.add(Limit.UNRESOLVED);
        AutoPause pause = null;
        if (before != a.getMode() && a.getMode() == Mode.PAUSED) {
            pause = switch (before) {
                case UPGRADE -> AutoPause.TARGET_REACHED;
                case DRAIN -> AutoPause.DRAIN_COMPLETE;
                default -> AutoPause.QUOTA_EXHAUSTED;
            };
        }
        if (before == Mode.DRAIN && pause == null) limits.add(Limit.DRAIN_ONLY);
        current = new Sample(Condition.READY.name(), mask, unknown, issues, step, lastPaid,
                pause == null ? null : before, pause, List.copyOf(limits));
    }
}
