// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class OrbitalRenderLifecycleTest {
    private record World(String dimension) {}

    @Test
    void replyAfterAnIdleSampleUsesOnlyTheClusterThatSettledTheWork() {
        var idle = new com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity.VisualState(
                net.minecraft.core.BlockPos.ZERO, 0, "stable", true, 8, 0, 8, 0, 0, 0, -1,
                63, 255, 0, -1, 0, 0, 7, 0, true, false, false, true, null);
        var reply = new OrbitalInstallationEffects.Reply(.6, .1, 1 << 31);
        var transport = OrbitalInstallationEffects.Transport.at(idle, 0, 1.0, reply);
        assertEquals(1 << 31, transport.selectedClusters());
        assertEquals(0, transport.load());
        assertEquals(0, transport.execution());
    }

    @Test
    void sameDimensionReplacementDropsOnlyOldSitesEvenWhenUnloadArrivesLate() {
        var first = new World("overworld");
        var second = new World("overworld");
        var sites = new ArrayList<String>();
        var releases = new ArrayList<List<String>>();
        var resources = new OrbitalRenderer.WorldResources<World>(() -> {
            releases.add(List.copyOf(sites));
            sites.clear();
        });
        resources.enter(first);
        sites.add("old");
        resources.enter(first);
        assertTrue(releases.isEmpty());
        resources.enter(second);
        assertTrue(sites.isEmpty());
        sites.add("new");
        resources.unload(first);
        assertEquals(List.of("new"), sites);
        resources.unload(second);
        resources.unload(second);
        resources.enter(null);
        assertEquals(List.of(List.of("old"), List.of("new")), releases);
    }

    @Test
    void changingDimensionRetainsOnlyPendingPacketsForTheIncomingWorld() {
        var first = new World("overworld");
        var next = new World("nether");
        var pending = new java.util.HashMap<String, Integer>();
        var owner = new OrbitalRenderer.WorldResources<World>(level -> pending.remove(level.dimension()));
        owner.enter(first);
        pending.put("overworld", 1);
        pending.put("nether", 2);
        owner.enter(next);
        owner.unload(first);
        assertTrue(owner.owns(next));
        assertFalse(owner.owns(new World("nether")));
        assertEquals(java.util.Map.of("nether", 2), pending);
        owner.enter(null);
        assertTrue(pending.isEmpty());
    }

    @Test
    void disabledEffectsReleaseOnceAndCanReenterSameWorld() {
        var level = new World("nether");
        var releases = new ArrayList<String>();
        var resources = new OrbitalRenderer.WorldResources<World>(() -> releases.add("released"));
        resources.enter(level);
        resources.enter(null);
        resources.enter(null);
        resources.unload(level);
        assertEquals(1, releases.size());
        resources.enter(level);
        resources.unload(level);
        assertEquals(2, releases.size());
    }

    @Test
    void failedUploadReleasesEachOwnerExactlyOnceAndDoesNotPublishABuffer() {
        for (var failure : List.of("create", "bind", "upload", "unbind")) {
            var calls = new ArrayList<String>();
            var error = assertThrows(IllegalStateException.class, () -> submit(calls, failure));
            assertEquals(failure, error.getMessage());
            assertEquals(1, calls.stream().filter("release"::equals).count(), failure);
            int allocated = failure.equals("create") ? 0 : 1;
            assertEquals(allocated, calls.stream().filter("close"::equals).count(), failure);
            assertEquals(allocated, calls.stream().filter("unbind"::equals).count(), failure);
        }
        var calls = new ArrayList<String>();
        assertEquals("buffer", submit(calls, ""));
        assertEquals(List.of("create", "bind", "upload", "release", "unbind"), calls);
    }

    private static String submit(List<String> calls, String failure) {
        return OrbitalMeshUpload.submit(() -> {
            step(calls, failure, "create");
            return "buffer";
        }, buffer -> step(calls, failure, "bind"), buffer -> {
            try {
                step(calls, failure, "upload");
            } finally {
                calls.add("release"); // Simulate VertexBuffer.upload consuming the CPU mesh.
            }
        }, () -> calls.add("release"), () -> step(calls, failure, "unbind"), buffer -> calls.add("close"));
    }

    private static void step(List<String> calls, String failure, String name) {
        calls.add(name);
        if (name.equals(failure)) throw new IllegalStateException(name);
    }
}
