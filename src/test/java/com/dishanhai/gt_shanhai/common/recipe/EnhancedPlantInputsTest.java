package com.dishanhai.gt_shanhai.common.recipe;

import com.dishanhai.gt_shanhai.common.recipe.binary.RecipeBinaryArchive;
import com.dishanhai.gt_shanhai.common.recipe.binary.RecipeBinarySchema;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class EnhancedPlantInputsTest {
    private static final ResourceLocation PROXY =
            ResourceLocation.parse("gt_shanhai:assembler/proxy_executor/proxy_executor");
    private static final ResourceLocation FRAGMENT = ResourceLocation.parse(
            "dishanhai:matter_module_casting/matter_module_casting_dimensional_worldline_fragment");

    @Test
    void bundledProxyExecutorMigratesOnlyItsFourPlantsAfterBinaryDecode() throws IOException {
        String path = "recipes/" + PROXY.getPath() + ".json";
        String text = Files.readString(Path.of("src/main/resources/data/gt_shanhai", path));
        JsonObject json = JsonParser.parseString(text).getAsJsonObject();
        assertNull(RecipeBinarySchema.rejection(json));
        var source = new RecipeBinaryArchive.Source(PROXY.toString(), "gt_shanhai:" + path,
                "gtceu:assembler", "gtceu:assembler", RecipeBinaryArchive.fingerprint(text), json);
        var bytes = RecipeBinaryArchive.encode(Map.of(source.id(), source), RecipeBinarySchema.ADAPTER);
        var archive = RecipeBinaryArchive.decode(bytes, RecipeBinarySchema.ADAPTER);
        var decoded = archive.read(archive.find(PROXY.toString()));
        var result = EnhancedPlantInputs.adapt(PROXY, decoded, () -> true, key -> true);

        assertEquals(json, decoded);
        var expected = json.deepCopy();
        var names = new String[]{"processing_plus", "assembling_plus", "separating_plus", "mixing_plus"};
        for (int i = 0; i < names.length; i++) {
            expected.getAsJsonObject("inputs").getAsJsonArray("item").get(i).getAsJsonObject()
                    .getAsJsonObject("content").getAsJsonObject("ingredient")
                    .addProperty("item", "gtl_enhancedcore:" + names[i]);
        }
        assertEquals(expected, result);
        assertSame(result, EnhancedPlantInputs.adapt(PROXY, result, () -> true, key -> true));
    }

    @Test
    void scriptInputPreservesQuantitiesOutputsAndCustomIngredients() {
        var json = fragment();
        var result = EnhancedPlantInputs.adapt(FRAGMENT, json, () -> true, key -> true);
        String expected = json.toString()
                .replace("gtceu:separated_plant", "gtl_enhancedcore:separating_plus")
                .replace("gtceu:mixed_plant", "gtl_enhancedcore:mixing_plus");
        assertNotSame(json, result);
        assertEquals(expected, result.toString());
    }

    @Test
    void missingCoreOrIncompleteRegistryLeavesRecipeIntact() {
        var json = fragment();
        assertSame(json, EnhancedPlantInputs.adapt(FRAGMENT, json, () -> false, key -> fail()));
        assertSame(json, EnhancedPlantInputs.adapt(FRAGMENT, json, () -> true,
                key -> !key.equals(ResourceLocation.parse("gtl_enhancedcore:mixing_plus"))));
        assertEquals(fragment(), json);
    }

    @Test
    void otherOwnersTypesAndPathsDoNotProbeTheRegistry() {
        var json = fragment();
        for (var id : new ResourceLocation[]{ResourceLocation.fromNamespaceAndPath("user", FRAGMENT.getPath()),
                ResourceLocation.parse(FRAGMENT + "_2"), PROXY}) {
            assertSame(json, EnhancedPlantInputs.adapt(id, json, () -> fail(), key -> fail()));
        }
    }

    private static JsonObject fragment() {
        return JsonParser.parseString("""
                {
                  "type":"gtceu:matter_module_casting",
                  "inputs":{"item":[
                    {"content":{"type":"gtceu:sized","count":1,"ingredient":{"item":"gtceu:separated_plant"}}},
                    {"content":{"type":"gtceu:long","actualAmount":8,"ingredient":{"item":"gtceu:mixed_plant"}}},
                    {"content":{"type":"gtceu:sized","count":1,"ingredient":{"item":"gtceu:processing_plant","nbt":"{}"}}},
                    {"content":{"type":"gtceu:sized","count":1,"ingredient":{"tag":"gtceu:processing_plant"}}}
                  ]},
                  "outputs":{"item":[{"content":{"type":"gtceu:sized","count":1,"ingredient":{"item":"gtceu:processing_plant"}}}]}
                }
                """).getAsJsonObject();
    }
}
