package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.common.machine.part.HatchGuide.Kind;
import com.dishanhai.gt_shanhai.integration.jade.provider.HatchReadings.Row;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

class HatchNetworkReadingsTest {
    private static final String PREFIX = "gt_shanhai.hatch.jade.net.";

    private static List<Row> read(Kind kind, CompoundTag data, boolean details) {
        var out = new HatchReadings();
        HatchNetworkReadings.append(out, kind, data, details);
        assertTrue(out.rows().size() <= (details ? 6 : 3));
        return out.rows();
    }

    private static CompoundTag online() {
        var data = new CompoundTag();
        data.putBoolean("online", false);
        data.putBoolean("nodeOnline", true);
        data.putBoolean("powered", true);
        data.putBoolean("active", true);
        return data;
    }

    private static TranslatableContents translation(Component component) {
        return assertInstanceOf(TranslatableContents.class, component.getContents());
    }

    private static Row find(List<Row> rows, String label) {
        return rows.stream().filter(row -> translation(row.label()).getKey().equals(PREFIX + label))
                .findFirst().orElseThrow(() -> new AssertionError("Missing " + label));
    }

    @Test
    void distinguishOnlineInactiveUnpoweredAndOfflineFromMissingNodeData() {
        var data = online();
        for (String expected : List.of("active", "inactive", "unpowered", "offline")) {
            Row state = find(read(Kind.BUS, data, false), "node");
            assertEquals(PREFIX + expected, translation(state.value()).getKey());
            assertEquals(!expected.equals("active"), state.warning());
            switch (expected) {
                case "active" -> data.putBoolean("active", false);
                case "inactive" -> {
                    data.putBoolean("online", true); // machine cache may lag behind its node
                    data.putBoolean("nodeOnline", false);
                    data.putBoolean("powered", false);
                }
                case "unpowered" -> data.putBoolean("powered", true);
            }
        }
        data.remove("powered");
        assertTrue(read(Kind.BUS, data, false).isEmpty());
    }

    @Test
    void shortageIsSeparateFromStockAndCraftingJobs() {
        var data = online();
        data.putInt("slots", 6);
        data.putInt("configured", 4);
        data.putInt("stocked", 3);
        data.putInt("pendingSlots", 2);
        data.putInt("jobs", 0);
        for (Kind kind : List.of(Kind.BUS, Kind.FLUID, Kind.DUAL, Kind.STOCK)) {
            var basic = read(kind, data, false);
            assertArrayEquals(new Object[]{4, 6}, translation(find(basic, "configured").value()).getArgs());
            assertTrue(find(basic, "shortage").warning());
            assertEquals("2", find(basic, "shortage").value().getString());
            var details = read(kind, data, true);
            assertEquals("0", find(details, "jobs").value().getString());
            assertEquals("3", find(details, kind == Kind.STOCK ? "me_stock" : "local_stock").value().getString());
        }
        data.remove("pendingSlots");
        data.putInt("jobs", -1);
        data.putString("stocked", "0");
        assertEquals(2, read(Kind.BUS, data, true).size());
    }

    @Test
    void pageCountsDoNotMeasureTotalFilterCapacityOrCellOccupancy() {
        var data = online();
        data.putInt("slots", 32);
        data.putInt("configured", 16);
        data.putInt("stocked", 12);
        var tag = read(Kind.TAG, data, true);
        assertEquals("32", find(tag, "filter_limit").value().getString());
        assertEquals("16", find(tag, "page_configured").value().getString());
        assertEquals("12", find(tag, "page_stock").value().getString());
        var disk = find(read(Kind.DISK, data, false), "cells");
        assertArrayEquals(new Object[]{12, 32}, translation(disk.value()).getArgs());
        data.putInt("stocked", 32);
        assertTrue(find(read(Kind.DISK, data, false), "cells_full").warning());
        data.remove("stocked");
        assertEquals("32", find(read(Kind.DISK, data, false), "slots").value().getString());
    }

    @Test
    void bothMatricesReportLocalKeysWithoutRequiringASlotCapacity() {
        var data = online();
        data.putInt("stocked", 7);
        data.putBoolean("cacheReady", false);
        assertEquals("7", find(read(Kind.PHASE, data, true), "buffer").value().getString());
        for (String mode : List.of("BALANCED", "ITEMS_FIRST", "FLUIDS_FIRST", "SMALL_FIRST")) {
            data.putString("outputModeId", mode);
            var rows = read(Kind.RAIL, data, false);
            assertEquals("7", find(rows, "buffer").value().getString());
            assertEquals("gt_shanhai.star_lifter.jade.output_mode." + mode.toLowerCase(Locale.ROOT),
                    translation(find(rows, "mode").value()).getKey());
        }
        data.putInt("failedKeys", 1);
        data.putInt("networkCooldown", 5);
        data.putString("flushBudget", "128/512");
        var warning = find(read(Kind.RAIL, data, false), "cooldown");
        assertTrue(warning.warning());
        assertArrayEquals(new Object[]{1, 5}, translation(warning.value()).getArgs());
        var details = read(Kind.RAIL, data, true);
        assertEquals("7", find(details, "buffer").value().getString());
        assertEquals("128/512", find(details, "budget").value().getString());
        assertFalse(find(details, "cache").warning());
    }

    @Test
    void partialCooldownDoesNotInventTheOtherCounterOrDisplayUntrustedStrings() {
        var data = new CompoundTag();
        data.putString("outputModeId", "unknown");
        data.putString("outputMode", "unexpected");
        data.putString("flushBudget", "1/2\n3/4");
        assertTrue(read(Kind.RAIL, data, true).isEmpty());
        data.putInt("networkCooldown", 2);
        var onlyRounds = translation(find(read(Kind.RAIL, data, false), "cooldown").value());
        assertEquals(PREFIX + "rounds", onlyRounds.getKey());
        assertArrayEquals(new Object[]{2}, onlyRounds.getArgs());
        data.remove("networkCooldown");
        data.putInt("failedKeys", 0);
        var onlyKeys = find(read(Kind.RAIL, data, true), "cooldown");
        assertFalse(onlyKeys.warning());
        assertEquals(PREFIX + "keys", translation(onlyKeys.value()).getKey());
        assertArrayEquals(new Object[]{0}, translation(onlyKeys.value()).getArgs());
    }
}
