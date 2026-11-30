package com.dishanhai.gt_shanhai.common.recipe.binary;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RecipeBinaryArchiveTest {
    private static final String VERSION = RecipeBinarySchema.ADAPTER;
    private static final String GRAVEL = "assembler/material_manipulation/assembler_gravel";
    private static final String CIRCUIT = "assembler/circuit_conversion/uhv_to_uv";
    private static final String WAFER = "photon_matrix_etch/wafer/advanced_soc_wafer_1";

    @Test
    void realRecipesAreLosslessAndDeterministic() throws IOException {
        var gravel = source(GRAVEL);
        var circuit = source(CIRCUIT);
        var wafer = source(WAFER);
        var recipes = new LinkedHashMap<String, RecipeBinaryArchive.Source>();
        for (var source : new RecipeBinaryArchive.Source[]{gravel, circuit, wafer}) recipes.put(source.id(), source);
        byte[] bytes = RecipeBinaryArchive.encode(recipes, VERSION);
        assertArrayEquals(bytes, RecipeBinaryArchive.encode(recipes.reversed(), VERSION));
        var archive = RecipeBinaryArchive.decode(bytes, VERSION);
        assertEquals(3, archive.size());
        for (var source : recipes.values()) {
            var record = archive.find(source.id());
            assertEquals(source.origin(), record.origin());
            assertEquals(source.serializer(), record.serializer());
            assertEquals(source.machineType(), record.machineType());
            assertTrue(record.matches(source.digest()));
            assertEquals(source.json().toString(), archive.read(record).toString());
        }

        var record = archive.find(gravel.id());
        var changed = archive.read(record);
        changed.getAsJsonObject("outputs").getAsJsonArray("item").remove(0);
        assertEquals(gravel.json().toString(), archive.read(record).toString());
        assertFalse(record.matches(RecipeBinaryArchive.fingerprint(gravel.json().toString())));
    }

    @Test
    void preservesSignedEnergyLargeAmountsAndMetadata() throws IOException {
        var source = source(CIRCUIT);
        var json = source.json();
        json.getAsJsonObject("tickInputs").getAsJsonArray("eu").get(0).getAsJsonObject().addProperty("content", Long.MIN_VALUE);
        var item = json.getAsJsonObject("inputs").getAsJsonArray("item").get(0).getAsJsonObject().getAsJsonObject("content");
        item.remove("count");
        item.addProperty("type", "gtceu:long");
        item.addProperty("actualAmount", Long.MAX_VALUE);
        json.getAsJsonObject("outputs").getAsJsonArray("item").get(0).getAsJsonObject().addProperty("chance", 7333);
        json.getAsJsonObject("outputs").getAsJsonArray("item").get(0).getAsJsonObject().addProperty("tierChanceBoost", 987);
        assertNull(RecipeBinarySchema.rejection(json));
        var distinctMachineType = new RecipeBinaryArchive.Source(source.id(), source.origin(), source.serializer(), "mod:machine", source.digest(), json);
        var archive = RecipeBinaryArchive.decode(RecipeBinaryArchive.encode(Map.of(source.id(), distinctMachineType), VERSION), VERSION);
        var record = archive.find(source.id());
        assertEquals("mod:machine", record.machineType());
        assertEquals("gtceu:assembler", record.serializer());
        assertEquals(json.toString(), archive.read(record).toString());
    }

    @Test
    void rejectsTruncatedWrongVersionChecksumAndInvalidOffset() throws IOException {
        var source = source(GRAVEL);
        byte[] bytes = RecipeBinaryArchive.encode(Map.of(source.id(), source), VERSION);
        assertThrows(IOException.class, () -> RecipeBinaryArchive.decode(Arrays.copyOf(bytes, bytes.length - 1), VERSION));
        assertThrows(IOException.class, () -> RecipeBinaryArchive.decode(bytes, VERSION + "!"));

        byte[] damaged = bytes.clone();
        damaged[damaged.length - 7] ^= 1;
        assertThrows(IOException.class, () -> RecipeBinaryArchive.decode(damaged, VERSION));

        byte[] offset = bytes.clone();
        ByteBuffer data = ByteBuffer.wrap(offset);
        data.putInt(data.getInt(8) + 16, Integer.MAX_VALUE);
        data.putInt(offset.length - 4, RecipeBinaryArchive.checksum(offset, offset.length - 4));
        assertThrows(IOException.class, () -> RecipeBinaryArchive.decode(offset, VERSION));
    }

    @Test
    void routesUnknownFieldsIngredientsAndConditionsToOriginal() throws IOException {
        JsonObject json = source(GRAVEL).json();
        json.add("kubejs:actions", JsonParser.parseString("[]"));
        assertEquals(RecipeBinarySchema.Rejection.UNKNOWN_FIELD, RecipeBinarySchema.rejection(json));
        json.remove("kubejs:actions");
        json.getAsJsonObject("inputs").add("custom", JsonParser.parseString("[]"));
        assertEquals(RecipeBinarySchema.Rejection.CAPABILITY, RecipeBinarySchema.rejection(json));
        json.getAsJsonObject("inputs").remove("custom");
        json.add("conditions", JsonParser.parseString("[{\"type\":\"pack:dynamic\"}]"));
        assertEquals(RecipeBinarySchema.Rejection.CONDITION, RecipeBinarySchema.rejection(json));
        json.remove("conditions");
        var ingredient = json.getAsJsonObject("inputs").getAsJsonArray("item").get(0).getAsJsonObject()
                .getAsJsonObject("content").getAsJsonObject("ingredient");
        ingredient.addProperty("nbt", "{value:1}");
        assertEquals(RecipeBinarySchema.Rejection.INGREDIENT, RecipeBinarySchema.rejection(json));
    }

    private static RecipeBinaryArchive.Source source(String path) throws IOException {
        String source = Files.readString(Path.of("src/main/resources/data/gt_shanhai/recipes", path + ".json"));
        JsonObject json = JsonParser.parseString(source).getAsJsonObject();
        assertNull(RecipeBinarySchema.rejection(json));
        return new RecipeBinaryArchive.Source("gt_shanhai:" + path, "gt_shanhai:recipes/" + path + ".json",
                RecipeBinarySchema.type(json), RecipeBinarySchema.type(json), RecipeBinaryArchive.fingerprint(source), json);
    }
}
