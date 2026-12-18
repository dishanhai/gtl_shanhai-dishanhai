package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.google.gson.JsonParser;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.content.ContentModifier;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.gtlcore.gtlcore.api.machine.trait.RecipeHandlePart;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumProduction.*;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumProductionTest {
    private static final ResourceLocation GENERATION = new ResourceLocation("gtceu", "millennium_generation");
    private static final ResourceLocation SYNTHESIS = new ResourceLocation("gtceu", "millennium_synthesis");

    @Test
    void builtInIdsModesAndBaseValuesMatchTheActualRecipeFiles() throws Exception {
        for (String job : List.of("helium", "oxygen", "deuterium", "tritium", "research_hatch")) {
            boolean power = job.equals("helium") || job.equals("oxygen");
            var type = power ? GENERATION : SYNTHESIS;
            var id = new ResourceLocation("gt_shanhai", type.getPath() + "/" + job);
            var file = Path.of("src/main/resources/data/gt_shanhai/recipes", id.getPath() + ".json");
            var json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            assertEquals(type.toString(), json.get("type").getAsString());
            assertEquals(job, identify(type, id));
            assertEquals("", identify(power ? SYNTHESIS : GENERATION, id));
            assertEquals("", identify(type, new ResourceLocation("other", id.getPath())));
            assertEquals("", identify(type, new ResourceLocation("gt_shanhai", id.getPath() + "/copy")));
            assertEquals(BASE.duration(job), json.get("duration").getAsInt());
            var fuel = json.getAsJsonObject("inputs").getAsJsonArray("fluid").get(0).getAsJsonObject()
                    .getAsJsonObject("content");
            assertEquals(BASE.fuel(job), fuel.get("amount").getAsInt());
            String plasma = job.equals("oxygen") || job.equals("tritium") ? "oxygen" : "helium";
            assertEquals("gtceu:" + plasma + "_plasma", fuel.getAsJsonArray("value").get(0)
                    .getAsJsonObject().get("fluid").getAsString());
            if (power) {
                assertFalse(json.has("outputs"));
                assertEquals(8_388_608, json.getAsJsonObject("tickOutputs").getAsJsonArray("eu")
                        .get(0).getAsJsonObject().get("content").getAsInt());
            } else {
                var output = json.getAsJsonObject("outputs");
                assertEquals(1, output.size());
                assertEquals(1, output.getAsJsonArray(job.equals("research_hatch") ? "item" : "fluid").size());
            }
        }
    }

    @Test
    void retryOnlyReducedRecipesInTheSelectedModeAndNeverTheHatch() {
        assertEquals(List.of(), discounted(GENERATION, BASE));
        assertEquals(List.of("helium", "oxygen"), MillenniumProduction.fallback(GENERATION, BASE).stream()
                .map(id -> identify(GENERATION, id)).toList());
        assertEquals(List.of(), discounted(SYNTHESIS, BASE));
        var heat = MillenniumTech.before("g1").research("g1");
        assertEquals(List.of("helium", "oxygen"), discounted(GENERATION, heat).stream()
                .map(id -> identify(GENERATION, id)).toList());
        assertEquals(List.of(), discounted(SYNTHESIS, heat));
        assertEquals(List.of(), discounted(SYNTHESIS, MillenniumTech.before("s4")));
        var recycling = MillenniumTech.before("s4").research("s4");
        assertEquals(List.of("deuterium", "tritium"), discounted(SYNTHESIS, recycling).stream()
                .map(id -> identify(SYNTHESIS, id)).toList());
        assertEquals(List.of(), discounted(GENERATION, recycling));
        assertEquals(List.of(), discounted(new ResourceLocation("other", "millennium_synthesis"), recycling));
    }

    @Test
    void onlyTheUnacceptedOutputRemainsOnThePaidRecipeAcrossRetries() {
        var paid = new GTRecipe(null, new ResourceLocation("gt_shanhai", "millennium_synthesis/deuterium"),
                new HashMap<>(), new HashMap<>(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(),
                List.of(), List.of(), new CompoundTag(), 72, false);
        paid.outputs.put(null, List.of(Quantity.of(4_000)));
        var blocked = deliver(paid, List.of(), List.of(receiver(0)));
        assertNotNull(blocked);
        assertEquals(4_000, blocked.outputs.get(null).get(0).content);
        var partial = deliver(blocked, List.of(), List.of(receiver(500), receiver(2_000)));
        assertNotNull(partial);
        assertNotSame(blocked, partial);
        assertEquals(72, partial.duration);
        assertEquals(1_500, partial.outputs.get(null).get(0).content);
        assertEquals(4_000, paid.outputs.get(null).get(0).content);
        assertNull(deliver(partial, List.of(), List.of(receiver(1_500))));
    }

    private static RecipeHandlePart receiver(int space) {
        return new RecipeHandlePart(List.of()) {
            @Override
            public Reference2ObjectOpenHashMap<RecipeCapability<?>, List<Object>> handleRecipe(
                    IO io, GTRecipe recipe, Map<RecipeCapability<?>, List<Object>> contents, boolean simulate) {
                assertEquals(IO.OUT, io);
                assertFalse(simulate);
                int offered = (int) contents.get(null).get(0);
                var left = new Reference2ObjectOpenHashMap<RecipeCapability<?>, List<Object>>();
                if (offered > space) left.put(null, List.of(offered - space));
                return left;
            }
        };
    }

    // Exercise GTRecipe.copy() and GTL's real handler signature without bootstrapping Forge registries.
    private static final class Quantity extends Content {
        private Quantity() { super(null, 1, 1, 0, null, null); }

        static Quantity of(int amount) {
            try {
                var field = Unsafe.class.getDeclaredField("theUnsafe");
                field.setAccessible(true);
                var result = (Quantity) ((Unsafe) field.get(null)).allocateInstance(Quantity.class);
                result.content = amount;
                return result;
            } catch (ReflectiveOperationException failure) {
                throw new AssertionError(failure);
            }
        }

        @Override public Content copy(RecipeCapability<?> capability, ContentModifier modifier) {
            return of((int) content);
        }
    }
}
