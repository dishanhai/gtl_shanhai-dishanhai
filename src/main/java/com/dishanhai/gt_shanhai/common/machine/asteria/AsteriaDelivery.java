package com.dishanhai.gt_shanhai.common.machine.asteria;

import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedIngredient;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.crafting.Ingredient;
import org.gtlcore.gtlcore.api.machine.trait.IRecipeCapabilityMachine;
import org.gtlcore.gtlcore.api.machine.trait.MEIORecipeHandlePart;
import org.gtlcore.gtlcore.api.machine.trait.RecipeHandlePart;
import org.gtlcore.gtlcore.api.recipe.RecipeExtensionCopier;
import org.gtlcore.gtlcore.api.recipe.RecipeRunnerHelper;
import org.gtlcore.gtlcore.api.recipe.ingredient.LongIngredient;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Called only after the full output simulation succeeds. GTL rolls back inputs but not partial exports. */
final class AsteriaDelivery {
    private static final String MANIFEST = "gt_shanhai:asteria_output";
    private static final String ORDER = "gt_shanhai:asteria_order";
    private static final String ENERGY = "gt_shanhai:asteria_energy";

    private AsteriaDelivery() {}

    static @Nullable GTRecipe deliver(IRecipeLogicMachine machine, GTRecipe paid) {
        if (paid.outputs.isEmpty()) return null;
        if (!(machine instanceof IRecipeCapabilityMachine parts) || !fixedItems(paid)) {
            return RecipeRunnerHelper.handleRecipeOutput(machine, paid) ? null : paid;
        }
        return deliver(paid, parts.getMEOutputRecipeHandleParts(), parts.getNormalRecipeHandlePart(IO.OUT));
    }

    /** Never estimate an item count for a later roll, a choice of variants, or tagged products. */
    static Map<String, Long> manifest(GTRecipe recipe) {
        if (!fixedItems(recipe)) return Map.of();
        var amounts = new HashMap<String, Long>();
        for (var entry : recipe.getOutputContents(ItemRecipeCapability.CAP)) {
            var item = (Ingredient) entry.content;
            var stack = item.getItems()[0];
            if (stack.hasTag()) continue;
            long amount = item instanceof LongIngredient wide ? wide.getActualAmount()
                    : item instanceof SizedIngredient sized ? sized.getAmount() : stack.getCount();
            if (amount > 0) amounts.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
                    amount, AsteriaLedger::sum);
        }
        return amounts;
    }

    /** Payment is the last point at which the entire delivery is known, including any native modifiers. */
    static void paid(GTRecipe recipe, long order) {
        var tag = new CompoundTag();
        manifest(recipe).forEach(tag::putLong);
        recipe.data = recipe.data.copy();
        recipe.data.put(MANIFEST, tag);
        recipe.data.putLong(ORDER, order);
        recipe.data.putLong(ENERGY, 0);
    }

    /** Attach each paid tick to its own thread. Hatch changes can alter EU/t part way through a batch. */
    static void worked(GTRecipe paid, AsteriaLedger ledger, long eut) {
        ledger.worked(eut);
        if (eut > 0 && paid.data.contains(ENERGY, Tag.TAG_LONG)) {
            paid.data.putLong(ENERGY, AsteriaLedger.sum(Math.max(0, paid.data.getLong(ENERGY)), eut));
        }
    }

    static long record(GTRecipe paid, AsteriaLedger ledger) {
        if (!paid.data.contains(MANIFEST, Tag.TAG_COMPOUND) || !paid.data.contains(ORDER, Tag.TAG_LONG)
                || !paid.data.contains(ENERGY, Tag.TAG_LONG) || paid.data.getLong(ENERGY) < 0) {
            // Legacy batches have no verifiable pre-retry quantities or order identity.
            ledger.incomplete();
            return 0;
        }
        var manifest = paid.data.getCompound(MANIFEST);
        if (manifest.isEmpty() && (!paid.outputs.isEmpty() || !paid.tickOutputs.isEmpty())) ledger.incomplete();
        var amounts = new HashMap<String, Long>();
        long total = 0;
        for (var key : manifest.getAllKeys()) {
            long amount = manifest.getLong(key);
            amounts.put(key, amount);
            total = AsteriaLedger.sum(total, Math.max(0, amount));
        }
        ledger.delivered(paid.data.getLong(ORDER), amounts, paid.data.getLong(ENERGY));
        return total;
    }

    private static boolean fixedItems(GTRecipe paid) {
        if (paid.getClass() != GTRecipe.class || !paid.tickOutputs.isEmpty() || !paid.ingredientActions.isEmpty()
                || paid.outputs.size() != 1) return false;
        var items = paid.getOutputContents(ItemRecipeCapability.CAP);
        if (items.isEmpty()) return false;
        for (var entry : items) {
            if (entry.chance <= 0 || entry.chance != entry.maxChance || entry.tierChanceBoost != 0
                    || entry.slotName != null || entry.uiName != null || !(entry.content instanceof Ingredient item)) {
                return false;
            }
            // Random counts and other custom ingredients must stay on GTL's normal roll/commit path.
            if (item.getClass() != Ingredient.class && item.getClass() != SizedIngredient.class
                    && item.getClass() != LongIngredient.class) return false;
            if (item instanceof SizedIngredient sized && sized.getInner().getClass() != Ingredient.class) return false;
            var variants = item.getItems();
            if (variants.length != 1 || variants[0].isEmpty()) return false;
        }
        return true;
    }

    static @Nullable GTRecipe deliver(GTRecipe paid, List<MEIORecipeHandlePart<?>> me, List<RecipeHandlePart> normal) {
        // Do not let an in-place handler mutation change the paid recipe or its shared lookup tag.
        var retry = RecipeExtensionCopier.copy(paid, paid.copy());
        retry.data = paid.data.copy();
        retry.ocTier = paid.ocTier;
        retry.parallels = paid.parallels;
        var output = retry.outputs.entrySet().iterator().next();
        var cap = output.getKey();
        var offered = new ArrayList<Object>(output.getValue().size());
        for (var entry : output.getValue()) offered.add(entry.content);
        var remaining = new Reference2ObjectOpenHashMap<RecipeCapability<?>, List<Object>>();
        remaining.put(cap, offered);
        // Match GTL's ME-first order. The preceding simulation sorted normal handlers by priority.
        for (var part : me) {
            remaining = part.meHandleOutput(remaining, false);
            if (remaining.isEmpty()) return null;
        }
        for (var part : normal) {
            remaining = part.handleRecipe(IO.OUT, retry, remaining, false);
            if (remaining.isEmpty()) return null;
        }
        var left = remaining.get(cap);
        if (left == null || left.isEmpty()) return null;
        var pending = new ArrayList<Content>(left.size());
        for (var value : left) {
            // GTL updates the cached stack of a SizedIngredient, but serializes its original count.
            // A LongIngredient carries its own authoritative amount, even beyond Integer.MAX_VALUE.
            if (value instanceof Ingredient item && !(item instanceof LongIngredient)) {
                value = SizedIngredient.create(item.getItems()[0].copy());
            }
            var entry = output.getValue().get(0).copy(cap, null);
            entry.content = value;
            pending.add(entry);
        }
        retry.outputs.put(cap, pending);
        return retry;
    }
}
