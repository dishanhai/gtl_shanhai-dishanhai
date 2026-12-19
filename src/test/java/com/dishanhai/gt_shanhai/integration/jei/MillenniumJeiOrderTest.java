package com.dishanhai.gt_shanhai.integration.jei;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumFuel;
import com.gregtechceu.gtceu.integration.jei.recipe.GTRecipeWrapper;
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumJeiOrderTest {
    private static ResourceLocation id(String job) {
        return new ResourceLocation("gt_shanhai", "millennium_generation/" + job);
    }

    @Test void tiersUseStandardPowerThenDurationWithComputationBetweenWiredAndWireless() {
        var expected = new ArrayList<>(MillenniumFuel.ALL.stream().map(MillenniumFuel::id).toList());
        expected.addAll(7, List.of(id("compute_helium"), id("compute_oxygen")));
        assertEquals(30, expected.size());
        assertEquals(expected, MillenniumJeiOrder.sorted(expected.reversed().stream(), value -> value).toList());
        for (int index = 0; index < expected.size(); index++) {
            assertEquals(index, MillenniumFuel.displayOrder(expected.get(index)));
        }
        for (int i = 1; i < MillenniumFuel.ALL.size(); i++) {
            var previous = MillenniumFuel.ALL.get(i - 1);
            var next = MillenniumFuel.ALL.get(i);
            assertTrue(previous.tier() <= next.tier(), next.job());
            if (previous.tier() != next.tier()) continue;
            int power = previous.rate("standard").compareTo(next.rate("standard"));
            assertTrue(power < 0 || power == 0 && previous.ticks() <= next.ticks(), next.job());
        }
    }

    @Test void filteredLookupsKeepOnlyTheirOwnEntriesAndPreserveUnknownOrder() {
        var foreign = new ResourceLocation("other", id("helium").getPath());
        var custom = id("custom");
        var subset = Stream.of(foreign, id("chaos"), custom, id("compute_oxygen"), id("oxygen"));
        assertEquals(List.of(id("oxygen"), id("compute_oxygen"), id("chaos"), foreign, custom),
                MillenniumJeiOrder.sorted(subset, value -> value).toList());
        assertEquals(Integer.MAX_VALUE, MillenniumFuel.displayOrder(null));
        assertEquals(Integer.MAX_VALUE, MillenniumFuel.displayOrder(foreign));
    }

    @Test void onlyGtWrappersOnTheGenerationPageReceiveASortedView() {
        var recipes = Stream.<GTRecipeWrapper>empty();
        var synthesis = RecipeType.create("gtceu", "millennium_synthesis", GTRecipeWrapper.class);
        var other = RecipeType.create("other", "millennium_generation", GTRecipeWrapper.class);
        var generation = RecipeType.create("gtceu", "millennium_generation", GTRecipeWrapper.class);
        assertSame(recipes, MillenniumJeiOrder.visible(synthesis, recipes));
        assertSame(recipes, MillenniumJeiOrder.visible(other, recipes));
        assertNotSame(recipes, MillenniumJeiOrder.visible(generation, recipes));
        var strings = Stream.of("z", "a");
        assertSame(strings, MillenniumJeiOrder.visible(RecipeType.create("gtceu", "millennium_generation", String.class),
                strings));
    }
}
