package com.dishanhai.gt_shanhai.common.machine.starlifter;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Per physical evolution site. Counts receipts, not recipe quotes, UI visits or time spent waiting. */
final class StellarTerminalLog {
    static final int MAX_POINTS = 48, MAX_EVENTS = 48, STEP = 100;
    static final String[] KEYS = {"intakeEu", "spentEu", "harvestSu", "exportItems", "exportFluid", "cycles", "runTicks"};
    static final int INTAKE = 0, SPENT = 1, HARVEST = 2, ITEMS = 3, FLUID = 4, CYCLES = 5, TICKS = 6;
    private final BigInteger[] counters = new BigInteger[KEYS.length];
    private final ArrayDeque<CompoundTag> points = new ArrayDeque<>(), events = new ArrayDeque<>();
    private long started = -1, lastSeen = -1, sampleTick = -1;
    private boolean gap = true, restartNotice;
    private long pointEpoch;
    private int previousBand = -1;
    private String lastFault = "", lastBinding;
    private long eventVersion, pointVersion;

    /** Two consecutive, matching successful settlements. Not persisted: reloaded sites must re-establish continuity. */
    record CycleScope(String recipe, int duration, int stage, long budget, long minimum, StellarStarPriority priority,
                      List<UUID> targets, BigInteger reserve, StellarReserveCost cost, long topology) {
        CycleScope { targets = List.copyOf(targets); }
    }
    private CycleScope receiptScope;
    private long receiptTick = -1, receiptParallel, receiptSequence;
    private BigInteger receiptAfter, lastDebit, pairedDebit;

    void clearForecast() { receiptScope = null; pairedDebit = null; }
    void settlement(long tick, long sequence, long parallel, CycleScope scope, BigInteger before, BigInteger after) {
        var debit = before.subtract(after);
        if (debit.signum() < 0 || parallel <= 0) { clearForecast(); return; }
        // Other sites touching this star, changed policies and extended interruptions invalidate the pair.
        boolean consecutive = scope.equals(receiptScope) && sequence > receiptSequence && sequence - receiptSequence == 1
                && tick > receiptTick && tick - receiptTick <= (long) scope.duration + 4 && parallel == receiptParallel
                && before.equals(receiptAfter);
        pairedDebit = consecutive ? lastDebit.add(debit) : null;
        receiptScope = scope; receiptTick = tick; receiptSequence = sequence; receiptParallel = parallel;
        receiptAfter = after; lastDebit = debit;
    }
    BigInteger pairedDebit(long now, CycleScope scope, BigInteger remaining, long parallel) {
        return pairedDebit != null && pairedDebit.signum() > 0 && parallel == receiptParallel && scope.equals(receiptScope)
                && now >= receiptTick && now - receiptTick <= (long) scope.duration + 4 && remaining.equals(receiptAfter)
                ? pairedDebit : null;
    }
    boolean hasForecast() { return pairedDebit != null && pairedDebit.signum() > 0; }

    StellarTerminalLog() { Arrays.fill(counters, BigInteger.ZERO); }

    void add(int key, BigInteger amount) {
        if (amount.signum() > 0) counters[key] = counters[key].add(amount);
    }

    void event(long tick, String kind, String detail) {
        if (tick < 0) return;
        switch (kind) {
            case "paused", "enabled", "material", "promotion", "bound", "unbound", "blocker" -> clearForecast();
        }
        CompoundTag entry = new CompoundTag();
        entry.putLong("t", tick);
        entry.putLong("id", ++eventVersion);
        entry.putString("kind", kind);
        if (!detail.isEmpty()) entry.putString("detail", detail);
        append(events, entry, MAX_EVENTS);
        if (started < 0) started = tick;
    }

    void condition(long tick, String fault) {
        if (lastFault.equals(fault)) return;
        if (!lastFault.isEmpty()) event(tick, "recovery", lastFault);
        if (!fault.isEmpty()) event(tick, "blocker", fault);
        lastFault = fault;
    }

    void binding(long tick, String address) {
        if (lastBinding != null && !lastBinding.equals(address)) {
            if (!lastBinding.isEmpty()) event(tick, "unbound", lastBinding);
            if (!address.isEmpty()) event(tick, "bound", address);
        }
        lastBinding = address;
    }

    void reserve(long tick, BigInteger remaining, BigInteger original) {
        if (original.signum() <= 0) return;
        int band = remaining.multiply(BigInteger.valueOf(4)).divide(original).intValue();
        if (previousBand >= 0 && band < previousBand) event(tick, "reserve", remaining.toString());
        previousBand = band;
    }

    /** A loaded server machine tick, never a client frame. No interpolation across unload, pause or restart. */
    boolean observe(long tick, long parallel) {
        if (tick < 0 || tick == lastSeen) return false;
        if (started < 0) started = tick;
        if (restartNotice) { event(tick, "meter_reset", ""); restartNotice = false; }
        if (lastSeen < 0 || tick < lastSeen || tick - lastSeen > 1) { gap = true; clearForecast(); }
        lastSeen = tick;
        if (sampleTick >= 0 && tick >= sampleTick && tick - sampleTick < STEP) return false;
        if (tick < sampleTick) { points.clear(); pointEpoch++; }
        CompoundTag point = counters();
        point.putLong("t", tick);
        point.putLong("id", ++pointVersion);
        point.putLong("parallel", parallel);
        point.putBoolean("gap", gap);
        append(points, point, MAX_POINTS);
        gap = false;
        sampleTick = tick;
        return true;
    }

    void sampleHome(BigInteger remaining) { points.getLast().putString("home", remaining.toString()); }

    private static void append(ArrayDeque<CompoundTag> ring, CompoundTag entry, int max) {
        if (ring.size() == max) ring.removeFirst();
        ring.addLast(entry);
    }
    private CompoundTag counters() {
        CompoundTag tag = new CompoundTag();
        for (int i = 0; i < counters.length; i++) tag.putString(KEYS[i], counters[i].toString());
        return tag;
    }
    CompoundTag summary() {
        CompoundTag tag = counters();
        tag.putLong("since", started);
        if (sampleTick >= 0) tag.putLong("sample", sampleTick);
        return tag;
    }
    private static ListTag list(ArrayDeque<CompoundTag> ring) {
        ListTag result = new ListTag();
        // Entries are immutable after append. Never return a mutable backing ring.
        result.addAll(ring);
        return result;
    }
    long pointEpoch() { return pointEpoch; }
    boolean started() { return started >= 0; }
    long pointVersion() { return pointVersion; }
    long eventVersion() { return eventVersion; }
    CompoundTag history() {
        CompoundTag tag = new CompoundTag();
        tag.put("points", list(points));
        tag.put("events", list(events));
        return tag;
    }
    CompoundTag changes(long fromPoint, long fromEvent) {
        var result = new CompoundTag();
        suffix(result, "points", points, fromPoint);
        suffix(result, "events", events, fromEvent);
        return result;
    }
    private static void suffix(CompoundTag out, String key, ArrayDeque<CompoundTag> ring, long after) {
        var suffix = new ListTag();
        for (var row : ring) if (row.getLong("id") > after) suffix.add(row);
        if (!suffix.isEmpty()) out.put(key, suffix);
    }
    static void apply(CompoundTag cache, CompoundTag delta) {
        if (delta.getBoolean("reset")) {
            cache.remove("points");
            cache.remove("events");
        }
        for (String key : new String[]{"points", "events"}) {
            if (!delta.contains(key, Tag.TAG_LIST)) continue;
            var known = cache.getList(key, Tag.TAG_COMPOUND);
            long lastId = known.isEmpty() ? -1 : known.getCompound(known.size() - 1).getLong("id");
            var updates = delta.getList(key, Tag.TAG_COMPOUND);
            for (int i = 0; i < updates.size(); i++) {
                var row = updates.getCompound(i);
                if (row.getLong("id") <= lastId) continue;
                if (known.size() >= ("points".equals(key) ? MAX_POINTS : MAX_EVENTS)) known.remove(0);
                known.add(row);
                lastId = row.getLong("id");
            }
            cache.put(key, known);
        }
    }
    CompoundTag save() {
        CompoundTag tag = summary();
        tag.merge(history());
        tag.putInt("band", previousBand);
        tag.putString("fault", lastFault);
        if (lastBinding != null) tag.putString("binding", lastBinding);
        return tag;
    }
    void load(CompoundTag tag) {
        clearForecast();
        if (!tag.contains("since", Tag.TAG_LONG)) return;
        started = tag.getLong("since");
        // Optional observational data must not make a previously valid production ledger unusable.
        try {
            for (int i = 0; i < counters.length; i++) {
                counters[i] = new BigInteger(tag.getString(KEYS[i]));
                if (counters[i].signum() < 0) throw new NumberFormatException(KEYS[i]);
            }
        } catch (NumberFormatException corruptObservation) {
            Arrays.fill(counters, BigInteger.ZERO);
            started = -1; lastSeen = -1; sampleTick = -1; gap = true;
            eventVersion = pointVersion = 0; pointEpoch++; previousBand = -1; lastFault = "";
            points.clear(); events.clear(); lastBinding = null; restartNotice = true;
            return;
        }
        points.clear(); events.clear();
        loadRing(tag.getList("points", Tag.TAG_COMPOUND), points, MAX_POINTS);
        loadRing(tag.getList("events", Tag.TAG_COMPOUND), events, MAX_EVENTS);
        sampleTick = points.isEmpty() ? -1 : points.getLast().getLong("t");
        previousBand = tag.contains("band") ? tag.getInt("band") : -1;
        lastFault = tag.getString("fault");
        lastBinding = tag.contains("binding", Tag.TAG_STRING) ? tag.getString("binding") : null;
        lastSeen = -1; gap = true;
        eventVersion = events.isEmpty() ? 0 : events.getLast().getLong("id");
        pointVersion = points.isEmpty() ? 0 : points.getLast().getLong("id");
    }
    private static void loadRing(ListTag list, ArrayDeque<CompoundTag> ring, int max) {
        for (int i = Math.max(0, list.size() - max); i < list.size(); i++) {
            var item = list.getCompound(i);
            if (item.contains("t", Tag.TAG_LONG)) ring.addLast(item);
        }
    }
}
