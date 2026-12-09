package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.shaders.ProgramManager;
import net.minecraft.client.renderer.ShaderInstance;
import static org.lwjgl.opengl.GL33C.*;

/** One boundary per terminal HUD pass, not per symbol. RenderType clear states reset to
 * Minecraft defaults; they do not restore a shader pack's incoming blend and bindings. */
final class TerminalHudState implements AutoCloseable {
    private final boolean blend=glIsEnabled(GL_BLEND),depth=glIsEnabled(GL_DEPTH_TEST),
            write=glGetBoolean(GL_DEPTH_WRITEMASK),cull=glIsEnabled(GL_CULL_FACE);
    private final int src=glGetInteger(GL_BLEND_SRC_RGB),dst=glGetInteger(GL_BLEND_DST_RGB),
            srcA=glGetInteger(GL_BLEND_SRC_ALPHA),dstA=glGetInteger(GL_BLEND_DST_ALPHA),
            depthFunc=glGetInteger(GL_DEPTH_FUNC),active=glGetInteger(GL_ACTIVE_TEXTURE),
            activeBinding=glGetInteger(GL_TEXTURE_BINDING_2D),program=glGetInteger(GL_CURRENT_PROGRAM);
    private final ShaderInstance shader=RenderSystem.getShader();
    private final int shader0=RenderSystem.getShaderTexture(0),shader1=RenderSystem.getShaderTexture(1),binding0,binding1,binding2;
    private final float red,green,blue,alpha;
    TerminalHudState(){
        float[] color=RenderSystem.getShaderColor();red=color[0];green=color[1];blue=color[2];alpha=color[3];
        if(active==GL_TEXTURE0)binding0=activeBinding;
        else {RenderSystem.activeTexture(GL_TEXTURE0);binding0=glGetInteger(GL_TEXTURE_BINDING_2D);}
        if(active==GL_TEXTURE1)binding1=activeBinding;
        else {RenderSystem.activeTexture(GL_TEXTURE1);binding1=glGetInteger(GL_TEXTURE_BINDING_2D);}
        if(active==GL_TEXTURE2)binding2=activeBinding;
        else {RenderSystem.activeTexture(GL_TEXTURE2);binding2=glGetInteger(GL_TEXTURE_BINDING_2D);}
        RenderSystem.activeTexture(active);
    }
    @Override public void close(){
        RenderSystem.blendFuncSeparate(src,dst,srcA,dstA);
        if(blend)RenderSystem.enableBlend();else RenderSystem.disableBlend();
        if(depth)RenderSystem.enableDepthTest();else RenderSystem.disableDepthTest();
        RenderSystem.depthMask(write);RenderSystem.depthFunc(depthFunc);
        if(cull)RenderSystem.enableCull();else RenderSystem.disableCull();
        RenderSystem.setShader(()->shader);RenderSystem.setShaderColor(red,green,blue,alpha);
        RenderSystem.setShaderTexture(0,shader0);RenderSystem.setShaderTexture(1,shader1);
        RenderSystem.activeTexture(GL_TEXTURE0);RenderSystem.bindTexture(binding0);
        RenderSystem.activeTexture(GL_TEXTURE1);RenderSystem.bindTexture(binding1);
        RenderSystem.activeTexture(GL_TEXTURE2);RenderSystem.bindTexture(binding2);
        RenderSystem.activeTexture(active);
        if(active!=GL_TEXTURE0&&active!=GL_TEXTURE1&&active!=GL_TEXTURE2)RenderSystem.bindTexture(activeBinding);
        ProgramManager.glUseProgram(program);
    }
}
