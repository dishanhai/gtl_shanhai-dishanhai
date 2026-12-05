package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology.Kind;
import org.junit.jupiter.api.Test;

import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class OrbitalSurfaceLodTest {
    @Test
    void distantLodRetainsEveryShellPanelAndComputationCluster() {
        var topology = OrbitalEffectTopology.get();
        for (var kind : new Kind[]{Kind.DYSON_SHELL_SURFACE, Kind.COMPUTE_CLUSTER}) {
            var groups = new HashSet<Integer>();
            int[] ranks = new int[32];
            var faces = topology.surfaces(kind);
            for (var face : faces) {
                int rank = OrbitalInstallationEffects.sampleRank(face);
                ranks[rank]++;
                if (rank == 0) groups.add(face.index());
            }
            assertEquals(topology.anchors(kind).size(), groups.size(), kind.name());
            for (int count : ranks) assertTrue(count > faces.size() / 64 && count < faces.size() / 16);
        }
    }
}
