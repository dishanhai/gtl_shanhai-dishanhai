package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.mojang.blaze3d.platform.GlStateManager;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL14.GL_DEPTH_COMPONENT16;
import static org.lwjgl.opengl.GL14.GL_DEPTH_COMPONENT24;
import static org.lwjgl.opengl.GL14.GL_DEPTH_COMPONENT32;
import static org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER;
import static org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER_BINDING;
import static org.lwjgl.opengl.GL30.*;

/** Copy only the pixels touched by the volume, including depth resolved from the terminal MSAA target. */
public final class CoronaDepth {
    private static int framebuffer, texture, width, height, format;

    private CoronaDepth() {}

    static boolean available() {
        return attachment(glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING)) != GL_NONE;
    }

    private static int attachment(int draw) {
        int attachment = draw == 0 ? GL_DEPTH : GL_DEPTH_ATTACHMENT;
        return glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER, attachment,
                GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE) == GL_NONE ? GL_NONE : attachment;
    }

    /** Depth blits require identical attachment formats, including the packed stencil component. */
    public static int depthFormat(int draw) {
        int attachment = attachment(draw);
        if (attachment == GL_NONE) return 0;
        int bits = glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER, attachment, GL_FRAMEBUFFER_ATTACHMENT_DEPTH_SIZE);
        if (bits == 0) return 0;
        boolean stencil = glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER, attachment,
                GL_FRAMEBUFFER_ATTACHMENT_STENCIL_SIZE) > 0;
        int component = glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER, attachment,
                GL_FRAMEBUFFER_ATTACHMENT_COMPONENT_TYPE);
        return stencil ? (component == GL_FLOAT ? GL_DEPTH32F_STENCIL8 : GL_DEPTH24_STENCIL8)
                : component == GL_FLOAT ? GL_DEPTH_COMPONENT32F
                : bits <= 16 ? GL_DEPTH_COMPONENT16 : bits <= 24 ? GL_DEPTH_COMPONENT24 : GL_DEPTH_COMPONENT32;
    }

    static int copy(int left, int bottom, int right, int top) {
        int draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int required = depthFormat(draw);
        if (required == 0) return 0;
        int copyWidth = right - left, copyHeight = top - bottom;
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        boolean scissor = glIsEnabled(GL_SCISSOR_TEST);
        try {
            if (required != format || width < copyWidth || height < copyHeight) {
                resize(required, Math.max(width, (copyWidth + 63) & ~63), Math.max(height, (copyHeight + 63) & ~63));
            }
            if (texture == 0) return 0;
            if (scissor) glDisable(GL_SCISSOR_TEST);
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, draw);
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, framebuffer);
            glBlitFramebuffer(left, bottom, right, top, 0, 0, copyWidth, copyHeight, GL_DEPTH_BUFFER_BIT, GL_NEAREST);
            return texture;
        } finally {
            if (scissor) glEnable(GL_SCISSOR_TEST);
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
        }
    }

    private static void resize(int required, int w, int h) {
        int previous = glGetInteger(GL_TEXTURE_BINDING_2D);
        int unpack = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        if (framebuffer == 0) framebuffer = glGenFramebuffers();
        if (texture == 0) texture = GlStateManager._genTexture();
        try {
            if (unpack != 0) glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
            GlStateManager._bindTexture(texture);
            boolean stencil = required == GL_DEPTH24_STENCIL8 || required == GL_DEPTH32F_STENCIL8;
            int dataType = required == GL_DEPTH32F_STENCIL8 ? GL_FLOAT_32_UNSIGNED_INT_24_8_REV
                    : stencil ? GL_UNSIGNED_INT_24_8 : required == GL_DEPTH_COMPONENT32F ? GL_FLOAT : GL_UNSIGNED_INT;
            glTexImage2D(GL_TEXTURE_2D, 0, required, w, h, 0,
                    stencil ? GL_DEPTH_STENCIL : GL_DEPTH_COMPONENT, dataType, 0L);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            GlStateManager._glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_STENCIL_ATTACHMENT, GL_TEXTURE_2D, 0, 0);
            glFramebufferTexture2D(GL_FRAMEBUFFER, stencil ? GL_DEPTH_STENCIL_ATTACHMENT : GL_DEPTH_ATTACHMENT,
                    GL_TEXTURE_2D, texture, 0);
            glDrawBuffer(GL_NONE);
            glReadBuffer(GL_NONE);
            if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
                release();
                return;
            }
            format = required;
            width = w;
            height = h;
        } finally {
            GlStateManager._bindTexture(previous);
            if (unpack != 0) glBindBuffer(GL_PIXEL_UNPACK_BUFFER, unpack);
        }
    }

    static void release() {
        if (texture != 0) GlStateManager._deleteTexture(texture);
        if (framebuffer != 0) glDeleteFramebuffers(framebuffer);
        texture = framebuffer = width = height = format = 0;
    }
}
