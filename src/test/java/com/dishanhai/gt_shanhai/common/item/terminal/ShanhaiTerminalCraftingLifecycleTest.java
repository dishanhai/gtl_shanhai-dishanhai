package com.dishanhai.gt_shanhai.common.item.terminal;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShanhaiTerminalCraftingLifecycleTest {
    @AfterEach
    void clear() {
        ShanhaiTerminalCraftingManager.clearStoppedServer();
    }

    @Test
    void readyOrderExpiresEvenAcrossTickCounterWrap() throws Exception {
        UUID owner = UUID.randomUUID();
        UUID terminal = UUID.randomUUID();
        int deadline = Integer.MIN_VALUE + 5;
        Object ready = session(owner, terminal, ShanhaiTerminalCraftingManager.Phase.READY_TO_SUBMIT, deadline, null);
        entries("ORDER_SESSIONS").put(terminal, ready);
        ShanhaiTerminalCraftingManager.expireReadyOrders(Integer.MAX_VALUE);
        assertSame(ready, entries("ORDER_SESSIONS").get(terminal));
        ShanhaiTerminalCraftingManager.expireReadyOrders(deadline);
        assertFalse(entries("ORDER_SESSIONS").containsKey(terminal));
    }

    @Test
    void logoutCancelsOwnedOrdersButKeepsSubmittedReceiptsUntilServerStop() throws Exception {
        UUID owner = UUID.randomUUID();
        UUID terminal = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        var pending = new CompletableFuture<>();
        Object calculating = session(owner, terminal, ShanhaiTerminalCraftingManager.Phase.CALCULATING, 0, pending);
        Object unrelated = session(UUID.randomUUID(), other, ShanhaiTerminalCraftingManager.Phase.READY_TO_SUBMIT, 50, null);
        entries("ORDER_SESSIONS").put(terminal, calculating);
        entries("ORDER_SESSIONS").put(other, unrelated);
        entries("ACTIVE_CALCULATIONS").put(terminal, calculating);
        entries("SESSIONS").put(terminal, session(owner, terminal, ShanhaiTerminalCraftingManager.Phase.READY_TO_BUILD, 0, null));
        entries("SUBMITTED_AMOUNTS").put(terminal, Map.of());
        entries("BLOCKED_AMOUNTS").put(terminal, Map.of());

        ShanhaiTerminalCraftingManager.clearPlayerSessions(owner);
        assertEquals(Map.of(other, unrelated), entries("ORDER_SESSIONS"));
        assertTrue(pending.isCancelled());
        assertTrue(entries("ACTIVE_CALCULATIONS").isEmpty());
        assertFalse(entries("SESSIONS").containsKey(terminal));
        assertTrue(entries("SUBMITTED_AMOUNTS").containsKey(terminal));
        assertTrue(entries("BLOCKED_AMOUNTS").containsKey(terminal));

        ShanhaiTerminalCraftingManager.clearStoppedServer();
        assertTrue(entries("ORDER_SESSIONS").isEmpty());
        assertTrue(entries("SUBMITTED_AMOUNTS").isEmpty());
        assertTrue(entries("BLOCKED_AMOUNTS").isEmpty());
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, Object> entries(String field) throws Exception {
        Field f = ShanhaiTerminalCraftingManager.class.getDeclaredField(field);
        f.setAccessible(true);
        return (Map<UUID, Object>) f.get(null);
    }

    private static Object session(UUID owner, UUID terminal, ShanhaiTerminalCraftingManager.Phase phase,
                                  int deadline, CompletableFuture<?> future) throws Exception {
        Class<?> type = Class.forName(ShanhaiTerminalCraftingManager.class.getName() + "$Session");
        Class<?> itemType = Class.forName(ShanhaiTerminalCraftingManager.class.getName() + "$WorkItem");
        Constructor<?> ctor = type.getDeclaredConstructors()[0];
        Constructor<?> itemCtor = itemType.getDeclaredConstructors()[0];
        ctor.setAccessible(true);
        itemCtor.setAccessible(true);
        Object item = itemCtor.newInstance(null, 1L, "test");
        set(item, "future", future);
        Object result = ctor.newInstance(owner, terminal, null, null, "fixture", List.of(item));
        set(result, "phase", phase);
        set(result, "confirmDeadline", deadline);
        return result;
    }

    private static void set(Object instance, String field, Object value) throws Exception {
        Field f = instance.getClass().getDeclaredField(field);
        f.setAccessible(true);
        f.set(instance, value);
    }
}
