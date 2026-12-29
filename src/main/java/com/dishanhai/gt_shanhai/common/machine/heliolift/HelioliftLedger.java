package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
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
    /** The saved switch belongs to the original installations only. */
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
        @Nullable GlobalPos harvester;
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

        int nextLimit() {
            int unlocked = account.getUnlocked();
            return site.unified ? HelioliftUpgrades.next(unlocked) : account.getPrice().nextLimit(unlocked);
        }

        boolean acceptsTarget(int value) {
            if (value <= account.getUnlocked() || account.getUpgrading() && value != account.getTarget()) return false;
            return site.unified ? value == nextLimit() : value <= nextLimit();
        }

        static boolean validUnifiedTarget(int unlocked, int target) {
            if (target == unlocked) return target == 0 || HelioliftUpgrades.MILESTONES.contains(target);
            return target == HelioliftUpgrades.next(unlocked);
        }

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
            if (site.unified) data.putBoolean("Unified", true);
            if (harvester != null) data.put("Harvester", GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, harvester)
                    .result().orElseThrow());
            data.putString("Layout", account.getPrice().getFingerprint());
            data.put("Account", account.save());
            data.put("Exchange", exchange.save());
            if (!industry.plans.isEmpty()) data.put("Industry", industry.save(account));
            return data;
        }

        private static Station read(Star star, CompoundTag data) {
            var dimension = ResourceLocation.tryParse(data.getString("Dimension"));
            require(dimension != null && dimension.toString().equals(data.getString("Dimension")));
            boolean unified = data.getBoolean("Unified");
            var price = unified ? HelioliftTariff.of(Tier.O) : star.price;
            var site = new HelioliftSite(dimension, BlockPos.of(data.getLong("Center")), price.getTier(), unified);
            require(star.local == null || star.local.matches(site));
            require(price.getFingerprint().equals(data.getString("Layout")));
            require(site.anchor.asLong() == data.getLong("Anchor"));
            var industry = data.contains("Industry") ? HelioliftPlanData.read(price, data.getCompound("Industry"))
                    : new HelioliftIndustry(price);
            var account = HelioliftAccount.load(price, data.getCompound("Account"), industry.started());
            if (!industry.plans.isEmpty()) industry.check(account);
            require(industry.totals.compatible(unified));
            if (unified) {
                require(validUnifiedTarget(account.getUnlocked(), account.getTarget()));
                require(HelioliftUpgrades.valid(account.getUnlocked(), industry));
            } else require(HelioliftUpgrades.legacy(industry));
            require(account.getGrant() == star.remaining() && account.getGrant() > 0);
            var station = new Station(data.getUUID("Project"), data.getUUID("Owner"), data.getLong("Generation"),
                    site, account, HelioliftExchange.load(data.getCompound("Exchange"), account), industry);
            station.connection = data.getLong("Connection");
            station.export = data.getBoolean("Export");
            station.refund = data.getBoolean("Refund");
            if (data.contains("Harvester")) {
                require(unified && data.contains("Harvester", Tag.TAG_COMPOUND));
                station.harvester = GlobalPos.CODEC.parse(NbtOps.INSTANCE, data.get("Harvester"))
                        .result().orElseThrow(() -> new IllegalArgumentException("Invalid Star Harvester address"));
            }
            require(!station.refund || station.mode() == Mode.PAUSED);
            require(station.generation > 0 && station.generation <= station.connection && station.connection <= star.revision);
            require(!station.id.equals(star.lastProject) && station.generation > star.lastGeneration);
            station.exchange.validate(station);
            return station;
        }
    }

    /** A construction histogram, paid ranks and industrial receipts all belong to one physical tariff. */
    private static final class Archive {
        final HelioliftHistory history = new HelioliftHistory();
        final HelioliftIndustrialTotals industrial = new HelioliftIndustrialTotals();
        int completed;
        int discarded;
        long voidCredit;

        int done() { return completed + industrial.done; }
        int lost() { return discarded + industrial.lost; }

        void append(Station station) {
            var a = station.account;
            history.append(a);
            industrial.append(station.industry);
            completed += a.getDone();
            discarded += a.getLost();
            voidCredit += a.getCredit();
        }

        void write(CompoundTag data) {
            data.putInt("Completed", completed);
            data.putInt("Discarded", discarded);
            data.putLong("VoidCredit", voidCredit);
            data.put("History", history.save());
            if (industrial.used() > 0) data.put("IndustrialHistory", industrial.save());
        }

        void read(CompoundTag data, HelioliftTariff price, long revision) {
            completed = data.getInt("Completed");
            discarded = data.getInt("Discarded");
            voidCredit = data.getLong("VoidCredit");
            require(completed >= 0 && discarded >= 0 && (long) completed + discarded <= price.getQuota());
            require(voidCredit >= 0 && voidCredit <= (HelioliftTariff.PACK - 1L) * (completed + discarded)
                    && (voidCredit + completed + discarded) % HelioliftTariff.PACK == 0);
            history.read(data.getCompound("History"), price, revision, completed, discarded, voidCredit);
            if (data.contains("IndustrialHistory")) {
                require(history.getClosed() > 0);
                industrial.read(data.getCompound("IndustrialHistory"));
                industrial.check(price, history.getClosed(), Map.of(), true);
                // Even a retired specialty paid at least one unified tick. Mixed O archives share ID counters.
                if (industrial.compatible(false)) {
                    for (var receipts : List.of(industrial.completed, industrial.abandoned, industrial.calibrations))
                        require(receipts.keySet().stream().allMatch(HelioliftUpgrades::original));
                }
            }
        }
    }

    /** A local star outlives its controller. Keep its origin after dismantling, even with no active project. */
    private record Local(ResourceLocation dimension, BlockPos center) {
        // The machine target must be representable before any preview, admission or recovery can succeed.
        static boolean valid(@Nullable ResourceLocation dimension, BlockPos center) {
            if (dimension == null || dimension.getPath().isEmpty() || dimension.toString().length() > 256
                    || !HelioliftSite.packable(center, Tier.O) || !HelioliftLayout.expanded().inWorld(center)) return false;
            var anchor = center.offset(HelioliftLayout.of(Tier.O).anchor());
            return BlockPos.of(anchor.asLong()).equals(anchor);
        }

        String system(UUID world) {
            String location = world + "|" + dimension + "|" + center.asLong();
            return "local-" + UUID.nameUUIDFromBytes(location.getBytes(StandardCharsets.UTF_8));
        }

        boolean matches(HelioliftSite site) {
            return site.unified && dimension.equals(site.dimension) && center.equals(site.center);
        }

        CompoundTag save() {
            var tag = new CompoundTag();
            tag.putString("Dimension", dimension.toString());
            tag.putLong("Center", center.asLong());
            return tag;
        }

        static Local read(CompoundTag tag) {
            var dimension = ResourceLocation.tryParse(tag.getString("Dimension"));
            var center = BlockPos.of(tag.getLong("Center"));
            require(valid(dimension, center));
            return new Local(dimension, center);
        }
    }

    static final class Star {
        final String system;
        final String uid;
        final String spectrum;
        final HelioliftTariff price;
        @Nullable private final Local local;
        // Only control requests consume this revision. Production and pipe calls have separate high-water marks.
        long revision;
        String external = "";
        Station station;
        // Keep the original top-level archive even after a smaller star moves to a unified O shell.
        private final Archive original = new Archive();
        private Archive unified;
        final HelioliftHistory history = original.history;
        final HelioliftIndustrialTotals industrialHistory = original.industrial;
        private UUID lastProject;
        private long lastGeneration;

        private Star(String system, String uid, String spectrum, @Nullable Local local) {
            this.system = system;
            this.uid = uid;
            this.spectrum = spectrum;
            this.price = HelioliftTariff.of(tier(spectrum));
            this.local = local;
        }

        private int archivedDone() { return original.done() + (unified == null ? 0 : unified.done()); }
        private int archivedLost() { return original.lost() + (unified == null ? 0 : unified.lost()); }
        int remaining() { return price.getQuota() - archivedDone() - archivedLost(); }
        int free() { return station == null ? remaining() : station.account.getFree(); }
        int done() { return archivedDone() +
                (station == null ? 0 : station.account.getDone() + station.industry.totals.done); }
        int lost() { return archivedLost() +
                (station == null ? 0 : station.account.getLost() + station.industry.totals.lost); }
        long voided() { return original.voidCredit + (unified == null ? 0 : unified.voidCredit); }
        List<HelioliftHistory> histories() { return unified == null ? List.of(history) : List.of(history, unified.history); }
        boolean vacant() { return station == null && external.isEmpty(); }
        boolean current(long expected) { return revision == expected && revision < LIMIT; }

        private void archive() {
            if (station.account.getPrice() == price) original.append(station);
            else {
                if (unified == null) unified = new Archive();
                unified.append(station);
            }
            lastProject = station.id;
            lastGeneration = station.generation;
            station = null;
        }

        private CompoundTag save() {
            var data = new CompoundTag();
            data.putString("System", system);
            data.putString("Star", uid);
            data.putString("Spectrum", spectrum);
            if (local != null) data.put("Local", local.save());
            data.putInt("Issued", price.getQuota());
            data.putString("External", external);
            data.putLong("Revision", revision);
            original.write(data);
            if (unified != null) {
                var extra = new CompoundTag();
                unified.write(extra);
                data.put("UnifiedHistory", extra);
            }
            data.putLong("LastGeneration", lastGeneration);
            if (lastProject != null) data.putUUID("LastProject", lastProject);
            if (station != null) data.put("Station", station.save());
            return data;
        }

        private void readArchives(CompoundTag data) {
            original.read(data, price, revision);
            // Only an O source can have both legacy and unified industrial payments in its original archive.
            if (local != null) require(original.industrial.compatible(true));
            else if (price.getTier() != Tier.O) require(original.industrial.compatible(false));
            long closed = history.getClosed();
            if (data.contains("UnifiedHistory")) {
                require(price.getTier() != Tier.O);
                unified = new Archive();
                unified.read(data.getCompound("UnifiedHistory"), HelioliftTariff.of(Tier.O), revision);
                require(unified.history.getClosed() > 0 && unified.industrial.compatible(true));
                closed += unified.history.getClosed();
            }
            require((lastProject == null) == (closed == 0) && closed <= revision / 2 && remaining() >= 0);
        }
    }

    Star get(String system) { return systems.get(system); }
    Collection<Star> catalog() { return Collections.unmodifiableCollection(systems.values()); }
    Star project(UUID id) { return projects.get(id); }
    Collection<Star> bound() { return Collections.unmodifiableCollection(projects.values()); }

    /** Public registry flag. Unbound legacy stars still report the administrative switch. */
    boolean enabled(Star star) {
        return star.station != null ? online(star) : star.local != null || enabled;
    }

    boolean online(@Nullable Star star) {
        return star != null && star == get(star.system) && online(star.station);
    }

    boolean online(@Nullable Station station) {
        if (station == null || !enabled && !station.site.unified) return false;
        var star = project(station.id);
        return star != null && star.station == station;
    }

    private boolean canIssue(String system, String uid) {
        return key(system) && key(uid) && systems.size() < MAX_STARS
                && !systems.containsKey(system) && !stars.containsKey(uid);
    }

    private void register(Star star) {
        systems.put(star.system, star);
        stars.put(star.uid, star);
    }

    /** A v1 issuance is the administrator's attestation of a single main-sequence star with no expiry. */
    boolean issue(String system, String uid, String spectrum) {
        if (tier(spectrum) == null || !canIssue(system, uid)) return false;
        register(new Star(system, uid, spectrum, null));
        return true;
    }

    String localSystem(@Nullable HelioliftSite site) {
        if (site == null || !site.unified || site.layout.tier() != Tier.O || !Local.valid(site.dimension, site.center))
            return "";
        return new Local(site.dimension, site.center).system(world);
    }

    private static String localUid(String system) { return "star-" + system; }

    /** A preview must never reserve a system, consume a revision or displace a manually issued star. */
    @Nullable
    private Star candidate(@Nullable HelioliftSite site) {
        String system = localSystem(site);
        if (system.isEmpty()) return null;
        var star = get(system);
        if (star != null) return star.local != null && available(star, star.revision, site) ? star : null;
        String uid = localUid(system);
        if (!canIssue(system, uid) || !room(site)) return null;
        return new Star(system, uid, "O", new Local(site.dimension, site.center));
    }

    int localQuota(@Nullable HelioliftSite site) {
        var star = candidate(site);
        return star == null ? 0 : star.remaining();
    }

    /** Called inside the same durable server change as binding, after the physical inspection. */
    @Nullable
    Star commission(@Nullable HelioliftSite site, @Nullable UUID owner) {
        if (owner == null) return null;
        var star = candidate(site);
        if (star == null) return null;
        boolean fresh = star.revision == 0;
        install(star, site, owner);
        if (fresh) register(star);
        return star;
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
        return site != null && site.dimension != null && (site.unified || enabled)
                && star != null && star == get(star.system) && star.current(expected)
                && star.vacant() && star.remaining() > 0 && (star.local == null || star.local.matches(site))
                && site.layout.tier() == (site.unified ? Tier.O : star.price.getTier())
                && room(site);
    }

    private boolean room(HelioliftSite site) {
        if (projects.size() >= MAX_STATIONS) return false;
        for (var active : projects.values()) if (active.station.site.intersects(site)) return false;
        return true;
    }

    /** Called only after admission has completed. A pending scan grants neither a lease nor materials. */
    boolean bind(Star star, long expected, HelioliftSite site, UUID owner) {
        if (owner == null || !available(star, expected, site)) return false;
        install(star, site, owner);
        return true;
    }

    private void install(Star star, HelioliftSite site, UUID owner) {
        var price = HelioliftTariff.of(site.layout.tier());
        var station = new Station(UUID.randomUUID(), owner, star.revision + 1, site,
                new HelioliftAccount(price, star.remaining()), new HelioliftExchange(), new HelioliftIndustry(price));
        require(!projects.containsKey(station.id) && !station.id.equals(star.lastProject));
        star.station = station;
        star.revision++;
        projects.put(station.id, star);
    }

    @Nullable Star linkedTo(GlobalPos harvester) {
        for (var star : bound()) if (harvester.equals(star.station.harvester)) return star;
        return null;
    }

    /** The project owns the link. Closing the project releases it even if the remote chunk is unloaded. */
    boolean linkHarvester(Star star, UUID owner, @Nullable GlobalPos address) {
        if (!online(star) || star.revision >= LIMIT) return false;
        var station = star.station;
        if (!station.site.unified || !station.owner.equals(owner) || station.exchange.busy() || station.industry.settling)
            return false;
        if (address == null ? station.harvester == null : station.harvester != null || linkedTo(address) != null)
            return false;
        station.harvester = address;
        star.revision++;
        return true;
    }

    boolean control(Star star, UUID owner, long expected, Control action, int value) {
        if (!online(star) || !star.current(expected)) return false;
        var s = star.station;
        if (s == null || !s.owner.equals(owner) || s.exchange.busy() || s.industry.settling) return false;
        var a = s.account;
        var industry = s.industry;
        boolean industrial = industry.selected() >= 0;
        switch (action) {
            case UPGRADE -> { if (industrial || !s.acceptsTarget(value) || !a.upgrade(value)) return false; }
            case RUN -> { if (industrial || !a.start(false)) return false; }
            case DRAIN -> { if (!(industrial ? industry.start(a, true) : a.start(true))) return false; }
            case PAUSE -> { if (industrial) industry.pause(); else a.pause(); }
            case CAP -> {
                if (value < 0 || value > a.getPrice().getSlots()) return false;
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
                star.archive();
                projects.remove(s.id);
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
            String uid = t.getString("Star");
            String spectrum = t.getString("Spectrum");
            require(ledger.canIssue(system, uid) && tier(spectrum) != null);
            var local = t.contains("Local") ? Local.read(t.getCompound("Local")) : null;
            if (local != null) require(system.equals(local.system(ledger.world)) && uid.equals(localUid(system))
                    && spectrum.equals("O") && (t.contains("Station") || t.hasUUID("LastProject")));
            var star = new Star(system, uid, spectrum, local);
            ledger.register(star);
            require(star.price.getQuota() == t.getInt("Issued"));
            star.revision = t.getLong("Revision");
            star.external = t.getString("External");
            star.lastGeneration = t.getLong("LastGeneration");
            require(star.revision >= 0 && star.revision <= LIMIT);
            require(star.external.isEmpty() || (key(star.external) && star.revision > star.lastGeneration));
            if (t.hasUUID("LastProject")) {
                star.lastProject = t.getUUID("LastProject");
                require(seen.add(star.lastProject) && star.lastGeneration > 0 && star.lastGeneration < star.revision);
            } else require(star.lastGeneration == 0);
            star.readArchives(t);
            if (t.contains("Station")) {
                require(star.external.isEmpty());
                star.station = Station.read(star, t.getCompound("Station"));
                require(star.station.harvester == null || ledger.linkedTo(star.station.harvester) == null);
                require(seen.add(star.station.id) && ledger.room(star.station.site));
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
