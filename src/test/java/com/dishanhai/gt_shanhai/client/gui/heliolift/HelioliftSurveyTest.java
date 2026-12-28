package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftSurvey.Scan;
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftSurvey.Site;
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftSurvey.Status;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Set;

import static com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftSurvey.Scan.Cell.*;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftSurveyTest {
    private static final BlockPos CENTER = new BlockPos(-211, 174, -17);

    private static Site site(Tier tier) {
        var layout = HelioliftLayout.of(tier);
        return new Site(CENTER.offset(layout.anchor()), layout);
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
}
