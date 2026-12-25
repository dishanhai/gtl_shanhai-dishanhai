package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.gtlcore.gtlcore.api.machine.computation.ComputationSource;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/** A controller owns one budget across every optical and cloud route. Server thread only. */
public final class StellarDispatch {
    private static final String KEY = "MillenniumDispatch";
    private static final int LIMIT = 32;
    private record Rule(long reserved, long limit) {}
    private final Map<String, Rule> rules = new LinkedHashMap<>();
    private final Map<String, Long> seen = new LinkedHashMap<>();
    private final Map<String, Long> spent = new LinkedHashMap<>();
    private long epoch = Long.MIN_VALUE;
    private long exported, peakExport;
    private long revision;
    record Request(String address, long pendingGrants) {}
    private static final Request SHARED = new Request("", 0);
    private Request requester = SHARED;
    private Tag preserved;

    static String address(MetaMachine controller) {
        var p = controller.getPos();
        return controller.getDefinition().getId().getPath() + " " + controller.getLevel().dimension().location()
                + " " + p.getX() + " " + p.getY() + " " + p.getZ();
    }

    // Keep GTL's real source identity intact. Wrapping the source would bypass other grants.
    private Request select(String address, long tick, long pendingGrants) {
        var previous = requester;
        requester = new Request(address, pendingGrants);
        if (!address.isEmpty() && address.length() <= 256) {
            if (!seen.containsKey(address) && seen.size() == LIMIT) seen.remove(seen.keySet().iterator().next());
            seen.put(address, tick);
        }
        return previous;
    }

    // GTL advances all previous demands on its first query of each tick. Let that happen
    // under the ordinary shared budget, before exposing any named reservation.
    Request selectNetwork(String address, long tick, ComputationSource host, LongSupplier networkFree) {
        var previous = requester;
        requester = SHARED;
        long held = 0;
        try {
            if (rules.containsKey(address)) {
                long free = networkFree.getAsLong();
                held = Math.max(0, host.gtlcore$availableComputation() - free);
            }
        } finally {
            requester = previous;
        }
        return select(address, tick, held);
    }

    void restore(Request previous) { requester = previous; }

    <T> T quote(String address, long tick, Supplier<T> operation) {
        var previous = select(address, tick, 0);
        try {
            return operation.get();
        } finally {
            requester = previous;
        }
    }

    private void advance(long tick) {
        if (epoch == tick) return;
        peakExport = Math.max(peakExport, exported);
        exported = 0;
        epoch = tick;
        spent.clear();
    }

    /** Called after the tick's transactions have closed. Does not advance or spend the optical budget. */
    long drainExport() {
        long peak = Math.max(exported, peakExport);
        exported = peakExport = 0;
        return peak;
    }

    /** A committed local withdrawal still spends GTL supply, but never lights an outgoing route. */
    void localPayment(long tick, long amount) {
        if (tick == epoch && amount > 0) exported = Math.max(0, exported - amount);
    }

    long available(long tick, long remaining) {
        advance(tick);
        if (preserved != null || remaining <= 0) return 0;
        if (rules.isEmpty()) return remaining;
        long shared = remaining;
        long cap = remaining;
        long priority = 0;
        for (var row : rules.entrySet()) {
            var rule = row.getValue();
            long used = spent.getOrDefault(row.getKey(), 0L);
            long hold = Math.max(0, rule.reserved - used);
            if (row.getKey().equals(requester.address)) {
                cap = Math.max(0, rule.limit - used);
                // The scheduler subtracts existing grants *after* reading this value.
                // Apply the consumer limit to ungranted work, even near Long.MAX_VALUE.
                cap += Math.min(requester.pendingGrants, Long.MAX_VALUE - cap);
                priority = Math.min(remaining, hold);
            } else shared = Math.max(0, shared - hold);
        }
        return Math.min(cap, Math.max(priority, shared));
    }

    ComputationSource.Receipt withdraw(long tick, ComputationSource source, long amount) {
        if (amount <= 0 || amount > available(tick, source.gtlcore$availableComputation()) - requester.pendingGrants) return null;
        var receipt = source.gtlcore$withdrawComputation(amount);
        if (receipt == null) return null;
        // One buffer's net withdrawals cannot exceed its signed-long supply for this epoch.
        exported += amount;
        String key = requester.address;
        if (!key.isEmpty()) spent.merge(key, amount, Math::addExact);
        return new ComputationSource.Receipt(amount, () -> {
            receipt.refund().run();
            if (epoch == tick) {
                exported = Math.max(0, exported - amount);
                if (!key.isEmpty()) spent.computeIfPresent(key, (ignored, value) -> Math.max(0, value - amount));
            }
        });
    }

    public long revision() { return revision; }

    public boolean configure(String key, long reserve, long maximum, long capacity) {
        if (preserved != null || key.isBlank() || reserve < 0 || maximum < reserve
                || !rules.containsKey(key) && !seen.containsKey(key)) return false;
        if (reserve == 0 && maximum == Long.MAX_VALUE) {
            if (rules.remove(key) == null) return false;
        } else {
            if (!rules.containsKey(key) && rules.size() >= LIMIT) return false;
            long free = capacity;
            for (var row : rules.entrySet()) {
                if (!row.getKey().equals(key)) free = Math.max(0, free - row.getValue().reserved);
            }
            if (reserve > free && reserve > rules.getOrDefault(key, new Rule(0, 0)).reserved) return false;
            rules.put(key, new Rule(reserve, maximum));
        }
        revision++;
        return true;
    }

    private static CompoundTag entry(String key, Rule rule) {
        var row = new CompoundTag();
        row.putString("Address", key);
        row.putLong("Reserve", rule.reserved);
        row.putLong("Limit", rule.limit);
        return row;
    }

    public ListTag view(long tick) {
        advance(tick);
        var all = new LinkedHashMap<>(rules);
        seen.forEach((key, time) -> {
            if (tick - time <= 1200) all.putIfAbsent(key, new Rule(0, Long.MAX_VALUE));
        });
        var list = new ListTag();
        all.forEach((key, rule) -> {
            var row = entry(key, rule);
            row.putLong("Spent", spent.getOrDefault(key, 0L));
            row.putBoolean("Recent", seen.containsKey(key) && tick - seen.get(key) <= 40);
            list.add(row);
        });
        return list;
    }

    void save(CompoundTag tag) {
        if (preserved != null) {
            tag.put(KEY, preserved.copy());
            return;
        }
        var data = new CompoundTag();
        data.putInt("Schema", 1);
        var list = new ListTag();
        rules.forEach((key, rule) -> list.add(entry(key, rule)));
        data.put("Rules", list);
        tag.put(KEY, data);
    }

    void load(CompoundTag tag) {
        exported = peakExport = 0;
        seen.clear();
        rules.clear();
        spent.clear();
        preserved = null;
        revision++;
        if (!tag.contains(KEY)) return;
        preserved = tag.get(KEY).copy();
        if (!(preserved instanceof CompoundTag data) || !data.contains("Schema", Tag.TAG_INT)
                || data.getInt("Schema") != 1 || !(data.get("Rules") instanceof ListTag list)
                || list.size() > LIMIT || !list.isEmpty() && list.getElementType() != Tag.TAG_COMPOUND) return;
        var parsed = new LinkedHashMap<String, Rule>();
        for (int i = 0; i < list.size(); i++) {
            var row = list.getCompound(i);
            String key = row.getString("Address");
            long reserve = row.getLong("Reserve"), max = row.getLong("Limit");
            if (key.isBlank() || key.length() > 256 || !row.contains("Reserve", Tag.TAG_LONG)
                    || !row.contains("Limit", Tag.TAG_LONG) || reserve < 0 || max < reserve
                    || parsed.put(key, new Rule(reserve, max)) != null) return;
        }
        rules.putAll(parsed);
        preserved = null;
    }
}
