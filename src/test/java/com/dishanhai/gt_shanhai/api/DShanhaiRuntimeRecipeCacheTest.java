package com.dishanhai.gt_shanhai.api;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.loading.FMLPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import java.lang.reflect.Constructor;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertNull;

public class DShanhaiRuntimeRecipeCacheTest {
    @BeforeAll
    static void initializeForgePaths() {
        FMLPaths.loadAbsolutePaths(Path.of("build", "test-game-dir"));
    }


    @Test
    void cacheKeepsNegativeRecipeLookupResults() throws Exception {
        DShanhaiRuntimeRecipeCache.clear();
        Object key = newKey("gtceu:assembler", "items=a", "fluids=", 1L, "findRecipe");

        DShanhaiRuntimeRecipeCache.put((DShanhaiRuntimeRecipeCache.Key) key, null);

        Optional<GTRecipe> result = DShanhaiRuntimeRecipeCache.get((DShanhaiRuntimeRecipeCache.Key) key);

        try {
            assertFalse(result.isPresent());
            assertEquals(1, DShanhaiRuntimeRecipeCache.size());
        } finally {
            DShanhaiRuntimeRecipeCache.clear();
        }
    }

    @Test
    void cacheKeyIsScopedByTypeRevisionAndLookupScope() throws Exception {
        Object first = newKey("gtceu:assembler", "items=a", "fluids=", 1L, "findRecipe");
        Object same = newKey("gtceu:assembler", "items=a", "fluids=", 1L, "findRecipe");
        Object nextType = newKey("gtceu:centrifuge", "items=a", "fluids=", 1L, "findRecipe");
        Object nextRevision = newKey("gtceu:assembler", "items=a", "fluids=", 2L, "findRecipe");
        Object nextScope = newKey("gtceu:assembler", "items=a", "fluids=", 1L, "find");

        assertEquals(first, same);
        assertFalse(first.equals(nextType));
        assertFalse(first.equals(nextRevision));
        assertFalse(first.equals(nextScope));
    }

    @Test
    void recipeModificationInvalidationClearsRuntimeCache() throws Exception {
        DShanhaiRuntimeRecipeCache.clear();
        Object key = newKey("gtceu:assembler", "items=a", "fluids=", DShanhaiRecipeModifierAPI.getPatternCacheRevision(), "findRecipe");
        DShanhaiRuntimeRecipeCache.put((DShanhaiRuntimeRecipeCache.Key) key, null);

        DShanhaiRecipeModifierAPI.invalidatePatternCaches("runtime-cache-test");

        assertEquals(0, DShanhaiRuntimeRecipeCache.size());
    }

    @Test
    void candidateCacheRerunsPredicateForEachLookup() throws Exception {
        DShanhaiRuntimeRecipeCache.clear();
        DShanhaiRuntimeRecipeCache.Key key = (DShanhaiRuntimeRecipeCache.Key) newKey(
                "gtceu:assembler", "items=a", "fluids=", 1L, "findCandidates");
        GTRecipe first = newRecipe("first");
        GTRecipe second = newRecipe("second");

        DShanhaiRuntimeRecipeCache.putCandidates(key, List.of(first, second));

        try {
            assertSame(second, DShanhaiRuntimeRecipeCache.findFirstCandidate(key, recipe -> recipe == second));
            assertSame(first, DShanhaiRuntimeRecipeCache.findFirstCandidate(key, recipe -> recipe == first));
            assertEquals(1, DShanhaiRuntimeRecipeCache.size());
        } finally {
            DShanhaiRuntimeRecipeCache.clear();
        }
    }

    @Test
    void entryLimitEvictsLeastRecentlyUsedAndPreservesCachedNegative() throws Exception {
        DShanhaiRuntimeRecipeCache.clear();
        try {
            var hot = newKey("type", "hot", "", 1, "findRecipe");
            var cold = newKey("type", "cold", "", 1, "findRecipe");
            DShanhaiRuntimeRecipeCache.put(hot, null);
            DShanhaiRuntimeRecipeCache.put(cold, null);
            for (int i = 2; i < DShanhaiRuntimeRecipeCache.MAX_ENTRIES; i++) {
                DShanhaiRuntimeRecipeCache.put(newKey("type", "" + i, "", 1, "findRecipe"), null);
            }
            assertEquals(Optional.empty(), DShanhaiRuntimeRecipeCache.lookup(hot));
            DShanhaiRuntimeRecipeCache.put(newKey("type", "new", "", 1, "findRecipe"), null);
            assertNull(DShanhaiRuntimeRecipeCache.lookup(cold));
            assertEquals(Optional.empty(), DShanhaiRuntimeRecipeCache.lookup(hot));
            assertEquals(DShanhaiRuntimeRecipeCache.MAX_ENTRIES, DShanhaiRuntimeRecipeCache.size());
        } finally {
            DShanhaiRuntimeRecipeCache.clear();
        }
    }

    @Test
    void aggregateKeyWeightEvictsBeforeEntryLimit() throws Exception {
        DShanhaiRuntimeRecipeCache.clear();
        try {
            int length = (int) DShanhaiRuntimeRecipeCache.MAX_WEIGHT / 4;
            var first = newKey("type", "a".repeat(length), "", 1, "findRecipe");
            var second = newKey("type", "b".repeat(length), "", 1, "findRecipe");
            DShanhaiRuntimeRecipeCache.put(first, null);
            DShanhaiRuntimeRecipeCache.put(second, null);
            assertNull(DShanhaiRuntimeRecipeCache.lookup(first));
            assertEquals(Optional.empty(), DShanhaiRuntimeRecipeCache.lookup(second));
            assertEquals(1, DShanhaiRuntimeRecipeCache.size());
        } finally {
            DShanhaiRuntimeRecipeCache.clear();
        }
    }

    @Test
    void oversizeCandidateSnapshotStillChecksOriginalOrderWithoutRetention() throws Exception {
        DShanhaiRuntimeRecipeCache.clear();
        try {
            var key = newKey("type", "", "x".repeat((int) DShanhaiRuntimeRecipeCache.MAX_WEIGHT / 2), 1, "findCandidates");
            GTRecipe first = newRecipe("first");
            GTRecipe second = newRecipe("second");
            var seen = new java.util.ArrayList<GTRecipe>();
            assertSame(second, DShanhaiRuntimeRecipeCache.findFirstCandidate(key,
                    () -> List.of(first, second), recipe -> { seen.add(recipe); return recipe == second; }));
            assertEquals(List.of(first, second), seen);
            assertFalse(DShanhaiRuntimeRecipeCache.contains(key));
        } finally {
            DShanhaiRuntimeRecipeCache.clear();
        }
    }

    @Test
    void candidateSnapshotRemainsUsableWhenPredicateInvalidatesCache() throws Exception {
        DShanhaiRuntimeRecipeCache.clear();
        try {
            var key = newKey("type", "x", "", 1, "findCandidates");
            GTRecipe first = newRecipe("first");
            GTRecipe second = newRecipe("second");
            assertSame(second, DShanhaiRuntimeRecipeCache.findFirstCandidate(key, () -> List.of(first, second), recipe -> {
                DShanhaiRuntimeRecipeCache.clear();
                return recipe == second;
            }));
            assertEquals(0, DShanhaiRuntimeRecipeCache.size());
        } finally {
            DShanhaiRuntimeRecipeCache.clear();
        }
    }

    private static DShanhaiRuntimeRecipeCache.Key newKey(String typeId, String itemFingerprint, String fluidFingerprint, long revision, String scope) throws Exception {
        Constructor<DShanhaiRuntimeRecipeCache.Key> constructor = DShanhaiRuntimeRecipeCache.Key.class.getDeclaredConstructor(
                String.class, String.class, String.class, long.class, String.class);
        constructor.setAccessible(true);
        return constructor.newInstance(typeId, itemFingerprint, fluidFingerprint, revision, scope);
    }

    private static GTRecipe newRecipe(String id) {
        return new GTRecipe(null, new ResourceLocation("gt_shanhai", id),
                Collections.emptyMap(), Collections.emptyMap(), Collections.emptyMap(), Collections.emptyMap(),
                Collections.emptyMap(), Collections.emptyMap(), Collections.emptyMap(), Collections.emptyMap(),
                Collections.emptyList(), Collections.emptyList(), new CompoundTag(), 20, false);
    }
}
