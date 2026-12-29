package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftInspection.Condition;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Station;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Pulse;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Issue;

import javax.annotation.Nullable;
import java.util.List;

/** Per-project, in-memory evidence only. A transfer can change inventory without paying a single slot. */
final class HelioliftIndustrialObservation {
    private Pulse current;
    private Pulse paid;
    private long connection;
    private int selected = -1;
    private HelioliftProgram.Plan plan;

    void invalidate() { current = null; }

    void changed(Station station) {
        invalidate();
        var state = station.industry;
        state.reason("");
        if (station.connection != connection || state.selected() != selected || state.plans.get(selected) != plan) {
            paid = null;
            plan = null;
        }
    }

    @Nullable Pulse step(long now) {
        return current == null || now < current.tick() || now - current.tick() > 1 ? null : current;
    }

    @Nullable Pulse lastPaid(long now) {
        return paid != null && paid.tick() <= now ? paid : null;
    }

    void idle(long tick, Station station, Condition condition) {
        if (condition == Condition.UNCHECKED) {
            // No site inspection was requested while paused. Remove the previous scheduler's blocker.
            invalidate();
            station.industry.reason("");
            return;
        }
        station.industry.reason(condition == Condition.BUDGET ? "budget" : "site");
        current = new Pulse(tick, condition.name(), 0, 0, 0, null, 0, station.site.all, List.of());
    }

    void settle(long tick, Station station, int mask, int unknown, List<Issue> issues, Runnable settlement) {
        invalidate();
        var state = station.industry;
        int started = state.started(), done = state.totals.done;
        long before = state.totals.ticks;
        settlement.run();
        int parallel = Math.toIntExact(state.totals.ticks - before);
        current = new Pulse(tick, Condition.READY.name(), parallel, state.started() - started,
                state.totals.done - done, parallel == 0 ? null : state.lastPace(), mask, unknown, issues);
        if (parallel > 0) {
            paid = current;
            connection = station.connection;
            selected = state.selected();
            plan = state.plans.get(selected);
        }
    }
}
