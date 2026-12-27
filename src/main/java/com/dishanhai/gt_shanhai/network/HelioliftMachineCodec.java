package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Industrial;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Pulse;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Stock;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Target;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Fault;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Issue;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Port;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.PortState;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;

import static com.dishanhai.gt_shanhai.network.HelioliftPlanCodec.*;

/** Bounded machine-channel extension. Only the target is ever accepted from a client. */
final class HelioliftMachineCodec {
    private HelioliftMachineCodec() {}

    static void writeTarget(FriendlyByteBuf data, Target target) {
        data.writeUUID(target.serverSession());
        data.writeUUID(target.project());
        data.writeLong(target.generation());
        data.writeUtf(target.dimension().toString(), 256);
        data.writeBlockPos(target.anchor());
    }

    static Target readTarget(FriendlyByteBuf data) {
        var session = data.readUUID();
        var project = data.readUUID();
        long generation = amount(data);
        var name = text(data, 256);
        var dimension = ResourceLocation.tryParse(name);
        require(dimension != null && dimension.toString().equals(name));
        return new Target(session, project, generation, dimension, data.readBlockPos());
    }

    static void write(FriendlyByteBuf data, HelioliftMachineState state) {
        writeTarget(data, state.target());
        data.writeLong(state.connection()).writeLong(state.frame()).writeLong(state.sampledAt());
        data.writeByte(state.calibrationTarget()).writeLong(state.paidConstruction()).writeBoolean(state.refund());
        data.writeByte(state.balances().size());
        state.balances().forEach((key, balance) -> {
            data.writeUtf(key, 128);
            data.writeLong(balance);
        });
        data.writeByte(state.ports().size());
        state.ports().forEach((role, port) -> {
            data.writeUtf(role, 16);
            data.writeUtf(port.state().name(), 16);
            data.writeBlockPos(port.offset());
            data.writeUtf(port.outside().name(), 8);
        });
        var industrial = state.industrial();
        data.writeBoolean(industrial != null);
        if (industrial == null) return;
        data.writeLong(industrial.paidSlots()).writeInt(industrial.done()).writeInt(industrial.lost());
        data.writeInt(industrial.credit()).writeBoolean(industrial.coil()).writeBoolean(industrial.sync());
        data.writeByte(industrial.stock().size());
        industrial.stock().forEach((key, row) -> {
            data.writeUtf(key, 128);
            data.writeBoolean(row.fluid()).writeLong(row.received()).writeLong(row.spent()).writeLong(row.returned())
                    .writeLong(row.balance()).writeLong(row.capacity()).writeLong(row.reserved())
                    .writeLong(row.waiting()).writeLong(row.delivered());
        });
        writePulse(data, industrial.step());
        writePulse(data, industrial.lastPaid());
    }

    static HelioliftMachineState read(FriendlyByteBuf data) {
        var target = readTarget(data);
        long connection = amount(data);
        long frame = amount(data);
        long sampledAt = amount(data);
        int calibrationTarget = count(data, 96);
        long paid = amount(data);
        boolean refund = count(data, 1) == 1;
        var balances = new HashMap<String, Long>();
        for (int n = count(data, 32); n > 0; n--)
            require(balances.put(text(data, 128), amount(data)) == null);
        var ports = new HashMap<String, Port>();
        for (int n = count(data, 5); n > 0; n--) {
            String key = text(data, 16);
            var port = new Port(PortState.valueOf(text(data, 16)), data.readBlockPos(), Direction.valueOf(text(data, 8)));
            require(ports.put(key, port) == null);
        }
        return new HelioliftMachineState(target, connection, frame, sampledAt, calibrationTarget, paid, refund,
                balances, ports, count(data, 1) == 1 ? readIndustry(data) : null);
    }

    private static Industrial readIndustry(FriendlyByteBuf data) {
        long paid = amount(data);
        int done = data.readInt();
        int lost = data.readInt();
        int credit = data.readInt();
        boolean coil = count(data, 1) == 1;
        boolean sync = count(data, 1) == 1;
        var stock = new HashMap<String, Stock>();
        for (int n = count(data, 128); n > 0; n--) {
            String key = text(data, 128);
            var row = new Stock(count(data, 1) == 1, amount(data), amount(data), amount(data), amount(data),
                    amount(data), amount(data), amount(data), amount(data));
            require(stock.put(key, row) == null);
        }
        return new Industrial(paid, done, lost, credit, coil, sync, stock, readPulse(data), readPulse(data));
    }

    private static void writePulse(FriendlyByteBuf data, @Nullable Pulse pulse) {
        data.writeBoolean(pulse != null);
        if (pulse == null) return;
        data.writeLong(pulse.tick());
        data.writeUtf(pulse.condition(), 16);
        data.writeByte(pulse.parallel()).writeByte(pulse.starts()).writeByte(pulse.finished());
        data.writeByte(pulse.openMask()).writeByte(pulse.unknownMask()).writeByte(pulse.issues().size());
        for (var issue : pulse.issues()) {
            data.writeByte(issue.beam());
            data.writeUtf(issue.fault().name(), 16);
            data.writeBlockPos(issue.offset());
        }
    }

    @Nullable
    private static Pulse readPulse(FriendlyByteBuf data) {
        if (count(data, 1) == 0) return null;
        long tick = amount(data);
        String condition = text(data, 16);
        int parallel = count(data, 96);
        int starts = count(data, 96);
        int finished = count(data, 96);
        int open = data.readUnsignedByte();
        int unknown = data.readUnsignedByte();
        var issues = new ArrayList<Issue>();
        for (int n = count(data, 8); n > 0; n--)
            issues.add(new Issue(count(data, 7), Fault.valueOf(text(data, 16)), data.readBlockPos()));
        return new Pulse(tick, condition, parallel, starts, finished, open, unknown, issues);
    }
}
