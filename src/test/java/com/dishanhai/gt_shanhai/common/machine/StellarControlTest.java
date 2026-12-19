package com.dishanhai.gt_shanhai.common.machine;

import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StellarControlTest {
    @Test void planningPayloadIsBoundedAndCannotSendAnInventoryOrAnArbitraryTag() {
        for (String action : new String[]{"apply", "reset", "add", "remove", "strategy", "loop", "start", "stop", "clear", "dispatch"}) {
            var original = new CompoundTag();
            original.putString("Action", action);
            original.putString("Recipe", "gt_shanhai:asteria_mining/focused_platinum");
            original.putString("Policy", "target");
            original.putLong("Target", Long.MAX_VALUE);
            original.putLong("Max", Long.MAX_VALUE);
            original.putLong("Limit", Long.MAX_VALUE);
            original.putBoolean("Skip", true);
            original.putString("Strategy", "standard");
            original.putBoolean("Edit", true);
            var buf = new FriendlyByteBuf(Unpooled.buffer());
            try {
                StellarControl.encode(buf, original);
                int size = buf.readableBytes();
                var decoded = StellarControl.decode(buf);
                assertNotNull(decoded);
                assertEquals(action, decoded.getString("Action"));
                assertFalse(decoded.contains("Edit"));
                if ("apply".equals(action)) assertEquals(Long.MAX_VALUE, decoded.getLong("Target"));
                if ("dispatch".equals(action)) assertEquals(Long.MAX_VALUE, decoded.getLong("Limit"));
                if ("add".equals(action)) assertTrue(decoded.getBoolean("Skip"));
                for (int cut = 0; cut < size; cut++) {
                    assertNull(StellarControl.decode(new FriendlyByteBuf(buf.slice(0, cut))));
                }
                buf.readerIndex(0);
                buf.writeByte(1);
                assertNull(StellarControl.decode(buf));
            } finally { buf.release(); }
        }
    }

    @Test void unknownAndOversizePacketsFailClosed() {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeByte(255);
            assertNull(StellarControl.decode(buf));
            buf.clear().writeZero(2049);
            assertNull(StellarControl.decode(buf));
        } finally { buf.release(); }
    }
}
