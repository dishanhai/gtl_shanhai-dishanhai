package com.dishanhai.gt_shanhai.common.machine.oreline;

import java.util.Arrays;
import java.util.stream.Collectors;

enum UvOreProfile {
    PRISM(65_565, 1, 2, 4, 8, 16),
    CASCADE(1_310_022, 8, 16, 64);

    static final int SOCKETS = 12;
    final int baseParallel;
    final int groupSize;
    private final int[] divisors;

    UvOreProfile(int baseParallel, int... divisors) {
        this.baseParallel = baseParallel;
        this.divisors = divisors;
        groupSize = SOCKETS / (divisors.length - 1);
    }

    int multiplier(int upgrades) {
        return 1 + upgrades / groupSize;
    }

    int limit(int upgrades) {
        return baseParallel * multiplier(upgrades);
    }

    int divisor(int upgrades) {
        return divisors[multiplier(upgrades) - 1];
    }

    String discounts() {
        return Arrays.stream(divisors).mapToObj(d -> "1/" + d).collect(Collectors.joining(" → "));
    }

    // Round the whole batch up once. Rounding each ore separately loses fractional EU savings.
    long consumption(long eut, int parallel, int upgrades) {
        return 1 + (Math.multiplyExact(eut, (long) parallel) - 1) / divisor(upgrades);
    }

    int affordable(long eut, long power, int upgrades) {
        if (eut <= 0 || power <= 0) return 0;
        int limit = limit(upgrades);
        if (power >= consumption(eut, limit, upgrades)) return limit;
        return (int) (power * divisor(upgrades) / eut);
    }
}
