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
import java.util.Locale;

import static com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalCelestialOffscreen.*;
import static org.lwjgl.opengl.GL33C.*;

/** Each stellar class is drawn alone at its actual radius and with the production LDR response. */
final class OrbitalStellarOffscreen {
    private record View(String name, Vector3f direction, float distance) {}
    private OrbitalStellarOffscreen() {}

    static void run(Path out, ShaderInstance shader, int width, int height, long seed, String mode) throws Exception {
        var scene = new OrbitalCosmicScene(seed);
        var stars = OrbitalStellarBody.select(seed,scene);
        if (stars.stream().map(OrbitalStellarBody::kind).distinct().count() != OrbitalStellarBody.Kind.values().length)
            throw new AssertionError("Missing stellar class among resolved hosts");
        var views = new View[]{new View("front",new Vector3f(.16f,.18f,1f).normalize(),5.2f),
                new View("side",new Vector3f(1f,.11f,-.17f).normalize(),5.2f),
                new View("near",new Vector3f(.21f,-.13f,1f).normalize(),3.2f)};
        int steps = mode.equals("ldr") ? 18 : 34;
        var target = new TextureTarget(width,height,true,false);
        var pixels = MemoryUtil.memAllocFloat(width*height*4);
        try (var timing=Files.newBufferedWriter(out.resolve("gpu.csv")); var poses=Files.newBufferedWriter(out.resolve("views.tsv"))) {
            linear(target);
            timing.write("kind,view,frame,gpu_ns\n");
            poses.write("kind\tview\teye_x\teye_y\teye_z\tradius\tphase\tsteps\thost_x\thost_y\thost_z\n");
            for (var kind : OrbitalStellarBody.Kind.values()) {
                var host=stars.stream().filter(s -> s.kind()==kind).findFirst().orElseThrow();
                var star=new OrbitalStellarBody(new Vector3f(),host.radius(),kind,host.phase(),null,0);
                var dir=Files.createDirectories(out.resolve(kind.name().toLowerCase(Locale.ROOT)));
                for (var camera:views) {
                    var eye=new Vector3f(camera.direction).mul(camera.distance*star.radius());
                    var view=new Matrix4f().lookAt(eye,new Vector3f(),new Vector3f(0,1,0));
                    var projection=new Matrix4f().perspective((float)Math.toRadians(50),width/(float)height,
                            star.radius()*.03f,OrbitalCosmicScene.RADIUS*3f);
                    var clip=new Matrix4f(projection).mul(view);
                    var inverse=new Matrix4f(clip).invert();
                    var region=new OrbitalUniverse.ScreenRegion(0,0,width,height);
                    var sampling=new OrbitalCelestialFrame.Sampling(2,2,2,0,2,2,false);
                    poses.write(String.format(Locale.ROOT,"%s\t%s\t%.7f\t%.7f\t%.7f\t%.7f\t%.7f\t%d\t%.7f\t%.7f\t%.7f%n",
                            kind,camera.name,eye.x,eye.y,eye.z,star.radius(),star.phase(),steps,host.center().x,host.center().y,host.center().z));
                    int[] first=null;
                    boolean motion=camera.name.equals("front");
                    var frames=motion ? Files.createDirectories(dir.resolve("motion")) : dir;
                    for (int i=-3;i<(motion?32:15);i++) {
                        boolean sample=i>=0 && i<15;
                        var frame=new OrbitalCelestialFrame(seed,target,view,projection,clip,inverse,region,OrbitalCosmicScene.RADIUS,
                                4.25f+(motion?Math.max(i,0)/12f:0),1,0,0,false,CosmicQuality.DEFAULT,sampling);
                        target.bindWrite(true);
                        RenderSystem.depthMask(true);
                        glClearColor(.0022f,.0032f,.0075f,1);
                        glClearDepth(1); glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT);
                        RenderSystem.enableDepthTest(); RenderSystem.depthFunc(GL_LEQUAL); RenderSystem.depthMask(false);
                        RenderSystem.disableCull(); RenderSystem.enableBlend();
                        int query=glGenQueries();
                        try {
                            glBeginQuery(GL_TIME_ELAPSED,query);
                            OrbitalStellarRenderer.draw(shader,frame,star,star.center(),steps);
                            glEndQuery(GL_TIME_ELAPSED);
                            long ns=glGetQueryObjectui64(query,GL_QUERY_RESULT);
                            if(sample) timing.write(kind+","+camera.name+","+i+","+ns+"\n");
                        } finally { glDeleteQueries(query); }
                        if(i==0 || motion && i>0) {
                            int[] current=read(target,pixels);
                            if(i==0) {
                                if(current[width/2+height/2*width]==current[0]) throw new AssertionError("Unresolved "+kind);
                                save(dir.resolve(camera.name+".png"),width,height,current);
                                first=current;
                            }
                            if(motion) {
                                save(frames.resolve(String.format(Locale.ROOT,"%03d.png",i)),width,height,current);
                                if(i==31 && Arrays.equals(first,current)) throw new AssertionError("Static surface "+kind);
                            }
                        }
                    }
                }
            }
            System.out.printf("STELLAR ISOLATION: %d host stars, %d morphologies, %d corona samples%n",stars.size(),
                    OrbitalStellarBody.Kind.values().length,steps);
        } finally {
            RenderSystem.depthMask(true); MemoryUtil.memFree(pixels); target.destroyBuffers();
        }
    }
}
