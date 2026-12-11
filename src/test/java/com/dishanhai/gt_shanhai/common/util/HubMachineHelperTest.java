package com.dishanhai.gt_shanhai.common.util;

import com.dishanhai.gt_shanhai.testutil.MixinConfigs;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HubMachineHelperTest {

    @Test
    void clampsBeforeAddingMaximumParallelAndThreadCounts() {
        assertEquals(Long.MAX_VALUE, HubMachineHelper.addUpTo(Long.MAX_VALUE, 1, Long.MAX_VALUE));
        assertEquals(Long.MAX_VALUE, HubMachineHelper.addUpTo(Long.MAX_VALUE - 1, 100_000_000, Long.MAX_VALUE));
        assertEquals(0L, HubMachineHelper.addUpTo(0, 1, 0));
        assertEquals(5L, HubMachineHelper.addUpTo(4, 1, 6));
    }

    @Test
    void combinesHalfStepsWithThreadAndCreateBonusesBeforeIntegerProjection() {
        assertEquals(1.5, HubMachineHelper.outputMultiplier(1.5f, 1, false));
        assertEquals(3.0, HubMachineHelper.outputMultiplier(1.5f, 2, false));
        assertEquals(3.0, HubMachineHelper.outputMultiplier(1.5f, 1, true));
        assertEquals(19_327_352_823.0, HubMachineHelper.outputMultiplier(4.5f, Integer.MAX_VALUE, true));
    }

    @Test
    void forcesOutputChanceBeforeParallelChanceIsRolled() throws Exception {
        String helper = Files.readString(Path.of(
                "src/main/java/com/dishanhai/gt_shanhai/common/util/HubMachineHelper.java"));
        String mixin = Files.readString(Path.of(
                "src/main/java/com/dishanhai/gt_shanhai/mixin/ParallelOutputChanceBypassMixin.java"));
        String mixinConfig = MixinConfigs.readAll();

        assertTrue(mixin.contains("public static GTRecipe getRecipeOutputChance("));
        assertTrue(mixin.contains("HubMachineHelper.hasChanceBypass(controller)"));
        assertTrue(mixin.contains("HubMachineHelper.forceFullOutputChance(recipe)"));
        assertFalse(mixin.contains("@ModifyVariable"));
        assertTrue(mixinConfig.contains("\"ParallelOutputChanceBypassMixin\""));
        assertTrue(helper.contains("GTRecipe copy = recipe.copy();"));
        assertTrue(helper.contains("applyFullOutputChance(copy);"));
        assertTrue(helper.contains("forceFullChance(recipe.outputs);"));
        assertTrue(helper.contains("forceFullChance(recipe.tickOutputs);"));
        assertTrue(helper.contains("content.chance = content.maxChance;"));
    }
}
