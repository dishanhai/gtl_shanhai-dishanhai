package com.dishanhai.gt_shanhai.common.machine.asteria;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import java.util.List;

/** Controller-local research. Bit positions are stable save IDs; a settled batch earns one point,
 * independently of its lane count. Spent points are derived from purchased nodes, never awarded on load. */
public final class AsteriaResearch {
    public record Node(String id, int cost, int parents, int miningShift, int collectionShift) {}
    public static final List<Node> NODES = List.of(
            new Node("cleave", 12, 0, 1, 0),
            new Node("tether", 12, 0, 0, 1),
            new Node("facet", 36, 1 << 0, 2, 0),
            new Node("swarm", 36, 1 << 1, 0, 2),
            new Node("sync", 60, (1 << 2) | (1 << 3), 1, 1),
            new Node("pipeline", 228, 1 << 4, 2, 2),
            // Post-pipeline studies keep the original six stable bits and extend the two specialist tracks.
            new Node("compression", 240, 1 << 5, 1, 0),
            new Node("recovery", 240, 1 << 5, 0, 1),
            new Node("resonance", 480, (1 << 6) | (1 << 7), 1, 1));
    private static final int ALL = (1 << NODES.size()) - 1;
    private AsteriaResearch() {}

    private static final String SAVE_KEY = "AsteriaResearch";

    /** Keep an unrecognized wire type opaque and disabled until a compatible reader loads it. */
    static final class State {
        private int mask;
        private Tag opaque;

        void load(CompoundTag tag) {
            mask = AsteriaResearch.load(tag);
            Tag original = tag.get(SAVE_KEY);
            opaque = original != null && !tag.contains(SAVE_KEY, Tag.TAG_INT) ? original.copy() : null;
        }

        void save(CompoundTag tag) {
            if (opaque != null) tag.put(SAVE_KEY, opaque.copy());
            else AsteriaResearch.save(tag, mask);
        }

        int mask() { return mask; }

        boolean unlock(long delivered, int node) {
            if (!available(mask, delivered, node)) return false;
            mask |= 1 << node;
            return true;
        }
    }

    // Integer projection for gameplay only. Persist the full State to retain opaque tags.
    static int load(CompoundTag tag) {
        if (!tag.contains(SAVE_KEY)) return 0;
        return tag.contains(SAVE_KEY, Tag.TAG_INT) ? tag.getInt(SAVE_KEY) : -1;
    }

    static void save(CompoundTag tag, int value) {
        tag.putInt(SAVE_KEY, value);
    }

    public static boolean active(int mask, int i) { return (mask & (1 << i)) != 0; }

    public static boolean coherent(int mask) {
        if ((mask & ~ALL) != 0) return false;
        for (int i = 0; i < NODES.size(); i++) {
            int parents = NODES.get(i).parents();
            if (active(mask, i) && (mask & parents) != parents) return false;
        }
        return true;
    }

    public static long points(long delivered, int mask) {
        if (!coherent(mask)) return -1;
        int spent = 0;
        for (int i = 0; i < NODES.size(); i++) if (active(mask, i)) spent += NODES.get(i).cost();
        return delivered < spent ? -1 : delivered - spent;
    }

    public static boolean available(int mask, long delivered, int i) {
        if (i < 0 || i >= NODES.size() || active(mask, i)) return false;
        Node n = NODES.get(i);
        return points(delivered, mask) >= n.cost() && (mask & n.parents()) == n.parents();
    }

    /** The legacy/configured base still applies in full. Costs and IO are fitted separately on admission. */
    public static long capacity(long legacyBase, int mask, int mode) {
        if (!coherent(mask) || (mode != 0 && mode != 1)) return legacyBase;
        int shift = 0;
        for (int i = 0; i < NODES.size(); i++) {
            if (active(mask, i)) shift += mode == 0 ? NODES.get(i).miningShift() : NODES.get(i).collectionShift();
        }
        return legacyBase > (Long.MAX_VALUE >> shift) ? Long.MAX_VALUE : legacyBase << shift;
    }
}
