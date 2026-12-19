package com.dishanhai.gt_shanhai.client.renderer.preview;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumMeshBudgetTest {
    private record Vertex(double x, double y, double z, float u, float v,
                          int layer, int material, int seed, int edge, int fallback) {}

    private static MillenniumMesh.Sink collect(List<Vertex> vertices) {
        return (x, y, z, u, v, layer, material, seed, edge, fallback) ->
                vertices.add(new Vertex(x, y, z, u, v, layer, material, seed, edge, fallback));
    }

    @Test
    void stagesRetainEveryAvailableFaceInOrderIncludingTheConstructionTarget() {
        var full = new ArrayList<Vertex>();
        MillenniumMesh.emitOpaque(MillenniumAssembly.plates(collect(full)));
        for (int stage = 1; stage <= 6; ++stage) {
            int layers = MillenniumRenderer.meshIndex(stage, 0);
            assertEquals(Math.min(4, stage), layers);
            var visible = new ArrayList<Vertex>();
            MillenniumMesh.emitOpaque(MillenniumAssembly.plates(collect(visible)), layers);
            assertEquals(full.stream().filter(v -> v.layer >= 4 || v.layer < layers).toList(), visible);
        }
        var core = new ArrayList<Vertex>();
        MillenniumMesh.emitCore(collect(core));
        assertEquals(0, MillenniumRenderer.meshIndex(6, 6));
        assertEquals(full.stream().filter(v -> v.material == 5).toList(), core);
        for (int part = 1; part <= 4; ++part) {
            assertEquals(4 + part, MillenniumRenderer.meshIndex(6, part));
        }
    }

    @Test
    void earlyStagesKeepTheRealLensSocketsButSkipLaterHardwareAndLightGeometry() {
        var full = new ArrayList<Vertex>();
        var early = new ArrayList<Vertex>();
        MillenniumFlux.emit(collect(full));
        MillenniumFlux.emitReceivers(collect(early), false);
        assertFalse(early.isEmpty());
        assertEquals(full.stream().filter(v -> v.material == MillenniumFlux.LENS).toList(), early);

        int[] count = {4}; // Shared corona quad
        MillenniumMesh.Sink sink = (x, y, z, u, v, layer, material, seed, edge, fallback) -> count[0]++;
        MillenniumMesh.emitOpaque(sink);
        MillenniumSwarm.emit(sink);
        MillenniumSwarm.emitEscorts(sink);
        MillenniumStabilizers.emit(sink);
        MillenniumFlux.emit(sink);
        MillenniumFlux.emitBands(sink);
        MillenniumFlux.emitHarvest(sink);
        MillenniumShelter.emit(sink);
        MillenniumShelter.emitBarrier(sink);
        int previous = count[0];
        count[0] = 4 + early.size();
        MillenniumMesh.emitOpaque(sink, 1);
        int first = count[0];
        count[0] = 4;
        MillenniumMesh.emitCore(sink);
        assertTrue(count[0] < first && first < previous);
        System.out.printf("Hull and light vertices: full=%d I=%d core=%d%n", previous, first, count[0]);
    }
}
