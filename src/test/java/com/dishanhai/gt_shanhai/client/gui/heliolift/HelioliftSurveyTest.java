package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftSurvey.Scan;
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftSurvey.Site;
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftSurvey.Status;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;
import java.util.Set;

import static com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftSurvey.Scan.Cell.*;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftSurveyTest {
    private static final BlockPos CENTER = new BlockPos(-211, 174, -17);

    private static Site site(Tier tier) {
        var layout = HelioliftLayout.of(tier);
        return new Site(CENTER.offset(layout.anchor()), layout);
    }

    @Test
    void headerNeverCreditsAnUnknownOrBlockedPathAsASuccessfulMatch() {
        var site = site(Tier.O);
        var clear = HelioliftSurvey.read(site, true, p -> true, p -> true, p -> true);
        var blocked = HelioliftSurvey.read(site, true, p -> true, p -> true, p -> false);
        var unseen = HelioliftSurvey.read(site, true, p -> false, p -> true, p -> true);
        var scan = new Scan(site);
        assertEquals(ScanTone.SCANNING, HelioliftReadoutKt.scanNotice(clear, scan).getTone());
        scan.advance(scan.total(), (pos, i) -> MATCH);
        assertEquals(ScanTone.MATCHED, HelioliftReadoutKt.scanNotice(clear, scan).getTone());
        assertEquals(ScanTone.PARTIAL, HelioliftReadoutKt.scanNotice(unseen, scan).getTone());
        var notice = HelioliftReadoutKt.scanNotice(blocked, scan);
        assertEquals(ScanTone.FAULT, notice.getTone());
        assertEquals(HelioliftReadoutKt.pathSummary(blocked, 0), notice.getText());
        var incomplete = new Scan(site);
        incomplete.advance(incomplete.total(), (pos, i) -> i == 0 ? UNLOADED : MATCH);
        assertEquals(ScanTone.PARTIAL, HelioliftReadoutKt.scanNotice(clear, incomplete).getTone());
        var damaged = new Scan(site);
        damaged.advance(1, (pos, i) -> MISMATCH);
        assertEquals(ScanTone.FAULT, HelioliftReadoutKt.scanNotice(clear, damaged).getTone());
    }

    @ParameterizedTest
    @EnumSource(Tier.class)
    void dimensionsAndMaterialLookupsUseThePhysicalBlueprint(Tier tier) {
        var site = site(tier);
        var layout = site.layout();
        assertEquals(CENTER, site.center());
        assertTrue(site.includes(site.anchor(), "flare"));
        assertFalse(site.includes(site.anchor(), "alloy"));
        int x = 0, y = 0, z = 0;
        for (int i = 0; i < layout.size(); i++) {
            var world = CENTER.offset(layout.x(i), layout.y(i), layout.z(i));
            assertTrue(site.includes(world, layout.material(i)));
            x = Math.max(x, Math.abs(layout.x(i)));
            y = Math.max(y, Math.abs(layout.y(i)));
            z = Math.max(z, Math.abs(layout.z(i)));
        }
        assertEquals(x * 2 + 1, tier.width());
        assertEquals(y * 2 + 1, tier.height());
        assertEquals(z * 2 + 1, tier.depth());
        assertFalse(site.includes(CENTER.offset(layout.beams().getFirst().path().getFirst()), "flare"));
        assertFalse(site.includes(site.anchor().offset(256, 0, 0), "flare"));
        assertThrows(IllegalArgumentException.class, () -> new Site(site.anchor(), CENTER.above(), layout));
    }

    @ParameterizedTest
    @EnumSource(Tier.class)
    void opticalFaultsKeepTheirChannelAndPointAtTheFirstAffectedWorldCell(Tier tier) {
        var site = site(tier);
        var beams = site.layout().beams();
        var hidden = Set.of(beams.get(0).source(), beams.get(1).sink(), beams.get(2).path().getFirst());
        var missing = beams.get(3).sink();
        var blocked = beams.get(4).path().getFirst();
        var reading = HelioliftSurvey.read(site, true, p -> !hidden.contains(p), p -> {
            assertFalse(hidden.contains(p));
            return !p.equals(missing);
        }, p -> {
            assertFalse(hidden.contains(p));
            return !p.equals(blocked) && !p.equals(beams.get(4).path().getLast());
        });
        assertTrue(reading.mounted());
        assertEquals(3, reading.unknown());
        assertEquals(beams.size() - 5, reading.clear());
        var channels = reading.channels();
        assertEquals(beams.size(), channels.size());
        for (int i = 0; i < 3; i++) {
            assertEquals(Status.UNLOADED, channels.get(i).status());
            assertTrue(hidden.contains(channels.get(i).issue().subtract(CENTER)));
        }
        assertEquals(Status.LENS, channels.get(3).status());
        assertEquals(CENTER.offset(missing), channels.get(3).issue());
        assertEquals(Status.BLOCKED, channels.get(4).status());
        assertEquals(CENTER.offset(blocked), channels.get(4).issue());
        assertEquals(Status.CLEAR, channels.getLast().status());
        assertNull(channels.getLast().issue());
        assertThrows(UnsupportedOperationException.class, channels::clear);

        var detached = HelioliftSurvey.read(site, false, p -> fail("no anchor"), p -> false, p -> false);
        assertFalse(detached.mounted());
        assertEquals(0, detached.clear());
        assertEquals(beams.size(), detached.unknown());
        for (var channel : detached.channels()) {
            assertEquals(Status.UNLOADED, channel.status());
            assertEquals(site.anchor(), channel.issue());
        }

        var restored = HelioliftSurvey.read(site, true, p -> true, p -> true, p -> true);
        assertTrue(restored.mounted());
        assertEquals(beams.size(), restored.clear());
        assertEquals(0, restored.unknown());
        assertEquals(Status.BLOCKED, channels.get(4).status());
    }

    @ParameterizedTest
    @EnumSource(Tier.class)
    void boundedScanKeepsTheFirstRealMismatchAndNeverChargesAnUnloadedChunk(Tier tier) {
        var site = site(tier);
        var layout = site.layout();
        var scan = new Scan(site);
        scan.advance(0, (pos, i) -> fail("empty budget"));
        scan.advance(-1, (pos, i) -> fail("negative budget"));
        assertEquals(0, scan.checked());
        scan.advance(11, (pos, i) -> UNLOADED);
        assertEquals(11, scan.unloaded());
        assertNull(scan.issue());
        assertNull(scan.expected());
        int first = 19;
        int total = layout.size();
        Scan.Check check = (pos, i) -> {
            assertEquals(scan.checked(), i);
            assertEquals(CENTER.offset(layout.x(i), layout.y(i), layout.z(i)), pos);
            return i == first || i == total - 1 ? MISMATCH : MATCH;
        };
        scan.advance(9, check);
        assertEquals(20, scan.checked());
        assertEquals(8, scan.matched());
        assertEquals(1, scan.mismatched());
        scan.advance(Integer.MAX_VALUE, check);
        scan.advance(5, (pos, i) -> fail("finished scan resumed"));
        assertTrue(scan.complete());
        assertEquals(total, scan.total());
        assertEquals(total, scan.checked());
        assertEquals(total - 13, scan.matched());
        assertEquals(11, scan.unloaded());
        assertEquals(2, scan.mismatched());
        assertEquals(CENTER.offset(layout.x(first), layout.y(first), layout.z(first)), scan.issue());
        assertEquals(layout.material(first), scan.expected());

        var second = new Scan(site);
        second.advance(total, (pos, i) -> MATCH);
        assertEquals(total, second.matched());
        assertNull(second.issue());
        assertNull(second.expected());
    }

    @ParameterizedTest @EnumSource(Tier.class)
    void sweepStartsOutsideAndInterpolatesOnlyTheLastRealBatch(Tier tier) {
        var site = site(tier);
        var scan = new Scan(site);
        float edge = .59f * tier.height();
        assertEquals(-edge, scan.sweepLayer(1));
        scan.advance(2048, (pos, i) -> MATCH);
        assertEquals(-edge, scan.sweepLayer(0));
        assertEquals(-edge, scan.sweepLayer(-1));
        assertEquals(-edge, scan.sweepLayer(Float.NaN));
        assertEquals(-edge, scan.sweepLayer(.32f));
        float step = 2 * edge * 2048 / site.layout().size() / 3;
        assertEquals(-edge + step, scan.sweepLayer(.34f), .0001f);
        assertEquals(scan.sweepLayer(.34f), scan.sweepLayer(.65f));
        assertEquals(-edge + 2 * step, scan.sweepLayer(.67f), .0001f);
        assertEquals(-edge + 3 * step, scan.sweepLayer(1), .0001f);
        assertEquals(scan.sweepLayer(1), scan.sweepLayer(2));
        scan.advance(0, (pos, i) -> fail("empty budget"));
        scan.advance(-1, (pos, i) -> fail("negative budget"));
        assertEquals(-edge, scan.sweepLayer(0));
        float last = scan.sweepLayer(1);
        scan.advance(Integer.MAX_VALUE, (pos, i) -> MATCH);
        assertEquals(last, scan.sweepLayer(0));
        assertEquals(edge, scan.sweepLayer(1));
        assertEquals(-edge, new Scan(site).sweepLayer(.9f));
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void sweepCrossesTheEquatorOnceEvenWhenTheOuterRingAndBaysRevisitIt(boolean expanded) {
        var core = HelioliftLayout.unified();
        var full = HelioliftLayout.expanded();
        var scan = new Scan(new Site(CENTER.offset(core.anchor()), core));
        int visits = full.buildSize() + 1;
        float edge = .59f * full.tier().height();
        float last = -edge;
        assertEquals(core.buildSize() + 1, scan.total());
        for (int start = 0; start < visits; start += 2048) {
            scan.advance(2048, (pos, i) -> !expanded && i >= full.dockStart() && i < full.buildSize() ? AIR : MATCH);
            assertEquals(last, scan.sweepLayer(0));
            int end = Math.min(start + 2048, visits);
            for (int step = 1; step <= 3; step++) {
                float layer = scan.sweepLayer(step / 3f);
                assertTrue(layer > last);
                assertEquals(2 * edge * (end - start) / visits / 3, layer - last, .0001f);
                last = layer;
            }
            // The recorded scan first lit the ring near 32,768, then jumped back from +78 to -3
            // between 59,392 and 61,440. The annex must never trigger another equatorial pass.
            if (end == 32_768) assertTrue(last < 0);
            if (end == 61_440) assertTrue(last > 50);
        }
        assertTrue(scan.complete());
        assertEquals(edge, last);
        assertEquals(expanded ? visits : core.buildSize() + 1, scan.total());
        assertEquals(scan.total(), scan.checked());
    }

    @Test void outerRingAndBothServiceFacesShareOpticsButOnlyDesignatedSocketsAcceptHatches() {
        var original = site(Tier.O);
        var core = new Site(original.anchor(), HelioliftLayout.unified());
        var full = new Site(original.anchor(), HelioliftLayout.expanded());
        assertSame(original.layout(), core.layout());
        assertSame(original.layout(), full.layout());
        var grid = full.structure();
        int sockets = 0, north = 0, south = 0;
        for (int i = 0; i < grid.buildSize(); i++) {
            var pos = CENTER.offset(grid.x(i), grid.y(i), grid.z(i));
            var material = grid.material(i);
            assertTrue(full.includes(pos, material));
            assertEquals(i < grid.dockStart(), core.includes(pos, material));
            assertEquals(i < original.structure().buildSize(), original.includes(pos, material));
            assertEquals(grid.hatch(i), full.includes(pos, null));
            if (!grid.hatch(i)) continue;
            sockets++;
            if (i > grid.dockStart()) {
                assertEquals(116, grid.x(i));
                if (grid.z(i) < 0) north++;
                else south++;
            }
        }
        assertEquals(34, sockets);
        assertEquals(12, north);
        assertEquals(12, south);
        assertFalse(full.includes(CENTER.offset(grid.dockKey()), null));
        assertFalse(full.includes(CENTER.offset(grid.controller()), null));
        assertThrows(IllegalArgumentException.class, () -> new Site(original.anchor(), CENTER,
                HelioliftLayout.of(Tier.STANDARD), grid));
    }

    @Test void distantSelectionUsesOnlyAnUnambiguousFormedBlueprintAtTheActualClickedPanel() {
        var grid = HelioliftLayout.expanded();
        var north = new BlockPos(116, 18, -25);
        var south = new BlockPos(116, 18, 27);
        var pos = CENTER.offset(north);
        var tracked = Map.of(CENTER, grid);
        var site = HelioliftSurvey.reported(tracked, pos, "port");
        assertNotNull(site);
        assertSame(grid, site.structure());
        assertSame(HelioliftLayout.of(Tier.O), site.layout());
        assertEquals(CENTER.offset(grid.anchor()), site.anchor());
        assertNull(HelioliftSurvey.reported(tracked, pos, "armor"));
        assertNull(HelioliftSurvey.reported(Map.of(CENTER, HelioliftLayout.unified()), pos, "port"));
        assertNull(HelioliftSurvey.reported(tracked, pos.east(), "port"));
        assertNull(HelioliftSurvey.reported(Map.of(CENTER, grid, pos.subtract(south), grid), pos, "port"));
    }

    @Test void aHostOutsidePolarViewRequiresAReportedUniversalFormationAtItsOwnCenter() {
        var optics = HelioliftLayout.of(Tier.O);
        for (var grid : new HelioliftLayout[] {HelioliftLayout.unified(), HelioliftLayout.expanded()}) {
            var tracked = Map.of(CENTER, grid);
            var site = HelioliftSurvey.reportedController(tracked, CENTER, optics);
            assertNotNull(site);
            assertSame(grid, site.structure());
            assertSame(optics, site.layout());
            assertEquals(CENTER.offset(optics.anchor()), site.anchor());
            assertNull(HelioliftSurvey.reportedController(tracked, CENTER.north(), optics));
            assertNull(HelioliftSurvey.reportedController(tracked, CENTER, HelioliftLayout.of(Tier.STANDARD)));
        }
        assertNull(HelioliftSurvey.reportedController(Map.of(CENTER, optics), CENTER, optics));
        assertNull(HelioliftSurvey.reportedController(Map.of(), CENTER, optics));
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void boundedRescanObservesExpansionOrRemovalAndCountsTheControllerExactlyOnce(boolean expanded) {
        var core = HelioliftLayout.unified();
        var full = HelioliftLayout.expanded();
        // Start with the opposite key hint to exercise reconstruction while the terminal stays open.
        var scan = new Scan(new Site(CENTER.offset(full.anchor()), expanded ? core : full));
        int[] visited = {0};
        while (!scan.complete()) {
            int before = visited[0];
            scan.advance(2048, (pos, i) -> {
                assertEquals(visited[0]++, i);
                if (i == full.buildSize()) {
                    assertEquals(CENTER.offset(full.controller()), pos);
                    return MATCH;
                }
                assertEquals(CENTER.offset(full.x(i), full.y(i), full.z(i)), pos);
                if (!expanded && i >= full.dockStart()) return AIR;
                return full.hatch(i) ? Scan.Cell.HATCH : MATCH;
            });
            assertTrue(visited[0] > before && visited[0] - before <= 2048);
            assertTrue(scan.checked() <= scan.total());
        }
        scan.advance(1, (pos, i) -> fail("completed scan restarted"));
        var actual = expanded ? full : core;
        assertSame(actual, scan.structure());
        assertTrue(scan.bayKnown());
        assertEquals(expanded ? 34 : 10, actual.hatchCount());
        assertEquals(actual.hatchCount(), scan.hatches());
        assertEquals(full.buildSize() + 1, visited[0]);
        assertEquals(actual.buildSize() + 1, scan.total());
        assertEquals(scan.total(), scan.checked());
        assertEquals(scan.total(), scan.matched());
        assertNull(scan.issue());
    }

    @Test void missingKeyCannotHideAnIncompleteBayOrTurnAnUnloadedCellIntoDamage() {
        var grid = HelioliftLayout.expanded();
        var scan = new Scan(new Site(CENTER.offset(grid.anchor()), HelioliftLayout.unified()));
        scan.advance(grid.dockStart() + 1, (pos, i) -> i == grid.dockStart() ? AIR : MATCH);
        assertNull(scan.issue());
        assertFalse(scan.complete());
        scan.advance(1, (pos, i) -> UNLOADED);
        scan.advance(1, (pos, i) -> MATCH);
        assertSame(grid, scan.structure());
        assertEquals(CENTER.offset(grid.dockKey()), scan.issue());
        assertEquals("port", scan.expected());
        scan.advance(Integer.MAX_VALUE, (pos, i) -> i == grid.buildSize() - 1 ? AIR : MATCH);
        assertTrue(scan.complete());
        assertEquals(2, scan.mismatched());
        assertEquals(1, scan.unloaded());
        assertEquals(scan.total() - 3, scan.matched());
        assertEquals(CENTER.offset(grid.dockKey()), scan.issue());
    }

    @Test void withoutAnObservedBayUnknownCellsStayPartialAndControllerFaultHasItsOwnPosition() {
        var grid = HelioliftLayout.expanded();
        var scan = new Scan(new Site(CENTER.offset(grid.anchor()), HelioliftLayout.unified()));
        scan.advance(grid.buildSize(), (pos, i) -> i < grid.dockStart() ? MATCH : i == grid.dockStart() ? UNLOADED : AIR);
        assertFalse(scan.complete());
        assertEquals(1, scan.unloaded());
        assertFalse(scan.bayKnown());
        assertSame(HelioliftLayout.unified(), scan.structure());
        assertEquals(0, scan.mismatched());
        assertNull(scan.issue());
        scan.advance(1, (pos, i) -> MISMATCH);
        assertTrue(scan.complete());
        assertEquals(1, scan.mismatched());
        assertEquals(CENTER.offset(grid.controller()), scan.issue());
        assertEquals("controller", scan.expected());
        assertEquals(scan.total() - 2, scan.matched());
    }
}
