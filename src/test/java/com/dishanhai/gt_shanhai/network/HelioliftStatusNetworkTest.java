package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftObservationTest;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.*;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraftforge.network.NetworkDirection;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;
import java.util.Map;

import static com.dishanhai.gt_shanhai.network.HelioliftStatusCodec.*;
import static com.dishanhai.gt_shanhai.network.HelioliftStatusNetwork.*;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftStatusNetworkTest {
    private static final Query QUERY_ID = new Query(9007199254740993L, Long.MAX_VALUE, new BlockPos(-37,-16,249));
    @BeforeAll static void init() { SharedConstants.tryDetectVersion(); }

    @Test void optionalLoginRequiresAnExactPeerToDecode() {
        assertFalse(negotiated(null));
        assertFalse(negotiated(Map.of()));
        assertTrue(negotiated(Map.of(ID, "1")));
        for (String version : List.of("1","ABSENT","2","","0","01","1.0","1 ")) {
            assertTrue(acceptLogin(version));
            assertEquals(version.equals("1"), negotiated(Map.of(ID,version)));
        }
        var q = encode(QUERY_ID);
        var s = encode(new HelioliftStatus(QUERY_ID,View.RESTRICTED,null));
        for (boolean match : List.of(true,false)) for (var sending : PacketFlow.values())
            for (var direction : NetworkDirection.values()) {
                assertEquals(match && direction == NetworkDirection.PLAY_TO_SERVER && sending == PacketFlow.CLIENTBOUND,
                        allowed(match, sending, direction, q));
                assertEquals(match && direction == NetworkDirection.PLAY_TO_CLIENT && sending == PacketFlow.SERVERBOUND,
                        allowed(match, sending, direction, s));
            }
        assertEquals(0, q.readerIndex());
        assertEquals(0, s.readerIndex());
        assertEquals(QUERY_ID, decodeQuery(q));
        q.release(); s.release();
    }

    @Test void limitSurvivesViewChangeAndTickOverflowButNotReconnect() {
        var gate = new Gate();
        assertTrue(gate.admit(Integer.MAX_VALUE-5));
        assertFalse(gate.admit(Integer.MAX_VALUE-5));
        assertFalse(gate.admit(Integer.MIN_VALUE+3));
        assertTrue(gate.admit(Integer.MIN_VALUE+4));
        assertTrue(new Gate().admit(Integer.MIN_VALUE+4));
    }

    @ParameterizedTest @EnumSource(Tier.class)
    void roundtripFullStockAndPendingQuote(Tier tier) {
        for (boolean building : List.of(true,false)) {
            var original = HelioliftObservationTest.example(tier,building);
            var data = encode(original);
            assertTrue(data.readableBytes() <= MAX_BYTES);
            assertEquals(original,decodeStatus(data));
            assertFalse(data.isReadable());
            data.release();
        }
    }

    @Test void minimumRejectionsContainNoPrivateBytes() {
        var original = HelioliftObservationTest.example(Tier.O,false);
        for (var state : List.of(View.RESTRICTED,View.UNAVAILABLE,View.QUARANTINED)) {
            assertThrows(IllegalArgumentException.class, () -> new HelioliftStatus(QUERY_ID,state,original.detail()));
            var refusal = new HelioliftStatus(QUERY_ID,state,null);
            var data = encode(refusal);
            assertEquals(QUERY_BYTES + 2 + state.name().length(),data.readableBytes());
            assertEquals(refusal,decodeStatus(data));
            data.release();
        }
        assertThrows(IllegalArgumentException.class, () -> new HelioliftStatus(QUERY_ID, View.FRESH, null));
        assertThrows(IllegalArgumentException.class, () -> new HelioliftStatus(QUERY_ID, View.FRESH, original.detail()));
    }

    @Test void malformedFramesAreRejectedWhole() {
        var query = encode(QUERY_ID);
        assertFalse(header(null,QUERY));
        query.setByte(0,2);
        assertFalse(header(query,QUERY));
        query.setByte(0,1).setByte(1,STATUS);
        assertFalse(header(query,QUERY));
        query.setByte(1,QUERY).setLong(2,-1);
        assertThrows(IllegalArgumentException.class, () -> decodeQuery(query));
        query.release();
        var oversized = new FriendlyByteBuf(Unpooled.buffer(MAX_BYTES+1));
        oversized.writeByte(1).writeByte(STATUS).writeZero(MAX_BYTES-1);
        assertFalse(header(oversized,STATUS));
        oversized.release();

        var packet = encode(HelioliftObservationTest.example(Tier.O,true));
        int size = packet.readableBytes();
        for (int length=0; length<size; length+=13) {
            var partial = new FriendlyByteBuf(packet.slice(0,length));
            assertThrows(RuntimeException.class, () -> decodeStatus(partial));
        }
        packet.writeByte(0);
        assertThrows(RuntimeException.class, () -> decodeStatus(packet));
        packet.setIndex(0,size);
        packet.setShort(QUERY_BYTES,65535);
        assertThrows(RuntimeException.class, () -> decodeStatus(packet));
        packet.release();
    }

    @Test void invalidVersionPositionAndFrameCannotRefresh() {
        var original = HelioliftObservationTest.example(Tier.AB,false);
        var wire = encode(original);
        int header = QUERY_BYTES + 2 + "FRESH".length();
        wire.setLong(header+16,0);
        assertThrows(IllegalArgumentException.class,()->decodeStatus(wire));
        wire.readerIndex(0);
        wire.setLong(header+16,1).setByte(QUERY_BYTES+2,'X');
        assertThrows(IllegalArgumentException.class,()->decodeStatus(wire));
        wire.release();
        assertThrows(IllegalArgumentException.class,()->new Query(0,1,BlockPos.ZERO));
        assertThrows(IllegalArgumentException.class,()->new Query(1,1,new BlockPos(30000001,0,0)));
    }
}
