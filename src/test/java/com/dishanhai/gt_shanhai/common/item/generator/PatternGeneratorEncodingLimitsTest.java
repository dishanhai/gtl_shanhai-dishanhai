package com.dishanhai.gt_shanhai.common.item.generator;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.crafting.pattern.AEProcessingPattern;
import com.dishanhai.gt_shanhai.testutil.VanillaTestBootstrap;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PatternGeneratorEncodingLimitsTest {
    @Test void emptyAndOverfullSparseSidesCannotBecomeEligible() {
        VanillaTestBootstrap.initialize();
        var material = new GenericStack(AEItemKey.of(Items.IRON_INGOT), 1);
        int inputs = AEProcessingPattern.MAX_INPUT_SLOTS;
        int outputs = AEProcessingPattern.MAX_OUTPUT_SLOTS;
        assertFalse(PatternGeneratorRecipes.fitsProcessingSlots(List.of(), inputs, 1));
        assertTrue(PatternGeneratorRecipes.fitsProcessingSlots(Collections.nCopies(inputs, material), inputs, 1));
        assertFalse(PatternGeneratorRecipes.fitsProcessingSlots(Collections.nCopies(inputs + 1, material), inputs, 1));
        assertTrue(PatternGeneratorRecipes.fitsProcessingSlots(Collections.nCopies(outputs, material), outputs, 1));
        assertFalse(PatternGeneratorRecipes.fitsProcessingSlots(Collections.nCopies(outputs + 1, material), outputs, 1));
    }

    @Test void matchesTheActualAmountScalingAtOverflowBoundary() {
        VanillaTestBootstrap.initialize();
        var iron = AEItemKey.of(Items.IRON_INGOT);
        int factor = PatternGeneratorScale.outputFactor(64, 64);
        long largest = Long.MAX_VALUE / factor;
        assertTrue(PatternGeneratorRecipes.fitsProcessingSlots(List.of(new GenericStack(iron, largest)), 1, factor));
        assertEquals(largest * factor, PatternGeneratorScale.apply(largest, factor));
        assertFalse(PatternGeneratorRecipes.fitsProcessingSlots(List.of(new GenericStack(iron, largest + 1)), 1, factor));
        assertThrows(ArithmeticException.class, () -> PatternGeneratorScale.apply(largest + 1, factor));
    }
}
