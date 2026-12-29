package com.dishanhai.gt_shanhai.common.item.terminal;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import appeng.api.stacks.AEItemKey;
import com.dishanhai.gt_shanhai.common.item.terminal.ShanhaiTerminalMaterialService.RequestTarget;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import com.dishanhai.gt_shanhai.testutil.VanillaTestBootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static com.dishanhai.gt_shanhai.common.item.terminal.ShanhaiTerminalCraftingManager.remainingShortages;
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

    @Test
    void aBayOrderAtTheSameControllerCountsOnlyOutstandingNetworkDeliveries() throws Exception {
        VanillaTestBootstrap.initialize();
        var full = HelioliftLayout.expanded();
        var target = GlobalPos.of(Level.OVERWORLD, BlockPos.ZERO);
        var plan = new ShanhaiStructurePlan(target, "gt_shanhai:heliolift_controller", false, 1, List.of());
        var terminal = UUID.randomUUID();
        var panel = AEItemKey.of(Items.IRON_BLOCK);
        long missing = full.buildSize() - full.dockStart() - 1L; // airlock already installed
        assertEquals(3882, missing);
        var demand = List.of(new RequestTarget(panel, missing, "panel"));
        entries("SUBMITTED_AMOUNTS").put(terminal, Map.of(target, Map.of(panel, 10_000L)));

        assertEquals(demand, remainingShortages(terminal, plan, demand, keys -> {
            assertEquals(Set.of(panel), keys);
            return Map.of();
        }));
        assertTrue(remainingShortages(terminal, plan, demand, keys -> Map.of(panel, BigInteger.valueOf(missing))).isEmpty());
        // Already delivered panels are deducted by the material service. Recheck at confirmation.
        var afterDelivery = List.of(new RequestTarget(panel, missing - 100, "panel"));
        assertEquals(List.of(new RequestTarget(panel, missing - 150, "panel")),
                remainingShortages(terminal, plan, afterDelivery, keys -> Map.of(panel, BigInteger.valueOf(50))));
        assertEquals(afterDelivery, remainingShortages(terminal, plan, afterDelivery, keys -> Map.of()));
        assertTrue(remainingShortages(terminal, plan, demand, keys -> Map.of(panel, BigInteger.ONE.shiftLeft(64))).isEmpty());

        var other = new ShanhaiStructurePlan(target, "gtceu:other", false, 1, List.of());
        assertTrue(remainingShortages(terminal, other, demand, keys -> fail("ordinary terminal queried AE jobs")).isEmpty());
    }

    @Test
    void helioliftOrderReceiptsUseTheConstructionSpecificInstructions() {
        var success = ShanhaiTerminalCraftingManager.helioliftReceipt(9);
        var message = assertInstanceOf(TranslatableContents.class, success.getContents());
        assertEquals("gt_shanhai.heliolift.terminal.order_submitted", message.getKey());
        assertArrayEquals(new Object[]{9}, message.getArgs());
        var failure = ShanhaiTerminalCraftingManager.helioliftReceipt(0);
        var refused = assertInstanceOf(TranslatableContents.class, failure.getContents());
        assertEquals("gt_shanhai.heliolift.terminal.order_failed", refused.getKey());
        assertEquals(0, refused.getArgs().length);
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
