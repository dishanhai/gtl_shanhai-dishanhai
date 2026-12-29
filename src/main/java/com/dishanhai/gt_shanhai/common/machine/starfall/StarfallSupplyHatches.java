package com.dishanhai.gt_shanhai.common.machine.starfall;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumComputation;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.machine.multiblock.part.EnergyHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ItemBusPartMachine;
import com.lowdragmc.lowdraglib.side.fluid.FluidStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Only vanilla GT physical inputs can participate in a reversible local debit. */
final class StarfallSupplyHatches implements StarfallSupply.Ports {
    static final Map<Block, MachineDefinition> ITEMS = catalog(0, GTMachines.ITEM_IMPORT_BUS);
    static final Map<Block, MachineDefinition> FLUIDS = catalog(0, GTMachines.FLUID_IMPORT_HATCH);
    static final Map<Block, MachineDefinition> ENERGY_INPUTS = catalog(GTValues.OpV,
            GTMachines.ENERGY_INPUT_HATCH, GTMachines.ENERGY_INPUT_HATCH_4A, GTMachines.ENERGY_INPUT_HATCH_16A);
    private static final ResourceLocation DARK = ResourceLocation.fromNamespaceAndPath("kubejs", "dark_matter");
    private static final ResourceLocation SPACE = ResourceLocation.fromNamespaceAndPath("gtceu", "spacetime");
    private static final ResourceLocation QUARK = ResourceLocation.fromNamespaceAndPath("gtceu", "high_energy_quark_gluon_plasma");

    private static Map<Block, MachineDefinition> catalog(int minimum, MachineDefinition[]... types) {
        var entries = new LinkedHashMap<Block, MachineDefinition>();
        for (var tiers : types) {
            for (var definition : tiers) {
                if (definition != null && definition.getTier() >= minimum) entries.put(definition.getBlock(), definition);
            }
        }
        return Collections.unmodifiableMap(entries);
    }

    private final StarfallConsoleMachine console;
    private final ServerLevel level;
    private final Direction front;
    private final BlockPos[] attached;
    private final List<FluidHatchPartMachine> tanks = new ArrayList<>(2);
    private ItemBusPartMachine bus;
    private EnergyHatchPartMachine power;
    private IMultiPart receiver;
    private boolean valid = true;

    private StarfallSupplyHatches(StarfallConsoleMachine console, ServerLevel level) {
        this.console = console;
        this.level = level;
        front = console.getFrontFacing();
        attached = console.getPartPositions();
    }

    @Nullable
    static StarfallSupplyHatches open(StarfallConsoleMachine console, ServerLevel level) {
        var ports = new StarfallSupplyHatches(console, level);
        // GTL can skip an update when a bus replaces a casing. Check the 27 local cells,
        // including the optional second tank, without acquiring a ticket or creating block entities.
        StarfallSupplyLayout.visit(ports::inspect);
        return ports.valid && ports.bus != null && ports.power != null && ports.receiver != null
                && !ports.tanks.isEmpty() && ports.attached.length == 3 + ports.tanks.size() ? ports : null;
    }

    private void inspect(int x, int y, int z, char role) {
        if (!valid) return;
        var pos = console.getPos().relative(front.getClockWise(), x).above(y).relative(front.getOpposite(), z);
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) { valid = false; return; }
        var block = chunk.getBlockState(pos).getBlock();
        if (role == 'C' || role == 'f' && block == DShanhaiBlocks.STARFALL_SPEAR_CASING.get()) {
            valid = block == DShanhaiBlocks.STARFALL_SPEAR_CASING.get();
            return;
        }
        var entity = chunk.getBlockEntities().get(pos);
        if (role == '~') {
            valid = block == console.getDefinition().getBlock() && entity == console.getHolder();
            return;
        }
        if (!(entity instanceof IMachineBlockEntity holder) || !(holder.getMetaMachine() instanceof IMultiPart part)
                || !part.hasController(console.getPos()) || part.self().getHolder() != holder
                || part.self().isInValid() || part.self().getLevel() != level || !part.self().getPos().equals(pos)) {
            valid = false;
            return;
        }
        var definition = part.self().getDefinition();
        if (definition.getBlock() != block || entity.getType() != definition.getBlockEntityType()) {
            valid = false;
            return;
        }
        if (role == 'I' && ITEMS.get(block) == definition && part instanceof ItemBusPartMachine input
                && input.getInventory().getHandlerIO() == IO.IN) bus = input;
        else if (role == 'E' && ENERGY_INPUTS.get(block) == definition && part instanceof EnergyHatchPartMachine hatch
                && hatch.energyContainer.getHandlerIO() == IO.IN) power = hatch;
        else if ((role == 'F' || role == 'f') && FLUIDS.get(block) == definition
                && part instanceof FluidHatchPartMachine fluid && fluid.tank.getTanks() == 1
                && fluid.tank.getHandlerIO() == IO.IN) tanks.add(fluid);
        else if (role == 'M' && MillenniumComputation.RECEIVERS.contains(block)) receiver = part;
        else valid = false;
    }

    @Override public boolean current() {
        if (console.isInValid() || !console.isFormed() || console.getPartPositions() != attached
                || console.getFrontFacing() != front || console.getMultiblockState().hasError()
                || level.captureBlockSnapshots || level.restoringBlockSnapshots) return false;
        if (!connected(bus) || !connected(power) || !connected(receiver)) return false;
        for (var tank : tanks) if (!connected(tank)) return false;
        return true;
    }

    private boolean connected(IMultiPart part) {
        var machine = part.self();
        var pos = machine.getPos();
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk != null && !machine.isInValid() && part.hasController(console.getPos())
                && chunk.getBlockEntities().get(pos) == machine.getHolder()
                && chunk.getBlockState(pos).is(machine.getDefinition().getBlock());
    }

    @Override public long take(int resource, long amount, boolean simulate) {
        return switch (resource) {
            case StarfallSupply.DARK_MATTER -> darkMatter(amount, simulate);
            case StarfallSupply.SPACETIME -> fluid(SPACE, amount, simulate);
            case StarfallSupply.PLASMA -> fluid(QUARK, amount, simulate);
            case StarfallSupply.ENERGY -> energy(amount, simulate);
            default -> throw new IllegalArgumentException("Invalid Starfall supply");
        };
    }

    private long darkMatter(long amount, boolean simulate) {
        if (!bus.isWorkingEnabled()) return 0;
        var item = ForgeRegistries.ITEMS.getValue(DARK);
        if (item == null || !DARK.equals(ForgeRegistries.ITEMS.getKey(item))) return 0;
        var storage = bus.getInventory().storage;
        long taken = 0;
        for (int i = 0; i < storage.getSlots() && taken < amount; i++) {
            var stack = storage.getStackInSlot(i);
            if (stack.isEmpty() || stack.hasTag() || !stack.is(item)) continue;
            int count = (int) Math.min(stack.getCount(), amount - taken);
            var removed = storage.extractItem(i, count, simulate, false);
            if (removed.isEmpty() || removed.hasTag() || !removed.is(item) || removed.getCount() > count) return -1;
            taken += removed.getCount();
        }
        return taken;
    }

    private long fluid(ResourceLocation id, long amount, boolean simulate) {
        var type = ForgeRegistries.FLUIDS.getValue(id);
        if (type == null || !id.equals(ForgeRegistries.FLUIDS.getKey(type))) return 0;
        long taken = 0;
        for (var hatch : tanks) {
            if (!hatch.isWorkingEnabled()) continue;
            var storage = hatch.tank.getStorages()[0];
            var stack = storage.getFluid();
            if (stack.isEmpty() || stack.hasTag() || stack.getFluid() != type) continue;
            var removed = storage.drain(0, FluidStack.create(type, amount - taken), simulate, false);
            if (removed.isEmpty() || removed.hasTag() || removed.getFluid() != type || removed.getAmount() > amount - taken)
                return -1;
            taken += removed.getAmount();
            if (taken == amount) break;
        }
        return taken;
    }

    private long energy(long amount, boolean simulate) {
        var buffer = power.energyContainer;
        if (!power.isWorkingEnabled() || power.getTier() < GTValues.OpV
                || buffer.getInputVoltage() < GTValues.V[GTValues.OpV] || buffer.getEnergyStored() < amount) return 0;
        return simulate ? amount : buffer.removeEnergy(amount);
    }

    @Override public long availableCwu() {
        return MillenniumComputation.available(List.of(receiver), console);
    }

    @Override public StarfallSupply.Reservation reserve(long cwu) {
        var payment = MillenniumComputation.reserve(List.of(receiver), cwu, console);
        if (payment == null) return null;
        return new StarfallSupply.Reservation() {
            @Override public void commit() {
                try {
                    payment.commit();
                } catch (RuntimeException failure) {
                    // GTL fix5 irrevocably settles the receipt before running optical transfer notifications.
                    // A failed notification must not roll back the already-paid tick or debit it a second time.
                    GTDishanhaiMod.LOGGER.error("Starfall computation transfer notification failed at {}",
                            console.getPos(), failure);
                }
            }
            @Override public void close() { payment.close(); }
        };
    }

    @Override public Runnable checkpoint(StarfallSupply cost) {
        long eu = power.energyContainer.getEnergyStored();
        // Steady-state ticks need no inventory copy. Silent LDLib transfers are published only after commit.
        Object items = cost.darkMatter() > 0 ? bus.getInventory().createSnapshot() : null;
        Object[] fluids = cost.spacetime() > 0 || cost.plasma() > 0
                ? tanks.stream().map(hatch -> hatch.tank.createSnapshot()).toArray() : null;
        return () -> {
            if (items != null) bus.getInventory().restoreFromSnapshot(items);
            if (fluids != null) for (int i = 0; i < tanks.size(); i++) tanks.get(i).tank.restoreFromSnapshot(fluids[i]);
            if (cost.eu() > 0) power.energyContainer.setEnergyStored(eu);
        };
    }

    @Override public void publish(StarfallSupply cost) {
        if (cost.eu() > 0) publish(power, null);
        if (cost.darkMatter() > 0) publish(bus, bus.getInventory()::onContentsChanged);
        if (cost.spacetime() > 0 || cost.plasma() > 0)
            for (var tank : tanks) publish(tank, tank.tank::onContentsChanged);
    }

    private static void publish(MetaMachine part, @Nullable Runnable notify) {
        try {
            part.markDirty();
            if (notify != null) notify.run();
        } catch (RuntimeException failure) {
            // A listener after settlement must not ask the caller to pay for the same tick twice.
            GTDishanhaiMod.LOGGER.error("Could not notify paid Starfall input at {}", part.getPos(), failure);
        }
    }
}
