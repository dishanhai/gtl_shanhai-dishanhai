// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.heliolift;

import com.dishanhai.gt_shanhai.client.renderer.heliolift.HelioliftMaskTransition.Pending;
import com.dishanhai.gt_shanhai.client.renderer.heliolift.HelioliftMaskTransition.Previous;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HelioliftMaskTransitionTest {
    private static final long CORE = SectionPos.asLong(-11, -2, 33);
    private static final long BAY = SectionPos.asLong(-4, 1, 35);
    private static final long NEIGHBOUR = SectionPos.asLong(-12, -2, 33);

    @Test
    void oldUploadsAndSortsCannotAcknowledgeTheNewMask() {
        // Work submitted before the mask can finish after the rebuild was requested.
        assertFalse(Pending.replaced(17, 13, true, true));
        assertFalse(Pending.replaced(17, 17, true, false));
        // Submission clears the pending flag, actual upload clears the job.
        assertFalse(Pending.replaced(17, 17, false, true));
        assertTrue(Pending.replaced(17, 18, false, false));
        // Unrelated subsequent updates must not keep the station waiting.
        assertTrue(Pending.replaced(17, 18, true, true));
        assertTrue(Pending.replaced(Integer.MAX_VALUE, Integer.MIN_VALUE, true, true));
        // An idle renderer that does not expose submission counters must not stall forever.
        assertTrue(Pending.replaced(17, 17, false, false));
    }

    @Test
    void vanillaUsesTheFirstNewTaskBoundaryAndTheIdentityOfTheUploadedMesh() {
        var wait = new Pending();
        wait.update(LongSet.of(CORE), LongSet.of(CORE), id -> Pending.UNSCHEDULED);
        var atPublication = new Object();
        assertTrue(wait.vanilla(CORE, atPublication, true, true));
        var lateOldUpload = new String("mesh");
        wait.scheduled(CORE, lateOldUpload, null);
        assertTrue(wait.vanilla(CORE, lateOldUpload, false, true));
        var fresh = new String("mesh");
        wait.scheduled(CORE, fresh, null);
        assertFalse(wait.vanilla(CORE, fresh, false, true));
        assertTrue(wait.sections.isEmpty());
        assertFalse(wait.vanilla(CORE, fresh, true, true));
    }

    @Test
    void noGeometryNoDrawAndUnavailableHooksNeverStall() {
        var wait = new Pending();
        var mesh = new Object();
        wait.update(LongSet.of(CORE), LongSet.of(CORE), id -> Pending.UNSCHEDULED);
        assertFalse(wait.vanilla(CORE, mesh, true, false));
        assertFalse(wait.vanilla(NEIGHBOUR, mesh, true, true));
        // An older job can still publish geometry before the first masked task starts.
        assertTrue(wait.vanilla(CORE, mesh, true, true));
        assertFalse(wait.vanilla(CORE, mesh, false, true));
        assertTrue(wait.sections.isEmpty());
        assertTrue(HelioliftMaskTransition.ready(null, BlockPos.ZERO));
    }

    @Test
    void visibleOldTerrainWaitsEvenWhenTheChunkCannotScheduleARebuild() {
        var wait = new Pending();
        var mesh = new Object();
        wait.update(LongSet.of(CORE), LongSet.of(CORE), id -> Pending.UNSCHEDULED);
        for (int frame = 0; frame < 4; frame++) {
            assertTrue(wait.inspectVanilla(), "still visible on frame " + frame);
            assertTrue(wait.vanilla(CORE, mesh, true, true));
        }
        wait.scheduled(CORE, mesh, null);
        assertTrue(wait.inspectVanilla());
        assertTrue(wait.vanilla(CORE, mesh, false, true));
        assertTrue(wait.inspectVanilla());
        assertFalse(wait.vanilla(CORE, new Object(), false, true));
        assertFalse(wait.inspectVanilla());
    }

    @Test
    void returningToViewBeforeLightArrivesFindsOldTerrainWithoutANewTask() {
        var wait = new Pending();
        wait.update(LongSet.of(CORE), LongSet.of(CORE), id -> Pending.UNSCHEDULED);
        assertTrue(wait.inspectVanilla());
        assertFalse(wait.inspectVanilla());
        wait.visibleListChanged();
        assertTrue(wait.inspectVanilla());
        var old = new Object();
        assertTrue(wait.vanilla(CORE, old, true, true));
        assertTrue(wait.inspectVanilla());
        wait.scheduled(CORE, old, null);
        assertTrue(wait.vanilla(CORE, old, false, true));
        assertFalse(wait.vanilla(CORE, new Object(), false, true));
        assertFalse(wait.inspectVanilla());
    }

    @Test
    void hiddenSectionsSleepUntilTheirFirstRebuildIsScheduled() {
        var wait = new Pending();
        wait.update(LongSet.of(CORE), LongSet.of(CORE), id -> Pending.UNSCHEDULED);
        assertTrue(wait.inspectVanilla());
        assertFalse(wait.inspectVanilla());
        wait.scheduled(NEIGHBOUR, new Object(), null);
        assertFalse(wait.inspectVanilla());
        wait.scheduled(CORE, new Object(), null);
        assertTrue(wait.inspectVanilla());
    }

    @Test
    void upgradingRetainsTheCoreAndRemovesOnlyRetiredOrUnloadedSections() {
        var wait = new Pending();
        var core = new Previous(new Object(), 12);
        var bay = new Previous(new Object(), 16);
        wait.update(LongSet.of(CORE), LongSet.of(CORE), id -> core);
        wait.update(LongSet.of(CORE, BAY), LongSet.of(BAY), id -> bay);
        assertSame(core, wait.sections.get(CORE));
        assertSame(bay, wait.sections.get(BAY));
        wait.update(LongSet.of(CORE, BAY), LongSet.of(), id -> fail("duplicate work"));
        assertSame(core, wait.sections.get(CORE));
        assertSame(bay, wait.sections.get(BAY));
        wait.update(LongSet.of(CORE), LongSet.of(), id -> fail("removed bay"));
        assertEquals(LongSet.of(CORE), wait.sections.keySet());
        wait.update(LongSet.of(CORE), LongSet.of(CORE), id -> null);
        assertTrue(wait.sections.isEmpty());
    }

    @Test
    void sharedSectionsHaveIndependentPublicationBoundariesForEachStation() {
        var first = new Pending();
        var second = new Pending();
        var old = new Object();
        var middle = new Object();
        first.update(LongSet.of(CORE), LongSet.of(CORE), id -> Pending.UNSCHEDULED);
        first.scheduled(CORE, old, null);
        second.update(LongSet.of(CORE), LongSet.of(CORE), id -> Pending.UNSCHEDULED);
        first.scheduled(CORE, middle, null);
        second.scheduled(CORE, middle, null);
        assertFalse(first.vanilla(CORE, middle, false, true));
        assertTrue(second.vanilla(CORE, middle, false, true));
        assertFalse(second.vanilla(CORE, new Object(), false, true));
    }
}
