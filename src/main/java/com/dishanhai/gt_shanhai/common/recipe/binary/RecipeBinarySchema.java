package com.dishanhai.gt_shanhai.common.recipe.binary;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Set;
import java.util.regex.Pattern;

/** Forge 1.20.1 / GTCEu 1.4.4 JSON subset. Registry values are deliberately unresolved. */
public final class RecipeBinarySchema {
    public static final String ADAPTER = "forge-1.20.1/gtceu-1.4.4/1";
    public static final String ARCHIVE = "gt_shanhai:recipe_binary/recipes.bin";
    private static final Set<String> TYPES = Set.of("gtceu:assembler", "gtceu:photon_matrix_etch",
            "gtceu:dimensional_focus_engraving_array");
    private static final Set<String> GROUPS = Set.of("inputs", "outputs", "tickInputs", "tickOutputs");
    private static final Pattern NAME = Pattern.compile("(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+");
    private static final Pattern INTEGER = Pattern.compile("-?(?:0|[1-9][0-9]*)");

    private RecipeBinarySchema() {}

    public enum Rejection { OTHER_SERIALIZER, UNKNOWN_FIELD, CAPABILITY, INGREDIENT, CONDITION, NUMBER, SHAPE }

    public static String type(JsonObject recipe) {
        return string(recipe.get("type"));
    }

    public static Rejection rejection(JsonElement tree) {
        if (!(tree instanceof JsonObject recipe) || !TYPES.contains(java.util.Objects.toString(type(recipe), ""))) {
            return Rejection.OTHER_SERIALIZER;
        }
        for (String key : recipe.keySet()) {
            if (GROUPS.contains(key)) {
                Rejection rejection = group(recipe.get(key));
                if (rejection != null) return rejection;
                continue;
            }
            switch (key) {
                case "type", "duration" -> { }
                case "isFuel" -> { if (!bool(recipe.get(key))) return Rejection.SHAPE; }
                case "data" -> {
                    if (!(recipe.get(key) instanceof JsonObject data) || !keys(data, "euTier")) return Rejection.UNKNOWN_FIELD;
                    if (data.has("euTier") && !integer(data.get("euTier"), Integer.MAX_VALUE)) return Rejection.NUMBER;
                }
                case "recipeConditions" -> {
                    if (!(recipe.get(key) instanceof JsonArray conditions) || !conditions.isEmpty()) return Rejection.CONDITION;
                }
                case "conditions" -> {
                    if (!(recipe.get(key) instanceof JsonArray conditions)) return Rejection.CONDITION;
                    for (JsonElement condition : conditions) if (!condition(condition)) return Rejection.CONDITION;
                }
                default -> { return Rejection.UNKNOWN_FIELD; }
            }
        }
        return integer(recipe.get("duration"), Integer.MAX_VALUE) ? null : Rejection.NUMBER;
    }

    private static Rejection group(JsonElement element) {
        if (!(element instanceof JsonObject group)) return Rejection.SHAPE;
        for (var entry : group.entrySet()) {
            String capability = entry.getKey();
            if (!capability.equals("item") && !capability.equals("fluid") && !capability.equals("eu")) return Rejection.CAPABILITY;
            if (!(entry.getValue() instanceof JsonArray contents)) return Rejection.SHAPE;
            for (JsonElement elementContent : contents) {
                if (!(elementContent instanceof JsonObject content)) return Rejection.SHAPE;
                for (String key : content.keySet()) {
                    switch (key) {
                        case "content" -> { }
                        case "chance", "maxChance", "tierChanceBoost" -> {
                            if (!integer(content.get(key), Integer.MAX_VALUE)) return Rejection.NUMBER;
                        }
                        case "slotName", "uiName" -> {
                            if (string(content.get(key)) == null) return Rejection.SHAPE;
                        }
                        default -> { return Rejection.UNKNOWN_FIELD; }
                    }
                }
                JsonElement value = content.get("content");
                switch (capability) {
                    case "eu" -> { if (!integer(value, Long.MAX_VALUE)) return Rejection.NUMBER; }
                    case "fluid" -> { if (!fluid(value)) return Rejection.INGREDIENT; }
                    case "item" -> { if (!item(value, 0)) return Rejection.INGREDIENT; }
                    default -> throw new AssertionError(capability);
                }
            }
        }
        return null;
    }

    private static boolean item(JsonElement element, int depth) {
        if (depth >= 8) return false;
        if (element instanceof JsonArray alternatives) {
            for (JsonElement alternative : alternatives) if (!item(alternative, depth + 1)) return false;
            return true;
        }
        if (!(element instanceof JsonObject item)) return false;
        if (!item.has("type")) return item.size() == 1 && (name(item.get("tag")) || name(item.get("item")));
        return switch (java.util.Objects.toString(type(item), "")) {
            case "gtceu:circuit" -> keys(item, "type", "configuration") && integer(item.get("configuration"), Integer.MAX_VALUE);
            case "gtceu:sized" -> keys(item, "type", "count", "ingredient") && integer(item.get("count"), Integer.MAX_VALUE)
                    && item(item.get("ingredient"), depth + 1);
            case "gtceu:long" -> keys(item, "type", "actualAmount", "ingredient") && integer(item.get("actualAmount"), Long.MAX_VALUE)
                    && item(item.get("ingredient"), depth + 1);
            default -> false;
        };
    }

    private static boolean fluid(JsonElement element) {
        if (!(element instanceof JsonObject fluid) || !keys(fluid, "amount", "value")
                || !integer(fluid.get("amount"), Long.MAX_VALUE) || !(fluid.get("value") instanceof JsonArray values)) return false;
        for (JsonElement value : values) {
            if (!(value instanceof JsonObject candidate) || candidate.size() != 1
                    || !(name(candidate.get("fluid")) || name(candidate.get("tag")))) return false;
        }
        return true;
    }

    private static boolean condition(JsonElement element) {
        if (!(element instanceof JsonObject condition)) return false;
        return switch (java.util.Objects.toString(type(condition), "")) {
            case "forge:mod_loaded" -> keys(condition, "type", "modid") && name(condition.get("modid"));
            case "gt_shanhai:recipe_enabled" -> keys(condition, "type", "recipeId", "defaultEnabled")
                    && name(condition.get("recipeId")) && bool(condition.get("defaultEnabled"));
            default -> false;
        };
    }

    private static boolean keys(JsonObject object, String... keys) {
        return Set.of(keys).containsAll(object.keySet());
    }

    private static String string(JsonElement element) {
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString() ? element.getAsString() : null;
    }

    private static boolean bool(JsonElement element) {
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean();
    }

    private static boolean name(JsonElement element) {
        String value = string(element);
        return value != null && NAME.matcher(value).matches();
    }

    private static boolean integer(JsonElement element, long max) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) return false;
        String value = element.getAsString();
        if (value.length() > 20 || !INTEGER.matcher(value).matches()) return false;
        try {
            long number = Long.parseLong(value);
            return max == Long.MAX_VALUE || (number >= Integer.MIN_VALUE && number <= max);
        } catch (NumberFormatException ignored) {
            return false;
        }
    }
}
