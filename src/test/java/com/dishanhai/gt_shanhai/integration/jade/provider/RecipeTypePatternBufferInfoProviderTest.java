package com.dishanhai.gt_shanhai.integration.jade.provider;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

class RecipeTypePatternBufferInfoProviderTest {
    @Test
    void distinguishesUnconfiguredUnresolvedAndResolvedProxies() {
        var pos = new BlockPos(-12, 61, 78);
        var empty = new CompoundTag();
        RecipeTypePatternBufferInfoProvider.writeProxy(empty, null, false);
        assertTrue(empty.getBoolean("proxy"));
        assertTrue(empty.contains("bound", Tag.TAG_BYTE));
        assertFalse(empty.getBoolean("bound"));
        assertTrue(empty.contains("configured", Tag.TAG_BYTE));
        assertFalse(empty.getBoolean("configured"));
        assertFalse(empty.contains("boundPos"));

        var unresolved = new CompoundTag();
        RecipeTypePatternBufferInfoProvider.writeProxy(unresolved, pos, false);
        assertTrue(unresolved.getBoolean("configured"));
        assertFalse(unresolved.getBoolean("bound"));
        assertFalse(unresolved.contains("boundPos"));

        var resolved = new CompoundTag();
        RecipeTypePatternBufferInfoProvider.writeProxy(resolved, pos, true);
        assertTrue(resolved.getBoolean("bound"));
        assertFalse(resolved.contains("configured"));
        assertArrayEquals(new int[] {-12, 61, 78}, resolved.getIntArray("boundPos"));
    }

    @Test
    void emptyAndUnavailableHostsHaveExplicitlyDifferentReadings() {
        for (boolean partial : List.of(false, true)) {
            var data = new CompoundTag();
            RecipeTypePatternBufferInfoProvider.writeRecipeTypes(data, List.of(), List.of(), partial, Function.identity());
            assertTrue(data.contains("hostTypesPartial", Tag.TAG_BYTE));
            assertEquals(partial, data.getBoolean("hostTypesPartial"));
            for (String key : List.of("hostTypeIds", "patternTypeIds")) {
                assertTrue(data.contains(key, Tag.TAG_LIST));
                assertTrue(data.getList(key, Tag.TAG_STRING).isEmpty());
            }
            for (String key : List.of("hiddenHostTypes", "hiddenPatternTypes")) {
                assertTrue(data.contains(key, Tag.TAG_INT));
                assertEquals(0, data.getInt(key));
            }
            for (String key : List.of("hostTypes", "patternTypes")) {
                assertTrue(data.contains(key, Tag.TAG_STRING));
                assertEquals("", data.getString(key));
            }
        }
    }

    @Test
    void distinctIdsStayInOrderEvenWhenTheServerUsesTheSameNameForSeveralTypes() {
        var data = new CompoundTag();
        var hosts = List.of("gt:a", "gt:b", "gt:b", "gt:c", "gt:d", "gt:e", "gt:f", "gt:g");
        var patterns = List.of("mod:v", "mod:w", "mod:x", "mod:y", "mod:z", "mod:a", "mod:a");
        RecipeTypePatternBufferInfoProvider.writeRecipeTypes(data, hosts, patterns, true,
                id -> id.startsWith("gt:") ? "Shared" : id);
        assertTrue(data.getBoolean("hostTypesPartial"));
        assertEquals(List.of("gt:a", "gt:b", "gt:c", "gt:d", "gt:e"), ids(data, "hostTypeIds"));
        assertEquals(2, data.getInt("hiddenHostTypes"));
        assertEquals(patterns.subList(0, 5), ids(data, "patternTypeIds"));
        assertEquals(1, data.getInt("hiddenPatternTypes"));
        assertEquals("Shared", data.getString("hostTypes"));
        assertEquals("mod:v / mod:w / mod:x / mod:y / mod:z / 等1项", data.getString("patternTypes"));
    }

    @Test
    void ordinaryPatternAliasesAndInvalidTagsDoNotInflateCountsOrLeakIntoLegacyNames() {
        var data = new CompoundTag();
        var patterns = List.of("", "gtceu:", "bad id", "gt:bad\ntext", "a:" + "x".repeat(255),
                "smelting", "minecraft:smelting", "gtceu:electric_furnace", "gtceu:matter_exoticizer");
        RecipeTypePatternBufferInfoProvider.writeRecipeTypes(data, List.of(), patterns, false, Function.identity());
        assertEquals(List.of("gtceu:electric_furnace", "gtceu:matter_exotic"), ids(data, "patternTypeIds"));
        assertEquals(0, data.getInt("hiddenPatternTypes"));
        assertEquals("gtceu:electric_furnace / gtceu:matter_exotic", data.getString("patternTypes"));
    }

    private static List<String> ids(CompoundTag data, String key) {
        return data.getList(key, Tag.TAG_STRING).stream().map(Tag::getAsString).toList();
    }

    @Test
    void jadeDoesNotResolveLazyBindingsOrLoadOtherChunks() throws Exception {
        var source = Files.readString(Path.of(
                "src/main/java/com/dishanhai/gt_shanhai/integration/jade/provider/RecipeTypePatternBufferInfoProvider.java"));
        assertTrue(source.contains(".getBufferPos()"));
        assertTrue(source.contains(".getBoundProxyPositions()"));
        var helpers = Files.readString(Path.of(
                "src/main/java/com/dishanhai/gt_shanhai/integration/jade/provider/HatchJadeData.java"));
        var thread = Files.readString(Path.of(
                "src/main/java/com/dishanhai/gt_shanhai/integration/jade/provider/RecipeThreadHatchInfoProvider.java"));
        assertTrue(helpers.contains(".getChunkNow("));
        assertTrue(helpers.contains(".getBlockEntities().get("));
        for (String provider : List.of(source, thread)) {
            assertTrue(provider.contains("HatchJadeData.loadedMachine(level, pos)"));
            assertTrue(provider.contains(".gtShanhai$getJadeControllerPositions()"));
        }
        assertTrue(source.contains("WildcardPatternRecipeTypeBinding.peekSupportedHostRecipeTypes("));
        for (String call : List.of(".getBuffer()", ".setBuffer(", ".getProxies()", ".getControllers()",
                ".getChunk(", ".getBlockEntity(pos)", ".getAvailablePatterns()")) {
            for (String path : List.of(source, thread, helpers)) assertFalse(path.contains(call), call);
        }
    }

    @Test
    void inspectingSupportedTypesLeavesHostSelectionAndArrayCacheAlone() throws Exception {
        var binding = Files.readString(Path.of(
                "src/main/java/com/dishanhai/gt_shanhai/common/item/WildcardPatternRecipeTypeBinding.java"));
        var peek = binding.substring(binding.indexOf("peekSupportedHostRecipeTypes("),
                binding.indexOf("private static void collectMachineRecipeTypes("));
        assertTrue(peek.contains("selectable.getAllSelectableRecipeTypes()"));
        assertFalse(peek.contains("selectable.getRecipeTypes()"));
        assertFalse(peek.contains("selectable.getRecipeType()"));
        assertTrue(peek.contains("array.getMachineDefinition()"));
        assertFalse(peek.contains("array.getRecipeTypes()"));
        assertFalse(peek.contains("array.getRecipeType()"));
        assertTrue(peek.contains("multi.getRecipeTypes()"));
        assertFalse(peek.contains("multi.getRecipeType()"));
        assertTrue(peek.contains("types.remove(GTRecipeTypes.DUMMY_RECIPES.registryName)"));
    }
}
