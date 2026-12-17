package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.common.machine.DShanhaiMachines;
import com.gregtechceu.gtceu.api.capability.IOpticalComputationHatch;
import com.gregtechceu.gtceu.api.capability.IOpticalComputationProvider;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.common.data.machines.GTResearchMachines;
import com.gtladd.gtladditions.common.machine.GTLAddMachines;
import com.gtladd.gtladditions.common.machine.hatch.CloudOpticalComputationHatchMachine;
import net.minecraft.world.level.block.Block;
import org.gtlcore.gtlcore.api.machine.computation.ComputationConnections;
import org.gtlcore.gtlcore.api.machine.computation.ComputationNetwork;
import org.gtlcore.gtlcore.api.machine.computation.ComputationNode;

import java.util.List;
import java.util.function.Predicate;

import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumResearch.CWU_PER_TICK;

/** Only the transport is interchangeable. Research must still draw from a Millennium controller. */
public final class MillenniumComputation {
    private MillenniumComputation() {}

    static final List<Block> TRANSMITTERS = List.of(
            DShanhaiMachines.MILLENNIUM_PORTS.get('P').getBlock(),
            GTResearchMachines.COMPUTATION_HATCH_TRANSMITTER.getBlock(),
            GTLAddMachines.INSTANCE.getCLOUD_COMPUTATION_HATCH_TRANSMITTER().getBlock());
    public static final List<Block> RECEIVERS = List.of(
            DShanhaiMachines.MILLENNIUM_RESEARCH_HATCH.getBlock(),
            GTResearchMachines.COMPUTATION_HATCH_RECEIVER.getBlock(),
            GTLAddMachines.INSTANCE.getCLOUD_COMPUTATION_HATCH_RECEIVER().getBlock());

    public static boolean draw(IMultiPart part, boolean simulate) {
        var receiver = part.self();
        if (!RECEIVERS.contains(receiver.getDefinition().getBlock()) || !part.isFormed()
                || !ComputationConnections.loaded(receiver)) return false;
        Predicate<IOpticalComputationProvider> payment = provider -> provider instanceof MillenniumControllerMachine
                && drawFrom(receiver, provider, simulate);
        if (receiver instanceof CloudOpticalComputationHatchMachine cloud) {
            return !cloud.isTransmitter() && Route.CLOUD.draw(cloud.getComputationContainer(), payment, simulate);
        }
        for (var provider : ComputationConnections.wired(receiver)) {
            if (provider instanceof ComputationNode wire && Route.WIRE.draw(wire, payment, simulate)) return true;
        }
        return false;
    }

    enum Route {
        CLOUD, WIRE;

        boolean draw(ComputationNode link, Predicate<IOpticalComputationProvider> payment, boolean simulate) {
            if (!link.gtlcore$computationOnline()) return false;
            for (var endpoint : link.gtlcore$computationLinks()) {
                // The cloud container resolves its team's controllers directly, without a cable endpoint.
                if (this == CLOUD) {
                    if (payment.test(endpoint)) return true;
                } else if (endpoint instanceof IOpticalComputationHatch hatch && hatch.isTransmitter()
                        && endpoint instanceof ComputationNode port && port.gtlcore$computationOnline()
                        && !port.gtlcore$requiresComputationBridge()) {
                    // A cable beside a cloud supplier must not inherit that supplier's team binding.
                    for (var controller : port.gtlcore$computationLinks()) {
                        if (!payment.test(controller)) continue;
                        if (!simulate) link.gtlcore$computationTransferred(CWU_PER_TICK);
                        return true;
                    }
                }
            }
            return false;
        }
    }

    private static boolean drawFrom(Object receiver, IOpticalComputationProvider provider, boolean simulate) {
        var sources = List.of(provider);
        if (ComputationNetwork.available(receiver, sources) < CWU_PER_TICK) return false;
        if (simulate) return true;
        try (var receipt = ComputationNetwork.reserve(receiver, sources, CWU_PER_TICK, CWU_PER_TICK)) {
            if (receipt == null) return false;
            receipt.commit();
            return true;
        } finally {
            // A retained demand would withhold 64 CWU for 12 ticks after the Star Lifter stops.
            ComputationNetwork.forget(receiver);
        }
    }
}
