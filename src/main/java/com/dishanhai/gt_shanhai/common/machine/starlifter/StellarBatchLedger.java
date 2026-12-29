package com.dishanhai.gt_shanhai.common.machine.starlifter;

import java.math.BigInteger;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongUnaryOperator;
import java.util.function.Supplier;

import static java.math.BigInteger.ZERO;

/** Aggregated, synchronous settlement between inventories owned by the same saved data. */
public final class StellarBatchLedger<K> {
    private static final BigInteger LONG_MAX = BigInteger.valueOf(Long.MAX_VALUE);
    private static final BigInteger RESERVE_SCALE = BigInteger.valueOf(100);

    public enum Limit { REQUEST, INPUT, OUTPUT, ENERGY, RESERVE, SEQUENCE, MILLENNIUM }

    record Recipe<K>(Map<K, BigInteger> inputs, Map<K, BigInteger> outputs, BigInteger energy,
                     BigInteger reserve, BigInteger researchRate, BigInteger outputUnits, StellarReserveCost reserveCost) {
        Recipe(Map<K, BigInteger> inputs, Map<K, BigInteger> outputs, BigInteger energy,
               BigInteger reserve, BigInteger researchRate) {
            this(inputs, outputs, energy, reserve, researchRate, StellarReserveCost.DEFAULT);
        }

        Recipe(Map<K, BigInteger> inputs, Map<K, BigInteger> outputs, BigInteger energy,
               BigInteger reserve, BigInteger researchRate, StellarReserveCost reserveCost) {
            this(inputs, outputs, energy, reserve, researchRate, total(outputs), reserveCost);
        }

        Recipe {
            inputs = Collections.unmodifiableMap(new LinkedHashMap<>(inputs));
            outputs = Collections.unmodifiableMap(new LinkedHashMap<>(outputs));
            if (!positiveAmounts(inputs) || !positiveAmounts(outputs) || outputs.isEmpty()
                    || !outputUnits.equals(total(outputs)) || energy.signum() <= 0 || reserve.signum() <= 0
                    || researchRate.signum() < 0) {
                throw new IllegalArgumentException("Invalid aggregated stellar recipe");
            }
        }
    }

    record Target(StellarReserve reserve, int depth, BigInteger researchFactor) {
        Target(StellarReserve reserve, int depth) {
            this(reserve, depth, BigInteger.ONE);
        }

        Target {
            Objects.requireNonNull(reserve);
            if (depth < 1 || depth > StellarReserve.DEPTHS || researchFactor.signum() < 0)
                throw new IllegalArgumentException("Invalid stellar depth or research factor");
        }
    }

    public record Result(long parallel, Limit limit, BigInteger research, BigInteger extracted) {}
    record Intake(long parallel, Limit limit, Map<Target, BigInteger> reserves) {}
    record Prediction(Result result, long requested, long minimum, long input, long output, long energy, long reserve,
                      BigInteger researchCredit) {}
    private record Plan(Map<Target, Long> jobs, long parallel, Limit limit,
                        long input, long output, long energy, long reserve) {
        BigInteger credit(BigInteger reservePerJob, BigInteger researchRate) {
            var weighted = ZERO;
            for (var entry : jobs.entrySet()) {
                weighted = weighted.add(entry.getKey().researchFactor().multiply(BigInteger.valueOf(entry.getValue())));
            }
            return weighted.multiply(reservePerJob).multiply(researchRate);
        }

        BigInteger reserveDebit(Recipe<?> recipe) {
            var scaledCost = scaledReserveCost(recipe, parallel);
            return jobs.values().stream().map(runs -> reserveDebitFor(runs, scaledCost)).reduce(ZERO, BigInteger::add);
        }
    }

    private final Map<K, BigInteger> inputs;
    private final Map<K, BigInteger> outputs;
    private BigInteger outputStored;
    private BigInteger energy;
    private long sequence;

    StellarBatchLedger() {
        this(Map.of(), Map.of(), ZERO, 0);
    }

    StellarBatchLedger(Map<K, BigInteger> inputs, Map<K, BigInteger> outputs, BigInteger energy, long sequence) {
        if (!positiveAmounts(inputs) || !positiveAmounts(outputs) || energy.signum() < 0 || sequence < 0) {
            throw new IllegalArgumentException("Invalid stellar inventory balances");
        }
        this.inputs = new LinkedHashMap<>(inputs);
        this.outputs = new LinkedHashMap<>(outputs);
        this.outputStored = total(outputs);
        this.energy = energy;
        this.sequence = sequence;
    }

    Map<K, BigInteger> inputs() { return Collections.unmodifiableMap(inputs); }
    boolean hasInput(K key) { return inputs.containsKey(key); }

    /** Undo only the single deposit reserved by the uncommitted player transfer. */
    void undoSingleDeposit(K key) {
        if (!inputs.remove(key, BigInteger.ONE)) throw new IllegalStateException("Invalid single input rollback");
    }

    Map<K, BigInteger> outputs() { return Collections.unmodifiableMap(outputs); }
    BigInteger outputStored() { return outputStored; }
    BigInteger energy() { return energy; }
    long sequence() { return sequence; }

    void depositInput(K key, long count) {
        if (count < 0) throw new IllegalArgumentException("Negative inventory deposit");
        if (count > 0) inputs.merge(Objects.requireNonNull(key), BigInteger.valueOf(count), BigInteger::add);
    }

    void depositEnergy(long count) {
        if (count < 0) throw new IllegalArgumentException("Negative energy deposit");
        energy = energy.add(BigInteger.valueOf(count));
    }

    long flushOutput(K key, long limit, LongUnaryOperator transfer) {
        var stored = outputs.get(key);
        if (stored == null || limit <= 0) return 0;
        long requested = Math.min(limit, capacity(stored, BigInteger.ONE));
        long moved = transfer.applyAsLong(requested);
        if (moved < 0 || moved > requested) throw new IllegalStateException("Invalid output transfer receipt");
        if (moved > 0) {
            var amount = BigInteger.valueOf(moved);
            subtract(outputs, key, amount);
            outputStored = outputStored.subtract(amount);
        }
        return moved;
    }

    boolean canInvest(Map<K, BigInteger> matter, BigInteger requiredEnergy) {
        return energy.compareTo(requiredEnergy) >= 0 && matter.entrySet().stream()
                .allMatch(cost -> outputs.getOrDefault(cost.getKey(), ZERO).compareTo(cost.getValue()) >= 0);
    }

    void invest(Map<K, BigInteger> matter, BigInteger requiredEnergy) {
        matter.forEach((key, amount) -> subtract(outputs, key, amount));
        energy = energy.subtract(requiredEnergy);
        outputStored = outputStored.subtract(total(matter));
    }

    Intake intake(Recipe<K> recipe, long requested, BigInteger outputCapacity, List<Target> targets) {
        if (sequence == Long.MAX_VALUE) return new Intake(0, Limit.SEQUENCE, Map.of());
        long ceiling = Math.min(requested, outputCapacity(recipe, outputCapacity));
        if (ceiling == 0) return new Intake(0, requested == 0 ? Limit.REQUEST : Limit.OUTPUT, Map.of());
        var reserves = availableReserves(recipe, targets);
        long reserve = reserveCapacity(reserves.values(), recipe, ceiling);
        if (reserve < ceiling) return new Intake(reserve, Limit.RESERVE, reserves);
        return new Intake(ceiling, ceiling < requested ? Limit.OUTPUT : Limit.REQUEST, reserves);
    }

    /** The live installation supplies unique targets, and only needs to know whether its minimum still fits. */
    Limit admissionBlock(Recipe<K> recipe, long minimum, BigInteger outputCapacity, List<Target> targets) {
        if (sequence == Long.MAX_VALUE) return Limit.SEQUENCE;
        var requiredOutput = minimum == 1 ? recipe.outputUnits()
                : recipe.outputUnits().multiply(BigInteger.valueOf(minimum));
        if (outputCapacity.subtract(outputStored).compareTo(requiredOutput) < 0) {
            return Limit.OUTPUT;
        }
        if (minimum == 1) {
            for (var target : targets) {
                if (target.reserve().accessible(target.depth()).compareTo(recipe.reserve()) >= 0) return null;
            }
            return Limit.RESERVE;
        }
        var scaledCost = scaledReserveCost(recipe, minimum);
        var singleCost = reserveDebitFor(1, scaledCost);
        long left = minimum;
        for (var target : targets) {
            var available = target.reserve().accessible(target.depth());
            if (available.compareTo(singleCost) < 0) continue;
            if (left == 1) return null;
            left -= Math.min(left, affordableJobs(available, scaledCost));
            if (left == 0) return null;
        }
        return Limit.RESERVE;
    }

    Limit bufferBlock(Recipe<K> recipe, long minimum) {
        var jobs = BigInteger.valueOf(minimum);
        for (var entry : recipe.inputs().entrySet()) {
            if (inputs.getOrDefault(entry.getKey(), ZERO).compareTo(entry.getValue().multiply(jobs)) < 0) {
                return Limit.INPUT;
            }
        }
        return energy.compareTo(recipe.energy().multiply(jobs)) < 0 ? Limit.ENERGY : null;
    }

    Result execute(long nextSequence, Recipe<K> recipe, long requested, BigInteger outputCapacity,
                   List<Target> targets, StellarResearchLedger research) {
        return execute(nextSequence, recipe, requested, 1, outputCapacity, targets, research);
    }

    Result execute(long nextSequence, Recipe<K> recipe, long requested, long minimum, BigInteger outputCapacity,
                   List<Target> targets, StellarResearchLedger research) {
        return execute(nextSequence, recipe, requested, minimum, outputCapacity, targets, research, StellarStarPriority.BALANCED);
    }

    Result execute(long nextSequence, Recipe<K> recipe, long requested, long minimum, BigInteger outputCapacity,
                   List<Target> targets, StellarResearchLedger research, StellarStarPriority priority) {
        return execute(nextSequence, recipe, requested, minimum, outputCapacity, research, priority, 0,
                () -> availableReserves(recipe, targets));
    }

    // Importing matter and energy on the same transfer pass leaves the reserve snapshot valid.
    Result execute(long nextSequence, Recipe<K> recipe, long requested, long minimum, BigInteger outputCapacity,
                   Intake intake, StellarResearchLedger research, StellarStarPriority priority) {
        return execute(nextSequence, recipe, requested, minimum, outputCapacity, intake, research, priority, 0);
    }

    Result execute(long nextSequence, Recipe<K> recipe, long requested, long minimum, BigInteger outputCapacity,
                   Intake intake, StellarResearchLedger research, StellarStarPriority priority, int bonusPercent) {
        return execute(nextSequence, recipe, requested, minimum, outputCapacity, research, priority, bonusPercent,
                intake::reserves);
    }

    private Result execute(long nextSequence, Recipe<K> recipe, long requested, long minimum, BigInteger outputCapacity,
                           StellarResearchLedger research, StellarStarPriority priority, int bonusPercent,
                           Supplier<Map<Target, BigInteger>> reserveSnapshot) {
        if (requested < 0 || outputCapacity.signum() < 0) throw new IllegalArgumentException("Negative batch limit");
        if (nextSequence <= 0 || nextSequence - 1 != sequence) return blocked(Limit.SEQUENCE);
        var plan = plan(recipe, requested, minimum, outputCapacity, reserveSnapshot, priority, false);
        if (plan.parallel() == 0) return blocked(plan.limit());
        var jobs = BigInteger.valueOf(plan.parallel());
        var credit = plan.credit(recipe.reserve(), recipe.researchRate());
        recipe.inputs().forEach((key, amount) -> subtract(inputs, key, amount.multiply(jobs)));
        recipe.outputs().forEach((key, amount) -> outputs.merge(key, amount.multiply(jobs), BigInteger::add));
        energy = energy.subtract(recipe.energy().multiply(jobs));
        outputStored = outputStored.add(recipe.outputUnits().multiply(jobs));
        var scaledCost = scaledReserveCost(recipe, plan.parallel());
        var quantity = ZERO;
        for (var entry : plan.jobs().entrySet()) {
            var target = entry.getKey();
            var debit = reserveDebitFor(entry.getValue(), scaledCost);
            target.reserve().extract(target.depth(), debit);
            quantity = quantity.add(debit);
        }
        var points = research.credit(credit, bonusPercent);
        sequence = nextSequence;
        return new Result(plan.parallel(), plan.limit(), points, quantity);
    }

    Prediction predict(Recipe<K> recipe, long requested, long minimum, BigInteger outputCapacity, List<Target> targets,
                       StellarResearchLedger research, StellarStarPriority priority) {
        return predict(recipe, requested, minimum, outputCapacity, targets, research, priority, 0, true);
    }

    Prediction predict(Recipe<K> recipe, long requested, long minimum, BigInteger outputCapacity, List<Target> targets,
                       StellarResearchLedger research, StellarStarPriority priority, int bonusPercent, boolean supplied) {
        if (requested < 0 || outputCapacity.signum() < 0) throw new IllegalArgumentException("Negative batch limit");
        var plan = plan(recipe, requested, minimum, outputCapacity, () -> availableReserves(recipe, targets), priority, true);
        var credit = research.projectedCredit(plan.credit(recipe.reserve(), recipe.researchRate()), bonusPercent);
        var result = !supplied ? blocked(Limit.MILLENNIUM) : sequence == Long.MAX_VALUE ? blocked(Limit.SEQUENCE) :
                plan.parallel() == 0 ? blocked(plan.limit()) : new Result(plan.parallel(), plan.limit(),
                research.previewCredit(credit), plan.reserveDebit(recipe));
        return new Prediction(result, requested, minimum, plan.input(), plan.output(), plan.energy(), plan.reserve(),
                result.parallel() == 0 ? ZERO : credit);
    }

    private Plan plan(Recipe<K> recipe, long requested, long minimum, BigInteger outputCapacity,
                      Supplier<Map<Target, BigInteger>> reserveSnapshot,
                      StellarStarPriority priority, boolean preview) {
        long input = preview ? Long.MAX_VALUE : requested;
        for (var entry : recipe.inputs().entrySet()) {
            input = Math.min(input, capacity(inputs.getOrDefault(entry.getKey(), ZERO), entry.getValue()));
        }
        long output = outputCapacity(recipe, outputCapacity);
        long powered = capacity(energy, recipe.energy());
        long parallel = Math.min(requested, Math.min(input, Math.min(output, powered)));
        var limit = parallel == requested ? Limit.REQUEST
                : parallel == input ? Limit.INPUT : parallel == output ? Limit.OUTPUT : Limit.ENERGY;
        boolean blocked = parallel < minimum || parallel == 0;
        if (blocked && !preview) return new Plan(Map.of(), 0, limit, input, output, powered, 0);

        var reserves = reserveSnapshot.get();
        long reserve = reserveCapacity(reserves.values(), recipe, preview ? Long.MAX_VALUE : parallel);
        if (blocked) return new Plan(Map.of(), 0, limit, input, output, powered, reserve);
        if (reserve < parallel) {
            parallel = reserve;
            limit = Limit.RESERVE;
        }
        if (parallel < minimum || parallel == 0) return new Plan(Map.of(), 0, limit, input, output, powered, reserve);
        var scaledCost = scaledReserveCost(recipe, parallel);
        var capacityByTarget = new LinkedHashMap<Target, Long>();
        reserves.forEach((target, available) -> {
            long units = affordableJobs(available, scaledCost);
            if (units > 0) capacityByTarget.put(target, units);
        });
        long left = parallel;
        var jobsByTarget = new LinkedHashMap<Target, Long>();
        Iterable<Map.Entry<Target, Long>> allocation = capacityByTarget.entrySet();
        if (priority == StellarStarPriority.BALANCED) {
            int count = capacityByTarget.size();
            long share = parallel / count;
            long extras = parallel % count;
            int index = 0;
            for (var target : allocation) {
                long portion = Math.min(target.getValue(), share + (index++ < extras ? 1 : 0));
                if (portion > 0) jobsByTarget.put(target.getKey(), portion);
                left -= portion;
            }
        } else {
            var ordered = new java.util.ArrayList<>(capacityByTarget.entrySet());
            ordered.sort(priority == StellarStarPriority.RESEARCH
                    ? java.util.Comparator.<Map.Entry<Target, Long>, BigInteger>comparing(entry -> entry.getKey().researchFactor()).reversed()
                    : java.util.Comparator.<Map.Entry<Target, Long>, BigInteger>comparing(entry -> reserves.get(entry.getKey())).reversed());
            allocation = ordered;
        }
        for (var target : allocation) {
            if (left == 0) break;
            long existing = jobsByTarget.getOrDefault(target.getKey(), 0L);
            long portion = Math.min(left, target.getValue() - existing);
            if (portion > 0) jobsByTarget.put(target.getKey(), existing + portion);
            left -= portion;
        }
        return new Plan(jobsByTarget, parallel, limit, input, output, powered, reserve);
    }

    private long outputCapacity(Recipe<K> recipe, BigInteger capacity) {
        return capacity(capacity.subtract(outputStored).max(ZERO), recipe.outputUnits());
    }

    private static Map<Target, BigInteger> availableReserves(Recipe<?> recipe, List<Target> targets) {
        var seen = new IdentityHashMap<StellarReserve, Boolean>();
        var reserves = new LinkedHashMap<Target, BigInteger>();
        for (var target : targets) {
            if (seen.put(target.reserve(), Boolean.TRUE) != null) continue;
            var available = target.reserve().accessible(target.depth());
            if (available.compareTo(recipe.reserve()) >= 0) reserves.put(target, available);
        }
        return reserves;
    }

    private static long reserveCapacity(Iterable<BigInteger> reserves, Recipe<?> recipe, long ceiling) {
        // A cheaper band can fill up to the next threshold when the higher surcharge is unaffordable.
        for (var band : recipe.reserveCost().bands().reversed()) {
            if (ceiling < band.minimum()) continue;
            var scaledCost = recipe.reserve().multiply(BigInteger.valueOf(band.percent()));
            long units = 0;
            for (var available : reserves) {
                units += Math.min(ceiling - units, affordableJobs(available, scaledCost));
                if (units == ceiling) return units;
            }
            if (units >= band.minimum()) return units;
            ceiling = band.minimum() - 1;
        }
        return 0;
    }

    /** Conditional engineering quote for one star at a specified batch size. Uses actual ledger rounding. */
    static BigInteger singleStarDebit(Recipe<?> recipe, long jobs) {
        if (jobs <= 0) return ZERO;
        return reserveDebitFor(jobs, scaledReserveCost(recipe, jobs));
    }

    private static BigInteger scaledReserveCost(Recipe<?> recipe, long parallel) {
        return recipe.reserve().multiply(BigInteger.valueOf(recipe.reserveCost().percent(parallel)));
    }

    private static long affordableJobs(BigInteger reserve, BigInteger scaledCost) {
        return capacity(reserve.multiply(RESERVE_SCALE), scaledCost);
    }

    private static BigInteger reserveDebitFor(long jobs, BigInteger scaledCost) {
        return scaledCost.multiply(BigInteger.valueOf(jobs)).add(RESERVE_SCALE.subtract(BigInteger.ONE)).divide(RESERVE_SCALE);
    }

    static long capacity(BigInteger amount, BigInteger perOperation) {
        return amount.divide(perOperation).min(LONG_MAX).longValueExact();
    }

    private static Result blocked(Limit limit) {
        return new Result(0, limit, ZERO, ZERO);
    }

    private static BigInteger total(Map<?, BigInteger> stock) {
        return stock.values().stream().reduce(ZERO, BigInteger::add);
    }

    private static boolean positiveAmounts(Map<?, BigInteger> stock) {
        return stock.entrySet().stream().allMatch(entry -> entry.getKey() != null && entry.getValue().signum() > 0);
    }

    private static <K> void subtract(Map<K, BigInteger> stock, K key, BigInteger amount) {
        BigInteger remaining = stock.get(key).subtract(amount);
        if (remaining.signum() == 0) stock.remove(key);
        else stock.put(key, remaining);
    }
}
