package com.dishanhai.gt_shanhai.client.loading;

import com.dishanhai.gt_shanhai.client.loading.SponsorCredits.Credit;
import com.dishanhai.gt_shanhai.client.loading.SponsorCredits.Snapshot;
import com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths;
import net.minecraft.Util;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.apache.logging.log4j.LogManager;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

@Mod.EventBusSubscriber(modid = "gt_shanhai", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SponsorRoster {
    static final long MAX_FEN = 6600L;
    static final SponsorRoster INSTANCE = new SponsorRoster(Instant::now, Util::getMillis,
            ShanhaiLoadingPreferences::sponsorMeteors, () -> ShanhaiConfigPaths.clientDir().resolve("sponsor_feed_seen"));
    private final Supplier<Instant> clock;
    private final LongSupplier millis;
    private final BooleanSupplier meteors;
    private final Supplier<Path> feedMarker;
    private List<Credit> history;
    private boolean feedSeen;
    // Keep names in memory only. An expired snapshot must never be revived by a failed fetch.
    private Snapshot latest;
    private List<Credit> visible;
    private long sessionId;
    private long generation;
    private long lastRevision = -1;
    private byte[] lastDigest;
    private String endpoint = "";
    private String status = "offline";
    private boolean cooldown;
    private long nextManual = Long.MIN_VALUE;
    private long nextRefresh = Long.MIN_VALUE;

    SponsorRoster(Supplier<Instant> clock, LongSupplier millis, BooleanSupplier meteors, Supplier<Path> feedMarker) {
        this.clock = clock;
        this.millis = millis;
        this.meteors = meteors;
        this.feedMarker = feedMarker;
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> INSTANCE.tick(Util.getMillis()));
    }

    void tick(long now) {
        synchronized (this) { expire(); }
        if (now < nextRefresh) return;
        refresh(now, ShanhaiLoadingPreferences.sponsorFeedUrl(), Util.ioPool(), SponsorFeed::download, false);
    }

    void refreshNow() {
        refresh(millis.getAsLong(), ShanhaiLoadingPreferences.sponsorFeedUrl(), Util.ioPool(), SponsorFeed::download, true);
    }

    synchronized void disable() {
        generation++;
        latest = null;
        visible = null;
        cooldown = false;
        status = "offline";
        nextManual = nextRefresh = Long.MIN_VALUE;
    }

    // Schedule from the client thread. Late workers cannot restore names cleared by a newer request.
    synchronized void refresh(long now, String url, Executor io, Download download, boolean manual) {
        if (url.isBlank()) {
            if (!status.equals("offline")) disable();
            return;
        }
        if (!url.equals(endpoint)) {
            disable();
            endpoint = url;
            lastRevision = -1;
            lastDigest = null;
        }
        if (!manual && now < nextRefresh) return;
        if (manual && now < nextManual) {
            cooldown = !status.equals("loading");
            return;
        }
        nextRefresh = now + TimeUnit.MINUTES.toMillis(15);
        nextManual = now + TimeUnit.SECONDS.toMillis(30);
        cooldown = false;
        status = "loading";
        long request = ++generation;
        try {
            io.execute(() -> {
                synchronized (this) {
                    if (request != generation) return;
                }
                try {
                    byte[] body = download.fetch(URI.create(url));
                    complete(request, SponsorCredits.read(new ByteArrayInputStream(body)),
                            MessageDigest.getInstance("SHA-256").digest(body));
                } catch (IOException | RuntimeException | NoSuchAlgorithmException invalid) {
                    complete(request, null, null);
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException rejected) {
            complete(request, null, null);
        }
    }

    private synchronized void complete(long request, Snapshot snapshot, byte[] digest) {
        if (request != generation) return;
        Instant now = clock.get();
        if (snapshot == null || !valid(snapshot, now) || snapshot.revision() < lastRevision
                || (snapshot.revision() == lastRevision && !MessageDigest.isEqual(lastDigest, digest))) {
            status = "error";
            LogManager.getLogger("gt_shanhai:loading").warn("Sponsor feed unavailable or invalid");
            return;
        }
        if (latest == null || !latest.sponsors().equals(snapshot.sponsors())) visible = null;
        retireHistory();
        latest = snapshot;
        lastRevision = snapshot.revision();
        lastDigest = digest;
        status = latest.sponsors().isEmpty() ? "empty" : "ready";
    }

    // The export has no stable account IDs. Even a non-empty feed can omit a person or a field.
    // Never merge it with history or revive history on expiry, disconnect or restart.
    private void retireHistory() {
        history = List.of();
        if (feedSeen) return;
        try {
            Path marker = feedMarker.get();
            if (!Files.exists(marker)) {
                Files.createDirectories(marker.getParent());
                Files.createFile(marker);
            }
            feedSeen = true;
        } catch (IOException failure) {
            LogManager.getLogger("gt_shanhai:loading").warn("Unable to remember sponsor feed update", failure);
        }
    }

    private List<Credit> historicalMeteors() {
        if (history == null) {
            history = List.of();
            try {
                if (Files.notExists(feedMarker.get())) history = SponsorCredits.meteorHistory();
            } catch (IOException invalid) {
                LogManager.getLogger("gt_shanhai:loading").warn("Historical meteor credits unavailable");
            }
        }
        return history;
    }

    private static boolean valid(Snapshot snapshot, Instant now) {
        return !now.isBefore(snapshot.generatedAt()) && now.isBefore(snapshot.expiresAt());
    }

    private void expire() {
        if (latest != null && !valid(latest, clock.get())) {
            latest = null;
            visible = null;
            if (!status.equals("loading")) status = "error";
        }
    }

    synchronized String state() {
        expire();
        return cooldown && millis.getAsLong() < nextManual ? "cooldown" : status;
    }

    synchronized Instant updatedAt() {
        expire();
        return latest == null ? null : latest.generatedAt();
    }

    synchronized List<Credit> current() {
        expire();
        return latest == null ? List.of() : latest.sponsors();
    }

    synchronized List<Credit> session(long id) {
        expire();
        if (!meteors.getAsBoolean()) return List.of();
        if (visible == null || sessionId != id) {
            if (latest == null && status.equals("loading")) return List.of();
            visible = ordered(latest == null ? historicalMeteors() : latest.sponsors(), ThreadLocalRandom.current());
            sessionId = id;
        }
        return visible;
    }

    static List<Credit> ordered(List<Credit> credits, Random random) {
        var pinned = new ArrayList<Credit>();
        var others = new ArrayList<Credit>();
        for (Credit credit : credits) {
            (isPinned(credit) ? pinned : others).add(credit);
        }
        pinned.sort(Comparator.comparingLong(SponsorRoster::fen).reversed()
                .thenComparing(SponsorRoster::hasMaxTier, Comparator.reverseOrder())
                .thenComparing(SponsorRoster::latestDate, Comparator.reverseOrder())
                .thenComparing(Credit::name));
        Collections.shuffle(others, random);
        pinned.addAll(others);
        return List.copyOf(pinned);
    }

    private static boolean isPinned(Credit credit) {
        return hasMaxTier(credit) || fen(credit) >= MAX_FEN;
    }

    private static boolean hasMaxTier(Credit credit) {
        return credit.tiers().stream().anyMatch(t -> "max".equals(t.key()));
    }

    private static long fen(Credit credit) {
        return credit.amount().isEmpty() ? 0L
                : new BigDecimal(credit.amount()).movePointRight(2).longValueExact();
    }

    private static LocalDate latestDate(Credit credit) {
        return credit.records().stream().filter(date -> !date.isEmpty())
                .map(LocalDate::parse).max(LocalDate::compareTo).orElse(LocalDate.MIN);
    }

    interface Download {
        byte[] fetch(URI endpoint) throws IOException;
    }
}
