package com.dishanhai.gt_shanhai.client.gui.recipe;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumFuel;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumRecipeCardTest {
    @Test
    void cardsDistinguishFuelTierFromInstalledStage() {
        String[] tiers = {"Ⅰ", "Ⅱ", "Ⅲ", "Ⅳ"};
        String[] stages = {"Ⅰ", "Ⅲ", "Ⅴ", "Ⅵ"};
        assertEquals(28, MillenniumFuel.ALL.size());
        for (var fuel : MillenniumFuel.ALL) {
            int index = fuel.tier() - 1;
            String key = index == 0 ? "gt_shanhai.production.fuelAuto" : "gt_shanhai.production.fuelPlan";
            assertEquals(Component.translatable(key, tiers[index], stages[index]),
                    MillenniumRecipeCard.fuelReadings(fuel)[0], fuel.job());
        }
    }

    @Test
    void ratingsAllowUnresearchedCreativeStagesAndSaturateInsteadOfWrapping() {
        long[] minimum = {256L, 512L, 768L, 1_024L};
        for (var fuel : MillenniumFuel.ALL) {
            assertEquals(minimum[fuel.tier() - 1], fuel.minimumCwu(), fuel.job());
            assertEquals(fuel.cwu(MillenniumTech.empty().cwu(false)), fuel.minimumCwu(), fuel.job());
            assertEquals(2_097_152L * fuel.tier(), fuel.cwu(2_097_152));
            assertEquals(Long.MAX_VALUE, fuel.cwu(Long.MAX_VALUE));
            assertEquals(0, fuel.cwu(0));
            var details = MillenniumRecipeCard.fuelReadings(fuel);
            assertEquals(Component.translatable("gt_shanhai.production.cwuFactor", fuel.tier()), details[5]);
        }
        var peak = MillenniumRecipeCard.fuelReadings(MillenniumFuel.find("strange_annihilation_fuel_rod"));
        assertEquals(Component.translatable("gt_shanhai.production.batchEU", "3.2E63"), peak[2]);
        assertEquals(Component.translatable("gt_shanhai.production.rodInput"), peak[6]);
        for (var fuel : MillenniumFuel.ALL) {
            var tips = java.util.Arrays.asList(MillenniumRecipeCard.fuelReadings(fuel));
            assertEquals(fuel.wireless(), tips.contains(Component.translatable("gt_shanhai.production.wirelessOwner")));
            assertEquals(fuel.wireless(), tips.contains(Component.translatable("gt_shanhai.production.manualSteps")));
        }
    }

    @Test
    void generationTooltipsShowWeightedStandardBatchesAndCarryAcrossTiers() {
        String[] examples = {"helium", "mithril", "plutonium_241", "chaos"};
        int[] weights = {1, 3, 6, 12};
        String[] points = {"0.8", "4.8", "14.4", "144"};
        for (int i = 0; i < examples.length; i++) {
            var details = MillenniumRecipeCard.fuelReadings(MillenniumFuel.find(examples[i]));
            assertEquals(Component.translatable("gt_shanhai.production.researchStandard", weights[i], points[i]),
                    details[3], examples[i]);
            assertEquals(Component.translatable("gt_shanhai.production.researchCarry", 200), details[4], examples[i]);
        }
    }

    @Test
    void wirelessReadingsKeepTheWholeBatchAboveLongRange() {
        var details = MillenniumRecipeCard.fuelReadings(MillenniumFuel.find("chaos"));
        assertEquals(Component.translatable("gt_shanhai.production.fuelRate",
                "1E40", Component.literal("2,400")), details[1]);
        assertEquals(Component.translatable("gt_shanhai.production.batchEU", "2.4E43"), details[2]);
    }

    @Test
    void wiredAndFirstWirelessFuelUseTheirOwnOutputScales() {
        var helium = MillenniumRecipeCard.fuelReadings(MillenniumFuel.find("helium"));
        assertEquals(Component.translatable("gt_shanhai.production.fuelRate",
                "8,388,608", Component.literal("160")), helium[1]);
        assertEquals(Component.translatable("gt_shanhai.production.batchEU", "1,342,177,280"), helium[2]);
        var mithril = MillenniumRecipeCard.fuelReadings(MillenniumFuel.find("mithril"));
        assertEquals(Component.translatable("gt_shanhai.production.fuelRate",
                "1E12", Component.literal("320")), mithril[1]);
        assertEquals(Component.translatable("gt_shanhai.production.batchEU", "3.2E14"), mithril[2]);
    }
}
