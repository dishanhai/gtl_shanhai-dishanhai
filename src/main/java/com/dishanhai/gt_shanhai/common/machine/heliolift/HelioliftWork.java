package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftExchange.Flow;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Station;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftSite.Port;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Limit;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.api.capability.IOpticalComputationProvider;
import com.gregtechceu.gtceu.api.capability.forge.GTCapability;
import com.gregtechceu.gtceu.common.blockentity.OpticalPipeBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.LevelChunk;
import org.gtlcore.gtlcore.api.machine.computation.ComputationNetwork;

import java.util.EnumSet;
import java.util.List;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.LiftSupply.EU;

final class HelioliftWork {
    private HelioliftWork() {}

    interface Computation {
        long quote();
        boolean commit(long amount);
    }

    /** Only the outward face of the registered receiver is a valid wired route. */
    static Computation optical(ServerLevel level, Station station, ServerPlayer owner) {
        var a = station.account;
        if (a.getMode() == Mode.UPGRADE || station.industry.selected() < 0 &&
                a.getUnlocked() <= a.getPrice().getBeams()) return null;
        var contact = station.site.ports.get(Port.COMPUTER);
        var adapter = HelioliftCoupler.find(level, contact);
        var pos = contact.above();
        if (adapter == null || !adapter.matches(station, Port.COMPUTER)
                || !HelioliftInspection.access(owner, level, contact) || !HelioliftInspection.access(owner, level, pos))
            return null;
        var be = HelioliftInspection.chunk(level, pos).getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK);
        if (!(be instanceof OpticalPipeBlockEntity pipe) || pipe.isRemoved() || !pipe.isConnected(Direction.DOWN)) return null;
        var provider = pipe.getCapability(GTCapability.CAPABILITY_COMPUTATION_PROVIDER, Direction.DOWN).orElse(null);
        return provider == null ? null : new Wired(List.of(provider));
    }

    private record Wired(List<IOpticalComputationProvider> providers) implements Computation {
        @Override public long quote() { return ComputationNetwork.available(this, providers); }
        @Override public boolean commit(long amount) {
            try (var tx = ComputationNetwork.reserve(this, providers, amount, amount)) {
                if (tx == null || tx.amount() != amount) return false;
                tx.commit();
                return true;
            } finally {
                ComputationNetwork.forget(this);
            }
        }
    }

    static long advance(HelioliftStore store, Station s, long step, int mask, Computation source) {
        return advance(store, s, step, mask, source, EnumSet.noneOf(Limit.class));
    }

    static long advance(HelioliftStore store, Station s, long step, int mask, Computation source,
                        EnumSet<Limit> limits) {
        var a = s.account;
        if (!store.authorizes(s) || s.exchange.busy() || s.industry.selected() >= 0
                || a.getMode() == Mode.PAUSED || mask == 0 || step <= a.getLastStep()) return 0;
        boolean building = a.getMode() == Mode.UPGRADE;
        boolean capped = !building && a.getCap() == 0;
        boolean noEnergy = a.balance(EU) == 0;
        boolean dry = !building && a.balance(LiftSupply.WATER) < 5;
        if (capped || noEnergy || dry) {
            if (capped) limits.add(Limit.CAP);
            if (noEnergy) limits.add(Limit.EU);
            if (dry) limits.add(Limit.WATER);
            return 0;
        }
        store.begin();
        long offer = source == null ? 0 : Math.max(0, source.quote());
        // A racing or withdrawn grant can be retried at a smaller price only after the original hold is closed.
        for (int attempt = 0; attempt < 3; attempt++) {
            long spent = a.tickObserved(step, mask, offer, limits, exact -> {
                store.intent(s, Flow.COMPUTE, 0, exact, mask);
                return source.commit(exact);
            });
            if (source == null && limits.remove(Limit.CWU)) limits.add(Limit.CWU_ROUTE);
            var ticket = s.exchange.outstanding();
            if (ticket == null) {
                if (spent > 0) store.changed();
                return spent;
            }
            store.finish(s, ticket, spent == 0 ? 0 : ticket.quantity());
            if (spent > 0) return spent;
            // A declined reservation didn't commit this selection. Report the final selection's limits.
            limits.clear();
            limits.add(Limit.CWU_DECLINED);
            offer = attempt == 0 ? Math.max(0, Math.min(ticket.quantity() - 4, source.quote())) : 0;
        }
        return 0;
    }

    /** During explicit return, push unused EU to a compatible load without exceeding its voltage or current. */
    static void returnEnergy(HelioliftStore store, ServerLevel level, Station station, ServerPlayer owner) {
        if (!HelioliftPorts.classicRefund(station) || station.account.balance(EU) <= 0) return;
        var contact = station.site.ports.get(Port.ENERGY);
        var port = HelioliftCoupler.find(level, contact);
        var pos = contact.east();
        if (port == null || !port.matches(station, Port.ENERGY) || !HelioliftInspection.access(owner, level, contact)
                || !HelioliftInspection.access(owner, level, pos)) return;
        var be = HelioliftInspection.chunk(level, pos).getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK);
        if (be == null || be.isRemoved() || be instanceof HelioliftCoupler) return;
        var sink = be.getCapability(GTCapability.CAPABILITY_ENERGY_CONTAINER, Direction.WEST).orElse(null);
        if (sink != null) returnEnergy(store, station, sink, be::setChanged);
    }

    static void returnEnergy(HelioliftStore store, Station station, IEnergyContainer sink, Runnable markReceiverChanged) {
        if (!HelioliftPorts.classicRefund(station) || !sink.inputsEnergy(Direction.WEST)) return;
        long balance = station.account.balance(EU);
        long volts = Math.min(Math.min(134_217_728L, balance), sink.getInputVoltage());
        if (volts <= 0) return;
        long amps = Math.min(Math.min(64, sink.getInputAmperage()), Math.min(balance, Integer.MAX_VALUE) / volts);
        if (amps <= 0) return;
        var ticket = store.intent(station, Flow.REFUND, EU.ordinal(), amps * volts, 0);
        long accepted = sink.acceptEnergyFromNetwork(Direction.WEST, volts, amps);
        if (accepted < 0 || accepted > amps) throw new IllegalStateException("Invalid GT energy receipt");
        // The receiver may unload before LDLib next polls the GT energy field.
        if (accepted > 0) markReceiverChanged.run();
        store.finish(station, ticket, accepted * volts);
    }
}
