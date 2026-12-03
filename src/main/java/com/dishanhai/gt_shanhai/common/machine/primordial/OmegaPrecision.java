package com.dishanhai.gt_shanhai.common.machine.primordial;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.util.Locale;

/** Exact integer readings with an independently rounded presentation. */
public record OmegaPrecision(Kind kind, BigInteger value) {
    public enum Kind { FINITE, UNKNOWN, INVALID, UNBOUNDED }
    public enum Mode { PLAIN, GROUPED, SCIENTIFIC, ENGINEERING }

    public static OmegaPrecision parse(String wire) {
        if (wire == null || wire.isEmpty()) return new OmegaPrecision(Kind.UNKNOWN, null);
        try {
            return new OmegaPrecision(Kind.FINITE, new BigInteger(wire));
        } catch (NumberFormatException invalid) {
            return new OmegaPrecision(Kind.INVALID, null);
        }
    }

    public static OmegaPrecision unbounded() { return new OmegaPrecision(Kind.UNBOUNDED, null); }

    public static OmegaPrecision fromCopy(byte[] wire) {
        return wire.length == 0 ? new OmegaPrecision(Kind.UNKNOWN, null)
                : new OmegaPrecision(Kind.FINITE, new BigInteger(wire));
    }

    public String exact() { return value == null ? null : value.toString(); }

    public String compact() { return compact(4); }

    public String compact(int significantDigits) {
        return format(value != null && value.abs().compareTo(BigInteger.valueOf(1_000_000)) >= 0
                ? Mode.SCIENTIFIC : Mode.GROUPED, significantDigits);
    }

    public String format(Mode mode, int significantDigits) {
        if (kind == Kind.UNBOUNDED) return "∞";
        if (kind == Kind.INVALID) return "!";
        if (kind == Kind.UNKNOWN) return "—";
        if (mode == Mode.PLAIN) return value.toString();
        if (mode == Mode.GROUPED) return String.format(Locale.ROOT, "%,d", value);
        if (value.signum() == 0) return "0";

        BigDecimal rounded = new BigDecimal(value).round(new MathContext(significantDigits)).stripTrailingZeros();
        int exponent = rounded.precision() - rounded.scale() - 1;
        if (mode == Mode.ENGINEERING) exponent -= Math.floorMod(exponent, 3);
        if (exponent == 0) return rounded.toPlainString();
        var superscript = new StringBuilder();
        for (char digit : Integer.toString(exponent).toCharArray()) {
            superscript.append(digit == '-' ? '⁻' : "⁰¹²³⁴⁵⁶⁷⁸⁹".charAt(digit - '0'));
        }
        return rounded.movePointLeft(exponent).toPlainString() + " × 10" + superscript;
    }
}
