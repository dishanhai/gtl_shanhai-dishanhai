package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.MachineEditAccess;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Cache addresses, not evidence. Read the exact states from loaded sections immediately before
 * payment, including writes that do not fire a block event. No tickets, chunk loads or per-cell BEs.
 */
final class HelioliftInspection {
    private static final Map<HelioliftLayout.Tier, BlockState[]> STATES = new EnumMap<>(HelioliftLayout.Tier.class);
    enum Condition { UNCHECKED, BUDGET, BOUNDS, OWNER, UNLOADED, SHELL, READY, DISABLED, RECOVERY, FROZEN }
    private record Section(int y, int[] cells) {}
    private record Column(BlockPos sample, Section[] sections) {}

    final HelioliftSite site;
    final List<HelioliftStatus.Issue> issues = new ArrayList<>(8);
    final HelioliftObservation observation = new HelioliftObservation();
    final HelioliftIndustrialObservation industrial = new HelioliftIndustrialObservation();
    private final BlockState[] expected;
    private final Column[] columns;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private final HelioliftSite.Probe rays = this::beam;
    private ServerLevel inspecting;
    Condition condition = Condition.UNCHECKED;
    int mask;
    int unknown;

    HelioliftInspection(HelioliftSite site) {
        this.site = site;
        var layout = site.layout;
        expected = STATES.computeIfAbsent(layout.tier(), tier -> {
            var states = new BlockState[layout.paletteSize()];
            for (int i = 0; i < layout.size(); i++) {
                int key = layout.panelKey(i);
                if (states[key] == null) states[key] = HelioliftBlocks.state(layout, i);
            }
            return states;
        });
        // A column spans at most the height of the shell. Address its sections directly, including negative Y.
        int radius = layout.tier().height() / 2;
        int bottom = (site.center.getY() - radius) >> 4;
        int height = ((site.center.getY() + radius) >> 4) - bottom + 1;
        var index = new Long2ObjectOpenHashMap<Cells[]>(site.chunks.size());
        for (long column : site.chunks.keySet()) index.put(column, new Cells[height]);
        for (int i = 0; i < layout.size(); i++) {
            if (site.lenses.contains(i)) continue;
            int x = site.center.getX() + layout.x(i), y = site.center.getY() + layout.y(i), z = site.center.getZ() + layout.z(i);
            var column = index.get(ChunkPos.asLong(x >> 4, z >> 4));
            int section = (y >> 4) - bottom;
            if (column[section] == null) column[section] = new Cells();
            column[section].add(pack(layout.panelKey(i), x, y, z));
        }
        var grouped = new ArrayList<Column>(site.chunks.size());
        site.chunks.forEach((chunk, pos) -> {
            var sections = index.get(chunk.longValue());
            var slices = new ArrayList<Section>();
            for (int i = 0; i < sections.length; i++) {
                var cells = sections[i];
                if (cells != null) slices.add(new Section(bottom + i, Arrays.copyOf(cells.entries, cells.count)));
            }
            grouped.add(new Column(pos, slices.toArray(Section[]::new)));
        });
        columns = grouped.toArray(Column[]::new);
        reset(Condition.UNCHECKED);
    }

    // The high bits select an expected state. The low twelve bits select a voxel inside its section.
    static int pack(int key, int x, int y, int z) {
        return (key << 12) | (x & 15) << 8 | (y & 15) << 4 | (z & 15);
    }

    private static final class Cells {
        int[] entries = new int[16];
        int count;
        void add(int entry) {
            if (count == entries.length) entries = Arrays.copyOf(entries, count * 2);
            entries[count++] = entry;
        }
    }

    static LevelChunk chunk(ServerLevel level, BlockPos pos) {
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
    }

    static boolean access(ServerPlayer owner, ServerLevel level, BlockPos pos) {
        return owner != null && owner.isAlive() && owner.connection != null && owner.connection.isAcceptingMessages()
                && !owner.isSpectator() && level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos)
                && chunk(level, pos) != null && MachineEditAccess.allowed(owner, level, pos);
    }

    static boolean formed(ServerLevel level, ServerPlayer owner, HelioliftSite site) {
        if (!access(owner, level, site.controller)) return false;
        var machine = HelioliftControllerMachine.loaded(chunk(level, site.controller), site.controller, site.layout);
        return machine != null && machine.unified() == site.unified && machine.isFormed()
                && !machine.getMultiblockState().hasError();
    }

    static boolean anchor(ServerLevel level, HelioliftSite site) {
        return anchor(level, site.anchor, site.layout);
    }

    static boolean anchor(ServerLevel level, BlockPos pos, HelioliftLayout layout) {
        var chunk = chunk(level, pos);
        if (chunk == null) return false;
        // CHECK can promote a pending block-entity tag after chunk load. Never create a missing anchor.
        var entity = chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK);
        return entity instanceof HelioliftAnchorEntity beacon && !beacon.isRemoved()
                && chunk.getBlockEntityNbt(pos) == null
                && beacon.getType() == HelioliftBlocks.ANCHOR.get() && beacon.getLevel() == level
                && beacon.getBlockPos().equals(pos) && beacon.layout() == layout
                && chunk.getBlockState(pos) == beacon.getBlockState();
    }

    void invalidate() {
        observation.invalidate();
        industrial.invalidate();
    }

    void idle(long tick, HelioliftLedger.Station station, Condition reason) {
        observation.idle(tick, reason, site.all, reason == Condition.UNCHECKED);
        if (station.industry.selected() >= 0) industrial.idle(tick, station, reason);
    }

    void reset(Condition reason) {
        issues.clear();
        condition = reason;
        unknown = site.all;
        mask = 0;
    }

    boolean inspect(ServerLevel level, ServerPlayer player) {
        reset(Condition.UNCHECKED);
        if (level == null || !level.dimension().location().equals(site.dimension)
                || level.captureBlockSnapshots || level.restoringBlockSnapshots) return fail(Condition.UNLOADED);
        if (player == null) return fail(Condition.OWNER);
        var border = level.getWorldBorder();
        int dx = site.unified ? HelioliftLayout.expanded().buildWidth() / 2 : site.layout.tier().width() / 2;
        int dz = site.unified ? HelioliftLayout.expanded().buildDepth() / 2 : site.layout.tier().depth() / 2;
        if (!site.fits(level.getMinBuildHeight(), level.getMaxBuildHeight())
                || site.center.getX() - dx < border.getMinX() || site.center.getX() + dx + 1 > border.getMaxX()
                || site.center.getZ() - dz < border.getMinZ() || site.center.getZ() + dz + 1 > border.getMaxZ())
            return fail(Condition.BOUNDS);
        for (var column : columns) {
            var chunk = chunk(level, column.sample);
            if (chunk == null) return fail(Condition.UNLOADED);
            if (!MachineEditAccess.allowed(player, level, column.sample)) return fail(Condition.OWNER);
            for (var slice : column.sections) {
                var section = chunk.getSection(level.getSectionIndexFromSectionY(slice.y));
                if (section.hasOnlyAir()) return fail(Condition.SHELL);
                for (int entry : slice.cells) {
                    if (section.getBlockState((entry >>> 8) & 15, (entry >>> 4) & 15, entry & 15) != expected[entry >>> 12])
                        return fail(Condition.SHELL);
                }
            }
        }
        if (!anchor(level, site) || site.unified && !formed(level, player, site)) return fail(Condition.SHELL);
        if (!access(player, level, site.anchor)) return fail(Condition.OWNER);
        inspecting = level;
        try {
            var optics = site.observe(rays, issues::add);
            mask = optics.open();
            unknown = optics.unknown();
            condition = Condition.READY;
            return true;
        } finally {
            inspecting = null;
        }
    }

    private boolean fail(Condition reason) {
        reset(reason);
        return false;
    }

    private HelioliftSite.Reading beam(BlockPos offset, boolean lens) {
        cursor.setWithOffset(site.center, offset);
        var chunk = chunk(inspecting, cursor);
        if (chunk == null) return HelioliftSite.Reading.UNKNOWN;
        var state = chunk.getBlockState(cursor);
        boolean clear = lens ? state == expected[site.layout.panelKey(site.layout.find(offset))]
                : state.isAir() && state.getFluidState().isEmpty();
        return clear ? HelioliftSite.Reading.CLEAR : HelioliftSite.Reading.BLOCKED;
    }
}
