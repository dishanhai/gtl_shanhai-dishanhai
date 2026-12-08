package com.dishanhai.gt_shanhai.common.item;

import net.minecraft.resources.ResourceLocation;

/** Exact recipe-ID matching after the owning recipe type narrows the lookup. */
public final class PatternRecipeIdMatchPolicy {

    private PatternRecipeIdMatchPolicy() {
    }

    public static boolean matches(String patternRecipeTypeId, String patternRecipeId,
            String candidateRecipeTypeId, String candidateRecipeId) {
        return parse(candidateRecipeTypeId) != null && matchesIdentity(patternRecipeTypeId, patternRecipeId,
                candidateRecipeTypeId, parse(candidateRecipeId));
    }

    public static boolean matchesRegisteredRecipe(String patternRecipeTypeId, String patternRecipeId,
            ResourceLocation candidateType, ResourceLocation candidateId) {
        return candidateType != null && matchesIdentity(patternRecipeTypeId, patternRecipeId,
                candidateType.toString(), candidateId);
    }

    private static boolean matchesIdentity(String patternRecipeTypeId, String patternRecipeId,
            String candidateRecipeTypeId, ResourceLocation candidateId) {
        ResourceLocation patternId = parse(patternRecipeId);
        if (patternId == null || !patternId.equals(candidateId)) {
            return false;
        }
        String canonicalTypeId = PatternRecipeTypeHelper.canonicalRecipeTypeId(patternRecipeTypeId);
        if (!canonicalTypeId.equals(PatternRecipeTypeHelper.canonicalRecipeTypeId(candidateRecipeTypeId))) {
            return false;
        }
        ResourceLocation patternType = parse(canonicalTypeId);
        if (patternType == null) return false;
        // 電爐代理沿用原版 smelting ID；查詢端仍須在該類型或 smelting 表中找到它。
        if (isElectricFurnace(patternType)) return true;
        String typePathPrefix = patternType.getPath() + "/";
        String path = patternId.getPath();
        return path.length() > typePathPrefix.length() && path.startsWith(typePathPrefix);
    }

    public static boolean hasTypePrefix(String recipeTypeId, String recipeId) {
        ResourceLocation recipeType = parse(PatternRecipeTypeHelper.canonicalRecipeTypeId(recipeTypeId));
        ResourceLocation recipe = parse(recipeId);
        return recipeType != null && recipe != null
                && (isElectricFurnace(recipeType) || hasTypePathPrefix(recipeType, recipe));
    }

    private static boolean isElectricFurnace(ResourceLocation recipeType) {
        return "gtceu".equals(recipeType.getNamespace()) && "electric_furnace".equals(recipeType.getPath());
    }

    private static boolean hasTypePathPrefix(ResourceLocation recipeType, ResourceLocation recipeId) {
        return recipeId.getPath().startsWith(recipeType.getPath() + "/");
    }

    private static ResourceLocation parse(String id) {
        if (id == null || id.isBlank()) return null;
        try {
            return new ResourceLocation(id);
        } catch (RuntimeException ignored) {
            return null;
        }
    }
}
