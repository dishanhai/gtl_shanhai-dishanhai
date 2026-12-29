package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Industrial;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Pulse;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Stock;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Target;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Pace;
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
    private static final int COMPACT_MAX = 127;
    private static final int EXTENDED = 0xff;
    private static final int MAX_BRANCHES = (1 << 21) - 1;
    private static final int MAX_STOCK = 128;

    private HelioliftMachineCodec() {}

    // Preserve the original single byte for legacy stations (-1) and the first seven nodes.
    static void writeBranches(FriendlyByteBuf data, int branches) {
        require(branches >= -1 && branches <= MAX_BRANCHES);
        if (branches <= COMPACT_MAX) data.writeByte(branches + 1);
        else data.writeByte(EXTENDED).writeMedium(branches);
    }

    static int readBranches(FriendlyByteBuf data) {
        int tag = data.readUnsignedByte();
        if (tag <= COMPACT_MAX + 1) return tag - 1;
        require(tag == EXTENDED && data.readableBytes() >= 3);
        int branches = data.readUnsignedMedium();
        require(branches > COMPACT_MAX && branches <= MAX_BRANCHES);
        return branches;
    }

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
        writeBranches(data, state.branches());
        var industrial = state.industrial();
        data.writeBoolean(industrial != null);
        if (industrial == null) return;
        data.writeLong(industrial.paidSlots()).writeLong(industrial.extraWork());
        data.writeInt(industrial.done()).writeInt(industrial.lost());
        data.writeInt(industrial.credit()).writeBoolean(industrial.coil()).writeBoolean(industrial.sync());
        data.writeBoolean(industrial.harvesterLinked());
        require(industrial.stock().size() <= MAX_STOCK);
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
        int branches = readBranches(data);
        return new HelioliftMachineState(target, connection, frame, sampledAt, calibrationTarget, paid, refund,
                balances, ports, count(data, 1) == 1 ? readIndustry(data) : null, branches);
    }

    private static Industrial readIndustry(FriendlyByteBuf data) {
        long paid = amount(data);
        long extraWork = amount(data);
        int done = data.readInt();
        int lost = data.readInt();
        int credit = data.readInt();
        boolean coil = count(data, 1) == 1;
        boolean sync = count(data, 1) == 1;
        boolean harvesterLinked = count(data, 1) == 1;
        var stock = new HashMap<String, Stock>();
        for (int n = count(data, MAX_STOCK); n > 0; n--) {
            String key = text(data, 128);
            var row = new Stock(count(data, 1) == 1, amount(data), amount(data), amount(data), amount(data),
                    amount(data), amount(data), amount(data), amount(data));
            require(stock.put(key, row) == null);
        }
        return new Industrial(paid, extraWork, done, lost, credit, coil, sync, harvesterLinked, stock,
                readPulse(data), readPulse(data));
    }

    private static void writePulse(FriendlyByteBuf data, @Nullable Pulse pulse) {
        data.writeBoolean(pulse != null);
        if (pulse == null) return;
        data.writeLong(pulse.tick());
        data.writeUtf(pulse.condition(), 16);
        data.writeByte(pulse.parallel()).writeByte(pulse.starts()).writeByte(pulse.finished());
        if (pulse.pace() != null) data.writeByte(pulse.pace().ordinal());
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
        var pace = parallel == 0 ? null : Pace.values()[count(data, Pace.values().length - 1)];
        int open = data.readUnsignedByte();
        int unknown = data.readUnsignedByte();
        var issues = new ArrayList<Issue>();
        for (int n = count(data, 8); n > 0; n--)
            issues.add(new Issue(count(data, 7), Fault.valueOf(text(data, 16)), data.readBlockPos()));
        return new Pulse(tick, condition, parallel, starts, finished, pace, open, unknown, issues);
    }
}
