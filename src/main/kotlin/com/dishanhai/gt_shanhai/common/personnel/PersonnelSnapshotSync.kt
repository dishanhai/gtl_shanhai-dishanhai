// Author: dishanhai
package com.dishanhai.gt_shanhai.common.personnel

import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.StringTag

/** One opt-in baseline per live connection. The caller attaches one-shot results after encoding. */
internal class PersonnelSnapshotSync {
    private var revision = 0L
    private var baseline: CompoundTag? = null

    fun encode(snapshot: CompoundTag, full: Boolean, needsPacket: Boolean): CompoundTag? {
        val previous = baseline
        if (previous == null || full) {
            baseline = snapshot
            return snapshot.copy().apply { putLong("syncRevision", ++revision) }
        }
        val changes = CompoundTag().apply {
            for (key in snapshot.allKeys) {
                val value = snapshot.get(key) ?: continue
                if (value != previous.get(key)) put(key, value)
            }
        }
        val removed = ListTag().apply {
            for (key in previous.allKeys) if (!snapshot.contains(key)) add(StringTag.valueOf(key))
        }
        if (changes.isEmpty && removed.isEmpty() && !needsPacket) return null
        baseline = snapshot
        return CompoundTag().apply {
            putLong("syncBaseRevision", revision)
            putLong("syncRevision", ++revision)
            put("syncChanges", changes)
            put("syncRemoved", removed)
        }
    }
}
