package com.dishanhai.gt_shanhai.common.machine.primordial;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OmegaPrecisionTest {
    @Test void scientificAndEngineeringNotationPreserveTheOriginalInteger() {
        String exact = "565505363" + "0".repeat(307);
        var value = OmegaPrecision.parse(exact);
        assertEquals("5.655 × 10³¹⁵", value.format(OmegaPrecision.Mode.SCIENTIFIC, 4));
        assertEquals("565.5 × 10³¹²", OmegaPrecision.parse("565505363" + "0".repeat(306))
                .format(OmegaPrecision.Mode.ENGINEERING, 4));
        assertEquals(exact, value.exact());
        assertEquals(value, OmegaPrecision.fromCopy(new BigInteger(exact).toByteArray()));
    }

    @Test void marksMissingInvalidAndTheoreticalReadingsSeparately() {
        assertEquals(OmegaPrecision.Kind.UNKNOWN, OmegaPrecision.parse(null).kind());
        assertEquals(OmegaPrecision.Kind.INVALID, OmegaPrecision.parse("Infinity").kind());
        assertEquals(OmegaPrecision.Kind.UNBOUNDED, OmegaPrecision.unbounded().kind());
        assertEquals("0", OmegaPrecision.parse("0").format(OmegaPrecision.Mode.SCIENTIFIC, 4));
        assertEquals("-12,345", OmegaPrecision.parse("-12345").format(OmegaPrecision.Mode.GROUPED, 4));
        assertEquals("-1 × 10⁶", OmegaPrecision.parse("-999950").format(OmegaPrecision.Mode.SCIENTIFIC, 4));
    }
}
