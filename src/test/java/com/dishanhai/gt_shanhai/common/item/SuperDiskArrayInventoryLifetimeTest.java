package com.dishanhai.gt_shanhai.common.item;

import appeng.api.config.Actionable;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.cells.ISaveProvider;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

import java.lang.ref.WeakReference;
import java.math.BigInteger;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class SuperDiskArrayInventoryLifetimeTest {
    @Test
    void liveOwnerReusesInventoryButStaticCacheDoesNotRetainIt() throws Exception {
        var stack = disk();
        var id = UUID.randomUUID();
        stack.getOrCreateTag().putUUID(SuperDiskArrayInventory.TAG_UUID, id);
        stack.getOrCreateTag().putBoolean(SuperDiskArrayInventory.TAG_RUNTIME_UUID, true);
        ISaveProvider owner = () -> {};
        var mounted = SuperDiskArrayInventory.create(stack, owner);

        var field = SuperDiskArrayInventory.class.getDeclaredField("INVENTORY_CACHE");
        field.setAccessible(true);
        var cache = (Map<?, ?>) field.get(null);
        var weakValue = assertInstanceOf(WeakReference.class, cache.get(stack));
        assertSame(mounted, weakValue.get());
        assertSame(mounted, SuperDiskArrayInventory.create(stack, owner));
        assertNotSame(mounted, SuperDiskArrayInventory.create(stack, () -> {}));
        // Get an entry for this owner again, then deterministically simulate a reclaimed value.
        var live = SuperDiskArrayInventory.create(stack, owner);
        assertSame(live, SuperDiskArrayInventory.create(stack, owner));
        ((WeakReference<?>) cache.get(stack)).clear();
        assertNotSame(live, SuperDiskArrayInventory.create(stack, owner));
        assertEquals(id, stack.getTag().getUUID(SuperDiskArrayInventory.TAG_UUID));
    }

    @Test
    void hostCanReenterAfterInlineMigrationAndFlushExactLargeBalance() throws Exception {
        var stack = disk();
        stack.getOrCreateTag().put("keys", new ListTag());
        stack.getOrCreateTag().putLongArray("amts", new long[0]);
        var seen = new AtomicReference<SuperDiskArrayInventory>();
        var notifications = new AtomicInteger();
        ISaveProvider owner = new ISaveProvider() {
            @Override
            public void saveChanges() {
                notifications.incrementAndGet();
                var current = SuperDiskArrayInventory.create(stack, this);
                seen.set(current);
                current.persist();
            }
        };

        var mounted = SuperDiskArrayInventory.create(stack, owner);
        assertSame(mounted, seen.get(), "migration publishes the mounted instance before notifying its owner");
        assertEquals(1, notifications.get());
        assertFalse(stack.getTag().contains("keys"));

        var key = AEItemKey.of(Items.GLOWSTONE_DUST);
        assertEquals(Long.MAX_VALUE, mounted.insert(key, Long.MAX_VALUE, Actionable.MODULATE, null));
        assertEquals(Long.MAX_VALUE, mounted.insert(key, Long.MAX_VALUE, Actionable.MODULATE, null));
        assertSame(mounted, seen.get());
        assertEquals(BigInteger.valueOf(Long.MAX_VALUE).shiftLeft(1),
                new BigInteger(stack.getTag().getByteArray(SuperDiskArrayInventory.TAG_TOTAL)));
        assertEquals(3, notifications.get());
    }

    @Test
    void slotIdentityRejectsCopiesAndAnOldFlushCannotOverwriteAReplacementUuid() throws Exception {
        var stack = disk();
        stack.getOrCreateTag().putUUID(SuperDiskArrayInventory.TAG_UUID, UUID.randomUUID());
        stack.getOrCreateTag().putBoolean(SuperDiskArrayInventory.TAG_RUNTIME_UUID, true);
        var mounted = SuperDiskArrayInventory.create(stack, () -> {});
        var copy = disk();
        copy.getOrCreateTag().merge(stack.getTag());
        assertTrue(mounted.isBackedBy(stack));
        assertFalse(mounted.isBackedBy(copy));
        mounted.insert(AEItemKey.of(Items.COAL), 5, Actionable.MODULATE, null);

        var replacement = UUID.randomUUID();
        stack.getTag().putUUID(SuperDiskArrayInventory.TAG_UUID, replacement);
        stack.getTag().putInt(SuperDiskArrayInventory.TAG_TYPES, 9);
        assertFalse(mounted.isBackedBy(stack));
        mounted.persist();
        assertEquals(replacement, stack.getTag().getUUID(SuperDiskArrayInventory.TAG_UUID));
        assertEquals(9, stack.getTag().getInt(SuperDiskArrayInventory.TAG_TYPES));
    }

    private static ItemStack disk() throws Exception {
        // The plain JUnit JVM has frozen vanilla registries and no Forge mod registration.
        // Give a fixture stack the test item without altering the shared item registry.
        var unsafeField = Unsafe.class.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        var item = (Item) ((Unsafe) unsafeField.get(null)).allocateInstance(SuperDiskArrayItem.class);
        var carrier = new ItemStack(Items.STICK);
        var delegate = ItemStack.class.getDeclaredField("delegate");
        delegate.setAccessible(true);
        delegate.set(carrier, Holder.Reference.createIntrusive(BuiltInRegistries.ITEM.asLookup(), item));
        return carrier;
    }
}
