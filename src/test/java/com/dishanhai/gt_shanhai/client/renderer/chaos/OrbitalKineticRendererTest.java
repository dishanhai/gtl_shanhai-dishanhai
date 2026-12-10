package com.dishanhai.gt_shanhai.client.renderer.chaos;

import net.minecraft.server.packs.resources.ResourceProvider;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

class OrbitalKineticRendererTest {
    @Test void sharesOneUploadPerFrameAndCoversTheOtherVisibleMeshBeforeUpgrading() {
        var slots = new OrbitalKineticRenderer.Residency();
        int[] groups = {-1, 0, 0, 3};
        slots.beginFrame();
        assertEquals(2, slots.request(groups));
        slots.installed(2);
        assertEquals(-1, slots.request(new int[]{6}));
        assertEquals(2, slots.drawable(0));
        assertEquals(-1, slots.drawable(3));
        slots.beginFrame();
        assertEquals(5, slots.request(groups));
        slots.installed(5);
        slots.beginFrame();
        assertEquals(0, slots.request(groups));
        slots.installed(0);
        assertEquals(0, slots.drawable(0));
        assertEquals(2, slots.drawable(1), "an unavailable LOD may not borrow a finer mesh");
    }

    @Test void skipsInvisibleAndFailedGroupsUntilClearingTheGeneration() {
        var slots = new OrbitalKineticRenderer.Residency();
        slots.beginFrame();
        assertEquals(-1, slots.request(new int[]{-1, -1}));
        assertEquals(11, slots.request(new int[]{9}));
        slots.failed(11);
        slots.beginFrame();
        assertEquals(10, slots.request(new int[]{9}));
        slots.installed(10);
        assertEquals(10, slots.drawable(9));
        assertEquals(-1, slots.drawable(6), "cannot borrow another mesh family");

        slots.clear();
        assertEquals(-1, slots.drawable(9));
        assertEquals(-1, slots.request(new int[]{9}), "no upload while the frame is retired");
        slots.beginFrame();
        assertEquals(11, slots.request(new int[]{9}), "the new atlas generation may retry");
    }

    @Test void missingPackGeometryFallsBackToBuiltinsOnTheCpuWorker() throws Exception {
        ResourceProvider missing = id -> Optional.empty();
        try (var worker = Executors.newSingleThreadExecutor()) {
            var prepared = worker.submit(() -> OrbitalKineticRenderer.readPack(missing)).get();
            assertFalse(prepared.nodes().isEmpty());
            assertFalse(prepared.couplings().isEmpty());
            assertFalse(prepared.materials().isEmpty());
            assertTrue(prepared.geometry().length >= 3);
            for (var mesh : prepared.geometry()) {
                assertTrue(mesh.vertices() > 0);
                assertTrue(mesh.firstEmissive() >= 0 && mesh.firstEmissive() <= mesh.vertices());
                assertEquals(0, mesh.firstEmissive() % 3);
            }
        }
    }
}
