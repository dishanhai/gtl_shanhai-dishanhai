package com.dishanhai.gt_shanhai.client.loading;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SponsorRosterOrderingTest {
    @Test
    void pinsByAmountThenMaxTierThenLatestDate() {
        var max = new SponsorCredits.Credit("MAX", "", "66",
                List.of(new SponsorCredits.Tier("max", null)), "max", List.of("2026-12-13"));
        var high = new SponsorCredits.Credit("高额", "", "90", List.of(), "", List.of("2026-12-12"));
        var custom = new SponsorCredits.Credit("自选", "", "88", List.of(), "", List.of("2026-11-18"));
        var sameAmountMax = new SponsorCredits.Credit("同额MAX", "", "66",
                List.of(new SponsorCredits.Tier("max", null)), "max", List.of("2026-12-17"));
        var ordinary = new SponsorCredits.Credit("普通", "", "30", List.of(), "", List.of("2026-12-20"));

        var ordered = SponsorRoster.ordered(List.of(ordinary, max, custom, high, sameAmountMax), new Random(7));

        assertEquals(List.of("高额", "自选", "同额MAX", "MAX", "普通"),
                ordered.stream().map(SponsorCredits.Credit::name).toList());
    }
}
