package com.dishanhai.gt_shanhai.client.renderer.chaos;

import net.minecraft.client.renderer.ShaderInstance;
import com.mojang.blaze3d.pipeline.TextureTarget;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import static org.lwjgl.opengl.GL33C.*;

final class OrbitalSystemOffscreen {
    private OrbitalSystemOffscreen() {}

    static void planets(Path out,ShaderInstance shader,int w,int h,long seed,String mode) throws Exception {
        var selected=new EnumMap<OrbitalPlanetarySystems.Kind,OrbitalOpticalOffscreen.Subject>(OrbitalPlanetarySystems.Kind.class);
        try(var info=Files.newBufferedWriter(out.resolve("systems.tsv"))) {
            info.write("kind\tseed\thost\tplanet_radius\tsemimajor\teccentricity\thost_radius\tspin_xyz\n");
            for(int i=0;i<12 && selected.size()<OrbitalPlanetarySystems.Kind.values().length;i++) {
                long id=i==0?seed:439660L+i;
                var scene=new OrbitalCosmicScene(id);
                var stars=OrbitalStellarBody.select(id,scene);
                var systems=OrbitalPlanetarySystems.create(id,scene,stars);
                for(var p:systems.planets()) {
                    if(selected.containsKey(p.kind())) continue;
                    var initial=p.position(4.25f);
                    var sunward=p.sunlight(4.25f);
                    var right=new Vector3f(sunward).cross(p.axis()).normalize();
                    var forward=new Vector3f(sunward).mul(.78f).fma(.48f,right).fma(.32f,p.axis()).normalize();
                    var camera=new Quaternionf().rotationTo(new Vector3f(0,0,1),forward);
                    float extent=p.radius()*(p.kind()==OrbitalPlanetarySystems.Kind.RINGED?1.94f:1.07f);
                    // The planet-following frame removes translation. Rotation and incident light retain the orbital clock.
                    selected.put(p.kind(),new OrbitalOpticalOffscreen.Subject(p.kind().name(),id,stars.indexOf(p.host()),
                            initial,extent,camera,(f,background,depth,steps)->OrbitalPlanetRenderer.draw(shader,f,p,initial,steps)));
                    info.write(p.kind()+"\t"+id+"\t"+p.host().kind()+"\t"+p.radius()+"\t"+p.orbit().semimajor()
                            +"\t"+p.orbit().eccentricity()+"\t"+p.host().radius()+"\t"+p.axis()+"\n");
                }
            }
        }
        if(selected.size()!=OrbitalPlanetarySystems.Kind.values().length) throw new AssertionError("Missing planetary class "+selected.keySet());
        OrbitalOpticalOffscreen.run(out,shader,w,h,mode,new ArrayList<>(selected.values()),12,24);
    }

    static void wonders(Path out,ShaderInstance transientShader,ShaderInstance stars,ShaderInstance compact,
                        int w,int h,long seed,String mode) throws Exception {
        var chosen=new LinkedHashMap<String,OrbitalOpticalOffscreen.Subject>();
        var scratch=new TextureTarget(w,h,false,false);
        OrbitalCelestialOffscreen.linear(scratch);
        try(var info=Files.newBufferedWriter(out.resolve("systems.tsv"))) {
            info.write("kind\tseed\tmechanism\n");
            for(int i=0;i<45 && chosen.size()<6;i++) {
                long id=i==0?seed:439660L+i;
                var scene=new OrbitalCosmicScene(id);
                var catalogue=OrbitalStellarBody.select(id,scene);
                var systems=OrbitalPlanetarySystems.create(id,scene,catalogue);
                var holes=OrbitalCompactBody.select(id,scene);
                for(var event:systems.events()) {
                    String name=event.kind().name();
                    if(chosen.containsKey(name)) continue;
                    float time=event.timeAt(event.kind()==OrbitalPlanetarySystems.Phenomenon.SUPERNOVA?.10f:.084f);
                    var hole=holes.stream().filter(q->q.kind()==OrbitalCompactBody.Kind.KERR&&q.center().equals(event.center())).findFirst();
                    var pose=new Quaternionf().rotationTo(new Vector3f(0,1,0),event.axis()).rotateX(.46f);
                    chosen.put(name,new OrbitalOpticalOffscreen.Subject(name,id,systems.events().indexOf(event),event.center(),event.radius(),pose,
                            time,(f,b,d,s)->{
                                if(event.kind()==OrbitalPlanetarySystems.Phenomenon.TIDAL_DISRUPTION && hole.isPresent()) {
                                    configure(compact,f,d);
                                    OrbitalCompactRenderer.draw(compact,f,hole.get(),b,1,s);
                                }
                                OrbitalTransientRenderer.draw(transientShader,f,event,b,s);
                            }));
                    info.write(name+"\t"+id+"\t"+event.kind()+" period="+event.period()+"\n");
                }
                var pair=systems.binary();
                if(pair!=null) {
                    boolean dark=pair.compact()!=null;
                    String name=dark?"STELLAR_KERR":"BINARY_STARS";
                    if(!chosen.containsKey(name)) {
                        var pose=new Quaternionf().rotationTo(new Vector3f(0,1,0),pair.host().host().axis()).rotateX(.70f);
                        chosen.put(name,new OrbitalOpticalOffscreen.Subject(name,id,catalogue.indexOf(pair.host()),
                                pair.host().position(4.25f,new Vector3f()),pair.orbit().semimajor()+pair.host().radius(),pose,(f,b,d,s)->{
                                    configure(stars,f,d); configure(compact,f,d);
                                    var a=pair.primary(f.seconds()); var c=pair.companion(f.seconds());
                                    boolean first=depth(f,a)<depth(f,c);
                                    if(first) OrbitalStellarRenderer.draw(stars,f,pair.host(),a,s/2);
                                    if(dark) {
                                        int internal=b;
                                        if(first) {
                                            glBindFramebuffer(GL_READ_FRAMEBUFFER,f.target().frameBufferId);
                                            glBindFramebuffer(GL_DRAW_FRAMEBUFFER,scratch.frameBufferId);
                                            glBlitFramebuffer(0,0,w,h,0,0,w,h,GL_COLOR_BUFFER_BIT,GL_NEAREST);
                                            f.target().bindWrite(true); internal=scratch.getColorTextureId();
                                        }
                                        OrbitalCompactRenderer.draw(compact,f,pair.compact().at(c),internal,1,s);
                                    } else OrbitalStellarRenderer.draw(stars,f,pair.secondary(),c,s/2);
                                    if(!first) OrbitalStellarRenderer.draw(stars,f,pair.host(),a,s/2);
                                }));
                        info.write(name+"\t"+id+"\tbarycentric mass fraction="+pair.massRatio()+" orbit="+pair.orbit().semimajor()+"\n");
                    }
                }
                for(var hole:holes) {
                    if(chosen.containsKey("MASSIVE_JETS") || hole.kind()!=OrbitalCompactBody.Kind.KERR || !hole.jet()) continue;
                    var galaxy=scene.galaxies.stream().filter(g->g.center().equals(hole.center()) &&
                            (g.type()==OrbitalCosmicScene.Morphology.SUPERMASSIVE_BLACK_HOLE||g.type()==OrbitalCosmicScene.Morphology.QUASAR)).findFirst();
                    if(galaxy.isEmpty()) continue;
                    var pose=new Quaternionf().rotationTo(new Vector3f(0,1,0),hole.spinAxis()).rotateX(.44f);
                    chosen.put("MASSIVE_JETS",new OrbitalOpticalOffscreen.Subject("MASSIVE_JETS",id,scene.galaxies.indexOf(galaxy.get()),
                            hole.center(),hole.radius()*1.17f,pose,(f,b,d,s)->{
                                configure(compact,f,d); OrbitalCompactRenderer.draw(compact,f,hole,b,1,s);
                            }));
                    info.write("MASSIVE_JETS\t"+id+"\t"+galaxy.get().type()+"\n");
                }
            }
            if(chosen.size()!=6) throw new AssertionError("Missing naturally hosted event "+chosen.keySet());
            OrbitalOpticalOffscreen.run(out,transientShader,w,h,mode,new ArrayList<>(chosen.values()),44,76);
        } finally { scratch.destroyBuffers(); }
    }

    private static void configure(ShaderInstance shader,OrbitalCelestialFrame f,int depth) {
        shader.setSampler("SceneDepth",depth);
        shader.safeGetUniform("CopyRect").set(0f,0f,(float)f.target().viewWidth,(float)f.target().viewHeight);
        shader.safeGetUniform("CopyUv").set(1f,1f);
    }

    private static float depth(OrbitalCelestialFrame f,Vector3f p) {
        var m=f.localToView();
        return m.m02()*p.x+m.m12()*p.y+m.m22()*p.z+m.m32();
    }
}
