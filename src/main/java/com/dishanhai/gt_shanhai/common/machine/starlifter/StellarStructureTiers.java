package com.dishanhai.gt_shanhai.common.machine.starlifter;

import java.math.BigInteger;
import java.util.List;

public final class StellarStructureTiers {
    public enum Role { CONTROLLER, PARALLEL, COMPUTE, TRANSFER, ENERGY, EXTRACTION, STABILITY, NETWORK }
    private final int[][] counts = new int[Role.values().length][StellarReserve.DEPTHS];
    private final int expectedNetworkSlots = StarLifterStructure.templateCount('K');
    private int networkHatches;

    void markNetworkHatch() { networkHatches++; }

    void add(Role role, int tier) {
        change(role, tier, 1);
    }

    void change(Role role, int tier, int amount) {
        counts[role.ordinal()][tier - 1] += amount;
    }

    int count(Role role, int tier) { return counts[role.ordinal()][tier - 1]; }

    int total(Role role) { return qualified(role, 1); }

    int networkComponentsNeeded() { return Math.max(0, expectedNetworkSlots - networkHatches); }

    int networkOccupiedSlots() { return total(Role.NETWORK) + networkHatches; }

    int networkSlotCoverage() {
        return (int) (networkOccupiedSlots() * 100L / Math.max(1, expectedNetworkSlots));
    }

    int qualified(Role role, int minimumTier) {
        int qualified = 0;
        for (int tier = minimumTier; tier <= StellarReserve.DEPTHS; tier++) qualified += count(role, tier);
        return qualified;
    }

    int missing(Role role, StellarEvolutionRules.Stage stage) {
        if (role == Role.NETWORK) return Math.max(0, expectedNetworkSlots - networkOccupiedSlots());
        return Math.max(0, needed(role, stage.coverage()) - qualified(role, stage.tier()));
    }

    int coverage(Role role, int tier) {
        return (int) (qualified(role, tier) * 100L / Math.max(1, total(role)));
    }

    int needed(Role role, int coverage) {
        if (role == Role.NETWORK) return networkComponentsNeeded();
        if (coverage <= 0) return 1;
        if (total(role) == 0) return 1;
        long requiredSlots = (total(role) * (long) coverage + 99) / 100;
        return (int) Math.max(1, requiredSlots);
    }

    int[] upgradeMaterials(Role role, StellarEvolutionRules.Stage stage) {
        var moved = upgradeCounts(role, stage.tier(), stage.coverage());
        var materials = new int[StellarReserve.DEPTHS - 1];
        int cumulative = 0;
        for (int from = 1; from < stage.tier(); from++) {
            cumulative += moved[from - 1];
            materials[from - 1] = cumulative;
        }
        return materials;
    }

    int[] upgradeCounts(Role role, int tier, int coverage) {
        return upgradeCounts(role, tier, coverage, counts[role.ordinal()]);
    }

    int[] upgradeCounts(Role role, int tier, int coverage, int[] available) {
        if (role == Role.NETWORK) return new int[tier - 1];
        var moved = new int[tier - 1];
        int remaining = needed(role, coverage) - qualified(role, tier);
        for (int previous = tier - 1; previous >= 1 && remaining > 0; previous--) {
            moved[previous - 1] = Math.min(remaining, available[previous - 1]);
            remaining -= moved[previous - 1];
        }
        return moved;
    }

    boolean certifies(StellarEvolutionRules.Stage stage) {
        return StellarEngineeringCertification.physical(this, stage);
    }

    StellarStructureTiers upgraded(int tier, int coverage) {
        var result = new StellarStructureTiers();
        result.networkHatches = networkHatches;
        for (var role : Role.values()) {
            var current = counts[role.ordinal()];
            var projected = result.counts[role.ordinal()];
            System.arraycopy(current, 0, projected, 0, current.length);
            var moved = upgradeCounts(role, tier, coverage);
            for (int source = 0; source < moved.length; source++) {
                projected[source] -= moved[source];
                projected[tier - 1] += moved[source];
            }
        }
        return result;
    }

    BigInteger capacity(Role role, int activeTier, List<Long> capacities) {
        var total = BigInteger.ZERO;
        for (int tier = 1; tier <= StellarReserve.DEPTHS; tier++) {
            total = total.add(BigInteger.valueOf(capacities.get(Math.min(activeTier, tier) - 1))
                    .multiply(BigInteger.valueOf(count(role, tier))));
        }
        return total;
    }

    int average(Role role, int activeTier, List<Integer> values) {
        long contribution = 0;
        long count = 0;
        for (int tier = 1; tier <= StellarReserve.DEPTHS; tier++) {
            int blocks = count(role, tier);
            count += blocks;
            contribution += (long) blocks * values.get(Math.min(activeTier, tier) - 1);
        }
        return count == 0 ? values.getFirst() : (int) (contribution / count);
    }
}
