package com.dishanhai.gt_shanhai.common.machine.part;

import com.dishanhai.gt_shanhai.common.item.SuperDiskArrayInventory;
import com.dishanhai.gt_shanhai.common.machine.part.cloud.StellarCloudRecoveryState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class StellarRecoverySavedDataTest {
    @Test void pendingReceiptSurvivesSaveAndReload() {
        UUID id = UUID.randomUUID();
        CompoundTag receipt = new CompoundTag();
        receipt.putUUID("id", id);
        receipt.putString("dimension", "minecraft:overworld");
        receipt.putLong("position", 42L);
        CompoundTag item = new CompoundTag();
        item.putString("id", "gt_shanhai:super_disk_array");
        receipt.put("item", item);
        ListTag entries = new ListTag();
        entries.add(receipt);
        CompoundTag input = new CompoundTag();
        input.put("pending", entries);

        CompoundTag saved = StellarRecoverySavedData.load(input).save(new CompoundTag());
        assertEquals(receipt, saved.getList("pending", Tag.TAG_COMPOUND).getCompound(0));
    }

    @Test void cloudCarrierKeepsItsCellAndExecutorUntilOneConfirmedDelivery() {
        UUID id = UUID.randomUUID(), executor = UUID.randomUUID(), cell = UUID.randomUUID();
        CompoundTag state = new CompoundTag();
        state.putInt("schema", 100);
        state.putString("recoveryDimension", "minecraft:the_nether");
        state.putLong("recoveryOrigin", -2123456789L);
        state.putLong("unknownPaidAmount", Long.MAX_VALUE);
        CompoundTag tag = new CompoundTag();
        tag.putUUID(SuperDiskArrayInventory.TAG_UUID, cell);
        tag.putBoolean(SuperDiskArrayInventory.TAG_RUNTIME_UUID, true);
        tag.put(StellarCloudRecoveryState.ITEM_KEY, new StellarCloudRecoveryState(executor, state).save());
        CompoundTag item = new CompoundTag();
        item.putString("id", "gt_shanhai:super_disk_array");
        item.putByte("Count", (byte) 1);
        item.put("tag", tag);
        CompoundTag receipt = new CompoundTag();
        receipt.putUUID("id", id);
        receipt.putString("dimension", "minecraft:the_nether");
        receipt.putLong("position", -2123456789L);
        receipt.put("item", item);
        ListTag entries = new ListTag();
        entries.add(receipt);
        CompoundTag input = new CompoundTag();
        input.put("pending", entries);

        var first = StellarRecoverySavedData.load(input);
        first.retryPending((key, value) -> false);
        first.retryPending((key, value) -> { throw new IllegalStateException("unavailable"); });
        CompoundTag saved = first.save(new CompoundTag());
        assertEquals(input, saved);

        var reopened = StellarRecoverySavedData.load(saved);
        AtomicInteger drops = new AtomicInteger();
        reopened.retryPending((key, value) -> {
            assertEquals(id, key);
            assertEquals(receipt, value);
            var payload = value.getCompound("item").getCompound("tag");
            assertEquals(cell, payload.getUUID(SuperDiskArrayInventory.TAG_UUID));
            assertTrue(payload.getBoolean(SuperDiskArrayInventory.TAG_RUNTIME_UUID));
            var recovery = StellarCloudRecoveryState.load(payload.getCompound(StellarCloudRecoveryState.ITEM_KEY));
            assertEquals(executor, recovery.executor());
            assertEquals(state, recovery.pending());
            drops.incrementAndGet();
            return true;
        });
        assertTrue(reopened.isDirty());
        reopened.retryPending((key, value) -> fail("duplicate delivery"));
        var after = StellarRecoverySavedData.load(reopened.save(new CompoundTag()));
        after.retryPending((key, value) -> fail("duplicate delivery after restart"));
        assertEquals(1, drops.get());
    }
}
