package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

final class OrbitalPlanetRenderer {
    private OrbitalPlanetRenderer() {}

    static boolean draw(ShaderInstance shader,OrbitalCelestialFrame f,OrbitalPlanetarySystems.Planet p,Vector3f at,int steps) {
        var sun=p.sunlight(f.seconds());
        float radius=p.radius(),reach=p.kind()==OrbitalPlanetarySystems.Kind.RINGED?2.28f:1.13f;
        float z=-(f.localToView().m02()*at.x+f.localToView().m12()*at.y+f.localToView().m22()*at.z+f.localToView().m32());
        float pixels=radius*f.pixelsPerRadian()/Math.max(.001f,z);
        if(z < -reach*radius || pixels<1.8f) return false;
        var area=f.regionFor(new AABB(at.x,at.y,at.z,at.x,at.y,at.z).inflate(radius*reach));
        if(!area.visible()) return false;
        try(var timer=StarLifterProfile.begin("Chaos.Celestial.PlanetSurface",true)) {
            area.configure(f.target(),shader,f.localToClip(),f.clipToLocal());
            shader.safeGetUniform("Body").set(at.x,at.y,at.z,radius);
            shader.safeGetUniform("SpinAxis").set(p.axis().x,p.axis().y,p.axis().z);
            shader.safeGetUniform("Sun").set(sun.x,sun.y,sun.z);
            shader.safeGetUniform("PlanetState").set(f.seconds(),p.phase(),f.intensity(),pixels);
            shader.safeGetUniform("Kind").set(p.kind().ordinal());
            shader.safeGetUniform("RingSteps").set(Math.clamp(steps,6,40));
            shader.safeGetUniform("PocketRadius").set(f.radius());
            shader.safeGetUniform("HasSceneDepth").set(f.sceneDepth()?1:0);
            if(!f.sceneDepth()) shader.setSampler("SceneDepth",0);
            OrbitalUniverse.drawFieldQuad(shader,true,true);
            StarLifterProfile.draw(timer,1,4,0);
        }
        return true;
    }
}
