package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.client.renderer.RenderTargetBindings;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import static org.lwjgl.opengl.GL30.*;

/** Preview-owned attachments: no world cache is resized or destroyed when opening a small GUI. */
final class OrbitalTerminalTargets implements AutoCloseable {
    final OrbitalPocketTarget pocket = new OrbitalPocketTarget();
    final OrbitalVolumeTarget volume = new OrbitalVolumeTarget();
    private TextureTarget scene;

    boolean capture(RenderTarget source, OrbitalUniverse.ScreenRegion r, ShaderInstance primary, ShaderInstance... shaders) {
        int draw=glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        if(draw!=source.frameBufferId || source.getDepthTextureId()<=0 || glGetInteger(GL_SAMPLES)>1 || glIsEnabled(GL_SCISSOR_TEST))return false;
        int w=source.viewWidth,h=source.viewHeight;
        try (var bindings = new RenderTargetBindings()) {
            if(scene==null)scene=new TextureTarget(w,h,true,Minecraft.ON_OSX);
            else if(scene.width!=w||scene.height!=h) {
                bindings.retiring(scene);
                scene.resize(w,h,Minecraft.ON_OSX);
            }
            glBindFramebuffer(GL_READ_FRAMEBUFFER,source.frameBufferId);glBindFramebuffer(GL_DRAW_FRAMEBUFFER,scene.frameBufferId);
            if(glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE)return false;
            glBlitFramebuffer(r.left(),r.bottom(),r.right(),r.top(),r.left(),r.bottom(),r.right(),r.top(),GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT,GL_NEAREST);
            primary.setSampler("SceneColor",scene.getColorTextureId());
            bind(primary,w,h);for(var shader:shaders)if(shader!=null)bind(shader,w,h);return true;
        }
    }
    private void bind(ShaderInstance s,int w,int h){
        s.setSampler("SceneDepth",scene.getDepthTextureId());s.safeGetUniform("CopyRect").set(0f,0f,(float)w,(float)h);
        s.safeGetUniform("CopyUv").set(1f,1f);
    }
    public void close(){pocket.close();volume.close();if(scene!=null){scene.destroyBuffers();scene=null;}}
}
