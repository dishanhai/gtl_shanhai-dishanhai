package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.recipe.MillenniumFusionRecipes;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

/** Only validated built-in generators and the three standard synthesis jobs earn research. */
final class MillenniumProduction {
    static final MillenniumTech BASE = MillenniumTech.empty();
    private static final ResourceLocation GENERATION = new ResourceLocation("gtceu", "millennium_generation");
    private static final ResourceLocation SYNTHESIS = new ResourceLocation("gtceu", "millennium_synthesis");
    static final AutomaticFuels AUTOMATIC = new AutomaticFuels(MillenniumFuel.ALL);
    private static final List<ResourceLocation> PLASMAS = MillenniumFuel.ALL.stream()
            .filter(fuel -> !fuel.rod()).map(MillenniumFuel::id).toList();
    private static final List<ResourceLocation> ISOTOPES = List.of(id(SYNTHESIS, "deuterium"), id(SYNTHESIS, "tritium"));
    private static final ResourceLocation HATCH = id(SYNTHESIS, "research_hatch");
    static final List<ResourceLocation> COMPUTE = List.of(id(GENERATION, "compute_helium"),
            id(GENERATION, "compute_oxygen"));

    private MillenniumProduction() {}

    private static ResourceLocation id(ResourceLocation type, String job) {
        return new ResourceLocation(GTDishanhaiMod.MOD_ID, type.getPath() + "/" + job);
    }

    static boolean computation(ResourceLocation id) { return id != null && COMPUTE.contains(id); }
    static boolean generator(ResourceLocation id) { return MillenniumFuel.find(id) != null; }
    /** Compare the input identity once. Counts, power and current stock do not affect tier precedence. */
    static final class AutomaticFuels {
        private final Map<ResourceLocation, MillenniumFuel> fuels = new HashMap<>();
        private final Map<ResourceLocation, List<MillenniumFuel>> upgrades = new HashMap<>();
        private final List<ResourceLocation> ids;

        AutomaticFuels(List<MillenniumFuel> catalog) {
            ids = catalog.stream().map(MillenniumFuel::id).toList();
            for (var fuel : catalog) {
                fuels.put(fuel.id(), fuel);
                var higher = catalog.stream().filter(other -> other.tier() > fuel.tier()
                        && other.rod() == fuel.rod() && other.ingredient().equals(fuel.ingredient())).toList();
                if (!higher.isEmpty()) upgrades.put(fuel.id(), higher);
            }
        }

        // GTL may offer a cached origin after a data-pack reload. Only our fuel IDs have a fixed contract.
        @Nullable GTRecipe resolve(GTRecipe candidate, Function<ResourceLocation, GTRecipe> registered) {
            if (!fuels.containsKey(candidate.id)) return candidate;
            var current = registered.apply(candidate.id);
            return current != null && current.recipeType == candidate.recipeType && candidate.id.equals(current.id)
                    ? current : null;
        }

        boolean allows(ResourceLocation id, int grade, Predicate<ResourceLocation> registered) {
            var fuel = fuels.get(id);
            if (fuel == null) return !computation(id);
            if (grade < fuel.grade()) return false;
            for (var higher : upgrades.getOrDefault(id, List.of())) {
                if (grade >= higher.grade() && registered.test(higher.id())) return false;
            }
            return true;
        }
    }

    static boolean synthesis(ResourceLocation id) {
        return id != null && (ISOTOPES.contains(id) || HATCH.equals(id) || MillenniumFusionRecipes.isFusion(id));
    }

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
        var fuel = MillenniumFuel.find(id);
        if (fuel != null) return fuel.fluid();
        return id.getPath().endsWith("oxygen") || id.getPath().endsWith("/tritium")
                ? "gtceu:oxygen_plasma" : "gtceu:helium_plasma";
    }

    // GTL may expose only one match. A rejected candidate must not hide another usable fuel.
    static List<ResourceLocation> fallback(ResourceLocation type, MillenniumTech tech, boolean rejected) {
        return rejected && GENERATION.equals(type) ? AUTOMATIC.ids : discounted(type, tech);
    }

    static List<ResourceLocation> discounted(ResourceLocation type, MillenniumTech tech) {
        if (GENERATION.equals(type) && tech.fuel("helium") < BASE.fuel("helium")) return PLASMAS;
        if (SYNTHESIS.equals(type) && tech.fuel("deuterium") < BASE.fuel("deuterium")) return ISOTOPES;
        return List.of();
    }

    static String identify(ResourceLocation type, ResourceLocation id) {
        if (id == null) return "";
        if (GENERATION.equals(type) && generator(id)
                || SYNTHESIS.equals(type) && (ISOTOPES.contains(id) || HATCH.equals(id))) {
            return id.getPath().substring(type.getPath().length() + 1);
        }
        return "";
    }

    /** Reject lower-cost replacements even when a data pack reuses one of our IDs. */
    static String job(GTRecipe recipe) {
        String job = identify(recipe.recipeType.registryName, recipe.id);
        if (job.isEmpty() || recipe.duration != BASE.duration(job) || !recipe.tickInputs.isEmpty()) return "";
        var fuel = MillenniumFuel.find(recipe.id);
        if (fuel != null) return generatorInput(recipe, fuel, BASE) && generatorOutput(recipe, fuel) ? job : "";
        var fluids = recipe.getInputContents(FluidRecipeCapability.CAP);
        boolean isotope = ISOTOPES.contains(recipe.id);
        if (fluids.size() != (isotope ? 2 : 1) || !fluid(fluids.get(0), plasma(recipe.id), BASE.fuel(job))) return "";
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

    private static boolean generatorInput(GTRecipe recipe, MillenniumFuel fuel, MillenniumTech tech) {
        if (fuel.rod()) {
            var items = recipe.getInputContents(ItemRecipeCapability.CAP);
            if (items.size() != 1) return false;
            // A provider can expose a one-item display stack independently of the actual GTL debit.
            var input = items.getFirst();
            if (!(input.content instanceof SizedIngredient sized) || sized.getInner().getClass() != Ingredient.class)
                return false;
            long amount = sized instanceof LongIngredient wide ? wide.getActualAmount() : sized.getAmount();
            return amount == 1 && item(input, fuel.ingredient());
        }
        var inputs = recipe.getInputContents(FluidRecipeCapability.CAP);
        return inputs.size() == 1 && fluid(inputs.getFirst(), fuel.fluid(), tech.fuel(fuel.job()));
    }

    private static boolean generatorOutput(GTRecipe recipe, MillenniumFuel fuel) {
        if (recipe.inputs.size() != 1 || !recipe.outputs.isEmpty() || !recipe.ingredientActions.isEmpty()) return false;
        if (fuel.wireless()) return recipe.tickOutputs.isEmpty()
                && fuel.rate("standard").toString().equals(recipe.data.getString(MillenniumFuel.WIRELESS_EUT));
        var power = recipe.getTickOutputContents(EURecipeCapability.CAP);
        return recipe.tickOutputs.size() == 1 && power.size() == 1 && power.getFirst().chance > 0
                && power.getFirst().chance == power.getFirst().maxChance
                && RecipeHelper.getOutputEUt(recipe) == fuel.power("standard");
    }

    // A stopped plan may still have a paid batch. Check its locked terms, never the next order.
    static boolean validPaidGenerator(GTRecipe recipe, int duration, int grade, MillenniumArchive archive) {
        var fuel = MillenniumFuel.find(recipe.id);
        if (fuel == null || fuel.tier() == 1) return true;
        if (!GENERATION.equals(recipe.recipeType.registryName) || !fuel.job().equals(archive.job())
                || grade < fuel.grade() || recipe.duration != duration || !recipe.tickInputs.isEmpty()) return false;
        if (!generatorInput(recipe, fuel, archive.active())) return false;
        return MillenniumSchedule.allows(fuel.strategy(duration), grade) && generatorOutput(recipe, fuel);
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
        var fuel = MillenniumFuel.find(base.id);
        int duration = fuel != null ? fuel.duration(strategy) : tech.duration(job);
        if (duration == base.duration && tech.fuel(job) == BASE.fuel(job)) return base;
        var next = base.copy();
        next.duration = duration;
        if (fuel != null && !fuel.wireless()) RecipeHelper.setOutputEUt(next, fuel.power(strategy));
        if (fuel != null && fuel.rod()) return next;
        var plasma = next.getInputContents(FluidRecipeCapability.CAP).get(0);
        ((FluidIngredient) plasma.content).setAmount(tech.fuel(job));
        return next;
    }

    static boolean fits(long output, long capacity) {
        return output >= 0 && output <= capacity;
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
        var remainder = paid.copy();
        var output = remainder.outputs.entrySet().iterator().next();
        var contents = new ArrayList<Object>();
        for (var entry : output.getValue()) contents.add(entry.content);
        remaining.put(output.getKey(), contents);
        for (var part : me) {
            remaining = part.meHandleOutput(remaining, false);
            if (remaining.isEmpty()) return null;
        }
        // The preceding GTL output simulation already sorted this list by priority.
        for (var part : normal) {
            remaining = part.handleRecipe(IO.OUT, remainder, remaining, false);
            if (remaining.isEmpty()) return null;
        }
        var left = remaining.get(output.getKey());
        if (left == null || left.isEmpty()) return null;
        var pending = new ArrayList<Content>(left.size());
        for (Object value : left) {
            // GTL mutates the cached stack count. Preserve that count across a save.
            if (value instanceof Ingredient item && !(item instanceof LongIngredient)) {
                value = SizedIngredient.create(item.getItems()[0].copy());
            }
            // All paid jobs use guaranteed, unslotted outputs of one capability.
            var entry = output.getValue().getFirst().copy(output.getKey(), null);
            entry.content = value;
            pending.add(entry);
        }
        remainder.outputs.put(output.getKey(), pending);
        return remainder;
    }
}
