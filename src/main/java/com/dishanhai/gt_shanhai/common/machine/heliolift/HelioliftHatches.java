package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftExchange.Flow;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Station;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumComputation;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.api.machine.multiblock.part.TieredIOPartMachine;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableFluidTank;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.machine.multiblock.part.EnergyHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ItemBusPartMachine;
import com.gregtechceu.gtceu.integration.ae2.machine.feature.IGridConnectedMachine;
import com.lowdragmc.lowdraglib.side.fluid.FluidStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPorts.demand;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.LiftSupply.*;

/** Physical GT storage attached to this station. The GT ability registry also includes virtual inventories. */
public final class HelioliftHatches {
    private HelioliftHatches() {}

    // Delay GT registry lookups until the pattern or the live inspection needs them.
    private static final class Catalog {
        static final Map<Block, MachineDefinition> BLOCKS = new LinkedHashMap<>();
        static final List<Block> STORAGE;
        static {
            for (var tiers : List.of(GTMachines.ITEM_IMPORT_BUS, GTMachines.ITEM_EXPORT_BUS,
                    GTMachines.FLUID_IMPORT_HATCH, GTMachines.FLUID_IMPORT_HATCH_4X, GTMachines.FLUID_IMPORT_HATCH_9X,
                    GTMachines.FLUID_EXPORT_HATCH, GTMachines.FLUID_EXPORT_HATCH_4X, GTMachines.FLUID_EXPORT_HATCH_9X,
                    GTMachines.ENERGY_INPUT_HATCH, GTMachines.ENERGY_INPUT_HATCH_4A, GTMachines.ENERGY_INPUT_HATCH_16A)) {
                for (var definition : tiers) if (definition != null) BLOCKS.put(definition.getBlock(), definition);
            }
            STORAGE = List.copyOf(BLOCKS.keySet());
            for (var receiver : MillenniumComputation.RECEIVER_DEFINITIONS) BLOCKS.put(receiver.getBlock(), receiver);
        }
    }

    public static Block[] blocks() { return Catalog.STORAGE.toArray(Block[]::new); }

    public static Block[] blocks(boolean unified) {
        return unified ? Catalog.BLOCKS.keySet().toArray(Block[]::new) : blocks();
    }

    public static boolean accepts(BlockState state) { return accepts(state, false); }

    public static boolean accepts(BlockState state, boolean unified) {
        var block = state.getBlock();
        return Catalog.BLOCKS.containsKey(block) && (unified || !MillenniumComputation.RECEIVERS.contains(block));
    }

    enum Operation {
        AVAILABLE(IO.IN, true), TAKE(IO.IN, false), SPACE(IO.OUT, true), PUT(IO.OUT, false), STOCK(IO.OUT, true);

        final IO io;
        final boolean simulate;

        Operation(IO io, boolean simulate) {
            this.io = io;
            this.simulate = simulate;
        }
    }

    /** A negative quote means no observable path. A mutation always returns a bounded actual quantity. */
    interface Storage {
        long move(Operation operation, String id, boolean fluid, long limit);

        default List<IMultiPart> receivers() { return List.of(); }

        /** Include the grid once, subtracting the share already visible through storage buses. */
        default long combinedStock(String id, boolean fluid, long grid, ToLongFunction<BlockPos> mounted) {
            long local = move(Operation.STOCK, id, fluid, Long.MAX_VALUE);
            return local < 0 ? -1 : grid + Math.min(Long.MAX_VALUE - grid, local);
        }
    }

    static void transfer(HelioliftStore store, Station station, ServerLevel level, ServerPlayer owner) {
        if (!requested(station) || !store.authorizes(station)) return;
        var session = HelioliftProduction.get(level.getServer());
        if (session == null || session.store != store) return;
        var storage = open(level, station, owner);
        if (storage != null) classic(store, station, storage);
    }

    private static boolean requested(Station station) {
        if (station.industry.selected() >= 0 || station.exchange.busy()) return false;
        if (station.export && station.account.needsOutput()) return true;
        boolean refund = HelioliftPorts.classicRefund(station);
        if (!refund && station.mode() == Mode.PAUSED) return false;
        for (var key : LiftSupply.values()) if (demand(station.account, key, refund) > 0) return true;
        return false;
    }

    static void classic(HelioliftStore store, Station station, Storage storage) {
        if (!requested(station) || !store.authorizes(station)) return;
        var account = station.account;
        if (station.export) for (var product : LiftProduct.values()) {
            settle(store, station, storage, Flow.PRODUCT, product.ordinal(), product.getId(), false,
                    Math.min(64, account.pending(product)));
        }
        boolean refund = HelioliftPorts.classicRefund(station);
        if (!refund && account.getMode() == Mode.PAUSED) return;
        for (var key : LiftSupply.values()) {
            long amount = Math.min(HelioliftExchange.batch(key, station.site.unified), demand(account, key, refund));
            settle(store, station, storage, refund ? Flow.REFUND : Flow.SUPPLY, key.ordinal(), key.getId(),
                    key == WATER || key == POLYETHYLENE, amount);
        }
    }

    private static void settle(HelioliftStore store, Station station, Storage storage, Flow flow, int key,
                               String id, boolean fluid, long limit) {
        if (limit <= 0) return;
        boolean supply = flow == Flow.SUPPLY;
        long quote = storage.move(supply ? Operation.AVAILABLE : Operation.SPACE, id, fluid, limit);
        if (quote <= 0) return;
        var ticket = store.intent(station, flow, key, Math.min(quote, limit), 0);
        long actual = storage.move(supply ? Operation.TAKE : Operation.PUT, id, fluid, ticket.quantity());
        store.finish(station, ticket, actual);
    }

    @Nullable
    static Storage open(ServerLevel level, Station station, ServerPlayer owner) {
        var server = level.getServer();
        var session = HelioliftProduction.get(server);
        if (session == null || owner == null || !session.store.authorizes(station)) return null;
        var site = station.site;
        var machine = HelioliftControllerMachine.loaded(HelioliftInspection.chunk(level, site.controller),
                site.controller, site.layout);
        if (machine == null || machine.unified() != site.unified || !machine.isFormed() || machine.getMultiblockState().hasError()
                || machine.getPartPositions().length == 0) return null;
        var contact = new Contact(level, station, owner, machine, station.connection, server.getTickCount(),
                machine.getPartPositions());
        if (!contact.current()) return null;
        // getParts() can rebuild a stale cache from the recorded positions. Never let it load a chunk.
        var positions = new HashSet<BlockPos>();
        for (var pos : contact.positions) {
            if (pos == null || !machine.hatchPosition(pos) || !positions.add(pos)
                    || HelioliftInspection.chunk(level, pos) == null) return null;
        }
        var parts = machine.getParts();
        if (parts.size() != positions.size()) return null;
        var attached = new ArrayList<TieredIOPartMachine>(parts.size());
        var receivers = new ArrayList<IMultiPart>();
        for (var part : parts) {
            if (!positions.remove(part.self().getPos())) return null;
            if (site.unified && MillenniumComputation.RECEIVER_DEFINITIONS.contains(part.self().getDefinition())) {
                receivers.add(part);
            } else if (part instanceof TieredIOPartMachine hatch && !(hatch instanceof IGridConnectedMachine)) {
                attached.add(hatch);
            } else return null;
        }
        return new Attached(attached, contact::current, contact::connected, receivers);
    }

    private record Contact(ServerLevel level, Station station, ServerPlayer owner, HelioliftControllerMachine machine,
                           long connection, int tick, BlockPos[] positions) {
        boolean current() {
            var server = level.getServer();
            var session = HelioliftProduction.get(server);
            var site = station.site;
            return session != null && session.store.authorizes(station) && server.getTickCount() == tick
                    && station.connection == connection && station.owner.equals(owner.getUUID())
                    && server.getPlayerList().getPlayer(station.owner) == owner && server.getLevel(level.dimension()) == level
                    && site.dimension.equals(level.dimension().location())
                    && !level.captureBlockSnapshots && !level.restoringBlockSnapshots
                    && !machine.isInValid() && machine.isFormed() && !machine.getMultiblockState().hasError()
                    && machine.getPartPositions() == positions
                    && HelioliftInspection.access(owner, level, site.controller)
                    && HelioliftControllerMachine.loaded(HelioliftInspection.chunk(level, site.controller),
                            site.controller, site.layout) == machine
                    && HelioliftInspection.access(owner, level, site.anchor) && HelioliftInspection.anchor(level, site);
        }

        boolean connected(IMultiPart attachment) {
            var part = attachment.self();
            var pos = part.getPos();
            if (part.isInValid() || part.getLevel() != level
                    || !attachment.hasController(station.site.controller) || !machine.hatchPosition(pos)
                    || !HelioliftInspection.access(owner, level, pos)
                    || !HelioliftIndustrialBridge.mayInteract(owner, level, pos)) return false;
            var chunk = HelioliftInspection.chunk(level, pos);
            if (chunk == null || chunk.getBlockEntityNbt(pos) != null) return false;
            var entity = chunk.getBlockEntities().get(pos);
            var definition = Catalog.BLOCKS.get(chunk.getBlockState(pos).getBlock());
            return definition != null && entity instanceof IMachineBlockEntity holder && part.getHolder() == holder
                    && holder.getMetaMachine() == part && entity.getType() == definition.getBlockEntityType()
                    && entity.getBlockState().is(definition.getBlock()) && part.getDefinition() == definition;
        }
    }

    record Attached(List<TieredIOPartMachine> parts, BooleanSupplier current,
                    Predicate<IMultiPart> connected, List<IMultiPart> computation) implements Storage {
        Attached(List<TieredIOPartMachine> parts, BooleanSupplier current, Predicate<IMultiPart> connected) {
            this(parts, current, connected, List.of());
        }

        @Override public List<IMultiPart> receivers() {
            if (computation.isEmpty() || !current.getAsBoolean()) return List.of();
            return computation.stream().filter(connected).toList();
        }

        @Override public long move(Operation op, String id, boolean fluid, long limit) {
            return move(op, id, fluid, limit, 0, null);
        }

        @Override public long combinedStock(String id, boolean fluid, long grid, ToLongFunction<BlockPos> mounted) {
            return move(Operation.STOCK, id, fluid, Long.MAX_VALUE, grid, mounted);
        }

        private long move(Operation op, String id, boolean fluid, long limit, long grid,
                          @Nullable ToLongFunction<BlockPos> mounted) {
            long absent = op.simulate ? -1 : 0;
            if (limit <= 0 || id == null || !current.getAsBoolean()) return absent;
            boolean energy = !fluid && id.equals(EU.getId());
            var name = energy ? null : ResourceLocation.tryParse(id);
            if (!energy && (name == null || !name.toString().equals(id))) return absent;
            var liquid = fluid ? BuiltInRegistries.FLUID.getOptional(name).orElse(Fluids.EMPTY) : null;
            var item = !fluid && !energy ? BuiltInRegistries.ITEM.getOptional(name).orElse(Items.AIR) : null;
            if (liquid == Fluids.EMPTY || item == Items.AIR) return absent;
            long moved = 0;
            // An input-only installation can still have a fully observable ME output.
            boolean observed = mounted != null;
            for (var part : parts) {
                boolean matches = energy ? part instanceof EnergyHatchPartMachine hatch
                                && hatch.energyContainer.getHandlerIO() == IO.IN
                        : fluid ? part instanceof FluidHatchPartMachine hatch && hatch.tank.getHandlerIO() == op.io
                        : part instanceof ItemBusPartMachine bus && bus.getInventory().getHandlerIO() == op.io;
                if (!matches) continue;
                // A previous physical write can synchronously notify listeners and invalidate the formation.
                if (!op.simulate && moved > 0 && !current.getAsBoolean()) return moved;
                if (!part.isWorkingEnabled() || !connected.test(part)) {
                    if (op == Operation.STOCK) return -1;
                    continue;
                }
                observed = true;
                long left = limit - moved;
                long n = switch (part) {
                    case ItemBusPartMachine bus -> items(bus.getInventory(), item, op, left,
                            () -> current.getAsBoolean() && bus.isWorkingEnabled() && connected.test(bus));
                    case FluidHatchPartMachine hatch -> fluids(hatch.tank, liquid, op, left);
                    case EnergyHatchPartMachine hatch -> energy(hatch, op, left);
                    default -> throw new IllegalStateException("Unexpected Heliolift part");
                };
                moved += receipt(n, left);
                // An orderly stop may save the ledger before LDLib polls the GT energy field again.
                if (n > 0 && !op.simulate && part.getHolder() instanceof BlockEntity host) host.setChanged();
                if (mounted != null && n > 0) {
                    long shared = mounted.applyAsLong(part.getPos());
                    if (shared < 0 || shared > grid) return -1;
                    grid -= shared;
                }
                if (moved == limit) break;
            }
            return observed ? moved + Math.min(Long.MAX_VALUE - moved, grid) : absent;
        }
    }

    private static long energy(EnergyHatchPartMachine hatch, Operation op, long limit) {
        var container = hatch.energyContainer;
        long available = op.io == IO.IN ? container.getEnergyStored() : container.getEnergyCanBeInserted();
        long amount = Math.min(limit, available);
        if (amount <= 0) return 0;
        if (op.simulate) return amount;
        return op.io == IO.IN ? container.removeEnergy(amount) : container.addEnergy(amount);
    }

    private static long fluids(NotifiableFluidTank tank, Fluid type, Operation op, long limit) {
        if (op == Operation.STOCK) {
            long n = 0;
            for (int i = 0; i < tank.getTanks(); i++) {
                var stack = tank.getFluidInTank(i);
                if (!stack.isEmpty() && !stack.hasTag() && stack.getFluid() == type)
                    n += Math.min(stack.getAmount(), limit - n);
            }
            return n;
        }
        var stack = FluidStack.create(type, limit);
        if (op.io == IO.OUT) {
            if (tank.isLocked() && !tank.getLockedFluid().getFluid().isFluidEqual(stack)) return 0;
            return tank.fillInternal(stack, op.simulate);
        }
        var drained = tank.drainInternal(stack, op.simulate);
        if (drained.isEmpty()) return 0;
        if (!drained.isFluidEqual(stack)) throw new IllegalStateException("Unexpected Heliolift fluid");
        return drained.getAmount();
    }

    private static long items(NotifiableItemStackHandler storage, Item item, Operation op, long limit,
                              BooleanSupplier connected) {
        long moved = 0;
        long checked = 0;
        for (int i = 0; i < storage.getSlots() && moved < limit; i++) {
            if (!op.simulate && moved != checked) {
                if (!connected.getAsBoolean()) break;
                checked = moved;
            }
            var stack = storage.getStackInSlot(i);
            if (!stack.isEmpty() && (!stack.is(item) || stack.hasTag())) continue;
            if (op == Operation.STOCK) {
                moved += Math.min(limit - moved, stack.getCount());
            } else if (op.io == IO.IN) {
                if (stack.isEmpty()) continue;
                int n = (int) Math.min(limit - moved, stack.getCount());
                var actual = storage.extractItemInternal(i, n, op.simulate);
                moved += quantity(actual, item, n);
            } else {
                var batch = new ItemStack(item);
                int n = (int) Math.min(limit - moved, batch.getMaxStackSize());
                batch.setCount(n);
                var rest = storage.insertItemInternal(i, batch, op.simulate);
                moved += n - quantity(rest, item, n);
            }
        }
        return moved;
    }

    private static long quantity(ItemStack stack, Item item, int limit) {
        if (stack.isEmpty()) return 0;
        if (!stack.is(item) || stack.hasTag()) throw new IllegalStateException("Unexpected Heliolift item");
        return receipt(stack.getCount(), limit);
    }

    private static long receipt(long n, long limit) {
        if (n < 0 || n > limit) throw new IllegalStateException("Invalid Heliolift hatch receipt");
        return n;
    }
}
