package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTransmitter.Address;
import com.gregtechceu.gtceu.api.capability.IOpticalComputationHatch;
import com.gregtechceu.gtceu.api.capability.IOpticalComputationProvider;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.gtlcore.gtlcore.api.machine.computation.ComputationNode;
import org.gtlcore.gtlcore.api.machine.computation.ComputationScheduler;
import org.gtlcore.gtlcore.api.machine.computation.ComputationSource;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumComputation.Route.CLOUD;
import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumComputation.Route.WIRE;
import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumComputation.Route.WIRELESS;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumComputationTest {
    @Test
    void damagedReceiverKeepsWirelessRoutingUntilThePlayerUnpairsIt() {
        var block = new BlockEntity(BlockEntityType.CHEST, BlockPos.ZERO, Blocks.CHEST.defaultBlockState()) {};
        var holder = (IMachineBlockEntity) Proxy.newProxyInstance(IMachineBlockEntity.class.getClassLoader(),
                new Class<?>[]{IMachineBlockEntity.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getSelf" -> block;
                    case "getRootStorage", "getLevel" -> null;
                    default -> throw new AssertionError(method);
                });
        var hatch = new MillenniumResearchHatch(holder);
        var key = "MillenniumTransmitter";
        var valid = new Address(ResourceLocation.fromNamespaceAndPath("minecraft", "overworld"),
                BlockPos.ZERO, UUID.randomUUID()).save();
        var incomplete = valid.copy();
        incomplete.remove("Id");
        for (var broken : List.of(incomplete, StringTag.valueOf("invalid"))) {
            var saved = new CompoundTag();
            saved.put(key, broken);
            hatch.loadCustomPersistedData(saved);
            assertTrue(hatch.isBound(), "A stored wireless selection must block the optical fallback");
            assertTrue(hatch.hasInvalidLink());
            assertNull(hatch.wirelessNode());
            var reloaded = new CompoundTag();
            hatch.saveCustomPersistedData(reloaded, false);
            assertEquals(broken, reloaded.get(key));
            var drop = new CompoundTag();
            hatch.saveCustomPersistedData(drop, true);
            assertFalse(drop.contains(key));
            assertTrue(hatch.unbind());
            assertFalse(hatch.hasInvalidLink());
            assertFalse(hatch.isBound());
            var cleared = new CompoundTag();
            hatch.saveCustomPersistedData(cleared, false);
            assertFalse(cleared.contains(key));
        }
        var saved = new CompoundTag();
        saved.put(key, valid);
        hatch.loadCustomPersistedData(saved);
        assertTrue(hatch.isBound());
        assertFalse(hatch.hasInvalidLink());
        hatch.loadCustomPersistedData(new CompoundTag());
        assertFalse(hatch.isBound(), "A protocol 54 receiver without a selection retains its optical route");
    }

    @Test
    void pairingRetainsDimensionPositionAndIdentityAndRejectsIncompleteRecords() {
        var address = new Address(ResourceLocation.fromNamespaceAndPath("minecraft", "overworld"),
                new BlockPos(-300000, -42, 9134), UUID.randomUUID());
        assertEquals(address, Address.read(address.save()));
        assertNull(Address.read(null));
        assertNull(Address.read(new CompoundTag()));
        for (String key : List.of("Dimension", "Pos", "Id")) {
            var data = address.save();
            data.remove(key);
            assertNull(Address.read(data), key);
        }
        var data = address.save();
        data.putString("Dimension", "Broken dimension");
        assertNull(Address.read(data));
    }

    @Test
    void pairedTransmitterSharesBudgetWithOtherRoutesWithoutLightingTheCable() {
        var source = new Source(64);
        var port = new Node(true, source);
        var wire = new Node(false, port);
        var pool = new MillenniumComputation.Pool();
        port.online = false;
        assertFalse(WIRELESS.draw(port, source::equals, false));
        connect(pool, WIRELESS, port);
        assertTrue(pool.providers.isEmpty());
        port.online = true;
        assertTrue(WIRELESS.draw(port, source::equals, true));
        connect(pool, WIRELESS, port);
        connect(pool, WIRE, wire);
        connect(pool, CLOUD, new Node(false, source));
        assertEquals(List.of(source), pool.providers);
        var scheduler = new ComputationScheduler();
        scheduler.advance(12);
        try (var payment = reserve(scheduler, pool, 64)) {
            assertNotNull(payment);
            payment.commit();
        }
        assertEquals(64, source.used);
        assertNull(reserve(scheduler, pool, 1));
        assertEquals(0, wire.transferred);
        assertEquals(0, port.transferred);
    }

    @Test
    void cloudOnlyOffersDirectTeamProvidersAndStopsAtFirstPayment() {
        var unrelated = new Node(false);
        var source = new Node(false);
        var cloud = new Node(false, unrelated, source, source);
        int[] offered = {0};
        assertTrue(CLOUD.draw(cloud, provider -> {
            offered[0]++;
            return provider == source;
        }, false));
        assertEquals(2, offered[0]);
        assertEquals(0, cloud.transferred);
        assertFalse(CLOUD.draw(new Node(false, new Node(true, source)), source::equals, false));
        cloud.online = false;
        assertFalse(CLOUD.draw(cloud, source::equals, false));
    }

    @Test
    void opticalConnectionRequiresLiveTransmitterAndOnlyLightsForAPaidStep() {
        var source = new Node(false);
        var transmitter = new Node(true, source);
        var wire = new Node(false, transmitter);
        assertFalse(WIRE.draw(new Node(false, source), source::equals, false));
        assertFalse(WIRE.draw(new Node(false, new Node(false, source)), source::equals, false));
        transmitter.bridge = true;
        assertFalse(WIRE.draw(wire, source::equals, false));
        transmitter.bridge = false;
        assertTrue(WIRE.draw(wire, source::equals, true));
        assertFalse(WIRE.draw(wire, provider -> false, false));
        assertEquals(0, wire.transferred);
        assertTrue(WIRE.draw(wire, source::equals, false));
        assertEquals(64, wire.transferred);
        transmitter.online = false;
        assertFalse(WIRE.draw(wire, source::equals, false));
        transmitter.online = true;
        wire.online = false;
        assertFalse(WIRE.draw(wire, source::equals, false));
        assertEquals(64, wire.transferred);
    }

    @Test
    void oneSharedHostCountsOnceAcrossWiresAndCloudAndOnlyPaidWiresLight() {
        var network = new ComputationScheduler();
        network.advance(10);
        var first = new Source(Long.MAX_VALUE - 5);
        var second = new Source(41);
        var wire = new Node(false, new Node(true, first));
        var duplicate = new Node(false, new Node(true, first));
        var pool = new MillenniumComputation.Pool();
        connect(pool, WIRE, wire);
        connect(pool, WIRE, duplicate);
        connect(pool, CLOUD, new Node(false, first, second));
        assertEquals(List.of(first, second), pool.providers);
        var sources = sources(pool);
        assertEquals(Long.MAX_VALUE, network.available(pool, sources));
        assertEquals(Long.MAX_VALUE, network.available(pool, sources));
        assertEquals(0, first.used);
        try (var payment = reserve(network, pool, Long.MAX_VALUE)) {
            assertNotNull(payment);
            assertEquals(0L, wire.transferred);
            assertEquals(Long.MAX_VALUE - 5, first.used);
            assertEquals(5L, second.used);
            assertEquals(36L, network.available(new Object(), sources));
            payment.commit();
            payment.commit();
        }
        assertEquals(Long.MAX_VALUE - 5, wire.transferred);
        assertEquals(0L, duplicate.transferred);
        assertEquals(36L, network.available(new Object(), sources));
    }

    @Test
    void exactLongWithdrawalRollsBackOnCloseAndPreservesOtherConsumersGrants() {
        var network = new ComputationScheduler();
        network.advance(100);
        var other = new Object();
        var source = new Source(Long.MAX_VALUE);
        var wire = new Node(false, new Node(true, source));
        var pool = new MillenniumComputation.Pool();
        connect(pool, WIRE, wire);
        var sources = sources(pool);
        assertEquals(64L, network.offer(other, sources, 64L, 64L));
        assertEquals(Long.MAX_VALUE - 64L, network.available(pool, sources));
        assertNull(reserve(network, pool, Long.MAX_VALUE));
        try (var payment = reserve(network, pool, Long.MAX_VALUE - 64L)) {
            assertNotNull(payment);
            assertEquals(0, network.available(pool, sources));
            assertEquals(64L, network.available(other, sources));
        }
        assertEquals(0L, source.used);
        assertEquals(0L, wire.transferred);
        try (var payment = network.withdraw(other, 64L)) {
            assertNotNull(payment);
            payment.commit();
        }
        assertEquals(64L, source.used);
        network.forget(other);
        network.advance(101);
        assertEquals(Long.MAX_VALUE - 64L, network.available(new Object(), sources));
    }

    @Test
    void cappedReserveSurvivesGtlGrantsAcrossCloudAndWireAndRollsBackTogether() {
        var scheduler = new ComputationScheduler();
        var generic = new Object();
        var wire = new Node(false);
        var host = new RoutedSource();
        var cloud = new RoutedSource();
        var pool = new MillenniumComputation.Pool();
        pool.add(host, wire);
        pool.add(host, null);
        pool.add(cloud, null);
        var sources = sources(pool);
        scheduler.advance(10);
        assertEquals(192, scheduler.offer(generic, List.of(host), 192, 192));
        assertEquals(0, scheduler.available(new Object(), List.of(host)));
        var previous = host.dispatch.selectNetwork("consumer", 11, host, () -> {
            scheduler.advance(11); // First network query renews the generic consumer under the shared budget.
            assertEquals(192, host.gtlcore$availableComputation());
            return scheduler.available(pool, List.of(host));
        });
        var priorCloud = cloud.dispatch.selectNetwork("consumer", 11, cloud,
                () -> scheduler.available(pool, List.of(cloud)));
        try {
            assertEquals(64, scheduler.available(pool, List.of(host)));
            assertEquals(128, scheduler.available(pool, sources));
            assertNull(host.gtlcore$withdrawComputation(65));
            assertNull(reserve(scheduler, pool, 129));
            try (var payment = reserve(scheduler, pool, 128)) {
                assertNotNull(payment);
                assertEquals(0, scheduler.available(pool, sources));
            }
            assertEquals(128, scheduler.available(pool, sources));
            assertEquals(0, wire.transferred);
            assertEquals(0, host.dispatch.drainExport());
            assertEquals(0, cloud.dispatch.drainExport());
            try (var payment = reserve(scheduler, pool, 128)) {
                assertNotNull(payment);
                payment.commit();
            }
            assertEquals(64, wire.transferred);
            assertEquals(64, host.raw.used);
            assertEquals(64, cloud.raw.used);
        } finally {
            host.dispatch.restore(previous);
            cloud.dispatch.restore(priorCloud);
        }
        try (var payment = scheduler.withdraw(generic, 192)) {
            assertNotNull(payment);
            payment.commit();
        }
        assertEquals(256, host.raw.used);
        assertEquals(256, host.dispatch.drainExport());
        assertEquals(64, cloud.dispatch.drainExport());
        assertEquals(192, scheduler.available(new Object(), sources));
    }

    @Test
    void rejectedSecondHostRefundsTheFirstAndAnExactSingleHostCanSpendLongMax() {
        var network = new ComputationScheduler();
        network.advance(42);
        var first = new Source(32);
        var second = new Source(Long.MAX_VALUE);
        var wire = new Node(false, new Node(true, first, second));
        var pool = new MillenniumComputation.Pool();
        connect(pool, WIRE, wire);
        second.refuse = true;
        assertNull(reserve(network, pool, Long.MAX_VALUE));
        assertEquals(0, first.used);
        assertEquals(0, wire.transferred);
        first.online = false;
        second.refuse = false;
        try (var payment = reserve(network, pool, Long.MAX_VALUE)) {
            assertNotNull(payment);
            payment.commit();
        }
        assertEquals(Long.MAX_VALUE, wire.transferred);
        assertEquals(Long.MAX_VALUE, second.used);
        assertNull(reserve(network, pool, 1L));
    }

    private static void connect(MillenniumComputation.Pool pool, MillenniumComputation.Route route, Node link) {
        route.visit(link, provider -> {
            if (provider instanceof Source source) pool.add(source, route == WIRE ? link : null);
            return false;
        });
    }

    private static List<ComputationSource> sources(MillenniumComputation.Pool pool) {
        return pool.providers.stream().map(ComputationSource.class::cast).toList();
    }

    // Use the real GTL scheduler without the Forge server singleton that normally owns it.
    private static MillenniumComputation.Reservation reserve(ComputationScheduler network,
                                                            MillenniumComputation.Pool pool, long amount) {
        try {
            return pool.withdraw(() -> network.offer(pool, sources(pool), amount, amount) == amount
                    ? network.withdraw(pool, amount) : null);
        } finally {
            network.forget(pool);
        }
    }

    private static final class RoutedSource extends Node implements ComputationSource {
        final Source raw = new Source(256);
        final StellarDispatch dispatch = new StellarDispatch();

        RoutedSource() {
            super(false);
            dispatch.quote("consumer", 10, () -> 0);
            assertTrue(dispatch.configure("consumer", 64, 64, 256));
        }

        @Override public long gtlcore$computationCapacity() { return raw.capacity; }
        @Override public long gtlcore$availableComputation() {
            return dispatch.available(11, raw.gtlcore$availableComputation());
        }
        @Override public boolean gtlcore$canBridgeComputation() { return true; }
        @Override public Receipt gtlcore$withdrawComputation(long amount) { return dispatch.withdraw(11, raw, amount); }
    }

    private static final class Source extends Node implements ComputationSource {
        final long capacity;
        long used;
        boolean refuse;

        Source(long capacity) {
            super(false);
            this.capacity = capacity;
        }

        @Override public long gtlcore$computationCapacity() { return online ? capacity : 0L; }
        @Override public long gtlcore$availableComputation() { return online ? capacity - used : 0L; }
        @Override public boolean gtlcore$canBridgeComputation() { return true; }
        @Override public Receipt gtlcore$withdrawComputation(long amount) {
            if (refuse || amount <= 0 || amount > gtlcore$availableComputation()) return null;
            used = Math.addExact(used, amount);
            return new Receipt(amount, () -> used -= amount);
        }
    }

    private static class Node implements ComputationNode, IOpticalComputationHatch {
        final boolean transmitter;
        final List<IOpticalComputationProvider> links;
        boolean online = true;
        boolean bridge;
        long transferred;

        Node(boolean transmitter, IOpticalComputationProvider... links) {
            this.transmitter = transmitter;
            this.links = List.of(links);
        }

        @Override public boolean isTransmitter() { return transmitter; }
        @Override public boolean gtlcore$computationOnline() { return online; }
        @Override public boolean gtlcore$requiresComputationBridge() { return bridge; }
        @Override public List<IOpticalComputationProvider> gtlcore$computationLinks() { return links; }
        @Override public void gtlcore$computationTransferred(long amount) { transferred += amount; }
        @Override public int requestCWUt(int amount, boolean simulate, Collection<IOpticalComputationProvider> seen) {
            throw new AssertionError("Do not charge the entire pool");
        }
        @Override public int getMaxCWUt(Collection<IOpticalComputationProvider> seen) { return 0; }
        @Override public boolean canBridge(Collection<IOpticalComputationProvider> seen) { return false; }
    }
}
