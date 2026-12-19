package com.dishanhai.gt_shanhai.common.recipe;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes;
import com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiVanillaRecipeTable;
import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Convert loaded fusion recipes into independent, plasma-powered stellar synthesis batches. */
public final class MillenniumFusionRecipes {
    private static final String PREFIX = "millennium_synthesis/fusion/";
    public static final ResourceLocation FUEL = new ResourceLocation("gtceu", "helium_plasma");
    public static final ResourceLocation BYPRODUCT = new ResourceLocation("gtceu", "raw_star_matter_plasma");

    private MillenniumFusionRecipes() {}

    public static boolean isFusion(ResourceLocation id) {
        return id != null && id.getNamespace().equals(GTDishanhaiMod.MOD_ID) && id.getPath().startsWith(PREFIX);
    }

    static ResourceLocation id(ResourceLocation source) {
        return new ResourceLocation(GTDishanhaiMod.MOD_ID, PREFIX + source.getNamespace() + "/" + source.getPath());
    }

    // GTLCore displays MK I–V using whole MEU. The first tier costs one standard synthesis charge.
    static long plasma(long startup) {
        long meu = startup / 1_000_000L;
        return 4_096L << (meu > 1280 ? 4 : meu > 640 ? 3 : meu > 320 ? 2 : meu > 160 ? 1 : 0);
    }

    static long byproduct(long startup) {
        return plasma(startup) / 256;
    }

    public static boolean isBatch(GTRecipe recipe) {
        return isFusion(recipe.id) && recipe.recipeType == DShanhaiRecipeTypes.MILLENNIUM_SYNTHESIS
                && recipe.data.contains("gt_shanhai:fusion_start_eu", net.minecraft.nbt.Tag.TAG_LONG);
    }

    // KubeJS's name map still contains unscaled durations for script recipes. Read the
    // final server table after GTL and the pack rules have finished, including on reload.
    public static void install(MinecraftServer server) {
        var manager = server.getRecipeManager();
        var target = DShanhaiRecipeTypes.MILLENNIUM_SYNTHESIS;
        var fuel = BuiltInRegistries.FLUID.get(FUEL);
        var raw = BuiltInRegistries.FLUID.get(BYPRODUCT);
        if (target == null || GTRecipeTypes.FUSION_RECIPES == null || fuel == Fluids.EMPTY || raw == Fluids.EMPTY) return;
        Map<ResourceLocation, Recipe<?>> additions = new LinkedHashMap<>();
        for (var source : manager.getAllRecipesFor(GTRecipeTypes.FUSION_RECIPES)) {
            if (source.id == null || manager.byKey(id(source.id)).isPresent()) continue;
            var copy = convert(source, target, fuel, raw);
            if (copy != null) additions.put(copy.id, copy);
            else GTDishanhaiMod.LOGGER.warn("Unsupported fusion recipe for stellar synthesis: {}", source.id);
        }
        if (additions.isEmpty()) return;
        ShanhaiVanillaRecipeTable.replaceEntries(server, target.registryName.toString(), additions, Set.of());
        for (var entry : additions.values()) target.getLookup().addRecipe((GTRecipe) entry);
        GTDishanhaiMod.LOGGER.info("Added {} fusion recipes to stellar synthesis", additions.size());
    }

    static GTRecipe convert(GTRecipe source, GTRecipeType target, Fluid fuel, Fluid raw) {
        // Only replace the reactor's electricity. Never drop another capability, catalyst or tick cost.
        var cap = FluidRecipeCapability.CAP;
        var inputs = source.getInputContents(cap);
        var outputs = source.getOutputContents(cap);
        if (source.duration <= 0 || source.isFuel || source.inputs.size() != 1 || inputs.isEmpty() || inputs.size() > 3
                || source.outputs.size() != 1 || outputs.size() != 1 || !source.tickOutputs.isEmpty()
                || source.tickInputs.keySet().stream().anyMatch(key -> key != EURecipeCapability.CAP)
                || !source.ingredientActions.isEmpty()) return null;
        var product = outputs.getFirst();
        if (!(product.content instanceof FluidIngredient fluid) || fluid.getAmount() <= 0
                || fluid.getAmount() > Long.MAX_VALUE / 2 || product.chance <= 0 || product.chance != product.maxChance) return null;
        var data = source.data.copy();
        long startup = data.getLong("eu_to_start");
        if (startup < 0) return null;
        data.remove("eu_to_start");
        data.putLong("gt_shanhai:fusion_start_eu", startup);
        var in = source.copyContents(source.inputs, null);
        var out = source.copyContents(source.outputs, null);
        in.get(cap).addFirst(new Content(FluidIngredient.of(plasma(startup), fuel), 10000, 10000, 0, null, null));
        ((FluidIngredient) out.get(cap).getFirst().content).setAmount(fluid.getAmount() * 2);
        out.get(cap).add(new Content(FluidIngredient.of(byproduct(startup), raw), 10000, 10000, 0, null, null));
        return new GTRecipe(target, id(source.id), in, out, new HashMap<>(), new HashMap<>(),
                new HashMap<>(source.inputChanceLogics), new HashMap<>(source.outputChanceLogics),
                new HashMap<>(), new HashMap<>(), new ArrayList<>(source.conditions), new ArrayList<>(),
                data, source.duration, false);
    }
}
