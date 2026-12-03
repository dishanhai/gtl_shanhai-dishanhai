package com.dishanhai.gt_shanhai.common.machine.starlifter;

import net.minecraft.nbt.CompoundTag;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static java.math.BigInteger.ONE;

public final class StellarEvolutionProgress {
    static final BigInteger MAX_YIELD_MULTIPLIER = BigInteger.valueOf(64);
    static final int MAX_QUEUE = 32;
    record ResearchOrder(String id, int levels) {}
    private final StellarResearchLedger ledger;
    private final Map<String, Integer> technologies;
    private final List<ResearchOrder> queue = new ArrayList<>();
    private CompoundTag promotions = new CompoundTag();
    private int stage;
    private long revision;
    private boolean queuePaused;
    private BigInteger queueReserve = BigInteger.ZERO;

    StellarEvolutionProgress() { this(new StellarResearchLedger(), 0, Map.of(), 0); }

    StellarEvolutionProgress(StellarResearchLedger ledger, int stage, Map<String, Integer> technologies, long revision) {
        if (stage < 0 || stage > 14 || revision < 0 || technologies.values().stream().anyMatch(level -> level <= 0)) {
            throw new IllegalArgumentException("Invalid saved stellar progression");
        }
        this.ledger = ledger;
        this.stage = stage;
        this.technologies = new HashMap<>(technologies);
        this.revision = revision;
    }

    StellarResearchLedger ledger() { return ledger; }
    long revision() { return revision; }
    int stage() { return stage; }
    int level(String id) { return technologies.getOrDefault(id, 0); }
    Map<String, Integer> technologies() { return Map.copyOf(technologies); }
    List<ResearchOrder> queue() { return List.copyOf(queue); }
    boolean queuePaused() { return queuePaused; }
    BigInteger queueReserve() { return queueReserve; }
    CompoundTag promotions() { return promotions; }
    void restorePromotions(CompoundTag saved) { promotions = saved; }

    StellarEvolutionProgress projectedLevel(String id, int level) {
        var projection = new StellarEvolutionProgress(
                new StellarResearchLedger(ledger.earned(), ledger.spent(), ledger.remainder()), stage, technologies, revision);
        if (level == 0) projection.technologies.remove(id);
        else projection.technologies.put(id, level);
        return projection;
    }

    void restoreQueuePause(boolean paused) { queuePaused = paused; }
    void restoreQueueReserve(BigInteger reserve) { queueReserve = reserve; }

    boolean setQueueReserve(BigInteger reserve, long expectedRevision) {
        if (revision != expectedRevision || reserve.signum() < 0 || reserve.equals(queueReserve)) return false;
        queueReserve = reserve;
        revision++;
        return true;
    }

    boolean setQueuePaused(boolean paused, long expectedRevision) {
        if (revision != expectedRevision || queuePaused == paused) return false;
        queuePaused = paused;
        revision++;
        return true;
    }

    void restoreQueue(ResearchOrder order) {
        if (queue.size() < MAX_QUEUE && order.levels() > 0 && queue.stream().noneMatch(line -> line.id().equals(order.id()))) {
            queue.add(order);
        }
    }

    StellarEvolutionProgress withLegacy(StellarLegacyReward.Grant grant) {
        var balance = new StellarResearchLedger(ledger.earned().add(grant.points()), ledger.spent(), ledger.remainder());
        var levels = new HashMap<>(technologies);
        grant.technologies().forEach(id -> levels.putIfAbsent(id, 1));
        var result = new StellarEvolutionProgress(balance, Math.max(stage, grant.stage()), levels, revision + 1);
        queue.forEach(result::restoreQueue);
        result.restoreQueuePause(queuePaused);
        result.restoreQueueReserve(queueReserve);
        result.restorePromotions(promotions.copy());
        return result;
    }

    boolean changeQueue(StellarEvolutionRules rules, String id, int levels, boolean priority, long expectedRevision) {
        var tech = rules.technologies().get(id);
        if (revision != expectedRevision || levels < 0 || tech == null) return false;
        int position = -1;
        for (int i = 0; i < queue.size(); i++) {
            if (queue.get(i).id().equals(id)) position = i;
        }
        if (levels == 0) {
            if (position < 0) return false;
            queue.remove(position);
        } else {
            if (tech.growth() == 0 && level(id) > 0 || position < 0 && queue.size() == MAX_QUEUE) return false;
            if (position >= 0) queue.remove(position);
            queue.add(priority ? 0 : position < 0 ? queue.size() : position,
                    new ResearchOrder(id, tech.growth() == 0 ? 1 : levels));
        }
        revision++;
        return true;
    }

    boolean processQueue(StellarEvolutionRules rules, StellarStructureTiers structure) {
        return processQueue(rules, structure, null);
    }

    boolean processQueue(StellarEvolutionRules rules, StellarStructureTiers structure, StellarExperimentBook experiments) {
        return processQueueWithReceipt(rules, structure, experiments).changed();
    }

    record QueueSettlement(boolean changed, String technology) {
        private static final QueueSettlement NO_CHANGE = new QueueSettlement(false, null);
        private static final QueueSettlement DISCARDED = new QueueSettlement(true, null);
    }

    QueueSettlement processQueueWithReceipt(StellarEvolutionRules rules, StellarStructureTiers structure,
                                           StellarExperimentBook experiments) {
        if (queuePaused) return QueueSettlement.NO_CHANGE;
        for (int i = 0; i < queue.size(); i++) {
            var order = queue.get(i);
            var tech = rules.technologies().get(order.id());
            if (tech == null || tech.growth() == 0 && level(order.id()) > 0) {
                queue.remove(i);
                revision++;
                return QueueSettlement.DISCARDED;
            }
            int bought = research(rules, structure, order.id(), order.levels(), revision,
                    ledger.available().subtract(queueReserve).max(BigInteger.ZERO), experiments);
            if (bought == 0) continue;
            if (bought == order.levels()) queue.remove(i);
            else queue.set(i, new ResearchOrder(order.id(), order.levels() - bought));
            return new QueueSettlement(true, order.id());
        }
        return QueueSettlement.NO_CHANGE;
    }

    int operatingStage(StellarEvolutionRules rules, StellarStructureTiers structure) {
        for (int i = Math.min(stage, rules.stages().size() - 1); i >= 0; i--) {
            if (structure.certifies(rules.stages().get(i))) return i;
        }
        return -1;
    }

    private boolean hasPrerequisites(StellarEvolutionRules.Technology technology) {
        return technology.prerequisites().stream().allMatch(id -> level(id) > 0);
    }

    boolean hasPromotionResearch(StellarEvolutionRules rules, StellarEvolutionRules.Stage target) {
        String id = target.prerequisite();
        return level(id) > 0 && hasPrerequisites(rules.technologies().get(id));
    }

    boolean canPromote(StellarEvolutionRules rules, StellarStructureTiers structure) {
        if (stage >= rules.stages().size() - 1) return false;
        var target = rules.stages().get(stage + 1);
        return hasPromotionResearch(rules, target) && structure.certifies(target)
                && ledger.available().compareTo(target.cost()) >= 0;
    }

    boolean promote(StellarEvolutionRules rules, StellarStructureTiers structure, long expectedRevision) {
        if (revision != expectedRevision || !canPromote(rules, structure)) return false;
        var target = rules.stages().get(stage + 1);
        if (!ledger.spend(target.cost())) return false;
        var result = StellarEvolutionTerminalData.stageEffects(rules, stage + 1, stage);
        result.putInt("previousStage", stage);
        result.putLong("previousCap", rules.stages().get(stage).parallel());
        result.putInt("previousOperating", operatingStage(rules, structure));
        result.put("roles", StellarEvolutionTerminalData.certifiedRoles(structure, target));
        stage++;
        promotions = promotions.copy();
        promotions.put(Integer.toString(stage), result);
        revision++;
        return true;
    }

    int research(StellarEvolutionRules rules, StellarStructureTiers structure, String id, int requested, long expectedRevision) {
        return research(rules, structure, id, requested, expectedRevision, null);
    }

    int research(StellarEvolutionRules rules, StellarStructureTiers structure, String id, int requested, long expectedRevision,
                 StellarExperimentBook experiments) {
        return research(rules, structure, id, requested, expectedRevision, ledger.available(), experiments);
    }

    private int research(StellarEvolutionRules rules, StellarStructureTiers structure, String id, int requested,
                         long expectedRevision, BigInteger budget, StellarExperimentBook experiments) {
        var tech = rules.technologies().get(id);
        if (revision != expectedRevision || tech == null || requested <= 0 || !hasPrerequisites(tech)) return 0;
        int operating = operatingStage(rules, structure);
        if (operating < tech.stage() || !rules.tasks().permits(rules, this, structure, id, experiments)) return 0;
        if (tech.growth() > 0 && tech.effect().equals("parallel")) {
            requested = Math.min(requested, usefulParallelLevels(
                    StellarEvolutionRuntime.theoretical(rules, this, structure, operating),
                    rules.stages().get(operating).parallel(), tech.bonus()));
        }
        int current = level(id);
        int count = tech.affordable(current, requested, budget);
        if (count == 0 || !ledger.spend(tech.cost(current, count))) return 0;
        technologies.put(id, current + count);
        revision++;
        return count;
    }

    static int usefulParallelLevels(long capacity, long limit, int modifier) {
        if (capacity <= 0 || capacity >= limit) return 0;
        int levels = 0;
        long target = limit;
        while (target > capacity) {
            target = (target - 1) / modifier + 1;
            levels++;
        }
        return levels;
    }

    BigInteger parallelMultiplier(StellarEvolutionRules rules, int operatingStage) {
        return parallelMultiplier(rules, operatingStage, null);
    }

    BigInteger parallelMultiplier(StellarEvolutionRules rules, int operatingStage, StellarEvaluationTrace trace) {
        var maximum = BigInteger.valueOf(Long.MAX_VALUE);
        var multiplier = ONE;
        for (var entry : rules.technologies().entrySet()) {
            var tech = entry.getValue();
            int level = level(entry.getKey());
            if (level == 0 || tech.stage() > operatingStage || !tech.effect().equals("parallel")) continue;
            var factor = BigInteger.valueOf(tech.bonus()).pow(Math.min(level, 63));
            var next = multiplier.multiply(factor);
            if (trace != null) trace.add("multiply", entry.getKey(), multiplier, factor, next);
            multiplier = next;
            if (trace == null && multiplier.compareTo(maximum) >= 0) return maximum;
        }
        if (trace == null) return multiplier;
        trace.unclippedMultiplier(multiplier);
        return trace.limit("multiplier_cap", multiplier, maximum);
    }

    BigInteger applyEffect(StellarEvolutionRules rules, int operatingStage, String effect, BigInteger base) {
        return applyEffect(rules, operatingStage, effect, base, null);
    }

    BigInteger applyEffect(StellarEvolutionRules rules, int operatingStage, String effect, BigInteger base,
                           StellarEvaluationTrace trace) {
        var scale = BigInteger.valueOf(1000);
        var fixed = scale;
        var numerator = ONE;
        var denominator = ONE;
        var reduction = effect.equals("energy");
        for (var entry : rules.technologies().entrySet()) {
            var tech = entry.getValue();
            int level = level(entry.getKey());
            if (level == 0 || tech.stage() > operatingStage || !tech.effect().equals(effect)) continue;
            var bonus = BigInteger.valueOf(tech.bonus());
            if (tech.growth() == 0) {
                var next = reduction ? fixed.subtract(bonus).max(ONE) : fixed.add(bonus);
                if (trace != null) trace.add(reduction ? "subtract_permille" : "add_permille", entry.getKey(), fixed, bonus, next);
                fixed = next;
            } else {
                var factor = reduction ? scale.subtract(bonus).max(ONE) : scale.add(bonus);
                var factorPower = factor.pow(level);
                var next = numerator.multiply(factorPower);
                if (trace != null) trace.add("compound_permille", entry.getKey(), numerator, factorPower, next);
                numerator = next;
                denominator = denominator.multiply(scale.pow(level));
            }
        }
        var scaled = base.multiply(fixed).multiply(numerator);
        var divisor = scale.multiply(denominator);
        var adjusted = scaled.divide(divisor);
        if (trace != null) {
            trace.add("scale_product", base, fixed.multiply(numerator), scaled);
            trace.add("scale_divisor", scaled, divisor, adjusted);
        }
        if (reduction) {
            var floor = base.divide(BigInteger.valueOf(100)).max(ONE);
            var result = adjusted.max(floor);
            if (trace != null) trace.add("energy_floor", adjusted, floor, result);
            return result;
        }
        if (effect.equals("yield")) {
            var maximum = base.multiply(MAX_YIELD_MULTIPLIER);
            return trace == null ? adjusted.min(maximum) : trace.limit("yield_cap", adjusted, maximum);
        }
        return adjusted;
    }
}
