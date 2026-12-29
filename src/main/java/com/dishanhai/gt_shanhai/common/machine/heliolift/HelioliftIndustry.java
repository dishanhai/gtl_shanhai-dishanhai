package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Station;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.*;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe.Family;
import net.minecraft.nbt.CompoundTag;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftIndustrialTotals.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftTariff.*;

/** The bound station owns plans, progress and ME receipts. The replaceable anchor owns none of them. */
final class HelioliftIndustry {
    static final Map<String, Boolean> MEDIA;
    static {
        var media = new LinkedHashMap<String, Boolean>();
        media.put(WATER, true);
        for (String key : List.of(COIL, MATRIX, STABILIZER, SYNC)) media.put(key, false);
        for (var recipe : HelioliftRecipe.all()) for (var output : recipe.outputs()) {
            Boolean previous = media.putIfAbsent(output.id(), output.fluid());
            require(previous == null || previous == output.fluid());
        }
        MEDIA = Map.copyOf(media);
    }

    record Job(int index, Group group, HelioliftRecipe recipe, int first) {}

    final HelioliftTariff price;
    final HelioliftIndustrialTotals totals = new HelioliftIndustrialTotals();
    final Map<Integer, Plan> plans = new LinkedHashMap<>();
    final Map<Integer, long[]> counts = new LinkedHashMap<>();
    final Map<String, Long> received = new LinkedHashMap<>();
    final Map<String, Long> returned = new LinkedHashMap<>();
    final Map<String, Long> delivered = new LinkedHashMap<>();
    final Map<String, Long> inputs = new LinkedHashMap<>();
    final Map<String, Long> outputs = new LinkedHashMap<>();
    final int[] work;
    private int selected = -1;
    private Mode mode = Mode.PAUSED;
    private List<Job> jobs = List.of();
    private String limit = "";
    private Pace lastPace = Pace.LEGACY;
    int cursor;
    boolean settling;

    HelioliftIndustry(HelioliftTariff price) {
        this.price = price;
        work = new int[price.getSlots()];
    }

    int selected() { return selected; }
    Mode mode() { return mode; }
    List<Job> jobs() { return jobs; }
    int active() {
        int active = 0;
        for (int progress : work) if (progress != 0) active++;
        return active;
    }
    int progress(int slot) { return work[slot]; }
    Pace lastPace() { return lastPace; }
    int atRisk() { return Arrays.stream(work).sum(); }
    int started() { return totals.used() + active(); }
    int credit() { return totals.packs * PACK - started(); }
    List<String> calibrated() { return totals.calibrations.keySet().stream().sorted().toList(); }
    long held() { return inputs.values().stream().mapToLong(Long::longValue).sum(); }
    long pending() { return outputs.values().stream().mapToLong(Long::longValue).sum(); }
    String limit() { return limit; }
    void reason(String key) { limit = key.isEmpty() ? "" : "gt_shanhai.heliolift.limit." + key; }

    boolean empty() { return inputs.isEmpty() && outputs.isEmpty() && active() == 0; }
    boolean needsTick(Station s) {
        return mode != Mode.PAUSED || s.export && !outputs.isEmpty() || s.refund && !inputs.isEmpty();
    }

    /** Returns true only when the running configuration has been replaced. */
    boolean savePlan(int slot, Plan plan) {
        var previous = plans.put(slot, plan);
        // A title change must not reopen completed batches or disturb the round-robin cursor.
        if (previous != null && previous.orders().equals(plan.orders())) return false;
        counts.put(slot, new long[plan.orders().size()]);
        if (slot != selected) return false;
        select(slot);
        return true;
    }

    void select(int slot) {
        selected = slot;
        cursor = 0;
        limit = "";
        var next = new ArrayList<Job>();
        if (slot >= 0) {
            var orders = plans.get(slot).orders();
            for (int i = 0; i < orders.size(); i++) {
                var order = orders.get(i);
                var process = HelioliftRecipe.find(order.recipe());
                for (var group : order.groups()) next.add(new Job(i, group, process, group.first(price.getBeams())));
            }
        }
        jobs = List.copyOf(next);
    }

    void pause() { mode = Mode.PAUSED; limit = ""; }

    boolean start(HelioliftAccount a, boolean drain) {
        if (selected < 0 || a.getMode() != Mode.PAUSED || a.getUpgrading() || a.getActive() != 0) return false;
        if (drain ? active() == 0 : active() == 0 && !canResume(a)) return false;
        mode = drain ? Mode.DRAIN : Mode.RUN;
        limit = "";
        return true;
    }

    boolean canResume(HelioliftAccount a) {
        var orders = plans.get(selected).orders();
        var done = counts.get(selected);
        for (int i = 0; i < orders.size(); i++) {
            var order = orders.get(i);
            var recipe = HelioliftRecipe.find(order.recipe());
            if (recipe.beams() <= a.getFree() && done[i] < order.batches(recipe)) return true;
        }
        return false;
    }

    private void setProgress(Job job, int progress) {
        int base = (job.group.layer() - 1) * price.getBeams();
        for (int m = job.group.mask(); m != 0; m &= m - 1) work[base + Integer.numberOfTrailingZeros(m)] = progress;
    }

    void retire() {
        require(mode == Mode.PAUSED);
        for (var job : jobs) {
            int progress = work[job.first];
            if (progress == 0) continue;
            totals.lostWork += (long) progress * job.recipe.beams();
            totals.lost += job.recipe.beams();
            add(totals.abandoned, job.recipe.id(), 1);
            setProgress(job, 0);
        }
    }

    void advance(Job job, Pace pace) {
        var r = job.recipe;
        int previous = work[job.first];
        int step = Math.min(DURATION, previous + pace.work());
        // A change of pace may leave a partial final step. It cannot prepay the next batch.
        totals.extraWork += (long) (step - previous - 1) * r.beams();
        lastPace = pace;
        if (previous == 0 && r.family() != Family.SEPARATION) {
            totals.coils = 1;
            if (r.family() == Family.RING) totals.rings = 1;
            totals.calibrations.put(r.id(), 1L);
        }
        if (step == DURATION) {
            counts.get(selected)[job.index]++;
            totals.done += r.beams();
            add(totals.completed, r.id(), 1);
            HelioliftIndustrialTotals.outputs(outputs, r, 1);
            step = 0;
        }
        setProgress(job, step);
    }

    /** Only the production adapter supplies the crash fence. Isolated ledger tests have no foreign state. */
    void tick(Station s, int mask, HelioliftIndustrialLink link, @Nullable HelioliftWork.Computation computation) {
        tick(s, mask, link, computation, () -> {});
    }

    boolean tick(Station s, int mask, HelioliftIndustrialLink link, @Nullable HelioliftWork.Computation computation,
                 Runnable fence) {
        require(s.industry == this && mask >= 0 && mask <= s.site.all);
        if (settling || s.exchange.busy() || selected < 0 || !needsTick(s)) return false;
        settling = true;
        try {
            return HelioliftDispatch.tick(s, mask, link, computation, fence);
        } finally {
            settling = false;
        }
    }

    static long capacity(HelioliftRecipe recipe, int unlocked, int width) {
        int beams = recipe.beams();
        int groups = (unlocked / width) * (width / beams);
        if (beams == 1) groups = unlocked;
        else if (beams == 2) {
            int remainder = unlocked % width;
            groups += Math.min(width == 6 ? 2 : 3, Math.max(0, remainder - width / 2 + 1));
        } else if (beams == 4 && unlocked % width >= 5) groups++;
        return 2L * groups;
    }

    /** The largest compatible two-wave reservation for a material shared by multiple recipes. */
    Map<String, Long> outputLimits(int unlocked) {
        var limits = new LinkedHashMap<String, Long>();
        for (var recipe : HelioliftRecipe.all()) {
            if (recipe.minimum().ordinal() > price.getTier().ordinal()) continue;
            long n = capacity(recipe, unlocked, price.getBeams());
            for (var product : recipe.outputs()) limits.merge(product.id(), product.amount() * n, Math::max);
        }
        return limits;
    }

    private void checkBalances(HelioliftAccount a, Map<String, Long> reserved) {
        var spent = totals.supplies(price, active());
        merge(spent, returned);
        merge(spent, inputs);
        require(received.equals(spent));
        var made = new LinkedHashMap<>(delivered);
        merge(made, outputs);
        require(made.equals(totals.produced()));
        var limits = outputLimits(a.getUnlocked());
        merge(reserved, outputs);
        reserved.forEach((key, count) -> require(count <= limits.getOrDefault(key, 0L)));
        var inputLimits = new LinkedHashMap<String, Long>();
        inputLimits.put(WATER, water(price.getTier()) * a.getUnlocked());
        inputLimits.put(STABILIZER, (a.getUnlocked() + PACK - 1L) / PACK);
        inputLimits.put(COIL, 1L);
        inputLimits.put(SYNC, price.getTier() == HelioliftLayout.Tier.O ? 1L : 0L);
        for (var r : HelioliftRecipe.all()) {
            if (r.minimum().ordinal() > price.getTier().ordinal() || r.family() == Family.SEPARATION) continue;
            add(inputLimits, MATRIX, 1);
            for (var p : r.outputs()) add(inputLimits, p.id(), sample(p));
        }
        for (var key : received.keySet()) require(inputLimits.getOrDefault(key, 0L) > 0);
        inputs.forEach((key, n) -> require(n > 0 && n <= inputLimits.getOrDefault(key, 0L)));
    }

    void check(HelioliftAccount a) {
        require(!settling && a.getPrice() == price && a.getFree() == a.getGrant() - a.getStarted() - started());
        require(!plans.isEmpty() && plans.size() <= 8 && counts.keySet().equals(plans.keySet()));
        require(selected == -1 || plans.containsKey(selected));
        require(mode != Mode.UPGRADE && (selected >= 0 ? a.getMode() == Mode.PAUSED && !a.getUpgrading()
                && a.getActive() == 0 && !a.needsOutput() : mode == Mode.PAUSED && empty()));
        require(cursor >= 0 && cursor < Math.max(1, jobs.size()));
        require(mode != Mode.DRAIN || active() > 0);
        require(mode != Mode.RUN || active() > 0 || canResume(a));
        var active = new LinkedHashMap<String, Long>();
        var reserved = new LinkedHashMap<String, Long>();
        int[] running = new int[96];
        int slots = 0;
        for (var job : jobs) {
            int progress = work[job.first];
            require(progress >= 0 && progress < DURATION);
            int base = (job.group.layer() - 1) * price.getBeams();
            for (int m = job.group.mask(); m != 0; m &= m - 1)
                require(work[base + Integer.numberOfTrailingZeros(m)] == progress);
            if (progress == 0) continue;
            running[job.index]++;
            slots += job.recipe.beams();
            add(active, job.recipe.id(), 1);
            HelioliftIndustrialTotals.outputs(reserved, job.recipe, 1);
        }
        require(slots == active());
        var counted = new LinkedHashMap<String, Long>();
        plans.forEach((slot, plan) -> {
            var done = counts.get(slot);
            require(slot >= 0 && slot < 8 && valid(plan, price.getTier(), a.getUnlocked()) && done.length == plan.orders().size());
            for (int i = 0; i < done.length; i++) {
                var order = plan.orders().get(i);
                var recipe = HelioliftRecipe.find(order.recipe());
                require(done[i] >= 0 && done[i] <= price.getQuota()
                        && done[i] + (slot == selected ? running[i] : 0) <= order.batches(recipe));
                add(counted, recipe.id(), done[i]);
            }
        });
        counted.forEach((key, count) -> require(count <= totals.completed.getOrDefault(key, 0L)));
        totals.check(price, 1, active, false, work);
        checkBalances(a, reserved);
    }

    CompoundTag save(HelioliftAccount account) {
        check(account);
        return HelioliftPlanData.write(this);
    }

    void restore(int slot, Mode saved, int next) {
        select(slot);
        mode = saved;
        cursor = next;
    }
}
