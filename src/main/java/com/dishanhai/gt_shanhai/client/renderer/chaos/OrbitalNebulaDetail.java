package com.dishanhai.gt_shanhai.client.renderer.chaos;

import java.util.SplittableRandom;

/** The close optical structure inherits the placement, orientation and scale of its existing atlas body. */
record OrbitalNebulaDetail(OrbitalNebulae.Nebula body, Shape shape, float phase) {
    enum Shape { PILLARS, HORSEHEAD, RING, BIPOLAR, SUPERNOVA, FILAMENT, SHELL, EMISSION, MOLECULAR, WIND_CARVED, REFLECTION }

    static OrbitalNebulaDetail from(long seed, OrbitalNebulae.Nebula body) {
        var p = body.center();
        long key = (long) Float.floatToIntBits(p.x) * 0x9e3779b97f4a7c15L
                + (long) Float.floatToIntBits(p.y) * 0x632be59bd9b4e019L + Float.floatToIntBits(p.z);
        var random = new SplittableRandom(seed ^ key);
        var shape = switch (body.kind()) {
            case NURSERY -> Shape.PILLARS;
            case DARK -> Shape.HORSEHEAD;
            case PLANETARY -> random.nextBoolean() ? Shape.RING : Shape.BIPOLAR;
            case SUPERNOVA -> random.nextInt(3) == 0 ? Shape.SHELL : Shape.SUPERNOVA;
            case INTERGALACTIC -> Shape.FILAMENT;
            case EMISSION -> Shape.EMISSION;
            case MOLECULAR -> Shape.MOLECULAR;
            case DIFFUSE -> Shape.WIND_CARVED;
            case REFLECTION -> Shape.REFLECTION;
        };
        return new OrbitalNebulaDetail(body, shape, random.nextFloat() * (float)(2 * Math.PI));
    }
}
