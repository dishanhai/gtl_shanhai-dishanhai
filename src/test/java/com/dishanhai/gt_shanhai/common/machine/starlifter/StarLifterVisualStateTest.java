package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.network.StarLifterSyncPacket;
import com.dishanhai.gt_shanhai.network.StarLifterSnapshotInbox;
import com.dishanhai.gt_shanhai.network.StarLifterVisualPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterVisualState.Mode.*;
import static com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterVisualState.Mode.DORMANT;
import static com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterVisualState.Mode.HIGH_LOAD;
import static com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterVisualState.FULL_RESERVE;
import static com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterLifecycle.Stage.*;
import static org.junit.jupiter.api.Assertions.*;

class StarLifterVisualStateTest {
    @Test
    void holdsLastRecipeSampleAcrossOneBroadcastInterval() {
        long tick = 24_000_000_000L;
        assertEquals(RUNNING, StellarEvolutionRuntime.currentVisualMode(RUNNING, tick - 2, tick));
        assertEquals(RUNNING, StellarEvolutionRuntime.currentVisualMode(RUNNING, tick - StarLifterWorld.VISUAL_SYNC_TICKS, tick));
        assertEquals(IDLE, StellarEvolutionRuntime.currentVisualMode(RUNNING, tick - StarLifterWorld.VISUAL_SYNC_TICKS - 1, tick));
        assertEquals(IDLE, StellarEvolutionRuntime.currentVisualMode(RUNNING, Long.MIN_VALUE, tick));
        assertEquals(IDLE, StellarEvolutionRuntime.currentVisualMode(RUNNING, tick + 1, tick));
        assertEquals(IDLE, StellarEvolutionRuntime.currentVisualMode(IDLE, tick, tick));
        assertEquals(FAULT, StellarEvolutionRuntime.currentVisualMode(FAULT, tick, tick));
    }

    @Test
    void ratedThroughputAndLocalInterlocksDoNotBecomeGlobalOverload() {
        int peak = StarLifterVisualState.throughputLevel(Long.MAX_VALUE, 1);
        assertEquals(16, peak);
        assertEquals(0, StarLifterVisualState.throughputLevel(0, 0));
        assertTrue(StarLifterVisualState.throughputLevel(100_000, 20) > StarLifterVisualState.throughputLevel(100, 20));
        var normal = StarLifterVisualState.IDLE.update(RUNNING, 20, false, FULL_RESERVE, 5, 0, 0, 2);
        var rated = normal.update(StarLifterVisualState.extractionMode(peak), 100, false, FULL_RESERVE, peak, 0, 0, 4, 8, false);
        assertEquals(StarLifterLifecycle.Stage.LIMIT_LOAD, rated.stage(150));
        assertEquals(8, rated.ring().nodes());
        assertEquals(0, rated.protection(150));
        assertEquals(normal.ringTicks(100), rated.ringTicks(100), 1e-9);
        assertEquals(normal.ring().loadAt(100), rated.ring().loadAt(100));
        assertEquals(normal.ring().tierAt(100), rated.ring().tierAt(100));
        assertEquals(normal.ring().fieldAt(normal.mode(), 100), rated.ring().fieldAt(rated.mode(), 100));
        var nodeRecovered = rated.update(rated.mode(), 108, false, FULL_RESERVE, peak, 0, 0, 4, 0, false);
        assertEquals(16L, nodeRecovered.ring().nodeAnchor() >>> 15 & 31L);
        assertEquals(0f, nodeRecovered.ring().nodeBlendAt(108));
        assertEquals(1f, nodeRecovered.ring().nodeBlendAt(124));
        var overload = rated.update(StarLifterVisualState.Mode.OVERLOAD, 110, false, FULL_RESERVE, 0, 0, 0, 4, 8, false);
        assertEquals(StarLifterLifecycle.Stage.OVERLOAD, overload.stage(110));
        assertEquals(rated.ring().waveSince(), overload.ring().waveSince());
        assertEquals(rated.ring().loadAt(110), overload.ring().loadAt(110));
        assertEquals(rated.ringTicks(110), overload.ringTicks(110));
        assertEquals(overload, StarLifterVisualState.load(overload.save()));
    }

    @Test
    void observesEveryLifecycleStageWithoutResettingAngleOnInterrupts() {
        long start = 24_000_000_000L;
        var check = StarLifterVisualState.IDLE.update(RUNNING, start, false, FULL_RESERVE, 6, 12, 0);
        assertEquals(STANDBY, StarLifterVisualState.IDLE.stage(start));
        assertEquals(SELF_CHECK, check.stage(start + 4));
        assertEquals(PRECHARGE, check.stage(start + 9));
        assertEquals(SPIN_UP, check.stage(start + 16));
        assertEquals(FIELD_ESTABLISHMENT, check.stage(start + 24));
        assertEquals(STELLAR_CAPTURE, check.stage(start + 40));
        assertEquals(ACTIVE, check.stage(start + 64));

        long stop = start + 33;
        var shutdown = check.update(IDLE, stop, false, FULL_RESERVE);
        assertEquals(SHUTDOWN, shutdown.stage(stop));
        assertEquals(check.ringTicks(stop), shutdown.ringTicks(stop), 1e-9);
        assertEquals(check.ringSpeed(stop), shutdown.ringSpeed(stop), 1e-9);
        assertEquals(check.charge(stop), shutdown.charge(stop), 1e-6);
        assertEquals(STANDBY, shutdown.stage(stop + 180));

        long resume = stop + 12;
        var resumed = shutdown.update(RUNNING, resume, false, FULL_RESERVE);
        assertEquals(shutdown.ringTicks(resume), resumed.ringTicks(resume), 1e-9);
        assertEquals(shutdown.ringSpeed(resume), resumed.ringSpeed(resume), 1e-9);
        assertTrue(resumed.ringTicks(resume + 100) > resumed.ringTicks(resume));
        long highTick = resume + 100;
        var high = resumed.update(HIGH_LOAD, highTick, true, FULL_RESERVE, 16, 12, 8);
        assertEquals(StarLifterLifecycle.Stage.HIGH_LOAD, high.stage(highTick));
        assertEquals(resumed.ringSpeed(highTick), high.ringSpeed(highTick), 1e-9);
        long faultTick = highTick + 40;
        var fault = high.update(FAULT, faultTick, false, 0);
        assertEquals(EMERGENCY, fault.stage(faultTick));
        assertEquals(high.ringTicks(faultTick), fault.ringTicks(faultTick));
        assertEquals(0f, fault.protection(faultTick));
        assertTrue(fault.protection(faultTick + 20) > .9f);
        assertTrue(fault.ringSpeed(faultTick + 20) > 0);
        assertEquals(fault, StarLifterVisualState.load(fault.save()));
    }

    @Test
    void firstTierControllerRotatesDuringWorkAndCoastsToAStop() {
        var installation = new StarLifterInstallation("controller:42", new Vec3(2, 30, 6), 68, 0, 100);
        assertEquals(0, installation.ringTicks(149));
        var running = installation.visual().update(HIGH_LOAD, 150, false, FULL_RESERVE);
        installation.acceptVisual(running, 151.5);
        assertTrue(installation.ringTicks(500) > installation.ringTicks(151.5));

        double phase = installation.ringTicks(500);
        installation.acceptVisual(running.update(StarLifterVisualState.Mode.DORMANT, 500, false, FULL_RESERVE), 500);
        assertEquals(phase, installation.ringTicks(500), 1e-9);
        assertTrue(installation.ringTicks(501) > phase);
        assertEquals(installation.ringTicks(1100), installation.ringTicks(1200), 1e-6);

        var preview = new StarLifterInstallation("preview", installation.center(), 68, 0, 100);
        assertEquals(500, preview.ringTicks(600));
    }

    @Test
    void incrementalSnapshotUpdatesOnlyTheMatchingInstallation() {
        var dimension = new ResourceLocation("minecraft", "overworld");
        var installation = new StarLifterInstallation("controller:42", new Vec3(2, 30, 6), 68, 0, 100);
        var prior = installation.visual().update(IDLE, 100, false, FULL_RESERVE, 0, 0, 0, 2);
        installation.setVisual(prior);
        var next = prior.update(RUNNING, 154, false, 520, 7, 8, 2);
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var update = new StarLifterVisualPacket(dimension, List.of(
                    new StarLifterVisualPacket.Update(42, 90, next.update(FAULT, 175, false, 0)),
                    new StarLifterVisualPacket.Update(42, 100, next)));
            update.encode(buffer);
            var decoded = new StarLifterVisualPacket(buffer);
            assertEquals(update, decoded);
            assertEquals(0, buffer.readableBytes());
            double arrival = 175.5;
            StarLifterWorld.acceptSnapshot(new StarLifterSyncPacket(dimension, List.of(installation)), arrival);
            double priorAngle = installation.ringTicks(arrival);
            StarLifterWorld.acceptVisuals(dimension, decoded.updates(), arrival, (changed, previous) -> {
                assertSame(installation, changed);
                assertEquals(prior, previous);
            });
            assertEquals(next, installation.visual());
            assertEquals(priorAngle, installation.ringTicks(arrival), 1e-9);
            assertEquals(next.ringTicks(arrival + 74), installation.ringTicks(arrival + 74));
        } finally {
            buffer.release();
            StarLifterWorld.clearClient();
        }
    }

    @Test
    void incrementalSnapshotNotifiesOfAReconstructedStarWhileTheMachineRemainsDormant() {
        var dimension = new ResourceLocation("minecraft", "overworld");
        var installation = new StarLifterInstallation("controller:42", new Vec3(2, 30, 6), 68, 0, 100);
        var prior = installation.visual().update(DORMANT, 120, false, 0, 0, 0, 0, 4, 0, false, 2);
        var reconstructed = prior.update(DORMANT, 130, false, FULL_RESERVE, 0, 0, 0, 4, 0, false, 9);
        installation.setVisual(prior);
        var transitions = new java.util.ArrayList<StarLifterVisualState>();
        try {
            StarLifterWorld.acceptSnapshot(new StarLifterSyncPacket(dimension, List.of(installation)), 135);
            StarLifterWorld.acceptVisuals(dimension, List.of(
                    new StarLifterVisualPacket.Update(42, 100, reconstructed),
                    new StarLifterVisualPacket.Update(42, 100, reconstructed)), 135,
                    (changed, previous) -> {
                        assertSame(installation, changed);
                        assertEquals(reconstructed, changed.visual());
                        transitions.add(previous);
                    });
            assertEquals(List.of(prior), transitions);
        } finally {
            StarLifterWorld.clearClient();
        }
    }

    @Test
    void startsOnlyWhenWorkBeginsAndKeepsTheIgnitionClockWhenLoadOrLinkChanges() {
        var startup = StarLifterVisualState.IDLE.update(RUNNING, 200, false, FULL_RESERVE);
        assertEquals(0f, startup.ignition(199.5));
        assertEquals(.5f, startup.ignition(232));
        assertEquals(1f, startup.ignition(300));
        var high = startup.update(HIGH_LOAD, 226, true, FULL_RESERVE);
        assertEquals(200, high.since());
        assertTrue(high.resonance());
        assertSame(high, high.update(HIGH_LOAD, 230, true, FULL_RESERVE));
        var fault = high.update(FAULT, 240, true, FULL_RESERVE);
        assertEquals(0f, fault.ignition(250));
        assertEquals(255, fault.update(RUNNING, 255, false, FULL_RESERVE).since());
        assertEquals(0f, high.update(IDLE, 240, false, FULL_RESERVE).ignition(250));
    }

    @Test
    void reserveChangesAndReactivationMorphFromTheCurrentlyVisibleSize() {
        assertEquals(FULL_RESERVE / 2, StarLifterVisualState.reserveLevel(72_000, 144_000));
        var depleted = StarLifterVisualState.IDLE.update(FAULT, 80, false, 0);
        assertEquals(1f, depleted.reserveFraction(79.5));
        assertEquals(.5f, depleted.reserveFraction(95));
        assertEquals(0f, depleted.reserveFraction(110));
        assertEquals(.80f, StarLifterGeometry.photosphereScale(depleted.reserveFraction(110)));
        var restored = depleted.update(IDLE, 95, true, FULL_RESERVE);
        assertEquals(depleted.reserveFraction(95), restored.reserveFraction(95));
        assertEquals(.75f, restored.reserveFraction(110));
        assertEquals(1f, StarLifterGeometry.photosphereScale(restored.reserveFraction(125)));
        assertEquals(restored.reserveSince(), restored.update(IDLE, 98, false, FULL_RESERVE).reserveSince());
    }

    @Test
    void installationSnapshotCarriesVisualStateWhileOldSavesStillLoad() {
        var installation = new StarLifterInstallation("controller:42", new Vec3(20.5, 140.5, -30.5), 68, 90, 100);
        var visual = new StarLifterVisualState(HIGH_LOAD, 137, true, 320, .5f, 196)
                .update(HIGH_LOAD, 197, true, 320, 16, 0, 0, 4, 0, false, StarLifterVisualState.spectrum("red_supergiant"));
        installation.setVisual(visual);
        assertEquals(5, StarLifterVisualState.load(visual.save()).spectrum());
        var legacyVisual = visual.save();
        legacyVisual.remove("visualSpectrum");
        assertEquals(0, StarLifterVisualState.load(legacyVisual).spectrum());
        var packet = new StarLifterSyncPacket(new ResourceLocation("minecraft", "overworld"), List.of(installation));
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            packet.encode(buffer);
            var decoded = new StarLifterSyncPacket(buffer).installations().getFirst();
            assertEquals(installation.visual(), decoded.visual());
            assertEquals(installation.startTick(), decoded.startTick());
            assertEquals(installation.center(), decoded.center());
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
        var legacy = StarLifterInstallation.load(installation.save());
        assertEquals(StarLifterVisualState.IDLE, legacy.visual());
        assertEquals(100L, legacy.startTick());
    }

    @Test
    void topologyDeltasRetainOtherInstallationsAndAFullSnapshotPreservesTheirRingPhase() {
        var dimension = ResourceLocation.fromNamespaceAndPath("gt_shanhai", "snapshot_test");
        var first = new StarLifterInstallation("controller:42", new Vec3(1, 140, 1), 68, 0, 100);
        var second = new StarLifterInstallation("controller:43", new Vec3(20, 140, 20), 68, 0, 130);
        var active = first.visual().update(RUNNING, 120, false, FULL_RESERVE, 16, 0, 0, 4);
        double arrived = 150;
        first.acceptVisual(active, arrived);
        assertNotEquals(active.ringTicks(arrived), first.ringTicks(arrived));

        try {
            StarLifterWorld.acceptSnapshot(new StarLifterSyncPacket(dimension, List.of(first)), arrived);
            var added = roundTrip(StarLifterSyncPacket.upsert(dimension, second));
            assertFalse(added.fullSnapshot());
            assertTrue(StarLifterWorld.acceptSnapshot(added, arrived).isEmpty());
            var removed = roundTrip(StarLifterSyncPacket.remove(dimension, second.name()));
            assertEquals(second.name(), StarLifterWorld.acceptSnapshot(removed, arrived).getFirst().name());
            assertTrue(StarLifterWorld.acceptSnapshot(removed, arrived).isEmpty());

            var refresh = roundTrip(new StarLifterSyncPacket(dimension, List.of(first)));
            assertTrue(refresh.fullSnapshot());
            assertEquals(List.of(first), StarLifterWorld.acceptSnapshot(refresh, arrived + 2));
            var refreshed = refresh.installations().getFirst();
            assertEquals(first.ringTicks(arrived + 2), refreshed.ringTicks(arrived + 2), 1e-9);

            var newer = active.update(IDLE, 160, false, FULL_RESERVE, 0, 0, 0, 4);
            StarLifterWorld.acceptVisuals(dimension, List.of(
                    new StarLifterVisualPacket.Update(42, first.startTick() - 1, newer)), 162, (site, prior) -> fail());
            assertEquals(active, refreshed.visual());
            StarLifterWorld.acceptVisuals(dimension, List.of(
                    new StarLifterVisualPacket.Update(42, first.startTick(), newer)), 162, (site, prior) -> assertEquals(active, prior));
            assertEquals(newer, refreshed.visual());

            var moved = new StarLifterInstallation(first.name(), first.center(), first.radius(), 90, first.startTick());
            moved.setVisual(newer);
            StarLifterWorld.acceptSnapshot(StarLifterSyncPacket.upsert(dimension, moved), 163);
            assertEquals(newer.ringTicks(163), moved.ringTicks(163), 1e-9);
        } finally {
            StarLifterWorld.clearClient();
        }
    }

    @Test
    void batchedTopologyPublishesOnlyOnCompletionThenReplaysOrderedChanges() {
        var dimension = new ResourceLocation("gt_shanhai", "multi_station");
        var sites = new ArrayList<StarLifterInstallation>();
        byte[] tiers = new byte[StarLifterMaterialLayout.size()];
        java.util.Arrays.fill(tiers, (byte) 1);
        var materials = StarLifterMaterialState.initial(tiers, 1, 100);
        var visualUpdates = new ArrayList<StarLifterVisualPacket.Update>();
        for (int i = 0; i < 128; i++) {
            var site = new StarLifterInstallation("controller:" + i, new Vec3(i * 256, 140, 0), 68, 0, 100);
            site.setMaterials(materials);
            sites.add(site);
            visualUpdates.add(new StarLifterVisualPacket.Update(i, 100, site.visual(), materials));
        }
        var batches = new ArrayList<StarLifterSyncPacket>();
        var sizes = new ArrayList<Integer>();
        StarLifterSyncPacket.sendFull(dimension, sites, packet -> batches.add(roundTrip(packet, sizes)));
        System.out.println("128 topology stations, bytes per packet: " + sizes);
        var single = new ArrayList<Integer>();
        StarLifterSyncPacket.sendFull(dimension, sites.subList(0, 1), packet -> roundTrip(packet, single));
        assertEquals(1, single.size());
        System.out.println("One full material snapshot: " + single.getFirst() + " bytes, " + tiers.length + " slots");
        assertTrue(batches.size() > 1);
        var visualBatches = new ArrayList<StarLifterVisualPacket>();
        var visualSizes = new ArrayList<Integer>();
        StarLifterVisualPacket.sendBatches(dimension, visualUpdates, packet -> {
            var buffer = new FriendlyByteBuf(Unpooled.buffer());
            try {
                packet.encode(buffer);
                assertTrue(buffer.readableBytes() <= 256 * 1024);
                visualSizes.add(buffer.readableBytes());
                visualBatches.add(new StarLifterVisualPacket(buffer));
                assertFalse(buffer.isReadable());
            } finally {
                buffer.release();
            }
        });
        System.out.println("128 material telemetry updates, bytes per packet: " + visualSizes);
        assertTrue(visualBatches.size() > 1);
        assertEquals(visualUpdates.stream().map(StarLifterVisualPacket.Update::controller).toList(),
                visualBatches.stream().flatMap(packet -> packet.updates().stream())
                        .map(StarLifterVisualPacket.Update::controller).toList());

        var inbox = new StarLifterSnapshotInbox();
        var events = new ArrayList<String>();
        Consumer<StarLifterSyncPacket> publish = packet -> {
            StarLifterWorld.acceptSnapshot(packet, 140);
            events.add(packet.fullSnapshot() ? "snapshot" : "remove");
        };
        try {
            inbox.accept(batches.getFirst(), publish);
            inbox.accept(roundTrip(StarLifterSyncPacket.remove(dimension, sites.getLast().name())), publish);
            inbox.afterSnapshot(dimension, () -> events.add("visual"));
            for (var packet : batches.subList(1, batches.size())) {
                assertTrue(events.isEmpty());
                inbox.accept(packet, publish);
            }
            assertEquals(List.of("snapshot", "remove", "visual"), events);
            var empty = new ArrayList<StarLifterSyncPacket>();
            StarLifterSyncPacket.sendFull(dimension, List.of(), packet -> empty.add(roundTrip(packet)));
            assertEquals(1, empty.size());
            inbox.accept(empty.getFirst(), packet -> {
                var previous = StarLifterWorld.acceptSnapshot(packet, 141);
                assertEquals(sites.subList(0, sites.size() - 1).stream().map(StarLifterInstallation::name).toList(),
                        previous.stream().map(StarLifterInstallation::name).toList());
                assertTrue(previous.stream().allMatch(site -> site.materials().target(0) == 1));
            });
            assertTrue(StarLifterWorld.acceptSnapshot(empty.getFirst(), 142).isEmpty());
        } finally {
            StarLifterWorld.clearClient();
        }
    }

    private static StarLifterSyncPacket roundTrip(StarLifterSyncPacket packet) {
        return roundTrip(packet, new ArrayList<>());
    }

    private static StarLifterSyncPacket roundTrip(StarLifterSyncPacket packet, List<Integer> sizes) {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            packet.encode(buffer);
            assertTrue(buffer.readableBytes() <= 256 * 1024);
            sizes.add(buffer.readableBytes());
            var decoded = new StarLifterSyncPacket(buffer);
            assertEquals(0, buffer.readableBytes());
            return decoded;
        } finally {
            buffer.release();
        }
    }
}
