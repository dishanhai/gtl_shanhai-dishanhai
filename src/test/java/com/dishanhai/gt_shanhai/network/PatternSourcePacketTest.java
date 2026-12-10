package com.dishanhai.gt_shanhai.network;

import io.netty.handler.codec.DecoderException;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PatternSourcePacketTest {
    @Test
    void requestRoundTripsTheCorrelationFields() {
        var wire = new FriendlyByteBuf(Unpooled.buffer());
        try {
            long requestId = (long) Integer.MAX_VALUE + 24;
            wire.writeVarLong(requestId).writeVarInt(17).writeVarInt(62).writeVarInt(0);
            PatternSourceRequestPacket packet = PatternSourceRequestPacket.decode(wire);
            assertEquals(0, wire.readableBytes());
            wire.clear();
            PatternSourceRequestPacket.encode(packet, wire);
            assertHeader(wire, requestId, 17, 62);
        } finally {
            wire.release();
        }
    }

    @Test
    void emptyServerReplyStillIdentifiesItsRequest() {
        var wire = new FriendlyByteBuf(Unpooled.buffer());
        try {
            PatternSourceResponsePacket response = new PatternSourceResponsePacket(76, 19, 32,
                    List.of(), List.of(), List.of());
            PatternSourceResponsePacket.encode(response, wire);
            PatternSourceResponsePacket decoded = PatternSourceResponsePacket.decode(wire);
            assertEquals(0, wire.readableBytes());
            wire.clear();
            PatternSourceResponsePacket.encode(decoded, wire);
            assertHeader(wire, 76, 19, 32);
        } finally {
            wire.release();
        }
    }

    @Test
    void bothDecodersBoundTheEntryCountAfterTheHeader() {
        var wire = new FriendlyByteBuf(Unpooled.buffer());
        try {
            wire.writeVarLong(1).writeVarInt(2).writeVarInt(3).writeVarInt(PatternSourceRequestPacket.MAX_ENTRIES + 1);
            assertThrows(DecoderException.class, () -> PatternSourceRequestPacket.decode(wire));
            wire.readerIndex(0);
            assertThrows(DecoderException.class, () -> PatternSourceResponsePacket.decode(wire));
        } finally {
            wire.release();
        }
    }

    private static void assertHeader(FriendlyByteBuf wire, long id, int menu, int cpu) {
        assertEquals(id, wire.readVarLong());
        assertEquals(menu, wire.readVarInt());
        assertEquals(cpu, wire.readVarInt());
        assertEquals(0, wire.readVarInt());
        assertEquals(0, wire.readableBytes());
    }
}
