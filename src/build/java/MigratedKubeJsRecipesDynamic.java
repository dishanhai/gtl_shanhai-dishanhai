import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.function.BiConsumer;

/** Forge evaluates these resource conditions again when item tags reload. */
final class MigratedKubeJsRecipesDynamic {
    private static final String ROOT = "shanhai:primordial_matter_deconstruction/pmd_ore/";
    private static final String ORE = "gtceu:trinium_compound_ore";
    private static final String TAG = "forge:ores/trinium_compound";

    static void emit(BiConsumer<String, JsonObject> recipes) {
        var fallback = MigratedKubeJsRecipesDeconstruction.recipe(item(ORE, 9),
                item("gtceu:selenium_dust", 64), item("gtceu:astatine_dust", 64),
                item("gtceu:trinium_dust", 72), item("gtceu:actinium_dust", 72));
        var primary = fallback.deepCopy();
        var ingredient = primary.getAsJsonObject("inputs").getAsJsonArray("item").get(0)
                .getAsJsonObject().getAsJsonObject("content").getAsJsonObject("ingredient");
        ingredient.remove("item");
        ingredient.addProperty("tag", TAG);

        var empty = condition("forge:tag_empty", "tag", TAG);
        var nonEmpty = new JsonObject();
        nonEmpty.addProperty("type", "forge:not");
        nonEmpty.add("value", empty);
        recipes.accept(ROOT + "trinium_compound_ore", conditional(primary, nonEmpty));
        recipes.accept(ROOT + "gtceu_trinium_compound_ore", conditional(fallback, empty,
                condition("forge:item_exists", "item", ORE)));
    }

    private static MigratedKubeJsRecipesDeconstruction.Port item(String id, int count) {
        return new MigratedKubeJsRecipesDeconstruction.Port(id, count, false);
    }

    private static JsonObject condition(String type, String key, String value) {
        var condition = new JsonObject();
        condition.addProperty("type", type);
        condition.addProperty(key, value);
        return condition;
    }

    private static JsonObject conditional(JsonObject recipe, JsonObject... conditions) {
        var tests = new JsonArray();
        for (var condition : conditions) tests.add(condition);
        var branch = new JsonObject();
        branch.add("conditions", tests);
        branch.add("recipe", recipe);
        var entries = new JsonArray();
        entries.add(branch);
        var resource = new JsonObject();
        resource.addProperty("type", "forge:conditional");
        resource.add("recipes", entries);
        return resource;
    }
}
