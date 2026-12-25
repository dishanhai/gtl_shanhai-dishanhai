package com.dishanhai.gt_shanhai.client.loading;

import com.dishanhai.gt_shanhai.client.loading.SponsorCredits.Credit;
import com.dishanhai.gt_shanhai.client.loading.SponsorCredits.Tier;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Random;
import java.util.concurrent.TimeUnit;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

class SponsorRosterTest {
    private static final String URL = "https://example.invalid/sponsors-v2.json";
    private static final long PERIOD = TimeUnit.MINUTES.toMillis(15);
    private static final Instant START = Instant.parse("2026-12-18T10:30:00Z");
    private static final String ROW = """
            {"name":"同名","records":["2026-10-01","2026-11-02","2026-12-10"],"totalFen":12345,
             "tiers":["advanced",{"label":"新方案"},"custom"]}""";
    private static final String SNAPSHOT = snapshot(1, ROW);
    private long now;
    private boolean meteors = true;
    @TempDir Path client;
    private final SponsorRoster roster = newRoster();

    private SponsorRoster newRoster() {
        return new SponsorRoster(() -> START.plusMillis(now), () -> now, () -> meteors,
                () -> client.resolve("sponsor_feed_seen"));
    }

    private static String snapshot(int revision, String rows) {
        return """
                {"schemaVersion":2,"revision":%d,"generatedAt":"2026-12-18T10:30:00Z",
                 "expiresAt":"2026-12-19T10:30:00Z","sponsors":[%s]}""".formatted(revision, rows);
    }

    private void receive(String data) {
        roster.refresh(now, URL, Runnable::run, uri -> data.getBytes(UTF_8), false);
    }

    private static Credit credit(String name, String amount, Tier... tiers) {
        return new Credit(name, "", amount, List.of(tiers), "", List.of(""));
    }

    @Test void historyIsOnlyForMeteorsAndNeverSupplementsAnOnlineRow() throws IOException {
        var history = SponsorCredits.meteorHistory();
        var first = roster.session(1);
        assertEquals(history.size(), first.size());
        assertTrue(first.containsAll(history));
        assertTrue(roster.current().isEmpty());
        assertNull(roster.updatedAt());
        meteors = false;
        assertTrue(roster.session(1).isEmpty());
        meteors = true;
        roster.refresh(now, URL, Runnable::run, uri -> { throw new IOException("offline"); }, false);
        assertEquals(history.size(), roster.session(1).size());
        assertTrue(roster.current().isEmpty());
        assertFalse(Files.exists(client.resolve("sponsor_feed_seen")));
        now += PERIOD;
        receive(snapshot(2, "{\"name\":\"同名\",\"records\":[\"\"]}"));
        assertEquals(List.of(credit("同名", "")), roster.session(1));
        assertEquals(roster.current(), roster.session(1));
        assertEquals(0, Files.size(client.resolve("sponsor_feed_seen")));
        roster.disable();
        assertTrue(roster.session(2).isEmpty());
        assertTrue(newRoster().session(3).isEmpty());
    }

    @Test void emptyFeedWithdrawsHistoryEvenAcrossRestartAndEndpointChange() {
        roster.session(1);
        receive(snapshot(1, ""));
        assertTrue(roster.session(1).isEmpty());
        roster.refresh(now, URL + "?new", Runnable::run, uri -> { throw new IOException("offline"); }, false);
        assertTrue(roster.session(1).isEmpty());
        assertTrue(newRoster().session(1).isEmpty());
    }

    @Test void prioritizesOnlyPublishedTiersAndAmounts() {
        var custom = new Tier("custom", null);
        var below = credit("同名", "65.99", new Tier(null, "新方案"));
        var reached = credit("同名", "66");
        var historical = credit("同名", "", custom, new Tier("max", null));
        var input = List.of(below, reached, historical);
        var first = SponsorRoster.ordered(input, new Random(1));
        assertEquals(List.of(reached, historical, below), first);
        assertThrows(UnsupportedOperationException.class, first::clear);
        assertEquals(List.of(below, reached, historical), input);
    }

    @Test void sortsPinnedRowsByAmountAndLeavesOthersUnranked() {
        var max = new Tier("max", null);
        var tea = new Tier("tea", null);
        var a = credit("A", "66", max);
        var b = credit("B", "132", max);
        var c = credit("C", "66.01", tea);
        var d = credit("D", "66", tea);
        var e = credit("E", "65.99", tea);
        var f = credit("F", "");
        var input = List.of(e, a, c, f, b, d);
        assertEquals(List.of(b, c, a, d, e, f), SponsorRoster.ordered(input, new Random(1)));
    }

    @Test void readsPublicRowsWithoutMergingEqualNicknamesOrGuessingTiers() throws IOException {
        String data = snapshot(1, ROW + """
                ,{"name":"同名","records":[""]}""");
        var credits = SponsorCredits.read(new ByteArrayInputStream(data.getBytes(UTF_8))).sponsors();
        assertEquals(2, credits.size());
        assertEquals("2026-10-01 … 2026-12-10", credits.get(0).dates());
        assertEquals("123.45", credits.get(0).amount());
        assertEquals(List.of(new Tier("advanced", null), new Tier(null, "新方案"), new Tier("custom", null)),
                credits.get(0).tiers());
        assertEquals(credit("同名", ""), credits.get(1));
        assertThrows(UnsupportedOperationException.class, credits::clear);
        assertThrows(UnsupportedOperationException.class, credits.get(0).tiers()::clear);
        assertThrows(UnsupportedOperationException.class, credits.get(0).records()::clear);
    }

    @Test void rejectsPartialPrivateFutureAndOverlongSnapshotsAsAWhole() {
        for (String data : List.of("[]", SNAPSHOT + "[]", snapshot(1, ROW + ",{}"),
                SNAPSHOT.replace("12345", "0"), SNAPSHOT.replace("12345", "3.14"),
                SNAPSHOT.replace("12345", "\"12345\""), SNAPSHOT.replace("10-01", "02-30"),
                SNAPSHOT.replace("同名", "§c样例"), SNAPSHOT.replace("新方案", "换\\n行"),
                SNAPSHOT.replace("advanced", "invalid_key"),
                SNAPSHOT.replace("18T10:30:00", "18T10:30:01"),
                SNAPSHOT.replace("19T10:30:00", "19T10:30:01"),
                SNAPSHOT.replace("12345", "12345,\"user_id\":\"private\""),
                SNAPSHOT.replace("12345", "12345,\"totalFen\":1"))) {
            receive(data);
            assertEquals("error", roster.state(), data);
            assertTrue(roster.current().isEmpty(), data);
            assertNull(roster.updatedAt());
            roster.disable();
        }
    }

    @Test void newSnapshotImmediatelyReplacesFrozenSessionAndEmptyRevocationCannotRollBack() {
        var tasks = new ArrayDeque<Runnable>();
        roster.refresh(now, URL, tasks::add, uri -> {
            assertEquals(URL, uri.toString());
            return SNAPSHOT.getBytes(UTF_8);
        }, false);
        assertEquals("loading", roster.state());
        assertTrue(roster.session(1).isEmpty());
        tasks.remove().run();
        var first = roster.session(1);
        assertEquals("123.45", first.get(0).amount());
        assertSame(first, roster.session(1));
        assertEquals("ready", roster.state());
        assertEquals(START, roster.updatedAt());
        now += PERIOD;
        receive(snapshot(2, ROW.replace("12345", "13000")));
        assertEquals("130", roster.session(1).get(0).amount());
        now += PERIOD;
        receive(snapshot(3, ""));
        assertEquals("empty", roster.state());
        assertTrue(roster.session(1).isEmpty());
        for (String stale : List.of(SNAPSHOT, snapshot(3, ROW))) {
            now += PERIOD;
            receive(stale);
            assertEquals("error", roster.state());
            assertTrue(roster.current().isEmpty());
            assertTrue(roster.session(1).isEmpty());
        }
    }

    @Test void sameRevisionCannotUndoWithdrawalAcrossNetworkToggle() {
        receive(snapshot(3, ""));
        roster.disable();
        receive(snapshot(3, ROW));
        assertEquals("error", roster.state());
        assertTrue(roster.current().isEmpty());
        now += PERIOD;
        receive(snapshot(3, ""));
        assertEquals("empty", roster.state());
    }

    @Test void failedDownloadHonorsRefreshIntervalAndNeverExtendsExpiry() {
        receive(SNAPSHOT);
        now += PERIOD;
        roster.refresh(now, URL, Runnable::run, uri -> { throw new IOException("offline"); }, false);
        assertEquals("error", roster.state());
        assertEquals("123.45", roster.session(1).get(0).amount());
        roster.refresh(2 * PERIOD - 1, URL, task -> fail("early retry"), uri -> fail("early download"), false);
        now = 2 * PERIOD;
        receive(SNAPSHOT);
        assertEquals("ready", roster.state());
        now = TimeUnit.DAYS.toMillis(1) - 1;
        assertEquals(1, roster.current().size());
        now++;
        assertTrue(roster.session(1).isEmpty());
        assertTrue(roster.current().isEmpty());
        assertNull(roster.updatedAt());
        assertEquals("error", roster.state());
        receive(SNAPSHOT);
        assertTrue(roster.current().isEmpty());
    }

    @Test void disablingMeteorsLeavesWallVisibleAndDisablingOnlinePurgesBoth() {
        receive(SNAPSHOT);
        meteors = false;
        assertTrue(roster.session(1).isEmpty());
        assertEquals(1, roster.current().size());
        meteors = true;
        assertEquals(1, roster.session(1).size());
        roster.refresh(now, "  ", task -> fail("unexpected work"), uri -> fail("unexpected download"), false);
        assertTrue(roster.current().isEmpty());
        assertTrue(roster.session(1).isEmpty());
        assertEquals("offline", roster.state());
        assertNull(roster.updatedAt());
    }

    @Test void ignoresQueuedAndInFlightResultsAfterDisableOrSupersession() {
        var tasks = new ArrayDeque<Runnable>();
        roster.refresh(now, URL, tasks::add, uri -> fail("cancelled before start"), false);
        roster.disable();
        tasks.remove().run();
        roster.refresh(now, URL, tasks::add, uri -> {
            roster.disable();
            return SNAPSHOT.getBytes(UTF_8);
        }, false);
        tasks.remove().run();
        assertEquals("offline", roster.state());
        assertTrue(roster.current().isEmpty());
        roster.refresh(now, URL, tasks::add, uri -> {
            now += PERIOD;
            receive(snapshot(2, ""));
            return snapshot(3, ROW).getBytes(UTF_8);
        }, false);
        tasks.remove().run();
        assertEquals("empty", roster.state());
        assertTrue(roster.current().isEmpty());
    }

    @Test void manualRefreshHasThirtySecondCooldownAndDoesNotQueueDuplicates() {
        receive(SNAPSHOT);
        now = 29_999;
        roster.refresh(now, URL, task -> fail("early refresh"), uri -> fail("early download"), true);
        assertEquals("cooldown", roster.state());
        now++;
        assertEquals("ready", roster.state());
        roster.refresh(now, URL, Runnable::run, uri -> snapshot(2, "").getBytes(UTF_8), true);
        assertEquals("empty", roster.state());
    }

    @Test void migratesOnlyLegacyDefaultEndpoint() {
        var json = new JsonObject();
        String base = "https://dishanhai.github.io/gtl_shanhai-dishanhai/";
        assertEquals(base + "sponsors-v2.json", ShanhaiLoadingPreferences.sponsorEndpoint(json));
        json.addProperty("sponsorFeedUrl", base + "sponsors.json");
        assertEquals(base + "sponsors-v2.json", ShanhaiLoadingPreferences.sponsorEndpoint(json));
        json.addProperty("sponsorFeedUrl", " https://example.invalid/sponsors.json ");
        assertEquals("https://example.invalid/sponsors.json", ShanhaiLoadingPreferences.sponsorEndpoint(json));
        json.addProperty("sponsorFeedUrl", "  ");
        assertEquals("", ShanhaiLoadingPreferences.sponsorEndpoint(json));
    }
}
