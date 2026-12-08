// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OrbitalGalaxySelectionTest {
    @Test
    void densityKeepsAllClusterMembersAndUsesNestedOriginalGalaxyIds() {
        var scene = new OrbitalCosmicScene(-9049056397827770569L);
        var selection = new OrbitalGalaxySelection(scene);
        var repeated = new OrbitalGalaxySelection(scene);

        assertEquals(scene.galaxies.size(), selection.count(0));
        for (int rank = 0; rank < scene.galaxies.size(); rank++) {
            int id = selection.id(rank);
            assertEquals(id, repeated.id(rank));
            assertEquals(rank, selection.rank(id));
            if (rank < scene.primaryCount) assertEquals(rank, id);
        }
        for (int detail = 1; detail <= 4; detail++) {
            int previousCount = selection.count(detail - 1);
            int count = selection.count(detail);
            assertTrue(count < previousCount);
            assertTrue(count > scene.primaryCount);
            assertEquals((float) count, selection.cutoff(detail));
            assertTrue(selection.cutoff(detail - .5f) > count);
            assertTrue(selection.cutoff(detail - .5f) < previousCount);
            assertTrue(selection.fadeWidth(count) <= count - scene.primaryCount);
        }
        assertEquals(0f, selection.fadeWidth(scene.galaxies.size()));
    }
}
