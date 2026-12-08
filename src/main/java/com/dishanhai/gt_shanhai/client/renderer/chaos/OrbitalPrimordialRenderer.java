package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.AABB;

final class OrbitalPrimordialRenderer {
    private OrbitalPrimordialRenderer() {}

    static OrbitalUniverse.ScreenRegion area(OrbitalCelestialFrame frame, OrbitalPrimordialCore core) {
        float r = core.radius();
        double x = Math.max(3.8, 5.85 * Math.abs(core.axisX()) + 1.45) * r;
        double y = Math.max(3.8, 5.85 * Math.abs(core.axisY()) + 1.45) * r;
        double z = Math.max(3.8, 5.85 * Math.abs(core.axisZ()) + 1.45) * r;
        return project(frame,x,y,z);
    }

    static OrbitalUniverse.ScreenRegion lensArea(OrbitalCelestialFrame frame, OrbitalPrimordialCore core) {
        double r=3.6*core.radius();
        return project(frame,r,r,r);
    }

    private static OrbitalUniverse.ScreenRegion project(OrbitalCelestialFrame frame, double x, double y, double z) {
        return frame.regionFor(new AABB(-x, -y, -z, x, y, z));
    }

    /** The source contains linear internal radiance. The caller binds a different draw attachment. */
    static void draw(ShaderInstance shader, OrbitalCelestialFrame frame, OrbitalPrimordialCore core,
                     OrbitalUniverse.ScreenRegion bounds, OrbitalUniverse.ScreenRegion optical,
                     int source, float lens, int samples, OrbitalVolumeTarget volume) {
        if (frame.intensity() <= .001f || !bounds.visible()) return;
        try (var profile = StarLifterProfile.begin("Chaos.Celestial.PrimordialWhiteHole", true)) {
            shader.safeGetUniform("HasSceneDepth").set(frame.sceneDepth() ? 1 : 0);
            if (!frame.sceneDepth()) shader.setSampler("SceneDepth", 0);
            shader.safeGetUniform("PocketRadius").set(frame.radius());
            shader.safeGetUniform("CoreAxis").set(core.axisX(), core.axisY(), core.axisZ(), core.radius());
            shader.safeGetUniform("CoreState").set(frame.seconds(), core.phase(), frame.intensity(), lens);
            float wave = frame.genesis() != null && frame.quality().events()
                    ? OrbitalGenesisNetwork.waveDistance(frame.seconds(), frame.genesis().phase) : -100;
            shader.safeGetUniform("GenesisPulse").set(OrbitalGenesisNetwork.pulse(wave, 0));
            shader.safeGetUniform("GenesisRelease").set(wave / core.radius(), frame.extraction());
            shader.safeGetUniform("CoreSteps").set(Math.clamp(samples, 12, 96));
            shader.setSampler("CoreMedium", 0);
            boolean refract = lens > 0 && source != 0 && optical.visible();
            if (refract) {
                try (var warp=StarLifterProfile.begin("Chaos.Celestial.PrimordialLens",true)) {
                    optical.configure(frame.target(),shader,frame.localToClip(),frame.clipToLocal());
                    shader.safeGetUniform("InternalWindow").set(optical.left()+.5f,optical.bottom()+.5f,
                            optical.right()-.5f,optical.top()-.5f);
                    shader.safeGetUniform("CoreLayer").set(0);
                    shader.setSampler("PocketColor",source);
                    OrbitalUniverse.replaceFieldQuad(shader);
                    StarLifterProfile.draw(warp,1,4,0);
                }
            }
            bounds.configure(frame.target(),shader,frame.localToClip(),frame.clipToLocal());
            shader.setSampler("PocketColor",0);
            boolean scaled = samples <= 54 && bounds.area() >= (samples > 42 ? 140_000 : 24_000)
                    && volume.primordialGas(frame,bounds,shader);
            try (var emission=StarLifterProfile.begin(scaled ? "Chaos.Celestial.PrimordialGasResolve"
                    : "Chaos.Celestial.PrimordialEmission",true)) {
                bounds.configure(frame.target(),shader,frame.localToClip(),frame.clipToLocal());
                shader.safeGetUniform("CoreLayer").set(scaled ? 3 : 1);
                OrbitalUniverse.drawFieldQuad(shader,true,true);
                StarLifterProfile.draw(emission,1,4,0);
            }
            int draws = 1 + (refract ? 1 : 0) + (scaled ? 1 : 0);
            StarLifterProfile.draw(profile, draws, draws * 4, 0);
        }
    }
}
