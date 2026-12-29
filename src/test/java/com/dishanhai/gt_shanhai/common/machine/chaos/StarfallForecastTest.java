package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.dishanhai.gt_shanhai.common.item.StarfallRecovery.Result;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StarfallForecastTest {
    private static OrbitalComputation sample(boolean feed, int axes) {
        var tag = new CompoundTag();
        tag.putBoolean("enabled", true);
        tag.putBoolean("initialized", true);
        tag.putBoolean("startupComplete", true);
        var ledger = new OrbitalComputation();
        ledger.read(tag);
        if (feed) assertTrue(ledger.offer(0));
        ledger.advanceInstalled(100, true, true, false, 5740, 0x5EED, (1 << axes) - 1, -1, 12, 4, false, null);
        return ledger;
    }

    @Test
    void onlyRealProcessingWithinTheLatestWindowCounts() {
        var ledger = sample(true, 6);
        assertFalse(StarfallForecast.processing(ledger, -1, 0));
        assertFalse(StarfallForecast.processing(ledger, 100, 99));
        assertTrue(StarfallForecast.processing(ledger, 100, 100));
        assertTrue(StarfallForecast.processing(ledger, 100, 119));
        assertFalse(StarfallForecast.processing(ledger, 100, 120));
        assertFalse(StarfallForecast.processing(sample(false, 6), 100, 100));
        assertFalse(StarfallForecast.processing(sample(true, 0), 100, 100));
        var missingPort = sample(true, 6);
        missingPort.advanceInstalled(120, true, false, false, 5740, 0x5EED, 63, -1, 12, 4, false, null);
        assertFalse(StarfallForecast.processing(missingPort, 120, 120));
        var reopened = new OrbitalComputation();
        reopened.read(ledger.save());
        assertFalse(StarfallForecast.processing(reopened, 100, 101));
        ledger.toggle(101);
        assertFalse(StarfallForecast.processing(ledger, 100, 101));
        ledger.toggle(102);
        assertFalse(StarfallForecast.processing(ledger, 100, 102));
    }

    @Test
    void singleRelicCanBeExchangedInPlaceButCannotBeSpentTwice() {
        var slots = new ArrayList<>(List.of(new ItemStack(Items.STONE, 64), new ItemStack(Items.PAPER)));
        assertEquals(Result.FORECAST, StarfallForecast.exchange(slots, 1, Items.PAPER, Items.STICK));
        assertTrue(slots.get(1).is(Items.STICK));
        assertEquals(1, slots.get(1).getCount());
        assertEquals(Result.DENIED, StarfallForecast.exchange(slots, 1, Items.PAPER, Items.STICK));
        assertEquals(64, slots.get(0).getCount());
    }

    @Test
    void stackedRelicsRequireSpaceAndNeverMergeWithMarkedForecasts() {
        var held = new ItemStack(Items.PAPER, 3);
        var marked = new ItemStack(Items.STICK);
        marked.getOrCreateTag().putBoolean("marked", true);
        var full = new ItemStack(Items.STICK, 64);
        var slots = new ArrayList<>(List.of(held, marked, full));
        assertEquals(Result.FULL, StarfallForecast.exchange(slots, 0, Items.PAPER, Items.STICK));
        assertEquals(3, held.getCount());
        slots.add(ItemStack.EMPTY);
        assertEquals(Result.FORECAST, StarfallForecast.exchange(slots, 0, Items.PAPER, Items.STICK));
        assertEquals(2, held.getCount());
        assertTrue(slots.get(3).is(Items.STICK));
        assertEquals(Result.FORECAST, StarfallForecast.exchange(slots, 0, Items.PAPER, Items.STICK));
        assertEquals(1, held.getCount());
        assertEquals(1, marked.getCount());
        assertEquals(64, full.getCount());
        assertEquals(2, slots.get(3).getCount());
    }
}
