package com.dishanhai.gt_shanhai.common.machine.chaos;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

class OrbitalDispatchTest {
    private static OrbitalComputation restored(int buffer) {
        var tag = new CompoundTag();
        tag.putBoolean("enabled", true);
        tag.putBoolean("initialized", true);
        tag.putString("state", "LIMIT");
        tag.putInt("energy", buffer);
        var site = new OrbitalComputation();
        site.read(tag);
        return site;
    }

    private static CompoundTag sample(OrbitalComputation site, long tick, int axes, int clusters, int unit) {
        site.advanceInstalled(tick, true, true, false, 5740, 37, axes, clusters, unit, 4, false, null);
        var tag = new CompoundTag();
        site.writeDispatch(tag);
        assertEquals(site.getExtracted(), Arrays.stream(tag.getIntArray("extractorDraw")).sum());
        assertEquals(site.getBranchesProcessed(), Arrays.stream(tag.getIntArray("clusterBranches")).sum());
        assertEquals(0, tag.getInt("extractorWorkingMask") & ~axes);
        assertEquals(0, tag.getInt("clusterWorkingMask") & ~clusters);
        return tag;
    }

    @Test void readinessAndStoredEnergyCannotInventWorkOrExtraction() {
        var site = restored(25);
        assertFalse(site.getOperational(), "a restored state label is not a live sample");
        var idle = sample(site, 0, 63, -1, 12);
        assertTrue(site.getOperational());
        assertEquals(0, idle.getInt("clusterWorkingMask"));
        assertEquals(0, idle.getInt("extractorWorkingMask"));
        assertTrue(site.offer(4));
        var paid = sample(site, 20, 63, -1, 12);
        assertEquals(0, paid.getInt("extractorWorkingMask"));
        assertEquals(4, Integer.bitCount(paid.getInt("clusterWorkingMask")));
        assertEquals(5, site.getEnergy());
        var draw = sample(site, 40, 63, -1, 12);
        assertEquals(7, site.getExtracted());
        assertEquals(63, draw.getInt("extractorWorkingMask"));
        assertEquals(0, draw.getInt("clusterWorkingMask") & paid.getInt("clusterWorkingMask"));
        site.toggle(41);
        var stopped = new CompoundTag();
        site.writeDispatch(stopped);
        assertEquals(0, stopped.getInt("clusterWorkingMask"));
        assertEquals(0, stopped.getInt("extractorWorkingMask"));
        assertFalse(site.getEnergized());
        assertNull(site.workWindowSnapshot());
    }

    @Test void sparsePortsAndSignedClusterBitHaveExactPerWindowReceipts() {
        var site = restored(0);
        for (int i=0; i<16; i++) assertTrue(site.offer(0));
        int axes = 0b100010;
        int clusters = 1 << 31 | 4;
        var paid = sample(site, 0, axes, clusters, 6);
        assertEquals(OrbitalComputation.State.PROTECTED, site.getState());
        assertTrue(site.getComputing());
        assertArrayEquals(new int[]{0,6,0,0,0,6}, paid.getIntArray("extractorDraw"));
        assertEquals(clusters, paid.getInt("clusterWorkingMask"));
        assertEquals(2, paid.getIntArray("clusterBranches")[31]);
        assertEquals(2, paid.getIntArray("clusterBranches")[2]);
        assertEquals(6, site.getLoad());
        assertEquals(paid, sample(site, 0, axes, clusters, 16));
        assertEquals(4, site.getCursor());
        var insufficient = sample(site, 20, axes, clusters, 3);
        assertFalse(site.getEnergized());
        assertEquals(6, site.getExtracted());
        assertEquals(0, insufficient.getInt("clusterWorkingMask"));
        assertEquals(0, site.getLoad());
        assertEquals(4, site.getCursor());
    }

    @Test void fullDrawAndTailNeverClaimMoreThanWasDebited() {
        var site = restored(0);
        for (int i=0; i<16; i++) assertTrue(site.offer(6));
        var full = sample(site, 0, 63, -1, 12);
        assertEquals(-1, full.getInt("clusterWorkingMask"));
        assertTrue(Arrays.stream(full.getIntArray("clusterBranches")).allMatch(n -> n == 2));
        assertEquals(100, site.getLoad());
        assertEquals(1, site.getCompleted());
        var checkpoint = site.save();
        checkpoint.putInt("cursor", 63);
        checkpoint.putInt("energy", 8);
        site.read(checkpoint);
        var tail = sample(site, 20, 63, -1, 12);
        assertEquals(1, Integer.bitCount(tail.getInt("extractorWorkingMask")));
        assertEquals(1 << 31, tail.getInt("clusterWorkingMask"));
        assertEquals(2, site.getCompleted());
        assertEquals(1, site.getLoad());
        assertFalse(site.save().contains("clusterBranches"));
    }

    @Test void zeroCapacityAndCorruptStartupCannotAdvanceWork() {
        var site = restored(0);
        site.offer(2);
        sample(site, 0, 63, 0, 12);
        assertEquals(0, site.getCursor());
        assertEquals(OrbitalComputation.State.PROTECTED, site.getState());
        var damaged = site.save();
        damaged.putBoolean("startupComplete", false);
        damaged.putInt("startupStep", 8);
        damaged.putInt("startupTicks", Integer.MAX_VALUE);
        site.read(damaged);
        sample(site, 20, 0, -1, 12);
        assertEquals("commissioning", site.workWindowSnapshot().getString("status"));
        assertFalse(site.getEnergized());
        assertEquals(0, site.getCursor());
    }

    @Test void everyExtractorMaskAndRateConserveEnergyAcrossLayoutsAndQueueSizes() {
        // Rift, complete legacy shell, one surviving path per node, one disconnected node.
        for (Integer routes : Arrays.asList(null, 0xffffff, 0xff, 0x7f)) {
            for (int mask = 0; mask < 64; mask++) {
                for (int rate = 1; rate <= 16; rate++) {
                    for (int queue : new int[]{0, 1, 4, 12, 16, 64}) {
                        var ledger = restored(0);
                        for (int i = 0; i < queue; i++) assertTrue(ledger.offer((i % 4) * 2));
                        ledger.advanceInstalled(620, true, true, false, 5740, 47, mask, -1, rate, 4, false, routes);
                        int ceiling = Integer.bitCount(mask) * rate;
                        int demand = Math.min(64, queue * 4);
                        boolean field = routes == null || routes != 0x7f;
                        int debit = Math.min(ceiling, field ? demand + 8 : 6);
                        int work = Math.max(0, debit - 8);
                        String inputs = "mask=" + mask + " rate=" + rate + " queue=" + queue + " routes=" + routes;
                        assertEquals(debit, ledger.getExtracted(), inputs);
                        assertEquals(debit >= 8, ledger.getEnergized(), inputs);
                        assertEquals(work, ledger.getBranchesProcessed(), inputs);
                        assertEquals(work > 0, ledger.getComputing(), inputs);
                        assertEquals(work * 100 / 64, ledger.getLoad(), inputs);
                        assertEquals(work / 64, ledger.getCompleted(), inputs);
                        assertEquals(work % 64, ledger.getCursor(), inputs);
                        assertEquals(queue - work / 64, ledger.getPending(), inputs);
                        assertEquals(debit - Math.min(6, debit) - (debit >= 8 ? 2 : 0) - work, ledger.getEnergy(), inputs);
                        var dispatch = new CompoundTag();
                        ledger.writeDispatch(dispatch);
                        var draw = dispatch.getIntArray("extractorDraw");
                        assertEquals(debit, Arrays.stream(draw).sum(), inputs);
                        assertEquals(work, Arrays.stream(dispatch.getIntArray("clusterBranches")).sum(), inputs);
                        for (int i = 0; i < draw.length; i++) {
                            assertTrue(draw[i] >= 0 && draw[i] <= rate, inputs);
                            if ((mask & 1 << i) == 0) assertEquals(0, draw[i], inputs);
                        }
                    }
                }
            }
        }
    }

    @Test void installedAnchorsMatchAllThreePackedStructures() throws Exception {
        for (var layout : OrbitalLayout.values()) {
            var archive = ChaosStructure.load(layout.preset);
            var topology = layout.topology();
            var blocks = new HashMap<BlockPos, ResourceLocation>();
            for (var section : archive.sections) {
                for (int entry : section.entries()) {
                    int material = ChaosStructure.Section.material(entry);
                    if (material == 0) continue;
                    var pos = ChaosStructure.position(BlockPos.ZERO, section, entry);
                    String state = archive.palette[material - 1];
                    int bracket = state.indexOf('[');
                    blocks.put(pos, new ResourceLocation(bracket < 0 ? state : state.substring(0, bracket)));
                }
            }
            var available = topology.availability(BlockPos.ZERO, OrbitalOrientation.NORTH, blocks::get);
            assertTrue(topology.complete(available), () -> layout + " " + available);
        }
    }

    @Test void jadeAndTerminalRequireDispatchNotAvailability() {
        var tag = new CompoundTag();
        tag.putString("layout", "orbital_rift");
        tag.putBoolean("formed", true);
        tag.putBoolean("energized", true);
        tag.putString("state", "stable");
        tag.putInt("stage", 8);
        tag.putInt("extractorMask", 63);
        tag.putInt("clusterMask", -1);
        var idle = OrbitalControllerBlockEntity.VisualState.read(tag);
        assertEquals(false, idle.moduleActive("extraction_0_-1"));
        assertEquals(false, idle.moduleActive("compute_2_+1_7"));
        var site = restored(8);
        site.offer(0);
        var start = site.save();
        start.putInt("cursor", 63);
        site.read(start);
        tag.merge(sample(site, 100, 63, -1, 12));
        tag.putBoolean("computing", true);
        tag.putInt("branchesProcessed", site.getBranchesProcessed());
        tag.putInt("extracted", site.getExtracted());
        var running = OrbitalControllerBlockEntity.VisualState.read(tag);
        assertEquals(true, running.moduleActive("extraction_0_-1"));
        assertEquals(false, running.moduleActive("extraction_0_+1"));
        assertEquals(true, running.moduleActive("compute_2_+1_7"));
        assertEquals(false, running.moduleActive("compute_1_-1_0"));
        var last = OrbitalTerminalTopology.parts(true).stream().filter(p -> p.bit() == 31).findFirst().orElseThrow();
        assertEquals(1 << 31, OrbitalTerminalTopology.activeMask(last, tag));
        tag.putBoolean("formed", false);
        var invalid = OrbitalControllerBlockEntity.VisualState.read(tag);
        assertEquals(0, invalid.clusterWorkingMask());
        assertEquals(0, invalid.extractorWorkingMask());
    }

    @Test void rotatedAnchorRequiresItsActualBlockAndLoadedPartner() {
        var origin = new BlockPos(-300, 120, 405);
        for (var layout : OrbitalLayout.values()) {
            var topology = layout.topology();
            for (var facing : OrbitalOrientation.values()) {
                var world = new HashMap<BlockPos, ResourceLocation>();
                topology.anchors.values().forEach(a -> world.put(facing.world(origin, a.offset()), a.block()));
                var full = topology.availability(origin, facing, world::get);
                assertEquals(63, full.extractors());
                assertEquals(-1, full.clusters());
                assertEquals(0x55, full.capture());
                assertTrue(topology.complete(full));
                world.put(facing.world(origin, topology.anchors.get("extractor_2p").offset()),
                        new ResourceLocation("minecraft", "stone"));
                world.remove(facing.world(origin, topology.anchors.get("decomposer_2").offset()));
                var missing = topology.availability(origin, facing, world::get);
                assertFalse(topology.complete(missing));
                assertEquals(31, missing.extractors());
                assertEquals(0x51, missing.capture());
            }
        }
    }
}
