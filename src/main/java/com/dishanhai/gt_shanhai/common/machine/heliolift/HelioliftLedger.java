package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/** One registry for all dimensions. Only the server thread may perform a compare-and-set. */
final class HelioliftLedger {
    static final int MAX_STARS = 4096;
    static final int MAX_STATIONS = 128;
    static final long LIMIT = 1L << 60;
    private static final Pattern KEY = Pattern.compile("[a-z0-9][a-z0-9_.-]{0,63}");
    private final Map<String, Star> systems = new LinkedHashMap<>();
    private final Map<String, Star> stars = new LinkedHashMap<>();
    private final Map<UUID, Star> projects = new LinkedHashMap<>();
    final UUID world;
    boolean enabled;

    HelioliftLedger(UUID world) { this.world = world; }

    static boolean key(String value) { return value != null && KEY.matcher(value).matches(); }

    static Tier tier(String spectrum) {
        if (spectrum == null) return null;
        return switch (spectrum) {
            case "F", "G", "K", "M" -> Tier.STANDARD;
            case "A", "B" -> Tier.AB;
            case "O" -> Tier.O;
            default -> null;
        };
    }

    enum Control { UPGRADE, RUN, DRAIN, PAUSE, CAP, EXPORT, REFUND, RELINK, RETIRE, UNBIND }

    static final class Station {
        final UUID id;
        final UUID owner;
        final long generation;
        final HelioliftSite site;
        final HelioliftAccount account;
        final HelioliftExchange exchange;
        final HelioliftIndustry industry;
        long connection;
        boolean export;
        boolean refund;

        private Station(UUID id, UUID owner, long generation, HelioliftSite site, HelioliftAccount account,
                        HelioliftExchange exchange, HelioliftIndustry industry) {
            this.id = id;
            this.owner = owner;
            this.generation = generation;
            this.site = site;
            this.account = account;
            this.exchange = exchange;
            this.industry = industry;
            this.connection = generation;
        }

        Mode mode() { return industry.selected() < 0 ? account.getMode() : industry.mode(); }

        private CompoundTag save() {
            var data = new CompoundTag();
            data.putUUID("Project", id);
            data.putUUID("Owner", owner);
            data.putLong("Generation", generation);
            data.putLong("Connection", connection);
            data.putBoolean("Export", export);
            data.putBoolean("Refund", refund);
            data.putString("Dimension", site.dimension.toString());
            data.putLong("Center", site.center.asLong());
            data.putLong("Anchor", site.anchor.asLong());
            data.putString("Layout", account.getPrice().getFingerprint());
            data.put("Account", account.save());
            data.put("Exchange", exchange.save());
            if (!industry.plans.isEmpty()) data.put("Industry", industry.save(account));
            return data;
        }

        private static Station read(Star star, CompoundTag data) {
            var dimension = ResourceLocation.tryParse(data.getString("Dimension"));
            require(dimension != null && dimension.toString().equals(data.getString("Dimension")));
            var site = new HelioliftSite(dimension, BlockPos.of(data.getLong("Center")), star.price.getTier());
            require(star.price.getFingerprint().equals(data.getString("Layout")));
            require(site.anchor.asLong() == data.getLong("Anchor"));
            var industry = data.contains("Industry") ? HelioliftPlanData.read(star.price, data.getCompound("Industry"))
                    : new HelioliftIndustry(star.price);
            var account = HelioliftAccount.load(star.price, data.getCompound("Account"), industry.started());
            if (!industry.plans.isEmpty()) industry.check(account);
            require(account.getGrant() == star.remaining() && account.getGrant() > 0);
            var station = new Station(data.getUUID("Project"), data.getUUID("Owner"), data.getLong("Generation"),
                    site, account, HelioliftExchange.load(data.getCompound("Exchange"), account), industry);
            station.connection = data.getLong("Connection");
            station.export = data.getBoolean("Export");
            station.refund = data.getBoolean("Refund");
            require(!station.refund || station.mode() == Mode.PAUSED);
            require(station.generation > 0 && station.generation <= station.connection && station.connection <= star.revision);
            require(!station.id.equals(star.lastProject) && station.generation > star.lastGeneration);
            station.exchange.validate(station);
            return station;
        }
    }

    static final class Star {
        final String system;
        final String uid;
        final String spectrum;
        final HelioliftTariff price;
        // Only control requests consume this revision. Production and pipe calls have separate high-water marks.
        long revision;
        String external = "";
        Station station;
        private int completed;
        private int discarded;
        private long voidCredit;
        final HelioliftHistory history = new HelioliftHistory();
        final HelioliftIndustrialTotals industrialHistory = new HelioliftIndustrialTotals();
        private UUID lastProject;
        private long lastGeneration;

        private Star(String system, String uid, String spectrum) {
            this.system = system;
            this.uid = uid;
            this.spectrum = spectrum;
            this.price = HelioliftTariff.of(tier(spectrum));
        }

        int remaining() { return price.getQuota() - completed - discarded - industrialHistory.used(); }
        int free() { return station == null ? remaining() : station.account.getFree(); }
        int done() { return completed + industrialHistory.done +
                (station == null ? 0 : station.account.getDone() + station.industry.totals.done); }
        int lost() { return discarded + industrialHistory.lost +
                (station == null ? 0 : station.account.getLost() + station.industry.totals.lost); }
        long voided() { return voidCredit; }
        boolean vacant() { return station == null && external.isEmpty(); }
        boolean current(long expected) { return revision == expected && revision < LIMIT; }

        private void archive() {
            var a = station.account;
            history.append(a);
            industrialHistory.append(station.industry);
            completed += a.getDone();
            discarded += a.getLost();
            voidCredit += a.getCredit();
            lastProject = station.id;
            lastGeneration = station.generation;
            station = null;
        }

        private CompoundTag save() {
            var data = new CompoundTag();
            data.putString("System", system);
            data.putString("Star", uid);
            data.putString("Spectrum", spectrum);
            data.putInt("Issued", price.getQuota());
            data.putString("External", external);
            data.putLong("Revision", revision);
            data.putInt("Completed", completed);
            data.putInt("Discarded", discarded);
            data.putLong("VoidCredit", voidCredit);
            data.put("History", history.save());
            if (industrialHistory.used() > 0) data.put("IndustrialHistory", industrialHistory.save());
            data.putLong("LastGeneration", lastGeneration);
            if (lastProject != null) data.putUUID("LastProject", lastProject);
            if (station != null) data.put("Station", station.save());
            return data;
        }
    }

    Star get(String system) { return systems.get(system); }
    Collection<Star> catalog() { return Collections.unmodifiableCollection(systems.values()); }
    Star project(UUID id) { return projects.get(id); }
    Collection<Star> bound() { return Collections.unmodifiableCollection(projects.values()); }

    /** A v1 issuance is the administrator's attestation of a single main-sequence star with no expiry. */
    boolean issue(String system, String uid, String spectrum) {
        if (!key(system) || !key(uid) || tier(spectrum) == null || systems.size() >= MAX_STARS
                || systems.containsKey(system) || stars.containsKey(uid)) return false;
        var star = new Star(system, uid, spectrum);
        systems.put(system, star);
        stars.put(uid, star);
        return true;
    }

    /** External reservation is meaningful even while local production is disabled. */
    boolean external(String system, long expected, String occupant, boolean release) {
        var star = get(system);
        if (star == null || !key(occupant) || !star.current(expected) || star.station != null) return false;
        if (release ? !star.external.equals(occupant) : !star.vacant()) return false;
        star.external = release ? "" : occupant;
        star.revision++;
        return true;
    }

    boolean available(Star star, long expected, HelioliftSite site) {
        return enabled && star != null && star == get(star.system) && star.current(expected)
                && star.vacant() && star.remaining() > 0 && star.price.getTier() == site.layout.tier()
                && projects.size() < MAX_STATIONS && clear(site);
    }

    private boolean clear(HelioliftSite site) {
        for (var active : projects.values()) if (active.station.site.intersects(site)) return false;
        return true;
    }

    /** Called only after admission has completed. A pending scan grants neither a lease nor materials. */
    boolean bind(Star star, long expected, HelioliftSite site, UUID owner) {
        if (owner == null || !available(star, expected, site)) return false;
        var station = new Station(UUID.randomUUID(), owner, expected + 1, site,
                new HelioliftAccount(star.price, star.remaining()), new HelioliftExchange(), new HelioliftIndustry(star.price));
        require(!projects.containsKey(station.id));
        star.station = station;
        star.revision++;
        projects.put(station.id, star);
        return true;
    }

    boolean control(Star star, UUID owner, long expected, Control action, int value) {
        if (!enabled || star == null || star != get(star.system) || !star.current(expected)) return false;
        var s = star.station;
        if (s == null || !s.owner.equals(owner) || s.exchange.busy() || s.industry.settling) return false;
        var a = s.account;
        var industry = s.industry;
        boolean industrial = industry.selected() >= 0;
        switch (action) {
            case UPGRADE -> { if (industrial || !a.upgrade(value)) return false; }
            case RUN -> { if (industrial || !a.start(false)) return false; }
            case DRAIN -> { if (!(industrial ? industry.start(a, true) : a.start(true))) return false; }
            case PAUSE -> { if (industrial) industry.pause(); else a.pause(); }
            case CAP -> {
                if (value < 0 || value > star.price.getSlots()) return false;
                a.limit(value);
            }
            case REFUND -> {
                if (s.mode() != Mode.PAUSED || (value != 0 && value != 1)) return false;
                s.refund = value == 1;
            }
            case EXPORT -> {
                if (value != 0 && value != 1) return false;
                s.export = value == 1;
            }
            case RELINK -> {
                if (s.mode() != Mode.PAUSED) return false;
                s.connection = expected + 1;
                s.export = false;
                s.refund = false;
            }
            case RETIRE -> {
                if (s.mode() != Mode.PAUSED || a.getActive() + industry.active() == 0) return false;
                if (industrial) industry.retire(); else a.retire();
            }
            case UNBIND -> {
                if (s.mode() != Mode.PAUSED || !a.empty() || !industry.empty()) return false;
                projects.remove(s.id);
                star.archive();
            }
        }
        if (s.mode() != Mode.PAUSED) s.refund = false;
        star.revision++;
        return true;
    }

    CompoundTag save() {
        var data = new CompoundTag();
        data.putInt("Version", HelioliftTariff.SCHEMA);
        data.putUUID("World", world);
        data.putBoolean("Enabled", enabled);
        var list = new ListTag();
        for (var star : systems.values()) list.add(star.save());
        data.put("SingleStars", list);
        return data;
    }

    static HelioliftLedger load(CompoundTag data) {
        require(data.getInt("Version") == HelioliftTariff.SCHEMA);
        var ledger = new HelioliftLedger(data.getUUID("World"));
        ledger.enabled = data.getBoolean("Enabled");
        var entries = data.getList("SingleStars", Tag.TAG_COMPOUND);
        require(entries.size() <= MAX_STARS);
        var seen = new HashSet<UUID>();
        for (int i = 0; i < entries.size(); i++) {
            var t = entries.getCompound(i);
            String system = t.getString("System");
            require(ledger.issue(system, t.getString("Star"), t.getString("Spectrum")));
            var star = ledger.get(system);
            require(star.price.getQuota() == t.getInt("Issued"));
            star.revision = t.getLong("Revision");
            star.external = t.getString("External");
            star.completed = t.getInt("Completed");
            star.discarded = t.getInt("Discarded");
            star.voidCredit = t.getLong("VoidCredit");
            star.lastGeneration = t.getLong("LastGeneration");
            require(star.revision >= 0 && star.revision <= LIMIT);
            require(star.external.isEmpty() || (key(star.external) && star.revision > star.lastGeneration));
            require(star.completed >= 0 && star.discarded >= 0
                    && (long) star.completed + star.discarded <= star.price.getQuota());
            require(star.voidCredit >= 0 && star.voidCredit <= 59L * (star.completed + star.discarded)
                    && (star.voidCredit + star.completed + star.discarded) % HelioliftTariff.PACK == 0);
            if (t.hasUUID("LastProject")) {
                star.lastProject = t.getUUID("LastProject");
                require(seen.add(star.lastProject) && star.lastGeneration > 0 && star.lastGeneration < star.revision);
            } else require(star.completed == 0 && star.discarded == 0 && star.lastGeneration == 0);
            star.history.read(t.getCompound("History"), star.price, star.revision, star.completed, star.discarded, star.voidCredit);
            require((star.lastProject == null) == (star.history.getClosed() == 0));
            if (t.contains("IndustrialHistory")) {
                star.industrialHistory.read(t.getCompound("IndustrialHistory"));
                star.industrialHistory.check(star.price, star.history.getClosed(), Map.of(), 0, true);
                require(star.lastProject != null && star.remaining() >= 0);
            }
            if (t.contains("Station")) {
                require(star.external.isEmpty() && ledger.projects.size() < MAX_STATIONS);
                star.station = Station.read(star, t.getCompound("Station"));
                require(seen.add(star.station.id) && ledger.clear(star.station.site));
                ledger.projects.put(star.station.id, star);
            }
        }
        // Reject wrong NBT types, missing/defaulted fields and unknown data instead of silently discarding it.
        require(data.equals(ledger.save()));
        return ledger;
    }

    private static void require(boolean condition) {
        if (!condition) throw new IllegalArgumentException("Invalid Heliolift registry or project");
    }
}
