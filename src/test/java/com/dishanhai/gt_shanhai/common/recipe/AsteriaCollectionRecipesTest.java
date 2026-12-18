package com.dishanhai.gt_shanhai.common.recipe;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class AsteriaCollectionRecipesTest {
    @Test void explicitRecipesComeFirstAndNativeReferencesKeepTheirIdentity() {
        var own = type();
        var miner = type();
        var direct = recipe(own, "zzz:my_collection");
        var first = recipe(miner, "gtceu:miner_module/space_ore_1_11");
        var last = recipe(miner, "gtceu:miner_module/space_ore_2_11");
        var seen = AsteriaCollectionRecipes.ordered(Stream.of(own, miner),
                type -> type == own ? Stream.of(direct) : Stream.of(last, first), 2).toList();
        assertEquals(2, seen.size());
        assertSame(direct, seen.getFirst());
        assertSame(first, seen.getLast());
        assertSame(miner, seen.getLast().recipeType);
        assertEquals("gtceu:miner_module/space_ore_1_11", seen.getLast().getId().toString());
    }

    @Test void aFullLocalPageNeverVisitsTheBorrowedCatalog() {
        var own = type();
        var miner = type();
        var reads = new AtomicInteger();
        var seen = AsteriaCollectionRecipes.ordered(Stream.of(own, miner), type -> {
            assertSame(own, type);
            reads.incrementAndGet();
            return Stream.of(recipe(own, "pack:entry"));
        }, 1).toList();
        assertEquals(1, seen.size());
        assertEquals(1, reads.get());
    }

    @Test void reloadCanReplaceOrRemoveNativeRecordsWithoutAnAsteriaSnapshot() {
        var own = type();
        var miner = type();
        var old = recipe(miner, "gtceu:miner_module/sample");
        var updated = recipe(miner, "gtceu:miner_module/sample");
        updated.duration = 480;
        var live = new java.util.ArrayList<>(List.of(old));
        java.util.function.Supplier<List<GTRecipe>> read = () -> AsteriaCollectionRecipes.ordered(
                Stream.of(own, miner), type -> type == own ? Stream.empty() : live.stream(), 16).toList();
        assertSame(old, read.get().getFirst());
        live.set(0, updated);
        assertSame(updated, read.get().getFirst());
        live.clear();
        assertTrue(read.get().isEmpty());
    }

    @Test void fallbackPublishesNoRepresentativeRecipes() {
        assertNull(AsteriaCollectionRecipes.FALLBACK.getRepresentativeRecipes());
    }

    private static GTRecipe recipe(GTRecipeType type, String id) {
        return new GTRecipe(type, new ResourceLocation(id), Map.of(), Map.of(), Map.of(), Map.of(),
                Map.of(), Map.of(), Map.of(), Map.of(), List.of(), List.of(), new CompoundTag(), 120, false);
    }

    private static GTRecipeType type() {
        // A standalone test has no GT registries. The catalog needs only the two type identities.
        try {
            var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            return (GTRecipeType) ((sun.misc.Unsafe) field.get(null)).allocateInstance(GTRecipeType.class);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }
}
