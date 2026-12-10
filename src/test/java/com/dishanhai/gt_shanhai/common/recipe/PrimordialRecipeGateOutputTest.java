package com.dishanhai.gt_shanhai.common.recipe;

import com.gregtechceu.gtceu.api.recipe.ingredient.SizedIngredient;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrimordialRecipeGateOutputTest {

    private static final ResourceLocation TARGET = new ResourceLocation("minecraft", "iron_ingot");
    private static final Set<ResourceLocation> TARGETS =
            Set.of(new ResourceLocation("minecraft", "gold_ingot"), TARGET);

    @Test
    void findsEitherIdInAllSupportedRegularOutputForms() {
        assertTrue(matches(new ItemStack(Items.IRON_INGOT)));
        assertTrue(matches(Ingredient.of(Items.GOLD_INGOT)));
        assertTrue(matches(SizedIngredient.create(Ingredient.of(Items.IRON_INGOT), 2)));
        assertFalse(matches(new ItemStack(Items.COPPER_INGOT)));
    }

    @Test
    void primordialGateChecksOnlyRegularOutputsWhileCoinForgeKeepsItsTickOutputGate() throws Exception {
        String source = Files.readString(Path.of(
                "src/main/java/com/dishanhai/gt_shanhai/common/recipe/CoinForgeLoadGate.java"));
        String primordialMatcher = source.substring(source.indexOf("static boolean outputsAnyMachineId"),
                source.indexOf("private static int stripManager"));
        assertTrue(primordialMatcher.contains("!machineIds.isEmpty()"));
        assertTrue(primordialMatcher.contains("gt.outputs"));
        assertFalse(primordialMatcher.contains("tickOutputs"));
        assertTrue(source.contains("containsMachineId(recipe.tickOutputs, MACHINE_IDS)"));
    }

    private static boolean matches(Object output) {
        return CoinForgeLoadGate.matchesOutputItem(output, TARGETS);
    }
}
