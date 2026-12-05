package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterMaterialState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Bounds a single Forge payload on both sides, including the dimension and packet metadata. */
final class StarLifterPacketBudget {
    static final int BYTES = 256 * 1024;
    // Covers the fixed-width visual state, geometry, 64-character UTF name and material header.
    private static final int ENTRY_OVERHEAD = 512;
    private static final int MAX_ENTRIES = BYTES / ENTRY_OVERHEAD;

    private StarLifterPacketBudget() {}

    static <T> int end(ResourceLocation dimension, List<T> entries, int start,
                       Function<T, StarLifterMaterialState> materials) {
        int bytes = dimension.toString().length() + 32;
        int end = start;
        while (end < entries.size()) {
            var state = materials.apply(entries.get(end));
            int entryBytes = ENTRY_OVERHEAD + (state == null ? 0 : 3 * state.size());
            if (bytes + entryBytes > BYTES) break;
            bytes += entryBytes;
            end++;
        }
        if (end == start && start < entries.size()) throw new IllegalArgumentException("Oversized stellar record");
        return end;
    }

    static ResourceLocation readDimension(FriendlyByteBuf buffer) {
        if (buffer.readableBytes() > BYTES) throw new IllegalArgumentException("Oversized stellar packet");
        return buffer.readResourceLocation();
    }

    static <T> List<T> readEntries(FriendlyByteBuf buffer, Function<FriendlyByteBuf, T> reader) {
        int count = buffer.readVarInt();
        if (count < 0 || count > MAX_ENTRIES) throw new IllegalArgumentException("Invalid stellar record count");
        var result = new ArrayList<T>(count);
        for (int i = 0; i < count; i++) result.add(reader.apply(buffer));
        return result;
    }
}
