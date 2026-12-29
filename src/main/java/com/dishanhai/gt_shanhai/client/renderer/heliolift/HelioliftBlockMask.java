// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.heliolift;

import com.dishanhai.gt_shanhai.api.structure.GTStructure;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftBlocks;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftControllerMachine;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftHatches;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
        var palette = new Palette(controller.getBlock(), Set.of(HelioliftHatches.blocks(layout.universal())),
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
        // A renderer reload only owns its own stations. A second structure may share the same sections.
        if (INDEX.grids.containsKey(level)) {
            var sites = INDEX.worlds.get(level);
            if (sites != null) for (long key : sites.keySet()) HelioliftMaskTransition.remove(level, BlockPos.of(key));
        } else {
            HelioliftMaskTransition.clear(level);
        }
        refresh(level, INDEX.clear(level));
    }

    /** Fixed north-facing GT grids share the terrain, block-entity, crack and outline mask. */
    public record Grid(GTStructure structure, BlockPos origin, IntFunction<Set<Block>> blocks) {}

    public static void setGrid(ClientLevel level, BlockPos controller, Direction front, Grid grid) {
        var dirty = INDEX.setGrid(level, controller, front, grid);
        refresh(level, dirty);
        var present = INDEX.grids.get(level).get(controller.asLong()).sections.keySet();
        HelioliftMaskTransition.published(level, controller, present, present);
    }

    public static void removeGrid(ClientLevel level, BlockPos controller) {
        HelioliftMaskTransition.remove(level, controller);
        refresh(level, INDEX.removeGrid(level, controller));
        if (INDEX.snapshot(level) == View.EMPTY) HelioliftMaskTransition.clear(level);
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

    /** A sparse section of 4x4x4 tiles. Empty tiles require no cell storage or hash probes. */
    private static final class Cells {
        final byte[][] tiles = new byte[64][];
        final Cell[] palette;

        Cells(Cell[] palette) { this.palette = palette; }

        private static int tile(int x, int y, int z) {
            return (y & 12) << 2 | (z & 12) | (x & 12) >> 2;
        }

        private static int offset(int x, int y, int z) {
            return (y & 3) << 4 | (z & 3) << 2 | (x & 3);
        }

        void put(int x, int y, int z, byte code) {
            int tile = tile(x, y, z);
            if (tiles[tile] == null) tiles[tile] = new byte[64];
            tiles[tile][offset(x, y, z)] = code;
        }

        Cell get(int x, int y, int z) {
            var tile = tiles[tile(x, y, z)];
            return tile == null ? null : palette[tile[offset(x, y, z)] & 255];
        }
    }

    /** The base and both optional bays are immutable once published, even in shared sections. */
    private static final class Part {
        // Zero is empty. A seven-bit key covers the controller, 16 x 4 HLL1 states and the polar anchor.
        private static final int CONTROLLER = 1;
        private static final int HATCH = 128;
        final Long2ObjectOpenHashMap<Cells> sections = new Long2ObjectOpenHashMap<>();
        final LongSet dirty = new LongOpenHashSet();
        final Cell[] codes = new Cell[256];

        Part(BlockPos controller, Direction front, Grid grid) {
            var right = front.getClockWise();
            var back = front.getOpposite();
            var structure = grid.structure;
            for (int z = 0; z < structure.depth(); z++) {
                int dz = z - grid.origin.getZ();
                for (int y = 0; y < structure.height(); y++) {
                    String row = structure.row(z, y);
                    for (int x = 0; x < row.length(); x++) {
                        char symbol = row.charAt(x);
                        if (symbol == ' ' || symbol == '.') continue;
                        if (symbol == 0 || symbol >= codes.length) throw new IllegalArgumentException("Invalid mask symbol");
                        if (codes[symbol] == null) codes[symbol] = new Cell(null, Set.copyOf(grid.blocks.apply(symbol)));
                        int dx = x - grid.origin.getX();
                        add(controller.getX() + dx * right.getStepX() + dz * back.getStepX(),
                                controller.getY() + y - grid.origin.getY(),
                                controller.getZ() + dx * right.getStepZ() + dz * back.getStepZ(), (byte) symbol);
                    }
                }
            }
        }

        Part(BlockPos center, HelioliftLayout layout, Palette palette, boolean bays) {
            int end = bays ? layout.buildSize() : layout.dockStart();
            for (int i = bays ? layout.dockStart() : 0; i < end; i++) {
                boolean hatch = layout.hatch(i);
                int code = (layout.panelKey(i) + 2) | (hatch ? HATCH : 0);
                if (codes[code] == null) codes[code] = new Cell(palette.panel.apply(i), hatch ? palette.hatches : Set.of());
                add(center.getX() + layout.x(i), center.getY() + layout.y(i), center.getZ() + layout.z(i), (byte) code);
            }
            if (!bays) {
                var core = center.offset(layout.controller());
                codes[CONTROLLER] = new Cell(null, Set.of(palette.controller));
                add(core.getX(), core.getY(), core.getZ(), (byte) CONTROLLER);
            }
        }

        private void add(int x, int y, int z, byte code) {
            long key = SectionPos.asLong(x >> 4, y >> 4, z >> 4);
            var cells = sections.get(key);
            if (cells == null) {
                cells = new Cells(codes);
                sections.put(key, cells);
                dirty.add(key);
            }
            cells.put(x, y, z, code);
            neighbours(dirty, key, x, y, z);
        }

        static void neighbours(LongSet dirty, long key, int x, int y, int z) {
            // A boundary cell also affects adjacent face culling, AO and diagonal connected textures.
            for (int sx = (x - 1) >> 4; sx <= (x + 1) >> 4; sx++)
                for (int sy = (y - 1) >> 4; sy <= (y + 1) >> 4; sy++)
                    for (int sz = (z - 1) >> 4; sz <= (z + 1) >> 4; sz++) {
                        long neighbor = SectionPos.asLong(sx, sy, sz);
                        if (neighbor != key) dirty.add(neighbor);
                    }
        }
    }

    private static final class Site {
        final HelioliftLayout layout;
        final BlockPos center;
        final Part base, bays;

        Site(BlockPos anchor, HelioliftLayout layout, Palette palette, Site previous) {
            this.layout = layout;
            center = anchor.subtract(layout.anchor());
            // Both universal layouts share the exact prefix through dockStart, including the controller.
            base = previous != null && previous.layout.universal() && layout.universal()
                    ? previous.base : new Part(center, layout, palette, false);
            bays = layout.buildSize() > layout.dockStart() ? new Part(center, layout, palette, true) : null;
        }

        void changedFrom(Site other, LongSet changed, LongSet added) {
            if (other != null && base != other.base) {
                // A replacement at the same anchor can still share panels, e.g. the legacy O hull.
                for (int i = 0; i < layout.buildSize(); i++) {
                    compare(other, changed, added, center.getX() + layout.x(i), center.getY() + layout.y(i),
                            center.getZ() + layout.z(i));
                }
                var controller = center.offset(layout.controller());
                compare(other, changed, added, controller.getX(), controller.getY(), controller.getZ());
                return;
            }
            if (other == null) {
                changed.addAll(base.dirty);
                if (added != null) added.addAll(base.sections.keySet());
            }
            if (bays != null) {
                changed.addAll(bays.dirty);
                if (added != null) added.addAll(bays.sections.keySet());
            }
        }

        private void compare(Site other, LongSet changed, LongSet added, int x, int y, int z) {
            long key = SectionPos.asLong(x >> 4, y >> 4, z >> 4);
            if (cell(key, x, y, z).equals(other.cell(key, x, y, z))) return;
            if (added != null) added.add(key);
            changed.add(key);
            Part.neighbours(changed, key, x, y, z);
        }

        private Cell cell(long key, int x, int y, int z) {
            var cells = base.sections.get(key);
            var panel = cells == null ? null : cells.get(x, y, z);
            if (panel != null || bays == null) return panel;
            var dock = bays.sections.get(key);
            return dock == null ? null : dock.get(x, y, z);
        }
    }

    private record Section(Cells cells, Section next) {}

    /** No level, registry or mutable block entity is touched by the mesher. */
    public static final class View {
        private static final View EMPTY = new View();
        private final Long2ObjectOpenHashMap<Section> sections = new Long2ObjectOpenHashMap<>();

        private View() {}

        private void include(Part part) {
            for (var entry : part.sections.long2ObjectEntrySet()) {
                long id = entry.getLongKey();
                sections.put(id, new Section(entry.getValue(), sections.get(id)));
            }
        }

        public boolean hidden(BlockPos pos, BlockState state) {
            return hidden(pos.getX(), pos.getY(), pos.getZ(), state);
        }

        private boolean hidden(int x, int y, int z, BlockState state) {
            if (this == EMPTY || state == null || state.isAir()) return false;
            long id = SectionPos.asLong(x >> 4, y >> 4, z >> 4);
            for (var section = sections.get(id); section != null; section = section.next) {
                var cell = section.cells.get(x, y, z);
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
        private final IdentityHashMap<BlockGetter, Long2ObjectOpenHashMap<Part>> grids = new IdentityHashMap<>();
        private volatile IdentityHashMap<BlockGetter, View> published = new IdentityHashMap<>();

        LongSet setGrid(BlockGetter level, BlockPos controller, Direction front, Grid grid) {
            var part = new Part(controller, front, grid);
            var previous = grids.computeIfAbsent(level, ignored -> new Long2ObjectOpenHashMap<>())
                    .put(controller.asLong(), part);
            if (previous != null) part.dirty.addAll(previous.dirty);
            publish(level, worlds.get(level));
            return part.dirty;
        }

        LongSet removeGrid(BlockGetter level, BlockPos controller) {
            var masks = grids.get(level);
            var previous = masks == null ? null : masks.remove(controller.asLong());
            if (previous == null) return LongSets.EMPTY_SET;
            if (masks.isEmpty()) grids.remove(level);
            publish(level, worlds.get(level));
            return previous.dirty;
        }

        View snapshot(BlockGetter level) {
            return published.getOrDefault(level, View.EMPTY);
        }

        LongSet sections(BlockGetter level, BlockPos anchor) {
            var site = worlds.get(level).get(anchor.asLong());
            if (site.bays == null) return site.base.sections.keySet();
            var present = new LongOpenHashSet(site.base.sections.keySet());
            present.addAll(site.bays.sections.keySet());
            return present;
        }

        LongSet set(BlockGetter level, BlockPos anchor, HelioliftLayout layout, Palette palette) {
            return set(level, anchor, layout, palette, null);
        }

        LongSet set(BlockGetter level, BlockPos anchor, HelioliftLayout layout, Palette palette, LongSet added) {
            var sites = worlds.computeIfAbsent(level, ignored -> new Long2ObjectOpenHashMap<>());
            long key = anchor.asLong();
            var previous = sites.get(key);
            if (previous != null && previous.layout == layout) return LongSets.EMPTY_SET;
            var site = new Site(anchor, layout, palette, previous);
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
            var masks = grids.get(level);
            var view = new View();
            if (masks != null) masks.values().forEach(view::include);
            if (sites != null) {
                if (sites.isEmpty()) worlds.remove(level);
                for (var site : sites.values()) {
                    view.include(site.base);
                    if (site.bays != null) view.include(site.bays);
                }
            }
            if (view.sections.isEmpty()) next.remove(level);
            else next.put(level, view);
            published = next;
        }
    }
}
