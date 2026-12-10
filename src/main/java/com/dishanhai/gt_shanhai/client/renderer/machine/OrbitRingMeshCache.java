package com.dishanhai.gt_shanhai.client.renderer.machine;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;

import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** Render-thread-only ownership of model/atlas-dependent orbit meshes. */
final class OrbitRingMeshCache {
    private static final long RETRY_NANOS = 2_000_000_000L;
    private VertexBuffer[] buffers;
    private boolean failed;
    private long lastFailure;

    VertexBuffer[] get(String name, Supplier<String[][][]> patterns, Function<String[][], VertexBuffer> build) {
        if (buffers != null) return buffers;
        if (failed && System.nanoTime() - lastFailure < RETRY_NANOS) return null;
        VertexBuffer[] pending = null;
        try {
            String[][][] rings = patterns.get();
            pending = new VertexBuffer[rings.length];
            for (int i = 0; i < rings.length; i++) pending[i] = build.apply(rings[i]);
            buffers = pending;
            failed = false;
        } catch (RuntimeException error) {
            if (!failed) GTDishanhaiMod.LOGGER.warn("Could not build orbital meshes for {}", name, error);
            lastFailure = System.nanoTime();
            failed = true;
        } finally {
            if (pending != buffers) close(pending);
        }
        return buffers;
    }

    boolean isReady() { return buffers != null && buffers.length > 0; }

    void release() {
        close(buffers);
        buffers = null;
        failed = false;
    }

    private static void close(VertexBuffer[] pending) {
        if (pending == null) return;
        for (VertexBuffer buffer : pending) {
            if (buffer != null) buffer.close();
        }
    }

    static VertexBuffer upload(Consumer<BufferBuilder> draw) {
        BufferBuilder builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
        try {
            draw.accept(builder);
        } catch (RuntimeException | Error failure) {
            // Restore the shared builder even if a block model failed halfway through.
            try {
                builder.end().release();
            } catch (RuntimeException | Error cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }
        var mesh = builder.end();
        VertexBuffer buffer = null;
        boolean handedOff = false;
        try {
            buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
            buffer.bind();
            handedOff = true;
            buffer.upload(mesh); // The vanilla implementation releases the mesh, even if upload fails.
            return buffer;
        } catch (RuntimeException | Error failure) {
            if (!handedOff) mesh.release();
            if (buffer != null) buffer.close();
            throw failure;
        } finally {
            VertexBuffer.unbind();
        }
    }
}
