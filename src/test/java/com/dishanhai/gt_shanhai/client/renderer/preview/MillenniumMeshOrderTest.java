package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MillenniumMeshOrderTest {
    private record Vertex(double x, double y, double z, float u, float v,
                          int layer, int material, int seed, int edge, int fallback) {}

    private static List<Vertex> layer(int index) {
        var vertices = new ArrayList<Vertex>();
        MillenniumMesh.emitLayer((x, y, z, u, v, layer, material, seed, edge, fallback) ->
                vertices.add(new Vertex(x, y, z, u, v, layer, material, seed, edge, fallback)), index);
        return vertices;
    }

    @Test
    void opaqueBatchMatchesStablePartitionOfEveryOriginalVertex() {
        var expected = new ArrayList<Vertex>();
        var interiors = new ArrayList<List<Vertex>>();
        for (int i = 0; i < 4; i++) {
            var inner = new ArrayList<Vertex>();
            for (var vertex : layer(i)) {
                if (vertex.material == 1 || vertex.material == 8) inner.add(vertex);
                else expected.add(vertex);
            }
            interiors.add(inner);
        }
        expected.addAll(layer(4));
        for (var inner : interiors.reversed()) expected.addAll(inner);

        int[] cursor = {0};
        MillenniumMesh.emitOpaque((x, y, z, u, v, layer, material, seed, edge, fallback) -> {
            int i = cursor[0]++;
            var actual = new Vertex(x, y, z, u, v, layer, material, seed, edge, fallback);
            assertEquals(expected.get(i), actual, () -> "Opaque vertex " + i);
        });
        assertEquals(expected.size(), cursor[0]);
    }

    @Test
    void loadingAndFallbackKeepInterleavedFacesAndBothSideBands() {
        for (int i = 0; i < 4; i++) {
            var vertices = layer(i);
            int cursor = 0, panelIndex = 0;
            for (var panel : MillenniumGeometry.LAYERS.get(i).panels()) {
                int seed = panelIndex++ * 73 & 255;
                int outside = panel.hub() ? 3 : 0;
                int inside = panel.hub() ? 8 : 1;
                for (int j = 0; j < panel.corners().size(); j++) {
                    for (int k = 0; k < 18; k++) {
                        var vertex = vertices.get(cursor++);
                        assertEquals(i, vertex.layer);
                        assertEquals(seed, vertex.seed);
                        assertEquals(k < 3 ? outside : k < 6 ? inside : k < 12 ? 7 : 2, vertex.material);
                    }
                }
            }
            assertEquals(vertices.size(), cursor);
        }
    }
}
