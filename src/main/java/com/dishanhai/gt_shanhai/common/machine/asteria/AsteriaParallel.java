package com.dishanhai.gt_shanhai.common.machine.asteria;

import java.math.BigInteger;
import java.util.List;
import java.util.function.LongPredicate;

/** Per-controller research and the reversible conversion between CWU/t and mining lanes. */
public final class AsteriaParallel {
    public static final List<Long> MILESTONES = List.of(1L, 4L, 16L, 64L);
    public static final long FIRST_BOOST = 64;
    private static final BigInteger RATE = BigInteger.valueOf(FIRST_BOOST / 2);
    private static final BigInteger LONG_RANGE = BigInteger.valueOf(Long.MAX_VALUE);

    private AsteriaParallel() {}

    public static long next(long delivered) {
        for (long threshold : MILESTONES) if (delivered < threshold) return threshold;
        return 0;
    }

    static long base(long delivered, long multiplier) {
        long lanes = Math.max(1, multiplier);
        for (long threshold : MILESTONES) {
            if (delivered < threshold) break;
            lanes = lanes > Long.MAX_VALUE - lanes ? Long.MAX_VALUE : lanes * 2;
        }
        return lanes;
    }

    static long delivered(long previous) {
        return previous == Long.MAX_VALUE ? previous : Math.max(0, previous) + 1;
    }

    /** Only GTL's signed-long representation limits an externally supplied base. */
    public static long capacity(long base, long available) {
        if (base < 1) throw new IllegalArgumentException("Non-positive parallel base");
        if (available < FIRST_BOOST) return base;
        return BigInteger.valueOf(available).multiply(BigInteger.valueOf(base))
                .divide(RATE).min(LONG_RANGE).longValueExact();
    }

    /** Charge only the minimum CWU/t needed by the batch that actually fit. */
    static long cost(long base, long lanes) {
        if (base < 1 || lanes < 1) throw new IllegalArgumentException("Non-positive batch size");
        if (lanes <= base) return 0;
        var numerator = BigInteger.valueOf(lanes).multiply(RATE).add(BigInteger.valueOf(base - 1));
        return Math.max(FIRST_BOOST, numerator.divide(BigInteger.valueOf(base)).longValueExact());
    }

    /** GTL has already matched the single recipe. Probe only larger batches, including the exact upper bound. */
    static long fit(long upper, LongPredicate accepts) {
        if (upper <= 1) return Math.max(0, upper);
        if (accepts.test(upper)) return upper;
        long low = 1, high = upper - 1;
        while (low < high) {
            long middle = low + (high - low + 1) / 2;
            if (accepts.test(middle)) low = middle;
            else high = middle - 1;
        }
        return low;
    }
}
