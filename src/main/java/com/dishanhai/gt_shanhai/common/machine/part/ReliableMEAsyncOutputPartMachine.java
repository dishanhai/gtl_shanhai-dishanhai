package com.dishanhai.gt_shanhai.common.machine.part;

import appeng.api.networking.IGridNode;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import com.dishanhai.gt_shanhai.common.machine.ae.DShanhaiAENetworkMachine;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient;
import com.lowdragmc.lowdraglib.side.fluid.FluidStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEExtendedAsyncOutputPartMachine;
import org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEExtendedOutputPartMachine;
import org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEExtendedOutputPartMachineBase;
import org.gtlcore.gtlcore.integration.ae2.AEUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Reliable replacement for GTLCore's async export buffer.
 * Outputs are accepted only after they enter the persisted buffer inherited from the normal extended export buffer.
 */
public class ReliableMEAsyncOutputPartMachine extends MEExtendedOutputPartMachine implements DShanhaiAENetworkMachine {

    public ReliableMEAsyncOutputPartMachine(IMachineBlockEntity holder) {
        super(holder);
    }

    @Override
    protected void registerDefaultServices() {
        getMainNode().addService(IGridTickable.class, new ReliableTicker());
    }

    @Override
    public String getAeJadeKind() {
        return "可靠 ME 输出总成";
    }

    @Override
    public int getAeStockedSlots() {
        return buffer.size();
    }

    /** Returns only the amount recorded in this block's persisted output buffer. */
    public long acceptBufferedOutput(AEKey key, long requested) {
        return acceptBufferedOutput(this, key, requested);
    }

    /** Writes to the ordinary GTLCore extended export buffer shared by both machines. */
    public static long acceptBufferedOutput(MEExtendedOutputPartMachine output, AEKey key, long requested) {
        var filterHandler = output.getFilterHandler();
        boolean passesFilter = switch (key) {
            case AEItemKey item -> !filterHandler.isHasItemFilter() ||
                    filterHandler.testIngredient(new ArrayList<>(List.of(Ingredient.of(item.toStack())))).isEmpty();
            case AEFluidKey fluid -> !filterHandler.isHasFluidFilter() ||
                    filterHandler.testFluidIngredient(new ArrayList<>(List.of(FluidIngredient.of(
                            FluidStack.create(fluid.getFluid(), 1, fluid.getTag()))))).isEmpty();
            default -> false;
        };
        return passesFilter ? store(output, key, requested) : 0;
    }

    /** GTL's asynchronous item handler is unfiltered. Include queued output before measuring room. */
    public static long acceptBufferedItem(MEExtendedAsyncOutputPartMachine output, AEItemKey key, long requested) {
        output.prepareManipulatorSnapshot();
        return store(output, key, requested);
    }

    private static long store(MEExtendedOutputPartMachineBase output, AEKey key, long requested) {
        var buffer = output.getBuffer();
        long stored = buffer.getLong(key);
        if (stored < 0 || requested <= 0 || stored == Long.MAX_VALUE) return 0;
        long accepted = Math.min(requested, Long.MAX_VALUE - stored);
        buffer.put(key, stored + accepted);
        output.markDirty();
        output.getMETrait().notifySelfIO();
        return accepted;
    }

    protected class ReliableTicker implements IGridTickable {

        @Override
        public TickingRequest getTickingRequest(IGridNode node) {
            return new TickingRequest(1, 20, false, true);
        }

        @Override
        public TickRateModulation tickingRequest(IGridNode node, int ticksSinceLastCall) {
            if (!getMainNode().isActive()) {
                isSleeping = true;
                return TickRateModulation.SLEEP;
            }
            if (buffer.isEmpty()) {
                if (ticksSinceLastCall >= 20) {
                    isSleeping = true;
                    return TickRateModulation.SLEEP;
                }
                return TickRateModulation.SLOWER;
            }
            return AEUtils.reFunds(buffer, getMainNode().getGrid(), actionSource)
                    ? TickRateModulation.URGENT
                    : TickRateModulation.SLOWER;
        }
    }
}
