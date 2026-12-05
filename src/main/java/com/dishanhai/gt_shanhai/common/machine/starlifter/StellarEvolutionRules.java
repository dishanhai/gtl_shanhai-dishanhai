package com.dishanhai.gt_shanhai.common.machine.starlifter;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static java.math.BigInteger.ONE;

public record StellarEvolutionRules(List<Long> tiers, List<Integer> depths, List<Stage> stages,
                             Map<String, Technology> technologies, List<Integer> energyPermille,
                             List<Integer> researchPermille, List<StarType> starTypes, int nodeSynergyPercent,
                             StellarResearchTasks tasks, StellarEngineeringCertification.Catalog engineering,
                             StellarReserveCost reserveCost) {
    static final int MAX_CONNECTIONS = 256;

    StarType starType(String id) {
        for (var type : starTypes) if (type.id().equals(id)) return type;
        return null;
    }
    private static final Set<String> EFFECTS = Set.of("parallel", "research", "yield", "energy", "transfer",
            "speed", "synergy", "network", "depth", "fabrication");

    StellarEvolutionRules(List<Long> tiers, List<Integer> depths, List<Stage> stages, Map<String, Technology> technologies) {
        this(tiers, depths, stages, technologies, List.of(1000, 900, 750, 500), List.of(1000, 2000, 4000, 8000),
                List.of(new StarType("red_dwarf", 0, BigInteger.TEN.pow(24), BigInteger.TEN.pow(26), ONE)), 5);
    }

    StellarEvolutionRules(List<Long> tiers, List<Integer> depths, List<Stage> stages, Map<String, Technology> technologies,
                          List<Integer> energyPermille, List<Integer> researchPermille, List<StarType> starTypes,
                          int nodeSynergyPercent) {
        this(tiers, depths, stages, technologies, energyPermille, researchPermille, starTypes,
                nodeSynergyPercent, StellarReserveCost.DEFAULT);
    }

    StellarEvolutionRules(List<Long> tiers, List<Integer> depths, List<Stage> stages, Map<String, Technology> technologies,
                          List<Integer> energyPermille, List<Integer> researchPermille, List<StarType> starTypes,
                          int nodeSynergyPercent, StellarReserveCost reserveCost) {
        this(tiers, depths, stages, technologies, energyPermille, researchPermille, starTypes,
                nodeSynergyPercent, StellarResearchTasks.EMPTY,
                StellarEngineeringCertification.generate(stages, technologies, List.of()), reserveCost);
    }

    StellarEvolutionRules withTasks(StellarResearchTasks tasks) {
        return new StellarEvolutionRules(tiers, depths, stages, technologies, energyPermille, researchPermille,
                starTypes, nodeSynergyPercent, tasks, engineering, reserveCost);
    }

    StellarEvolutionRules withEngineering(StellarEngineeringCertification.Catalog catalog) {
        return new StellarEvolutionRules(tiers, depths, stages, technologies, energyPermille, researchPermille,
                starTypes, nodeSynergyPercent, tasks, catalog, reserveCost);
    }

    public StellarEvolutionRules {
        tiers = List.copyOf(tiers);
        depths = List.copyOf(depths);
        stages = List.copyOf(stages);
        technologies = Map.copyOf(technologies);
        energyPermille = List.copyOf(energyPermille);
        researchPermille = List.copyOf(researchPermille);
        starTypes = List.copyOf(starTypes);
        if (tiers.size() != 4 || stages.isEmpty() || stages.size() > 15
                || tiers.stream().anyMatch(value -> value <= 0)
                || energyPermille.size() != 4 || energyPermille.stream().anyMatch(value -> value <= 0 || value > 1000)
                || researchPermille.size() != 4 || researchPermille.stream().anyMatch(value -> value <= 0 || value > 1_000_000)
                || starTypes.isEmpty() || starTypes.size() > 8 || starTypes.getFirst().stage() != 0
                || nodeSynergyPercent < 0 || nodeSynergyPercent > 100) {
            throw new IllegalArgumentException("Invalid stellar tier or stage count");
        }
        for (int i = 1; i < tiers.size(); i++) {
            if (tiers.get(i) < tiers.get(i - 1)) throw new IllegalArgumentException("Decreasing tier capacity");
            if (energyPermille.get(i) > energyPermille.get(i - 1) || researchPermille.get(i) < researchPermille.get(i - 1)) {
                throw new IllegalArgumentException("Invalid structural tier bonuses");
            }
        }
        var typeIds = new java.util.HashSet<String>();
        for (var type : starTypes) {
            if ("artificial".equals(type.id()) || !typeIds.add(type.id())) {
                throw new IllegalArgumentException("Duplicate or reserved stellar type: " + type.id());
            }
            if (type.stage() >= stages.size()) throw new IllegalArgumentException("Unreachable stellar type: " + type.id());
        }
        new StellarReserve(ONE, depths);
        if (stages.getFirst().tier() != 1 || !stages.getFirst().prerequisite().isEmpty()
                || stages.getFirst().cost().signum() != 0) {
            throw new IllegalArgumentException("The first stage must be available without research");
        }
        for (int i = 1; i < stages.size(); i++) {
            var stage = stages.get(i);
            var previous = stages.get(i - 1);
            var technology = technologies.get(stage.prerequisite());
            if (stage.tier() < previous.tier() || stage.coverage() < previous.coverage()
                    || stage.parallel() < previous.parallel() || stage.connections() < previous.connections()
                    || technology == null || technology.stage() >= i || technology.tier() > previous.tier()
                    || technology.growth() != 0) {
                throw new IllegalArgumentException("Unreachable or decreasing stellar stage: " + i);
            }
        }
        var validated = new java.util.HashSet<String>();
        for (var entry : technologies.entrySet()) {
            var tech = entry.getValue();
            if (!entry.getKey().matches("[a-z][a-z0-9_]{0,63}") || tech.stage() >= stages.size()
                    || tech.tier() > stages.get(tech.stage()).tier()) {
                throw new IllegalArgumentException("Unreachable stellar technology: " + entry.getKey());
            }
            validateDependencies(entry.getKey(), technologies, new java.util.HashSet<>(), validated);
        }
    }

    record StarType(String id, int stage, BigInteger minReserve, BigInteger maxReserve, BigInteger researchFactor) {
        StarType {
            if (!id.matches("[a-z][a-z0-9_]{0,63}") || stage < 0 || minReserve.signum() <= 0
                    || maxReserve.compareTo(minReserve) <= 0 || researchFactor.signum() < 0) {
                throw new IllegalArgumentException("Invalid stellar type: " + id);
            }
        }
    }

    private static void validateDependencies(String id, Map<String, Technology> technologies, Set<String> path,
                                             Set<String> visited) {
        if (visited.contains(id)) return;
        if (!path.add(id)) throw new IllegalArgumentException("Stellar research cycle at " + id);
        var tech = technologies.get(id);
        for (var dependency : tech.prerequisites()) {
            var prerequisite = technologies.get(dependency);
            if (prerequisite == null || prerequisite.stage() > tech.stage() || prerequisite.tier() > tech.tier()) {
                throw new IllegalArgumentException("Unreachable prerequisite " + dependency + " for " + id);
            }
            validateDependencies(dependency, technologies, path, visited);
        }
        path.remove(id);
        visited.add(id);
    }

    public record Stage(int tier, int coverage, long parallel, BigInteger cost, int connections, String prerequisite) {
        public Stage {
            if (tier < 1 || tier > 4 || coverage < 0 || coverage > 100 || parallel <= 0 || cost.signum() < 0
                    || connections <= 0 || connections > MAX_CONNECTIONS) {
                throw new IllegalArgumentException("Invalid stellar stage");
            }
        }
    }

    public record Technology(int stage, int tier, BigInteger baseCost, List<String> prerequisites,
                      int growth, String effect, int bonus) {
        public Technology {
            prerequisites = List.copyOf(prerequisites);
            if (stage < 0 || stage > 14 || tier < 1 || tier > 4 || baseCost.signum() <= 0
                    || growth < 0 || growth == 1 || growth > 100 || !EFFECTS.contains(effect)
                    || bonus < (effect.equals("parallel") ? 2 : 1) || bonus > 1_000_000)
                throw new IllegalArgumentException("Invalid stellar technology");
        }

        BigInteger cost(int level, int count) {
            if (count == 0) return BigInteger.ZERO;
            if (growth == 0) {
                if (level != 0 || count != 1) throw new IllegalArgumentException("Fixed technology costs one level");
                return baseCost;
            }
            var factor = BigInteger.valueOf(growth);
            return baseCost.multiply(factor.pow(level))
                    .multiply(factor.pow(count).subtract(ONE)).divide(factor.subtract(ONE));
        }

        int affordable(int level, int requested, BigInteger budget) {
            if (requested <= 0 || budget.compareTo(baseCost) < 0) return 0;
            if (growth == 0) return level == 0 ? 1 : 0;
            // Growth >= 2 makes bitLength a bound on both the highest level and each exponent.
            int upper = Math.min(requested, Math.max(0, budget.divide(baseCost).bitLength() - level));
            int lower = 0;
            while (lower < upper) {
                int middle = lower + (int) (((long) upper - lower + 1) / 2);
                if (cost(level, middle).compareTo(budget) <= 0) lower = middle;
                else upper = middle - 1;
            }
            return lower;
        }
    }
}
