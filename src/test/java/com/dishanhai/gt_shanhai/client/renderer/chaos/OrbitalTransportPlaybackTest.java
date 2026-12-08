package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalInstallationEffects.Transport;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity.VisualState;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalDrives;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class OrbitalTransportPlaybackTest {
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
        var finished = completion(8, 1, 3, true, 100);
        var idle = completion(8, 0, 3, true, 0);
        assertEquals(0, transport(effects, first, 18, false).reply());
        var returned = transport(effects, finished, 20, false); // old phase 1 s, entirely outside the return window
        assertTrue(returned.reply() > 0 && returned.dispatch() == 0);
        var finishing = transport(effects, idle, 27, false);
        assertTrue(finishing.reply() > 0 && finishing.load() == 0);
        assertEquals(1, Integer.bitCount(finishing.selectedClusters()));
        assertEquals(0, transport(effects, idle, 40, false).reply());
        assertEquals(0, transport(effects, finished, 41, false).reply());
        assertEquals(0, transport(effects, completion(8, 1, 2, true, 100), 42, false).reply());
        assertTrue(transport(effects, completion(8, 1, 4, true, 100), 43, false).reply() > 0);
        assertEquals(0, transport(effects, completion(8, 1, 4, true, 100), 52, false).feedback());
    }

    @Test
    void shutdownOrReducedMotionConsumesTheVisibleCompletionWithoutReplay() {
        var effects = new OrbitalEffectState();
        var completed = completion(8, 1, 7, true, 100);
        var nextCompleted = completion(24, 1, 8, true, 100);
        assertTrue(transport(effects, completed, 24, false).reply() > 0);
        assertEquals(0, transport(effects, completion(25, 0, 7, false, 0), 25, false).reply());
        assertEquals(0, transport(effects, completed, 26, false).reply());
        assertEquals(.28, transport(effects, nextCompleted, 27, true).reply());
        assertEquals(.28, transport(effects, nextCompleted, 30, true).reply());
        assertEquals(0, transport(effects, nextCompleted, 31, false).reply());
        assertTrue(transport(effects, completion(24, 1, 9, true, 100), 32, false).reply() > 0);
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
        var idle = receipt(true, 0, 0, 0);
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
        assertEquals(0f, Transport.at(receipt(false, 0, 0, -1), 0, 1.68).heartbeat());
        assertEquals(0f, Transport.at(receipt("high", true, true, true, 8, 0, 0, 7, 0, -1), 0, 1.68).heartbeat());
    }

    private static VisualState receipt(boolean computing, int load, int throughput, int clusters) {
        return receipt("stable", true, true, computing, 8, load, load > 0 ? 1 : 0, 7, throughput, clusters);
    }

    private static VisualState completion(long since, int throughput, long count, boolean powered, int load) {
        return new VisualState(BlockPos.ZERO, 17L, powered ? "stable" : "shutdown", true, powered ? 8 : 0, load,
                32, 0, since, 0, -1, 63, 255, 0xffffff, -1, 0x55, 0, 7, throughput,
                powered, powered, false, true, null, OrbitalDrives.legacy(since, powered, powered ? 8 : 0, load),
                0xffffff, count);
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
