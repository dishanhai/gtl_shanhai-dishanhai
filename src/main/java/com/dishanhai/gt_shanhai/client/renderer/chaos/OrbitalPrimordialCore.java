package com.dishanhai.gt_shanhai.client.renderer.chaos;

import org.joml.Vector3f;

import java.util.SplittableRandom;

/** One deterministic optical source at the domain origin, independent of object densities and graphics quality. */
record OrbitalPrimordialCore(float radius, float axisX, float axisY, float axisZ, float phase)
        implements OrbitalCelestialBody {
    static OrbitalPrimordialCore fromSeed(long seed, float pocketRadius) {
        var random = new SplittableRandom(seed ^ 0xe5f1b80a74c29d36L);
        double azimuth = random.nextDouble(Math.PI * 2);
        double tilt = random.nextDouble(.23, .61);
        return new OrbitalPrimordialCore(pocketRadius * (float) random.nextDouble(.102, .118),
                (float) (Math.cos(azimuth) * Math.sin(tilt)), (float) Math.cos(tilt),
                (float) (Math.sin(azimuth) * Math.sin(tilt)), (float) random.nextDouble(Math.PI * 2));
    }

    @Override public Family family() { return Family.OPTICAL; }
    @Override public Vector3f center() { return new Vector3f(); }
}
