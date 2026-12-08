package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.CosmicQuality;
import com.mojang.blaze3d.pipeline.RenderTarget;
import org.joml.Matrix4f;

/** A synchronous view of one site. Matrices and the depth snapshot belong to the current draw. */
record OrbitalCelestialFrame(long seed, RenderTarget target, Matrix4f localToView, Matrix4f projection,
                            Matrix4f localToClip, Matrix4f clipToLocal, OrbitalUniverse.ScreenRegion region,
                            float radius, float seconds, float intensity, float extraction, int extractorMask,
                            boolean sceneDepth, CosmicQuality quality, Sampling sampling, OrbitalGenesisNetwork genesis) {
    OrbitalCelestialFrame(long seed, RenderTarget target, Matrix4f localToView, Matrix4f projection,
                          Matrix4f localToClip, Matrix4f clipToLocal, OrbitalUniverse.ScreenRegion region,
                          float radius,float seconds,float intensity,float extraction,int extractorMask,
                          boolean sceneDepth,CosmicQuality quality,Sampling sampling) {
        this(seed,target,localToView,projection,localToClip,clipToLocal,region,radius,seconds,intensity,extraction,
                extractorMask,sceneDepth,quality,sampling,null);
    }

    float genesisActivity(org.joml.Vector3f position) {
        if(genesis==null || !quality.events()) return 0;
        var event=genesis.localEvent(seconds);
        if(event==null) return 0;
        float d=position.distance(event.x(),event.y(),event.z())/event.radius();
        return event.intensity()*Math.max(0,1-d*d);
    }
    record Sampling(float backdrop, float web, float galaxyInterior, float galaxyDensity, float volume,
                    int volumeDetail, boolean ultraVolume, int primordialDetail) {
        Sampling(float backdrop, float web, float galaxyInterior, float galaxyDensity, float volume,
                 int volumeDetail, boolean ultraVolume) {
            this(backdrop, web, galaxyInterior, galaxyDensity, volume, volumeDetail, ultraVolume, -1);
        }
    }

    float pixelsPerRadian() {
        return target.viewHeight * Math.abs(projection.m11()) * .5f;
    }

    OrbitalUniverse.ScreenRegion regionFor(net.minecraft.world.phys.AABB bounds) {
        return region.intersect(OrbitalUniverse.ScreenRegion.project(localToClip, bounds, target));
    }

    float volumeWeight() {
        float projectedRadius = radius * pixelsPerRadian() / Math.max(radius, -localToView.m32());
        return Math.clamp((projectedRadius - 5) / 18, 0, 1);
    }

    int volumeSteps() {
        int steps = OrbitalUniverse.pocketSteps(sampling.volume(), sampling.ultraVolume());
        return sceneDepth ? steps : Math.min(steps, 22);
    }

    int volumeLod() {
        return sampling.ultraVolume() && region.area() <= 180_000 ? 0 : Math.max(1, sampling.volumeDetail());
    }

    int primordialSteps() {
        int dedicated = sampling.primordialDetail();
        if (dedicated == 0 || (dedicated < 0 && sampling.ultraVolume())) return 80;
        return switch (dedicated < 0 ? sampling.volumeDetail() : dedicated) {
            case 0 -> 64;
            case 1 -> 54;
            case 2 -> 42;
            case 3 -> 30;
            default -> 22;
        };
    }
}
