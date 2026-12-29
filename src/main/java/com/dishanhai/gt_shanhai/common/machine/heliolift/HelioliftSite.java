package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.ints.IntSets;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** The orientation is fixed by HLL1. Contacts are outside the original shell, never replacements for it. */
final class HelioliftSite {
    enum Port {
        ENERGY(Direction.EAST, new BlockPos(50, -28, 0), new BlockPos(61, 0, -34), new BlockPos(75, -35, 0)),
        FLUID(Direction.WEST, new BlockPos(-50, -28, 0), new BlockPos(-61, 0, -34), new BlockPos(-75, -35, 0)),
        MATERIAL(Direction.SOUTH, new BlockPos(-17, 0, 55), new BlockPos(0, 0, 70), new BlockPos(0, 0, 83)),
        PRODUCT(Direction.NORTH, new BlockPos(-17, 0, -55), new BlockPos(0, 0, -70), new BlockPos(0, 0, -83)),
        COMPUTER(Direction.UP, new BlockPos(-28, 50, 0), new BlockPos(-34, 61, 0), new BlockPos(-18, 81, 0));

        final Direction outside;
        private final BlockPos[] hosts;

        Port(Direction outside, BlockPos... hosts) {
            this.outside = outside;
            this.hosts = hosts;
        }

        BlockPos host(Tier tier) { return hosts[tier.ordinal()]; }
    }

    enum Reading { CLEAR, BLOCKED, UNKNOWN }
    interface Probe { Reading read(BlockPos relative, boolean lens); }
    record Optics(int open, int unknown) {}

    // Only template-relative data is shared. The legacy O shell and the universal shell reserve different cells.
    private record Footprint(IntSet lenses, Set<BlockPos> reserved, Map<Port, BlockPos> contacts) {}
    private static final Map<HelioliftLayout, Footprint> FOOTPRINTS = new ConcurrentHashMap<>();

    final ResourceLocation dimension;
    final BlockPos center;
    final HelioliftLayout layout;
    final boolean unified;
    final BlockPos anchor;
    final BlockPos controller;
    final Map<Port, BlockPos> ports;
    final Map<Long, BlockPos> chunks;
    final IntSet lenses;
    final int all;
    private final Set<BlockPos> reserved;

    static boolean packable(BlockPos center, Tier tier) {
        return Math.abs((long) center.getX()) + tier.width() / 2 <= 30_000_000L
                && Math.abs((long) center.getZ()) + tier.depth() / 2 <= 30_000_000L
                && center.equals(BlockPos.of(center.asLong()));
    }

    HelioliftSite(ResourceLocation dimension, BlockPos center, Tier tier) {
        this(dimension, center, tier, false);
    }

    HelioliftSite(ResourceLocation dimension, BlockPos center, Tier tier, boolean unified) {
        if (unified && tier != Tier.O) throw new IllegalArgumentException("Invalid universal shell");
        this.unified = unified;
        this.dimension = dimension;
        this.center = center.immutable();
        if (!packable(center, tier) || unified && !HelioliftLayout.expanded().inWorld(center))
            throw new IllegalArgumentException("Site outside world");
        layout = HelioliftLayout.of(tier);
        anchor = center.offset(layout.anchor());
        controller = center.offset(layout.controller());
        all = (1 << layout.beams().size()) - 1;
        var grid = unified ? HelioliftLayout.expanded() : layout;
        var footprint = FOOTPRINTS.computeIfAbsent(grid, HelioliftSite::footprint);
        lenses = footprint.lenses;
        reserved = footprint.reserved;
        var worldPorts = new EnumMap<Port, BlockPos>(Port.class);
        footprint.contacts.forEach((port, offset) -> worldPorts.put(port, this.center.offset(offset)));
        ports = Map.copyOf(worldPorts);

        // Preserve the first permission sample in each column, including columns used only by the bays.
        var required = new Long2ObjectOpenHashMap<BlockPos>();
        addColumns(required, layout, 0, layout.size());
        for (var beam : layout.beams()) {
            for (var path : beam.path()) {
                var pos = this.center.offset(path);
                required.putIfAbsent(ChunkPos.asLong(pos), pos);
            }
        }
        if (unified) addColumns(required, grid, grid.size(), grid.buildSize());
        chunks = Map.copyOf(required);
    }

    private void addColumns(Long2ObjectOpenHashMap<BlockPos> required, HelioliftLayout grid, int from, int to) {
        for (int i = from; i < to; i++) {
            int x = center.getX() + grid.x(i), z = center.getZ() + grid.z(i);
            long column = ChunkPos.asLong(x >> 4, z >> 4);
            if (!required.containsKey(column)) required.put(column, new BlockPos(x, center.getY() + grid.y(i), z));
        }
    }

    private static Footprint footprint(HelioliftLayout layout) {
        var tier = layout.tier();
        var contacts = new EnumMap<Port, BlockPos>(Port.class);
        var extra = new HashSet<BlockPos>();
        var tips = new IntOpenHashSet();
        for (var beam : layout.beams()) {
            tips.add(layout.find(beam.source()));
            tips.add(layout.find(beam.sink()));
            extra.addAll(beam.path());
        }
        for (var port : Port.values()) {
            var host = port.host(tier);
            int index = layout.find(host);
            var relative = host.relative(port.outside);
            if (index < 0 || !layout.material(index).equals("port") || layout.panel(index) != 0
                    || layout.find(relative) != -1 || !extra.add(relative)) throw new IllegalStateException("Invalid port");
            contacts.put(port, relative);
        }
        if (layout.universal()) {
            // Reserve both service bays, even before their installation. No other site may claim a socket.
            extra.add(layout.controller());
            extra.addAll(layout.walkway());
            for (int i = layout.size(); i < layout.buildSize(); i++) {
                if (!extra.add(new BlockPos(layout.x(i), layout.y(i), layout.z(i))))
                    throw new IllegalStateException("Conflicting universal shell cell");
            }
        }
        return new Footprint(IntSets.unmodifiable(tips), Set.copyOf(extra), Map.copyOf(contacts));
    }

    boolean fits(int minimum, int maximum) {
        return center.getY() >= layout.tier().minCenterY(minimum) && center.getY() <= layout.tier().maxCenterY(maximum);
    }

    boolean inControlRange(double x, double y, double z) {
        return anchor.distToCenterSqr(x, y, z) <= 64 || controller.distToCenterSqr(x, y, z) <= 64;
    }

    boolean publicPart(BlockPos absolute) {
        int index = layout.find(absolute.subtract(center));
        return index >= 0 && !lenses.contains(index);
    }

    private boolean contains(BlockPos relative) {
        return layout.find(relative) >= 0 || reserved.contains(relative);
    }

    boolean intersects(HelioliftSite other) {
        if (!dimension.equals(other.dimension)) return false;
        var delta = center.subtract(other.center);
        var mine = unified ? HelioliftLayout.expanded() : layout;
        var theirs = other.unified ? HelioliftLayout.expanded() : other.layout;
        if (Math.abs(delta.getX()) > (mine.buildWidth() + theirs.buildWidth() + 1) / 2
                || Math.abs(delta.getZ()) > (mine.buildDepth() + theirs.buildDepth()) / 2
                || Math.abs(delta.getY()) > (layout.tier().height() + other.layout.tier().height()) / 2) return false;
        if (delta.equals(BlockPos.ZERO)) return true;
        var probe = new BlockPos.MutableBlockPos();
        for (int i = 0; i < layout.size(); i++) {
            if (other.contains(probe.setWithOffset(delta, layout.x(i), layout.y(i), layout.z(i)))) return true;
        }
        for (var pos : reserved) if (other.contains(probe.setWithOffset(delta, pos))) return true;
        return false;
    }

    Optics observe(Probe probe) {
        return observe(probe, ignored -> {});
    }

    Optics observe(Probe probe, Consumer<HelioliftStatus.Issue> issues) {
        int open = 0, unknown = 0, bit = 1;
        for (var beam : layout.beams()) {
            var cell = beam.source();
            boolean lens = true;
            Reading state = probe.read(cell, true);
            if (state == Reading.CLEAR) {
                cell = beam.sink();
                state = probe.read(cell, true);
            }
            if (state == Reading.CLEAR) {
                lens = false;
                for (var pos : beam.path()) {
                    cell = pos;
                    state = probe.read(pos, false);
                    if (state != Reading.CLEAR) break;
                }
            }
            if (state == Reading.CLEAR) open |= bit;
            else issues.accept(new HelioliftStatus.Issue(Integer.numberOfTrailingZeros(bit),
                    state == Reading.UNKNOWN ? HelioliftStatus.Fault.UNLOADED
                            : lens ? HelioliftStatus.Fault.LENS : HelioliftStatus.Fault.BLOCKED, cell));
            if (state == Reading.UNKNOWN) unknown |= bit;
            bit <<= 1;
        }
        return new Optics(open, unknown);
    }
}
