package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalInstallationEffects.Transport;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalComputation;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity.VisualState;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalDrives;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalOrientation;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class OrbitalTransportPlaybackTest {
    @Test
    void packedLightUsesMinecraftRgbaBytesAndClampsOpacity() {
        var bytes = ByteBuffer.allocate(4).order(ByteOrder.nativeOrder());
        bytes.putInt(OrbitalInstallationEffects.packedColor(0x78d4ff, .5f));
        assertEquals(0x78, Byte.toUnsignedInt(bytes.get(0)));
        assertEquals(0xd4, Byte.toUnsignedInt(bytes.get(1)));
        assertEquals(0xff, Byte.toUnsignedInt(bytes.get(2)));
        assertEquals(127, Byte.toUnsignedInt(bytes.get(3)));
        assertEquals(0, bytes.putInt(0, OrbitalInstallationEffects.packedColor(0, -.1f)).get(3));
        assertEquals(255, Byte.toUnsignedInt(bytes.putInt(0, OrbitalInstallationEffects.packedColor(0, 1.1f)).get(3)));
    }

    @Test
    void mixedVerticesKeepTheirOrderAcrossAFullBufferAndLeaveNoTailInTheNextBatch() {
        int blue = OrbitalInstallationEffects.packedColor(0x78d4ff, .5f);
        // 127 triangles put the boundary between the two triangles of the panel face.
        int leading = 127 * 3;
        var data = OrbitalInstallationEffects.buildGeometry(() -> {
            for (int i = 0; i < leading; i++) OrbitalInstallationEffects.vertex(i, 2, -3, blue);
            OrbitalInstallationEffects.face(Vec3.ZERO, new Vec3(0, 0, 1), .5, .5, 0xff9629, 1);
        });
        assertNotNull(data);
        try {
            assertEquals(leading + 6, data.drawState().vertexCount());
            var vertices = data.vertexBuffer().order(ByteOrder.nativeOrder());
            for (int i = 0; i < leading; i++) {
                assertEquals((float) i, vertices.getFloat(i * 16));
                assertEquals(blue, vertices.getInt(i * 16 + 12));
            }
            for (int i = leading; i < leading + 6; i++) {
                assertEquals(OrbitalInstallationEffects.packedColor(0xff9629, 1), vertices.getInt(i * 16 + 12));
            }
        } finally {
            data.release();
        }
        assertNull(OrbitalInstallationEffects.buildGeometry(() -> {}));
    }

    @Test
    void dispatchAndExecutionHaveDistinctWindowsWithoutCompletion() {
        var receipt = receipt(true, 100, 0, -1);
        var dispatch = Transport.at(receipt, 0, 1.1);
        var execute = Transport.at(receipt, 0, 3.6);
        assertTrue(dispatch.dispatch() > .9 && dispatch.execution() == 0 && dispatch.reply() == 0);
        assertTrue(execute.execution() > .9 && execute.dispatch() == 0 && execute.reply() == 0);
    }

    @Test
    void completionNotInTheOldReturnWindowStillShowsOnceInSequence() {
        var effects = new OrbitalEffectState();
        var first = completion(8, 0, 2, true, 0);
        var finished = completion(20, 1, 3, true, 100);
        var idle = completion(27, 0, 3, true, 0);
        assertEquals(0, transport(effects, first, 18, false).reply());
        var returned = transport(effects, finished, 20, false); // old phase 1 s, entirely outside the return window
        assertTrue(returned.reply() > 0 && returned.dispatch() == 0);
        var finishing = transport(effects, idle, 27, false);
        assertTrue(finishing.reply() > 0 && finishing.load() == 0);
        assertEquals(1, Integer.bitCount(finishing.selectedClusters()));
        assertEquals(0, transport(effects, idle, 40, false).reply());
        assertEquals(0, transport(effects, finished, 41, false).reply());
        assertEquals(0, transport(effects, completion(8, 1, 2, true, 100), 42, false).reply());
        assertTrue(transport(effects, completion(40, 1, 4, true, 100), 43, false).reply() > 0);
        assertEquals(0, transport(effects, completion(40, 1, 4, true, 100), 52, false).feedback());
    }

    @Test
    void arrivalAndGapsNeverReplayAnOldSettlement() {
        var effects = new OrbitalEffectState();
        var initial = completion(100, 1, 9, true, 100);
        assertEquals(0, transport(effects, initial, 102, false).reply());
        assertEquals(0, transport(effects, initial, 115, false).reply());
        assertEquals(0, transport(effects, completion(120, 1, 12, true, 100), 120, false).reply());
        assertEquals(0, transport(effects, completion(140, 1, 13, true, 100), 140, false).reply());
        assertEquals(0, transport(effects, completion(140, 1, 14, true, 100), 141, false).reply());
        assertEquals(0, transport(effects, completion(142, 0, 15, true, 100), 142, false).reply());
        assertEquals(0, transport(effects, completion(143, 1, 16, true, 100), 200, false).reply());
        assertTrue(transport(effects, completion(200, 1, 17, true, 100), 201, false).reply() > 0);
    }

    @Test
    void delayedSamplesCloseFromObservationAndAnExpiredSampleCannotKeepTheStrokeAlive() {
        var effects = new OrbitalEffectState();
        var initial = completion(100, 1, 7, true, 100);
        var next = completion(120, 1, 8, true, 100);
        effects.update(initial, 133, false);
        assertEquals(0, effects.convergence());
        effects.update(next, 137, false);
        assertEquals(1, effects.work());
        assertEquals(0, effects.convergence());
        effects.update(next, 142, false);
        assertEquals(.5, effects.convergence(), 1e-6);
        effects.update(next, 147, false);
        assertEquals(1, effects.convergence(), 1e-6);
        effects.update(next, 157, false);
        assertEquals(0, effects.convergence(), 1e-6);
        effects.update(next, 161, false);
        assertEquals(0, effects.work());
    }

    @Test
    void partialWorkRemainsVisibleUnderProtectionAndReducedMotionIsStatic() {
        var effects = new OrbitalEffectState();
        var partial = new VisualState(BlockPos.ZERO, 17L, "protected", true, 8, 34,
                30, 1, 20, 0, -1, 63, 255, 0xffffff, -1, 1, 1, 7, 0,
                true, true, true, true, null, OrbitalDrives.legacy(20, true, 8, 34),
                0xffffff, 0, 22, 0, true, true, 20);
        effects.update(partial, 20, false);
        assertEquals(22 / 64f, effects.work());
        assertEquals(1, effects.convergence());
        assertTrue(effects.get(OrbitalEffectState.Layer.ALERT) > 0);
        assertTrue(effects.get(OrbitalEffectState.Layer.DATA) > 0);
        assertTrue(effects.get(OrbitalEffectState.Layer.MATTER) > 0);
        assertEquals(0, effects.completion().strength());
        effects.update(receipt("protected", true, false, false, 8, 0, 1, 7, 0, -1), 21, false);
        assertEquals(0, effects.work());
        assertEquals(0, effects.convergence());
        assertEquals(0, effects.get(OrbitalEffectState.Layer.MATTER));
        var full = completion(22, 1, 1, true, 100);
        effects.update(full, 22, false, true);
        assertEquals(1, effects.convergence());
        effects.update(full, 30, false, true);
        assertEquals(1, effects.convergence());
        assertEquals(0, effects.completion().feedback());
    }

    @Test
    void inactiveOrMissingSamplesCannotExtendMaterialFlowOrAReplyAcrossAVisibilityGap() {
        var effects = new OrbitalEffectState();
        effects.update(receipt(true, 100, 1, -1), 98, false);
        assertEquals(0, effects.work());
        assertEquals(0, effects.get(OrbitalEffectState.Layer.MATTER));
        effects.update(completion(100, 0, 1, true, 100), 100, false);
        var finished = completion(101, 1, 2, true, 100);
        assertTrue(transport(effects, finished, 101, false).reply() > 0);
        assertEquals(0, transport(effects, finished, 112, false).reply());
        var material = new VisualState(BlockPos.ZERO, 17L, "limit", true, 8, 100,
                72, 1, 100, 0, -1, 63, 255, 0xffffff, -1, 1, 1, 7, 1,
                true, true, true, true, null, OrbitalDrives.legacy(100, true, 8, 100),
                0xffffff, 3, 64, 0, false, false, 120);
        effects.update(material, 119, false);
        assertEquals(0, effects.work());
        effects.update(material, 160, false);
        assertTrue(effects.get(OrbitalEffectState.Layer.MATTER) > 0);
        effects.update(material, 161, false);
        assertEquals(0, effects.get(OrbitalEffectState.Layer.MATTER));
    }

    @Test
    void localEchoPeaksOnceAndIsRateLimitedSeparatelyFromReturnPackets() {
        var effects = new OrbitalEffectState();
        effects.update(completion(18, 0, 0, true, 0), 18, false);
        for (int i = 1; i <= 3; i++) {
            var next = completion(20 * i, 1, i, true, 100);
            effects.update(next, 20 * i, false);
            assertTrue(effects.completion().strength() > 0);
            assertEquals(0, effects.completion().feedback());
            effects.update(next, 20 * i + 2.4, false);
            assertEquals(0, effects.completion().feedback());
            effects.update(next, 20 * i + 10, false);
            assertEquals(1, effects.convergence());
            assertEquals(i == 2 ? 0 : 1, effects.completion().feedback(), 1e-6);
            effects.update(next, 20 * i + 15, false);
            assertEquals(0, effects.completion().feedback());
            effects.update(next, 20 * i + 17, false);
        }
    }

    @Test
    void localFrameIsSharedBetweenPassesAndReversesEveryArchiveRotation() {
        var origin = new BlockPos(-131, 70, 27);
        var offset = new BlockPos(1, 32, 9);
        for (var orientation : OrbitalOrientation.values()) {
            var site = new OrbitalRenderer.Site(origin, 0, orientation);
            Vec3 fault = Vec3.atCenterOf(orientation.world(origin, offset));
            var eye = fault.add(orientation.rotate(new Vec3(.4, 0, -2.5)));
            var view = new OrbitalRenderer.View(site, eye, new Frustum(new Matrix4f(), new Matrix4f()), 450, 0);
            assertEquals(Vec3.atLowerCornerOf(offset), site.local(fault));
            assertEquals(1.4, view.localEye().x, 1e-6);
            assertEquals(6.5, view.localEye().z, 1e-6);
            assertSame(view.localEye(), view.withFloor(4).localEye());
        }
    }

    @Test
    void shutdownOrReducedMotionConsumesTheVisibleCompletionWithoutReplay() {
        var effects = new OrbitalEffectState();
        var completed = completion(20, 1, 7, true, 100);
        var nextCompleted = completion(27, 1, 8, true, 100);
        assertEquals(0, transport(effects, completion(18, 0, 6, true, 0), 23, false).reply());
        assertTrue(transport(effects, completed, 24, false).reply() > 0);
        assertEquals(0, transport(effects, completion(25, 0, 7, false, 0), 25, false).reply());
        assertEquals(0, transport(effects, completed, 26, false).reply());
        assertEquals(.28, transport(effects, nextCompleted, 27, true).reply());
        assertEquals(.28, transport(effects, nextCompleted, 30, true).reply());
        assertEquals(0, transport(effects, nextCompleted, 31, false).reply());
        assertTrue(transport(effects, completion(32, 1, 9, true, 100), 32, false).reply() > 0);
    }

    @Test
    void visualConcurrencyIsBoundedByQualityAndLoad() {
        int available = 0xabc526e9;
        var full = receipt(true, 100, 1, available);
        int near = Transport.at(full, 0, 12).selectedClusters();
        int far = Transport.at(full, 4, 12).selectedClusters();
        assertEquals(4, Integer.bitCount(near));
        assertEquals(1, Integer.bitCount(far));
        assertEquals(0, near & ~available);
        assertEquals(0, far & ~near);
        assertEquals(near, Transport.at(full, 0, 15.9).selectedClusters());
        assertEquals(1, Integer.bitCount(Transport.at(receipt(true, 25, 0, available), 0, 12).selectedClusters()));
    }

    @Test
    void rotatingClustersFadeToZeroBeforeTheirMaskChanges() {
        var active = receipt(true, 100, 1, -1);
        var before = Transport.at(active, 0, 7.999);
        var boundary = Transport.at(active, 0, 8);
        var after = Transport.at(active, 0, 8.001);
        assertNotEquals(before.selectedClusters(), after.selectedClusters());
        assertEquals(after.selectedClusters(), boundary.selectedClusters());
        int leaving = Integer.numberOfTrailingZeros(before.selectedClusters() & ~after.selectedClusters());
        int entering = Integer.numberOfTrailingZeros(after.selectedClusters() & ~before.selectedClusters());
        assertEquals(1f, Transport.at(active, 0, 7.6).opacityForCluster(leaving));
        assertEquals(1f, Transport.at(active, 0, 8.4).opacityForCluster(entering));
        assertTrue(before.opacityForCluster(leaving) > 0 && before.opacityForCluster(leaving) < .001f);
        assertTrue(after.opacityForCluster(entering) > 0 && after.opacityForCluster(entering) < .001f);
        assertEquals(0f, after.opacityForCluster(leaving));
        assertEquals(0f, boundary.opacityForCluster(entering));
        assertEquals(1f, Transport.at(active, 0, 0).clusterOpacity());
    }

    @Test
    void stableIdleHasAQuietHeartbeatWithNoTransportPhases() {
        var ledger = new OrbitalComputation();
        ledger.toggle(0);
        for (int tick = 0; tick <= 520; tick += OrbitalComputation.WINDOW_TICKS) {
            ledger.advance(tick, true, true, false, 64, 17, 6, 12, 4);
        }
        assertEquals(OrbitalComputation.State.STABLE, ledger.getState());
        assertTrue(ledger.getEnergized());
        assertFalse(ledger.getComputing());
        var idle = receipt(ledger.getComputing(), ledger.getLoad(), ledger.getThroughput(), 0);
        var peak = Transport.at(idle, 0, 1.68);
        var trough = Transport.at(idle, 0, 4);
        var still = Transport.at(idle, 0, 0);
        assertTrue(peak.heartbeat() > still.heartbeat() && still.heartbeat() > trough.heartbeat());
        assertTrue(trough.heartbeat() > 0);
        assertEquals(0, peak.selectedClusters());
        assertEquals(0f, peak.clusterOpacity());
        assertEquals(0d, peak.dispatch());
        assertEquals(0d, peak.execution());
        assertEquals(0d, peak.reply());
        assertEquals(0d, peak.feedback());
    }

    @Test
    void coarsestFlowStillShowsOnlyNearbyVisibleHeartbeatTerminals() {
        var site = new OrbitalRenderer.Site(BlockPos.ZERO, 0);
        var frustum = new Frustum(new Matrix4f(), new Matrix4f());
        frustum.prepare(site.origin.x, site.origin.y, site.origin.z);
        var near = new OrbitalRenderer.View(site, site.origin, frustum, 450, 4, 416);
        var bounds = new AABB(-.3, -.3, -.3, .3, .3, .3);
        assertTrue(OrbitalInstallationEffects.heartbeatVisible(near, bounds, Vec3.ZERO));
        assertFalse(OrbitalInstallationEffects.heartbeatVisible(near, bounds, new Vec3(65, 0, 0)));
    }

    @Test
    void heartbeatRequiresAnAvailableDataRingAndQuiescentPoweredReceipt() {
        assertEquals(0f, Transport.at(receipt(true, 100, 1, -1), 0, 1.68).heartbeat());
        assertEquals(0f, Transport.at(receipt(true, 0, 1, -1), 0, 1.68).heartbeat());
        assertEquals(0f, Transport.at(receipt("stable", true, true, true, 8, 0, 1, 7, 0, -1), 0, 1.68).heartbeat());
        assertEquals(0f, Transport.at(receipt("stable", true, true, true, 8, 0, 0, 5, 0, -1), 0, 1.68).heartbeat());
        assertEquals(0f, Transport.at(receipt("stable", true, true, true, 5, 0, 0, 7, 0, -1), 0, 1.68).heartbeat());
        assertEquals(0f, Transport.at(receipt("stable", true, false, true, 8, 0, 0, 7, 0, -1), 0, 1.68).heartbeat());
        assertEquals(0f, Transport.at(receipt(false, 100, 0, -1), 0, 1.68).dispatch());
        assertEquals(0f, Transport.at(receipt("stable", false, true, false, 8, 0, 0, 7, 0, -1), 0, 1.68).heartbeat());
        assertEquals(0f, Transport.at(receipt("stable", true, true, false, 8, 0, 1, 7, 0, -1), 0, 1.68).heartbeat());
        assertEquals(0f, Transport.at(receipt("stable", true, true, false, 8, 0, 0, 5, 0, -1), 0, 1.68).heartbeat());
        assertEquals(0f, Transport.at(receipt("high", true, true, true, 8, 0, 0, 7, 0, -1), 0, 1.68).heartbeat());
    }

    private static VisualState receipt(boolean computing, int load, int throughput, int clusters) {
        return receipt("stable", true, true, computing, 8, load, load > 0 ? 1 : 0, 7, throughput, clusters);
    }

    private static VisualState completion(long since, int throughput, long count, boolean powered, int load) {
        return new VisualState(BlockPos.ZERO, 17L, powered ? "stable" : "shutdown", true, powered ? 8 : 0, load,
                32, 0, since, 0, -1, 63, 255, 0xffffff, -1, 0x55, 0, 7, throughput,
                powered, powered && load > 0, false, true, null, OrbitalDrives.legacy(since, powered, powered ? 8 : 0, load),
                0xffffff, count, load * OrbitalComputation.BRANCHES / 100, 0, false, false, load > 0 ? since : -1);
    }

    private static Transport transport(OrbitalEffectState effects, VisualState receipt, int tick, boolean reduced) {
        effects.update(receipt, tick, false, reduced);
        return Transport.at(receipt, 0, effects.seconds(reduced), effects.completion());
    }

    private static VisualState receipt(String state, boolean formed, boolean energized, boolean computing, int stage,
                                       int load, int pending, int rings, int throughput, int clusters) {
        return new VisualState(BlockPos.ZERO, 17L, state, formed, stage, load,
                32, pending, 0, 0, -1, 63, 255, 0xffffff, clusters,
                0x55, pending > 0 ? 1 : 0, rings, throughput, energized, computing, pending > 0, true,
                null, null, 0xffffff);
    }
}
