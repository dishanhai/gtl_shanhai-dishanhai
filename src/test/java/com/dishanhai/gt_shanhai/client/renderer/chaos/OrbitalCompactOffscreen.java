package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.CosmicQuality;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalCelestialOffscreen.*;
import static org.lwjgl.opengl.GL33C.*;

final class OrbitalCompactOffscreen {
    private record View(String name,float inclination,float distance) {}
    private OrbitalCompactOffscreen() {}

    static void run(Path out, ShaderInstance shader,int width,int height,long seed,String mode) throws Exception {
        var catalogue=OrbitalCompactBody.select(seed,new OrbitalCosmicScene(seed));
        var scene=new TextureTarget(width,height,true,false);
        var target=new TextureTarget(width,height,true,false);
        var pixels=MemoryUtil.memAllocFloat(width*height*4);
        int samples=mode.equals("ldr") ? 46 : 82;
        try (var gpu=Files.newBufferedWriter(out.resolve("gpu.csv")); var poses=Files.newBufferedWriter(out.resolve("views.tsv"))) {
            linear(scene); linear(target);
            gpu.write("kind,view,frame,gpu_ns\n");
            poses.write("kind\tview\tsource\tspin_x\tspin_y\tspin_z\ttilt\teye_x\teye_y\teye_z\tradius\tsteps\n");
            for(var kind:OrbitalCompactBody.Kind.values()) {
                boolean kerr=kind==OrbitalCompactBody.Kind.KERR;
                var host=catalogue.stream().filter(b->b.kind()==kind).findFirst();
                var raw=host.orElseGet(()->OrbitalCompactBody.of(kind,new Vector3f(),kerr?.78f:.13f,
                        new Vector3f(.24f,.91f,.33f),seed+kind.ordinal(),true));
                var body=new OrbitalCompactBody(new Vector3f(),raw.radius(),kind,raw.spinAxis(),raw.inclination(),
                        raw.rate(),raw.phase(),raw.jet(),raw.disk());
                var axis=body.spinAxis();
                var equator=new Vector3f(axis).cross(0,0,1).normalize();
                var views=new ArrayList<>(List.of(new View("front",16,kerr?3.3f:10),new View("side",82,kerr?3.5f:9),
                        new View("near",66,kerr?2.35f:4.9f),new View("inclined",54,kerr?3.5f:9.8f)));
                if(kind==OrbitalCompactBody.Kind.PULSAR) {
                    views.add(new View("on-beam",0,8));
                    views.add(new View("off-beam",0,8));
                }
                var dir=Files.createDirectories(out.resolve(kind.name().toLowerCase(Locale.ROOT)));
                for(var camera:views) {
                    float angle=(float)Math.toRadians(camera.inclination);
                    var eye=new Vector3f(axis).mul((float)Math.cos(angle)).fma((float)Math.sin(angle),equator);
                    if(camera.name.endsWith("-beam")) {
                        float spin=(float)(4.25*Math.round(body.rate()*18_000/(2*Math.PI))*2*Math.PI/18_000)+body.phase();
                        var x=new Vector3f(Math.abs(axis.z)<.95f?new Vector3f(0,0,1):new Vector3f(0,1,0)).cross(axis).normalize();
                        var z=new Vector3f(x).cross(axis);
                        eye.set(axis).mul((float)Math.cos(body.inclination())).fma((float)(Math.sin(body.inclination())*Math.cos(spin)),x)
                                .fma((float)(Math.sin(body.inclination())*Math.sin(spin)),z);
                        if(camera.name.equals("off-beam")) eye.cross(axis).normalize();
                    }
                    eye.mul(camera.distance*body.radius());
                    var view=new Matrix4f().lookAt(eye,new Vector3f(),axis);
                    var proj=new Matrix4f().perspective((float)Math.toRadians(51),width/(float)height,body.radius()*.025f,200);
                    var clip=new Matrix4f(proj).mul(view);
                    var region=new OrbitalUniverse.ScreenRegion(0,0,width,height);
                    var sampling=new OrbitalCelestialFrame.Sampling(2,2,2,0,2,2,false);
                    poses.write(String.format(Locale.ROOT,"%s\t%s\t%s\t%.7f\t%.7f\t%.7f\t%.7f\t%.7f\t%.7f\t%.7f\t%.7f\t%d%n",
                            kind,camera.name,host.isPresent()?"catalogue":"isolated reference",axis.x,axis.y,axis.z,
                            body.inclination(),eye.x,eye.y,eye.z,body.radius(),samples));
                    boolean motion=camera.name.equals("inclined");
                    var frames=motion ? Files.createDirectories(dir.resolve("motion")) : dir;
                    int[] first=null;
                    for(int i=-3;i<(motion?36:15);i++) {
                        var f=new OrbitalCelestialFrame(seed,target,view,proj,clip,new Matrix4f(clip).invert(),region,
                                OrbitalCosmicScene.RADIUS,4.25f+(motion?Math.max(i,0)/12f:0),1,0,0,true,CosmicQuality.DEFAULT,sampling);
                        if(i==-3) background(scene,f,pixels,false,kerr && camera.name.equals("near"));
                        long ns=draw(shader,f,body,scene,samples,1);
                        if(i>=0 && i<15) gpu.write(kind+","+camera.name+","+i+","+ns+"\n");
                        if(i==0 || motion && i>0) {
                            int[] colors=read(target,pixels);
                            if(i==0) {
                                save(dir.resolve(camera.name+".png"),width,height,colors);
                                first=colors;
                                if(kerr && camera.name.equals("near")) {
                                    draw(shader,f,body,scene,samples,0);
                                    int[] plain=read(target,pixels);
                                    if(Arrays.equals(colors,plain)) throw new AssertionError("Missing internal Kerr lens");
                                    save(dir.resolve("lens-disabled.png"),width,height,plain);
                                }
                            }
                            if(motion) {
                                save(frames.resolve(String.format(Locale.ROOT,"%03d.png",i)),width,height,colors);
                                if(i==35 && Arrays.equals(first,colors)) throw new AssertionError("Static "+kind);
                            }
                        }
                    }
                }
            }
            System.out.printf("COMPACT ISOLATION %s: 4 classes, %d steps, seed %d%n",mode,samples,seed);
        } finally {
            RenderSystem.depthMask(true); MemoryUtil.memFree(pixels); scene.destroyBuffers(); target.destroyBuffers();
        }
    }

    private static long draw(ShaderInstance shader,OrbitalCelestialFrame f,OrbitalCompactBody body,TextureTarget source,
                             int samples,float lens) {
        var target=f.target();
        glBindFramebuffer(GL_READ_FRAMEBUFFER,source.frameBufferId);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER,target.frameBufferId);
        glBlitFramebuffer(0,0,source.width,source.height,0,0,source.width,source.height,GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT,GL_NEAREST);
        target.bindWrite(true); RenderSystem.enableDepthTest(); RenderSystem.depthFunc(GL_LEQUAL);
        RenderSystem.depthMask(false); RenderSystem.disableCull(); RenderSystem.enableBlend();
        shader.setSampler("SceneDepth",source.getDepthTextureId());
        shader.safeGetUniform("CopyRect").set(0f,0f,(float)source.width,(float)source.height);
        shader.safeGetUniform("CopyUv").set(1f,1f);
        int query=glGenQueries();
        try {
            glBeginQuery(GL_TIME_ELAPSED,query);
            OrbitalCompactRenderer.draw(shader,f,body,source.getColorTextureId(),lens,samples);
            glEndQuery(GL_TIME_ELAPSED); return glGetQueryObjectui64(query,GL_QUERY_RESULT);
        } finally { glDeleteQueries(query); RenderSystem.depthMask(true); }
    }
}
