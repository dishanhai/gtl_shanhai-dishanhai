package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.CosmicQuality;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;

import static com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalCelestialOffscreen.*;
import static org.lwjgl.opengl.GL33C.*;

/** A common radiometric target for resolved bodies. Camera and background stay fixed during each sequence. */
final class OrbitalOpticalOffscreen {
    @FunctionalInterface interface BodyPass { void draw(OrbitalCelestialFrame frame,int background,int depth,int samples); }
    record Subject(String name,long seed,int catalogueIndex,Vector3f center,float radius,Quaternionf orientation,
                   float startSeconds,BodyPass pass) {
        Subject(String name,long seed,int catalogueIndex,Vector3f center,float radius,Quaternionf orientation,BodyPass pass) {
            this(name,seed,catalogueIndex,center,radius,orientation,4.25f,pass);
        }
    }
    private record View(String name,Vector3f direction,float distance) {}
    private OrbitalOpticalOffscreen() {}

    static List<Subject> nebulae(long seed, ShaderInstance shader) {
        var selected=new EnumMap<OrbitalNebulaDetail.Shape,Subject>(OrbitalNebulaDetail.Shape.class);
        for(int site=0;site<16 && selected.size()<OrbitalNebulaDetail.Shape.values().length;site++) {
            long siteSeed=site==0?seed:439660L+site;
            var scene=new OrbitalCosmicScene(siteSeed);
            for(int i=0;i<scene.nebulae.size();i++) {
                var body=scene.nebulae.get(i);
                var detail=OrbitalNebulaDetail.from(siteSeed,body);
                selected.putIfAbsent(detail.shape(),new Subject(detail.shape().name(),siteSeed,i,body.center(),body.radius(),
                        body.orientation(),(frame,background,depth,steps)->OrbitalNebulaRenderer.draw(shader,frame,detail,steps,1)));
            }
        }
        if(selected.size()!=OrbitalNebulaDetail.Shape.values().length) throw new AssertionError("Missing real cloud "+selected.keySet());
        return new ArrayList<>(selected.values());
    }

    static void genesis(Path out,ShaderInstance shader,int w,int h,long seed,String mode) throws Exception {
        var scene=new OrbitalCosmicScene(seed);
        var core=OrbitalPrimordialCore.fromSeed(seed,OrbitalCosmicScene.RADIUS);
        var net=new OrbitalGenesisNetwork(scene,core);
        var target=net.nodes.stream().filter(n->n.degree()>1 && n.distance()>=0)
                .max(java.util.Comparator.comparingDouble(OrbitalGenesisNetwork.Node::degree)).orElseThrow();
        float period=OrbitalGenesisNetwork.period(net.phase);
        float launch=(float)(period*(1-net.phase/(2*Math.PI)))+1.2f/1.38f;
        float firing=launch+(target.distance()-.75f)/1.38f;
        try(var renderer=new OrbitalGenesisRenderer(net); var timeline=Files.newBufferedWriter(out.resolve("events.tsv"));
            var paths=Files.newBufferedWriter(out.resolve("paths.tsv"))) {
            timeline.write("time_s\twave_blocks\tcore_activity\tlocal_intensity\tlocal_xyz\n");
            for(int i=-4;i<=Math.ceil(net.extent/1.38f)+5;i++) {
                float time=launch+i, wave=OrbitalGenesisNetwork.waveDistance(time,net.phase);
                var event=net.localEvent(time);
                timeline.write(String.format(Locale.ROOT,"%.6f\t%.6f\t%.6f\t%.6f\t%s%n",time,wave,
                        OrbitalGenesisNetwork.pulse(wave,0),event==null?0:event.intensity(),
                        event==null?"":xyz(new Vector3f(event.x(),event.y(),event.z()))));
            }
            paths.write("from_xyz\tto_xyz\tdistance_blocks\twidth_blocks\n");
            for(var s:net.spans) paths.write(xyz(s.a())+"\t"+xyz(s.b())+"\t"+s.distance()+"\t"+s.width()+"\n");
            BodyPass pass=(f,b,d,s)->renderer.draw(shader,f,1);
            run(out,shader,w,h,mode,List.of(new Subject("COSMIC_WEB",seed,-1,new Vector3f(),OrbitalCosmicScene.RADIUS,
                    new Quaternionf(),firing,pass),new Subject("FORMATION_NODE",seed,net.nodes.indexOf(target),
                    target.position(),5.0f,new Quaternionf(),firing,pass)),1,2);
        }
    }

    static void run(Path out,ShaderInstance shader,int w,int h,String mode,List<Subject> subjects,
                    int normalSamples,int highSamples) throws Exception {
        int samples=mode.equals("ldr") ? normalSamples : highSamples;
        var scene=new TextureTarget(w,h,true,false);
        var target=new TextureTarget(w,h,true,false);
        var buffer=MemoryUtil.memAllocFloat(w*h*4);
        int query=glGenQueries();
        var views=List.of(new View("front",new Vector3f(0,0,1),3.1f),
                new View("side",new Vector3f(1,0,0),3.1f),
                new View("near",new Vector3f(.22f,.03f,1).normalize(),2.39f),
                new View("inclined",new Vector3f(.61f,.27f,.74f).normalize(),3.02f));
        try(var times=Files.newBufferedWriter(out.resolve("gpu.csv"));
            var poses=Files.newBufferedWriter(out.resolve("views.tsv"));
            var extinction=Files.newBufferedWriter(out.resolve("optics.csv"))) {
            linear(scene); linear(target);
            times.write("kind,view,frame,gpu_ns\n");
            poses.write("kind\tview\tseed\tcatalogue_index\tcenter_xyz\tradius\teye_xyz\tup_xyz\tfov\tsteps\tstart_s\n");
            extinction.write("kind,view,max_absorption,pixels_over_010,pixels_over_050,foreground_changed,changed_from_source\n");
            var region=new OrbitalUniverse.ScreenRegion(0,0,w,h);
            for(var body:subjects) {
                var dir=Files.createDirectories(out.resolve(body.name.toLowerCase(Locale.ROOT)));
                var frames=Files.createDirectories(dir.resolve("motion"));
                for(var shot:views) {
                    var direction=body.orientation.transform(shot.direction,new Vector3f());
                    var up=body.orientation.transform(new Vector3f(0,1,0));
                    var eye=new Vector3f(body.center).fma(shot.distance*body.radius,direction);
                    var view=new Matrix4f().lookAt(eye,body.center,up);
                    float near=Math.max(.00012f,Math.min(.025f,.045f*body.radius));
                    var proj=new Matrix4f().perspective((float)Math.toRadians(42),w/(float)h,near,390);
                    var clip=new Matrix4f(proj).mul(view);
                    var inverse=new Matrix4f(clip).invert();
                    boolean enhanced=mode.equals("hdr");
                    var sampling=new OrbitalCelestialFrame.Sampling(2,2,2,0,2,enhanced?0:2,enhanced);
                    poses.write(String.format(Locale.ROOT,"%s\t%s\t%d\t%d\t%s\t%.7f\t%s\t%s\t42\t%d\t%.7f%n",
                            body.name,shot.name,body.seed,body.catalogueIndex,xyz(body.center),body.radius,xyz(eye),xyz(up),samples,body.startSeconds));
                    boolean moving=shot.name.equals("inclined");
                    for(int i=-3;i<(moving?32:15);i++) {
                        boolean orbit=moving && body.name.equals("CLUSTER_LENS");
                        if(orbit) {
                            var turn=new Vector3f(direction).rotateAxis(.065f*Math.max(i,0)/12,up.x,up.y,up.z);
                            var at=new Vector3f(body.center).fma(shot.distance*body.radius,turn);
                            view.identity().lookAt(at,body.center,up);
                            clip.set(proj).mul(view);inverse.set(clip).invert();
                        }
                        var frame=new OrbitalCelestialFrame(body.seed,target,view,proj,clip,inverse,region,OrbitalCosmicScene.RADIUS,
                                body.startSeconds+(moving?Math.max(i,0)/12f:0),1,0,0,true,CosmicQuality.DEFAULT,sampling);
                        if(i==-3 || orbit) {
                            if(body.name.equals("CLUSTER_LENS")) background(scene,frame,buffer,false,body.center,2.05f*body.radius);
                            else background(scene,frame,buffer,false,false);
                        }
                        prepare(shader,scene,target);
                        glBeginQuery(GL_TIME_ELAPSED,query);
                        body.pass.draw(frame,scene.getColorTextureId(),scene.getDepthTextureId(),samples);
                        glEndQuery(GL_TIME_ELAPSED);
                        long ns=glGetQueryObjectui64(query,GL_QUERY_RESULT);
                        if(ns<=0) throw new AssertionError("Missing GPU timer for "+body.name);
                        if(i>=0 && i<15) times.write(body.name+","+shot.name+","+i+","+ns+"\n");
                        if(i==0 || moving && i>0) {
                            int[] colors=read(target,buffer);
                            if(i==0) save(dir.resolve(shot.name+".png"),w,h,colors);
                            if(moving) save(frames.resolve(String.format(Locale.ROOT,"%03d.png",i)),w,h,colors);
                            if(i==0 && shot.name.equals("near")) {
                                int[] empty=read(scene,buffer);
                                if(body.name.equals("CLUSTER_LENS")) save(dir.resolve("source.png"),w,h,empty);
                                int changedFromSource=0;
                                for(int p=0;p<colors.length;p++) if(colors[p]!=empty[p]) changedFromSource++;
                                if(changedFromSource<12) throw new AssertionError("No visible transfer for "+body.name);
                                boolean refractive=body.name.equals("CLUSTER_LENS")||body.name.equals("MASSIVE_JETS")||body.name.equals("STELLAR_KERR");
                                target.bindWrite(true);
                                glClearBufferfv(GL_COLOR,0,new float[]{0,0,0,0});
                                body.pass.draw(frame,scene.getColorTextureId(),scene.getDepthTextureId(),samples);
                                glBindFramebuffer(GL_READ_FRAMEBUFFER,target.frameBufferId);
                                buffer.clear(); glReadPixels(0,0,w,h,GL_RGBA,GL_FLOAT,buffer);
                                float max=0; int ten=0,half=0;
                                for(int k=3;k<w*h*4;k+=4) {
                                    float a=buffer.get(k);
                                    max=Math.max(max,a);
                                    if(a>.1f) ten++;
                                    if(a>.5f) half++;
                                }
                                if(ten<10 && !refractive) throw new AssertionError("Unresolved optical subject "+body.name);
                                prepare(shader,scene,target);
                                scene.bindWrite(true);
                                RenderSystem.enableScissor(w/3,h/3,w/4,h/3);
                                RenderSystem.depthMask(true);
                                glClearBufferfv(GL_DEPTH,0,new float[]{0.01f});
                                RenderSystem.disableScissor();
                                prepare(shader,scene,target);
                                body.pass.draw(frame,scene.getColorTextureId(),scene.getDepthTextureId(),samples);
                                int[] blocked=read(target,buffer), background=read(scene,buffer);
                                int changed=0;
                                for(int y=h/3;y<h/3+h/3;y++) for(int x=w/3;x<w/3+w/4;x++) {
                                    int k=(h-1-y)*w+x;
                                    if(blocked[k]!=background[k]) changed++;
                                }
                                if(changed!=0) throw new AssertionError("Opaque foreground leak, "+body.name+" "+changed);
                                String absorption=refractive?"NA,NA,NA":max+","+ten+","+half;
                                extinction.write(body.name+","+shot.name+","+absorption+","+changed+","+changedFromSource+"\n");
                                scene.bindWrite(true); RenderSystem.depthMask(true);
                                glClearBufferfv(GL_DEPTH,0,new float[]{1});
                            }
                        }
                    }
                }
            }
        } finally {
            glDeleteQueries(query); MemoryUtil.memFree(buffer); RenderSystem.depthMask(true);
            scene.destroyBuffers(); target.destroyBuffers();
        }
    }

    private static String xyz(Vector3f v) {
        return String.format(Locale.ROOT,"%.7f,%.7f,%.7f",v.x,v.y,v.z);
    }

    private static void prepare(ShaderInstance shader,TextureTarget scene,TextureTarget target) {
        glBindFramebuffer(GL_READ_FRAMEBUFFER,scene.frameBufferId);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER,target.frameBufferId);
        glBlitFramebuffer(0,0,scene.width,scene.height,0,0,target.width,target.height,GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT,GL_NEAREST);
        target.bindWrite(true);
        RenderSystem.enableDepthTest(); RenderSystem.depthFunc(GL_LEQUAL); RenderSystem.depthMask(false);
        RenderSystem.disableCull(); RenderSystem.enableBlend();
        shader.setSampler("SceneDepth",scene.getDepthTextureId());
        shader.safeGetUniform("CopyRect").set(0f,0f,(float)target.width,(float)target.height);
        shader.safeGetUniform("CopyUv").set(1f,1f);
    }
}
