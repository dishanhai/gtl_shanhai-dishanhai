package com.dishanhai.gt_shanhai.common.machine.starlifter;

import java.math.BigInteger;

import static java.math.BigInteger.ZERO;

final class StellarResearchLedger {
    static final BigInteger SCALE = BigInteger.valueOf(1_000_000);
    private static final BigInteger PERCENT = BigInteger.valueOf(100);

    private BigInteger earned;
    private BigInteger spent;
    private BigInteger remainder;
    // Hundredths of one scaled SRP unit. Keep this separate from the legacy micro-SRP balance.
    private int millenniumRemainder;

    StellarResearchLedger() {
        this(ZERO, ZERO, ZERO);
    }

    StellarResearchLedger(BigInteger earned, BigInteger spent, BigInteger remainder) {
        this(earned, spent, remainder, 0);
    }

    StellarResearchLedger(BigInteger earned, BigInteger spent, BigInteger remainder, int millenniumRemainder) {
        if (spent.signum() < 0 || spent.compareTo(earned) > 0
                || remainder.signum() < 0 || remainder.compareTo(SCALE) >= 0
                || millenniumRemainder < 0 || millenniumRemainder >= 100) {
            throw new IllegalArgumentException("Invalid stellar research balances");
        }
        this.earned = earned;
        this.spent = spent;
        this.remainder = remainder;
        this.millenniumRemainder = millenniumRemainder;
    }

    BigInteger available() { return earned.subtract(spent); }
    BigInteger earned() { return earned; }
    BigInteger spent() { return spent; }
    BigInteger remainder() { return remainder; }
    int millenniumRemainder() { return millenniumRemainder; }

    BigInteger projectedCredit(BigInteger base, int bonusPercent) {
        return bonusPercent == 0 ? base : boostedCredit(base, bonusPercent)[0];
    }

    private BigInteger[] boostedCredit(BigInteger base, int bonusPercent) {
        return base.multiply(BigInteger.valueOf(100L + bonusPercent))
                .add(BigInteger.valueOf(millenniumRemainder)).divideAndRemainder(PERCENT);
    }

    BigInteger previewCredit(BigInteger scaledAmount) { return remainder.add(scaledAmount).divide(SCALE); }

    BigInteger credit(BigInteger scaledAmount) {
        return credit(scaledAmount, 0);
    }

    BigInteger credit(BigInteger scaledAmount, int bonusPercent) {
        if (scaledAmount.signum() < 0) throw new IllegalArgumentException("Negative research credit");
        if (bonusPercent > 0) {
            var boosted = boostedCredit(scaledAmount, bonusPercent);
            scaledAmount = boosted[0];
            millenniumRemainder = boosted[1].intValueExact();
        }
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
