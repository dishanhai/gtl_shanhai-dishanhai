package com.dishanhai.gt_shanhai.common.machine.starlifter;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import com.dishanhai.gt_shanhai.common.machine.part.ReliableMEAsyncOutputPartMachine;
import com.dishanhai.gt_shanhai.common.machine.part.MEStellarStockPartMachine;
import com.dishanhai.gt_shanhai.mixin.accessor.StellarAeOutputBufferAccessor;
import com.dishanhai.gt_shanhai.mixin.accessor.StellarAeFluidInputAccessor;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedIngredient;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ItemBusPartMachine;
import com.gregtechceu.gtceu.integration.ae2.machine.MEOutputBusPartMachine;
import com.gregtechceu.gtceu.integration.ae2.machine.MEOutputHatchPartMachine;
import org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEExtendedOutputPartMachine;
import com.gregtechceu.gtceu.integration.ae2.machine.MEInputBusPartMachine;
import com.gregtechceu.gtceu.integration.ae2.machine.feature.IGridConnectedMachine;
import com.gregtechceu.gtceu.integration.ae2.machine.feature.multiblock.IMEStockingPart;
import com.gregtechceu.gtceu.integration.ae2.slot.ExportOnlyAEFluidList;
import com.gregtechceu.gtceu.integration.ae2.slot.ExportOnlyAEItemList;
import com.gregtechceu.gtceu.integration.ae2.slot.ExportOnlyAESlot;
import com.hepdd.gtmthings.common.block.machine.multiblock.part.CreativeInputBusPartMachine;
import com.hepdd.gtmthings.common.block.machine.multiblock.part.CreativeInputHatchPartMachine;
import com.lowdragmc.lowdraglib.side.fluid.FluidStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Ingredient;
import org.gtlcore.gtlcore.api.recipe.RecipeRunnerHelper;
import org.gtlcore.gtlcore.api.recipe.ingredient.LongIngredient;

import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

record StellarHarvestRecipe(GTRecipe source, StellarBatchLedger.Recipe<AEKey> settlement,
                            List<Content> catalysts) {
    static final ResourceLocation ID = new ResourceLocation("gt_shanhai", "stellar_deconstruction/stellar_harvest");

    private static final class OutputTransfer {
        // Buffered resources are already settled and need no production-recipe context.
        private static final GTRecipe RECIPE = new GTRecipe(GTRecipeTypes.DUMMY_RECIPES,
                Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(),
                List.of(), List.of(), new net.minecraft.nbt.CompoundTag(), 1, false);
    }

    static StellarHarvestRecipe compile(GTRecipe recipe) {
        if (!recipe.conditions.isEmpty() || !recipe.tickOutputs.isEmpty() || !recipe.ingredientActions.isEmpty()
                || recipe.tickInputs.size() != 1 || recipe.duration < 1) {
            throw new IllegalArgumentException("Unsupported stellar harvest conditions or tick IO");
        }
        var inputs = new LinkedHashMap<AEKey, BigInteger>();
        var outputs = new LinkedHashMap<AEKey, BigInteger>();
        var catalysts = new java.util.ArrayList<Content>();
        recipe.inputs.forEach((cap, entries) -> entries.forEach(entry -> {
            if (cap == ItemRecipeCapability.CAP && entry.chance == 0) {
                catalysts.add(entry);
            } else {
                add(inputs, cap, entry);
            }
        }));
        recipe.outputs.forEach((cap, entries) -> entries.forEach(entry -> add(outputs, cap, entry)));
        var energy = BigInteger.valueOf(RecipeHelper.getInputEUt(recipe)).multiply(BigInteger.valueOf(recipe.duration));
        return new StellarHarvestRecipe(recipe, new StellarBatchLedger.Recipe<>(inputs, outputs, energy,
                BigInteger.ONE, StellarResearchLedger.SCALE), List.copyOf(catalysts));
    }

    private static void add(Map<AEKey, BigInteger> amounts, Object capability, Content entry) {
        if (entry.chance != entry.maxChance) throw new IllegalArgumentException("Stellar batch requires deterministic IO");
        AEKey key;
        long amount;
        if (capability == ItemRecipeCapability.CAP && entry.content instanceof Ingredient ingredient) {
            var variants = ingredient.getItems();
            if (variants.length != 1) throw new IllegalArgumentException("Stellar stock requires a single item variant");
            key = AEItemKey.of(variants[0]);
            amount = itemAmount(ingredient);
        } else if (capability == FluidRecipeCapability.CAP && entry.content instanceof FluidIngredient ingredient) {
            var variants = ingredient.getStacks();
            if (variants.length != 1) throw new IllegalArgumentException("Stellar stock requires a single fluid variant");
            key = AEFluidKey.of(variants[0].getFluid(), variants[0].getTag());
            amount = ingredient.getAmount();
        } else {
            throw new IllegalArgumentException("Unsupported stellar stock capability");
        }
        if (key == null || amount <= 0) throw new IllegalArgumentException("Invalid stellar stock entry");
        amounts.merge(key, BigInteger.valueOf(amount), BigInteger::add);
    }

    boolean catalystsMatch(StarLifterControllerMachine machine) {
        return catalysts.isEmpty() || RecipeRunnerHelper.handleRecipe(IO.IN, machine,
                Map.of(ItemRecipeCapability.CAP, catalysts), Map.of(), false, source, true).isSuccess();
    }

    long moveInput(StarLifterControllerMachine machine, AEKey key, long requested, StellarPortJournal journal) {
        return move(machine, IO.IN, key, requested, journal, source);
    }

    static long moveOutput(StarLifterControllerMachine machine, AEKey key, long requested, StellarPortJournal journal) {
        return move(machine, IO.OUT, key, requested, journal, OutputTransfer.RECIPE);
    }

    private static long move(StarLifterControllerMachine machine, IO direction, AEKey key, long requested,
                             StellarPortJournal journal, GTRecipe source) {
        if (requested <= 0) return 0;
        long buffered = direction == IO.OUT ? bufferAeOutput(machine, key, requested, journal)
                : drainAeInput(machine, key, requested, journal);
        long remaining = requested - buffered;
        if (remaining == 0) return buffered;
        long moved;
        if (key instanceof AEItemKey item) {
            long size = Math.min(remaining, 4096);
            Ingredient content = SizedIngredient.create(item.toStack((int) size));
            List<Ingredient> left = transfer(machine, direction, ItemRecipeCapability.CAP, content, journal, source);
            moved = size - left.stream().mapToLong(StellarHarvestRecipe::itemRemainder).sum();
        } else if (key instanceof AEFluidKey fluid) {
            long size = Math.min(remaining, Integer.MAX_VALUE);
            var stack = fluid.toStack(1);
            var content = FluidIngredient.of(FluidStack.create(stack.getFluid(), size, stack.getTag()));
            moved = size - transfer(machine, direction, FluidRecipeCapability.CAP, content, journal, source).stream()
                    .mapToLong(FluidIngredient::getAmount).sum();
        } else {
            return buffered;
        }
        if (direction == IO.IN && moved < remaining) {
            moved += StellarNetworkInput.drain(machine, key, remaining - moved, journal);
        }
        return buffered + moved;
    }

    private static long drainAeInput(StarLifterControllerMachine machine, AEKey key, long requested, StellarPortJournal journal) {
        long remaining = requested;
        for (var part : machine.getParts()) {
            if (!(part instanceof MetaMachine port) || part instanceof IMEStockingPart) continue;
            var slots = aeInputSlots(part, key);
            if (slots == null) continue;
            for (var slot : slots) {
                var stock = slot.getStock();
                if (stock == null || !key.equals(stock.what()) || stock.amount() <= 0) continue;
                long taken = Math.min(remaining, stock.amount());
                journal.watch(port);
                // GTL's ME input wrapper can extract a partial stack without returning the new remainder.
                long left = stock.amount() - taken;
                slot.setStock(left == 0 ? null : new GenericStack(key, left));
                remaining -= taken;
                if (remaining == 0) return requested;
            }
        }
        return requested - remaining;
    }

    private static ExportOnlyAESlot[] aeInputSlots(IMultiPart part, AEKey key) {
        if (key instanceof AEFluidKey && part instanceof StellarAeFluidInputAccessor access) {
            return access.gtShanhai$stellarFluidInput().getInventory();
        }
        if (key instanceof AEItemKey && part instanceof MEInputBusPartMachine port) {
            for (var handler : port.getRecipeHandlers()) {
                if (handler instanceof ExportOnlyAEItemList buffer) return buffer.getInventory();
            }
        }
        return null;
    }

    private static long bufferAeOutput(StarLifterControllerMachine machine, AEKey key, long requested, StellarPortJournal journal) {
        long remaining = requested;
        for (var part : machine.getParts()) {
            if (part instanceof MEExtendedOutputPartMachine output
                    && (output.getClass() == MEExtendedOutputPartMachine.class
                    || output instanceof ReliableMEAsyncOutputPartMachine)) {
                // The stock async subclass maintains a separate queue without a port receipt.
                journal.watch(output);
                remaining -= output instanceof ReliableMEAsyncOutputPartMachine reliable
                        ? reliable.acceptBufferedOutput(key, remaining)
                        : ReliableMEAsyncOutputPartMachine.acceptBufferedOutput(output, key, remaining);
                if (remaining == 0) break;
                continue;
            }
            if (!(part instanceof StellarAeOutputBufferAccessor access) || !(part instanceof MetaMachine port)) continue;
            if (key instanceof AEItemKey && !(part instanceof MEOutputBusPartMachine)
                    || key instanceof AEFluidKey && !(part instanceof MEOutputHatchPartMachine)) continue;
            var buffer = access.gtShanhai$stellarOutputBuffer();
            long stored = buffer.storage.getLong(key);
            long accepted = Math.min(remaining, Long.MAX_VALUE - stored);
            if (accepted <= 0) continue;
            journal.watch(port);
            buffer.storage.put(key, stored + accepted);
            buffer.onChanged();
            remaining -= accepted;
            if (remaining == 0) break;
        }
        return requested - remaining;
    }

    static boolean supportsInput(IMultiPart part, AEKey key) {
        if (part instanceof MEStellarStockPartMachine stock) return stock.stocks(key);
        if (part instanceof IMEStockingPart || part instanceof IGridConnectedMachine) {
            return !(part instanceof IMEStockingPart) && aeInputSlots(part, key) != null;
        }
        var capability = key instanceof AEItemKey ? ItemRecipeCapability.CAP : FluidRecipeCapability.CAP;
        return hasLocalInventory(part, IO.IN, capability) && part.getRecipeHandlers().stream().anyMatch(handler ->
                handler.getCapability() == capability && (handler.getHandlerIO() == IO.IN || handler.getHandlerIO() == IO.BOTH));
    }

    private static boolean hasLocalInventory(IMultiPart part, IO direction, RecipeCapability<?> capability) {
        if (capability == ItemRecipeCapability.CAP) {
            return part instanceof ItemBusPartMachine || direction == IO.IN && part instanceof CreativeInputBusPartMachine;
        }
        return part instanceof FluidHatchPartMachine || direction == IO.IN && part instanceof CreativeInputHatchPartMachine;
    }

    private static <T> List<T> transfer(StarLifterControllerMachine controller, IO direction,
                                        com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability<T> capability, T ingredient,
                                        StellarPortJournal journal, GTRecipe source) {
        List<T> left = new java.util.ArrayList<>(List.of(ingredient));
        for (var part : controller.getParts()) {
            // Stocking ports withdraw directly from the grid and cannot issue a chunk-local receipt.
            if (!(part instanceof MetaMachine port) || part instanceof IGridConnectedMachine) continue;
            if (!hasLocalInventory(part, direction, capability)) continue;
            for (var raw : part.getRecipeHandlers()) {
                if (raw instanceof ExportOnlyAEItemList || raw instanceof ExportOnlyAEFluidList
                        || raw.getCapability() != capability
                        || raw.getHandlerIO() != direction && raw.getHandlerIO() != IO.BOTH) continue;
                @SuppressWarnings("unchecked")
                var handler = (com.gregtechceu.gtceu.api.capability.recipe.IRecipeHandler<T>) raw;
                journal.watch(port);
                left = handler.handleRecipeInner(direction, source, new java.util.ArrayList<>(left), null, false);
                if (left == null || left.isEmpty()) return List.of();
            }
        }
        return left;
    }

    private static long itemAmount(Ingredient ingredient) {
        if (ingredient instanceof LongIngredient wide) return wide.getActualAmount();
        if (ingredient instanceof SizedIngredient sized) return sized.getAmount();
        return ingredient.getItems()[0].getCount();
    }

    private static long itemRemainder(Ingredient ingredient) {
        if (ingredient instanceof LongIngredient wide) return wide.getActualAmount();
        // GT handlers mutate the request stack; SizedIngredient#getAmount remains the original size.
        return ingredient.getItems()[0].getCount();
    }
}
