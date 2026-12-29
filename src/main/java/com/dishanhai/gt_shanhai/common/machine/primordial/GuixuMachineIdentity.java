package com.dishanhai.gt_shanhai.common.machine.primordial;

import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

/** Per controller, independent of the owner / wireless grid UUID. Never sent to client renderers. */
final class GuixuMachineIdentity {
    private static final String KEY = "GuixuMachineId";
    private UUID id;

    UUID get(Runnable markDirty) {
        if (id == null) {
            id = UUID.randomUUID();
            markDirty.run();
        }
        return id;
    }

    void save(CompoundTag tag) {
        if (id != null) tag.putUUID(KEY, id);
    }

    void load(CompoundTag tag) {
        if (tag.hasUUID(KEY)) id = tag.getUUID(KEY);
    }
}
