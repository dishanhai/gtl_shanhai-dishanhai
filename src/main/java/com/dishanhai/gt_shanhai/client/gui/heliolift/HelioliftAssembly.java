package com.dishanhai.gt_shanhai.client.gui.heliolift;

import org.lwjgl.system.MemoryUtil;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.zip.GZIPInputStream;

import static org.lwjgl.opengl.GL32C.*;

/** The finished red-light study. Positions and per-wedge material coordinates stay in stellar radii. */
final class HelioliftAssembly implements AutoCloseable {
    enum Layer {
        RIG(184880, 999936, 3, 4),
        SHIELD(230448, 894264, 3, 4),
        SUN(24897, 146304, 3),
        CORONA(4617, 26400, 3),
        STARS(114000, 0, 3, 3),
        STREAMS(73862, 216840, 3, 3, 4, 4),
        MOTES(1200, 0, 3, 4, 1),
        BEACONS(716, 0, 3, 4);

        final int vertices, elements, stride;
        final int[] widths;

        Layer(int vertices, int elements, int... widths) {
            this.vertices = vertices;
            this.elements = elements;
            this.widths = widths;
            this.stride = java.util.Arrays.stream(widths).sum();
        }
    }

    @FunctionalInterface
    interface Sink {
        void upload(Layer layer, ByteBuffer vertices, ByteBuffer indices);
    }

    private static final Layer[] LAYERS = Layer.values();
    private final int[] arrays = new int[LAYERS.length], buffers = new int[LAYERS.length * 2];
    private final int[] first = new int[8], count = new int[8];

    static void read(InputStream raw, Sink sink) throws IOException {
        try (var input = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw, 65536), 65536))) {
            if (input.readInt() != 0x484c5231) throw new IOException("Bad HLR1 magic");
            // All allocation sizes come from the authored layout, never the resource pack.
            int bytes = 0;
            for (var layer : LAYERS) bytes = Math.max(bytes, (layer.vertices * layer.stride + layer.elements) * 4);
            var block = MemoryUtil.memAlloc(bytes).order(ByteOrder.LITTLE_ENDIAN);
            byte[] chunk = new byte[65536];
            try {
                for (var layer : LAYERS) {
                    if (Integer.reverseBytes(input.readInt()) != layer.vertices ||
                            Integer.reverseBytes(input.readInt()) != layer.stride ||
                            Integer.reverseBytes(input.readInt()) != layer.elements) {
                        throw new IOException("Invalid HLR1 layout for " + layer);
                    }
                    int length = layer.vertices * layer.stride * 4;
                    block.clear().limit(length + layer.elements * 4);
                    while (block.hasRemaining()) {
                        int n = Math.min(chunk.length, block.remaining());
                        input.readFully(chunk, 0, n);
                        block.put(chunk, 0, n);
                    }
                    block.flip();
                    for (int offset = 0; offset < length; offset += 4) {
                        if (!Float.isFinite(block.getFloat(offset))) throw new IOException("Invalid vertex in " + layer);
                    }
                    for (int offset = length; offset < block.limit(); offset += 4) {
                        if (Integer.compareUnsigned(block.getInt(offset), layer.vertices) >= 0)
                            throw new IOException("Index out of range in " + layer);
                    }
                    int tag = switch (layer) {
                        case STREAMS -> 10;
                        case BEACONS, MOTES -> 3;
                        default -> -1;
                    };
                    if (tag >= 0) {
                        for (int pos = tag * 4; pos < length; pos += layer.stride * 4) {
                            float channel = block.getFloat(pos);
                            if (channel < -1 || channel > 7 || channel != (int) channel)
                                throw new IOException("Invalid optical channel in " + layer);
                        }
                    }
                    sink.upload(layer, block.slice(0, length).order(ByteOrder.LITTLE_ENDIAN),
                            block.slice(length, layer.elements * 4).order(ByteOrder.LITTLE_ENDIAN));
                }
                if (input.read() != -1) throw new IOException("Trailing HLR1 data");
            } finally {
                MemoryUtil.memFree(block);
            }
        }
    }

    void load(InputStream input) throws IOException {
        read(input, (layer, vertices, elements) -> {
            if (layer == Layer.STREAMS) locateCores(vertices, elements);
            int n = layer.ordinal();
            glBindVertexArray(arrays[n] = glGenVertexArrays());
            glBindBuffer(GL_ARRAY_BUFFER, buffers[2 * n] = glGenBuffers());
            glBufferData(GL_ARRAY_BUFFER, vertices, GL_STATIC_DRAW);
            int offset = 0;
            for (int i = 0; i < layer.widths.length; i++) {
                glEnableVertexAttribArray(i);
                glVertexAttribPointer(i, layer.widths[i], GL_FLOAT, false, layer.stride * 4, offset * 4L);
                offset += layer.widths[i];
            }
            if (layer.elements > 0) {
                glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, buffers[2 * n + 1] = glGenBuffers());
                glBufferData(GL_ELEMENT_ARRAY_BUFFER, elements, GL_STATIC_DRAW);
            }
        });
    }

    /** Locate the indexed beam cores, excluding the wider bloom and the independent magnetic arches. */
    private void locateCores(ByteBuffer vertices, ByteBuffer elements) {
        java.util.Arrays.fill(count, 0);
        for (int i = 0; i < Layer.STREAMS.elements; i++) {
            int base = elements.getInt(4 * i) * Layer.STREAMS.stride;
            int channel = (int) vertices.getFloat(4 * (base + 10));
            if (channel < 0 || vertices.getFloat(4 * (base + 9)) != 1f) continue;
            if (count[channel] == 0) first[channel] = i;
            if (first[channel] + count[channel] != i)
                throw new IllegalArgumentException("Non-contiguous HLR1 beam core " + channel);
            count[channel]++;
        }
        for (int i = 0; i < count.length; i++) {
            if (first[i] % 3 != 0 || count[i] == 0 || count[i] % 3 != 0)
                throw new IllegalArgumentException("Invalid HLR1 beam core " + i);
        }
    }

    void drawCore(int outlet) {
        glBindVertexArray(arrays[Layer.STREAMS.ordinal()]);
        glDrawElements(GL_TRIANGLES, count[outlet], GL_UNSIGNED_INT, first[outlet] * 4L);
    }

    void draw(Layer layer) {
        glBindVertexArray(arrays[layer.ordinal()]);
        if (layer.elements > 0) glDrawElements(GL_TRIANGLES, layer.elements, GL_UNSIGNED_INT, 0L);
        else glDrawArrays(GL_POINTS, 0, layer.vertices);
    }

    @Override public void close() {
        glDeleteVertexArrays(arrays);
        glDeleteBuffers(buffers);
        java.util.Arrays.fill(arrays, 0);
        java.util.Arrays.fill(buffers, 0);
    }
}
