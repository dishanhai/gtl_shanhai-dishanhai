package com.dishanhai.gt_shanhai.common.machine.heliolift;

import appeng.api.stacks.AEItemKey;
import com.dishanhai.gt_shanhai.testutil.VanillaTestBootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class HelioliftMaterialsTest {
    @Test
    void onlyTheThreeRegisteredHostsUseExactOrders() {
        for (var tier : HelioliftLayout.Tier.values()) {
            assertTrue(HelioliftMaterials.isController("gt_shanhai:" + tier.controllerId()));
            assertFalse(HelioliftMaterials.isController("other:" + tier.controllerId()));
            assertFalse(HelioliftMaterials.isController("gt_shanhai:" + tier.controllerId() + "_copy"));
        }
    }

    @Test
    void matchingRecoveredPanelsAreUsedOnceBeforeCountingPlainParts() {
        VanillaTestBootstrap.initialize();
        // Vanilla states stand in for independently canonicalised finishes in the plain JUnit registry.
        var first = Blocks.CAKE.defaultBlockState();
        var second = first.setValue(CakeBlock.BITES, 1);
        var matching = HelioliftMaterials.panelStack(Items.IRON_BLOCK, 0);
        var other = HelioliftMaterials.panelStack(Items.IRON_BLOCK, 1);
        var custom = other.copy();
        custom.getOrCreateTag().putString("extra", "unrelated");
        var inventory = Map.of(AEItemKey.of(matching), 1L, AEItemKey.of(custom), 9L);
        var lookups = new AtomicInteger();
        var panels = new HelioliftMaterials(state -> {
            lookups.incrementAndGet();
            var panel = HelioliftMaterials.panelStack(Items.IRON_BLOCK, state.getValue(CakeBlock.BITES));
            return inventory.getOrDefault(AEItemKey.of(panel), 0L);
        });
        assertTrue(panels.useRecoveredPanel(first));
        assertFalse(panels.useRecoveredPanel(second));
        assertFalse(panels.useRecoveredPanel(first));
        assertFalse(panels.useRecoveredPanel(second));
        assertEquals(2, lookups.get());
        assertEquals("0", matching.getTagElement("BlockStateTag").getString("panel"));
        assertFalse(ItemStack.isSameItemSameTags(other, matching));
        assertFalse(ItemStack.isSameItemSameTags(other, custom));
        assertFalse(ItemStack.isSameItemSameTags(other, new ItemStack(Items.IRON_BLOCK)));
        assertTrue(HelioliftMaterials.panelStack(first).isEmpty());
    }
}
