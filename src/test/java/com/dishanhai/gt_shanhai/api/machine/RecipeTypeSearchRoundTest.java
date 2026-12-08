package com.dishanhai.gt_shanhai.api.machine;

// Author: dishanhai
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

class RecipeTypeSearchRoundTest {
    @Test void emptyTypeOnlyReusesRecentMissDuringScopedDispatch() {
        var entry = new SelectableRecipeTypeSetRecipeLogic.TypeCacheEntry();
        entry.cachedTick = 40L;
        entry.cacheWindow = 20L;

        assertFalse(entry.canReuse(41L, false));
        assertTrue(entry.canReuse(41L, true));
        assertTrue(entry.canReuse(59L, true));
        assertFalse(entry.canReuse(60L, true));
        assertFalse(entry.canReuse(39L, true));
        entry.cachedTick = Long.MIN_VALUE;
        assertFalse(entry.canReuse(41L, true));
    }

    @Test void coldLookupSpreadsTypesAcrossTicksAndDoesNotPublishPartialResults() {
        var round = new SelectableRecipeTypeSetRecipeLogic.TypeSearchRound(new GTRecipeType[19]);
        var calls = new AtomicInteger();
        Function<GTRecipeType, Set<com.gregtechceu.gtceu.api.recipe.GTRecipe>> search = type -> {
            calls.incrementAndGet();
            return Set.of();
        };

        assertNull(round.advance(40L, 8, search));
        assertNull(round.advance(40L, 8, search));
        assertEquals(8, calls.get());
        assertNull(round.advance(41L, 8, search));
        assertEquals(16, calls.get());
        assertEquals(Set.of(), round.advance(42L, 8, search));
        assertEquals(19, calls.get());
    }
}
