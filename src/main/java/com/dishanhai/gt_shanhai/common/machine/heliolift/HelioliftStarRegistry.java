package com.dishanhai.gt_shanhai.common.machine.heliolift;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

import javax.annotation.Nullable;
import java.math.BigInteger;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

/**
 * Trusted server integrations only. No lookup result means unknown, never free.
 * External builders must claim before placement and release only after verified removal.
 */
public final class HelioliftStarRegistry {
    private HelioliftStarRegistry() {}

    public record Key(UUID save, String system, String star, long revision) {}
    public record Stock(long received, long spent, long returned, long balance) {}
    public record Output(long reserved, long waiting, long inTransit, long delivered) {}
    public record History(long closedProjects, long voidCredits, long paidTicks, long retiredTicks,
                          long computation, BigInteger constructionEu, Map<LiftSupply, BigInteger> spent) {}
    /**
     * The mode and remaining credits refer to the selected process. INDUSTRIAL means classic rates and
     * optical readings are unavailable. The slot and inventory breakdowns cover the classic account only.
     * Industrial EU/t can exceed a long and must not be narrowed into this compatibility view.
     */
    public record Operation(UUID project, long generation, ResourceLocation dimension, BlockPos center,
                            String condition, String mode, int openMask, int unknownMask,
                            int unlocked, int cap, int parallel, int target, long constructionEu,
                            long euPerTick, long waterPerTick, long cwuPerTick, int credit,
                            List<Integer> slots, List<Integer> jobNumbers,
                            Map<LiftSupply, Stock> supply, Map<LiftProduct, Output> products, long pendingReceipt) {}
    public record Star(Key key, boolean enabled, String spectrum, int issued, int free, int active,
                       int completed, int lost, String external, Optional<Operation> operation,
                       History history, long sequence) {
        public boolean vacant() { return external.isEmpty() && operation.isEmpty(); }
    }

    public static Optional<Star> lookup(MinecraftServer server, String system) {
        var runtime = HelioliftProduction.get(server);
        if (runtime == null || !runtime.publishing() || !runtime.store.healthy()) return Optional.empty();
        var star = runtime.ledger.get(system);
        if (star == null) return Optional.empty();
        var s = star.station;
        var sample = s == null || s.industry.selected() >= 0 ? null : runtime.sample(s);
        return Optional.of(snapshot(runtime.ledger, star, runtime.store.sequence(), sample));
    }

    static Star snapshot(HelioliftLedger ledger, HelioliftLedger.Star star, long sequence,
                         @Nullable HelioliftStatus.Sample classicSample) {
        var key = new Key(ledger.world, star.system, star.uid, star.revision);
        var project = star.station;
        var operation = project == null ? Optional.<Operation>empty() : Optional.of(observe(project, classicSample));
        var archived = new EnumMap<LiftSupply, BigInteger>(LiftSupply.class);
        long closed = 0, ticks = 0, retired = 0, computation = 0;
        var construction = BigInteger.ZERO;
        for (var h : star.histories()) {
            closed += h.getClosed();
            ticks += h.getPaidTicks();
            retired += h.getLostTicks();
            computation += h.getComputation();
            construction = construction.add(h.getConstruction());
            for (var material : LiftSupply.values()) archived.merge(material, h.spent(material), BigInteger::add);
        }
        var history = new History(closed, star.voided(), ticks, retired, computation, construction, Map.copyOf(archived));
        int active = project == null ? 0 : project.account.getActive() + project.industry.active();
        return new Star(key, ledger.enabled(star), star.spectrum, star.price.getQuota(), star.free(), active,
                star.done(), star.lost(), star.external, operation, history, sequence);
    }

    private static Operation observe(HelioliftLedger.Station s, @Nullable HelioliftStatus.Sample classicSample) {
        var a = s.account;
        boolean industrial = s.industry.selected() >= 0;
        var sample = industrial ? null : classicSample;
        var supply = new EnumMap<LiftSupply, Stock>(LiftSupply.class);
        var goods = new EnumMap<LiftProduct, Output>(LiftProduct.class);
        for (var k : LiftSupply.values())
            supply.put(k, new Stock(a.imported(k), a.spent(k), a.refunded(k), a.balance(k)));
        for (var k : LiftProduct.values()) {
            long flying = s.exchange.inFlight(k);
            goods.put(k, new Output(a.reserved(k), a.pending(k) - flying, flying, a.exported(k)));
        }
        var step = sample == null ? null : sample.step();
        var pending = s.exchange.outstanding();
        return new Operation(s.id, s.generation, s.site.dimension, s.site.center,
                industrial ? "INDUSTRIAL" : sample == null ? "UNCHECKED" : sample.condition(), s.mode().name(),
                sample == null ? 0 : sample.openMask(), sample == null ? s.site.all : sample.unknownMask(),
                a.getUnlocked(), a.getCap(), step == null ? 0 : step.parallel(), a.getTarget(), a.getPaidConstruction(),
                step == null ? 0 : step.eu(), step == null ? 0 : step.water(), step == null ? 0 : step.cwu(),
                industrial ? s.industry.credit() : a.getCredit(),
                IntStream.range(0, a.getPrice().getSlots()).map(a::progress).boxed().toList(),
                IntStream.range(0, a.getPrice().getSlots()).map(a::jobNumber).boxed().toList(),
                Map.copyOf(supply), Map.copyOf(goods), pending == null ? 0L : pending.number());
    }

    public static boolean claimExternal(MinecraftServer server, Key expected, String installation) {
        return update(server, expected, installation, false);
    }

    public static boolean releaseExternal(MinecraftServer server, Key expected, String installation) {
        return update(server, expected, installation, true);
    }

    private static boolean update(MinecraftServer server, Key expected, String installation, boolean release) {
        var runtime = HelioliftProduction.get(server);
        if (runtime == null || !runtime.live() || expected == null || !runtime.ledger.world.equals(expected.save)) return false;
        var star = runtime.ledger.get(expected.system);
        if (star == null || !star.uid.equals(expected.star) || !star.current(expected.revision)) return false;
        return runtime.change(() -> runtime.ledger.external(expected.system, expected.revision, installation, release));
    }
}
