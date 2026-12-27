package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.testutil.VanillaTestBootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftConstruction.Result.*;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftTerminalConstructionTest {
    @Test
    void spendTheMatchingFinishFirstSoThePlainPartCanCoverAnotherFinish() {
        VanillaTestBootstrap.initialize();
        var item = Items.IRON_BLOCK;
        var first = HelioliftMaterials.panelStack(item, 0);
        var second = HelioliftMaterials.panelStack(item, 1);
        var panel = first.copy();
        var plain = new ItemStack(item);
        Function<ItemStack, ItemStack> take = wanted -> {
            if (ItemStack.isSameItemSameTags(panel, wanted)) return panel.split(1);
            if (ItemStack.isSameItemSameTags(plain, wanted)) return plain.split(1);
            return ItemStack.EMPTY;
        };
        var recovered = HelioliftTerminalConstruction.takeOne(first, item, take);
        assertTrue(recovered.matches());
        assertTrue(ItemStack.isSameItemSameTags(first, recovered.item()));
        assertTrue(panel.isEmpty());
        assertFalse(plain.isEmpty());
        var fallback = HelioliftTerminalConstruction.takeOne(second, item, take);
        assertTrue(fallback.matches());
        assertFalse(fallback.item().hasTag());
        assertTrue(plain.isEmpty());
        assertFalse(HelioliftTerminalConstruction.takeOne(second, item, ignored -> first).matches());
        assertFalse(HelioliftTerminalConstruction.takeOne(first, item, ignored -> first.copyWithCount(2)).matches());
    }

    @Test
    void retryAfterAVetoOnlyChargesForTheRestOfTheBlueprint() {
        var layout = HelioliftLayout.of(HelioliftLayout.Tier.STANDARD);
        var live = new BitSet();
        live.set(layout.buildSize()); // the GT host is already installed
        var stock = new AtomicInteger(layout.buildSize());
        for (boolean veto : new boolean[]{true, false}) {
            var plan = new HelioliftConstruction(layout, BlockPos.ZERO, true);
            for (int tick = 0; tick < 1000 && !plan.complete() && plan.failure() == null; tick++) {
                plan.batch((pos, index, write) -> {
                    if (index < 0 || live.get(index)) {
                        assertFalse(write);
                        return PRESENT;
                    }
                    if (!write) return AVAILABLE;
                    assertTrue(stock.getAndDecrement() > 0);
                    return HelioliftTerminalConstruction.paid(debit -> {
                        debit.beginWrite(pos);
                        live.set(index);
                        if (veto && plan.placed() == 207) {
                            live.clear(index);
                            debit.rolledBack();
                            return DENIED;
                        }
                        return PLACED;
                    }, stock::incrementAndGet);
                }, 1, () -> false);
            }
            assertEquals(veto ? DENIED : null, plan.failure());
            assertEquals(!veto, plan.complete());
            assertEquals(veto ? 207 : layout.buildSize() - 207, plan.placed());
            assertEquals(veto ? layout.buildSize() - 207 : 0, stock.get());
            assertEquals(!veto, live.get(layout.anchorIndex()));
        }
    }

    @Test
    void aLegacySiteWithItsNewHostOnlyConsumesMissingPlatformParts() {
        for (var tier : HelioliftLayout.Tier.values()) {
            var layout = HelioliftLayout.of(tier);
            var live = new BitSet();
            live.set(0, layout.size());
            live.set(layout.buildSize());
            live.set(layout.size()); // a platform block was manually placed
            String lamp = switch (tier) {
                case STANDARD -> "amber";
                case AB -> "ice";
                case O -> "violet";
            };
            var stock = new HashMap<>(Map.of("frame", 15, "armor", 10, "nickel", 8, "graphite", 6, lamp, 4));
            stock.merge(layout.material(layout.size()), -1, Integer::sum);
            var plan = new HelioliftConstruction(layout, BlockPos.ZERO, true);
            for (int tick = 0; tick < 1000 && !plan.complete() && plan.failure() == null; tick++) {
                plan.batch((pos, index, write) -> {
                    if (index < 0 || live.get(index)) {
                        assertFalse(write);
                        return PRESENT;
                    }
                    if (!write) return AVAILABLE;
                    assertTrue(index > layout.size() && index < layout.buildSize());
                    assertEquals(index, layout.findBuild(pos));
                    assertEquals(-1, layout.find(pos), "the added part must not be billed to the HLL1 shell");
                    String part = layout.material(index);
                    assertTrue(stock.merge(part, -1, Integer::sum) >= 0, part);
                    return HelioliftTerminalConstruction.paid(debit -> {
                        debit.beginWrite(pos);
                        live.set(index);
                        return PLACED;
                    }, () -> stock.merge(part, 1, Integer::sum));
                }, 1, () -> false);
            }
            assertTrue(plan.complete());
            assertEquals(42, plan.placed());
            assertTrue(stock.values().stream().allMatch(count -> count == 0));
            assertEquals(layout.buildSize() + 1, live.cardinality());
        }
    }

    @Test
    void failureBeforeWritingReturnsTheDebitedItemExactlyOnce() {
        for (var outcome : HelioliftConstruction.Result.values()) {
            var refunds = new AtomicInteger();
            assertSame(outcome, HelioliftTerminalConstruction.paid(debit -> outcome, refunds::incrementAndGet));
            assertEquals(outcome == PLACED ? 0 : 1, refunds.get(), outcome.name());
        }
    }

    @Test
    void aListenerEditOrUnverifiedRollbackMustNotDuplicateTheMaterial() {
        for (var outcome : HelioliftConstruction.Result.values()) {
            var refunds = new AtomicInteger();
            assertSame(outcome, HelioliftTerminalConstruction.paid(debit -> {
                debit.beginWrite(BlockPos.ZERO);
                return outcome;
            }, refunds::incrementAndGet));
            assertEquals(0, refunds.get(), outcome.name());
        }
    }

    @Test
    void harvestingAndReplacingTheSamePanelDisqualifiesItEvenIfItLooksUnchanged() {
        for (var changed : new BlockPos[]{BlockPos.ZERO.above(), new BlockPos(0, 0, 0)}) {
            var refunds = new AtomicInteger();
            var result = HelioliftTerminalConstruction.paid(debit -> {
                debit.beginWrite(BlockPos.ZERO);
                debit.changed(changed);
                assertEquals(!changed.equals(BlockPos.ZERO), debit.ownsPlacement());
                debit.rolledBack();
                return DENIED;
            }, refunds::incrementAndGet);
            assertSame(DENIED, result);
            assertEquals(changed.equals(BlockPos.ZERO) ? 0 : 1, refunds.get());
        }
    }

    @Test
    void aThrowingPlacementListenerCanOnlyRefundAnUntouchedOrVerifiedRestoration() {
        for (int step = 0; step <= 2; step++) {
            var refunds = new AtomicInteger();
            var veto = new IllegalStateException();
            int completed = step;
            var error = assertThrows(IllegalStateException.class, () -> HelioliftTerminalConstruction.paid(debit -> {
                if (completed > 0) debit.beginWrite(BlockPos.ZERO);
                if (completed > 1) debit.rolledBack();
                throw veto;
            }, refunds::incrementAndGet));
            assertSame(veto, error);
            assertEquals(step == 1 ? 0 : 1, refunds.get());
        }
    }
}
