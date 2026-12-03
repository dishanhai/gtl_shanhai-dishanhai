package com.dishanhai.gt_shanhai.mixin;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.me.helpers.InterestManager;
import appeng.me.storage.NetworkStorage;
import com.dishanhai.gt_shanhai.api.ae2.INetworkStorageDeltaSink;
import com.dishanhai.gt_shanhai.api.ae2.IStorageServiceDeltaRecorder;
import com.google.common.collect.HashMultimap;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class StorageServiceKeyRefreshTest {
    @Test
    void readsOnlyDirtyKeysAndPublishesRemovalWithoutChangingOtherKeys() throws ReflectiveOperationException {
        var fixture = new Fixture();
        var removed = AEItemKey.of(Items.STICK);
        var unchanged = AEItemKey.of(Items.PAPER);
        fixture.seed(removed, Long.MAX_VALUE);
        fixture.seed(unchanged, 17);
        fixture.dirtyKeys.add(removed);

        assertTrue(fixture.refreshKeys());
        assertEquals(Set.of(removed), fixture.network.requested);
        assertEquals(0, fixture.snapshot.get(removed));
        assertEquals(17, fixture.snapshot.get(unchanged));
        assertEquals(1, fixture.service.gtShanhai$getInventoryRevision());
        assertEquals(Set.of(removed), fixture.service.gtShanhai$getLastChangedKeys());
        assertEquals(0L, fixture.notifications.get(removed).longValue());
    }

    @Test
    void leavesOpaqueProvidersToTheAuthoritativeRescan() throws ReflectiveOperationException {
        var fixture = new Fixture();
        var removed = AEItemKey.of(Items.STICK);
        var replacement = AEItemKey.of(Items.PAPER);
        fixture.seed(removed, 17);
        fixture.network.exact = false;
        fixture.network.available.set(replacement, 9);
        fixture.dirtyKeys.add(removed);

        assertFalse(fixture.refreshKeys());
        assertEquals(17, fixture.snapshot.get(removed));
        assertEquals(0, fixture.service.gtShanhai$getInventoryRevision());

        Fixture.invoke(fixture.service, "gtShanhai$fullSyncUpdate", new Class<?>[0]);
        assertEquals(0, fixture.snapshot.get(removed));
        assertEquals(9, fixture.snapshot.get(replacement));
        assertEquals(Set.of(removed, replacement), fixture.service.gtShanhai$getLastChangedKeys());
    }

    private static final class Fixture {
        private final Object2LongOpenHashMap<AEKey> notifications = new Object2LongOpenHashMap<>();
        private final StorageServiceDeltaCacheMixin service = new StorageServiceDeltaCacheMixin() {
            @Override
            protected void postWatcherUpdate(AEKey key, long amount) {
                notifications.put(key, amount);
            }
        };
        private final KeyCounter snapshot = new KeyCounter();
        private final Object2LongOpenHashMap<AEKey> previous = new Object2LongOpenHashMap<>();
        private final TestNetwork network = new TestNetwork();
        private final Set<AEKey> dirtyKeys;

        @SuppressWarnings("unchecked")
        private Fixture() throws ReflectiveOperationException {
            var interests = HashMultimap.<AEKey, Object>create();
            interests.put(AEItemKey.of(Items.STICK), new Object());
            field("interestManager").set(service, new InterestManager<>(interests));
            field("cachedAvailableStacks").set(service, snapshot);
            field("cachedAvailableAmounts").set(service, previous);
            field("storage").set(service, network);
            dirtyKeys = (Set<AEKey>) field("gtShanhai$dirtyKeys").get(service);
        }

        private void seed(AEKey key, long amount) {
            snapshot.set(key, amount);
            previous.put(key, amount);
        }

        private boolean refreshKeys() throws ReflectiveOperationException {
            return (Boolean) invoke(service, "gtShanhai$refreshDirtyKeys",
                    new Class<?>[] {INetworkStorageDeltaSink.class}, network);
        }

        private static java.lang.reflect.Field field(String name) throws NoSuchFieldException {
            var field = StorageServiceDeltaCacheMixin.class.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        }

        private static Object invoke(StorageServiceDeltaCacheMixin service, String name, Class<?>[] types,
                Object... args) throws ReflectiveOperationException {
            var method = StorageServiceDeltaCacheMixin.class.getDeclaredMethod(name, types);
            method.setAccessible(true);
            return method.invoke(service, args);
        }
    }

    private static final class TestNetwork extends NetworkStorage implements INetworkStorageDeltaSink {
        private final KeyCounter available = new KeyCounter();
        private Set<AEKey> requested;
        private boolean exact = true;

        @Override public void getAvailableStacks(KeyCounter result) { result.addAll(available); }
        @Override public void gtShanhai$setDeltaRecorder(IStorageServiceDeltaRecorder recorder) {}
        @Override public boolean gtShanhai$isInventoryBusy() { return false; }
        @Override public boolean gtShanhai$hasExactCellInventory() { return exact; }

        @Override
        public boolean gtShanhai$readCellAmounts(Set<AEKey> keys, KeyCounter result) {
            if (!exact) return false;
            requested = Set.copyOf(keys);
            for (AEKey key : keys) result.set(key, available.get(key));
            return true;
        }
    }
}
