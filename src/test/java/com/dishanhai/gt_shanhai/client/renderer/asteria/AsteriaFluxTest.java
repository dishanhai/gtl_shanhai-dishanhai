package com.dishanhai.gt_shanhai.client.renderer.asteria;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AsteriaFluxTest {
    @Test void bulkVerticesMatchBothForgeFormats() {
        for (boolean textured : new boolean[]{false, true}) {
            var format = textured ? DefaultVertexFormat.POSITION_COLOR_TEX : DefaultVertexFormat.POSITION_COLOR;
            var bytes = ByteBuffer.allocate(4 * format.getVertexSize()).order(ByteOrder.nativeOrder());
            for (float alpha : new float[]{0, .5f, 1, 1.4f}) {
                AsteriaFlux.putVertex(bytes, 1.25f, -3, 5, 0x95a7ff, alpha, -1, 4, textured);
            }
            assertEquals(bytes.capacity(), bytes.position());
            bytes.flip();
            for (int alpha : new int[]{0, 127, 255, 255}) {
                assertEquals(1.25f, bytes.getFloat());
                assertEquals(-3f, bytes.getFloat());
                assertEquals(5f, bytes.getFloat());
                assertEquals(0x95, Byte.toUnsignedInt(bytes.get()));
                assertEquals(0xa7, Byte.toUnsignedInt(bytes.get()));
                assertEquals(255, Byte.toUnsignedInt(bytes.get()));
                assertEquals(alpha, Byte.toUnsignedInt(bytes.get()));
                if (textured) {
                    assertEquals(-1f, bytes.getFloat());
                    assertEquals(4f, bytes.getFloat());
                }
            }
            assertEquals(0, bytes.remaining());
        }
    }
}
