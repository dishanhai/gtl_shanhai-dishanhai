package com.dishanhai.gt_shanhai.client.renderer;

import static org.lwjgl.opengl.GL32C.*;

/** A tightly packed CPU image upload in a context shared with the atlas and font renderers. */
public final class TextureUnpack2D implements AutoCloseable {
    private static final int[] PARAMETERS = {GL_UNPACK_ALIGNMENT, GL_UNPACK_ROW_LENGTH, GL_UNPACK_SKIP_ROWS,
            GL_UNPACK_SKIP_PIXELS, GL_UNPACK_SWAP_BYTES};
    private final int[] previous = new int[PARAMETERS.length];
    private final int buffer = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);

    public TextureUnpack2D() {
        if (buffer != 0) glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
        for (int i = 0; i < PARAMETERS.length; i++) {
            previous[i] = glGetInteger(PARAMETERS[i]);
            glPixelStorei(PARAMETERS[i], i == 0 ? 1 : 0);
        }
    }

    @Override public void close() {
        for (int i = 0; i < PARAMETERS.length; i++) glPixelStorei(PARAMETERS[i], previous[i]);
        if (buffer != 0) glBindBuffer(GL_PIXEL_UNPACK_BUFFER, buffer);
    }
}
