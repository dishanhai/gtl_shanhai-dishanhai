package com.dishanhai.gt_shanhai.common.recipe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/** Enhancedcore retires the four original plant recipes but migrates only their research. */
public final class EnhancedPlantInputs {
    private static final String CORE = "gtl_enhancedcore";
    private static final Map<ResourceLocation, String> RECIPES = Map.of(
            ResourceLocation.parse("gt_shanhai:assembler/proxy_executor/proxy_executor"), "gtceu:assembler",
            ResourceLocation.parse("dishanhai:matter_module_casting/matter_module_casting_dimensional_worldline_fragment"),
                    "gtceu:matter_module_casting");
    private static final Map<String, ResourceLocation> PLANTS = Map.of(
            "gtceu:processing_plant", ResourceLocation.fromNamespaceAndPath(CORE, "processing_plus"),
            "gtceu:assemble_plant", ResourceLocation.fromNamespaceAndPath(CORE, "assembling_plus"),
            "gtceu:separated_plant", ResourceLocation.fromNamespaceAndPath(CORE, "separating_plus"),
            "gtceu:mixed_plant", ResourceLocation.fromNamespaceAndPath(CORE, "mixing_plus"));

    private EnhancedPlantInputs() {}

    public static JsonObject adapt(ResourceLocation id, JsonObject recipe) {
        return adapt(id, recipe, () -> ModList.get().isLoaded(CORE), key -> ForgeRegistries.ITEMS.containsKey(key));
    }

    static JsonObject adapt(ResourceLocation id, JsonObject recipe, BooleanSupplier loaded,
                            Predicate<ResourceLocation> registered) {
        String type = RECIPES.get(id);
        if (type == null || !(recipe.get("type") instanceof JsonPrimitive serializer)
                || !type.equals(serializer.getAsString()) || !loaded.getAsBoolean()
                || !PLANTS.values().stream().allMatch(registered)
                || !(recipe.get("inputs") instanceof JsonObject inputs)
                || !(inputs.get("item") instanceof JsonArray)) return recipe;

        // Both the bundled archive and GTRecipeJS emit counted ingredients. Never edit the source tree.
        JsonObject copy = recipe.deepCopy();
        boolean changed = false;
        for (var entry : copy.getAsJsonObject("inputs").getAsJsonArray("item")) {
            if (!(entry instanceof JsonObject slot) || !(slot.get("content") instanceof JsonObject content)
                    || !(content.get("type") instanceof JsonPrimitive kind)
                    || !("gtceu:sized".equals(kind.getAsString()) || "gtceu:long".equals(kind.getAsString()))
                    || !(content.get("ingredient") instanceof JsonObject ingredient) || ingredient.size() != 1
                    || !(ingredient.get("item") instanceof JsonPrimitive item)) continue;
            var replacement = PLANTS.get(item.getAsString());
            if (replacement != null) {
                ingredient.addProperty("item", replacement.toString());
                changed = true;
            }
        }
        return changed ? copy : recipe;
    }
}
