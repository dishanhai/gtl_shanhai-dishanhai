package com.dishanhai.gt_shanhai.common.machine.asteria;

import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.content.ContentModifier;
import com.gregtechceu.gtceu.api.recipe.ingredient.IntProviderIngredient;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.item.crafting.Ingredient;
import org.gtlcore.gtlcore.api.machine.trait.MEIORecipeHandlePart;
import org.gtlcore.gtlcore.api.machine.trait.RecipeHandlePart;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaDelivery.deliver;
import static org.junit.jupiter.api.Assertions.*;

class AsteriaDeliveryTest {
    private record Stack(String item, long amount) {}

    private static GTRecipe batch(Stack... outputs) {
        var data = new CompoundTag();
        data.putLong("gt_shanhai:asteria_lanes", 1L << 37);
        data.putLong("gt_shanhai:asteria_cwu", 1L << 42);
        var recipe = new GTRecipe(null, new ResourceLocation("gt_shanhai", "asteria_mining/platinum_core"),
                new HashMap<>(), new HashMap<>(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(),
                List.of(), List.of(), data, 160, false);
        recipe.ocTier = 3;
        recipe.parallels = Integer.MAX_VALUE;
        var items = new ArrayList<Content>();
        for (var output : outputs) items.add(Quantity.of(output));
        recipe.outputs.put(null, items);
        return recipe;
    }

    private static List<Object> stacks(GTRecipe recipe) {
        return recipe.outputs.get(null).stream().map(Content::getContent).toList();
    }

    @Test void filteredMeCanCopyTheLargestPreviewWithoutSamplingTheOriginal() {
        var source = new IntProviderIngredient(Ingredient.EMPTY, UniformInt.of(2, 17));
        var preview = AsteriaDelivery.previewCount(source);
        assertNotSame(source, preview);
        assertSame(source.getCountProvider(), preview.getCountProvider());
        assertSame(source.getInner(), preview.getInner());
        assertEquals(17, preview.getSampledCount(null)); // A sample here would require a random source.
        source.setSampledCount(4);
        assertEquals(17, AsteriaDelivery.previewCount(source).getSampledCount(null));
        assertEquals(4, source.getSampledCount(null));
    }

    @Test void aMissingOutputTagIsNotAnEmptySuccessfulDelivery() {
        var entry = Quantity.of(new Stack("missing", 1));
        entry.content = Ingredient.EMPTY;
        assertFalse(AsteriaDelivery.canExport(entry));
        entry.content = new IntProviderIngredient(Ingredient.EMPTY, UniformInt.of(1, 17));
        assertFalse(AsteriaDelivery.canExport(entry));
        entry.chance = 0;
        assertTrue(AsteriaDelivery.canExport(entry));
    }

    @Test void aFailedSecondRowCannotReplayTheFirstOrRollAgain() {
        var paid = batch(new Stack("gold", 48), new Stack("silver", 32), new Stack("excluded", 7));
        var rows = paid.outputs.get(null);
        rows.get(0).uiName = "metal";
        rows.get(1).maxChance = 2;
        rows.get(2).chance = 0;
        var fixed = AsteriaDelivery.resolve(paid, chances -> {
            assertEquals(List.of(new Stack("silver", 32)), chances.stream().map(Content::getContent).toList());
            return chances;
        });
        var left = deliver(fixed, List.of(), List.of(accept("gold", 48)));
        assertNotNull(left);
        assertEquals(List.of(new Stack("silver", 32)), stacks(left));
        var retry = AsteriaDelivery.resolve(left, ignored -> fail("Rerolled a paid output"));
        assertNull(deliver(retry, List.of(), List.of(accept("silver", 32))));
        assertEquals(3, stacks(paid).size());
        assertEquals(1, rows.get(1).chance);
        assertEquals(2, rows.get(1).maxChance);
        var missed = batch(new Stack("rare", 7));
        missed.outputs.get(null).getFirst().maxChance = 100;
        assertTrue(AsteriaDelivery.resolve(missed, ignored -> null).outputs.isEmpty());
    }

    @Test void legacyPaymentIsDistinctFromDamagedFields() {
        var paid = batch(new Stack("gold", 48));
        assertTrue(AsteriaBatches.validPayment(paid));
        paid.data.remove("gt_shanhai:asteria_cwu");
        assertFalse(AsteriaBatches.validPayment(paid));
        paid.data.putInt("gt_shanhai:asteria_cwu", 64);
        assertFalse(AsteriaBatches.validPayment(paid));
        paid.data.putLong("gt_shanhai:asteria_cwu", 1);
        assertFalse(AsteriaBatches.validPayment(paid));
        paid.data.putLong("gt_shanhai:asteria_cwu", 64);
        paid.data.remove("gt_shanhai:asteria_lanes");
        assertFalse(AsteriaBatches.validPayment(paid));
        paid.data = new CompoundTag();
        assertTrue(AsteriaBatches.validPayment(paid));
        paid.data.putLong("gt_shanhai:asteria_order", 1);
        assertFalse(AsteriaBatches.validPayment(paid));
    }

    @Test
    void partialExportKeepsOnlyUnacceptedItemsAndThePaidBatchMetadata() {
        var gold = new Stack("gold", 48);
        var silver = new Stack("silver", 1L << 43);
        var quartz = new Stack("quartz", 32);
        var paid = batch(gold, silver, quartz);
        var retry = deliver(paid, List.of(), List.of(accept("gold", 48), accept("silver", 93)));
        assertNotNull(retry);
        assertNotSame(paid, retry);
        assertEquals(List.of(gold, silver, quartz), stacks(paid));
        assertEquals(List.of(new Stack("silver", silver.amount - 93), quartz), stacks(retry));
        assertEquals(paid.id, retry.id);
        assertEquals(paid.duration, retry.duration);
        assertEquals(paid.ocTier, retry.ocTier);
        assertEquals(paid.parallels, retry.parallels);
        assertNotSame(paid.data, retry.data);
        assertEquals(1L << 37, AsteriaBatches.lanes(retry));
        assertEquals(1L << 42, AsteriaBatches.cost(retry));
        var blocked = deliver(retry, List.of(), List.of(accept("gold", 48)));
        assertNotNull(blocked);
        assertEquals(stacks(retry), stacks(blocked));
        var last = deliver(blocked, List.of(), List.of(accept("silver", silver.amount - 93)));
        assertNotNull(last);
        assertEquals(List.of(quartz), stacks(last));
        assertNull(deliver(last, List.of(), List.of(accept("quartz", 32))));
    }

    @Test
    void partialDeliveryResumesWithTheFullOrderAndTheChargeForEachEffectiveTick() {
        var paid = batch(new Stack("gold", 48), new Stack("silver", 20));
        var ledger = new AsteriaLedger();
        ledger.change(new AsteriaPlan(paid.id.toString(), "target", 1, 1, 0, 40, "minecraft:raw_gold"));
        // Seed the post-payment metadata without resolving Forge item registries in this isolated test.
        var outputs = new CompoundTag();
        outputs.putLong("minecraft:raw_gold", 48);
        outputs.putLong("gtceu:raw_silver", 20);
        paid.data.put("gt_shanhai:asteria_output", outputs);
        paid.data.putLong("gt_shanhai:asteria_order", ledger.order());
        paid.data.putLong("gt_shanhai:asteria_energy", 0);
        AsteriaDelivery.worked(paid, ledger, 128);
        AsteriaDelivery.worked(paid, ledger, 64);
        AsteriaDelivery.worked(paid, ledger, 0);
        var pending = deliver(paid, List.of(), List.of(accept("gold", 48)));
        assertNotNull(pending);
        assertEquals(List.of(new Stack("silver", 20)), stacks(pending));
        ledger = AsteriaLedger.load(ledger.save());
        assertEquals(0, ledger.done());
        assertEquals(192, ledger.view(48).getLong("Energy"));
        assertNull(deliver(pending, List.of(), List.of(accept("silver", 20))));
        assertEquals(68, AsteriaDelivery.record(pending, ledger));
        assertTrue(ledger.complete());
        assertEquals(48, ledger.done());
        assertEquals(8, ledger.view(48).getLong("Excess"));
        assertEquals(192, ledger.view(48).getLong("ProducedEnergy"));
        assertEquals(192, ledger.view(48).getLong("Energy"));
        assertFalse(ledger.view(48).getBoolean("Incomplete"));
        assertEquals(0, AsteriaDelivery.record(batch(new Stack("gold", 48)), ledger));
        assertTrue(ledger.view(48).getBoolean("Incomplete"));
        assertEquals(48, ledger.view(48).getLong("Produced"));
    }

    @Test
    void meRunsBeforeTheRegularBusAndMayConsumeTheWholeBatch() {
        var paid = batch(new Stack("gold", 12), new Stack("silver", 20));
        var me = new MEIORecipeHandlePart<>(null, null, null) {
            @Override
            public Reference2ObjectOpenHashMap<RecipeCapability<?>, List<Object>> meHandleOutput(
                    Reference2ObjectOpenHashMap<RecipeCapability<?>, List<Object>> offered, boolean simulate) {
                assertFalse(simulate);
                assertEquals(stacks(paid), offered.get(null));
                offered.get(null).remove(0);
                return offered;
            }
        };
        var retry = deliver(paid, List.of(me), List.of(accept("silver", 19)));
        assertNotNull(retry);
        assertEquals(List.of(new Stack("silver", 1)), stacks(retry));
        assertEquals(2, stacks(paid).size());
        assertNull(deliver(paid, List.of(me), List.of(accept("silver", 20))));
    }

    @Test void saturatedMeBufferLeavesAnExactRemainderForAnotherBusOrReload() {
        var paid = batch(new Stack("gold", 48));
        long[] stored = {Long.MAX_VALUE - 10};
        var me = new MEIORecipeHandlePart<>(null, null, null) {
            @Override public Reference2ObjectOpenHashMap<RecipeCapability<?>, List<Object>> meHandleOutput(
                    Reference2ObjectOpenHashMap<RecipeCapability<?>, List<Object>> offered, boolean simulate) {
                var stack = (Stack) offered.get(null).getFirst();
                long accepted = Math.min(stack.amount, Long.MAX_VALUE - stored[0]);
                stored[0] += accepted;
                if (accepted == stack.amount) offered.clear();
                else offered.put(null, List.of(new Stack(stack.item, stack.amount - accepted)));
                return offered;
            }
        };
        var retry = deliver(paid, List.of(me), List.of());
        assertEquals(Long.MAX_VALUE, stored[0]);
        assertEquals(List.of(new Stack("gold", 38)), stacks(retry));
        var blocked = deliver(retry, List.of(me), List.of());
        assertEquals(stacks(retry), stacks(blocked));
        assertNull(deliver(blocked, List.of(me), List.of(accept("gold", 38))));
        assertEquals(Long.MAX_VALUE, stored[0]);
    }

    private static RecipeHandlePart accept(String item, long capacity) {
        return new RecipeHandlePart(List.of()) {
            @Override
            public Reference2ObjectOpenHashMap<RecipeCapability<?>, List<Object>> handleRecipe(
                    IO io, GTRecipe recipe, Map<RecipeCapability<?>, List<Object>> offered, boolean simulate) {
                assertEquals(IO.OUT, io);
                assertFalse(simulate);
                var remaining = new Reference2ObjectOpenHashMap<RecipeCapability<?>, List<Object>>();
                var pending = new ArrayList<Object>();
                long room = capacity;
                for (var value : offered.get(null)) {
                    var stack = (Stack) value;
                    long accepted = item.equals(stack.item) ? Math.min(room, stack.amount) : 0;
                    room -= accepted;
                    if (accepted < stack.amount) pending.add(new Stack(stack.item, stack.amount - accepted));
                }
                if (!pending.isEmpty()) remaining.put(null, pending);
                return remaining;
            }
        };
    }

    // As in MillenniumProductionTest, keep the real GTRecipe.copy and handler APIs without Forge registries.
    private static final class Quantity extends Content {
        private Quantity() { super(null, 1, 1, 0, null, null); }

        static Quantity of(Stack value) {
            try {
                var field = Unsafe.class.getDeclaredField("theUnsafe");
                field.setAccessible(true);
                var result = (Quantity) ((Unsafe) field.get(null)).allocateInstance(Quantity.class);
                result.content = value;
                result.chance = result.maxChance = 1;
                return result;
            } catch (ReflectiveOperationException failure) {
                throw new AssertionError(failure);
            }
        }

        @Override public Content copy(RecipeCapability<?> capability, ContentModifier modifier) {
            var copy = of((Stack) content);
            copy.chance = chance;
            copy.maxChance = maxChance;
            copy.uiName = uiName;
            return copy;
        }
    }
}
