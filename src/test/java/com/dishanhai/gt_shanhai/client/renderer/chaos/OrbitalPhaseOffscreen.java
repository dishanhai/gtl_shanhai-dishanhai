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
import java.util.Locale;

import static com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalCelestialOffscreen.*;
import static org.lwjgl.opengl.GL33C.*;

/** Equal-duration increments on either side of a phase seam must look like neighbouring increments. */
final class OrbitalPhaseOffscreen {
    private OrbitalPhaseOffscreen() {}

    static void run(Path out, ShaderInstance plasma, ShaderInstance stellar, int w, int h, long seed) throws Exception {
        var target = new TextureTarget(w,h,true,false);
        var scene = new TextureTarget(w,h,true,false);
        var pixels = MemoryUtil.memAllocFloat(w*h*4);
        var core = OrbitalPrimordialCore.fromSeed(seed,OrbitalCosmicScene.RADIUS);
        var host = OrbitalStellarBody.select(seed,new OrbitalCosmicScene(seed)).stream()
                .filter(star -> star.kind() == OrbitalStellarBody.Kind.YELLOW_DWARF).findFirst().orElseThrow();
        var star = new OrbitalStellarBody(new Vector3f(),host.radius(),host.kind(),host.phase(),null,0);
        var axis = new Vector3f(core.axisX(),core.axisY(),core.axisZ());
        var side = new Vector3f(axis).cross(0,0,1).normalize();
        boolean ok=true;
        try (var report = Files.newBufferedWriter(out.resolve("continuity.csv"))) {
            linear(target); linear(scene);
            report.write("case,rate_rad_per_s,cycle_s,step_s,left_rgb_delta,seam_rgb_delta,right_rgb_delta,pass\n");
            for(int kind=0;kind<3;kind++) {
                boolean jet=kind==0;
                String label=jet?"jet":kind==1?"star-surface":"star-flare";
                double rate=jet?1.30:kind==1?.047:.047*4.7;
                double cycle=18000/Math.rint(rate*18000/(2*Math.PI)), dt=.002;
                var eye=jet?new Vector3f(side).mul(7.6f*core.radius()).fma(2.6f*core.radius(),axis):
                        new Vector3f(.16f,.18f,1).normalize().mul(3.2f*star.radius());
                var look=jet?new Vector3f(axis).mul(2.65f*core.radius()):new Vector3f();
                var view=new Matrix4f().lookAt(eye,look,new Vector3f(0,1,0));
                var proj=new Matrix4f().perspective((float)Math.toRadians(jet?46:50),w/(float)h,.03f*star.radius(),600);
                var clip=new Matrix4f(proj).mul(view);
                var changes=new long[3];
                int[] previous=null;
                for(int j=0;j<4;j++) {
                    float seconds=(float)(cycle+(j-1.5)*dt);
                    var frame=new OrbitalCelestialFrame(seed,target,view,proj,clip,new Matrix4f(clip).invert(),
                            new OrbitalUniverse.ScreenRegion(0,0,w,h),OrbitalCosmicScene.RADIUS,seconds,1,0,0,true,
                            CosmicQuality.DEFAULT,new OrbitalCelestialFrame.Sampling(2,2,2,0,2,2,false));
                    if(j==0) background(scene,frame,pixels,false,false);
                    if(jet) OrbitalPrimordialOffscreen.render(plasma,frame,core,scene,42,1);
                    else {
                        target.bindWrite(true);
                        RenderSystem.depthMask(true); glClearColor(.0022f,.0032f,.0075f,1); glClearDepth(1);
                        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT); RenderSystem.enableDepthTest();
                        RenderSystem.depthFunc(GL_LEQUAL); RenderSystem.depthMask(false); RenderSystem.disableCull();
                        stellar.setSampler("SceneDepth",scene.getDepthTextureId());
                        stellar.safeGetUniform("CopyRect").set(0f,0f,(float)w,(float)h); stellar.safeGetUniform("CopyUv").set(1f,1f);
                        OrbitalStellarRenderer.draw(stellar,frame,star,new Vector3f(),18);
                    }
                    int[] image=read(target,pixels);
                    if(j==1 || j==2) save(out.resolve(label+"-"+j+".png"),w,h,image);
                    if(previous!=null) {
                        for(int i=0;i<image.length;i++) for(int shift=0;shift<=16;shift+=8)
                            changes[j-1]+=Math.abs(((image[i]>>shift)&255)-((previous[i]>>shift)&255));
                    }
                    previous=image;
                }
                // Allow normal temporal curvature and readback quantisation; compare identical time steps.
                long adjacent = Math.max(changes[0], changes[2]);
                boolean pass = adjacent > 100 && changes[1] <= 3 * adjacent + 100;
                ok &= pass;
                report.write(String.format(Locale.ROOT,"%s,%.7f,%.9f,%.4f,%d,%d,%d,%s%n",
                        label,rate,cycle,dt,changes[0],changes[1],changes[2],pass));
            }
        } finally {
            RenderSystem.depthMask(true); MemoryUtil.memFree(pixels); scene.destroyBuffers(); target.destroyBuffers();
        }
        if(!ok) throw new AssertionError("Discontinuous phase wrap; see continuity.csv");
    }
}
