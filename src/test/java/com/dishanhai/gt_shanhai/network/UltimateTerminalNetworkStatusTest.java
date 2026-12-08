package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.network.UltimateTerminalNetworkStatus.Access;
import com.dishanhai.gt_shanhai.network.UltimateTerminalNetworkStatus.Reply;
import com.dishanhai.gt_shanhai.network.UltimateTerminalNetworkStatus.Request;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UltimateTerminalNetworkStatusTest {
    @Test void requestRetainsHandAndSequence() {
        var request = new Request(InteractionHand.OFF_HAND, 4_000_000_000L);
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            request.encode(buffer);
            assertEquals(request, new Request(buffer));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test void repliesPreserveBindingAvailabilityAndIndependentFlags() {
        var position = GlobalPos.of(Level.NETHER, new BlockPos(-1234, 64, 9876));
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            for (Access access : Access.values()) {
                var reply = new Reply(17L, access == Access.UNBOUND ? null : position, access, false, true);
                reply.encode(buffer);
                assertEquals(reply, new Reply(buffer));
                assertEquals(0, buffer.readableBytes());
            }
        } finally {
            buffer.release();
        }
    }
}
