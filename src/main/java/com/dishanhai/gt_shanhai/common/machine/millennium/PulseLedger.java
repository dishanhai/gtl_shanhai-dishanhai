package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.common.time.replay.ReplaySaveGuard;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;

import java.math.BigInteger;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Server-thread ledger shared by all dimensions. No item deposits, withdrawals or shop conversion. */
public final class PulseLedger extends SavedData {
    private static final String ID = "gt_shanhai_millennium_pulse";
    private static final int SCHEMA = 1;
    public static final int AUTO = 0, PROJECTION = 1, SPECTRUM = 2, CORE = 3, GALLERY = 4;
    public static final int AUTO_BATCHES = 16, CHARTS = 27;
    private static final int ALL_CHARTS = (1 << CHARTS) - 1;
    private static final Account EMPTY = new Account(BigInteger.ZERO, 0, 0, false, false, false, 0, 0);
    private final Map<UUID, Account> accounts = new LinkedHashMap<>();
    private final Map<UUID, Settlement> settlements = new LinkedHashMap<>();
    private CompoundTag preserved;

    public record Account(BigInteger balance, int charts, int projections, boolean spectrum, boolean core,
                          boolean gallery, int autoBatches, long revision) {}

    /** One high-water mark per producing controller, even when a copied cursor has a different owner. */
    private record Settlement(UUID owner, long block) {}

    public static PulseLedger get(ServerLevel level) {
        var server = level.getServer();
        return server.overworld().getDataStorage().computeIfAbsent(PulseLedger::load, () -> {
            var ledger = new PulseLedger();
            // DimensionDataStorage also invokes this factory on I/O failure. Never overwrite unreadable data.
            if (!Files.notExists(server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(ID + ".dat")))
                ledger.preserved = new CompoundTag();
            return ledger;
        }, ID);
    }

    public boolean valid() { return preserved == null; }
    public Account account(UUID owner) { return accounts.getOrDefault(owner, EMPTY); }

    private boolean matches(UUID owner, PulseMining work, long expected) {
        if (owner == null || !valid() || !work.valid() || !ReplaySaveGuard.allowsMutation()) return false;
        Settlement paid = settlements.get(work.series());
        return paid == null ? expected == 0 : owner.equals(paid.owner) && expected == paid.block;
    }

    /** Check before paying for another tick. A mismatched chunk and world ledger must not mint twice. */
    public boolean canMine(UUID owner, PulseMining work) {
        return work.blocks() < Long.MAX_VALUE && matches(owner, work, work.blocks());
    }

    public boolean credit(UUID owner, PulseMining work, PulseMining.Result result) {
        if (!work.issued(result) || !matches(owner, work, result.block() - 1)) return false;
        var a = account(owner);
        int charts = result.chart() < 0 ? a.charts : a.charts | (1 << result.chart());
        accounts.put(owner, new Account(a.balance.add(BigInteger.valueOf(result.coins())), charts,
                a.projections, a.spectrum, a.core, a.gallery, a.autoBatches, a.revision));
        settlements.put(work.series(), new Settlement(owner, result.block()));
        setDirty();
        return true;
    }

    public static int price(int product) {
        return switch (product) {
            case AUTO -> 24;
            case PROJECTION -> 300;
            case SPECTRUM -> 1_200;
            case CORE -> 6_000;
            case GALLERY -> 12_000;
            default -> -1;
        };
    }

    /** Purchase revisions reject replay across terminals without expiring a quote on every mined block. */
    public boolean purchase(UUID owner, int product, int chart, long revision) {
        if (owner == null || !valid() || !ReplaySaveGuard.allowsMutation()) return false;
        var a = account(owner);
        int cost = price(product);
        if (revision != a.revision || revision == Long.MAX_VALUE || cost <= 0
                || a.balance.compareTo(BigInteger.valueOf(cost)) < 0) return false;
        int projection = 0;
        if (product == PROJECTION) {
            if (chart < 0 || chart >= CHARTS) return false;
            projection = 1 << chart;
            if ((a.charts & projection) == 0 || (a.projections & projection) != 0) return false;
        } else if (chart != -1) return false;
        if (product == AUTO && a.autoBatches != 0
                || product == SPECTRUM && a.spectrum || product == CORE && a.core
                || product == GALLERY && (a.gallery || Integer.bitCount(a.projections) < 2)) return false;
        accounts.put(owner, new Account(a.balance.subtract(BigInteger.valueOf(cost)), a.charts,
                a.projections | projection, a.spectrum || product == SPECTRUM, a.core || product == CORE,
                a.gallery || product == GALLERY, product == AUTO ? AUTO_BATCHES : a.autoBatches, revision + 1));
        setDirty();
        return true;
    }

    public boolean useAuto(UUID owner) {
        var a = account(owner);
        if (!valid() || a.autoBatches == 0 || !ReplaySaveGuard.allowsMutation()) return false;
        accounts.put(owner, new Account(a.balance, a.charts, a.projections, a.spectrum, a.core, a.gallery,
                a.autoBatches - 1, a.revision));
        setDirty();
        return true;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        if (!valid()) return tag.merge(preserved);
        tag.putInt("Schema", SCHEMA);
        var owners = new ListTag();
        accounts.forEach((id, a) -> {
            var row = new CompoundTag();
            row.putUUID("Owner", id);
            row.putString("Balance", a.balance.toString());
            row.putInt("Charts", a.charts);
            row.putInt("Projections", a.projections);
            row.putBoolean("Spectrum", a.spectrum);
            row.putBoolean("Core", a.core);
            row.putBoolean("Gallery", a.gallery);
            row.putInt("Auto", a.autoBatches);
            row.putLong("Revision", a.revision);
            owners.add(row);
        });
        tag.put("Accounts", owners);
        var paid = new ListTag();
        settlements.forEach((series, settlement) -> {
            var row = new CompoundTag();
            row.putUUID("Series", series);
            row.putUUID("Owner", settlement.owner);
            row.putLong("Block", settlement.block);
            paid.add(row);
        });
        tag.put("Settlements", paid);
        return tag;
    }

    static PulseLedger load(CompoundTag tag) {
        var ledger = new PulseLedger();
        if (!ledger.read(tag)) {
            ledger = new PulseLedger();
            ledger.preserved = tag.copy();
        }
        return ledger;
    }

    private static boolean flag(CompoundTag tag, String key) {
        return tag.contains(key, Tag.TAG_BYTE) && (tag.getByte(key) == 0 || tag.getByte(key) == 1);
    }

    private boolean read(CompoundTag tag) {
        if (tag.size() != 3 || !tag.contains("Schema", Tag.TAG_INT) || tag.getInt("Schema") != SCHEMA
                || !(tag.get("Accounts") instanceof ListTag owners)
                || !(tag.get("Settlements") instanceof ListTag paid)) return false;
        for (Tag value : owners) {
            if (!(value instanceof CompoundTag row) || row.size() != 9 || !row.hasUUID("Owner")
                    || !row.contains("Balance", Tag.TAG_STRING) || !row.contains("Charts", Tag.TAG_INT)
                    || !row.contains("Projections", Tag.TAG_INT) || !row.contains("Auto", Tag.TAG_INT)
                    || !row.contains("Revision", Tag.TAG_LONG) || !flag(row, "Spectrum")
                    || !flag(row, "Core") || !flag(row, "Gallery")) return false;
            String balance = row.getString("Balance");
            if (!balance.matches("0|[1-9][0-9]{0,47}")) return false;
            var a = new Account(new BigInteger(balance), row.getInt("Charts"), row.getInt("Projections"),
                    row.getBoolean("Spectrum"), row.getBoolean("Core"), row.getBoolean("Gallery"),
                    row.getInt("Auto"), row.getLong("Revision"));
            if ((a.charts & ~ALL_CHARTS) != 0 || (a.projections & ~a.charts) != 0
                    || a.autoBatches < 0 || a.revision < 0 || accounts.put(row.getUUID("Owner"), a) != null)
                return false;
        }
        var blocks = new LinkedHashMap<UUID, BigInteger>();
        for (Tag value : paid) {
            if (!(value instanceof CompoundTag row) || row.size() != 3 || !row.hasUUID("Series")
                    || !row.hasUUID("Owner") || !row.contains("Block", Tag.TAG_LONG)) return false;
            var payment = new Settlement(row.getUUID("Owner"), row.getLong("Block"));
            if (payment.block <= 0 || !accounts.containsKey(payment.owner)
                    || settlements.put(row.getUUID("Series"), payment) != null) return false;
            blocks.merge(payment.owner, BigInteger.valueOf(payment.block), BigInteger::add);
        }
        for (var entry : accounts.entrySet())
            if (!consistent(entry.getValue(), blocks.get(entry.getKey()))) return false;
        return true;
    }

    /** Schema 1 prices and grant limits. A loaded account must be explainable by its paid blocks. */
    private static boolean consistent(Account a, BigInteger blocks) {
        if (blocks == null || blocks.compareTo(BigInteger.valueOf(Integer.bitCount(a.charts))) < 0) return false;
        int projections = Integer.bitCount(a.projections);
        int permanent = projections + (a.spectrum ? 1 : 0) + (a.core ? 1 : 0) + (a.gallery ? 1 : 0);
        long purchases = a.revision - permanent;
        if (a.gallery && projections < 2 || purchases < 0 || a.autoBatches > AUTO_BATCHES
                || purchases == 0 && a.autoBatches != 0) return false;
        int fixed = projections * price(PROJECTION) + (a.spectrum ? price(SPECTRUM) : 0)
                + (a.core ? price(CORE) : 0) + (a.gallery ? price(GALLERY) : 0);
        var earned = a.balance.add(BigInteger.valueOf(fixed))
                .add(BigInteger.valueOf(purchases).multiply(BigInteger.valueOf(price(AUTO))));
        return earned.compareTo(blocks.multiply(BigInteger.valueOf(12))) >= 0
                && earned.compareTo(blocks.multiply(BigInteger.valueOf(15))) <= 0;
    }
}
