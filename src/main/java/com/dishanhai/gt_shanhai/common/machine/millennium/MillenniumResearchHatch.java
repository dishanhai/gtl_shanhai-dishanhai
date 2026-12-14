package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.GTDishanhaiRegistration;
import com.gregtechceu.gtceu.api.block.MetaMachineBlock;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.capability.IOpticalComputationHatch;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.item.MetaMachineItem;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.registry.registrate.MachineBuilder;
import com.gregtechceu.gtceu.common.machine.multiblock.part.OpticalComputationHatchMachine;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.gtlcore.gtlcore.api.machine.computation.ComputationConnections;
import org.gtlcore.gtlcore.api.machine.computation.ComputationNetwork;
import org.gtlcore.gtlcore.api.machine.computation.ComputationNode;

import java.util.List;

import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumResearch.CWU_PER_TICK;

/** A dedicated Star Lifter port. A generic or pooled optical supply does not establish provenance. */
public final class MillenniumResearchHatch extends OpticalComputationHatchMachine {
    private static final String ID = "millennium_research_hatch";
    private long paidTick = Long.MIN_VALUE;

    public MillenniumResearchHatch(IMachineBlockEntity holder) {
        super(holder, false);
    }

    @Override
    public boolean replacePartModelWhenFormed() { return false; }

    @Override
    public boolean canShared() { return false; }

    public static MachineDefinition register() {
        return MachineBuilder.create(GTDishanhaiRegistration.REGISTRATE, ID, MachineDefinition::createDefinition,
                        MillenniumResearchHatch::new, MetaMachineBlock::new, MetaMachineItem::new,
                        MetaMachineBlockEntity::createBlockEntity)
                .rotationState(RotationState.ALL)
                .modelRenderer(() -> new ResourceLocation(GTDishanhaiMod.MOD_ID, "block/" + ID))
                .tooltips(Component.translatable("gt_shanhai.millennium_research_hatch.connection", CWU_PER_TICK),
                        Component.translatable("gt_shanhai.millennium_research_hatch.bonus",
                                MillenniumResearch.bonusPercent(8), MillenniumResearch.bonusPercent(10),
                                MillenniumResearch.bonusPercent(12)))
                .register();
    }

    /** Resolve the actual wire and transmitter each time. A disconnected cable must stop the next advance. */
    public boolean draw(boolean simulate) {
        if (!isFormed() || !ComputationConnections.loaded(this)) return false;
        long tick = ComputationNetwork.tick(getLevel());
        if (tick == paidTick) return true;
        for (var provider : ComputationConnections.wired(this)) {
            if (!(provider instanceof ComputationNode wire) || !wire.gtlcore$computationOnline()) continue;
            for (var endpoint : wire.gtlcore$computationLinks()) {
                if (!(endpoint instanceof IOpticalComputationHatch hatch) || !hatch.isTransmitter()
                        || !(endpoint instanceof ComputationNode port) || !port.gtlcore$computationOnline()) continue;
                for (var controller : port.gtlcore$computationLinks()) {
                    if (!(controller instanceof MillenniumControllerMachine)) continue;
                    var sources = List.of(controller);
                    if (ComputationNetwork.available(this, sources) < CWU_PER_TICK) continue;
                    if (simulate) return true;
                    try (var receipt = ComputationNetwork.reserve(this, sources, CWU_PER_TICK, CWU_PER_TICK)) {
                        if (receipt == null) continue;
                        receipt.commit();
                        paidTick = tick;
                        wire.gtlcore$computationTransferred(CWU_PER_TICK);
                        return true;
                    } finally {
                        // This is a single paid step. A retained demand would withhold 64 CWU
                        // from the GT network for another 12 ticks after the Star Lifter stops.
                        ComputationNetwork.forget(this);
                    }
                }
            }
        }
        return false;
    }

    @Override
    public void onUnload() {
        paidTick = Long.MIN_VALUE;
        super.onUnload();
    }
}
