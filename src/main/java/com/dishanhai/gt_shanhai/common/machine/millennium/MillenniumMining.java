package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.common.time.replay.ReplaySaveGuard;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.gtlcore.gtlcore.api.machine.computation.ComputationNetwork;

import java.math.BigInteger;
import java.util.List;
import java.util.UUID;

/** One optional, local consumer of the controller's GTL buffer. Never acts as a second provider. */
final class MillenniumMining {
    private static final String KEY = "MillenniumMining";
    static final int MAX_POWER = 536_870_912;
    private final MillenniumControllerMachine machine;
    private PulseMining work = new PulseMining();
    private Tag preserved;
    private long revision;
    private boolean enabled, auto, ring, core, rotate;
    private int tier, strategy = PulseMining.FAST, limit = MAX_POWER, projection = -1;
    private int lastCoins, lastChart = -1;

    // GTL exposes a paid tick only in the following epoch, even across a mode/batch change.
    private final long[] epochs = {Long.MIN_VALUE, Long.MIN_VALUE};
    private final int[] kinds = new int[2];
    private long settled = Long.MIN_VALUE;
    private PulseMining.Step last;
    private String status = "off";

    MillenniumMining(MillenniumControllerMachine machine) { this.machine = machine; }

    void produced(long epoch, int source) {
        int slot = (int) (epoch & 1);
        epochs[slot] = epoch;
        kinds[slot] = source;
    }

    void disconnect() {
        epochs[0] = epochs[1] = Long.MIN_VALUE;
        last = null;
        status = "off";
    }

    private record Rack(int count, MillenniumMinerHatch hatch) {
        int boards() { return hatch == null ? 0 : hatch.boards(); }
        long stored() { return hatch == null ? 0 : hatch.storedEU(); }
    }

    private Rack rack(ServerLevel level) {
        int count = 0;
        MillenniumMinerHatch connected = null;
        if (machine.isFormed()) for (var part : machine.getParts()) {
            if (!(part.self() instanceof MillenniumMinerHatch hatch)) continue;
            count++;
            if (!hatch.isInValid() && hatch.isFormed() && level.hasChunkAt(hatch.getPos())
                    && MetaMachine.getMachine(level, hatch.getPos()) == hatch
                    && part.getControllers().size() == 1 && part.getControllers().contains(machine)) connected = hatch;
        }
        return new Rack(count, count == 1 ? connected : null);
    }

    private String blocked(Rack rack, MillenniumTech tech) {
        if (preserved != null) return "damaged";
        if (!machine.isFormed()) return "unformed";
        if (PulseMining.slots(tech) == 0 || tier > PulseMining.maxTier(tech)) return "locked";
        if (rack.count > 1) return "duplicate";
        if (rack.hatch == null) return "hatch";
        if (!machine.hasTransmitter()) return "transmitter";
        if (rack.boards() == 0) return "boards";
        if (!enabled || !machine.canResearch()) return "off";
        if (Math.min(rack.stored(), limit) < PulseMining.euPerHash(tier)) return "power";
        return null;
    }

    void tick(ServerLevel level) {
        if (!enabled && !rotate) return;
        long epoch = ComputationNetwork.tick(level);
        if (epoch == settled) return;
        settled = epoch;
        if (rotate && epoch % 1200 == 0) machine.refreshProjection();
        if (!enabled) return;
        last = null;
        var rack = rack(level);
        var tech = machine.archive().current();
        status = blocked(rack, tech);
        if (status != null) return;
        int slot = (int) ((epoch - 1) & 1);
        status = "compute";
        if (epochs[slot] != epoch - 1) return;
        var owner = machine.archive().owner();
        var ledger = PulseLedger.get(level);
        if (!ledger.canMine(owner, work)) {
            status = "damaged";
            return;
        }
        // Both the engine's grants and the operator's reserved CWU must survive. This
        // identity is forgotten immediately, so it never withholds next tick's supply.
        var sources = List.of(machine);
        try {
            long free = ComputationNetwork.available(this, sources);
            var step = work.quote(strategy, tier, Math.min(rack.boards(), PulseMining.slots(tech)), free,
                    Math.min(limit, rack.stored()));
            if (step.hashes() == 0) return;
            try (var payment = ComputationNetwork.reserve(this, sources, step.cwu(), step.cwu())) {
                if (payment == null || payment.amount() != step.cwu()) return;
                if (!rack.hatch.consumeEU(step.eu())) {
                    status = "power";
                    return;
                }
                payment.commit();
            }
            machine.dispatch().localPayment(epoch, step.cwu());
            var result = work.advance(step, kinds[slot]);
            last = step;
            status = "running";
            if (result.coins() > 0) {
                if (ledger.credit(owner, work, result)) {
                    lastCoins = result.coins();
                    lastChart = result.chart();
                } else status = "damaged";
            }
            machine.markDirty();
        } finally {
            ComputationNetwork.forget(this);
        }
    }

    static boolean valid(String action, int value) {
        return switch (action) {
            case "enable", "auto", "ring", "core", "rotate" -> value == 0 || value == 1;
            case "strategy", "tier" -> value >= 0 && value <= 2;
            case "limit" -> value >= 0 && value <= MAX_POWER;
            case "project" -> value == -1 || valid("buyChart", value);
            case "buyChart" -> value >= 0 && value < PulseLedger.CHARTS;
            case "buyAuto", "buyRing", "buyCore", "buyGallery" -> value == 0;
            default -> false;
        };
    }

    private long stamp(PulseLedger.Account a) {
        return Long.MAX_VALUE - revision < a.revision() ? Long.MAX_VALUE : revision + a.revision();
    }

    String command(ServerPlayer player, String action, int value, long expected) {
        var level = player.serverLevel();
        if (!level.getServer().isSameThread() || level != machine.getLevel() || !machine.canSchedule(player)
                || !ReplaySaveGuard.allowsMutation() || preserved != null) return "denied";
        if (!valid(action, value)) return "invalid";
        var owner = player.getUUID();
        var ledger = PulseLedger.get(level);
        var a = ledger.account(owner);
        if (!ledger.valid() || stamp(a) != expected || expected >= Long.MAX_VALUE - 1) return "stale";
        var tech = machine.archive().current();
        boolean on = value == 1;
        int product = switch (action) {
            case "buyAuto" -> PulseLedger.AUTO;
            case "buyChart" -> PulseLedger.PROJECTION;
            case "buyRing" -> PulseLedger.SPECTRUM;
            case "buyCore" -> PulseLedger.CORE;
            case "buyGallery" -> PulseLedger.GALLERY;
            default -> -1;
        };
        if (product >= 0) {
            if (product == PulseLedger.AUTO && !tech.has("x")) return "invalid";
            if (a.balance().compareTo(BigInteger.valueOf(PulseLedger.price(product))) < 0) return "funds";
            if (!ledger.purchase(owner, product, product == PulseLedger.PROJECTION ? value : -1, a.revision()))
                return "invalid";
        }
        switch (action) {
            case "enable" -> {
                if (on && (PulseMining.slots(tech) == 0 || !ledger.canMine(owner, work))) return "invalid";
                enabled = on;
                last = null;
                status = on ? "compute" : "off";
            }
            case "tier" -> {
                if (value > PulseMining.maxTier(tech)) return "invalid";
                tier = value;
            }
            case "strategy" -> strategy = value;
            case "limit" -> limit = value;
            case "auto" -> {
                if (on && (!tech.has("x") || a.autoBatches() == 0)) return "invalid";
                auto = on;
            }
            case "buyAuto" -> auto = true;
            case "ring", "buyRing" -> {
                if (product < 0 && on && !a.spectrum()) return "invalid";
                ring = product >= 0 || on;
            }
            case "core", "buyCore" -> {
                if (product < 0 && on && !a.core()) return "invalid";
                core = product >= 0 || on;
            }
            case "rotate", "buyGallery" -> {
                if (product < 0 && on && (!a.gallery() || Integer.bitCount(a.projections()) < 2)) return "invalid";
                rotate = product >= 0 || on;
            }
            case "project", "buyChart" -> {
                if (product < 0 && value >= 0 && (a.projections() & (1 << value)) == 0) return "invalid";
                projection = value;
                rotate = false;
            }
            default -> { return "invalid"; }
        }
        revision++;
        machine.markDirty();
        if (action.equals("auto") || action.equals("buyAuto")) {
            machine.researchChanged();
            // A successful purchase is the only zero-to-positive transition in the shared ledger.
            if (product == PulseLedger.AUTO) MillenniumWorld.forEachLoaded(level.getServer(), (world, peer) -> {
                if (peer != machine) peer.mining().tuningRestored(owner);
            });
        } else if (product >= 0 || action.equals("project") || action.equals("rotate")
                || action.equals("ring") || action.equals("core")) machine.refreshProjection();
        return "ok";
    }

    static int selected(int projections, long epoch) {
        if (projections == 0) return -1;
        int index = Math.floorMod(Math.floorDiv(epoch, 1200), Integer.bitCount(projections));
        while (index-- > 0) projections &= projections - 1;
        return Integer.numberOfTrailingZeros(projections);
    }

    int style(ServerLevel level) {
        if (!ring && !core && projection < 0 && !rotate) return 0;
        var a = PulseLedger.get(level).account(machine.archive().owner());
        int chart = rotate && a.gallery() ? selected(a.projections(), ComputationNetwork.tick(level)) : projection;
        int visible = chart >= 0 && (a.projections() & (1 << chart)) != 0 ? chart + 1 : 0;
        return visible | (ring && a.spectrum() ? 32 : 0) | (core && a.core() ? 64 : 0);
    }

    int tuningAllowance() {
        var current = machine.archive().current();
        if (!auto || !current.has("x") || current.revision() >= Long.MAX_VALUE - 1
                || !(machine.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()
                || !ReplaySaveGuard.allowsMutation()) return 0;
        return PulseLedger.get(level).account(machine.archive().owner()).autoBatches();
    }

    /** No side effects for a JEI preview, a failed lookup, or a recipe with a replacement data-pack ID. */
    MillenniumTech terms(ResourceLocation id, String job) {
        return terms(id, job, tuningAllowance());
    }

    MillenniumTech terms(ResourceLocation id, String job, int allowance) {
        var current = machine.archive().current();
        if (allowance <= 0) return current;
        var fuel = MillenniumFuel.find(job);
        String target = MillenniumProduction.computation(id) ? "c"
                : fuel != null && !fuel.rod() ? "g"
                : "deuterium".equals(job) || "tritium".equals(job) ? "s" : current.profile();
        if (target.equals(current.profile())) return current;
        return new MillenniumTech(current.mask(), current.points(), current.carry(), target, current.revision(), current.jobs());
    }

    void tuningRestored(UUID owner) {
        if (!auto || !owner.equals(machine.archive().owner()) || !machine.archive().current().has("x")) return;
        var logic = machine.getRecipeLogic();
        if (!logic.isIdle() || logic.getDuration() != 0) return;
        logic.markLastRecipeDirty();
        logic.updateTickSubscription();
    }

    void chargeTuning() {
        var ledger = PulseLedger.get((ServerLevel) machine.getLevel());
        var owner = machine.archive().owner();
        if (ledger.useAuto(owner) && ledger.account(owner).autoBatches() == 0) auto = false;
    }

    void writeAutoTuning(CompoundTag tag, PulseLedger.Account account) {
        // Another controller can spend the final shared charge while this one stays enabled.
        tag.putBoolean("Auto", auto);
        tag.putInt("AutoBatches", account.autoBatches());
    }

    CompoundTag view(ServerPlayer player, int request, String result) {
        var tag = new CompoundTag();
        tag.putInt("Request", request);
        tag.putString("Result", result);
        if (!machine.canSchedule(player)) return tag;
        var level = player.serverLevel();
        var ledger = PulseLedger.get(level);
        var a = ledger.account(player.getUUID());
        var tech = machine.archive().current();
        var rack = rack(level);
        String reason = blocked(rack, tech);
        if (!ledger.valid() || preserved != null || !ledger.canMine(player.getUUID(), work)) reason = "damaged";
        tag.putString("Status", reason == null ? status : reason);
        tag.putLong("Revision", stamp(a));
        tag.putBoolean("Enabled", enabled);
        writeAutoTuning(tag, a);
        tag.putBoolean("Spectrum", a.spectrum());
        tag.putBoolean("Core", a.core());
        tag.putBoolean("Gallery", a.gallery());
        tag.putBoolean("RingOn", ring && a.spectrum());
        tag.putBoolean("CoreOn", core && a.core());
        tag.putBoolean("Rotate", rotate && a.gallery());
        tag.putLong("Limit", limit);
        tag.putLong("Stored", rack.stored());
        tag.putInt("Boards", rack.boards());
        tag.putInt("Hatches", rack.count);
        tag.putInt("Slots", PulseMining.slots(tech));
        tag.putInt("MaxTier", PulseMining.maxTier(tech));
        tag.putInt("Tier", tier);
        tag.putInt("Strategy", strategy);
        if (last != null && enabled && settled >= ComputationNetwork.tick(level) - 1) {
            tag.putLong("Cwu", last.cwu());
            tag.putLong("Eu", last.eu());
            tag.putInt("Hashes", last.hashes());
        }
        tag.putLong("Blocks", work.blocks());
        tag.putInt("Cell", work.cell());
        tag.putInt("Progress", work.progress());
        tag.putInt("Carry", work.carry());
        tag.putInt("Bonus", work.bonus());
        for (int i = 0; i < 3; i++) {
            tag.putInt("Enhanced" + i, work.enhanced(i));
            tag.putInt("Source" + i, work.source(i));
        }
        tag.putInt("LastCoins", lastCoins);
        tag.putInt("LastChart", lastChart);
        tag.putString("Balance", a.balance().toString());
        tag.putInt("Charts", a.charts());
        tag.putInt("Projections", a.projections());
        tag.putInt("Projection", (style(level) & 31) - 1);
        return tag;
    }

    void save(CompoundTag root) {
        if (preserved != null) { root.put(KEY, preserved.copy()); return; }
        if (revision == 0 && work.blocks() == 0) return;
        var tag = new CompoundTag();
        tag.putInt("Schema", 1);
        tag.putLong("Revision", revision);
        tag.putInt("Tier", tier);
        tag.putInt("Strategy", strategy);
        tag.putInt("Limit", limit);
        tag.putInt("Projection", projection);
        tag.putInt("Flags", (enabled ? 1 : 0) | (auto ? 2 : 0) | (ring ? 4 : 0) | (core ? 8 : 0) | (rotate ? 16 : 0));
        tag.putInt("LastCoins", lastCoins);
        tag.putInt("LastChart", lastChart);
        tag.put("Work", work.save());
        root.put(KEY, tag);
    }

    static MillenniumMining load(MillenniumControllerMachine machine, CompoundTag root) {
        var mining = new MillenniumMining(machine);
        if (!root.contains(KEY)) return mining;
        if (mining.read(root.getCompound(KEY))) return mining;
        var disabled = new MillenniumMining(machine);
        disabled.preserved = root.get(KEY).copy();
        return disabled;
    }

    private boolean read(CompoundTag tag) {
        if (tag.size() != 10 || !tag.contains("Revision", Tag.TAG_LONG) || !tag.contains("Work", Tag.TAG_COMPOUND)) return false;
        for (var key : List.of("Schema", "Tier", "Strategy", "Limit", "Projection", "Flags", "LastCoins", "LastChart"))
            if (!tag.contains(key, Tag.TAG_INT)) return false;
        revision = tag.getLong("Revision");
        tier = tag.getInt("Tier");
        strategy = tag.getInt("Strategy");
        limit = tag.getInt("Limit");
        projection = tag.getInt("Projection");
        lastCoins = tag.getInt("LastCoins");
        lastChart = tag.getInt("LastChart");
        int flags = tag.getInt("Flags");
        work = PulseMining.load(tag.getCompound("Work"));
        if (tag.getInt("Schema") != 1 || revision <= 0 || revision == Long.MAX_VALUE || !valid("tier", tier)
                || !valid("strategy", strategy) || !valid("limit", limit) || !valid("project", projection)
                || !valid("project", lastChart) || (flags & ~31) != 0 || !work.valid()
                || (work.blocks() == 0 ? lastCoins != 0 || lastChart != -1 : lastCoins < 12 || lastCoins > 15)) return false;
        enabled = (flags & 1) != 0;
        auto = (flags & 2) != 0;
        ring = (flags & 4) != 0;
        core = (flags & 8) != 0;
        rotate = (flags & 16) != 0;
        return true;
    }
}
