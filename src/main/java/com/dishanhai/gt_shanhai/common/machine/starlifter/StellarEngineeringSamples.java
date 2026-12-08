package com.dishanhai.gt_shanhai.common.machine.starlifter;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/** Parsed only when the retained server point series changes; quantities remain exact until graph projection. */
final class StellarEngineeringSamples {
    record Interval(long tick, long span, BigInteger intake, BigInteger spent, BigInteger items,
                    BigInteger fluid, BigInteger harvested, BigInteger homeDraw, BigInteger cycles, long parallel) {
        BigInteger value(int channel) {
            return switch (channel) {
                case 0 -> intake; case 1 -> spent; case 2 -> items; case 3 -> fluid;
                case 4 -> homeDraw; case 5 -> BigInteger.valueOf(parallel); default -> cycles;
            };
        }
        String rate(BigInteger quantity) {
            return new BigDecimal(quantity).divide(BigDecimal.valueOf(span), 3, RoundingMode.HALF_UP)
                    .stripTrailingZeros().toPlainString();
        }
    }
    private StellarEngineeringSamples() {}
    static List<Interval> read(CompoundTag source) {
        var rows = source.getList("points", Tag.TAG_COMPOUND);
        var result = new ArrayList<Interval>(rows.size());
        for (int i = 1; i < rows.size(); i++) {
            var a = rows.getCompound(i-1); var b = rows.getCompound(i);
            long end = b.getLong("t"), span = end - a.getLong("t");
            if (b.getBoolean("gap") || span != StellarTerminalLog.STEP) continue;
            try {
                BigInteger home = integer(a,"home").subtract(integer(b,"home"));
                // Negative deltas indicate a new epoch, a recovery, or invalid input; do not fabricate a zero.
                if (home.signum() < 0) continue;
                result.add(new Interval(end, span, delta(a,b,"intakeEu"), delta(a,b,"spentEu"),
                        delta(a,b,"exportItems"), delta(a,b,"exportFluid"), delta(a,b,"harvestSu"),
                        home, delta(a,b,"cycles"), b.getLong("parallel")));
            } catch (IllegalArgumentException ignored) { /* missing or invalid observations break the series */ }
        }
        return List.copyOf(result);
    }
    private static BigInteger integer(CompoundTag tag, String key) {
        var value = new BigInteger(tag.getString(key));
        if (value.signum() < 0) throw new IllegalArgumentException(key);
        return value;
    }
    private static BigInteger delta(CompoundTag a, CompoundTag b, String key) {
        var result = integer(b, key).subtract(integer(a, key));
        if (result.signum() < 0) throw new IllegalArgumentException(key);
        return result;
    }
    static BigInteger remainingCycles(BigInteger accessible, BigInteger measuredDebit, boolean advancing) {
        return advancing && accessible != null && accessible.signum() > 0 && measuredDebit != null && measuredDebit.signum() > 0
                ? accessible.multiply(BigInteger.TWO).divide(measuredDebit) : null;
    }
}
