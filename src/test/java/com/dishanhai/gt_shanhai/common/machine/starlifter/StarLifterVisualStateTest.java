package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.network.StarLifterSyncPacket;
import com.dishanhai.gt_shanhai.network.StarLifterVisualPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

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
            StarLifterWorld.acceptSnapshot(dimension, List.of(installation));
            double arrival = 175.5;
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
            StarLifterWorld.acceptSnapshot(dimension, List.of(installation));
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
}
