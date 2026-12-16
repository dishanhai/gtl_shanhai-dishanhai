package com.dishanhai.gt_shanhai.common.machine.millennium;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.UUID;

/** A dropped stack carries only a one-use key. The archive itself stays in this save. */
final class MillenniumTransfers extends SavedData {
    private final CompoundTag pending;

    MillenniumTransfers() {
        this(new CompoundTag());
    }

    MillenniumTransfers(CompoundTag saved) {
        pending = saved.copy();
    }

    static MillenniumTransfers of(ServerLevel level) {
        return level.getServer().overworld().getDataStorage()
                .computeIfAbsent(MillenniumTransfers::new, MillenniumTransfers::new, "gt_shanhai_millennium_transfers");
    }

    void deposit(UUID key, CompoundTag archive) {
        if (pending.contains(key.toString())) return;
        pending.put(key.toString(), archive.copy());
        setDirty();
    }

    CompoundTag take(UUID key) {
        String name = key.toString();
        if (!pending.contains(name, Tag.TAG_COMPOUND)) return null;
        CompoundTag archive = pending.getCompound(name);
        pending.remove(name);
        setDirty();
        return archive;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        return tag.merge(pending);
    }
}
