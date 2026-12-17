package com.dishanhai.gt_shanhai.client.loading;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SponsorMeteorTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/gt_shanhai");

    @Test void everyTierAndBothTemplatesResolveInAllThreeLanguages() throws Exception {
        for (String locale : List.of("zh_cn", "zh_tw", "en_us")) {
            var lang = JsonParser.parseString(Files.readString(ASSETS.resolve("lang/" + locale + ".json"))).getAsJsonObject();
            assertFalse(lang.get("gt_shanhai.sponsor.tier.unknown").getAsString().isBlank());
            for (String key : List.of("tea", "advanced", "super", "max", "custom", "unknown")) {
                var credit = new SponsorCredits.Credit("Test", "2026-01-01", "12.34",
                        List.of(new SponsorCredits.Tier(key, null)));
                var name = lang.get("gt_shanhai.sponsor.name").getAsString().formatted(credit.name());
                var tier = lang.get("gt_shanhai.sponsor.tier." + credit.tiers().get(0).key()).getAsString();
                var summary = lang.get("gt_shanhai.sponsor.summary").getAsString().formatted(tier, credit.amount());
                assertTrue(name.contains(credit.name()));
                assertTrue(summary.contains("¥" + credit.amount()) && !tier.isBlank() && summary.contains(tier));
            }
        }
    }

    @Test void motifsFollowThePlanAndBrightnessFollowsTotalPayment() {
        var motifs = new HashSet<SponsorIllustration>();
        for (String key : List.of("tea", "advanced", "super", "max", "custom", "unknown")) {
            assertTrue(motifs.add(SponsorIllustration.of(new SponsorCredits.Tier(key, null))));
        }
        assertEquals(SponsorIllustration.STAR, SponsorIllustration.of(new SponsorCredits.Tier(null, "新方案")));
        for (int i = 0; i < 4; i++) {
            var edge = BigDecimal.valueOf(List.of(15, 30, 66, 100).get(i));
            assertEquals(i, SponsorIllustration.strength(edge.subtract(new BigDecimal("0.01")).toPlainString()));
            assertEquals(i + 1, SponsorIllustration.strength(edge.toPlainString()));
        }
        assertEquals(4, SponsorIllustration.strength("92233720368547758.07"));
    }

    @Test void aLateFirstFrameStillStartsWithThePriorityGroup() {
        var timeline = new SponsorMeteor.Timeline();
        assertEquals(0, timeline.elapsed(1, 63_795));
        assertEquals(1500, timeline.elapsed(1, 65_295));
        assertEquals(0, timeline.elapsed(2, 31_000));
        assertEquals(5400, timeline.elapsed(2, 36_400));
    }

    @Test void laneCountFitsTheAvailableSpaceAndRoster() {
        var wide = ShanhaiLoadingLayout.glassPanel(640, 400, true, true);
        var centered = ShanhaiLoadingLayout.glassPanel(320, 240, false, true);
        var narrow = ShanhaiLoadingLayout.glassPanel(150, 240, false, true);
        for (int count : List.of(0, 1, 2, 3, 13)) {
            assertEquals(Math.min(3, count), SponsorMeteor.lanes(640, 400, wide, count));
            assertEquals(Math.min(2, count), SponsorMeteor.lanes(320, 240, centered, count));
            assertEquals(0, SponsorMeteor.lanes(150, 240, narrow, count));
        }
        assertNull(SponsorMeteor.pass(1, false, 0, 0, 0));
    }

    @Test void eachGroupAdvancesByItsSizeAndWrapsWithoutRepeatingWithinTheGroup() {
        assertEquals(5400, SponsorMeteor.PERIOD);
        for (int count : List.of(1, 2, 3, 4, 6, 13)) {
            for (int lanes = 1; lanes <= Math.min(3, count); lanes++) {
                for (int group = 0; group <= count; group++) {
                    var seen = new HashSet<Integer>();
                    long start = (long) group * SponsorMeteor.PERIOD;
                    for (int lane = 0; lane < lanes; lane++) {
                        var pass = SponsorMeteor.pass(start + 1500, false, count, lanes, lane);
                        assertEquals((group * lanes + lane) % count, pass.index());
                        assertTrue(seen.add(pass.index()));
                    }
                }
            }
        }
    }

    @Test void lanesStaggerEntryAndExitButShareTheFullReadingWindow() {
        var entries = new HashSet<Integer>();
        var exits = new HashSet<Integer>();
        for (int lane = 0; lane < 3; lane++) {
            int entry = -1, exit = -1;
            for (int ms = 0; ms < SponsorMeteor.PERIOD; ms++) {
                var pass = SponsorMeteor.pass(ms, false, 13, 3, lane);
                assertTrue(pass.opacity() >= 0 && pass.opacity() <= 1);
                if (ms < 1500 && pass.opacity() > 0 && pass.travel() > 0 && entry < 0) entry = ms;
                if (ms >= 1500 && ms <= 4300) {
                    assertEquals(1f, pass.opacity());
                    assertEquals(0f, pass.travel());
                }
                if (ms > 4300 && pass.opacity() > 0 && pass.travel() < 0) exit = ms;
            }
            assertTrue(entry >= 0 && entries.add(entry));
            assertTrue(exit > 4300 && exits.add(exit));
        }
    }

    @Test void reducedMotionAndRostersFittingOneGroupKeepAllLanesStill() {
        var seen = new HashSet<Integer>();
        for (int lane = 0; lane < 3; lane++) {
            var still = SponsorMeteor.pass(0, true, 13, 3, lane);
            assertTrue(seen.add(still.index()));
            assertEquals(1f, still.opacity());
            assertEquals(0f, still.travel());
            for (long ms : List.of(200L, 1500L, 5100L, 5400L, 72000L)) {
                assertEquals(still, SponsorMeteor.pass(ms, true, 13, 3, lane));
                assertEquals(still, SponsorMeteor.pass(ms, false, 3, 3, lane));
            }
        }
    }

    @Test void centeredPanelLeavesSpaceAboveWithoutLosingProgressOrClippingRows() {
        for (int[] size : new int[][]{{320, 240}, {240, 426}, {640, 400}, {960, 540}}) {
            var panel = ShanhaiLoadingLayout.glassPanel(size[0], size[1], false, true);
            assertTrue(ShanhaiLoadingLayout.glassPanel(size[0], size[1], false).y() < 52);
            assertTrue(panel.y() >= 52 && panel.footerY() < size[1]);
            assertTrue(panel.rowCapacity() >= 2);
            assertTrue(panel.contentTop() + 20 + panel.rowCapacity() * panel.lineHeight() <= panel.contentBottom());
        }
        var wide = ShanhaiLoadingLayout.glassPanel(640, 400, true, true);
        assertEquals(259, wide.x() + wide.width());
        assertEquals(64, wide.y());
        for (int width = 320; width <= 640; width++) {
            var panel = ShanhaiLoadingLayout.glassPanel(width, 240, true, true);
            assertTrue(panel.y() >= ShanhaiLoadingLayout.CREDIT_HEIGHT
                    || width - panel.x() - panel.width() >= ShanhaiLoadingLayout.CREDIT_WIDTH);
            assertTrue(panel.rowCapacity() >= 2);
        }
    }
}
