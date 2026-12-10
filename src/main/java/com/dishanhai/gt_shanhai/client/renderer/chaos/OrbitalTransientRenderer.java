package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.AABB;

/** Rare events are local to an existing black hole, remnant, or massive galactic nucleus. */
final class OrbitalTransientRenderer {
    private OrbitalTransientRenderer() {}

    static OrbitalUniverse.ScreenRegion area(OrbitalCelestialFrame f,OrbitalPlanetarySystems.Event event) {
        var p=event.center(); double r=event.radius()*1.40;
        return f.regionFor(new AABB(p.x-r,p.y-r,p.z-r,p.x+r,p.y+r,p.z+r));
    }

    static void draw(ShaderInstance shader,OrbitalCelestialFrame f,OrbitalPlanetarySystems.Event e,int source,int steps) {
        draw(shader, f, e, source, steps, f.quality().lens());
    }

    static void draw(ShaderInstance shader, OrbitalCelestialFrame f, OrbitalPlanetarySystems.Event e,
                     int source, int steps, float lensStrength) {
        float age=e.stage(f.seconds());
        boolean lens=e.kind()==OrbitalPlanetarySystems.Phenomenon.CLUSTER_LENS;
        if(!lens && (age>=.18f || !f.quality().events())) return;
        if(lens && (source==0 || lensStrength<=0)) return;
        var area=area(f,e);
        if(!area.visible()) return;
        var p=e.center();
        try(var timer=StarLifterProfile.begin(lens?"Chaos.Celestial.ClusterLens":"Chaos.Celestial.Transient",true)) {
            area.configure(f.target(),shader,f.localToClip(),f.clipToLocal());
            shader.safeGetUniform("Body").set(p.x,p.y,p.z,e.radius());
            shader.safeGetUniform("SpinAxis").set(e.axis().x,e.axis().y,e.axis().z);
            shader.safeGetUniform("EventState").set(f.seconds(),age/.18f,e.phase(),f.intensity());
            // The ROI includes the entire donor footprint. Reject samples outside its physically copied bounds.
            shader.safeGetUniform("InternalWindow").set(area.left()+.5f,area.bottom()+.5f,area.right()-.5f,area.top()-.5f);
            shader.safeGetUniform("Kind").set(e.kind().ordinal());
            shader.safeGetUniform("LensStrength").set(lensStrength);
            shader.safeGetUniform("Samples").set(Math.clamp(steps,16,80));
            shader.safeGetUniform("PocketRadius").set(f.radius());
            shader.safeGetUniform("HasSceneDepth").set(f.sceneDepth()?1:0);
            if(!f.sceneDepth()) shader.setSampler("SceneDepth",0);
            shader.setSampler("PocketColor",lens?source:0);
            if(lens) OrbitalUniverse.replaceFieldQuad(shader);
            else OrbitalUniverse.drawFieldQuad(shader,true,true);
            StarLifterProfile.draw(timer,1,4,0);
        }
    }
}
