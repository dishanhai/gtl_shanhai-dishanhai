package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.common.recipe.MillenniumFusionRecipes;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.common.machine.multiblock.part.DualHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ItemBusPartMachine;
import com.gregtechceu.gtceu.integration.ae2.machine.feature.IGridConnectedMachine;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** Read only bounded physical tanks/buses of this machine. Any unknown matching port invalidates a total. */
final class MillenniumStock {
    private MillenniumStock() {}

    static long product(MillenniumControllerMachine host, GTRecipe recipe) {
        var outputs = recipe.getOutputContents(FluidRecipeCapability.CAP);
        if (!outputs.isEmpty()) {
            var stack = FluidRecipeCapability.CAP.of(outputs.getFirst().content).getStacks()[0];
            return count(host, IO.OUT, true, BuiltInRegistries.FLUID.getKey(stack.getFluid()));
        }
        var items = recipe.getOutputContents(ItemRecipeCapability.CAP);
        if (items.isEmpty()) return -1;
        var item = ItemRecipeCapability.CAP.of(items.getFirst().content).getItems()[0];
        return count(host, IO.OUT, false, BuiltInRegistries.ITEM.getKey(item.getItem()));
    }

    static void fuel(MillenniumControllerMachine host, CompoundTag view, @Nullable ResourceLocation id,
                     @Nullable GTRecipe paid, MillenniumTech plasma, int allowance) {
        long stock = -1, rate = -1;
        var fuel = MillenniumFuel.find(id);
        view.putBoolean("FuelRod", fuel != null && fuel.rod());
        if (fuel != null && fuel.rod()) {
            rate = fuel.amount();
            stock = count(host, IO.IN, false, new ResourceLocation(fuel.ingredient()));
        } else if (MillenniumFusionRecipes.isFusion(id)) {
            var batch = paid != null ? paid : host.getLevel().getRecipeManager().byKey(id).orElse(null);
            if (batch instanceof GTRecipe recipe && MillenniumFusionRecipes.isBatch(recipe)) {
                var inputs = recipe.getInputContents(FluidRecipeCapability.CAP);
                if (!inputs.isEmpty()) rate = FluidRecipeCapability.CAP.of(inputs.getFirst().content).getAmount();
                stock = count(host, IO.IN, true, MillenniumFusionRecipes.FUEL);
            }
        } else if (id != null && (MillenniumProduction.computation(id) || MillenniumProduction.generator(id)
                || MillenniumProduction.synthesis(id))) {
            if (paid == null) {
                String job = id.getPath().substring(id.getPath().lastIndexOf('/') + 1);
                rate = MillenniumProduction.computation(id) ? 4_096
                        : (fuel != null ? plasma : host.archive().current()).fuel(job);
            } else if (!host.archive().job().isEmpty() || MillenniumProduction.computation(id)) {
                var inputs = paid.getInputContents(FluidRecipeCapability.CAP);
                if (!inputs.isEmpty()) rate = FluidRecipeCapability.CAP.of(inputs.getFirst().content).getAmount();
            }
            if (rate > 0) stock = count(host, IO.IN, true, new ResourceLocation(MillenniumProduction.plasma(id)));
        }
        view.putLong("Fuel", stock);
        view.putLong("FuelRate", rate);
        // The paid input has left the tanks already. Quote future batches using today's settings and quota.
        long jobs = stock < 0 || rate < 1 ? -1 : stock / rate;
        if (fuel != null) {
            jobs = view.getCompound("RegisteredFuels").getBoolean(fuel.job())
                    ? jobsLeft(stock, plasma.fuel(fuel.job()), host.archive().current().fuel(fuel.job()), allowance)
                    : -1;
        }
        view.putLong("JobsLeft", jobs);
    }

    static long jobsLeft(long stock, long tuned, long manual, int allowance) {
        if (stock < 0 || tuned <= 0 || manual <= 0 || allowance < 0) return -1;
        long discounted = Math.min(stock / tuned, allowance);
        return discounted + (stock - discounted * tuned) / manual;
    }

    private static long count(MillenniumControllerMachine host, IO io, boolean fluid, ResourceLocation id) {
        if (!host.isRecipeLogicAvailable()) return -1;
        long sum = 0;
        boolean observed = false;
        for (var part : host.getParts()) {
            var port = part.self();
            if (port.isInValid() || port.getLevel() == null || !port.getLevel().hasChunkAt(port.getPos())) return -1;
            // GT fluid hatches also expose their ghost circuit as an item input. It cannot contain a fuel rod.
            if (!fluid && io == IO.IN && port instanceof FluidHatchPartMachine) continue;
            boolean relevant = false;
            for (var handler : part.getRecipeHandlers()) {
                if (handler.getCapability() != (fluid ? FluidRecipeCapability.CAP : ItemRecipeCapability.CAP)) continue;
                if (handler.getHandlerIO() == IO.BOTH) return -1;
                if (handler.getHandlerIO() == io) relevant = true;
            }
            if (!relevant) continue;
            if (port instanceof IGridConnectedMachine) return -1;
            observed = true;
            if (fluid) {
                var tank = port instanceof DualHatchPartMachine dual ? dual.tank
                        : port instanceof FluidHatchPartMachine hatch ? hatch.tank : null;
                if (tank == null || tank.getHandlerIO() != io || tank.getTanks() > 256) return -1;
                for (int i = 0; i < tank.getTanks(); i++) {
                    var stack = tank.getFluidInTank(i);
                    if (stack.isEmpty() || stack.hasTag() || !id.equals(BuiltInRegistries.FLUID.getKey(stack.getFluid()))) continue;
                    if (stack.getAmount() > Long.MAX_VALUE - sum) return -1;
                    sum += stack.getAmount();
                }
            } else {
                if (!(port instanceof ItemBusPartMachine bus)) return -1;
                var inventory = bus.getInventory();
                if (inventory.getHandlerIO() != io || inventory.getSlots() > 256) return -1;
                for (int i = 0; i < inventory.getSlots(); i++) {
                    var stack = inventory.getStackInSlot(i);
                    if (!stack.isEmpty() && !stack.hasTag() && id.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))) {
                        sum += stack.getCount();
                    }
                }
            }
        }
        return observed ? sum : -1;
    }
}
