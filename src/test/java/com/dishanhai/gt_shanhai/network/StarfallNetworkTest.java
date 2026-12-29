package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder;
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import static com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.*;
import static com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.*;
import static org.junit.jupiter.api.Assertions.*;

class StarfallNetworkTest {
    @Test
    void serverQuotesAndActualReceiptsPreserveEveryHitAndResource() {
        var chart = IntStream.range(0, 9).mapToObj(i ->
                new Node(i, i % 7, i, 5, 3, 4, true, true, false, 3, true, Fate.NORMAL)).toList();
        var research = Arrays.stream(Tech.values()).map(t -> new Research(t, t.max(), 0, t == Tech.RANGE)).toList();
        var loot = Arrays.stream(Reward.values()).map(r -> new Loot(r, Integer.MAX_VALUE)).toList();
        var targets = List.of(new Target(2, -1), new Target(4, -1), new Target(6, -1));
        var hits = IntStream.range(0, 9).mapToObj(i ->
                new Hit(new Target(i, -1), i == 8, i == 8 ? 4 : 0, Fate.NORMAL, null, 0)).toList();
        var plan = new Plan(Program.STORM, 5, targets, hits, 2880, 64000, 0, 4560, 7200);
        var receipt = new Plan(Program.STRANGE, 0, targets, targets.stream().map(t ->
                new Hit(t, false, 2, Fate.PULSAR, Reward.NEUTRON, 9)).toList(), 960, 64000, 307200, 3840, 7200);
        var data = new FriendlyByteBuf(Unpooled.buffer());
        try {
            for (var phase : Phase.values()) {
                var view = new StarfallView(new BlockPos(-1024, 248, 3000), Long.MIN_VALUE, Long.MAX_VALUE,
                        3_000_000_000L, false, true, true, true, Integer.MAX_VALUE, 6, 42, 5, 3, phase, 4560,
                        100, 7200, Notice.IMPACT, Notice.COMPUTE, chart, research, loot, phase == Phase.IDLE ? null : plan,
                        receipt, Notice.BUSY, phase == Phase.IDLE ? List.of(3, 12, 496) : List.of());
                var packet = new StarfallNetwork.Snapshot(view);
                data.clear();
                packet.encode(data);
                assertTrue(data.readableBytes() < 512);
                assertEquals(packet, new StarfallNetwork.Snapshot(data));
                assertFalse(data.isReadable());
            }
        } finally {
            data.release();
        }
    }

    @Test
    void orderContainsOnlyIntentAndRejectsInvalidBoundsBeforeAllocating() {
        var data = new FriendlyByteBuf(Unpooled.buffer());
        try {
            for (var action : Action.values()) {
                var order = new StarfallOrder(action, 0, Program.CRACK, 0,
                        List.of(new Target(1, 0), new Target(8, 4), new Target(3, 3)));
                var packet = new StarfallNetwork.Request(-2, 3_200_300_600L, 1, order);
                data.clear();
                packet.encode(data);
                assertEquals(packet, new StarfallNetwork.Request(data));
                assertFalse(data.isReadable());
            }
            for (int size : new int[]{-1, 6, Integer.MAX_VALUE}) {
                data.clear();
                data.writeLong(7L);
                data.writeVarLong(1L);
                data.writeVarLong(2L);
                data.writeEnum(Action.FIRE);
                data.writeVarInt(0);
                data.writeEnum(Program.CRACK);
                data.writeVarInt(0);
                data.writeVarInt(size);
                assertThrows(DecoderException.class, () -> new StarfallNetwork.Request(data));
            }
            for (var target : List.of(new Target(9, 0), new Target(-1, 4), new Target(0, 5), new Target(0, -2))) {
                data.clear();
                var packet = new StarfallNetwork.Request(-2, 7, 1,
                        new StarfallOrder(Action.PREVIEW, 0, Program.CRACK, 0, List.of(target)));
                packet.encode(data);
                assertThrows(DecoderException.class, () -> new StarfallNetwork.Request(data));
            }
        } finally {
            data.release();
        }
    }
}
