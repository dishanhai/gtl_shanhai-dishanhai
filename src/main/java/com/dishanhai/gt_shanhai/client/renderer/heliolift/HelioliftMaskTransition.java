// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.heliolift;

import com.dishanhai.gt_shanhai.mixin.HelioliftEmbeddiumRendererAccessor;
import com.dishanhai.gt_shanhai.mixin.HelioliftEmbeddiumSectionsAccessor;
import com.mojang.blaze3d.systems.RenderSystem;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSectionFlags;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSectionManager;
import me.jellysquid.mods.sodium.client.render.chunk.lists.SortedRenderLists;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher.RenderChunk;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Field;
import java.util.List;
import java.util.function.LongFunction;

/** Render-thread only. A station waits only for its own older meshes in the current terrain draw list. */
public final class HelioliftMaskTransition {
    private static final Long2ObjectOpenHashMap<Pending> STATIONS = new Long2ObjectOpenHashMap<>();
    private static ClientLevel owner;
    private static boolean embeddium;
    // Publication can happen in a formation packet. Let the render boundary restore every
    // mask and release the graphics resources if the terrain renderer cannot be observed.
    private static Throwable captureFailure;

    private HelioliftMaskTransition() {}

    static void published(ClientLevel level, BlockPos anchor, LongSet present, LongSet added) {
        if (Minecraft.getInstance().level != level) return;
        try {
            if (owner != level) {
                STATIONS.clear();
                captureFailure = null;
                owner = level;
                embeddium = ModList.get().isLoaded("embeddium");
            }
            if (captureFailure != null) return;
            long id = anchor.asLong();
            var pending = STATIONS.computeIfAbsent(id, ignored -> new Pending());
            if (embeddium) Embeddium.capture(pending, present, added);
            else pending.update(present, added, ignored -> Pending.UNSCHEDULED);
            if (pending.sections.isEmpty()) STATIONS.remove(id);
        } catch (RuntimeException | LinkageError error) {
            captureFailure = error;
        }
    }

    static void remove(ClientLevel level, BlockPos anchor) {
        if (owner == level) STATIONS.remove(anchor.asLong());
    }

    static void clear(ClientLevel level) {
        if (owner != level) return;
        STATIONS.clear();
        captureFailure = null;
        owner = null;
    }

    /** Vanilla cancels previous work before creating a new task. Capture the mesh at that boundary. */
    public static void scheduled(RenderChunk chunk) {
        if (owner == null || embeddium || STATIONS.isEmpty() || !RenderSystem.isOnRenderThread()) return;
        long section = SectionPos.asLong(chunk.getOrigin());
        var compiled = chunk.compiled.get();
        for (var pending : STATIONS.values()) pending.scheduled(section, compiled, chunk);
    }

    /** A previously hidden dirty section can return while its light data still prevents a rebuild. */
    public static void frustumChanged() {
        if (owner == null || embeddium || STATIONS.isEmpty() || !RenderSystem.isOnRenderThread()) return;
        for (var pending : STATIONS.values()) pending.visibleListChanged();
    }

    public static boolean terrainSuspended(ClientLevel level) {
        boolean active = owner == level ? embeddium : ModList.get().isLoaded("embeddium");
        return active && Embeddium.manager() == null;
    }

    public static boolean ready(ClientLevel level, BlockPos anchor) {
        if (owner != level) return true;
        if (captureFailure != null) throw new IllegalStateException("Cannot capture Heliolift terrain", captureFailure);
        if (STATIONS.isEmpty()) return true;
        long id = anchor.asLong();
        var pending = STATIONS.get(id);
        if (pending == null) return true;
        try {
            boolean ready = embeddium ? Embeddium.ready(pending) : Vanilla.ready(pending);
            if (pending.sections.isEmpty()) STATIONS.remove(id);
            return ready;
        } catch (ReflectiveOperationException | LinkageError error) {
            throw new IllegalStateException("Cannot observe Heliolift terrain uploads", error);
        }
    }

    record Previous(Object mesh, int submitted, RenderChunk source) {
        Previous(Object mesh, int submitted) { this(mesh, submitted, null); }
    }

    static final class Pending {
        static final Previous UNSCHEDULED = new Previous(null, -1);
        final Long2ObjectOpenHashMap<Previous> sections = new Long2ObjectOpenHashMap<>();
        final ReferenceOpenHashSet<Object> regions = new ReferenceOpenHashSet<>();
        private boolean inspectVanilla;

        void update(LongSet present, LongSet added, LongFunction<Previous> capture) {
            inspectVanilla = true;
            sections.keySet().retainAll(present);
            var it = added.iterator();
            while (it.hasNext()) {
                long id = it.nextLong();
                var previous = capture.apply(id);
                if (previous == null) sections.remove(id);
                else sections.put(id, previous);
            }
        }

        void scheduled(long id, Object compiled, RenderChunk source) {
            if (sections.get(id) != UNSCHEDULED) return;
            sections.put(id, new Previous(compiled, -1, source));
            inspectVanilla = true;
        }

        void visibleListChanged() {
            inspectVanilla = true;
        }

        // Sleeping sections wake on either a new compile task or a changed vanilla draw list.
        boolean inspectVanilla() {
            if (!inspectVanilla) return false;
            inspectVanilla = false;
            var it = sections.long2ObjectEntrySet().fastIterator();
            while (it.hasNext()) {
                var entry = it.next();
                var old = entry.getValue();
                var chunk = old.source;
                if (chunk == null) continue;
                var compiled = chunk.compiled.get();
                if (SectionPos.asLong(chunk.getOrigin()) != entry.getLongKey()
                        || compiled != old.mesh || compiled.hasNoRenderableLayers()) it.remove();
                else inspectVanilla = true;
            }
            return !sections.isEmpty();
        }

        boolean vanilla(long id, Object compiled, boolean dirty, boolean geometry) {
            var previous = sections.get(id);
            if (previous == null) return false;
            if (previous == UNSCHEDULED ? !dirty : previous.mesh != compiled) {
                sections.remove(id);
                return false;
            }
            // An existing VBO can still draw while a missing neighbour or light data
            // prevents scheduling its replacement. Keep checking it until it leaves the list.
            if (geometry) inspectVanilla = true;
            return geometry;
        }

        // Embeddium admits one job per section. Publishing a dirty section promotes even a pending
        // transparent sort to a full rebuild. A sort already in flight carries the old submission stamp.
        static boolean replaced(int submitted, int built, boolean rebuilding, boolean job) {
            return built - submitted > 0 || !rebuilding && !job;
        }
    }

    /** Embeddium 0.3.31 references stay isolated when only the vanilla renderer is installed. */
    static final class Embeddium {
        private static final int GEOMETRY = 1 << RenderSectionFlags.HAS_BLOCK_GEOMETRY;

        private static RenderSectionManager manager() {
            var renderer = SodiumWorldRenderer.instanceNullable();
            return renderer instanceof HelioliftEmbeddiumRendererAccessor access
                    ? access.gtShanhai$sectionManager() : null;
        }

        static void capture(Pending pending, LongSet present, LongSet added) {
            if (!(manager() instanceof HelioliftEmbeddiumSectionsAccessor access))
                throw new IllegalStateException("Embeddium terrain section accessor unavailable");
            pending.update(present, added, id -> capture(
                    access.gtShanhai$section(SectionPos.x(id), SectionPos.y(id), SectionPos.z(id))));
        }

        static Previous capture(RenderSection section) {
            if (section == null || section.isDisposed()
                    || (section.getFlags() & GEOMETRY) == 0 && section.getBuildCancellationToken() == null)
                return null;
            return new Previous(section, section.getLastSubmittedFrame());
        }

        static boolean ready(Pending pending) {
            var manager = manager();
            return manager != null && ready(pending, manager.getRenderLists());
        }

        static boolean ready(Pending pending, SortedRenderLists visible) {
            pending.regions.clear();
            var it = pending.sections.long2ObjectEntrySet().fastIterator();
            while (it.hasNext()) {
                var old = it.next().getValue();
                var section = (RenderSection) old.mesh;
                var update = section.getPendingUpdate();
                // A view-distance reload deletes regions wholesale without disposing individual sections.
                if (section.isDisposed() || section.getRegion().getSection(section.getSectionIndex()) != section
                        || Pending.replaced(old.submitted, section.getLastBuiltFrame(),
                                update != null && !update.isSort(), section.getBuildCancellationToken() != null)) {
                    it.remove();
                } else if ((section.getFlags() & GEOMETRY) != 0) {
                    pending.regions.add(section.getRegion());
                }
            }
            if (pending.regions.isEmpty()) return true;
            // Shadow passes can visit different regions. Only the active terrain list owns this draw.
            var lists = visible.iterator(false);
            while (lists.hasNext()) {
                var list = lists.next();
                if (!pending.regions.contains(list.getRegion())) continue;
                var indices = list.sectionsWithGeometryIterator(false);
                if (indices == null) continue;
                while (indices.hasNext()) {
                    var section = list.getRegion().getSection(indices.nextByteAsInt());
                    if (section == null) continue;
                    long id = SectionPos.asLong(section.getChunkX(), section.getChunkY(), section.getChunkZ());
                    var old = pending.sections.get(id);
                    if (old != null && old.mesh == section) return false;
                }
            }
            return true;
        }
    }

    private static final class Vanilla {
        private static final Field VISIBLE = field(LevelRenderer.class, "renderChunksInFrustum", "f_194297_");
        private static Field chunk;

        private static Field field(Class<?> type, String named, String srg) {
            try {
                Field field;
                try {
                    field = type.getDeclaredField(named);
                } catch (NoSuchFieldException ignored) {
                    field = type.getDeclaredField(srg);
                }
                field.setAccessible(true);
                return field;
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
        }

        static boolean ready(Pending pending) throws IllegalAccessException {
            if (!pending.inspectVanilla()) return true;
            var visible = (List<?>) VISIBLE.get(Minecraft.getInstance().levelRenderer);
            for (var info : visible) {
                if (chunk == null) chunk = field(info.getClass(), "chunk", "f_109839_");
                var section = (RenderChunk) chunk.get(info);
                long id = SectionPos.asLong(section.getOrigin());
                if (!pending.sections.containsKey(id)) continue;
                var compiled = section.getCompiledChunk();
                if (pending.vanilla(id, compiled, section.isDirty(), !compiled.hasNoRenderableLayers())) return false;
            }
            return true;
        }
    }
}
