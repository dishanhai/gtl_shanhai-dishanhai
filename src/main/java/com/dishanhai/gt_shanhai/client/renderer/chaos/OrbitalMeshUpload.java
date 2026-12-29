// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexBuffer;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Transfer a finished CPU mesh to a new GPU buffer. Only a completed, unbound buffer escapes. */
final class OrbitalMeshUpload {
    private OrbitalMeshUpload() {}

    static VertexBuffer upload(BufferBuilder.RenderedBuffer data) {
        return submit(() -> new VertexBuffer(VertexBuffer.Usage.STATIC), VertexBuffer::bind,
                buffer -> buffer.upload(data), data::release, VertexBuffer::unbind, VertexBuffer::close);
    }

    static <B> B submit(Supplier<B> create, Consumer<B> bind, Consumer<B> upload,
                        Runnable releaseData, Runnable unbind, Consumer<B> close) {
        B buffer = null;
        boolean consumed = false;
        boolean ready = false;
        try {
            buffer = create.get();
            try {
                bind.accept(buffer);
                consumed = true; // VertexBuffer.upload releases its argument even on failure.
                upload.accept(buffer);
            } finally {
                unbind.run();
            }
            ready = true;
            return buffer;
        } finally {
            try {
                if (!consumed) releaseData.run();
            } finally {
                if (!ready && buffer != null) close.accept(buffer);
            }
        }
    }
}
