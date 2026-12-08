package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

final class OrbitalNebulaRenderer {
    private OrbitalNebulaRenderer() {}

    static void draw(ShaderInstance shader, OrbitalCelestialFrame frame, OrbitalNebulaDetail detail,
                     int steps, float opacity) {
        var body=detail.body();
        var center=body.center();
        var orientation=body.orientation();
        var axes=body.radii();
        var region=frame.regionFor(new AABB(center.x,center.y,center.z,center.x,center.y,center.z).inflate(body.radius()));
        if(!region.visible() || opacity<=.001f) return;
        try(var timer=StarLifterProfile.begin("Chaos.Celestial.NebulaVolume",true)) {
            region.configure(frame.target(),shader,frame.localToClip(),frame.clipToLocal());
            shader.safeGetUniform("CloudCenter").set(center.x,center.y,center.z,body.radius());
            var axis=new Vector3f();
            orientation.transform(axis.set(1,0,0)).div(axes.x);
            shader.safeGetUniform("CloudX").set(axis.x,axis.y,axis.z);
            orientation.transform(axis.set(0,1,0)).div(axes.y);
            shader.safeGetUniform("CloudY").set(axis.x,axis.y,axis.z);
            orientation.transform(axis.set(0,0,1)).div(axes.z);
            shader.safeGetUniform("CloudZ").set(axis.x,axis.y,axis.z);
            shader.safeGetUniform("CloudState").set(frame.seconds(),detail.phase(),frame.intensity(),opacity);
            shader.safeGetUniform("GenesisActivity").set(frame.genesisActivity(center));
            shader.safeGetUniform("CloudKind").set(detail.shape().ordinal());
            shader.safeGetUniform("CloudSteps").set(Math.clamp(steps,12,96));
            shader.safeGetUniform("PocketRadius").set(frame.radius());
            shader.safeGetUniform("HasSceneDepth").set(frame.sceneDepth()?1:0);
            if(!frame.sceneDepth()) shader.setSampler("SceneDepth",0);
            OrbitalUniverse.drawFieldQuad(shader,true,true);
            StarLifterProfile.draw(timer,1,4,0);
        }
    }
}
