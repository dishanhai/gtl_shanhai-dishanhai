package com.dishanhai.gt_shanhai.mixin;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HarmonyMachineBypassMixinSourceTest {

    private static final Path SOURCE = Path.of("src", "main", "java", "com", "dishanhai",
            "gt_shanhai", "mixin", "HarmonyMachineBypassMixin.java");

    @Test
    void preservesCoreFluidHooksWithoutShortCircuitingAdditionsStartup() throws Exception {
        String source = Files.readString(SOURCE);

        assertTrue(source.contains("@Mixin(value = org.gtlcore.gtlcore.common.machine.multiblock.electric.HarmonyMachine.class, remap = false, priority = 1500)"),
                "保留 HarmonyMachine 原有注入优先级");
        assertTrue(source.contains("gtShanhai$lockHarmonyFluidsBeforeModifier"));
        assertFalse(source.contains("gtladditions$consumeCosmosStartup"));
        assertFalse(source.contains("gtladditions$consumeAstralStartup"));
        assertFalse(source.contains("consumeStartup$gtladditions"));
        assertFalse(source.contains("checkStartupPrerequisites$gtladditions"));
    }
}
