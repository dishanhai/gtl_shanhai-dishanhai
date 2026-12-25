package com.dishanhai.gt_shanhai.client.loading;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SponsorMeteorTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/gt_shanhai");

    private static SponsorCredits.Credit parse(String fields) throws IOException {
        String snapshot = """
                {"schemaVersion":2,"revision":1,"generatedAt":"2026-12-18T00:00:00Z",
                 "expiresAt":"2026-12-19T00:00:00Z","sponsors":[{"name":"A","records":[""]%s}]}
                """.formatted(fields);
        return SponsorCredits.read(new ByteArrayInputStream(snapshot.getBytes(StandardCharsets.UTF_8))).sponsors().getFirst();
    }

    @Test void rawExportsStayPrivateAndOnlineEffectsRemainExplicit() throws IOException {
        assertNull(SponsorCredits.class.getResource("/assets/gt_shanhai/loading/sponsors.json"));
        var plain = parse("");
        assertEquals("", plain.amount());
        assertEquals("", plain.dates());
        assertEquals(List.of(""), plain.records());
        assertTrue(plain.tiers().isEmpty());
        var noEffect = parse(",\"totalFen\":10000,\"tiers\":[\"max\"]");
        assertEquals(SponsorIllustration.STAR, SponsorMeteor.motif(noEffect));
        assertEquals(0, SponsorMeteor.intensity(noEffect));
        var sun = parse(",\"effect\":\"max\"");
        assertEquals(SponsorIllustration.SUN, SponsorMeteor.motif(sun));
        assertEquals(0, SponsorMeteor.intensity(sun));
        assertTrue(sun.tiers().isEmpty());
        assertEquals(4, SponsorMeteor.intensity(parse(",\"effect\":\"tea\",\"totalFen\":10000")));
    }

    @Test void bundledMeteorsMatchOnlyTheLocalDisplayFields() throws IOException {
        var history = SponsorCredits.meteorHistory();
        Path source = ASSETS.resolve("loading/sponsors.json");
        if (!Files.exists(source)) {
            assertTrue(history.isEmpty());
            return;
        }
        var rows = JsonParser.parseString(Files.readString(source)).getAsJsonArray();
        assertEquals(rows.size(), history.size());
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i).getAsJsonObject();
            var credit = history.get(i);
            assertTrue(row.get("name").getAsString().equals(credit.name()));
            assertTrue(row.get("dates").getAsJsonArray().asList().stream().map(e -> e.getAsString()).toList()
                    .equals(credit.records()));
            assertTrue(row.get("totalFen").getAsBigDecimal().movePointLeft(2).compareTo(new BigDecimal(credit.amount())) == 0);
            String tier = row.get("tier").getAsString();
            assertEquals(List.of(new SponsorCredits.Tier(tier, null)), credit.tiers());
            assertEquals(tier, credit.effect());
            assertEquals(SponsorIllustration.of(credit.tiers().getFirst()), SponsorMeteor.motif(credit));
            assertEquals(SponsorIllustration.strength(credit.amount()), SponsorMeteor.intensity(credit));
        }
    }

    @Test void rejectsPrivateFieldsDuplicatesAndMalformedNumbers() {
        for (String fields : List.of("\"user_id\":\"secret\"", "\"name\":\"B\"", "\"totalFen\":0",
                "\"totalFen\":\"99\"", "\"tiers\":[]", "\"effect\":\"new\"", "\"records\":[]",
                "\"totalFen\":9223372036854775808", "\"tiers\":[{\"label\":\"§a\"}]")) {
            assertThrows(IOException.class, () -> parse("," + fields));
        }
    }

    @Test void everyTierAndBothTemplatesResolveInAllThreeLanguages() throws Exception {
        for (String locale : List.of("zh_cn", "zh_tw", "en_us")) {
            var lang = JsonParser.parseString(Files.readString(ASSETS.resolve("lang/" + locale + ".json"))).getAsJsonObject();
            assertFalse(lang.get("gt_shanhai.sponsor.thanks").getAsString().isBlank());
            assertTrue(lang.get("gt_shanhai.sponsor.amount").getAsString().formatted("30").contains("¥30"));
            for (String key : List.of("tea", "advanced", "super", "max", "custom", "unknown")) {
                String name = lang.get("gt_shanhai.sponsor.name").getAsString().formatted("Example");
                String tier = lang.get("gt_shanhai.sponsor.tier." + key).getAsString();
                String summary = lang.get("gt_shanhai.sponsor.summary").getAsString().formatted(tier, "15");
                assertTrue(name.contains("Example"));
                assertTrue(summary.contains("¥15") && !tier.isBlank() && summary.contains(tier));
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

    @Test void ambientStarsMoveDownLeftWithStaggeredPrintsAndFreezeOnReducedMotion() {
        var panel = ShanhaiLoadingLayout.glassPanel(640, 400, true);
        var first = SponsorMeteor.ambient(640, 400, panel, 0, false, false);
        var later = SponsorMeteor.ambient(640, 400, panel, 1125, false, false);
        assertTrue(first.opacity() > 0 && later.x() < first.x() && later.y() > first.y());
        assertNotEquals(SponsorIllustration.impression(first.clock()), SponsorIllustration.impression(later.clock()));
        assertEquals(first, SponsorMeteor.ambient(640, 400, panel, SponsorMeteor.PERIOD, false, false));
        for (int ms = 0; ms < SponsorMeteor.PERIOD; ms += 25) {
            var top = SponsorMeteor.ambient(640, 400, panel, ms, false, false);
            var bottom = SponsorMeteor.ambient(640, 400, panel, ms, false, true);
            assertTrue(top.opacity() > .5f || bottom.opacity() > .5f);
            assertTrue(top.y() + 19 < panel.y() + 10 && bottom.y() > 330);
            for (boolean lower : new boolean[]{false, true}) {
                var still = SponsorMeteor.ambient(640, 400, panel, ms, true, lower);
                assertEquals(0, still.clock());
                assertEquals(SponsorMeteor.ambient(640, 400, panel, 0, true, lower), still);
            }
        }
    }

    @Test void ambientArtworkFitsTheHeaderOrSideAndSkipsWindowsWithoutRoom() {
        for (int[] size : new int[][]{{184, 220}, {240, 426}, {320, 240}, {370, 240}, {640, 400}, {1280, 720}}) {
            int w = size[0], h = size[1];
            for (boolean art : new boolean[]{false, true}) {
                var panel = ShanhaiLoadingLayout.glassPanel(w, h, art);
                int edge = panel.x() + panel.width();
                boolean side = w - edge >= ShanhaiLoadingLayout.CREDIT_WIDTH;
                for (int ms = 0; ms < SponsorMeteor.PERIOD; ms += 15) {
                    var top = SponsorMeteor.ambient(w, h, panel, ms, false, false);
                    assertNotNull(top);
                    assertTrue(top.x() - 19 * top.scale() >= (side ? edge : 0));
                    assertTrue(top.x() + 79 * top.scale() <= w);
                    assertTrue(top.y() >= 27 * top.scale());
                    if (!side) assertTrue(top.y() + 19 * top.scale() <= panel.y());
                    assertEquals(side, SponsorMeteor.ambient(w, h, panel, ms, false, true) != null);
                }
            }
        }
        for (int[] size : new int[][]{{183, 240}, {320, 219}, {640, 71}}) {
            var panel = ShanhaiLoadingLayout.glassPanel(size[0], size[1], true);
            assertNull(SponsorMeteor.ambient(size[0], size[1], panel, 0, false, false));
        }
    }

    @Test void laneCountFitsTheAvailableSpaceAndRoster() {
        var wide = ShanhaiLoadingLayout.glassPanel(640, 400, true);
        var centered = ShanhaiLoadingLayout.glassPanel(320, 240, false);
        var narrow = ShanhaiLoadingLayout.glassPanel(150, 240, false);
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
            var panel = ShanhaiLoadingLayout.glassPanel(size[0], size[1], false);
            assertTrue(panel.y() >= 52 && panel.footerY() < size[1]);
            assertTrue(panel.rowCapacity() >= 2);
            assertTrue(panel.contentTop() + 20 + panel.rowCapacity() * panel.lineHeight() <= panel.contentBottom());
        }
        var wide = ShanhaiLoadingLayout.glassPanel(640, 400, true);
        assertEquals(259, wide.x() + wide.width());
        assertEquals(64, wide.y());
        for (int width = 320; width <= 640; width++) {
            var panel = ShanhaiLoadingLayout.glassPanel(width, 240, true);
            assertTrue(panel.y() >= ShanhaiLoadingLayout.CREDIT_HEIGHT
                    || width - panel.x() - panel.width() >= ShanhaiLoadingLayout.CREDIT_WIDTH);
            assertTrue(panel.rowCapacity() >= 2);
        }
    }
}
