package com.dishanhai.gt_shanhai.client.renderer;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import static org.lwjgl.opengl.GL33C.*;

/** Borrow the caller's independent framebuffer bindings and 2D texture state. */
public final class RenderTargetBindings implements AutoCloseable {
    private int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
    private int draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
    private final int unit = glGetInteger(GL_ACTIVE_TEXTURE);
    private int texture = glGetInteger(GL_TEXTURE_BINDING_2D);
    private int zeroTexture = -1;

    /** TextureTarget and GUI blits operate on unit zero, not an incidental caller unit. */
    public void useUnitZero() {
        if (unit != GL_TEXTURE0) {
            RenderSystem.activeTexture(GL_TEXTURE0);
            zeroTexture = glGetInteger(GL_TEXTURE_BINDING_2D);
        }
    }

    /** Resize may recycle the old names. Do not restore those attachments as caller state. */
    public void retiring(RenderTarget target) {
        if (target == null) return;
        if (read == target.frameBufferId) read = 0;
        if (draw == target.frameBufferId) draw = 0;
        if (attachment(texture,target)) texture = 0;
        if (zeroTexture >= 0 && attachment(zeroTexture,target)) zeroTexture = 0;
    }

    private static boolean attachment(int id, RenderTarget target) {
        return id > 0 && (id == target.getColorTextureId() || id == target.getDepthTextureId());
    }

    /** After disposal of nested targets/textures, keep only still-live external bindings. */
    public void forgetDeleted() {
        if (read != 0 && !glIsFramebuffer(read)) read = 0;
        if (draw != 0 && !glIsFramebuffer(draw)) draw = 0;
        if (texture != 0 && !glIsTexture(texture)) texture = 0;
        if (zeroTexture > 0 && !glIsTexture(zeroTexture)) zeroTexture = 0;
    }

    public int readFramebuffer() { return read; }
    public int drawFramebuffer() { return draw; }

    public void restoreFramebuffers() {
        GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
        GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
    }

    @Override public void close() {
        restoreFramebuffers();
        if (zeroTexture >= 0) {
            RenderSystem.activeTexture(GL_TEXTURE0);
            RenderSystem.bindTexture(zeroTexture);
        }
        RenderSystem.activeTexture(unit);
        RenderSystem.bindTexture(texture);
    }
}
