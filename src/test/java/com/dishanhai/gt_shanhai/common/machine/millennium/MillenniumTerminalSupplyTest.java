package com.dishanhai.gt_shanhai.common.machine.millennium;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import com.dishanhai.gt_shanhai.common.item.ShanhaiUltimateTerminalConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumTerminalSupplyTest {
    @Test void scanHandsOnceThenRemainingHotbarAndInventoryWithoutArmor() {
        for (int hand = 0; hand < 9; hand++) {
            var order = MillenniumTerminalSupply.slots(hand);
            assertEquals(hand, order[0]);
            assertEquals(40, order[1]);
            assertEquals(37, Arrays.stream(order).distinct().count());
            assertEquals(37, order.length);
            int next = 2;
            for (int i = 0; i < 36; i++) if (i != hand) assertEquals(i, order[next++]);
        }
        assertThrows(IllegalArgumentException.class, () -> MillenniumTerminalSupply.slots(9));
    }

    @Test void gtlRequiresEnabledCompleteLocalBinding() {
        var root = new CompoundTag();
        var bound = new CompoundTag();
        String dim = "minecraft:overworld";
        bound.putString("dim", dim);
        bound.putInt("X", -33);
        bound.putInt("Y", 128);
        bound.putInt("Z", 0);
        root.put("BoundAE", bound);
        assertNull(MillenniumTerminalSupply.gtlBinding(root, dim));
        root.putBoolean("AEMode", true);
        assertEquals(new BlockPos(-33, 128, 0), MillenniumTerminalSupply.gtlBinding(root, dim));
        assertNull(MillenniumTerminalSupply.gtlBinding(root, "minecraft:the_nether"));
        for (String key : new String[]{"X", "Y", "Z", "dim"}) {
            var copy = root.copy();
            copy.getCompound("BoundAE").remove(key);
            assertNull(MillenniumTerminalSupply.gtlBinding(copy, dim));
        }
    }

    @Test void readingLegacyModeNeverBindsOrMutatesAnInventoryStack() {
        var stack = new ItemStack(Items.PAPER);
        assertNull(MillenniumTerminalSupply.shanhaiBinding(stack));
        assertFalse(stack.hasTag());
        var pos = GlobalPos.of(Level.NETHER, new BlockPos(-34, 65, 71));
        ShanhaiUltimateTerminalConfig.setBoundAe(stack, pos);
        assertNull(MillenniumTerminalSupply.shanhaiBinding(stack));
        var cfg = stack.getTagElement(ShanhaiUltimateTerminalConfig.ROOT_KEY);
        assertNotNull(cfg);
        cfg.remove("TerminalUuid");
        cfg.putBoolean("AeRequestMode", true);
        var before = cfg.copy();
        assertEquals(pos, MillenniumTerminalSupply.shanhaiBinding(stack));
        assertEquals(before, cfg);
        cfg.getCompound("BoundAE").remove("Pos");
        assertNull(MillenniumTerminalSupply.shanhaiBinding(stack));
    }

    @Test void rejectedPlacementReturnsOneUnitToItsOwnNetworkOnly() {
        var key = AEItemKey.of(Items.IRON_BLOCK);
        var source = IActionSource.empty();
        class Stock implements MEStorage {
            int count = 1;
            boolean reject;
            public Component getDescription() { return Component.empty(); }
            public long extract(AEKey what, long n, Actionable mode, IActionSource actor) {
                assertSame(source, actor);
                assertEquals(1, n);
                if (!key.equals(what) || count == 0) return 0;
                if (mode == Actionable.MODULATE) count--;
                return 1;
            }
            public long insert(AEKey what, long n, Actionable mode, IActionSource actor) {
                assertSame(source, actor);
                assertEquals(key, what);
                assertEquals(1, n);
                if (reject) return 0;
                if (mode == Actionable.MODULATE) count++;
                return 1;
            }
        }
        var first = new Stock();
        var second = new Stock();
        var a = new MillenniumTerminalSupply.Account(first, source, null);
        var b = new MillenniumTerminalSupply.Account(second, source, null);
        assertFalse(a.withdraw(AEItemKey.of(Items.DIRT)));
        assertTrue(a.withdraw(key));
        assertFalse(a.withdraw(key));
        assertTrue(b.withdraw(key));
        assertTrue(new MillenniumTerminalSupply.Receipt(b, key).restore());
        assertEquals(1, second.count);
        assertEquals(0, first.count);
        first.reject = true;
        assertFalse(new MillenniumTerminalSupply.Receipt(a, key).restore());
        assertEquals(1, second.count);
        assertEquals(0, first.count);
    }
}
