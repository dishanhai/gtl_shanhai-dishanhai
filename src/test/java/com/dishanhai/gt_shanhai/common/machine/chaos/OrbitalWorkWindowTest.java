package com.dishanhai.gt_shanhai.common.machine.chaos;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

/** Server ledger evidence; no client, renderer, shader or real-time/TPS assumption. */
class OrbitalWorkWindowTest {
    private static final long SEED = 0x5EED;

    private static OrbitalComputation restored(long completed, int openingEnergy) {
        var tag = new CompoundTag();
        tag.putBoolean("enabled", true);
        tag.putBoolean("initialized", true);
        tag.putBoolean("startupComplete", true);
        tag.putLong("completed", completed);
        tag.putInt("energy", openingEnergy);
        var ledger = new OrbitalComputation();
        ledger.read(tag);
        return ledger;
    }

    private static CompoundTag settle(OrbitalComputation ledger, long tick, int axes, int unit, int perSample) {
        ledger.advanceRift(tick, true, true, false, 5740, SEED, axes, unit, perSample, false);
        var w = ledger.workWindowSnapshot();
        assertNotNull(w);
        assertEquals(tick, w.getLong("tick"));
        assertEquals(20, w.getInt("periodTicks"));
        assertEquals(1, w.getInt("v"));
        assertEquals("settled", w.getString("status"));
        assertEquals(w.getInt("bufferBefore") + w.getInt("drawInternal"), w.getInt("bufferAfter")
                + w.getInt("confinementSpent") + w.getInt("fieldSpent") + w.getInt("workSpent"));
        assertTrue(w.getInt("processedBranches") <= w.getInt("supplyBranches"));
        assertTrue(w.getInt("processedBranches") <= w.getInt("requestedBranches"));
        return w;
    }

    @Test void c17CountsEightBranchesOneCompletionAndSixteenInternalUnitsNotSeventyTwo() {
        var ledger = restored(17, 0);
        assertTrue(ledger.offer(0));
        for (int i = 0; i < 14; i++) settle(ledger, 20L*i, 6, 12, 4);
        assertEquals(56, ledger.getCursor());
        assertTrue(ledger.offer(2));
        var w = settle(ledger, 280, 6, 12, 4);
        assertEquals(2, w.getInt("backlogBefore"));
        assertEquals(1, w.getInt("backlogAfter"));
        assertEquals(56, w.getInt("cursorBefore"));
        assertEquals(0, w.getInt("cursorAfter"));
        assertEquals(64, w.getInt("capacityBranches"));
        assertEquals(64, w.getInt("supplyBranches"));
        assertEquals(8, w.getInt("requestedBranches"));
        assertEquals(8, w.getInt("processedBranches"));
        assertEquals(1, w.getInt("completedSamples"));
        assertEquals(72, w.getInt("sourceCeilingInternal"));
        assertEquals(16, w.getInt("drawInternal"));
        assertEquals(6, w.getInt("confinementSpent"));
        assertEquals(2, w.getInt("fieldSpent"));
        assertEquals(18, ledger.getCompleted());
        assertEquals(36, ledger.getLastPaths());
        assertEquals(2, ledger.getLastKernelVersion());
        assertEquals(12, ledger.getLoad());
        // Another player adds feed / a caller repeats the same tick. Neither rewrites the last receipt.
        assertTrue(ledger.offer(4));
        assertEquals(w, settle(ledger, 280, 6, 12, 4));
        assertEquals(18, ledger.getCompleted());
        w.putInt("processedBranches", -1);
        assertEquals(8, ledger.workWindowSnapshot().getInt("processedBranches"));
    }

    @Test void inactiveCommissioningSettledZeroAndReloadAreDifferent() {
        var ledger = new OrbitalComputation();
        assertNull(ledger.workWindowSnapshot());
        ledger.advanceRift(0, true, true, false, 64, SEED, 6, 12, 4, false);
        var off = ledger.workWindowSnapshot();
        assertEquals("inactive", off.getString("status"));
        assertFalse(off.contains("processedBranches"));
        ledger.toggle(1);
        assertNull(ledger.workWindowSnapshot());
        ledger.advanceRift(20, true, true, false, 64, SEED, 6, 12, 4, false);
        var start = ledger.workWindowSnapshot();
        assertEquals("commissioning", start.getString("status"));
        assertFalse(start.contains("drawInternal"));
        var idle = restored(1, 0);
        var w=settle(idle, 100, 6, 12, 4);
        assertTrue(w.contains("processedBranches"));
        assertEquals(0, w.getInt("processedBranches"));
        assertEquals(8, w.getInt("drawInternal"));
        var saved=idle.save();
        assertFalse(saved.contains("workWindow"));
        idle.read(saved);
        assertNull(idle.workWindowSnapshot());
        assertEquals(saved, idle.save());
    }

    @Test void protectionAndStoredEnergyHaveAuditableCostsWithoutInventedBranches() {
        var low=restored(0, 2);
        assertTrue(low.offer(0));
        var insufficient=settle(low, 0, 2, 1, 4);
        assertEquals(4, insufficient.getInt("confinementSpent"));
        assertEquals(0, insufficient.getInt("fieldSpent"));
        assertEquals(4, insufficient.getInt("requestedBranches"));
        assertEquals(0, insufficient.getInt("supplyBranches"));
        assertEquals(0, insufficient.getInt("processedBranches"));
        assertEquals(0, insufficient.getInt("bufferAfter"));
        var cached=restored(0, 25);
        assertTrue(cached.offer(2));
        var cachedWindow=settle(cached, 0, 0, 12, 4);
        assertEquals(17, cachedWindow.getInt("supplyBranches"));
        assertEquals(0, cachedWindow.getInt("drawInternal"));
        assertEquals(13, cachedWindow.getInt("bufferAfter"));
        assertEquals(4, cachedWindow.getInt("processedBranches"));
        var legacy=restored(0, 25);
        assertTrue(legacy.offer(2));
        legacy.advance(0, true, true, false, 64, SEED, 6, 12, 4, false, 0);
        var missingRoute=legacy.workWindowSnapshot();
        assertEquals(0, missingRoute.getInt("supplyBranches"));
        assertEquals(0, missingRoute.getInt("workSpent"));
        assertEquals(0, missingRoute.getInt("fieldSpent"));
        assertEquals(19, missingRoute.getInt("bufferAfter"));
    }

    @Test void nearSaturationReservesReceiptsEvenBeforeTheLastItemCompletes() {
        var ledger=restored(Long.MAX_VALUE - 1, 0);
        assertTrue(ledger.offer(2));
        assertFalse(ledger.offer(4)); // Don't charge a material for an unrepresentable receipt.
        for(int i=0;i<16;i++)settle(ledger,20L*i,6,12,4);
        assertEquals(Long.MAX_VALUE, ledger.getCompleted());
        assertFalse(ledger.getEnabled());
        assertFalse(ledger.offer(6));
        ledger.toggle(321);
        assertFalse(ledger.getEnabled());
        // A historical archive may already contain surplus paid feed: preserve it, never wrap or silently discard it.
        var old=ledger.save(); old.putInt("pending", 2);old.putIntArray("samplePorts", new int[]{2,4});
        ledger.read(old);ledger.toggle(322);
        ledger.advanceRift(340,true,true,false,64,SEED,6,12,4,false);
        assertEquals(2, ledger.getPending());
        assertEquals(Long.MAX_VALUE, ledger.getCompleted());
        assertEquals("inactive",ledger.workWindowSnapshot().getString("status"));
    }

    private static int referenceHits(long seed, long ordinal, int kernel) {
        // Independent real-number expression normalized to [0,1]. All divisions by powers of 2
        // are EXACT in BigDecimal. Truncate each individual population back to Q16, as specified.
        var q=BigDecimal.valueOf(65_536);
        int partition=(int)(seed ^ (seed >>> 32) ^ ordinal) & 0xffff;
        int hits=0;
        for (int b=0;b<64;b++) {
            var growth=BigDecimal.valueOf(3520L+4L*b).divide(BigDecimal.valueOf(kernel==1?4096:1024));
            int p=128 + (b*977 + partition)%65_280;
            for (int k=0;k<24;k++) {
                var x=BigDecimal.valueOf(p).divide(q);
                p=growth.multiply(x).multiply(BigDecimal.ONE.subtract(x)).multiply(q).intValue();
            }
            if (p>=16_384 && p<=49_152) hits++;
        }
        return hits;
    }

    @Test void correctedKernelMatchesExactNormalizedReferenceWithoutChangingAccounting() {
        long[] seeds={0, 1, SEED, -1, Long.MIN_VALUE+7, Long.MAX_VALUE-9, 0x23456789ABCDEF01L};
        for (long seed:seeds) {
            var v2=restored(17,0);for(int i=0;i<16;i++)assertTrue(v2.offer(0));
            var old=v2.save(); old.remove("legacyPending");old.remove("lastKernelVersion");
            var v1=new OrbitalComputation();v1.read(old);
            for (var l:new OrbitalComputation[]{v1,v2})
                l.advanceRift(0,true,true,false,5740,seed,6,12,4,false);
            assertEquals(v1.workWindowSnapshot(),v2.workWindowSnapshot());
            assertEquals(1,v1.getLastKernelVersion());assertEquals(2,v2.getLastKernelVersion());
            assertEquals(0,v1.getLastPaths());assertEquals(referenceHits(seed,17,1),v1.getLastPaths());
            assertEquals(referenceHits(seed,17,2),v2.getLastPaths());
            assertTrue(v2.getLastPaths()>0 && v2.getLastPaths()<64);
        }
    }

    @Test void oldPaidFifoIncludingPartialHeadIsNotRegradedOrReawarded() {
        var old=restored(7,0).save();
        old.remove("legacyPending");old.remove("lastKernelVersion");
        old.putInt("pending",2);old.putIntArray("samplePorts",new int[]{2,4});
        old.putInt("cursor",56);old.putInt("paths",0);
        var l=new OrbitalComputation();l.read(old);
        assertEquals(1,l.getLastKernelVersion());assertEquals(1,l.getActiveKernelVersion());
        assertTrue(l.offer(6)); // New work uses v2 only AFTER both paid legacy samples.
        long t=0;
        for(int target=8;target<=10;target++) {
            while(l.getCompleted()<target && t<=1000) {
                settle(l,t,6,12,4);t+=20;
                var checkpoint=l.save();var restored=new OrbitalComputation();restored.read(checkpoint);
                assertEquals(checkpoint,restored.save());l=restored;
            }
            assertEquals(target,l.getCompleted());
            assertEquals(target<10?1:2,l.getLastKernelVersion());
            assertEquals(target==8?1:target==9?2:0,l.getActiveKernelVersion());
            assertEquals(target<10?0:referenceHits(SEED,9,2),l.getLastPaths());
        }
        assertEquals(0,l.getPending());
    }

    @Test void lastWorldSignalCannotBeRenewedByRepeatedPollsOrAnOldPayload() {
        var wire=new CompoundTag();wire.putBoolean("formed",true);wire.putBoolean("energized",true);
        wire.putBoolean("computing",true);wire.putInt("branchesProcessed",8);
        var old=OrbitalControllerBlockEntity.VisualState.read(wire);
        assertEquals(-1L,old.workSampleTick());assertFalse(old.hasRecentWork(0));
        wire.putInt("workSampleTick",100); // A wrongly typed or missing timestamp is unknown, not game tick 0.
        assertFalse(OrbitalControllerBlockEntity.VisualState.read(wire).hasRecentWork(100));
        wire.putLong("workSampleTick",100);
        var fresh=OrbitalControllerBlockEntity.VisualState.read(wire);
        assertFalse(fresh.hasRecentWork(99));assertTrue(fresh.hasRecentWork(100));
        assertTrue(fresh.hasRecentWork(140));assertFalse(fresh.hasRecentWork(141));
        assertFalse(OrbitalControllerBlockEntity.VisualState.read(wire).hasRecentWork(200));
        assertFalse(fresh.hasRecentWork(Long.MAX_VALUE));
        for(String gate:new String[]{"formed","energized","computing"}) {
            wire.putBoolean(gate,false);
            assertFalse(OrbitalControllerBlockEntity.VisualState.read(wire).hasRecentWork(100));
            wire.putBoolean(gate,true);
        }
        wire.putInt("branchesProcessed",0);
        assertFalse(OrbitalControllerBlockEntity.VisualState.read(wire).hasRecentWork(100));
    }
}
