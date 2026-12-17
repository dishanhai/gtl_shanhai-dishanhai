package com.dishanhai.gt_shanhai.client.loading;

import com.dishanhai.gt_shanhai.client.loading.SponsorCredits.Credit;
import com.dishanhai.gt_shanhai.client.loading.SponsorCredits.Tier;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import java.util.Random;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

class SponsorRosterTest {
    private static final String ROW = """
            {"name":"同名","dates":["2026-10-01","2026-11-02","2026-12-10"],"totalFen":12345,
             "tiers":["advanced",{"label":"新方案"},"custom"]}""";

    @Test void prioritizesHistoricalMaxThenExactThresholdAndFreezesEachSession() {
        var custom = new Tier("custom", null);
        var below = new Credit("同名", "2026-11-01", "65.99", List.of(new Tier(null, "新方案")));
        var reached = new Credit("同名", "2026-11-01", "66", List.of(custom));
        var historical = new Credit("同名", "2026-11-01", "60", List.of(custom, new Tier("max", null)));
        var input = List.of(below, reached, historical);
        var roster = new SponsorRoster(input);
        var first = roster.session(42);
        assertEquals(List.of(historical, reached, below), first);
        assertSame(first, roster.session(42));
        assertThrows(UnsupportedOperationException.class, first::clear);
        assertNotSame(first, roster.session(43));
        assertEquals(List.of(below, reached, historical), input);
    }

    @Test void shufflesWithinEachGroupWithoutChangingPriorityOrDroppingNames() {
        var max = List.of(new Tier("max", null));
        var tea = List.of(new Tier("tea", null));
        var a = new Credit("A", "2026-11-01", "66", max);
        var b = new Credit("B", "2026-11-01", "132", max);
        var c = new Credit("C", "2026-11-01", "66.01", tea);
        var d = new Credit("D", "2026-11-01", "66", tea);
        var e = new Credit("E", "2026-11-01", "65.99", tea);
        var f = new Credit("F", "2026-11-01", "0.01", tea);
        var input = List.of(e, a, c, f, b, d);
        // Force opposite outcomes for each two-entry shuffle without relying on chance.
        var swap = new Random() {
            @Override public int nextInt(int bound) { return 0; }
        };
        var keep = new Random() {
            @Override public int nextInt(int bound) { return bound - 1; }
        };
        assertEquals(List.of(b, a, d, c, f, e), SponsorRoster.ordered(input, swap));
        assertEquals(List.of(a, b, c, d, e, f), SponsorRoster.ordered(input, keep));
    }

    @Test void readsPublicRowsWithoutMergingEqualNicknamesOrGuessingTiers() throws IOException {
        String data = "[" + ROW + """
                ,{"name":"同名","dates":["2026-10-02","2026-11-03"],"totalFen":1,"tiers":["unknown"]}]""";
        var credits = SponsorCredits.read(new ByteArrayInputStream(data.getBytes(UTF_8)));
        assertEquals(List.of(
                new Credit("同名", "2026-10-01 … 2026-12-10", "123.45",
                        List.of(new Tier("advanced", null), new Tier(null, "新方案"), new Tier("custom", null))),
                new Credit("同名", "2026-10-02 / 2026-11-03", "0.01", List.of(new Tier("unknown", null)))
        ), credits);
        assertThrows(UnsupportedOperationException.class, credits::clear);
        assertThrows(UnsupportedOperationException.class, credits.get(0).tiers()::clear);
    }

    @Test void missingSnapshotDoesNotProducePlaceholderCredits() {
        var roster = new SponsorRoster(List.of());
        assertFalse(roster.hasCredits());
        assertTrue(roster.session(1).isEmpty());
        assertTrue(roster.session(2).isEmpty());
    }
}
