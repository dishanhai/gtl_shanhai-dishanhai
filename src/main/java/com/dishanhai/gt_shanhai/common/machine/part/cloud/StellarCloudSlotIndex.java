package com.dishanhai.gt_shanhai.common.machine.part.cloud;

import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;

/** 山海：通配重建只能回收自己的空地址，不能挪動其他原件的執行材料。 */
public final class StellarCloudSlotIndex {
    private static final int CAPACITY = 65_536;
    private final Map<String, Integer> addresses = new HashMap<>();
    private final BitSet occupied = new BitSet();
    private int firstFree;
    public int allocate(String identity) {
        return addresses.computeIfAbsent(identity, key -> {
            if (!hasFreeSlot()) throw new IllegalStateException("Stellar extended slot address space exhausted");
            int slot = firstFree;
            occupy(slot);
            return slot;
        });
    }
    public boolean restore(String identity, int address) {
        if (address < 0 || address >= CAPACITY) return false;
        Integer existing = addresses.get(identity);
        if (existing != null) return existing == address;
        if (occupied.get(address)) return false;
        addresses.put(identity, address);
        occupy(address);
        return true;
    }
    public boolean release(String identity, boolean busy) {
        if (busy) return false;
        Integer slot = addresses.remove(identity);
        if (slot == null) return false;
        occupied.clear(slot);
        firstFree = Math.min(firstFree, slot);
        return true;
    }
    private void occupy(int address) {
        occupied.set(address);
        if (address == firstFree) firstFree = occupied.nextClearBit(address + 1);
    }
    public int extent() { return occupied.length(); }
    public int freeSlots() { return CAPACITY - addresses.size(); }
    public boolean hasFreeSlot() { return firstFree < CAPACITY; }
}
