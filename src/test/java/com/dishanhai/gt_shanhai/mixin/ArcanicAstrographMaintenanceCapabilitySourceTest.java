package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.testutil.MixinConfigs;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ArcanicAstrographMaintenanceCapabilitySourceTest {

    private static final Path SOURCE = Path.of(
            "src", "main", "java", "com", "dishanhai", "gt_shanhai", "mixin",
            "ArcanicAstrographMaintenanceCapabilityMixin.java");
    @Test
    void restoresHubCapabilitiesForAllFormedWorkableControllersWithoutDuplicatingModifiers() throws Exception {
        String source = Files.readString(SOURCE);
        String mixinConfig = MixinConfigs.readAll();

        assertTrue(source.contains("@Mixin(value = WorkableMultiblockMachine.class, remap = false, priority = 1500)"));
        assertFalse(source.contains("instanceof ArcanicAstrograph"));
        assertTrue(source.contains("maintenanceHatchEnabled.get()"));
        assertTrue(source.contains("!controller.isFormed()"));
        assertTrue(source.contains("HubMachineHelper.findHub(controller)"));
        assertTrue(source.contains("HubMachineHelper.findMountedHub(controller)"));
        assertTrue(source.contains("HubMachineHelper.permitsResearch(controller, hub, recipe)"));
        assertTrue(source.contains("\"maintenanceMachine\""));
        assertTrue(source.contains("\"dataAccessHatch\""));
        assertTrue(source.contains("method = \"upDate\""));
        assertTrue(mixinConfig.contains("\"ArcanicAstrographMaintenanceCapabilityMixin\""));
        assertFalse(source.contains("hatch.modifyRecipe("));
        assertFalse(source.contains("getDurationMultiplier("));
    }

    @Test
    void rebindsOnlySecondaryHubParallelRouteAfterNativeUpdate() throws Exception {
        String source = Files.readString(SOURCE).replaceAll("\\s+", " ");
        assertTrue(source.contains("@Inject(method = \"upDate\", at = @At(\"TAIL\"), remap = false)"));
        assertTrue(source.contains("boolean parallelNormalized = self instanceof IRecipeCapabilityMachine capabilities"
                + " && capabilities.getParallelHatch() instanceof DShanhaiMaintenanceHatchMachine nativeHub"
                + " && nativeHub != hatch && gtShanhai$setField(self, \"parallelHatch\", hatch);"));
    }

    @Test
    void ordinaryThreadBudgetDoesNotRestoreSecondaryHubParallelism() throws Exception {
        String source = Files.readString(Path.of("src/main/java/com/dishanhai/gt_shanhai/common/machine/thread/",
                "NativeRecipeThreadRuntime.java")).replaceAll("\\s+", " ");
        String ordinaryBudget = source.substring(source.indexOf("long total = 1L;"), source.indexOf("return total;"));
        assertTrue(ordinaryBudget.contains("var hub = HubMachineHelper.findHub(controller);"));
        assertTrue(ordinaryBudget.contains("if (hub != null && part instanceof DShanhaiMaintenanceHatchMachine"
                + " && part != hub) continue; if (part instanceof IParallelHatch parallel)"
                + " total = Math.max(total, parallel.getCurrentParallel());"));
    }
}
