package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftInspection.Condition;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Star;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Station;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.View;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe.Family;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Fault;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Issue;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Port;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.LIMIT;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftTariff.*;

/** Machine v4. The 21 completion bits never include draft edits. A mask of -1 denotes a legacy station. */
public record HelioliftMachineState(Target target, long connection, long frame, long sampledAt,
                                    int calibrationTarget, long paidConstruction, boolean refund,
                                    Map<String, Long> balances, Map<String, Port> ports, @Nullable Industrial industrial,
                                    int branches) {
    public HelioliftMachineState(Target target, long connection, long frame, long sampledAt, int calibrationTarget,
                                 long paidConstruction, boolean refund, Map<String, Long> balances, Map<String, Port> ports,
                                 @Nullable Industrial industrial) {
        this(target, connection, frame, sampledAt, calibrationTarget, paidConstruction, refund, balances, ports,
                industrial, -1);
    }

    public boolean unified() { return branches >= 0; }
    private static final String LIMIT_PREFIX = "gt_shanhai.heliolift.limit.";
    private static final Set<String> REASONS = Set.of("beam", "cap", "cwu", "energy", "quota", "missing", "input",
            "output", "stock", "water", "stabilizer", "coil", "matrix", "sync", "sample", "held", "site", "budget");

    public HelioliftMachineState {
        balances = Map.copyOf(balances);
        ports = Map.copyOf(ports);
    }

    public record Target(UUID serverSession, UUID project, long generation, ResourceLocation dimension, BlockPos anchor) {
        public Target {
            anchor = anchor.immutable();
            check(valid(serverSession) && valid(project) && generation > 0 && generation <= LIMIT);
            check(dimension != null && dimension.toString().length() <= 256 && !dimension.getPath().isEmpty());
            check(BlockPos.of(anchor.asLong()).equals(anchor) && Math.abs((long) anchor.getX()) <= 30_000_000
                    && Math.abs((long) anchor.getZ()) <= 30_000_000);
        }
    }

    /** Only paid slot-ticks count towards expenses. A saved resonance link alone grants no work. */
    public record Industrial(long paidSlots, long extraWork, int done, int lost, int credit, boolean coil, boolean sync,
                             boolean harvesterLinked, Map<String, Stock> stock, @Nullable Pulse step, @Nullable Pulse lastPaid) {
        public Industrial { stock = Map.copyOf(stock); }
    }

    /** One untagged registry resource. Inputs and products can share an ID but keep separate receipts. */
    public record Stock(boolean fluid, long received, long spent, long returned, long balance,
                        long capacity, long reserved, long waiting, long delivered) {}

    /** One real server inspection. All work counts use slots, including multi-beam orders. */
    public record Pulse(long tick, String condition, int parallel, int starts, int finished, @Nullable Pace pace,
                        int openMask, int unknownMask, List<Issue> issues) {
        public Pulse {
            issues = List.copyOf(issues);
            check((parallel > 0) == (pace != null));
        }
    }

    static Target target(HelioliftProduction runtime, Station station) {
        return new Target(runtime.sessionId, station.id, station.generation, station.site.dimension, station.site.anchor);
    }

    static HelioliftMachineState project(HelioliftProduction runtime, ServerLevel level, Star star) {
        var station = star.station;
        var ports = new HashMap<String, Port>();
        for (var role : HelioliftSite.Port.values()) {
            var offset = station.site.ports.get(role).subtract(station.site.center);
            ports.put(role.name(), new Port(HelioliftStatusService.portState(level, station, role), offset, role.outside));
        }
        return project(target(runtime, station), station, runtime.nextFrame(), runtime.now(), ports,
                runtime.industrialObservation(station));
    }

    static HelioliftMachineState project(Target target, Station station, long frame, long tick, Map<String, Port> ports,
                                         @Nullable HelioliftIndustrialObservation observation) {
        var balances = new HashMap<String, Long>();
        for (var key : LiftSupply.values()) balances.put(key.getId(), station.account.balance(key));
        return new HelioliftMachineState(target, station.connection, frame, tick, station.account.getTarget(),
                station.account.getPaidConstruction(), station.refund, balances, ports,
                station.industry.selected() < 0 ? null : industrial(station, tick, observation),
                station.site.unified ? HelioliftUpgrades.completed(station.industry) : -1);
    }

    private static Industrial industrial(Station station, long tick, @Nullable HelioliftIndustrialObservation observation) {
        var state = station.industry;
        var totals = state.totals;
        var spent = totals.supplies(state.price, state.active());
        var limits = state.outputLimits(station.account.getUnlocked());
        var reserved = new HashMap<String, Long>();
        for (var job : state.jobs()) {
            if (state.progress(job.first()) > 0) HelioliftIndustrialTotals.outputs(reserved, job.recipe(), 1);
        }
        var keys = materials(state.plans.get(state.selected()));
        keys.addAll(state.received.keySet());
        keys.addAll(state.delivered.keySet());
        keys.addAll(state.outputs.keySet());
        var stock = new HashMap<String, Stock>();
        for (var key : keys) {
            stock.put(key, new Stock(HelioliftIndustry.MEDIA.get(key), state.received.getOrDefault(key, 0L),
                    spent.getOrDefault(key, 0L), state.returned.getOrDefault(key, 0L), state.inputs.getOrDefault(key, 0L),
                    limits.getOrDefault(key, 0L), reserved.getOrDefault(key, 0L), state.outputs.getOrDefault(key, 0L),
                    state.delivered.getOrDefault(key, 0L)));
        }
        return new Industrial(totals.ticks, totals.extraWork, totals.done, totals.lost, state.credit(),
                totals.coils > 0, totals.rings > 0, station.harvester != null, stock,
                observation == null ? null : observation.step(tick),
                observation == null ? null : observation.lastPaid(tick));
    }

    private static Set<String> materials(Plan plan) {
        var keys = new HashSet<String>();
        keys.add(WATER);
        keys.add(STABILIZER);
        for (var order : plan.orders()) {
            var recipe = HelioliftRecipe.find(order.recipe());
            if (recipe.family() != Family.SEPARATION) {
                keys.add(COIL);
                keys.add(MATRIX);
                if (recipe.family() == Family.RING) keys.add(SYNC);
            }
            for (var product : recipe.outputs()) keys.add(product.id());
        }
        return keys;
    }

    private static void check(boolean condition) {
        if (!condition) throw new IllegalArgumentException("Invalid Heliolift machine state");
    }

    private static boolean valid(UUID id) {
        return id != null && (id.getMostSignificantBits() != 0 || id.getLeastSignificantBits() != 0);
    }

    /** Reject the whole projection when any accounting or physical identity differs. */
    public void validate(View view) {
        check(view != null && view.machine() == this && target != null && frame > 0 && sampledAt >= 0);
        check(connection >= target.generation() && connection <= LIMIT);
        check(HelioliftLedger.key(view.system()) && view.tier() != null && view.revision() >= connection);
        var price = HelioliftTariff.of(view.tier());
        check(HelioliftSite.packable(target.anchor().subtract(price.getLayout().anchor()), view.tier()));
        check(ports.size() == HelioliftSite.Port.values().length);
        for (var role : HelioliftSite.Port.values()) {
            var port = ports.get(role.name());
            check(port != null && port.state() != null && port.outside() == role.outside
                    && port.offset().equals(role.host(view.tier()).relative(role.outside)));
        }
        check(view.unlocked() >= 0 && view.unlocked() <= price.getSlots() && view.cap() >= 0
                && view.cap() <= price.getSlots() && view.free() >= 0 && view.free() <= price.getQuota());
        check(calibrationTarget >= view.unlocked() && calibrationTarget <= price.nextLimit(view.unlocked()));
        check(branches >= -1);
        if (unified()) {
            check(view.tier() == HelioliftLayout.Tier.O && HelioliftUpgrades.consistent(view.unlocked(), branches)
                    && HelioliftLedger.Station.validUnifiedTarget(view.unlocked(), calibrationTarget));
            for (var plan : view.plans().values()) check(HelioliftUpgrades.allowed(plan, view.unlocked(), branches));
        } else for (var plan : view.plans().values()) check(HelioliftUpgrades.original(plan));
        check(paidConstruction >= 0 && (paidConstruction == 0 || calibrationTarget > 0)
                && paidConstruction <= price.powerBill(calibrationTarget)
                && view.unlocked() == Math.max(0, paidConstruction - price.getFabrication()) / SLOT_EU);
        validateBalances(price, view.unlocked());
        var mode = Mode.valueOf(view.mode());
        check(!refund || mode == Mode.PAUSED);
        check(view.progress().size() == price.getSlots());
        int active = 0;
        for (int i = 0; i < price.getSlots(); i++) {
            int n = view.progress().get(i);
            if (n == 0) continue;
            check(i < view.unlocked() && n > 0 && n < DURATION);
            active++;
        }
        check(mode != Mode.DRAIN || active > 0);
        check(mode != Mode.RUN || view.unlocked() > 0 && view.free() + active > 0);
        if (calibrationTarget > view.unlocked()) {
            check((mode == Mode.UPGRADE || mode == Mode.PAUSED) && active == 0 && view.free() > 0
                    && industrial == null && view.pending() == 0);
        } else {
            check(mode != Mode.UPGRADE && (paidConstruction == 0 || paidConstruction == price.powerBill(view.unlocked())));
        }
        check(view.free() + active <= price.getQuota());
        check(view.selected() >= -1 && (view.selected() >= 0) == (industrial != null));
        for (var entry : view.plans().entrySet()) {
            check(entry.getKey() >= 0 && entry.getKey() < 8
                    && HelioliftProgram.valid(entry.getValue(), view.tier(), view.unlocked()));
        }
        var calibrated = new HashSet<String>();
        boolean ring = false;
        for (var id : view.calibrated()) {
            var recipe = HelioliftRecipe.find(id);
            check(calibrated.add(id) && recipe != null && recipe.family() != Family.SEPARATION
                    && recipe.minimum().ordinal() <= view.tier().ordinal());
            check(unified() ? HelioliftUpgrades.nodeOf(recipe).available(view.unlocked(), branches)
                    : HelioliftUpgrades.original(id));
            if (recipe.family() == Family.RING) ring = true;
        }
        if (industrial == null) {
            long space = 0;
            for (var key : LiftProduct.values()) space += (2L * price.getSlots() - active) * key.getPieces();
            check(view.completed().isEmpty() && view.limit().isEmpty() && view.pending() >= 0 && view.pending() <= space);
        } else {
            check(industrial.coil() == !calibrated.isEmpty() && industrial.sync() == ring);
            validateIndustry(view, price, active);
        }
    }

    /** The legacy supply buffers remain independent even while an industrial plan is selected. */
    private void validateBalances(HelioliftTariff price, int unlocked) {
        check(balances.size() == LiftSupply.values().length);
        for (var key : LiftSupply.values()) {
            long n = balances.getOrDefault(key.getId(), -1L);
            long limit = switch (key) {
                case EU -> price.getPower() * 20;
                case WATER -> price.getWaterRate() * 20L;
                default -> {
                    long parts = calibrationTarget > unlocked ? price.installation(key, calibrationTarget)
                            - (paidConstruction >= price.getFabrication() ? price.installation(key, unlocked) : 0) : 0;
                    long refill = price.service(key) && unlocked > 0 ? (2L * price.getSlots() + PACK - 1) / PACK : 0;
                    yield Math.max(parts, refill);
                }
            };
            check(n >= 0 && n <= limit);
        }
    }

    private void validateIndustry(View view, HelioliftTariff price, int active) {
        var plan = view.plans().get(view.selected());
        check(plan != null && view.completed().size() == plan.orders().size());
        int done = industrial.done(), lost = industrial.lost();
        check(done >= 0 && lost >= 0 && (long) done + lost + active + view.free() <= price.getQuota());
        int starts = done + lost + active;
        int packs = (starts + PACK - 1) / PACK;
        check(industrial.credit() == packs * PACK - starts);
        check(view.calibrated().stream().mapToInt(id -> HelioliftRecipe.find(id).beams()).sum() <= starts);
        long known = (long) done * DURATION + view.progress().stream().mapToInt(Integer::intValue).sum();
        long paid = industrial.paidSlots(), extra = industrial.extraWork();
        check(unified() || !industrial.harvesterLinked());
        check(paid >= 0 && paid <= (long) price.getQuota() * DURATION);
        check(extra >= 0 && extra <= (unified() ? (Pace.BOTH.work() - 1L) * paid : 0));
        long lostWork = paid + extra - known;
        check(lostWork >= lost && lostWork <= (DURATION - 1L) * lost);
        check(paid >= HelioliftIndustrialTotals.minimumPaid(done, lost, lostWork,
                view.progress().stream().mapToInt(Integer::intValue)));

        // One reservation per group. A four-ray recipe cannot reserve four copies of the same outputs.
        var reserved = new HashMap<String, Long>();
        var made = new HashMap<String, Long>();
        int covered = 0;
        boolean resumable = false;
        long completed = 0;
        for (int i = 0; i < plan.orders().size(); i++) {
            var order = plan.orders().get(i);
            var recipe = HelioliftRecipe.find(order.recipe());
            int running = 0;
            for (var group : order.groups()) {
                int progress = view.progress().get(group.first(price.getBeams()));
                int base = (group.layer() - 1) * price.getBeams();
                for (int mask = group.mask(); mask != 0; mask &= mask - 1) {
                    check(view.progress().get(base + Integer.numberOfTrailingZeros(mask)) == progress);
                }
                if (progress > 0) running++;
            }
            long count = view.completed().get(i);
            check(count >= 0 && count <= done && count + running <= order.batches(recipe));
            if (recipe.beams() <= view.free() && count < order.batches(recipe)) resumable = true;
            if (count + running > 0 && recipe.family() != Family.SEPARATION)
                check(view.calibrated().contains(recipe.id()));
            covered += running * recipe.beams();
            completed += count * recipe.beams();
            HelioliftIndustrialTotals.outputs(reserved, recipe, running);
            HelioliftIndustrialTotals.outputs(made, recipe, count);
        }
        check(covered == active && completed <= done && (active > 0 || !Mode.RUN.name().equals(view.mode()) || resumable));
        validateStocks(view, price, active, completed, reserved, made);
        validateSamples(view, price, active);
    }

    private void validateStocks(View view, HelioliftTariff price, int active, long completed,
                                Map<String, Long> reserved, Map<String, Long> made) {
        // Use the ledger's exact charge and capacity formulas, including samples shared across recipes.
        var costs = new HelioliftIndustrialTotals();
        int done = industrial.done();
        costs.done = done;
        costs.lost = industrial.lost();
        costs.coils = industrial.coil() ? 1 : 0;
        costs.rings = industrial.sync() ? 1 : 0;
        costs.packs = (costs.used() + active + industrial.credit()) / PACK;
        for (var id : view.calibrated()) costs.calibrations.put(id, 1L);
        var spent = costs.supplies(price, active);
        var limits = new HelioliftIndustry(price).outputLimits(view.unlocked());
        var stock = industrial.stock();
        var required = materials(view.plans().get(view.selected()));
        check(stock.keySet().containsAll(required) && stock.keySet().containsAll(spent.keySet()));
        // Counters may have been reset. Only eligible recipes can account for the other completed slots.
        var historicRate = new HashMap<String, Long>();
        if (done > completed) {
            for (var recipe : HelioliftRecipe.all()) {
                if (recipe.beams() > done - completed || recipe.minimum().ordinal() > view.tier().ordinal()
                        || recipe.family() != Family.SEPARATION && !view.calibrated().contains(recipe.id())) continue;
                for (var product : recipe.outputs()) {
                    long upper = (product.amount() + recipe.beams() - 1) / recipe.beams();
                    historicRate.merge(product.id(), upper, Math::max);
                }
            }
        }
        long pending = 0;
        for (var entry : stock.entrySet()) {
            var key = entry.getKey();
            var r = entry.getValue();
            check(Boolean.valueOf(r.fluid()).equals(HelioliftIndustry.MEDIA.get(key)));
            check(r.received() >= 0 && r.received() <= LIMIT && r.spent() == spent.getOrDefault(key, 0L)
                    && r.returned() >= 0 && r.returned() <= r.received() - r.spent()
                    && r.balance() == r.received() - r.spent() - r.returned());
            check(r.capacity() == limits.getOrDefault(key, 0L) && r.reserved() == reserved.getOrDefault(key, 0L)
                    && r.waiting() >= 0 && r.waiting() <= r.capacity() - r.reserved()
                    && r.delivered() >= 0 && r.delivered() <= LIMIT && (r.capacity() > 0 || r.delivered() == 0));
            long actual = r.waiting() + r.delivered();
            check(required.contains(key) || r.received() > 0 || actual > 0);
            long historic = actual - made.getOrDefault(key, 0L);
            check(historic >= 0 && historic <= historicRate.getOrDefault(key, 0L) * (done - completed));
            pending += r.waiting();
        }
        check(view.pending() == pending);
    }

    private void validateSamples(View view, HelioliftTariff price, int active) {
        var step = industrial.step();
        var paid = industrial.lastPaid();
        check(view.limit().isEmpty() || step != null && view.limit().startsWith(LIMIT_PREFIX)
                && REASONS.contains(view.limit().substring(LIMIT_PREFIX.length())));
        if (step != null) {
            validatePulse(step, view, price);
            if (!Condition.READY.name().equals(step.condition())) {
                String reason = Condition.BUDGET.name().equals(step.condition()) ? "budget" : "site";
                check(view.limit().equals(LIMIT_PREFIX + reason));
            } else check(!view.limit().equals(LIMIT_PREFIX + "budget") && !view.limit().equals(LIMIT_PREFIX + "site"));
            check(sampledAt - step.tick() <= 1 && step.parallel() <= view.cap()
                    && step.parallel() - step.finished() <= active);
            if (step.pace() == Pace.HARVESTER || step.pace() == Pace.BOTH) check(industrial.harvesterLinked());
            if (step.starts() > 0) check(step.starts() <= view.progress().stream()
                    .filter(n -> n == step.pace().work()).count());
            if (step.parallel() > 0) check(step.equals(paid));
        }
        if (paid != null) {
            validatePulse(paid, view, price);
            check(paid.parallel() > 0 && (step == null || paid.tick() < step.tick() || paid.equals(step)));
        }
    }

    private void validatePulse(Pulse pulse, View view, HelioliftTariff price) {
        if (pulse.pace() != null) {
            check(unified() == (pulse.pace() != Pace.LEGACY));
            check(industrial.extraWork() >= (long) (pulse.parallel() - pulse.finished()) * (pulse.pace().work() - 1));
        }
        check(pulse.tick() >= 0 && pulse.tick() <= sampledAt && pulse.parallel() >= 0
                && pulse.parallel() <= view.unlocked() && pulse.parallel() <= industrial.paidSlots()
                && pulse.starts() >= 0 && pulse.finished() >= 0 && pulse.finished() <= industrial.done()
                && (long) pulse.starts() + pulse.finished() <= pulse.parallel());
        var condition = Condition.valueOf(pulse.condition());
        int all = (1 << price.getBeams()) - 1;
        if (condition != Condition.READY) {
            check(condition == Condition.BUDGET || condition == Condition.BOUNDS || condition == Condition.OWNER
                    || condition == Condition.UNLOADED || condition == Condition.SHELL);
            check(pulse.parallel() == 0 && pulse.openMask() == 0 && pulse.unknownMask() == all && pulse.issues().isEmpty());
            return;
        }
        int width = price.getBeams();
        int openSlots = (view.unlocked() / width) * Integer.bitCount(pulse.openMask())
                + Integer.bitCount(pulse.openMask() & ((1 << (view.unlocked() % width)) - 1));
        check(((pulse.openMask() | pulse.unknownMask()) & ~all) == 0
                && (pulse.openMask() & pulse.unknownMask()) == 0 && pulse.parallel() <= openSlots);
        int seen = pulse.openMask();
        for (var issue : pulse.issues()) {
            check(issue.beam() >= 0 && issue.beam() < price.getBeams());
            int bit = 1 << issue.beam();
            var ray = price.getLayout().beams().get(issue.beam());
            boolean lens = ray.source().equals(issue.offset()) || ray.sink().equals(issue.offset());
            check((seen & bit) == 0 && (lens || ray.path().contains(issue.offset())));
            check(issue.fault() == ((pulse.unknownMask() & bit) != 0 ? Fault.UNLOADED : lens ? Fault.LENS : Fault.BLOCKED));
            seen |= bit;
        }
        check(seen == all);
    }
}
