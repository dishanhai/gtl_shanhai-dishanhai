// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftBlocks;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftControllerMachine;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftHatches;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import it.unimi.dsi.fastutil.shorts.Short2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.IntFunction;

/** Render-only replacement. A section builder reads one immutable view for its entire meshing job. */
public final class HelioliftBlockMask {
    private static final Index INDEX = new Index();

    private HelioliftBlockMask() {}

    /** Resolve all registry data and publish the immutable mesher view on the render thread. */
    public static void set(ClientLevel level, BlockPos anchor, HelioliftLayout layout) {
        var controller = layout.universal() ? HelioliftControllerMachine.universal()
                : HelioliftControllerMachine.definition(layout.tier());
        var palette = new Palette(controller.getBlock(), Set.of(HelioliftHatches.blocks()),
                i -> HelioliftBlocks.state(layout, i));
        var added = new LongOpenHashSet();
        var dirty = INDEX.set(level, anchor, layout, palette, added);
        if (dirty.isEmpty()) return;
        refresh(level, dirty);
        HelioliftMaskTransition.published(level, anchor, INDEX.sections(level, anchor), added);
    }

    public static void remove(ClientLevel level, BlockPos anchor) {
        HelioliftMaskTransition.remove(level, anchor);
        refresh(level, INDEX.remove(level, anchor));
    }

    public static void clear(ClientLevel level) {
        HelioliftMaskTransition.clear(level);
        refresh(level, INDEX.clear(level));
    }

    private static void refresh(ClientLevel level, LongSet sections) {
        if (sections.isEmpty()) return;
        var game = Minecraft.getInstance();
        // During a terrain reset there is no mesh to invalidate. Embeddium forwards
        // setSectionDirty to its section manager without checking that it exists.
        if (game.level != level || HelioliftMaskTransition.terrainSuspended(level)) return;
        var it = sections.iterator();
        while (it.hasNext()) {
            long section = it.nextLong();
            int x = SectionPos.x(section), y = SectionPos.y(section), z = SectionPos.z(section);
            // ClientLevel.hasChunk also accepts missing columns. Vanilla wraps those coordinates into its view.
            if (y >= level.getMinSection() && y < level.getMaxSection() && level.getChunkSource().getChunkNow(x, z) != null)
                game.levelRenderer.setSectionDirty(x, y, z);
        }
    }

    public static boolean hidden(ClientLevel level, BlockPos pos) {
        var view = snapshot(level);
        if (view == View.EMPTY) return false;
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk != null && view.hidden(pos, chunk.getBlockState(pos));
    }

    public static View snapshot(BlockGetter level) {
        return INDEX.snapshot(level);
    }

    // Exact states for panels (including the polar anchor), block identity for GT's mutable facing/tick flags.
    record Palette(Block controller, Set<Block> hatches, IntFunction<BlockState> panel) {}

    private record Cell(BlockState panel, Set<Block> alternatives) {
        boolean matches(BlockState actual) {
            return actual == panel || alternatives.contains(actual.getBlock());
        }
    }

    private static short local(int x, int y, int z) {
        return (short) ((x & 15) << 8 | (y & 15) << 4 | (z & 15));
    }

    private static final class Site {
        final HelioliftLayout layout;
        final Long2ObjectOpenHashMap<Short2ObjectOpenHashMap<Cell>> sections = new Long2ObjectOpenHashMap<>();

        Site(BlockPos anchor, HelioliftLayout layout, Palette palette) {
            this.layout = layout;
            var center = anchor.subtract(layout.anchor());
            var panels = new IdentityHashMap<BlockState, Cell>();
            for (int i = 0; i < layout.buildSize(); i++) {
                var state = palette.panel.apply(i);
                var cell = layout.hatch(i) ? new Cell(state, palette.hatches)
                        : panels.computeIfAbsent(state, s -> new Cell(s, Set.of()));
                add(center.getX() + layout.x(i), center.getY() + layout.y(i), center.getZ() + layout.z(i), cell);
            }
            var core = center.offset(layout.controller());
            add(core.getX(), core.getY(), core.getZ(), new Cell(null, Set.of(palette.controller)));
        }

        private void add(int x, int y, int z, Cell cell) {
            long key = SectionPos.asLong(x >> 4, y >> 4, z >> 4);
            sections.computeIfAbsent(key, ignored -> new Short2ObjectOpenHashMap<>()).put(local(x, y, z), cell);
        }

        /** A changed boundary cell also affects adjacent face culling, AO and diagonal connected textures. */
        void changedFrom(Site other, LongSet changed, LongSet added) {
            for (var section : sections.long2ObjectEntrySet()) {
                long id = section.getLongKey();
                var before = other == null ? null : other.sections.get(id);
                boolean direct = false;
                var it = section.getValue().short2ObjectEntrySet().fastIterator();
                while (it.hasNext()) {
                    var entry = it.next();
                    short key = entry.getShortKey();
                    if (before != null && entry.getValue().equals(before.get(key))) continue;
                    // AO neighbours still need remeshing but cannot draw an old panel of their own.
                    if (added != null && !direct) {
                        added.add(id);
                        direct = true;
                    }
                    int x = (SectionPos.x(id) << 4) + (key >> 8);
                    int y = (SectionPos.y(id) << 4) + (key >> 4 & 15);
                    int z = (SectionPos.z(id) << 4) + (key & 15);
                    for (int sx = (x - 1) >> 4; sx <= (x + 1) >> 4; sx++)
                        for (int sy = (y - 1) >> 4; sy <= (y + 1) >> 4; sy++)
                            for (int sz = (z - 1) >> 4; sz <= (z + 1) >> 4; sz++)
                                changed.add(SectionPos.asLong(sx, sy, sz));
                }
            }
        }
    }

    private record Section(Short2ObjectOpenHashMap<Cell> cells, Section next) {}

    /** No level, registry or mutable block entity is touched by the mesher. */
    public static final class View {
        private static final View EMPTY = new View();
        private final Long2ObjectOpenHashMap<Section> sections = new Long2ObjectOpenHashMap<>();

        private View() {}

        public boolean hidden(BlockPos pos, BlockState state) {
            return hidden(pos.getX(), pos.getY(), pos.getZ(), state);
        }

        private boolean hidden(int x, int y, int z, BlockState state) {
            if (this == EMPTY || state == null || state.isAir()) return false;
            long id = SectionPos.asLong(x >> 4, y >> 4, z >> 4);
            for (var section = sections.get(id); section != null; section = section.next) {
                var cell = section.cells.get(local(x, y, z));
                if (cell != null && cell.matches(state)) return true;
            }
            return false;
        }

        /** Only the return value of a render-region query changes. The world's states and light arrays stay intact. */
        public BlockState mesh(BlockState state, int x, int y, int z) {
            return hidden(x, y, z, state) ? Blocks.AIR.defaultBlockState() : state;
        }
    }

    /** Single render-thread writer. Publish a complete replacement before queuing any section rebuilds. */
    static final class Index {
        private final IdentityHashMap<BlockGetter, Long2ObjectOpenHashMap<Site>> worlds = new IdentityHashMap<>();
        private volatile IdentityHashMap<BlockGetter, View> published = new IdentityHashMap<>();

        View snapshot(BlockGetter level) {
            return published.getOrDefault(level, View.EMPTY);
        }

        LongSet sections(BlockGetter level, BlockPos anchor) {
            return worlds.get(level).get(anchor.asLong()).sections.keySet();
        }

        LongSet set(BlockGetter level, BlockPos anchor, HelioliftLayout layout, Palette palette) {
            return set(level, anchor, layout, palette, null);
        }

        LongSet set(BlockGetter level, BlockPos anchor, HelioliftLayout layout, Palette palette, LongSet added) {
            var sites = worlds.computeIfAbsent(level, ignored -> new Long2ObjectOpenHashMap<>());
            long key = anchor.asLong();
            var previous = sites.get(key);
            if (previous != null && previous.layout == layout) return LongSets.EMPTY_SET;
            var site = new Site(anchor, layout, palette);
            sites.put(key, site);
            var dirty = new LongOpenHashSet();
            site.changedFrom(previous, dirty, added);
            if (previous != null) previous.changedFrom(site, dirty, null);
            publish(level, sites);
            return dirty;
        }

        LongSet remove(BlockGetter level, BlockPos anchor) {
            var sites = worlds.get(level);
            var previous = sites == null ? null : sites.remove(anchor.asLong());
            if (previous == null) return LongSets.EMPTY_SET;
            var dirty = new LongOpenHashSet();
            previous.changedFrom(null, dirty, null);
            publish(level, sites);
            return dirty;
        }

        LongSet clear(BlockGetter level) {
            var sites = worlds.get(level);
            if (sites == null) return LongSets.EMPTY_SET;
            var dirty = new LongOpenHashSet();
            for (var site : sites.values()) site.changedFrom(null, dirty, null);
            sites.clear();
            publish(level, sites);
            return dirty;
        }

        private void publish(BlockGetter level, Long2ObjectOpenHashMap<Site> sites) {
            var next = new IdentityHashMap<>(published);
            if (sites.isEmpty()) {
                worlds.remove(level);
                next.remove(level);
            } else {
                var view = new View();
                for (var site : sites.values()) {
                    for (var entry : site.sections.long2ObjectEntrySet()) {
                        long id = entry.getLongKey();
                        view.sections.put(id, new Section(entry.getValue(), view.sections.get(id)));
                    }
                }
                next.put(level, view);
            }
            published = next;
        }
    }
}
