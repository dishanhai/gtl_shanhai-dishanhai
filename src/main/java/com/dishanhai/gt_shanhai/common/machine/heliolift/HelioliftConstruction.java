package com.dishanhai.gt_shanhai.common.machine.heliolift;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

import java.util.BitSet;
import java.util.List;
import java.util.function.BooleanSupplier;

/** A resumable pass over the immutable blueprint. No world or chunk tickets are retained here. */
final class HelioliftConstruction {
    static final int CHECKS = 1536, WRITES = 192;
    static final int BEAM_PATH = -1;

    enum Phase { SCAN, PLACE, VERIFY }

    enum Result {
        PRESENT, AVAILABLE, PLACED,
        BOUNDS, UNLOADED, OCCUPIED, PATH, DENIED, CHANGED, FROZEN, ERROR
    }

    @FunctionalInterface
    interface Site {
        Result visit(BlockPos pos, int index, boolean write);
    }

    final HelioliftLayout layout;
    final BlockPos center;
    final boolean build;
    private final List<BlockPos> paths;
    private final BitSet existing;
    private final Long2ObjectOpenHashMap<BlockPos> chunks = new Long2ObjectOpenHashMap<>();
    private Phase phase = Phase.SCAN;
    private int cursor, placed;
    private BlockPos position;
    private Result failure;
    private boolean complete;

    HelioliftConstruction(HelioliftLayout layout, BlockPos center, boolean build) {
        this.layout = layout;
        this.center = position = center.immutable();
        this.build = build;
        existing = new BitSet(layout.size());
        paths = layout.beams().stream().flatMap(beam -> beam.path().stream()).distinct().toList();
    }

    Phase phase() { return phase; }
    int progress() { return cursor; }
    int total() { return phase == Phase.PLACE ? layout.size() - 1 : layout.size() + paths.size(); }
    int existing() { return existing.cardinality(); }
    int placed() { return placed; }
    BlockPos position() { return position; }
    Result failure() { return failure; }
    boolean complete() { return complete; }

    // The verification pass spans ticks. Only a change behind its cursor invalidates a completed check.
    void changed(BlockPos pos) {
        if (failure != null || complete || phase != Phase.VERIFY) return;
        int index = layout.find(pos.subtract(center));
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

    // SCAN and VERIFY visit each non-anchor block, then all optical paths, then the anchor.
    // PLACE stops before the paths. Only the last step of VERIFY can activate the anchor.
    void batch(Site site, int jobs, BooleanSupplier expired) {
        // Reserve one small, uninterrupted batch for all beam paths (at most 172 cells) and the pole.
        boolean finish = phase == Phase.VERIFY && cursor == layout.size() - 1;
        int checks = finish ? paths.size() + 1 : Math.max(1, CHECKS / jobs);
        int limit = placed + Math.max(1, WRITES / jobs);
        for (int n = 0; n < checks && placed < limit && !complete && failure == null; n++) {
            if (!finish && n > 0 && (expired.getAsBoolean()
                    || phase == Phase.VERIFY && cursor == layout.size() - 1)) break;
            int anchor = layout.anchorIndex();
            int index;
            if (cursor < layout.size() - 1) {
                index = cursor < anchor ? cursor : cursor + 1;
            } else if (cursor < total() - 1) {
                index = BEAM_PATH;
            } else {
                index = anchor;
            }
            boolean path = index == BEAM_PATH;
            position = path ? center.offset(paths.get(cursor - layout.size() + 1))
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
                case AVAILABLE -> {
                    if (phase != Phase.SCAN || path) failure = Result.CHANGED;
                }
                case PLACED -> {
                    if (write) placed++;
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
            }
        }
    }
}
