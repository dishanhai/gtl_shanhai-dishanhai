package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftExchange.Flow;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Station;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;

import javax.annotation.Nullable;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.LiftSupply.*;

/** Sided, synchronous views on the single ledger. Quotes never reserve, mint or withdraw anything. */
final class HelioliftPorts {
    private HelioliftPorts() {}
    private static final LiftSupply[] MATERIALS = {TITANIUM, COPPER, GLASS, SENSOR, FIELD, PUMP, PIPE,
            PLATINUM, MONAZITE, BASTNASITE, SCHEELITE};
    private static final LiftProduct[] PRODUCTS = LiftProduct.values();
    private static final LiftSupply[] LIQUIDS = {POLYETHYLENE, WATER};

    interface Access { @Nullable Connection current(); }

    /** The same switch authorizes the selected process only. Industrial returns use ME or physical outputs. */
    static boolean classicRefund(Station station) {
        return station.industry.selected() < 0 && station.refund
                && station.account.getMode() == HelioliftAccount.Mode.PAUSED && !station.exchange.busy();
    }

    static long demand(HelioliftAccount account, LiftSupply key, boolean refund) {
        if (refund) return account.balance(key);
        long room = account.room(key);
        if (key == EU && account.getMode() == HelioliftAccount.Mode.UPGRADE) {
            long due = account.getPrice().powerBill(account.getTarget()) - account.getPaidConstruction();
            room = Math.min(room, Math.max(0, due - account.balance(EU)));
        }
        return room;
    }

    record Connection(HelioliftStore store, Station station, int tick, long generation) {
        Connection(HelioliftStore store, Station station, int tick) {
            this(store, station, tick, station.connection);
        }

        HelioliftAccount account() { return station.account; }

        private boolean transfer(Flow flow, int key, long amount, boolean simulate) {
            if (amount <= 0 || !store.healthy() || station.exchange.busy()
                    || generation != station.connection || !store.authorizes(station)) return false;
            if (simulate) return true;
            try {
                var receipt = store.intent(station, flow, key, amount, 0);
                store.finish(station, receipt, amount);
                return true;
            } catch (RuntimeException e) {
                store.quarantine(e);
                return false;
            }
        }

        long supply(LiftSupply key, long amount, boolean simulate) {
            if (station.industry.selected() >= 0 || station.refund) return 0;
            boolean unified = station.site.unified;
            long room = unified ? demand(account(), key, false) : account().room(key);
            long accepted = Math.min(amount, Math.min(HelioliftExchange.batch(key, unified), room));
            return transfer(Flow.SUPPLY, key.ordinal(), accepted, simulate) ? accepted : 0;
        }

        long voltage() {
            return station.site.unified ? HelioliftExchange.batch(EU, true) : 134_217_728L;
        }

        long supplyPackets(long voltage, long amperage) {
            if (station.industry.selected() >= 0 || station.refund || voltage <= 0 || voltage > voltage()
                    || amperage <= 0) return 0;
            boolean unified = station.site.unified;
            long room = Math.min(account().room(EU), HelioliftExchange.batch(EU, unified));
            long packets = Math.min(amperage, room / voltage);
            if (unified) {
                // GT transfers whole packets. Keep the final packet's surplus refundable in the ledger.
                // Re-read the balance each time, including energy already received from other hatches.
                long needed = demand(account(), EU, false);
                if (needed <= 0) return 0;
                packets = Math.min(packets, 1 + (needed - 1) / voltage);
            }
            return transfer(Flow.SUPPLY, EU.ordinal(), packets * voltage, false) ? packets : 0;
        }

        long refund(LiftSupply key, long amount, boolean simulate) {
            if (!classicRefund(station)) return 0;
            long accepted = Math.min(amount, Math.min(HelioliftExchange.batch(key, station.site.unified),
                    account().balance(key)));
            return transfer(Flow.REFUND, key.ordinal(), accepted, simulate) ? accepted : 0;
        }

        long collect(LiftProduct key, int amount, boolean simulate) {
            if (!station.export) return 0;
            long accepted = Math.min(amount, Math.min(64, account().pending(key)));
            return transfer(Flow.PRODUCT, key.ordinal(), accepted, simulate) ? accepted : 0;
        }
    }

    @Nullable
    private static Item item(String id) {
        var name = ResourceLocation.tryParse(id);
        return name == null ? null : BuiltInRegistries.ITEM.getOptional(name).orElse(null);
    }

    @Nullable
    private static Fluid fluid(LiftSupply key) {
        var name = ResourceLocation.tryParse(key.getId());
        return name == null ? null : BuiltInRegistries.FLUID.getOptional(name).orElse(null);
    }

    static boolean available(HelioliftTariff tariff) {
        for (var key : MATERIALS) {
            if ((tariff.service(key) || tariff.installation(key, tariff.getSlots()) > 0) && item(key.getId()) == null)
                return false;
        }
        for (var key : PRODUCTS) if (item(key.getId()) == null) return false;
        return fluid(POLYETHYLENE) != null && fluid(WATER) != null;
    }

    /** One replenishing window per item key. A caller can pull several normal stacks in the same tick. */
    record Items(Access access, boolean output) implements IItemHandler {
        @Override public int getSlots() { return output ? PRODUCTS.length : MATERIALS.length; }
        @Override public int getSlotLimit(int slot) { return slot >= 0 && slot < getSlots() ? 64 : 0; }

        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return !output && getSlotLimit(slot) > 0 && !stack.isEmpty() && !stack.hasTag()
                    && item(MATERIALS[slot].getId()) == stack.getItem();
        }

        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (!isItemValid(slot, stack)) return stack;
            var link = access.current();
            if (link == null) return stack;
            int n = (int) link.supply(MATERIALS[slot], Math.min(stack.getCount(), stack.getMaxStackSize()), simulate);
            if (n <= 0) return stack;
            return n == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - n);
        }

        @Override public ItemStack getStackInSlot(int slot) { return extractItem(slot, 64, true); }

        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (getSlotLimit(slot) <= 0 || amount <= 0) return ItemStack.EMPTY;
            var link = access.current();
            if (link == null) return ItemStack.EMPTY;
            Item type = item(output ? PRODUCTS[slot].getId() : MATERIALS[slot].getId());
            if (type == null) return ItemStack.EMPTY;
            var stack = new ItemStack(type);
            int max = Math.min(amount, Math.min(64, stack.getMaxStackSize()));
            int n = (int) (output ? link.collect(PRODUCTS[slot], max, simulate)
                    : link.refund(MATERIALS[slot], max, simulate));
            if (n <= 0) return ItemStack.EMPTY;
            stack.setCount(n);
            return stack;
        }
    }

    record Fluids(Access access) implements IFluidHandler {
        @Override public int getTanks() { return LIQUIDS.length; }

        @Override public int getTankCapacity(int tank) {
            var link = access.current();
            if (tank < 0 || tank >= getTanks() || link == null) return 0;
            var price = link.account().getPrice();
            return tank == 0 ? Math.toIntExact(price.shellCost(POLYETHYLENE)) : price.getWaterRate() * 20;
        }

        @Override public FluidStack getFluidInTank(int tank) {
            var link = access.current();
            if (tank < 0 || tank >= getTanks() || link == null) return FluidStack.EMPTY;
            var key = LIQUIDS[tank];
            var type = fluid(key);
            int amount = Math.toIntExact(link.account().balance(key));
            return type == null || amount <= 0 ? FluidStack.EMPTY : new FluidStack(type, amount);
        }

        @Override public boolean isFluidValid(int tank, FluidStack stack) {
            return tank >= 0 && tank < getTanks() && !stack.isEmpty() && !stack.hasTag()
                    && fluid(LIQUIDS[tank]) == stack.getFluid();
        }

        @Override public int fill(FluidStack resource, FluidAction action) {
            var link = access.current();
            if (link == null) return 0;
            for (int i = 0; i < getTanks(); i++)
                if (isFluidValid(i, resource)) return (int) link.supply(LIQUIDS[i], resource.getAmount(), action.simulate());
            return 0;
        }

        @Override public FluidStack drain(FluidStack resource, FluidAction action) {
            var link = access.current();
            if (link == null) return FluidStack.EMPTY;
            for (int i = 0; i < getTanks(); i++) {
                if (!isFluidValid(i, resource)) continue;
                int n = (int) link.refund(LIQUIDS[i], resource.getAmount(), action.simulate());
                if (n > 0) return new FluidStack(resource.getFluid(), n);
            }
            return FluidStack.EMPTY;
        }

        @Override public FluidStack drain(int maxDrain, FluidAction action) {
            if (maxDrain <= 0) return FluidStack.EMPTY;
            for (int i = 0; i < getTanks(); i++) {
                var fluid = getFluidInTank(i);
                if (fluid.isEmpty()) continue;
                fluid.setAmount(Math.min(fluid.getAmount(), maxDrain));
                return drain(fluid, action);
            }
            return FluidStack.EMPTY;
        }
    }

    static final class Energy implements IEnergyContainer {
        private final Access access;
        private int tick;
        private long amps;
        Energy(Access access) { this.access = access; }

        @Override public boolean inputsEnergy(Direction side) { return side == Direction.EAST; }
        @Override public long getInputVoltage() {
            var link = access.current();
            return link == null ? 134_217_728L : link.voltage();
        }
        @Override public long getInputAmperage() { return 64; }

        @Override public long acceptEnergyFromNetwork(Direction side, long voltage, long amperage) {
            if (!inputsEnergy(side) || voltage <= 0 || amperage <= 0) return 0;
            var link = access.current();
            if (link == null) return 0;
            if (tick != link.tick()) {
                tick = link.tick();
                amps = 0;
            }
            long accepted = link.supplyPackets(voltage, Math.min(amperage, getInputAmperage() - amps));
            amps += accepted;
            return accepted;
        }

        @Override public long changeEnergy(long difference) {
            var link = access.current();
            if (link == null || difference == Long.MIN_VALUE) return 0;
            return difference > 0 ? link.supply(EU, difference, false) : -link.refund(EU, -difference, false);
        }

        @Override public long getEnergyStored() {
            var link = access.current();
            return link == null ? 0 : link.account().balance(EU);
        }

        @Override public long getEnergyCapacity() {
            var link = access.current();
            if (link == null) return 0;
            long stored = link.account().balance(EU);
            if (link.station.industry.selected() >= 0 || link.station.site.unified
                    && demand(link.account(), EU, false) == 0) return stored;
            return stored + link.account().room(EU);
        }
    }
}
