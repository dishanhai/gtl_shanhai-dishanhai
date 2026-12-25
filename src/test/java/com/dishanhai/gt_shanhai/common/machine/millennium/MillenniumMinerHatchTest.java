package com.dishanhai.gt_shanhai.common.machine.millennium;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumMinerHatchTest {
    @Test
    void oneBoardPerUseReturnsTheActualStackAndNeverAttachesADuplicateToTheDrop() {
        var rack = new MillenniumMinerHatch.Rack();
        var stock = new ItemStack(Items.PAPER, 5);
        var unrelated = new ItemStack(Items.STICK);
        assertFalse(rack.install(unrelated, Items.PAPER));
        assertEquals(1, unrelated.getCount());
        for (int slot = 0; slot < 4; slot++) {
            stock.getOrCreateTag().putInt("Serial", slot);
            assertTrue(rack.install(stock, Items.PAPER));
        }
        assertFalse(rack.install(stock, Items.PAPER));
        assertEquals(1, stock.getCount());

        var saved = new CompoundTag();
        rack.save(saved, false);
        var loaded = new MillenniumMinerHatch.Rack();
        loaded.load(saved, Items.PAPER);
        loaded.load(saved, Items.PAPER);
        loaded.save(saved, true);
        assertTrue(saved.isEmpty());
        for (int slot = 3; slot >= 0; slot--) {
            var removed = loaded.take();
            assertTrue(removed.is(Items.PAPER));
            assertEquals(1, removed.getCount());
            assertEquals(slot, removed.getOrCreateTag().getInt("Serial"));
        }
        assertTrue(loaded.take().isEmpty());
        loaded.save(saved, false);
        assertTrue(saved.isEmpty());
    }

    @Test
    void persistedRackCannotInstallArbitraryItemsStackedBoardsOrExtraSlots() {
        var rack = new MillenniumMinerHatch.Rack();
        var saved = new CompoundTag();
        var list = new ListTag();
        list.add(new ItemStack(Items.STICK).save(new CompoundTag()));
        list.add(new ItemStack(Items.PAPER, 2).save(new CompoundTag()));
        list.add(new CompoundTag());
        list.add(new ItemStack(Items.PAPER).save(new CompoundTag()));
        list.add(new ItemStack(Items.PAPER).save(new CompoundTag()));
        saved.put("MillenniumMiningBoards", list);
        rack.load(saved, Items.PAPER);
        assertTrue(rack.take().is(Items.PAPER));
        assertTrue(rack.take().isEmpty());
    }
}
