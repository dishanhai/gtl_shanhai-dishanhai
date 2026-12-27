package com.dishanhai.gt_shanhai.common.machine.heliolift;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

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
        var key = new Key(runtime.ledger.world, system, star.uid, star.revision);
        var project = star.station;
        var operation = project == null ? Optional.<Operation>empty() : Optional.of(observe(runtime, project));
        var archived = new EnumMap<LiftSupply, BigInteger>(LiftSupply.class);
        var h = star.history;
        for (var keyName : LiftSupply.values()) archived.put(keyName, h.spent(keyName));
        var history = new History(h.getClosed(), star.voided(), h.getPaidTicks(), h.getLostTicks(),
                h.getComputation(), h.getConstruction(), Map.copyOf(archived));
        return Optional.of(new Star(key, runtime.ledger.enabled, star.spectrum, star.price.getQuota(), star.free(),
                project == null ? 0 : project.account.getActive(), star.done(), star.lost(), star.external,
                operation, history, runtime.store.sequence()));
    }

    private static Operation observe(HelioliftProduction runtime, HelioliftLedger.Station s) {
        var a = s.account;
        var sample = runtime.sample(s);
        var supply = new EnumMap<LiftSupply, Stock>(LiftSupply.class);
        var goods = new EnumMap<LiftProduct, Output>(LiftProduct.class);
        for (var k : LiftSupply.values())
            supply.put(k, new Stock(a.imported(k), a.spent(k), a.refunded(k), a.balance(k)));
        for (var k : LiftProduct.values()) {
            long flying = s.exchange.inFlight(k);
            goods.put(k, new Output(a.reserved(k), a.pending(k) - flying, flying, a.exported(k)));
        }
        var step = sample.step();
        var pending = s.exchange.outstanding();
        return new Operation(s.id, s.generation, s.site.dimension, s.site.center, sample.condition(), a.getMode().name(),
                sample.openMask(), sample.unknownMask(),
                a.getUnlocked(), a.getCap(), step == null ? 0 : step.parallel(), a.getTarget(), a.getPaidConstruction(),
                step == null ? 0 : step.eu(), step == null ? 0 : step.water(), step == null ? 0 : step.cwu(),
                a.getCredit(), IntStream.range(0, a.getPrice().getSlots()).map(a::progress).boxed().toList(),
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
