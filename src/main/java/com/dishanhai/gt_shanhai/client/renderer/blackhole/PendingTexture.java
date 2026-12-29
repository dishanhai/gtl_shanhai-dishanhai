package com.dishanhai.gt_shanhai.client.renderer.blackhole;

import java.util.function.IntConsumer;

/** A texture remains local until its storage and attachments are valid. */
final class PendingTexture implements AutoCloseable {
    private final IntConsumer delete;
    private int id;

    PendingTexture(int id, IntConsumer delete) {
        if (id == 0) throw new IllegalStateException("No texture name allocated");
        this.id = id;
        this.delete = delete;
    }

    int id() {
        return id;
    }

    int commit() {
        int result = id;
        id = 0;
        return result;
    }

    @Override
    public void close() {
        if (id != 0) delete.accept(commit());
    }
}
