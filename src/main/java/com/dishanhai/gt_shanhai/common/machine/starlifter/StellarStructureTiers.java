package com.dishanhai.gt_shanhai.common.machine.starlifter;

import java.math.BigInteger;
import java.util.List;

final class StellarStructureTiers {
    enum Role { CONTROLLER, PARALLEL, COMPUTE, TRANSFER, ENERGY, EXTRACTION, STABILITY, NETWORK }
    private final int[][] counts = new int[Role.values().length][StellarReserve.DEPTHS];

    void add(Role role, int tier) {
        counts[role.ordinal()][tier - 1]++;
    }

    int count(Role role, int tier) { return counts[role.ordinal()][tier - 1]; }

    int total(Role role) { return qualified(role, 1); }

    int qualified(Role role, int minimumTier) {
        int qualified = 0;
        for (int tier = minimumTier; tier <= StellarReserve.DEPTHS; tier++) qualified += count(role, tier);
        return qualified;
    }

    int missing(Role role, StellarEvolutionRules.Stage stage) {
        long needed = Math.max(1, (total(role) * (long) stage.coverage() + 99) / 100);
        return (int) Math.max(0, needed - qualified(role, stage.tier()));
    }

    boolean certifies(StellarEvolutionRules.Stage stage) {
        for (var role : Role.values()) {
            if (missing(role, stage) > 0) return false;
        }
        return true;
    }

    StellarStructureTiers upgraded(int tier, int coverage) {
        var result = new StellarStructureTiers();
        for (var role : Role.values()) {
            var current = counts[role.ordinal()];
            var projected = result.counts[role.ordinal()];
            System.arraycopy(current, 0, projected, 0, current.length);
            int remaining = (int) Math.max(0, (total(role) * (long) coverage + 99) / 100 - qualified(role, tier));
            for (int previous = tier - 1; previous >= 1 && remaining > 0; previous--) {
                int moved = Math.min(remaining, projected[previous - 1]);
                projected[previous - 1] -= moved;
                projected[tier - 1] += moved;
                remaining -= moved;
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
