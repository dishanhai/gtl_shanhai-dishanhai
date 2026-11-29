package com.dishanhai.gt_shanhai.common.machine.starlifter;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

final class StellarEvaluationTrace {
    record Step(String key, String source, BigInteger input, BigInteger operand, BigInteger output) {}

    private final List<Step> steps = new ArrayList<>();
    private BigInteger unclippedMultiplier;

    void add(String key, BigInteger input, BigInteger operand, BigInteger output) {
        add(key, "", input, operand, output);
    }

    void add(String key, String source, BigInteger input, BigInteger operand, BigInteger output) {
        steps.add(new Step(key, source, input, operand, output));
    }

    BigInteger limit(String key, BigInteger input, BigInteger maximum) {
        var output = input.min(maximum);
        add(key, input, maximum, output);
        return output;
    }

    List<Step> steps() { return steps; }
    void unclippedMultiplier(BigInteger value) { unclippedMultiplier = value; }
    BigInteger unclippedMultiplier() { return unclippedMultiplier; }
}
