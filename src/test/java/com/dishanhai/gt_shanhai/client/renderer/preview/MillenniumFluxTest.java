package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFlux.*;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumFluxTest {
    private record Vertex(Vector3f pos, float u, float v, int layer, int kind, int seed, int depth) {}

    private List<Vertex> mesh() {
        var vertices = new ArrayList<Vertex>();
        MillenniumFlux.emit((x, y, z, u, v, layer, kind, seed, depth, fallback) ->
                vertices.add(new Vertex(new Vector3f((float) x, (float) y, (float) z), u, v, layer, kind, seed, depth)));
        return vertices;
    }

    @Test
    void pulseChartReadsTheThreeOrderedSourcesIndependentlyOfCoreAndSpectrum() {
        for (int flags : List.of(0, 32, 64, 96)) {
            for (int code = 0; code < 32; code++) {
                int style = flags | code;
                if (code == 0 || code > 27) {
                    for (int i = 0; i < 3; i++) assertEquals(-1, MillenniumRenderer.chartSource(style, i));
                    continue;
                }
                int chart = code - 1;
                assertEquals(chart / 9, MillenniumRenderer.chartSource(style, 0));
                assertEquals(chart / 3 % 3, MillenniumRenderer.chartSource(style, 1));
                assertEquals(chart % 3, MillenniumRenderer.chartSource(style, 2));
            }
        }
    }

    @Test
    void pulseStarsAndTheirArcsShareStationaryAnchorsOverTheRail() {
        var vertices = new ArrayList<Vertex>();
        emitChart((x, y, z, u, v, layer, kind, seed, depth, fallback) ->
                vertices.add(new Vertex(new Vector3f((float) x, (float) y, (float) z), u, v, layer, kind, seed, depth)));
        assertEquals((64 + 1) * 4 * 3, vertices.size());
        for (int sector = 0; sector < 3; sector++) {
            var slice = vertices.subList(sector * 260, (sector + 1) * 260);
            var point = slice.get(256).pos;
            double angle = Math.TAU * (sector * 4 + 2) / 12;
            assertEquals(Math.cos(angle), point.x(), 1e-6);
            assertEquals(-Math.sin(angle), point.z(), 1e-6);
            assertTrue(point.y() > MillenniumRing.HALF_HEIGHT);
            assertEquals(slice.get(128).pos, point);
            assertEquals(slice.get(253).pos, vertices.get((sector + 1) * 260 % vertices.size()).pos);
            for (int i = 0; i < slice.size(); i++) {
                var v = slice.get(i);
                assertEquals(7, v.layer);
                assertEquals(sector, v.seed);
                assertEquals(i < 256 ? CHART_ARC : CHART_STAR, v.kind);
                if (i >= 256) assertEquals(point, v.pos);
            }
        }
    }

    @Test
    void fixedBatchIsDeterministicAndEveryStripHasTwoContinuousEdges() {
        var vertices = mesh();
        assertEquals(vertices, mesh());
        assertEquals(0, vertices.size() % 4);
        for (int i = 0; i < vertices.size(); i += 4) {
            var a = vertices.get(i);
            var b = vertices.get(i + 1);
            var c = vertices.get(i + 2);
            var d = vertices.get(i + 3);
            for (var v : List.of(b, c, d)) {
                assertEquals(a.pos, v.pos);
                assertEquals(a.seed, v.seed);
                assertEquals(a.kind, v.kind);
                assertEquals(a.layer, v.layer);
                assertEquals(a.depth, v.depth);
            }
            assertTrue(a.pos.isFinite() && a.u < b.u && b.u <= 1);
            assertEquals(a.u, d.u);
            assertEquals(b.u, c.u);
            assertEquals(-1f, a.v);
            assertEquals(-1f, b.v);
            assertEquals(1f, c.v);
            assertEquals(1f, d.v);
            if (a.kind != LENS && b.u < 1) {
                assertEquals(b, vertices.get(i + 4));
                assertEquals(c, vertices.get(i + 7));
            }
        }
    }

    @Test
    void eightCapturePathsTerminateAtTheLeadingHubs() {
        var vertices = new ArrayList<Vertex>();
        MillenniumFlux.emitHarvest((x, y, z, u, v, layer, kind, seed, depth, fallback) ->
                vertices.add(new Vertex(new Vector3f((float) x, (float) y, (float) z), u, v, layer, kind, seed, depth)));
        assertEquals(8 * 20 * 4, vertices.size());
        for (int i = 0; i < 8; i++) {
            var centre = MillenniumSwarm.leadCenter(i);
            var strip = vertices.subList(i * 80, (i + 1) * 80);
            assertEquals(0f, strip.getFirst().u);
            assertEquals(1f, strip.get(78).u);
            assertEquals(1f, strip.get(78).v);
            for (var v : strip) {
                assertEquals(HARVEST, v.kind);
                assertEquals(7, v.layer);
                assertEquals(MillenniumSwarm.leadSeed(i), v.seed);
                assertEquals(centre, v.pos);
            }
        }
    }

    @Test
    void eachLightHasTheCorrectRearPlaneAndOnlyTheInnermostHubsDrawFeeds() {
        var list = mesh();
        int count = 0;
        for (int i = 0; i < MillenniumGeometry.LAYERS.size(); i++) {
            int layer = i;
            for (var plate : MillenniumGeometry.LAYERS.get(i).panels()) {
                if (!plate.hub()) continue;
                count++;
                var back = plate.center().fma(-plate.thickness(), plate.normal());
                assertEquals(4, list.stream().filter(v -> v.kind == LENS && v.layer == layer && v.pos.equals(back)
                        && v.depth == Math.round(plate.thickness() * 100)).count());
                assertEquals(i == 3 ? 2 : 0, list.stream().filter(v -> v.kind == FEED && v.u == 1
                        && v.pos.equals(back)).count());
            }
        }
        assertEquals(count * 4L, list.stream().filter(v -> v.kind == LENS).count());
    }

    @Test
    void loopsStayOnUnitDirectionsAndBothGuidesClearThePhysicalRail() {
        var rail = MillenniumRing.ROTOR.stream().filter(p -> p.part() == MillenniumRing.Part.RAIL)
                .findFirst().orElseThrow();
        var list = mesh();
        assertEquals(14, list.stream().filter(v -> v.kind == ARCH && v.u == 0 && v.v == -1).count());
        assertEquals(2, list.stream().filter(v -> v.kind == TRACK).map(v -> v.pos.y).distinct().count());
        for (var v : list) {
            if (v.kind == ARCH) assertEquals(1, v.pos.length(), 1e-6);
            if (v.kind == TRACK) {
                assertEquals(rail.center().length(), v.pos.x, 1e-4);
                assertTrue(Math.abs(v.pos.y) > rail.height() * .5f);
            }
        }
    }
}
