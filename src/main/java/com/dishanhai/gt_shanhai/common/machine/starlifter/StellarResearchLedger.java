package com.dishanhai.gt_shanhai.common.machine.starlifter;

import java.math.BigInteger;

import static java.math.BigInteger.ZERO;

final class StellarResearchLedger {
    static final BigInteger SCALE = BigInteger.valueOf(1_000_000);

    private BigInteger earned;
    private BigInteger spent;
    private BigInteger remainder;

    StellarResearchLedger() {
        this(ZERO, ZERO, ZERO);
    }

    StellarResearchLedger(BigInteger earned, BigInteger spent, BigInteger remainder) {
        if (spent.signum() < 0 || spent.compareTo(earned) > 0
                || remainder.signum() < 0 || remainder.compareTo(SCALE) >= 0) {
            throw new IllegalArgumentException("Invalid stellar research balances");
        }
        this.earned = earned;
        this.spent = spent;
        this.remainder = remainder;
    }

    BigInteger available() { return earned.subtract(spent); }
    BigInteger earned() { return earned; }
    BigInteger spent() { return spent; }
    BigInteger remainder() { return remainder; }

    BigInteger previewCredit(BigInteger scaledAmount) { return remainder.add(scaledAmount).divide(SCALE); }

    BigInteger credit(BigInteger scaledAmount) {
        if (scaledAmount.signum() < 0) throw new IllegalArgumentException("Negative research credit");
        var points = remainder.add(scaledAmount).divideAndRemainder(SCALE);
        earned = earned.add(points[0]);
        remainder = points[1];
        return points[0];
    }

    boolean spend(BigInteger cost) {
        if (cost.signum() < 0) throw new IllegalArgumentException("Negative research cost");
        if (available().compareTo(cost) < 0) return false;
        spent = spent.add(cost);
        return true;
    }
}
