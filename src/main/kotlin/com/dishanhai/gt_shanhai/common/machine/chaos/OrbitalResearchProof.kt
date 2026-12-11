package com.dishanhai.gt_shanhai.common.machine.chaos

import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag

/** Site-owned, read-only engineering qualifications. Never a purse, a recipe modifier or a permission gate. */
internal class OrbitalResearchProof {
    private var bits = 0
    private var partialHistory = false
    private var status = RECORDING
    private var unrecognized: Tag? = null

    fun observe(queue: Int, cursor: Int, demanded: Int, processed: Int, receipts: Int) {
        if (status != RECORDING || processed <= 0 || bits == ALL) return
        if (cursor > 0 && receipts == 1) bits = bits or TAIL
        if (queue >= 4 && processed >= 16 && processed == demanded) bits = bits or WIDE
        if (cursor == 0 && processed == OrbitalComputation.BRANCHES && receipts == 1) bits = bits or FULL
    }

    fun snapshot(completed: Long) = CompoundTag().apply {
        putInt("v", VERSION)
        putString("status", status)
        putBoolean("first", completed > 0)
        if (status == RECORDING) {
            putBoolean("partialHistory", partialHistory)
            putBoolean("tailWindow", bits and TAIL != 0)
            putBoolean("wideWindow", bits and WIDE != 0)
            putBoolean("fullWindow", bits and FULL != 0)
            putBoolean("mastered", completed > 0 && bits == ALL)
        }
    }

    fun save(): Tag = unrecognized?.copy() ?: CompoundTag().apply {
        putInt("v", VERSION)
        putInt("bits", bits)
        putBoolean("partialHistory", partialHistory)
    }

    fun read(value: Tag?, completed: Long) {
        bits = 0
        partialHistory = true
        status = RECORDING
        unrecognized = null
        if (value == null) return // A legacy save cannot prove unrecorded historical windows.
        val c = value as? CompoundTag
        if (c != null && c.contains("v", Tag.TAG_INT.toInt()) && c.getInt("v") > VERSION) {
            status = "unsupported"
        } else if (c != null && c.contains("v", Tag.TAG_INT.toInt()) && c.getInt("v") == VERSION &&
            c.contains("bits", Tag.TAG_INT.toInt()) && c.getInt("bits") in 0..ALL &&
            c.contains("partialHistory", Tag.TAG_BYTE.toInt()) && c.getByte("partialHistory").toInt() in 0..1 &&
            (completed > 0 || (c.getInt("bits") and (TAIL or FULL)) == 0)) {
            bits = c.getInt("bits")
            partialHistory = c.getBoolean("partialHistory")
            return
        } else {
            status = "invalid"
        }
        // Do not silently rewrite a newer or corrupt archive with unlocked or cleared qualifications.
        // It remains local; the network gets only the bounded status and the provable completion flag.
        unrecognized = value.copy()
    }

    companion object {
        private const val RECORDING = "recording"
        private const val VERSION = 1
        private const val TAIL = 1
        private const val WIDE = 2
        private const val FULL = 4
        private const val ALL = TAIL or WIDE or FULL
    }
}
