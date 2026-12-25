package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.common.machine.DShanhaiMachines;
import com.gregtechceu.gtceu.api.capability.IOpticalComputationHatch;
import com.gregtechceu.gtceu.api.capability.IOpticalComputationProvider;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.common.data.machines.GTResearchMachines;
import com.gtladd.gtladditions.common.machine.GTLAddMachines;
import com.gtladd.gtladditions.common.machine.hatch.CloudOpticalComputationHatchMachine;
import net.minecraft.world.level.block.Block;
import org.gtlcore.gtlcore.api.machine.computation.ComputationConnections;
import org.gtlcore.gtlcore.api.machine.computation.ComputationNetwork;
import org.gtlcore.gtlcore.api.machine.computation.ComputationNode;
import org.gtlcore.gtlcore.api.machine.computation.ComputationScheduler;
import org.gtlcore.gtlcore.api.machine.computation.ComputationSource;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumResearch.CWU_PER_TICK;

/** Only the transport is interchangeable. Research must still draw from a Millennium controller. */
public final class MillenniumComputation {
    private MillenniumComputation() {}

    static final List<Block> TRANSMITTERS = List.of(
            DShanhaiMachines.MILLENNIUM_PORTS.get('P').getBlock(),
            GTResearchMachines.COMPUTATION_HATCH_TRANSMITTER.getBlock(),
            GTLAddMachines.INSTANCE.getCLOUD_COMPUTATION_HATCH_TRANSMITTER().getBlock());
    public static final List<Block> RECEIVERS = List.of(
            DShanhaiMachines.MILLENNIUM_RESEARCH_HATCH.getBlock(),
            GTResearchMachines.COMPUTATION_HATCH_RECEIVER.getBlock(),
            GTLAddMachines.INSTANCE.getCLOUD_COMPUTATION_HATCH_RECEIVER().getBlock());

    /** Star Lifter research needs one controller that can pay the entire 64 CWU step. */
    public static boolean draw(IMultiPart part, boolean simulate) {
        return draw(part, simulate, part.self());
    }

    public static boolean draw(IMultiPart part, boolean simulate, MetaMachine consumer) {
        return visit(part, (route, link) -> route.draw(link, provider -> {
            if (!(provider instanceof MillenniumControllerMachine host)) return false;
            var owner = new Object();
            var previous = select(host, StellarDispatch.address(consumer), owner);
            try {
                return drawFrom(owner, host, simulate);
            } finally {
                host.dispatch().restore(previous);
            }
        }, simulate));
    }

    private static StellarDispatch.Request select(MillenniumControllerMachine host, String key, Object owner) {
        return host.dispatch().selectNetwork(key, ComputationNetwork.tick(host.getLevel()), host,
                () -> ComputationNetwork.available(owner, List.of(host)));
    }

    /** A quote leaves no demand in the GTL scheduler and excludes other consumers' grants. */
    public static long available(List<? extends IMultiPart> parts) {
        return available(parts, null);
    }

    public static long available(List<? extends IMultiPart> parts, @Nullable MetaMachine consumer) {
        var pool = connected(parts);
        return pool.providers.isEmpty() ? 0L : pool.withConsumer(consumer,
                () -> ComputationNetwork.available(pool, pool.providers));
    }

    /** Reserve the exact amount on the server thread. Finish the transaction within this tick. */
    @Nullable
    public static Reservation reserve(List<? extends IMultiPart> parts, long amount) {
        return reserve(parts, amount, null);
    }

    @Nullable
    public static Reservation reserve(List<? extends IMultiPart> parts, long amount, @Nullable MetaMachine consumer) {
        if (amount <= 0L) return null;
        var pool = connected(parts);
        if (pool.providers.isEmpty()) return null;
        try {
            return pool.withConsumer(consumer, () ->
                    pool.withdraw(() -> ComputationNetwork.reserve(pool, pool.providers, amount, amount)));
        } finally {
            // The withdrawal owns the receipts. Release only this short-lived scheduler identity,
            // even on a failed offer. A receiver may have a separate demand from another consumer.
            ComputationNetwork.forget(pool);
        }
    }

    public static final class Reservation implements AutoCloseable {
        private final ComputationScheduler.Transaction transaction;

        private Reservation(ComputationScheduler.Transaction transaction) {
            this.transaction = transaction;
        }

        public void commit() { transaction.commit(); }
        @Override public void close() { transaction.close(); }
    }

    private static Pool connected(List<? extends IMultiPart> parts) {
        var pool = new Pool();
        for (var part : parts) {
            visit(part, (route, link) -> route.visit(link, provider -> {
                if (provider instanceof MillenniumControllerMachine host) {
                    pool.add(host, route == Route.WIRE ? link : null);
                }
                return false;
            }));
        }
        return pool;
    }

    static final class Pool {
        final List<IOpticalComputationProvider> providers = new ArrayList<>();
        private final IdentityHashMap<ComputationSource, ComputationNode> routes = new IdentityHashMap<>();

        private <T> T withConsumer(@Nullable MetaMachine consumer, Supplier<T> action) {
            if (consumer == null) return action.get();
            String key = StellarDispatch.address(consumer);
            var previous = new IdentityHashMap<StellarDispatch, StellarDispatch.Request>();
            try {
                for (var source : providers) {
                    if (source instanceof MillenniumControllerMachine host) {
                        previous.put(host.dispatch(), select(host, key, this));
                    }
                }
                return action.get();
            } finally {
                previous.forEach(StellarDispatch::restore);
            }
        }

        <T extends IOpticalComputationProvider & ComputationSource> void add(T host, @Nullable ComputationNode cable) {
            if (routes.containsKey(host)) return;
            routes.put(host, cable);
            providers.add(host);
        }

        @Nullable
        Reservation withdraw(Supplier<ComputationScheduler.Transaction> charge) {
            // Resolve only controllers in GTL. Passing whole cables would also charge unrelated machines.
            // Measure the actual share of each cable around the single atomic withdrawal.
            var before = new IdentityHashMap<ComputationSource, Long>();
            routes.forEach((host, cable) -> {
                if (cable != null) before.put(host, host.gtlcore$availableComputation());
            });
            var transaction = charge.get();
            if (transaction == null) return null;
            try {
                before.forEach((host, previous) -> {
                    long paid = previous - host.gtlcore$availableComputation();
                    if (paid > 0) transaction.onCommit(() -> routes.get(host).gtlcore$computationTransferred(paid));
                });
                return new Reservation(transaction);
            } catch (RuntimeException | Error failure) {
                transaction.close();
                throw failure;
            }
        }
    }

    private static boolean visit(IMultiPart part, BiPredicate<Route, ComputationNode> visitor) {
        var receiver = part.self();
        if (!RECEIVERS.contains(receiver.getDefinition().getBlock()) || !part.isFormed()
                || !ComputationConnections.loaded(receiver)) return false;
        if (receiver instanceof CloudOpticalComputationHatchMachine cloud) {
            return !cloud.isTransmitter() && visitor.test(Route.CLOUD, cloud.getComputationContainer());
        }
        if (receiver instanceof MillenniumResearchHatch hatch && hatch.isBound()) {
            var transmitter = hatch.wirelessNode();
            return transmitter != null && visitor.test(Route.WIRELESS, transmitter);
        }
        for (var provider : ComputationConnections.wired(receiver)) {
            if (provider instanceof ComputationNode wire && visitor.test(Route.WIRE, wire)) return true;
        }
        return false;
    }

    enum Route {
        CLOUD, WIRELESS, WIRE;

        boolean draw(ComputationNode link, Predicate<IOpticalComputationProvider> payment, boolean simulate) {
            if (!visit(link, payment)) return false;
            if (this == WIRE && !simulate) link.gtlcore$computationTransferred(CWU_PER_TICK);
            return true;
        }

        boolean visit(ComputationNode link, Predicate<IOpticalComputationProvider> visitor) {
            if (!link.gtlcore$computationOnline()) return false;
            for (var endpoint : link.gtlcore$computationLinks()) {
                // Cloud containers and paired transmitter nodes both resolve controllers directly.
                if (this != WIRE) {
                    if (visitor.test(endpoint)) return true;
                } else if (endpoint instanceof IOpticalComputationHatch hatch && hatch.isTransmitter()
                        && endpoint instanceof ComputationNode port && port.gtlcore$computationOnline()
                        && !port.gtlcore$requiresComputationBridge()) {
                    // A cable beside a cloud supplier must not inherit that supplier's team binding.
                    for (var controller : port.gtlcore$computationLinks()) {
                        if (visitor.test(controller)) return true;
                    }
                }
            }
            return false;
        }
    }

    private static boolean drawFrom(Object receiver, IOpticalComputationProvider provider, boolean simulate) {
        var sources = List.of(provider);
        if (ComputationNetwork.available(receiver, sources) < CWU_PER_TICK) return false;
        if (simulate) return true;
        try (var receipt = ComputationNetwork.reserve(receiver, sources, CWU_PER_TICK, CWU_PER_TICK)) {
            if (receipt == null) return false;
            receipt.commit();
            return true;
        } finally {
            // A retained demand would withhold 64 CWU for 12 ticks after the Star Lifter stops.
            ComputationNetwork.forget(receiver);
        }
    }
}
