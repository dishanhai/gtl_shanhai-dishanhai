package com.dishanhai.gt_shanhai.common.machine.heliolift;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

import java.util.BitSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** A resumable pass over the immutable blueprint. No world or chunk tickets are retained here. */
public final class HelioliftConstruction {
    static final int CHECKS = 1536, WRITES = 192;
    static final int BEAM_PATH = -1, WALKWAY_PATH = -2, BAY_PATH = -3;

    private static final class Bays {
        static final HelioliftLayout FULL = HelioliftLayout.expanded();
        static final List<BlockPos> CELLS = IntStream.range(FULL.dockStart(), FULL.buildSize())
                .mapToObj(i -> new BlockPos(FULL.x(i), FULL.y(i), FULL.z(i))).toList();
    }

    /** Without the expansion key GT requires every optional panel position to be empty, including the key. */
    public static List<BlockPos> reservedBays(HelioliftLayout layout) {
        return layout.universal() && layout.buildSize() == layout.dockStart() ? Bays.CELLS : List.of();
    }

    enum Phase { SCAN, PLACE, VERIFY }

    enum Result {
        PRESENT, PENDING_ANCHOR, AVAILABLE, PLACED,
        BOUNDS, UNLOADED, OCCUPIED, PATH, WALKWAY, DENIED, CHANGED, FROZEN, ERROR
    }

    @FunctionalInterface
    interface Site {
        Result visit(BlockPos pos, int index, boolean write);
    }

    final HelioliftLayout layout;
    final BlockPos center, controller;
    final boolean build;
    private final List<BlockPos> paths;
    private final int beamCells, bayStart;
    private final BitSet existing;
    private final Long2ObjectOpenHashMap<BlockPos> chunks = new Long2ObjectOpenHashMap<>();
    private Phase phase = Phase.SCAN;
    private int cursor, placed;
    private BlockPos position;
    private Result failure;
    private boolean complete, pendingAnchor;

    HelioliftConstruction(HelioliftLayout layout, BlockPos center, boolean build) {
        this.layout = layout;
        this.center = position = center.immutable();
        controller = center.offset(layout.controller());
        this.build = build;
        existing = new BitSet(blocks());
        var air = new LinkedHashSet<BlockPos>();
        layout.beams().forEach(beam -> air.addAll(beam.path()));
        beamCells = air.size();
        air.addAll(layout.walkway());
        bayStart = air.size();
        paths = Stream.concat(air.stream(), reservedBays(layout).stream()).map(this.center::offset).toList();
    }

    Phase phase() { return phase; }
    int progress() { return cursor; }
    // The platform and controller follow the original HLL1 indices, preserving the saved blueprint.
    int blocks() { return layout.buildSize() + 1; }
    int total() { return phase == Phase.PLACE ? blocks() - 1 : blocks() + paths.size(); }
    int existing() { return existing.cardinality() - (pendingAnchor ? 1 : 0); }
    BitSet installed() { return (BitSet) existing.clone(); }
    int placed() { return placed; }
    BlockPos position() { return position; }
    Result failure() { return failure; }
    boolean complete() { return complete; }

    // The verification pass spans ticks. Only a change behind its cursor invalidates a completed check.
    void changed(BlockPos pos) {
        if (failure != null || complete || phase != Phase.VERIFY) return;
        int index = pos.equals(controller) ? layout.buildSize() : layout.findBuild(pos.subtract(center));
        int anchor = layout.anchorIndex();
        if (index < 0 || index == anchor || (index < anchor ? index : index - 1) >= cursor) return;
        position = pos.immutable();
        failure = Result.CHANGED;
    }

    void unloaded(long chunk) {
        BlockPos affected = chunks.get(chunk);
        if (failure != null || complete || affected == null) return;
        position = affected;
        failure = Result.UNLOADED;
    }

    boolean mayRestoreAnchor() {
        return failure == null && !complete && phase == Phase.VERIFY && cursor == total() - 1;
    }

    boolean mayPromoteAnchor() {
        return mayRestoreAnchor() && (pendingAnchor || !existing.get(layout.anchorIndex()));
    }

    private int pathIndex(int offset) {
        if (offset >= bayStart) return BAY_PATH;
        return offset < beamCells ? BEAM_PATH : WALKWAY_PATH;
    }

    private boolean stillPresent(Site site, BlockPos pos, int index) {
        var result = site.visit(pos, index, false);
        if (failure != null) return false;
        if (result == Result.PRESENT) return true;
        position = pos;
        failure = result == Result.AVAILABLE ? Result.CHANGED : result;
        return false;
    }

    // GT hatches do not notify HelioliftPart.onRemove. Revisit the sockets across the final
    // batch boundary and again after synchronous anchor placement listeners.
    private Result recheckHatches(Site site) {
        for (int index : layout.hatchIndices()) {
            var pos = center.offset(layout.x(index), layout.y(index), layout.z(index));
            if (!stillPresent(site, pos, index)) return failure;
        }
        return Result.PRESENT;
    }

    // The anchor's placement listener can introduce an obstruction without removing a Heliolift part.
    Result recheckClearance(Site site) {
        if (!mayRestoreAnchor()) return Result.CHANGED;
        for (int i = 0; i < paths.size(); i++) {
            if (!stillPresent(site, paths.get(i), pathIndex(i))) return failure;
        }
        return recheckHatches(site);
    }

    // SCAN and VERIFY visit the shell, platform, GT controller, beams, walkway, reserved bays, then the anchor.
    // PLACE stops before the paths. Only the last step of VERIFY can activate the anchor.
    void batch(Site site, int jobs, BooleanSupplier expired) {
        // Check sockets, controller, reserved air and pole in one uninterrupted batch.
        int controllerIndex = layout.buildSize();
        boolean finish = phase == Phase.VERIFY && cursor == controllerIndex - 1;
        if (finish && failure == null && recheckHatches(site) != Result.PRESENT) return;
        int checks = finish ? total() - cursor : Math.max(1, CHECKS / jobs);
        int limit = placed + Math.max(1, WRITES / jobs);
        for (int n = 0; n < checks && placed < limit && !complete && failure == null; n++) {
            if (!finish && n > 0 && (expired.getAsBoolean()
                    || phase == Phase.VERIFY && cursor == controllerIndex - 1)) break;
            int anchor = layout.anchorIndex();
            int offset = cursor - controllerIndex;
            int index;
            if (offset < 0) {
                index = cursor < anchor ? cursor : cursor + 1;
            } else if (offset < paths.size()) {
                index = pathIndex(offset);
            } else {
                index = anchor;
            }
            boolean path = index < 0;
            position = path ? paths.get(offset)
                    : index == controllerIndex ? controller
                    : center.offset(layout.x(index), layout.y(index), layout.z(index));
            if (phase == Phase.SCAN) chunks.putIfAbsent(ChunkPos.asLong(position), position);
            // Never recreate a block that was present at preflight and was subsequently removed.
            boolean write = !path && !existing.get(index)
                    && (phase == Phase.PLACE || phase == Phase.VERIFY && index == anchor);
            Result result = site.visit(position, index, write);
            if (failure != null) break; // A synchronous Forge callback invalidated an earlier position.
            switch (result) {
                case PRESENT -> {
                    if (phase == Phase.SCAN && !path) existing.set(index);
                }
                case PENDING_ANCHOR -> {
                    // A pasted lens still needs activation but cannot be replaced if it is removed.
                    if (phase == Phase.SCAN && index == anchor) {
                        existing.set(index);
                        pendingAnchor = true;
                    } else failure = Result.CHANGED;
                }
                case AVAILABLE -> {
                    if (phase != Phase.SCAN || path) failure = Result.CHANGED;
                }
                case PLACED -> {
                    if (write || index == anchor && mayPromoteAnchor()) placed++;
                    else failure = Result.CHANGED;
                }
                default -> failure = result;
            }
            if (failure != null || ++cursor < total()) continue;
            if (!build || phase == Phase.VERIFY) {
                complete = true;
            } else {
                cursor = 0;
                phase = phase == Phase.SCAN ? Phase.PLACE : Phase.VERIFY;
                if (phase == Phase.PLACE) break; // terminal material preflight runs before the first write
            }
        }
    }
}
