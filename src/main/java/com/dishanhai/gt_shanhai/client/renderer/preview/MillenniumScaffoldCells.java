package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkStatus;

import java.nio.IntBuffer;
import java.util.ArrayList;

/** One immutable blueprint per controller pose and certified grade. No chunk tickets, no predicted cells. */
final class MillenniumScaffoldCells {
    private final BlockPos center;
    private final Long2ObjectOpenHashMap<Column> columns = new Long2ObjectOpenHashMap<>();
    private final ArrayList<Column> pending = new ArrayList<>();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private final IntArrayList scratch = new IntArrayList();
    private int capacity;
    private int count;

    private static final class Column {
        final long key;
        final IntArrayList blueprint = new IntArrayList();
        final IntArrayList placed = new IntArrayList();
        boolean dirty;

        Column(long key) { this.key = key; }
    }

    MillenniumScaffoldCells(MillenniumWorld.Installation site) {
        center = BlockPos.containing(site.center());
        site.forEachUnfinishedCell((pos, material) -> {
            long key = ChunkPos.asLong(pos);
            Column column = columns.get(key);
            if (column == null) {
                column = new Column(key);
                columns.put(key, column);
                invalidate(key);
            }
            column.blueprint.add(pack(pos.getX() - center.getX(), pos.getY() - center.getY(),
                    pos.getZ() - center.getZ(), material));
            capacity++;
        });
    }

    // Signed offsets in the star's stationary world axes. The outermost unfinished shell is at R=84.
    static int pack(int x, int y, int z, int symbol) {
        return (x & 255) | (y & 255) << 8 | (z & 255) << 16 | symbol << 24;
    }

    static int x(int cell) { return (byte) cell; }
    static int y(int cell) { return (byte) (cell >> 8); }
    static int z(int cell) { return (byte) (cell >> 16); }
    static int symbol(int cell) { return cell >>> 24; }
    int capacity() { return capacity; }
    int count() { return count; }

    void invalidate(long key) {
        var column = columns.get(key);
        if (column != null && !column.dirty) {
            column.dirty = true;
            pending.add(column);
        }
    }

    // A section packet can change hundreds of cells. Read the resulting column once before drawing.
    boolean update(ClientLevel level) {
        boolean changed = false;
        for (int i = 0; i < pending.size(); i++) {
            var column = pending.get(i);
            column.dirty = false;
            scratch.clear();
            var chunk = level.getChunkSource().getChunk(ChunkPos.getX(column.key), ChunkPos.getZ(column.key),
                    ChunkStatus.FULL, false);
            if (chunk != null) {
                for (int j = 0; j < column.blueprint.size(); j++) {
                    int cell = column.blueprint.getInt(j);
                    cursor.setWithOffset(center, x(cell), y(cell), z(cell));
                    var state = chunk.getBlockState(cursor);
                    if (!state.isAir() && state.is(DShanhaiBlocks.MILLENNIUM_SHELL.get((char) symbol(cell)).get())) {
                        scratch.add(cell);
                    }
                }
            }
            if (!scratch.equals(column.placed)) {
                count += scratch.size() - column.placed.size();
                column.placed.clear();
                column.placed.addElements(0, scratch.elements(), 0, scratch.size());
                changed = true;
            }
        }
        pending.clear();
        return changed;
    }

    IntBuffer write(IntBuffer out) {
        out.clear();
        for (var column : columns.values()) out.put(column.placed.elements(), 0, column.placed.size());
        return out.flip();
    }
}
