package com.dishanhai.gt_shanhai.client.renderer;

import com.dishanhai.gt_shanhai.common.machine.StellarLoad;
import com.dishanhai.gt_shanhai.network.StellarLoadPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StellarLoadViewTest {
    @Test void fullRangeRemainsMonotonicAndTheWireSizeIsConstant() {
        float last = 0;
        for (long lanes = 1; lanes > 0; lanes <<= 1) {
            var mining = StellarLoad.mining(lanes, lanes, lanes);
            assertTrue(mining.parallel() > last && mining.parallel() <= 1f);
            last = mining.parallel();
            assertEquals(last, mining.delivery());
            assertEquals(last, mining.transfer());
            assertEquals(0, mining.generation());
            assertEquals(0, mining.computation());
            assertEquals(0, mining.synthesis());
            roundTrip(mining);
        }
        var maximum = StellarLoad.production(Long.MAX_VALUE, Long.MAX_VALUE, 1, Long.MAX_VALUE);
        assertEquals(1, maximum.transfer());
        assertEquals(1, maximum.generation());
        assertEquals(1, maximum.computation());
        assertEquals(1, maximum.synthesis());
        assertEquals(0, maximum.parallel());
        assertEquals(0, maximum.delivery());
        roundTrip(maximum);
        roundTrip(StellarLoad.NONE);
        assertThrows(IllegalArgumentException.class, () -> new StellarLoad(-1, 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new StellarLoad(0, 0, 256, 0));
    }

    private static void roundTrip(StellarLoad load) {
        var dimension = new ResourceLocation("minecraft:overworld");
        var packet = new StellarLoadPacket(dimension, new BlockPos(-881, -20, 540), load);
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            packet.encode(buf);
            assertEquals(1 + dimension.toString().length() + Long.BYTES + 4, buf.readableBytes());
            assertEquals(packet, new StellarLoadPacket(buf));
            assertFalse(buf.isReadable());
        } finally {
            buf.release();
        }
    }

    @Test void staleAndRewoundSamplesDisappear() {
        var sample = new StellarLoadView.Sample(100, StellarLoad.mining(1, 0, 0));
        assertFalse(sample.valid(99));
        assertTrue(sample.valid(100));
        assertTrue(sample.valid(100 + StellarLoad.PERIOD * 2));
        assertFalse(sample.valid(100 + StellarLoad.PERIOD * 3));
    }
}
