package com.dishanhai.gt_shanhai.integration.jei;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumFuel;
import com.gregtechceu.gtceu.integration.jei.recipe.GTRecipeWrapper;
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.resources.ResourceLocation;

import java.util.Comparator;
import java.util.function.Function;
import java.util.stream.Stream;

/** Order the filtered view only, leaving registration, recipe selection and JEI's user preferences intact. */
public final class MillenniumJeiOrder {
    private static final RecipeType<GTRecipeWrapper> GENERATION =
            RecipeType.create("gtceu", "millennium_generation", GTRecipeWrapper.class);

    private MillenniumJeiOrder() {}

    public static <T> Stream<T> visible(RecipeType<T> type, Stream<T> recipes) {
        if (!GENERATION.equals(type)) return recipes;
        return sorted(recipes, value -> value instanceof GTRecipeWrapper wrapper && wrapper.recipe != null
                ? wrapper.recipe.id : null);
    }

    static <T> Stream<T> sorted(Stream<T> recipes, Function<T, ResourceLocation> id) {
        return recipes.sorted(Comparator.comparingInt(value -> MillenniumFuel.displayOrder(id.apply(value))));
    }
}
