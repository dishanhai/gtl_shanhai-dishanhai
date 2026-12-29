package com.dishanhai.gt_shanhai.common.machine.asteria;

import appeng.api.stacks.AEItemKey;
import com.dishanhai.gt_shanhai.common.machine.part.ReliableMEAsyncOutputPartMachine;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.machine.trait.MachineTrait;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.IntProviderIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedIngredient;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.common.crafting.StrictNBTIngredient;
import org.gtlcore.gtlcore.api.machine.trait.IRecipeCapabilityMachine;
import org.gtlcore.gtlcore.api.machine.trait.MEIORecipeHandlePart;
import org.gtlcore.gtlcore.api.machine.trait.RecipeHandlePart;
import org.gtlcore.gtlcore.api.recipe.IGTRecipe;
import org.gtlcore.gtlcore.api.recipe.RecipeExtensionCopier;
import org.gtlcore.gtlcore.api.recipe.chance.LongChanceLogic;
import org.gtlcore.gtlcore.api.recipe.ingredient.LongIngredient;
import org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEExtendedAsyncOutputPartMachine;
import org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEExtendedOutputPartMachine;
import org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEExtendedOutputPartMachineBase;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Called only after the full output simulation succeeds. GTL rolls back inputs but not partial exports. */
final class AsteriaDelivery {
    private static final String MANIFEST = "gt_shanhai:asteria_output";
    private static final String ORDER = "gt_shanhai:asteria_order";
    private static final String ENERGY = "gt_shanhai:asteria_energy";

    private AsteriaDelivery() {}

    static boolean hasPayment(CompoundTag data) {
        return data.contains(MANIFEST) || data.contains(ORDER) || data.contains(ENERGY);
    }

    /** The two mining types only export items. Reject unsupported transactions before IO.IN. */
    static boolean supported(GTRecipe recipe) {
        return recipe.tickOutputs.isEmpty() && recipe.ingredientActions.isEmpty()
                && (recipe.outputs.isEmpty() || recipe.outputs.size() == 1
                && recipe.outputs.containsKey(ItemRecipeCapability.CAP)
                && recipe.getOutputContents(ItemRecipeCapability.CAP).stream().allMatch(AsteriaDelivery::canExport));
    }

    static boolean canExport(Content entry) {
        if (!(entry.content instanceof Ingredient item)) return false;
        if (entry.chance == 0) return true;
        // An empty tag after a data-pack reload must not settle an undeliverable paid row.
        var random = randomCount(item);
        var variants = (random == null ? item : random.getInner()).getItems();
        return variants.length > 0 && !variants[0].isEmpty();
    }

    static @Nullable GTRecipe deliver(IRecipeLogicMachine machine, GTRecipe paid) {
        if (paid.outputs.isEmpty()) return null;
        if (!(machine instanceof IRecipeCapabilityMachine parts) || !supported(paid)) return paid;
        // Resolve GTL's random outputs once, before the first real export. Every retry holds only
        // concrete items, including when a handler accepts nothing or the controller is reloaded.
        var batch = fixedItems(paid) ? paid : resolve(paid, chance -> LongChanceLogic.OR.roll(chance,
                paid.getType().getChanceFunction(), IGTRecipe.of(paid).getEuTier(), machine.getChanceTier(),
                machine.getRecipeLogic().getChanceCaches().get(ItemRecipeCapability.CAP),
                IGTRecipe.of(paid).getRealParallels(), ItemRecipeCapability.CAP));
        if (batch.outputs.isEmpty()) return null;
        return deliver(batch, parts.getMEOutputRecipeHandleParts(), parts.getNormalRecipeHandlePart(IO.OUT));
    }

    static GTRecipe resolve(GTRecipe paid, Function<List<Content>, List<Content>> roll) {
        var batch = copy(paid);
        if (batch.outputs.isEmpty()) return batch;
        var group = batch.outputs.entrySet().iterator().next();
        var selected = new ArrayList<Content>();
        var chance = new ArrayList<Content>();
        for (var entry : group.getValue()) {
            if (entry.chance >= entry.maxChance) selected.add(entry);
            else if (entry.chance > 0) chance.add(entry);
        }
        if (!chance.isEmpty()) {
            var rolled = roll.apply(chance);
            if (rolled != null) selected.addAll(rolled);
        }
        var items = new ArrayList<Content>();
        for (var entry : selected) {
            Object value = entry.content;
            if (value instanceof Ingredient item) {
                // GTL exports the first variant. Do not let each receiver sample a different count.
                var random = item instanceof IntProviderIngredient provider ? provider : null;
                var variants = (random == null ? item : random.getInner()).getItems();
                if (variants.length == 0 || variants[0].isEmpty()) continue;
                long amount = random != null ? random.getCountProvider().sample(GTValues.RNG)
                        : item instanceof LongIngredient wide ? wide.getActualAmount() : variants[0].getCount();
                if (amount <= 0) continue;
                value = concrete(variants[0], amount);
            }
            // These rows belong to the detached batch. Never ask GTL to copy the unsampled provider again.
            entry.content = value;
            entry.chance = entry.maxChance;
            entry.tierChanceBoost = 0;
            items.add(entry);
        }
        if (items.isEmpty()) batch.outputs.clear();
        else group.setValue(items);
        return batch;
    }

    private static LongIngredient concrete(ItemStack stack, long amount) {
        var one = stack.copyWithCount(1);
        return LongIngredient.create(one.hasTag() ? StrictNBTIngredient.of(one) : Ingredient.of(one), amount);
    }

    // The GTL extended output handler saturates its long counter and reports the entire row accepted.
    // Pass any excess to the next handler, preserving the normal ME priority and output filters.
    private static List<Object> buffer(MEExtendedOutputPartMachineBase output, List<Object> offered) {
        var left = new ArrayList<Object>();
        for (var value : offered) {
            var item = (Ingredient) value;
            var stack = item.getItems()[0];
            long count = item instanceof LongIngredient wide ? wide.getActualAmount() : stack.getCount();
            var key = AEItemKey.of(stack);
            long accepted = output instanceof MEExtendedOutputPartMachine normal
                    ? ReliableMEAsyncOutputPartMachine.acceptBufferedOutput(normal, key, count)
                    : ReliableMEAsyncOutputPartMachine.acceptBufferedItem((MEExtendedAsyncOutputPartMachine) output, key, count);
            if (accepted < count) left.add(accepted == 0 ? value : concrete(stack, count - accepted));
        }
        return left;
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
                    || !(entry.content instanceof Ingredient item)) {
                return false;
            }
            // Random counts and custom ingredients need to be resolved before accepting any rows.
            if (item.getClass() != Ingredient.class && item.getClass() != SizedIngredient.class
                    && item.getClass() != LongIngredient.class) return false;
            if (item instanceof SizedIngredient sized && sized.getInner().getClass() != Ingredient.class) return false;
            var variants = item.getItems();
            if (variants.length != 1 || variants[0].isEmpty()) return false;
        }
        return true;
    }

    static @Nullable IntProviderIngredient randomCount(Object value) {
        if (value instanceof SizedIngredient sized && !(value instanceof LongIngredient)) value = sized.getInner();
        return value instanceof IntProviderIngredient random ? random : null;
    }

    private static boolean hasRandomOutput(GTRecipe source) {
        for (var rows : source.outputs.values()) {
            for (var row : rows) if (randomCount(row.content) != null) return true;
        }
        return false;
    }

    /** GTL also copies an unsampled row on initial lookup and during filtered ME simulations. */
    static GTRecipe forOutputCheck(GTRecipe source) {
        return hasRandomOutput(source) ? copy(source) : source;
    }

    /** Reserve room for the largest roll. resolve() samples the provider itself at delivery. */
    static IntProviderIngredient previewCount(IntProviderIngredient random) {
        var fresh = new IntProviderIngredient(random.getInner(), random.getCountProvider());
        fresh.setSampledCount(Math.max(0, random.getCountProvider().getMaxValue()));
        return fresh;
    }

    /** GTL fix5's LongIngredient.copy unboxes a nullable count before GTCEu has rolled it. */
    static GTRecipe copyForMining(GTRecipe source) {
        if (!hasRandomOutput(source)) return source.copy();
        var outputs = new HashMap<RecipeCapability<?>, List<Content>>();
        source.outputs.forEach((cap, rows) -> {
            var copies = new ArrayList<Content>(rows.size());
            for (var row : rows) {
                var random = randomCount(row.content);
                if (random == null) {
                    copies.add(row.copy(cap, null));
                } else {
                    var copy = new Content(previewCount(random), row.chance, row.maxChance, 0, row.slotName, row.uiName);
                    copy.tierChanceBoost = row.tierChanceBoost; // already normalized by the original Content
                    copies.add(copy);
                }
            }
            outputs.put(cap, copies);
        });
        return new GTRecipe(source.recipeType, source.id, source.copyContents(source.inputs, null), outputs,
                source.copyContents(source.tickInputs, null), source.copyContents(source.tickOutputs, null),
                new HashMap<>(source.inputChanceLogics), new HashMap<>(source.outputChanceLogics),
                new HashMap<>(source.tickInputChanceLogics), new HashMap<>(source.tickOutputChanceLogics),
                new ArrayList<>(source.conditions), new ArrayList<>(source.ingredientActions), source.data,
                source.duration, source.isFuel);
    }

    private static GTRecipe copy(GTRecipe paid) {
        var retry = RecipeExtensionCopier.copy(paid, copyForMining(paid));
        retry.data = paid.data.copy();
        retry.ocTier = paid.ocTier;
        retry.parallels = paid.parallels;
        return retry;
    }

    static @Nullable GTRecipe deliver(GTRecipe paid, List<MEIORecipeHandlePart<?>> me, List<RecipeHandlePart> normal) {
        // Do not let an in-place handler mutation change the paid recipe or its shared lookup tag.
        var retry = copy(paid);
        var output = retry.outputs.entrySet().iterator().next();
        var cap = output.getKey();
        var offered = new ArrayList<Object>(output.getValue().size());
        for (var entry : output.getValue()) offered.add(entry.content);
        var remaining = new Reference2ObjectOpenHashMap<RecipeCapability<?>, List<Object>>();
        remaining.put(cap, offered);
        // Match GTL's ME-first order. The preceding simulation sorted normal handlers by priority.
        for (var part : me) {
            var machine = cap instanceof ItemRecipeCapability && part.getMECapability(cap) instanceof MachineTrait trait
                    ? trait.getMachine() : null;
            if (machine instanceof MEExtendedOutputPartMachineBase extended
                    && (extended instanceof MEExtendedOutputPartMachine || extended instanceof MEExtendedAsyncOutputPartMachine)) {
                var left = buffer(extended, remaining.get(cap));
                if (left.isEmpty()) return null;
                remaining.put(cap, left);
            } else {
                remaining = part.meHandleOutput(remaining, false);
            }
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
                var stack = item.getItems()[0];
                value = concrete(stack, stack.getCount());
            }
            var entry = output.getValue().get(0).copy(cap, null);
            entry.content = value;
            // A partial row can originate from any of the selected outputs, never replay its chance.
            entry.chance = entry.maxChance;
            entry.tierChanceBoost = 0;
            entry.slotName = entry.uiName = null;
            pending.add(entry);
        }
        retry.outputs.put(cap, pending);
        return retry;
    }
}
