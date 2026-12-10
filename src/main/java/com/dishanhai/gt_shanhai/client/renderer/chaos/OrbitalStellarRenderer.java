package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

final class OrbitalStellarRenderer {
    private OrbitalStellarRenderer() {}

    static boolean draw(ShaderInstance shader, OrbitalCelestialFrame frame, OrbitalStellarBody star,
                     Vector3f position, int coronaSteps) {
        float radius = star.radius();
        float z = -(frame.localToView().m02()*position.x + frame.localToView().m12()*position.y
                + frame.localToView().m22()*position.z + frame.localToView().m32());
        float pixels = radius * frame.pixelsPerRadian()/Math.max(radius*.1f, z);
        if (z < -2.1f*radius || pixels <= 1.25f) return false;
        var region=frame.regionFor(new AABB(position.x,position.y,position.z,
                position.x,position.y,position.z).inflate(2.1*radius));
        if (!region.visible()) return false;
        try (var profile=StarLifterProfile.begin("Chaos.Celestial.StellarSurface", true)) {
            region.configure(frame.target(),shader,frame.localToClip(),frame.clipToLocal());
            shader.safeGetUniform("StarCenter").set(position.x,position.y,position.z,radius);
            shader.safeGetUniform("StarKind").set(star.kind().ordinal());
            shader.safeGetUniform("StarState").set(frame.seconds(),star.phase(),frame.intensity(),pixels);
            shader.safeGetUniform("GenesisActivity").set(frame.genesisActivity(position));
            shader.safeGetUniform("PocketRadius").set(frame.radius());
            shader.safeGetUniform("HasSceneDepth").set(frame.sceneDepth()?1:0);
            if (!frame.sceneDepth()) shader.setSampler("SceneDepth",0);
            shader.safeGetUniform("CoronaSteps").set(Math.clamp(coronaSteps, 6, 40));
            OrbitalUniverse.drawFieldQuad(shader,true,true);
            StarLifterProfile.draw(profile,1,4,0);
        }
        return true;
    }
}
