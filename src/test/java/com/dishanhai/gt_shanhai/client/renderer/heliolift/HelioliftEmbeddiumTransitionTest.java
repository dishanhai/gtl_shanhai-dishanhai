// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.heliolift;

import com.dishanhai.gt_shanhai.client.renderer.heliolift.HelioliftMaskTransition.Embeddium;
import com.dishanhai.gt_shanhai.client.renderer.heliolift.HelioliftMaskTransition.Pending;
import it.unimi.dsi.fastutil.longs.LongSet;
import me.jellysquid.mods.sodium.client.render.chunk.ChunkUpdateType;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSectionFlags;
import me.jellysquid.mods.sodium.client.render.chunk.lists.SortedRenderLists;
import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
import me.jellysquid.mods.sodium.client.util.task.CancellationToken;
import net.minecraft.core.SectionPos;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HelioliftEmbeddiumTransitionTest {
    private int frame = 1;

    private SortedRenderLists list(RenderSection... sections) {
        var builder = new SortedRenderLists.Builder(frame++);
        for (var section : sections) builder.add(section);
        return builder.build();
    }

    // Real section and sorted terrain list. Supply the mesh flags without allocating GL buffers.
    private static RenderSection geometry(RenderRegion region, int x, int y, int z, int flags) {
        var section = new RenderSection(region, x, y, z) {
            @Override public int getFlags() { return flags; }
        };
        section.setLastSubmittedFrame(8);
        section.setLastBuiltFrame(7);
        section.setPendingUpdate(ChunkUpdateType.REBUILD);
        region.addSection(section);
        return section;
    }

    @Test
    void rebuildingTheViewDistanceDiscardsARegionWithoutDisposingItsSections() {
        var region = new RenderRegion(-1, 0, 4, null);
        var site = geometry(region, -2, 1, 33, 1 << RenderSectionFlags.HAS_BLOCK_GEOMETRY);
        var wait = new Pending();
        var keys = LongSet.of(SectionPos.asLong(-2, 1, 33));
        wait.update(keys, keys, k -> Embeddium.capture(site));
        assertFalse(Embeddium.ready(wait, list(site)));
        region.delete(null);
        assertFalse(site.isDisposed());
        assertNull(region.getSection(site.getSectionIndex()));
        assertTrue(Embeddium.ready(wait, list()));
        assertTrue(wait.sections.isEmpty());
        assertTrue(wait.regions.isEmpty());
    }

    @Test
    void onlyThisStationsOldDrawnGeometryDelaysTheSwitch() {
        var region = new RenderRegion(-1, 0, 4, null);
        var site = geometry(region, -2, 1, 33, 1 << RenderSectionFlags.HAS_BLOCK_GEOMETRY);
        var terrain = geometry(region, -1, 1, 33, 1 << RenderSectionFlags.HAS_BLOCK_GEOMETRY);
        var entity = geometry(region, -2, 1, 34, 1 << RenderSectionFlags.HAS_BLOCK_ENTITIES);
        var wait = new Pending();
        var keys = LongSet.of(SectionPos.asLong(-2, 1, 33));
        wait.update(keys, keys, k -> Embeddium.capture(site));
        assertTrue(Embeddium.ready(wait, list()));
        assertTrue(Embeddium.ready(wait, list(terrain)));
        assertTrue(Embeddium.ready(wait, list(entity)));
        assertFalse(Embeddium.ready(wait, list(site, terrain)));
        var reuse = new RenderRegion(-1, 0, 4, null);
        var newSite = geometry(reuse, -2, 1, 33, 1 << RenderSectionFlags.HAS_BLOCK_GEOMETRY);
        assertTrue(Embeddium.ready(wait, list(newSite)));
        site.setLastBuiltFrame(8);
        assertFalse(Embeddium.ready(wait, list(site)));
        site.setBuildCancellationToken(new CancellationToken() {
            @Override public boolean isCancelled() { return false; }
            @Override public void setCancelled() {}
        });
        site.setLastSubmittedFrame(9);
        site.setPendingUpdate(null);
        assertFalse(Embeddium.ready(wait, list(site)));
        site.setLastBuiltFrame(9);
        site.setBuildCancellationToken(null);
        site.setPendingUpdate(ChunkUpdateType.REBUILD);
        assertTrue(Embeddium.ready(wait, list(site, terrain)));
        assertTrue(wait.sections.isEmpty());
        assertNull(Embeddium.capture(null));
        assertNull(Embeddium.capture(entity));
        assertTrue(Embeddium.ready(wait, list(site)));
        wait.update(keys, keys, k -> Embeddium.capture(site));
        site.delete();
        assertTrue(Embeddium.ready(wait, list(site)));
        assertTrue(wait.sections.isEmpty());
        assertNull(Embeddium.capture(site));
    }
}
