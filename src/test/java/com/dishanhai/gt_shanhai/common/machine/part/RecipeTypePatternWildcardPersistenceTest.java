package com.dishanhai.gt_shanhai.common.machine.part;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import it.unimi.dsi.fastutil.ints.Int2ReferenceOpenHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.fail;

class RecipeTypePatternWildcardPersistenceTest {
    @Test
    void restores4096PatternsByExactNbtAfterReordering() {
        var persistence = new RecipeTypePatternWildcardPersistence();
        var recipes = new Int2ReferenceOpenHashMap<GTRecipe>();
        List<ItemStack> patterns = new ArrayList<>();
        List<CompoundTag> slots = new ArrayList<>();
        for (int i = 0; i < 4096; i++) {
            patterns.add(pattern(i));
            slots.add(data(i));
        }
        var saved = new CompoundTag();
        persistence.save(saved, 0, patterns, slots, recipes);
        persistence.load(saved);
        int[] restored = new int[patterns.size()];
        persistence.restore(0, patterns.reversed(), patterns.size(),
                (slot, data) -> restored[slot] = data.getInt("amount"), List.of(), recipes,
                discarded -> fail("Live patterns were refunded"));
        for (int slot = 0; slot < restored.length; slot++) {
            assertEquals(restored.length - 1 - slot, restored[slot]);
        }
        assertFalse(persistence.hasPending());
    }

    @Test
    void matchingSlotsAreConsumedOnceAndMissingIdentitiesAreRefunded() {
        var persistence = new RecipeTypePatternWildcardPersistence();
        var recipes = new Int2ReferenceOpenHashMap<GTRecipe>();
        var saved = new CompoundTag();
        persistence.save(saved, 0, List.of(pattern(2), pattern(1), pattern(2)),
                List.of(data(5), data(9), data(12)), recipes);
        persistence.load(saved);
        List<Integer> restored = new ArrayList<>();
        List<CompoundTag> refunded = new ArrayList<>();
        persistence.restore(0, List.of(pattern(2), pattern(3)), 2,
                (slot, data) -> { assertEquals(0, slot); restored.add(data.getInt("amount")); },
                List.of(), recipes, refunded::addAll);
        assertEquals(List.of(5), restored);
        assertEquals(List.of(data(9), data(12)), refunded);
    }

    private static ItemStack pattern(int identity) {
        ItemStack stack = new ItemStack(Items.PAPER);
        stack.getOrCreateTag().putInt("recipe", identity);
        return stack;
    }

    private static CompoundTag data(int amount) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("amount", amount);
        return tag;
    }
}
