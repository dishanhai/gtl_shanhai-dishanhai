package com.dishanhai.gt_shanhai.common.machine.part.cloud;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** 山海：分頁及預覽僅改顯示索引，不取代原件 UUID。 */
class StellarCloudGridPageTest {
    @Test
    void catalogSharesColdReadsStepsWarmRowsAndRawTransfersEvenWhenSessionOrderChanges() {
        var pool = new StellarCloudPreviewBudget.Shared();
        var a = new StellarCloudPreviewBudget();
        var b = new StellarCloudPreviewBudget();
        var ids = new ArrayList<UUID>();
        for (int i = 0; i < 1024; i++) ids.add(new UUID(0, i));
        for (int tick = 1; tick <= 5; tick++) {
            int total = 0;
            for (var budget : tick % 2 == 0 ? List.of(b, a) : List.of(a, b)) {
                budget.begin(pool, tick);
                int active = 0, cold = 0, raw = 0;
                while (budget.step()) active++;
                while (budget.take(tick)) cold++;
                while (budget.original()) raw++;
                budget.restart();
                budget.begin(pool, tick);
                assertFalse(budget.step());
                assertFalse(budget.take(tick));
                assertFalse(budget.original());
                assertEquals(active * 8, budget.scan(tick, ids, id -> true, id -> true).size());
                assertEquals(active / 4, cold);
                assertEquals(active / 32, raw);
                if (tick > 1) assertEquals(32, active);
                total += active;
            }
            assertEquals(64, total);
        }
    }

    @Test
    void unfinishedSearchDoesNotSkipARecipeOrConsumeTheVisiblePageReserve() {
        var pool = new StellarCloudPreviewBudget.Shared();
        var budget = new StellarCloudPreviewBudget();
        var ids = List.of(new UUID(0, 7), new UUID(0, 4), new UUID(0, 1));
        budget.begin(pool, 19);
        budget.holdForPage(true);
        assertTrue(budget.scan(19, ids, id -> false, id -> {
            assertEquals(ids.getFirst(), id);
            for (int i = 0; i < 32; i++) assertTrue(budget.step());
            assertFalse(budget.step());
            return null;
        }).isEmpty());
        assertEquals(0, budget.scanned());
        budget.holdForPage(false);
        for (int i = 0; i < 32; i++) assertTrue(budget.step());
        assertFalse(budget.step());
        var done = budget.scan(20, ids, id -> true, id -> !id.equals(ids.get(1)));
        assertEquals(List.of(ids.getFirst(), ids.getLast()), done);
        assertEquals(3, budget.scanned());
    }

    @Test
    void pageTurnsAndFilteringSelectTheVisibleOriginalUuid() {
        List<UUID> originals = new ArrayList<>();
        for (int i = 0; i < 73; i++) originals.add(new UUID(0, i + 1));
        UUID secondPageFirst = originals.get(StellarCloudGridPage.index(1, 0, originals.size()));
        assertEquals(new UUID(0, 37), secondPageFirst);
        assertEquals(new UUID(0, 72), originals.get(StellarCloudGridPage.index(1, 35, originals.size())));
        List<UUID> filtered = List.of(originals.get(70), originals.get(3));
        assertEquals(0, StellarCloudGridPage.clamp(2, filtered.size()));
        assertEquals(originals.get(70), filtered.get(StellarCloudGridPage.index(2, 0, filtered.size())));
        assertEquals(originals.get(3), filtered.get(StellarCloudGridPage.index(2, 1, filtered.size())));
        assertEquals(-1, StellarCloudGridPage.index(0, 2, filtered.size()));
    }

    @Test
    void emptyListsNegativePagesAndOversizedCellIndexesCannotSelectAnOriginal() {
        assertEquals(-1, StellarCloudGridPage.index(0, 0, 0));
        assertEquals(-1, StellarCloudGridPage.index(0, -1, 50));
        assertEquals(-1, StellarCloudGridPage.index(0, 36, 50));
        assertEquals(0, StellarCloudGridPage.index(-5, 0, 50));
        assertEquals(72, StellarCloudGridPage.index(Integer.MAX_VALUE, 0, 73));
        assertEquals(-1, StellarCloudGridPage.index(Integer.MAX_VALUE, 1, 73));
        assertEquals(-1, StellarCloudGridPage.index(Integer.MAX_VALUE, 35, Integer.MAX_VALUE));
    }

    @Test
    void scanChargesBeforeDecodeAndResetDoesNotMintAnotherBudget() {
        var ids = new ArrayList<UUID>();
        for (int i = 0; i < 73; i++) ids.add(new UUID(0, i + 1));
        var scan = new StellarCloudPreviewBudget();
        var cache = new HashSet<UUID>();
        assertEquals(ids.subList(0, 16), scan.scan(20, ids, cache::contains, cache::add));
        assertEquals(16, cache.size());
        scan.restart();
        var shifted = ids.subList(10, ids.size());
        assertEquals(shifted.subList(0, 6), scan.scan(20, shifted, cache::contains, id -> {
            assertTrue(cache.contains(id)); return true;
        }));
        assertEquals(6, scan.scanned());
        var other = new StellarCloudPreviewBudget();
        assertEquals(16, other.scan(20, shifted, id -> false, id -> true).size());
        assertEquals(6, scan.scanned());
        for (int tick = 21; tick <= 24; tick++) {
            int before = cache.size();
            var matches = scan.scan(tick, shifted, cache::contains, id -> {
                assertTrue(cache.add(id)); return true;
            });
            assertTrue(cache.size() - before <= 16);
            assertEquals(shifted.subList(0, scan.scanned()), matches);
        }
        assertEquals(shifted.size(), scan.scanned());
    }

    @Test
    void warmSearchIsBoundedPerTickAndPreservesCatalogOrderAcrossPages() {
        var ids = new ArrayList<UUID>();
        for (int i = 0; i < 1027; i++) ids.add(new UUID(0, i));
        var scan = new StellarCloudPreviewBudget();
        assertTrue(scan.scan(1, ids, id -> true, id -> false).isEmpty());
        assertEquals(512, scan.scanned());
        scan.restart();
        assertTrue(scan.scan(1, ids, id -> true, id -> true).isEmpty());
        for (int tick = 2; tick <= 4; tick++) {
            var matches = scan.scan(tick, ids, id -> true, id -> id.getLeastSignificantBits() % 2 == 0);
            assertEquals(ids.subList(0, scan.scanned()).stream().filter(id -> id.getLeastSignificantBits() % 2 == 0).toList(), matches);
            assertEquals(ids.get(72), matches.get(StellarCloudGridPage.index(1, 0, matches.size())));
        }
        assertEquals(ids.size(), scan.scanned());
    }

    @Test
    void repeatedSuppliersShareSixteenSearchDecodesPerTick() {
        var budget = new StellarCloudPreviewBudget();
        for (int i = 0; i < 16; i++) assertTrue(budget.take(100));
        for (int i = 0; i < 100; i++) assertFalse(budget.take(100));
        assertTrue(budget.take(101));
        for (int i = 1; i < 16; i++) assertTrue(budget.take(101));
        assertFalse(budget.take(101));
    }
}
