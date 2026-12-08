package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.client.renderer.TextureUnpack2D;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.system.MemoryUtil;

import static org.lwjgl.opengl.GL33C.*;

/** The three atlas rows contain fixed local-space material paths. Only the clock changes between frames. */
final class OrbitalGenesisRenderer implements AutoCloseable {
    private final OrbitalGenesisNetwork network;
    private int atlas;

    OrbitalGenesisRenderer(OrbitalGenesisNetwork network) { this.network=network; }

    void draw(ShaderInstance shader,OrbitalCelestialFrame f,float strength) {
        int count=network.spans.size()+network.nodes.size();
        if(count==0 || strength<=.001f) return;
        if(atlas==0) upload(count);
        try(var timer=StarLifterProfile.begin("Chaos.Celestial.GenesisNetwork",true)) {
            f.region().configure(f.target(),shader,f.localToClip(),f.clipToLocal());
            shader.setSampler("MaterialPaths",atlas);
            shader.safeGetUniform("Pixels").set(f.pixelsPerRadian());
            shader.safeGetUniform("PocketRadius").set(f.radius());
            shader.safeGetUniform("HasSceneDepth").set(f.sceneDepth()?1:0);
            if(!f.sceneDepth()) shader.setSampler("SceneDepth",0);
            float wave=f.quality().events()?OrbitalGenesisNetwork.waveDistance(f.seconds(),network.phase):-100;
            shader.safeGetUniform("GenesisState").set(f.seconds(),network.phase,wave,strength);
            shader.safeGetUniform("FineStreams").set(f.sampling().ultraVolume() || f.sampling().volumeDetail()==0?1:0);
            OrbitalUniverse.drawFieldInstances(shader,count);
            StarLifterProfile.draw(timer,1,count*4,0);
        }
    }

    private void upload(int count) {
        var data=MemoryUtil.memAllocFloat(12*count);
        int previous=glGetInteger(GL_TEXTURE_BINDING_2D);
        try(var unpack=new TextureUnpack2D()) {
            for(var s:network.spans) data.put(s.a().x).put(s.a().y).put(s.a().z).put(s.width());
            for(var n:network.nodes) data.put(n.position().x).put(n.position().y).put(n.position().z)
                    .put(.23f+.094f*Math.min(n.degree(),5));
            for(var s:network.spans) data.put(s.b().x).put(s.b().y).put(s.b().z).put(s.distance());
            for(var n:network.nodes) data.put(n.position().x).put(n.position().y).put(n.position().z).put(n.distance());
            for(var s:network.spans) {
                var zone=OrbitalGenesisNetwork.zones(s.a(),OrbitalCosmicScene.RADIUS,network.phase);
                float density=.67f+.43f*zone.formation()+.30f*zone.ejecta()+.18f*zone.mature();
                data.put(s.weight()*density).put(zone.formation()).put(zone.ejecta()).put(0);
            }
            for(var n:network.nodes) {
                var zone=OrbitalGenesisNetwork.zones(n.position(),OrbitalCosmicScene.RADIUS,network.phase);
                data.put(.42f+.105f*Math.min(5,n.degree())).put(zone.formation()).put(zone.ejecta()).put(1);
            }
            data.flip();
            atlas=GlStateManager._genTexture();
            RenderSystem.bindTexture(atlas);
            glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA32F,count,3,0,GL_RGBA,GL_FLOAT,data);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
        } finally { RenderSystem.bindTexture(previous); MemoryUtil.memFree(data); }
    }

    @Override public void close() {
        if(atlas!=0) GlStateManager._deleteTexture(atlas);
        atlas=0;
    }
}
