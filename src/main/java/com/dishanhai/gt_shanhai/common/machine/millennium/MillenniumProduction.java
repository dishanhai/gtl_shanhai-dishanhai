package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedIngredient;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Ingredient;
import org.gtlcore.gtlcore.api.machine.trait.IRecipeCapabilityMachine;
import org.gtlcore.gtlcore.api.machine.trait.MEIORecipeHandlePart;
import org.gtlcore.gtlcore.api.machine.trait.RecipeHandlePart;
import org.gtlcore.gtlcore.api.recipe.ingredient.LongIngredient;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Only the five standard single-batch jobs participate in the controller's research. */
final class MillenniumProduction {
    static final MillenniumTech BASE = MillenniumTech.empty();
    private static final ResourceLocation GENERATION = new ResourceLocation("gtceu", "millennium_generation");
    private static final ResourceLocation SYNTHESIS = new ResourceLocation("gtceu", "millennium_synthesis");
    private static final List<ResourceLocation> GENERATORS = List.of(id(GENERATION, "helium"), id(GENERATION, "oxygen"));
    private static final List<ResourceLocation> ISOTOPES = List.of(id(SYNTHESIS, "deuterium"), id(SYNTHESIS, "tritium"));
    private static final ResourceLocation HATCH = id(SYNTHESIS, "research_hatch");
    private static final List<ResourceLocation> COMPUTE = List.of(id(GENERATION, "compute_helium"),
            id(GENERATION, "compute_oxygen"));

    private MillenniumProduction() {}

    private static ResourceLocation id(ResourceLocation type, String job) {
        return new ResourceLocation(GTDishanhaiMod.MOD_ID, type.getPath() + "/" + job);
    }

    static boolean computation(ResourceLocation id) { return id != null && COMPUTE.contains(id); }
    static boolean generator(ResourceLocation id) { return id != null && GENERATORS.contains(id); }
    static boolean synthesis(ResourceLocation id) { return id != null && (ISOTOPES.contains(id) || HATCH.equals(id)); }

    /** The two opt-in calculation jobs are deliberately excluded from identify() and research. */
    static boolean validComputation(GTRecipe recipe) {
        if (!computation(recipe.id) || !GENERATION.equals(recipe.recipeType.registryName)
                || recipe.duration != 200 || recipe.inputs.size() != 1 || !recipe.outputs.isEmpty()
                || !recipe.tickInputs.isEmpty() || !recipe.tickOutputs.isEmpty() || !recipe.ingredientActions.isEmpty()) {
            return false;
        }
        var inputs = recipe.getInputContents(FluidRecipeCapability.CAP);
        return inputs.size() == 1 && fluid(inputs.getFirst(), plasma(recipe.id), 4_096);
    }

    static String plasma(ResourceLocation id) {
        return id.getPath().endsWith("oxygen") || id.getPath().endsWith("/tritium")
                ? "gtceu:oxygen_plasma" : "gtceu:helium_plasma";
    }

    // The opt-in computation jobs can occupy the same plasma lookup entry as ordinary generators.
    static List<ResourceLocation> fallback(ResourceLocation type, MillenniumTech tech) {
        return GENERATION.equals(type) ? GENERATORS : discounted(type, tech);
    }

    static List<ResourceLocation> discounted(ResourceLocation type, MillenniumTech tech) {
        if (GENERATION.equals(type) && tech.fuel("helium") < BASE.fuel("helium")) return GENERATORS;
        if (SYNTHESIS.equals(type) && tech.fuel("deuterium") < BASE.fuel("deuterium")) return ISOTOPES;
        return List.of();
    }

    static String identify(ResourceLocation type, ResourceLocation id) {
        if (id == null) return "";
        if (GENERATION.equals(type) && GENERATORS.contains(id)
                || SYNTHESIS.equals(type) && (ISOTOPES.contains(id) || HATCH.equals(id))) {
            return id.getPath().substring(type.getPath().length() + 1);
        }
        return "";
    }

    /** Reject lower-cost replacements even when a data pack reuses one of our IDs. */
    static String job(GTRecipe recipe) {
        String job = identify(recipe.recipeType.registryName, recipe.id);
        if (job.isEmpty() || recipe.duration != BASE.duration(job) || !recipe.tickInputs.isEmpty()) return "";
        var fluids = recipe.getInputContents(FluidRecipeCapability.CAP);
        boolean isotope = ISOTOPES.contains(recipe.id);
        if (fluids.size() != (isotope ? 2 : 1) || !fluid(fluids.get(0), plasma(recipe.id), BASE.fuel(job))) return "";
        if (GENERATORS.contains(recipe.id)) {
            var power = recipe.getTickOutputContents(EURecipeCapability.CAP);
            return recipe.inputs.size() == 1 && recipe.outputs.isEmpty() && recipe.tickOutputs.size() == 1
                    && power.size() == 1 && power.getFirst().chance > 0
                    && power.getFirst().chance == power.getFirst().maxChance
                    && RecipeHelper.getOutputEUt(recipe) == 8_388_608L ? job : "";
        }
        if (!recipe.tickOutputs.isEmpty() || recipe.outputs.size() != 1) return "";
        if (isotope) {
            boolean deuterium = job.equals("deuterium");
            var products = recipe.getOutputContents(FluidRecipeCapability.CAP);
            return recipe.inputs.size() == 1 && products.size() == 1
                    && fluid(fluids.get(1), deuterium ? "gtceu:hydrogen" : "gtceu:deuterium", deuterium ? 16_000 : 8_000)
                    && fluid(products.get(0), "gtceu:" + job, deuterium ? 4_000 : 2_000) ? job : "";
        }
        var items = recipe.getInputContents(ItemRecipeCapability.CAP);
        var products = recipe.getOutputContents(ItemRecipeCapability.CAP);
        return recipe.inputs.size() == 2 && items.size() == 2 && products.size() == 1
                && item(items.get(0), "gtceu:computation_receiver_hatch")
                && item(items.get(1), "gt_shanhai:millennium_joint")
                && item(products.get(0), "gt_shanhai:millennium_research_hatch") ? job : "";
    }

    private static boolean fluid(Content content, String id, long amount) {
        if (content.chance <= 0 || content.chance != content.maxChance) return false;
        var fluid = FluidRecipeCapability.CAP.of(content.content);
        var variants = fluid.getStacks();
        return fluid.getAmount() == amount && variants.length == 1 && !variants[0].hasTag()
                && id.equals(BuiltInRegistries.FLUID.getKey(variants[0].getFluid()).toString());
    }

    private static boolean item(Content content, String id) {
        if (content.chance <= 0 || content.chance != content.maxChance) return false;
        var variants = ItemRecipeCapability.CAP.of(content.content).getItems();
        return variants.length == 1 && variants[0].getCount() == 1 && !variants[0].hasTag()
                && id.equals(BuiltInRegistries.ITEM.getKey(variants[0].getItem()).toString());
    }

    static GTRecipe preview(GTRecipe base, MillenniumTech tech, String job, String strategy) {
        if (job.isEmpty()) return base;
        boolean generating = generator(base.id);
        int duration = generating ? duration(tech.duration(job), strategy) : tech.duration(job);
        if (duration == base.duration && tech.fuel(job) == BASE.fuel(job)) return base;
        var next = base.copy();
        next.duration = duration;
        if (generating) RecipeHelper.setOutputEUt(next, power(strategy));
        var plasma = next.getInputContents(FluidRecipeCapability.CAP).get(0);
        ((FluidIngredient) plasma.content).setAmount(tech.fuel(job));
        return next;
    }

    static boolean fits(long output, long capacity) {
        return output >= 0 && output <= capacity;
    }

    static long power(String strategy) {
        return switch (strategy) {
            case "eco" -> 4_194_304L;
            case "overdrive" -> 16_777_216L;
            default -> 8_388_608L;
        };
    }

    static int duration(int standard, String strategy) {
        return switch (strategy) {
            case "eco" -> standard * 5 / 2;
            // Nearest whole tick: oxygen lasts 77 ticks at twice the standard power.
            case "overdrive" -> (standard * 2 + 2) / 5;
            default -> standard;
        };
    }

    /**
     * GTLCore 1.2.3.3-fix5 rolls back extraction only. Its output helper discards
     * the unaccepted portion. Keep that portion on the paid GT recipe instead,
     * including across chunk unloads. All participating outputs are deterministic.
     */
    static @Nullable GTRecipe deliver(IRecipeLogicMachine machine, GTRecipe paid) {
        if (paid.outputs.isEmpty()) return null;
        if (!(machine instanceof IRecipeCapabilityMachine parts)) return paid;
        return deliver(paid, parts.getMEOutputRecipeHandleParts(), parts.getNormalRecipeHandlePart(IO.OUT));
    }

    static @Nullable GTRecipe deliver(GTRecipe paid, List<MEIORecipeHandlePart<?>> me, List<RecipeHandlePart> normal) {
        if (paid.outputs.isEmpty()) return null;
        if (paid.outputs.size() != 1) return paid;
        var remaining = new Reference2ObjectOpenHashMap<RecipeCapability<?>, List<Object>>();
        var output = paid.outputs.entrySet().iterator().next();
        if (output.getValue().size() != 1) return paid;
        var contents = new ArrayList<>();
        contents.add(output.getValue().get(0).content);
        remaining.put(output.getKey(), contents);
        for (var part : me) {
            remaining = part.meHandleOutput(remaining, false);
            if (remaining.isEmpty()) return null;
        }
        // The preceding GTL output simulation already sorted this list by priority.
        for (var part : normal) {
            remaining = part.handleRecipe(IO.OUT, paid, remaining, false);
            if (remaining.isEmpty()) return null;
        }
        var entry = remaining.reference2ObjectEntrySet().iterator().next();
        if (entry.getValue().isEmpty()) return null;
        Object left = entry.getValue().get(0);
        // GTL updates the remaining ItemStack count but SizedIngredient.copy() uses
        // the original count. Normalize that case before a retry or a save.
        if (left instanceof Ingredient item && !(item instanceof LongIngredient)) {
            left = SizedIngredient.create(item.getItems()[0].copy());
        }
        var remainder = paid.copy();
        remainder.outputs.get(entry.getKey()).get(0).content = left;
        return remainder;
    }
}
