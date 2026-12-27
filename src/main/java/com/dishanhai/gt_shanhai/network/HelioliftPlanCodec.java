package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Reply;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.View;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Group;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Order;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Plan;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Policy;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe;
import com.dishanhai.gt_shanhai.network.HelioliftPlanNetwork.Request;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** A plan carries only recipe IDs and scheduling parameters. No stacks, arbitrary NBT or component JSON. */
final class HelioliftPlanCodec {
    static final int COMMAND = 0;
    static final int RESULT = 1;
    private static final int PLAN_FRAME = 1;
    private static final int MACHINE_FRAME = 2;
    private static final int COMMAND_LIMIT = 12 * 1024;
    private static final int RESULT_LIMIT = 96 * 1024;
    private static final Set<String> MODES = Set.of("PAUSED", "RUN", "DRAIN", "UPGRADE");

    private HelioliftPlanCodec() {}

    static void require(boolean valid) {
        if (!valid) throw new IllegalArgumentException("Invalid heliolift plan frame");
    }

    static boolean header(FriendlyByteBuf data, int kind) {
        return header(data, kind, false);
    }

    static boolean header(FriendlyByteBuf data, int kind, boolean machine) {
        return data != null && data.readableBytes() >= 10
                && data.readableBytes() <= (kind == COMMAND ? COMMAND_LIMIT : RESULT_LIMIT)
                && data.getUnsignedByte(data.readerIndex()) == (machine ? MACHINE_FRAME : PLAN_FRAME)
                && data.getUnsignedByte(data.readerIndex() + 1) == kind;
    }

    private static FriendlyByteBuf packet(int kind, long id, boolean machine, Consumer<FriendlyByteBuf> writer) {
        require(id > 0);
        var data = new FriendlyByteBuf(Unpooled.buffer(128, kind == COMMAND ? COMMAND_LIMIT : RESULT_LIMIT));
        try {
            data.writeByte(machine ? MACHINE_FRAME : PLAN_FRAME).writeByte(kind).writeLong(id);
            writer.accept(data);
            return data;
        } catch (RuntimeException ex) {
            data.release();
            throw ex;
        }
    }

    static int count(FriendlyByteBuf data, int max) {
        int n = data.readUnsignedByte();
        require(n <= max);
        return n;
    }

    static long amount(FriendlyByteBuf data) {
        long n = data.readLong();
        require(n >= 0);
        return n;
    }

    static String text(FriendlyByteBuf data, int max) {
        String value = data.readUtf(max);
        require(value.chars().noneMatch(c -> Character.isISOControl(c) || c == 0xa7));
        return value;
    }

    private static void putPlan(FriendlyByteBuf data, Plan plan) {
        data.writeUtf(plan.name(), 72);
        data.writeByte(plan.orders().size());
        for (var order : plan.orders()) {
            data.writeUtf(order.recipe(), 64);
            data.writeUtf(order.policy().name(), 16);
            data.writeByte(order.product()).writeLong(order.target());
            data.writeByte(order.groups().size());
            for (var group : order.groups()) data.writeByte(group.layer()).writeByte(group.mask());
        }
    }

    private static Plan plan(FriendlyByteBuf data) {
        String name = text(data, 24);
        int length = count(data, 96);
        require(length > 0 && !name.isBlank());
        var orders = new ArrayList<Order>(length);
        int slots = 96;
        int[] masks = new int[12];
        for (int i = 0; i < length; i++) {
            String recipe = text(data, 64);
            var process = HelioliftRecipe.find(recipe);
            Policy policy = Policy.valueOf(text(data, 16));
            int product = data.readUnsignedByte();
            long target = amount(data);
            int size = count(data, slots);
            require(size > 0 && process != null && product < process.outputs().size()
                    && (policy == Policy.LOOP) == (target == 0));
            var groups = new ArrayList<Group>(size);
            for (int j = 0; j < size; j++) {
                int layer = count(data, masks.length);
                int mask = data.readUnsignedByte();
                require(layer > 0 && Integer.bitCount(mask) == process.beams() && (masks[layer - 1] & mask) == 0);
                masks[layer - 1] |= mask;
                slots -= Integer.bitCount(mask);
                require(slots >= 0);
                groups.add(new Group(layer, mask));
            }
            orders.add(new Order(recipe, List.copyOf(groups), policy, product, target));
        }
        return new Plan(name, List.copyOf(orders));
    }

    static FriendlyByteBuf encode(Request request) {
        return encode(request, false);
    }

    static FriendlyByteBuf encode(Request request, boolean machine) {
        require(request.compatible(machine));
        return packet(COMMAND, request.id(), machine, data -> {
            data.writeBlockPos(request.anchor());
            data.writeLong(request.revision());
            data.writeUtf(request.action().name(), 16);
            data.writeByte(request.slot());
            if (request.plan() != null) putPlan(data, request.plan());
            if (request.target() != null) HelioliftMachineCodec.writeTarget(data, request.target());
        });
    }

    static Request decodeRequest(FriendlyByteBuf data) {
        return decodeRequest(data, false);
    }

    static Request decodeRequest(FriendlyByteBuf data, boolean machine) {
        require(header(data, COMMAND, machine));
        data.skipBytes(2);
        long id = data.readLong();
        var anchor = data.readBlockPos();
        long revision = data.readLong();
        var action = Action.valueOf(text(data, 16));
        int slot = data.readByte();
        var command = new Request(id, anchor, revision, action, slot, action == Action.SAVE ? plan(data) : null,
                machine && action != Action.VIEW ? HelioliftMachineCodec.readTarget(data) : null);
        require(!data.isReadable());
        return command;
    }

    static FriendlyByteBuf encode(long id, Reply reply) {
        return encode(id, reply, false);
    }

    static FriendlyByteBuf encode(long id, Reply reply, boolean machine) {
        require(machine || !reply.uncertain());
        return packet(RESULT, id, machine, data -> {
            var v = reply.view();
            data.writeBoolean(reply.accepted()).writeBoolean(v != null);
            if (machine) data.writeBoolean(reply.uncertain());
            if (v == null) return;
            require((v.machine() != null) == machine);
            data.writeUtf(v.system(), 192);
            data.writeLong(v.revision());
            data.writeUtf(v.tier().name(), 16);
            data.writeByte(v.unlocked()).writeByte(v.cap()).writeInt(v.free()).writeBoolean(v.export());
            data.writeUtf(v.mode(), 16);
            data.writeByte(v.selected()).writeByte(v.plans().size());
            v.plans().forEach((slot, plan) -> {
                data.writeByte(slot);
                putPlan(data, plan);
            });
            data.writeByte(v.completed().size());
            for (long value : v.completed()) data.writeLong(value);
            data.writeByte(v.progress().size());
            for (int ticks : v.progress()) data.writeByte(ticks);
            data.writeByte(v.calibrated().size());
            for (String recipe : v.calibrated()) data.writeUtf(recipe, 64);
            data.writeUtf(v.limit(), 128);
            data.writeLong(v.pending());
            if (machine) HelioliftMachineCodec.write(data, v.machine());
        });
    }

    static Reply decodeReply(FriendlyByteBuf data, long id) {
        return decodeReply(data, id, false);
    }

    static Reply decodeReply(FriendlyByteBuf data, long id, boolean machine) {
        require(id > 0 && header(data, RESULT, machine));
        data.skipBytes(2);
        require(data.readLong() == id);
        boolean accepted = count(data, 1) == 1;
        boolean present = count(data, 1) == 1;
        boolean uncertain = machine && count(data, 1) == 1;
        View view = present ? view(data, machine) : null;
        require(!data.isReadable());
        if (machine && present) view.machine().validate(view);
        return new Reply(accepted, view, uncertain);
    }

    private static View view(FriendlyByteBuf data, boolean machine) {
        String system = text(data, 64);
        long revision = amount(data);
        var tier = Tier.valueOf(text(data, 16));
        int unlocked = count(data, 96);
        int cap = count(data, 96);
        int free = data.readInt();
        boolean export = count(data, 1) == 1;
        String mode = text(data, 16);
        int selected = data.readByte();
        require(free >= 0 && free <= 691200 && MODES.contains(mode) && selected >= -1 && selected < 8);
        var plans = new HashMap<Integer, Plan>();
        for (int n = count(data, 8); n > 0; n--) require(plans.put(count(data, 7), plan(data)) == null);
        require(selected == -1 || plans.containsKey(selected));
        var completed = new ArrayList<Long>();
        for (int n = count(data, 96); n > 0; n--) completed.add(amount(data));
        var progress = new ArrayList<Integer>();
        for (int n = count(data, 96); n > 0; n--) progress.add(count(data, 239));
        var calibrated = new ArrayList<String>();
        for (int n = count(data, 23); n > 0; n--) calibrated.add(text(data, 64));
        return new View(system, revision, tier, unlocked, cap, free, export, mode, selected, plans,
                completed, progress, calibrated, text(data, 128), amount(data), machine ? HelioliftMachineCodec.read(data) : null);
    }
}
