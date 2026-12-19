package com.dishanhai.gt_shanhai.common.machine.millennium;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import java.util.List;
import java.util.UUID;

public record MillenniumOrderFrame(int stage, String state, UUID plan, int accepted, int total,
                                   List<Component> outputs, List<Component> inputs, List<Component> notes) {
    private static final int MAX_ROWS = 64;
    private static final int MAX_LINE = 512;

    public MillenniumOrderFrame(int stage, String state, int accepted, int total, List<Component> notes) {
        this(stage, state, null, accepted, total, List.of(), List.of(), notes);
    }

    static boolean fits(List<Component> lines) {
        return lines.size() <= MAX_ROWS && lines.stream().allMatch(line -> Component.Serializer.toJson(line).length() <= MAX_LINE);
    }

    void write(FriendlyByteBuf out) {
        out.writeByte(stage);
        out.writeUtf(state, 24).writeBoolean(plan != null);
        if (plan != null) out.writeUUID(plan);
        out.writeVarInt(accepted).writeVarInt(total);
        for (var lines : List.of(outputs, inputs, notes))
            out.writeCollection(lines, (b, line) -> b.writeUtf(Component.Serializer.toJson(line), MAX_LINE));
    }

    static MillenniumOrderFrame read(FriendlyByteBuf in) {
        int stage = in.readUnsignedByte();
        String state = in.readUtf(24);
        UUID plan = in.readBoolean() ? in.readUUID() : null;
        int count = in.readVarInt(), total = in.readVarInt();
        return new MillenniumOrderFrame(stage, state, plan, count, total, lines(in), lines(in), lines(in));
    }

    private static List<Component> lines(FriendlyByteBuf in) {
        return in.readCollection(FriendlyByteBuf.limitValue(java.util.ArrayList::new, MAX_ROWS),
                b -> Component.Serializer.fromJson(b.readUtf(MAX_LINE)));
    }
}
