package com.dishanhai.gt_shanhai.client.renderer.machine;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.ShaderInstance;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL13.GL_ACTIVE_TEXTURE;
import static org.lwjgl.opengl.GL13.GL_TEXTURE0;
import static org.lwjgl.opengl.GL14.*;
import static org.lwjgl.opengl.GL15.GL_ARRAY_BUFFER;
import static org.lwjgl.opengl.GL15.GL_ARRAY_BUFFER_BINDING;
import static org.lwjgl.opengl.GL20.GL_CURRENT_PROGRAM;
import static org.lwjgl.opengl.GL20.GL_BLEND_EQUATION_ALPHA;
import static org.lwjgl.opengl.GL20.GL_BLEND_EQUATION_RGB;
import static org.lwjgl.opengl.GL20.glBlendEquationSeparate;
import static org.lwjgl.opengl.GL30.GL_VERTEX_ARRAY_BINDING;

/** One scope per visible ring assembly, not per orbit, block, or planet. */
public final class OrbitMeshState implements AutoCloseable {
    private final boolean depth = glIsEnabled(GL_DEPTH_TEST), blend = glIsEnabled(GL_BLEND);
    private final boolean cull = glIsEnabled(GL_CULL_FACE), write = glGetBoolean(GL_DEPTH_WRITEMASK);
    private final int depthFunc = glGetInteger(GL_DEPTH_FUNC);
    private final int src = glGetInteger(GL_BLEND_SRC_RGB), dst = glGetInteger(GL_BLEND_DST_RGB);
    private final int srcAlpha = glGetInteger(GL_BLEND_SRC_ALPHA), dstAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
    private final int equation = glGetInteger(GL_BLEND_EQUATION_RGB), equationAlpha = glGetInteger(GL_BLEND_EQUATION_ALPHA);
    private final int vao = glGetInteger(GL_VERTEX_ARRAY_BINDING), vbo = glGetInteger(GL_ARRAY_BUFFER_BINDING);
    private final ShaderInstance shader = RenderSystem.getShader();
    private final int program = glGetInteger(GL_CURRENT_PROGRAM);
    private final int active = glGetInteger(GL_ACTIVE_TEXTURE);
    private final int atlas = RenderSystem.getShaderTexture(0), overlay = RenderSystem.getShaderTexture(1),
            light = RenderSystem.getShaderTexture(2);
    private final int boundAtlas, boundOverlay, boundLight;

    public OrbitMeshState() {
        this(true);
    }

    OrbitMeshState(boolean usesOverlayUnit) {
        // Shader slots are not necessarily the GL bindings; the solid pass touches both.
        RenderSystem.activeTexture(GL_TEXTURE0);
        boundAtlas = glGetInteger(GL_TEXTURE_BINDING_2D);
        if (usesOverlayUnit) {
            // ShaderInstance.clear() also unbinds unit 1 when drawing a three-map material.
            RenderSystem.activeTexture(GL_TEXTURE0 + 1);
            boundOverlay = glGetInteger(GL_TEXTURE_BINDING_2D);
        } else {
            boundOverlay = -1;
        }
        RenderSystem.activeTexture(GL_TEXTURE0 + 2);
        boundLight = glGetInteger(GL_TEXTURE_BINDING_2D);
        RenderSystem.activeTexture(active);
    }

    @Override public void close() {
        RenderSystem.setShader(() -> shader);
        GlStateManager._glUseProgram(program);
        RenderSystem.setShaderTexture(0, atlas);
        RenderSystem.setShaderTexture(1, overlay);
        RenderSystem.setShaderTexture(2, light);
        RenderSystem.activeTexture(GL_TEXTURE0);
        GlStateManager._bindTexture(boundAtlas);
        if (boundOverlay != -1) {
            RenderSystem.activeTexture(GL_TEXTURE0 + 1);
            GlStateManager._bindTexture(boundOverlay);
        }
        RenderSystem.activeTexture(GL_TEXTURE0 + 2);
        GlStateManager._bindTexture(boundLight);
        RenderSystem.activeTexture(active);
        GlStateManager._glBindVertexArray(vao);
        GlStateManager._glBindBuffer(GL_ARRAY_BUFFER, vbo);
        RenderSystem.depthMask(write);
        RenderSystem.depthFunc(depthFunc);
        if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
        if (cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
        RenderSystem.blendFuncSeparate(src, dst, srcAlpha, dstAlpha);
        glBlendEquationSeparate(equation, equationAlpha);
        if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
    }
}
