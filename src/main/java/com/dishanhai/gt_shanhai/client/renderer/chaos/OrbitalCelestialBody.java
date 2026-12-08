package com.dishanhai.gt_shanhai.client.renderer.chaos;

import org.joml.Vector3f;

/** The center and enclosing radius are in blocks relative to the pocket's geometric center. */
interface OrbitalCelestialBody {
    enum Family { STELLAR, GALACTIC, OPTICAL, VOLUME, POINT_PROXY }

    Family family();

    Vector3f center();

    float radius();
}
