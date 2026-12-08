package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.CosmicQuality;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalCelestialOffscreen.*;
import static org.lwjgl.opengl.GL33C.*;

/** Front-to-back galaxy extinction against a separate, controlled linear background. */
final class OrbitalGalaxyOffscreen {
    private record View(String name, float tilt, float distance) {}
    private OrbitalGalaxyOffscreen() {}

    static void run(Path output, TextureTarget target, OrbitalUniverse universe, long seed, String mode) throws Exception {
        run(output,target,universe,seed,mode,List.of(OrbitalCosmicScene.Morphology.SPIRAL,OrbitalCosmicScene.Morphology.BARRED,
                OrbitalCosmicScene.Morphology.INTERACTING));
    }

    static void run(Path output, TextureTarget target, OrbitalUniverse universe, long seed, String mode,
                    List<OrbitalCosmicScene.Morphology> types) throws Exception {
        int w=target.width, h=target.height;
        var sky=new TextureTarget(w,h,true,false);
        var rgba=MemoryUtil.memAllocFloat(w*h*4);
        int query=glGenQueries();
        linear(sky);
        linear(target);
        try (var poses=Files.newBufferedWriter(output.resolve("views.tsv"));
             var gpu=Files.newBufferedWriter(output.resolve("gpu.csv"));
             var optics=Files.newBufferedWriter(output.resolve("transmission.csv"))) {
            poses.write("kind\tview\tseed\tindex\tradius\ttilt_deg\tdistance_radii\tfov\tgalaxy_interior\ttracked_members\n");
            gpu.write("kind,view,frame,gpu_ns\n");
            optics.write("kind,view,min_transmission,pixels_below_090,pixels_below_075,pixels_below_050\n");
            var catalogue=new OrbitalCosmicScene(seed);
            for (int i=0;!universe.ready() && i<700;i++) Thread.sleep(16);
            if(!universe.ready()) throw new AssertionError("Galaxy atlas did not upload");
            universe.useMatter(true);
            var region=new OrbitalUniverse.ScreenRegion(0,0,w,h);
            int tier=mode.equals("ldr")?2:0;
            var sampling=new OrbitalCelestialFrame.Sampling(2,2,tier,0,tier,tier,tier==0);
            var views=List.of(new View("front",8,3.4f),new View("side",84,3.4f),
                    new View("near",35,2.4f),new View("inclined",53,3.6f),new View("distant",35,135));
            for(var kind:types) {
                int host=-1;
                for(int i=0;i<catalogue.galaxies.size();i++) {
                    var g=catalogue.galaxies.get(i);
                    if(g.type()==kind && (host<0 || g.radius()>catalogue.galaxies.get(host).radius())) host=i;
                }
                if(host<0) throw new AssertionError("No naturally generated "+kind+" for "+seed);
                var galaxy=catalogue.galaxies.get(host);
                int id=host;
                long members=Arrays.stream(catalogue.stars).filter(p->p.galaxy()==id).count();
                universe.focusGalaxy(host);
                var folder=Files.createDirectories(output.resolve(kind.name().toLowerCase(Locale.ROOT)));
                var frames=Files.createDirectories(folder.resolve("motion"));
                for(var shot:views) {
                    boolean motion=shot.name.equals("inclined");
                    var view=OrbitalUniverseOffscreen.galaxyCamera(galaxy,shot.tilt,shot.distance,0,0);
                    if (shot.name.equals("side")) view.rotateLocalZ((float)(Math.PI/2));
                    var proj=new Matrix4f().perspective((float)Math.toRadians(39),w/(float)h,.02f,1200);
                    var clip=new Matrix4f(proj).mul(view);
                    poses.write(String.format(Locale.ROOT,"%s\t%s\t%d\t%d\t%.8f\t%.2f\t%.4f\t39\t%d\t%d%n",
                            kind,shot.name,seed,host,galaxy.radius(),shot.tilt,shot.distance,tier,members));
                    for(int i=-3;i<(motion?32:15);i++) {
                        var f=new OrbitalCelestialFrame(seed,target,view,proj,clip,new Matrix4f(clip).invert(),region,
                                OrbitalCosmicScene.RADIUS,4.25f+(motion?Math.max(i,0)/12f:0),.91f,0,0,false,
                                CosmicQuality.DEFAULT,sampling);
                        if(i==-3) background(sky,f,rgba,false,false);
                        glBindFramebuffer(GL_READ_FRAMEBUFFER,sky.frameBufferId);
                        glBindFramebuffer(GL_DRAW_FRAMEBUFFER,target.frameBufferId);
                        glBlitFramebuffer(0,0,w,h,0,0,w,h,GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT,GL_NEAREST);
                        target.bindWrite(true);
                        RenderSystem.disableCull();
                        RenderSystem.disableDepthTest();
                        RenderSystem.depthMask(false);
                        RenderSystem.enableBlend();
                        RenderSystem.blendFuncSeparate(GL_SRC_ALPHA,GL_ONE,GL_ZERO,GL_ONE);
                        glBeginQuery(GL_TIME_ELAPSED,query);
                        draw(universe,f);
                        glEndQuery(GL_TIME_ELAPSED);
                        long ns=glGetQueryObjecti64(query,GL_QUERY_RESULT);
                        if(ns<=0) throw new AssertionError("Missing GPU sample");
                        if(i>=0 && i<15) gpu.write(kind+","+shot.name+","+i+","+ns+"\n");
                        if(i==0 || motion && i>0) {
                            int[] image=read(target,rgba);
                            if(i==0) {
                                save(folder.resolve(shot.name+".png"),w,h,image);
                                if(shot.name.equals("near")) save(folder.resolve("background.png"),w,h,read(sky,rgba));
                                if(shot.name.equals("side") || shot.name.equals("near")) {
                                    float[][] response=new float[2][w*h];
                                    for (int source=0;source<2;source++) {
                                        float flux=.25f*source;
                                        target.bindWrite(true);
                                        glClearBufferfv(GL_COLOR,0,new float[]{flux,flux,flux,1});
                                        RenderSystem.blendFuncSeparate(GL_SRC_ALPHA,GL_ONE,GL_ZERO,GL_ONE);
                                        draw(universe,f);
                                        glBindFramebuffer(GL_READ_FRAMEBUFFER,target.frameBufferId);
                                        rgba.clear();
                                        glReadPixels(0,0,w,h,GL_RED,GL_FLOAT,rgba);
                                        rgba.get(response[source]);
                                    }
                                    float least=1;
                                    int strong=0,medium=0,light=0;
                                    for(int p=0;p<w*h;p++) {
                                        float t=(response[1][p]-response[0][p])*4;
                                        least=Math.min(least,t);
                                        if(t<.9f) light++;
                                        if(t<.75f) medium++;
                                        if(t<.50f) strong++;
                                    }
                                    if(light==0) throw new AssertionError("No transmitted dust column for "+kind);
                                    optics.write(kind+","+shot.name+","+least+","+light+","+medium+","+strong+"\n");
                                }
                            }
                            if(motion) save(frames.resolve(String.format(Locale.ROOT,"%03d.png",i)),w,h,image);
                        }
                    }
                }
            }
        } finally {
            universe.focusGalaxy(-1);
            glDeleteQueries(query);
            MemoryUtil.memFree(rgba);
            sky.destroyBuffers();
            RenderSystem.depthMask(true);
        }
    }

    private static void draw(OrbitalUniverse universe,OrbitalCelestialFrame frame) {
        universe.drawPointLayers(frame,OrbitalUniverse.STARS,0);
        universe.drawGalaxyLayer(frame,1);
    }
}
