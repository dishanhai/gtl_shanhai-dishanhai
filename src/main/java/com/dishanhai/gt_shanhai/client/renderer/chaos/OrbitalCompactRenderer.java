package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.AABB;

final class OrbitalCompactRenderer {
    private OrbitalCompactRenderer() {}

    static OrbitalUniverse.ScreenRegion area(OrbitalCelestialFrame frame, OrbitalCompactBody body) {
        var p=body.center();
        double reach=body.radius()*(body.kind()==OrbitalCompactBody.Kind.KERR ? 1.85 : 6.3);
        return frame.regionFor(new AABB(p.x-reach,p.y-reach,p.z-reach,p.x+reach,p.y+reach,p.z+reach));
    }

    static void draw(ShaderInstance shader, OrbitalCelestialFrame frame, OrbitalCompactBody body,
                     int source, float lens, int samples) {
        var region=area(frame,body);
        var p=body.center();
        float z=-(frame.localToView().m02()*p.x+frame.localToView().m12()*p.y+
                frame.localToView().m22()*p.z+frame.localToView().m32());
        float pixels=body.radius()*frame.pixelsPerRadian()/Math.max(.01f,z);
        if (!region.visible() || pixels<2 || frame.intensity()<=.001f) return;
        String name=switch (body.kind()) {
            case KERR -> "Chaos.Celestial.KerrBlackHole";
            case NEUTRON_STAR -> "Chaos.Celestial.NeutronStar";
            case MAGNETAR -> "Chaos.Celestial.Magnetar";
            case PULSAR -> "Chaos.Celestial.Pulsar";
        };
        try (var timing=StarLifterProfile.begin(name,true)) {
            region.configure(frame.target(),shader,frame.localToClip(),frame.clipToLocal());
            shader.safeGetUniform("CompactOrigin").set(p.x,p.y,p.z,body.radius());
            shader.safeGetUniform("SpinTilt").set(body.spinAxis().x,body.spinAxis().y,body.spinAxis().z,body.inclination());
            shader.safeGetUniform("CompactState").set(frame.seconds(),body.phase(),body.rate(),frame.intensity());
            shader.safeGetUniform("CompactKind").set(body.kind().ordinal());
            shader.safeGetUniform("CompactSteps").set(Math.clamp(samples,12,96));
            shader.safeGetUniform("Jet").set(body.jet() && frame.quality().specialPhenomena() ? 1 : 0);
            shader.safeGetUniform("PocketRadius").set(frame.radius());
            shader.safeGetUniform("HasSceneDepth").set(frame.sceneDepth()?1:0);
            if (!frame.sceneDepth()) shader.setSampler("SceneDepth",0);
            shader.setSampler("PocketColor",source);
            if(body.kind()==OrbitalCompactBody.Kind.KERR) {
                boolean refract = source != 0 && lens > 0;
                shader.safeGetUniform("InternalWindow").set(region.left()+.5f,region.bottom()+.5f,region.right()-.5f,region.top()-.5f);
                var d=body.disk();
                shader.safeGetUniform("KerrParams").set(d.spin(),d.horizon(),d.inner(),d.outer());
                shader.safeGetUniform("DiskParams").set(d.progradeImpact(),d.retrogradeImpact(),d.peak(),refract ? lens : 0);
                shader.safeGetUniform("DiskFlux").set(d.sqrtFlux());
                if (refract) OrbitalUniverse.replaceFieldQuad(shader);
                else OrbitalUniverse.drawFieldQuad(shader,true,true);
            } else OrbitalUniverse.drawFieldQuad(shader,true,true);
            StarLifterProfile.draw(timing,1,4,0);
        }
    }
}
