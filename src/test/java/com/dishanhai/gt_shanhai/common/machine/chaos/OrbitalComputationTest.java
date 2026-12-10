// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.dishanhai.gt_shanhai.network.OrbitalVisualPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class OrbitalComputationTest {
    @Test
    void materialPlaybackUsesBlueprintCellsAtUnalignedOrigins() {
        var origin = new BlockPos(-49, 137, 87);
        var controller = origin.offset(0, 38, 0);
        var duct = origin.offset(-128, -9, 0);
        assertTrue(OrbitalMaterialLayout.contains(origin, controller, ChaosDeviceBlock.Device.CONTROLLER));
        assertFalse(OrbitalMaterialLayout.contains(origin, origin.offset(31, 7, 3), ChaosDeviceBlock.Device.CONTROLLER));
        assertTrue(OrbitalMaterialLayout.contains(origin, duct, ChaosDeviceBlock.Device.MATTER_DUCT));
        assertFalse(OrbitalMaterialLayout.contains(origin, controller.above(), ChaosDeviceBlock.Device.CONTROLLER));
        assertFalse(OrbitalMaterialLayout.contains(origin, duct, ChaosDeviceBlock.Device.DATA_BUS));
        var sections = new HashSet<Long>();
        OrbitalMaterialLayout.forEachSection(origin, section -> assertTrue(sections.add(section)));
        assertTrue(sections.contains(SectionPos.of(controller).asLong()));
        assertTrue(sections.contains(SectionPos.of(duct).asLong()));
    }

    @Test
    void dysonTransferDebitsSourceAndInterlocksWithoutAReceiver() {
        int all = OrbitalDysonNetwork.SHELL_MASK;
        var orbit = new OrbitalComputation();
        orbit.toggle(0);
        for (int tick = 0; tick <= 720; tick += 20) {
            orbit.advance(tick, true, true, false, 64, 123, 6, 12, 4, false, all);
        }
        assertEquals(all, orbit.getDysonActiveMask());
        assertEquals(24, orbit.getDysonQuanta());
        assertEquals(2, orbit.getDysonSpent());
        assertEquals(8, orbit.getExtracted());
        assertTrue(orbit.offer(0));
        int redundant = all & ~(1 << 8);
        orbit.advance(740, true, true, false, 64, 123, 6, 12, 4, false, redundant);
        assertEquals(redundant, orbit.getDysonActiveMask());
        assertEquals(24, orbit.getDysonQuanta());
        assertEquals(12, orbit.getExtracted());
        assertEquals(24, java.util.stream.IntStream.range(0,24)
                .map(shell -> OrbitalDysonNetwork.quanta(redundant,shell)).sum());
        int disconnected = all & ~0x010101;
        orbit.advance(760, true, true, false, 64, 123, 6, 12, 4, false, disconnected);
        assertEquals(OrbitalComputation.State.PROTECTED, orbit.getState());
        assertEquals(0, orbit.getDysonQuanta());
        assertEquals(0, orbit.getDysonSpent());
        assertEquals(6, orbit.getExtracted());
        orbit.advance(780, true, true, false, 64, 123, 6, 1, 4, false, all);
        assertEquals(OrbitalComputation.State.PROTECTED, orbit.getState());
        assertEquals(all, orbit.getDysonRouteMask());
        assertEquals(0, orbit.getDysonActiveMask());
        orbit.advance(800, true, true, false, 64, 123, 6, 12, 4, false, all);
        assertEquals(24, orbit.getDysonQuanta());
        orbit.toggle(805);
        assertEquals(0, orbit.getDysonQuanta());
        assertEquals(0, orbit.getDysonSpent());
    }

    @Test
    void workWaitsForCertificationSynchronizationAndLoadedChunks() {
        var clock = new Clock();
        var site = clock.site;
        site.toggle(0);
        assertTrue(site.offer(4));
        assertFalse(clock.advance(false, true, false, 6, 12));
        assertEquals(OrbitalComputation.State.UNFORMED, site.getState());
        clock.commission();
        assertTrue(clock.tick());
        int checkpoint = site.getCursor();
        assertEquals(4, checkpoint);
        assertEquals(1 << 4, site.getCaptureWorkingMask());
        assertFalse(clock.advance(true, false, false, 6, 12));
        assertEquals(OrbitalComputation.State.LOCAL_OFFLINE, site.getState());
        assertEquals(checkpoint, site.getCursor());
        assertEquals(0, site.getCaptureWorkingMask());
        assertFalse(clock.tick());
        assertEquals(checkpoint + 4, site.getCursor());
        assertEquals(OrbitalComputation.State.STABLE, site.getState());
    }

    @Test
    void savingMidSampleProducesTheSameReceiptAndOnlyOneFirstLaunch() {
        var original = new Clock();
        original.site.toggle(0);
        assertTrue(original.site.offer(2));
        original.commission();
        assertTrue(original.tick());
        for (int i = 0; i < 6; i++) original.tick();
        var restored = new Clock();
        restored.site.read(original.site.save());
        restored.now = original.now;
        assertEquals(original.site.getCursor(), restored.site.getCursor());
        while (original.site.getCompleted() == 0) {
            assertFalse(original.tick());
            assertFalse(restored.tick());
            assertEquals(original.site.getCaptureWorkingMask(), restored.site.getCaptureWorkingMask());
        }
        assertEquals(1, restored.site.getCompleted());
        assertEquals(original.site.getLastPaths(), restored.site.getLastPaths());
        assertEquals(0, restored.site.getPending());
    }

    @Test
    void rereadAndShutdownClearTheLastSampleWithoutChangingTheLedger() {
        var clock = new Clock();
        var site = clock.site;
        site.toggle(0);
        assertTrue(site.offer(2));
        assertTrue(site.offer(4));
        clock.commission();
        assertTrue(clock.tick());
        for (int i = 0; site.getCompleted() == 0 && i < OrbitalComputation.BRANCHES; i++) clock.tick();
        assertEquals(1, site.getCompleted());
        assertEquals(1, site.getThroughput());
        assertTrue(site.getLoad() > 0);
        assertTrue(site.getExtracted() > 0);
        assertTrue(site.getEnergized());

        var ledger = site.save();
        site.read(ledger);
        assertEquals(ledger, site.save());
        assertEquals(-1L, site.getStageSince());
        assertEquals(-1L, site.getStartupSince());
        assertNoSample(site);

        clock.tick();
        assertTrue(site.getComputing());
        assertTrue(site.getEnergized());
        int cursor = site.getCursor();
        site.toggle(clock.now);
        assertEquals(OrbitalComputation.State.SHUTDOWN, site.getState());
        assertNoSample(site);
        assertEquals(cursor, site.getCursor());
        assertEquals(1, site.getCompleted());
        assertEquals(1 << 4, site.getCaptureQueuedMask());
    }

    private static void assertNoSample(OrbitalComputation site) {
        assertFalse(site.getComputing());
        assertFalse(site.getEnergized());
        assertEquals(0, site.getLoad());
        assertEquals(0, site.getThroughput());
        assertEquals(0, site.getExtracted());
        assertEquals(0, site.getCaptureWorkingMask());
    }

    @Test
    void protectionLimitsWorkAndFeedBufferIsBounded() {
        var clock = new Clock();
        var site = clock.site;
        for (int i = 0; i < 64; i++) assertTrue(site.offer(0));
        assertFalse(site.offer(2));
        site.toggle(0);
        clock.commission();
        assertFalse(clock.advance(true, true, false, 6, 2));
        assertEquals(OrbitalComputation.State.PROTECTED, site.getState());
        assertEquals(6, site.getCursor());
        assertEquals(0, site.getCompleted());
        assertTrue(site.getComputing(), "protection can throttle without stopping active work");
        assertEquals(6, site.getBranchesProcessed());
        assertEquals(1, site.getCaptureWorkingMask());
        assertFalse(clock.advance(true, true, true, 6, 12));
        assertFalse(site.getComputing());
        assertEquals(0, site.getCaptureWorkingMask());
        assertEquals(OrbitalComputation.State.FAULT, site.getState());
        assertEquals(6, site.getCursor());
        assertEquals(0, site.getExtracted());
    }

    @Test
    void receiptSeparatesActualPortFromQueuedPortsAndIncludesCompletionSample() {
        var clock = new Clock();
        var site = clock.site;
        site.toggle(0);
        assertTrue(site.offer(0));
        assertTrue(site.offer(4));
        clock.commission();
        assertTrue(clock.tick());
        assertEquals(1, site.getCaptureWorkingMask());
        assertEquals(1 | 1 << 4, site.getCaptureQueuedMask());
        while (site.getCompleted() == 0) clock.tick();
        assertEquals(1, site.getThroughput());
        assertEquals(1, site.getCaptureWorkingMask());
        assertEquals(1 << 4, site.getCaptureQueuedMask());
        while (site.getPending() > 0) clock.tick();
        assertEquals(1 << 4, site.getCaptureWorkingMask());
        assertEquals(0, site.getCaptureQueuedMask());
        var saved = new OrbitalComputation();
        saved.read(site.save());
        assertFalse(saved.getComputing(), "transient activity must not be replayed from disk");
        assertEquals(0, saved.getCaptureWorkingMask());
        assertEquals(site.getCompleted(), saved.getCompleted());
        clock.tick();
        assertTrue(site.getOperational());
        assertFalse(site.getComputing());
        assertEquals(0, site.getCaptureWorkingMask());
    }

    @Test
    void dysonOperationSamplesAreStaggeredAndKeepOneSecondCadence() {
        var a = new BlockPos(5120, 128, 4096);
        int phaseA = OrbitalDysonNetwork.samplePhase(a);
        var b = java.util.stream.IntStream.range(1, 17).mapToObj(i -> a.offset(i * 512, 0, 0))
                .filter(origin -> OrbitalDysonNetwork.samplePhase(origin) != phaseA).findFirst().orElseThrow();
        int phaseB = OrbitalDysonNetwork.samplePhase(b);
        var datesA = java.util.stream.IntStream.range(1000, 1080).filter(t -> OrbitalDysonNetwork.samplesAt(t, phaseA)).toArray();
        var datesB = java.util.stream.IntStream.range(1000, 1080).filter(t -> OrbitalDysonNetwork.samplesAt(t, phaseB)).toArray();
        assertEquals(4, datesA.length);
        assertEquals(4, datesB.length);
        for (int i = 1; i < 4; i++) {
            assertEquals(20, datesA[i] - datesA[i - 1]);
            assertEquals(20, datesB[i] - datesB[i - 1]);
        }
        assertTrue(java.util.Arrays.stream(datesA).noneMatch(t -> OrbitalDysonNetwork.samplesAt(t, phaseB)));
    }

    @Test
    void commissioningWaitsForRealExtractionAndDoesNotRepeatOnChunkReload() {
        var clock = new Clock();
        var site = clock.site;
        site.toggle(0);
        for (int i = 0; i < 10; i++) assertFalse(clock.advance(true, true, false, 0, 12));
        assertEquals(3, site.getStep());
        assertEquals(OrbitalComputation.State.PROTECTED, site.getState());
        assertFalse(site.getEnergized());
        assertEquals(0, site.getExtracted());
        long blockedSince = site.getStateSince();
        assertFalse(clock.advance(true, true, false, 0, 12));
        assertEquals(blockedSince, site.getStateSince());
        assertFalse(clock.tick());
        assertEquals(OrbitalComputation.State.EXTRACTION, site.getState());
        assertTrue(site.getEnergized());
        assertEquals(6, site.getExtracted());
        int checkpoint = site.getStep();
        long before = site.getStageSince();
        assertFalse(clock.advance(true, false, false, 6, 12));
        clock.now += 100;
        assertFalse(clock.tick());
        assertEquals(checkpoint, site.getStep());
        assertTrue(site.getStageSince() > before);
        assertNotEquals(OrbitalComputation.State.INITIALIZING, site.getState());
    }

    @Test
    void legacySampleWithoutReceiptHasNoInventedCaptureSector() {
        var tag = new CompoundTag();
        tag.putBoolean("enabled", true);
        tag.putBoolean("initialized", true);
        tag.putInt("pending", 1);
        var clock = new Clock();
        clock.site.read(tag);
        assertFalse(clock.tick());
        assertEquals(1, clock.site.getPending());
        assertEquals(0, clock.site.getCaptureWorkingMask());
        assertEquals(4, clock.site.getCursor());
        clock.site.toggle(clock.now);
        assertEquals(OrbitalComputation.State.SHUTDOWN, clock.site.getState());
        assertFalse(clock.tick());
        assertFalse(clock.tick());
        assertEquals(OrbitalComputation.State.DORMANT, clock.site.getState());
    }

    @Test
    void visualPacketPreservesDimensionSignedMasksAndServerClock() {
        var tag = new CompoundTag();
        var origin = new BlockPos(-49, 137, 87);
        var fault = origin.offset(30, 0, 0);
        long start = Integer.MAX_VALUE + 200L;
        tag.putLong("origin", origin.asLong());
        tag.putLong("seed", Long.MIN_VALUE);
        tag.putString("state", "fault");
        tag.putLong("faultPos", fault.asLong());
        tag.putLong("stateSince", start);
        tag.putLong("stageSince", -1);
        tag.putInt("clusterMask", 1 << 31);
        tag.putBoolean("certifiedBefore", true);
        var source = new OrbitalVisualPacket(new ResourceLocation("minecraft", "the_end"), List.of(tag));
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            source.encode(buffer);
            var received = new OrbitalVisualPacket(buffer);
            assertEquals(source, received);
            var state = OrbitalControllerBlockEntity.VisualState.read(received.sites().getFirst());
            assertEquals(origin, state.origin());
            assertEquals(fault, state.faultPos());
            assertEquals(start, state.stateSince());
            assertEquals(-1, state.stageSince());
            assertEquals(Long.MIN_VALUE, state.seed());
            assertEquals(1 << 31, state.clusterMask());
            assertTrue(state.certifiedBefore());
            assertEquals(0, state.branchesProcessed());
            assertEquals(0, state.captureQueuedMask());
            assertFalse(state.formed());
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void partialPowerReceiptKeepsWarningAndActualWorkSeparate() {
        var tag = new CompoundTag();
        tag.putString("state", "protected");
        tag.putBoolean("computing", true);
        tag.putInt("branchesProcessed", 3);
        tag.putInt("captureWorkingMask", 1 << 2);
        tag.putInt("captureQueuedMask", 1 << 4);
        var state = OrbitalControllerBlockEntity.VisualState.read(tag);
        assertEquals("protected", state.state());
        assertTrue(state.computing());
        assertTrue(state.operational());
        assertEquals(3, state.branchesProcessed());
        assertEquals(1 << 2, state.captureWorkingMask());
        assertEquals(1 << 4, state.captureQueuedMask());
    }

    private static final class Clock {
        final OrbitalComputation site = new OrbitalComputation();
        long now = -20;

        void commission() {
            for (int i = 0; i < 25; i++) assertFalse(tick());
            assertEquals(OrbitalComputation.State.CLUSTER_SYNC, site.getState());
        }

        boolean tick() { return advance(true, true, false, 6, 12); }

        boolean advance(boolean formed, boolean loaded, boolean fault, int extractors, int perExtractor) {
            now += 20;
            return site.advance(now, formed, loaded, fault, 64, 37, extractors, perExtractor, 4);
        }
    }
}
