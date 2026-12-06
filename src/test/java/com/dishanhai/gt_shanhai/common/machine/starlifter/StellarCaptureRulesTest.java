package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StellarCaptureRulesTest {
    @Test
    void readsExactItemCostsAndCapacity() {
        var rule = parse("144000", """
                [{"item":"minecraft:nether_star","count":8},{"item":"minecraft:diamond","count":4}]
                """);
        assertEquals(144_000, rule.workTicks());
        assertEquals(Map.of(Items.NETHER_STAR, 8, Items.DIAMOND, 4), rule.items());
    }

    @Test
    void rejectsInvalidNumbersAndCostsThatCannotBePaid() {
        var validItems = "[{\"item\":\"minecraft:diamond\",\"count\":4}]";
        for (var invalidCapacity : new String[]{"0", "1.5", "4294967297", "\"144000\""}) {
            assertThrows(JsonSyntaxException.class, () -> parse(invalidCapacity, validItems));
        }
        for (var invalidItems : new String[]{
                "[]",
                "[{\"item\":\"minecraft:diamond\",\"count\":4.5}]",
                "[{\"item\":\"minecraft:diamond\",\"count\":1},{\"item\":\"minecraft:diamond\",\"count\":2}]",
                "[{\"item\":\"gt_shanhai:unknown\",\"count\":1}]",
                "[{\"item\":\"minecraft:diamond_sword\",\"count\":37}]"
        }) {
            assertThrows(JsonSyntaxException.class, () -> parse("144000", invalidItems));
        }
    }

    @Test
    void anOversizedClassicRequestLeavesReserveAvailableForASmallerRecipe() throws Exception {
        var entry = new CompoundTag();
        entry.putLong("Center", BlockPos.ZERO.asLong());
        entry.putLong("Spent", StellarCaptureRules.current().workTicks() - 2);
        entry.putInt("BlockedCost", 4);
        var entries = new ListTag();
        entries.add(entry);
        var saved = new CompoundTag();
        saved.put("CaptureReserves", entries);

        var savedDataClass = Class.forName(StarLifterWorld.class.getName() + "$Data");
        var load = savedDataClass.getDeclaredMethod("load", CompoundTag.class);
        load.setAccessible(true);
        var reserves = savedDataClass.getDeclaredField("reserves");
        reserves.setAccessible(true);
        var reserve = (StarLifterWorld.CaptureReserve) ((Map<?, ?>) reserves.get(load.invoke(null, saved))).get(BlockPos.ZERO);

        assertEquals(2, reserve.remaining());
        assertEquals(4, reserve.blockedCost());
        assertFalse(reserve.depleted());
        reserve.extract(1);
        assertEquals(0, reserve.blockedCost());
        assertFalse(reserve.depleted());
        reserve.extract(1);
        assertTrue(reserve.depleted());
        reserve.replenish();
        assertFalse(reserve.depleted());
        assertEquals(StellarCaptureRules.current().workTicks(), reserve.remaining());
    }

    @Test
    void classicAdmissionCoversTheWholeBatchButKeepsCheapRecipesAvailable() {
        long remaining = 1_200;

        assertTrue(remaining < StarLifterControllerMachine.captureBatchCost(2_800, 1));
        assertTrue(remaining >= StarLifterControllerMachine.captureBatchCost(300, 4));
        assertEquals((long) Integer.MAX_VALUE * Integer.MAX_VALUE,
                StarLifterControllerMachine.captureBatchCost(Integer.MAX_VALUE, Integer.MAX_VALUE));
    }

    @Test
    void anAlreadyStartedLegacyBatchCanSpendItsLastPartialTick() throws Exception {
        var entry = new CompoundTag();
        entry.putLong("Center", BlockPos.ZERO.asLong());
        entry.putLong("Spent", StellarCaptureRules.current().workTicks() - 2);
        var entries = new ListTag();
        entries.add(entry);
        var saved = new CompoundTag();
        saved.put("CaptureReserves", entries);

        var savedDataClass = Class.forName(StarLifterWorld.class.getName() + "$Data");
        var load = savedDataClass.getDeclaredMethod("load", CompoundTag.class);
        load.setAccessible(true);
        var reserves = savedDataClass.getDeclaredField("reserves");
        reserves.setAccessible(true);
        var reserve = (StarLifterWorld.CaptureReserve) ((Map<?, ?>) reserves.get(load.invoke(null, saved))).get(BlockPos.ZERO);

        assertTrue(reserve.extract(4));
        assertFalse(reserve.extract(4));

        assertEquals(0, reserve.remaining());
        assertEquals(StellarCaptureRules.current().workTicks(), reserve.spent());
    }

    private static StellarCaptureRules.Rules parse(String ticks, String items) {
        return StellarCaptureRules.parse(JsonParser.parseString("""
                {"work_ticks":%s,"reactivation_items":%s}
                """.formatted(ticks, items)).getAsJsonObject());
    }
}
