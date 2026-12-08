package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.client.renderer.blackhole.KerrGeometry;
import com.dishanhai.gt_shanhai.client.renderer.blackhole.KerrThinDisk;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

record OrbitalCompactBody(Vector3f center, float radius, Kind kind, Vector3f spinAxis,
                         float inclination, float rate, float phase, boolean jet, Disk disk) implements OrbitalCelestialBody {
    enum Kind { KERR, NEUTRON_STAR, MAGNETAR, PULSAR }
    record Disk(float spin, float horizon, float inner, float outer, float progradeImpact,
                float retrogradeImpact, float peak, float[] sqrtFlux) {
        static Disk create(float spin) {
            var geometry=new KerrGeometry(spin);
            float outer=22;
            float[] flux=KerrThinDisk.sample(geometry,1,outer);
            float peak=0;
            for (float value:flux) peak=Math.max(peak,value);
            float prograde=(float)geometry.sphericalPhotonOrbit(geometry.equatorialPhotonOrbit(1)).axialMomentum();
            float retrograde=(float)geometry.sphericalPhotonOrbit(geometry.equatorialPhotonOrbit(-1)).axialMomentum();
            return new Disk(spin,(float)geometry.outerHorizon(),(float)geometry.isco(1),outer,
                    prograde,retrograde,peak,flux);
        }
    }

    static OrbitalCompactBody of(Kind kind, Vector3f center, float radius, Vector3f axis, long seed, boolean jets) {
        var random=new SplittableRandom(seed);
        float tilt=(float)random.nextDouble(.31,.91);
        float speed=switch(kind) {
            case PULSAR -> 1.54f;
            case MAGNETAR -> .46f;
            case NEUTRON_STAR -> .84f;
            case KERR -> .35f;
        };
        return new OrbitalCompactBody(new Vector3f(center),radius,kind,new Vector3f(axis).normalize(),tilt,speed,
                (float)random.nextDouble(2*Math.PI),jets,
                kind==Kind.KERR ? Disk.create((float)random.nextDouble(.62,.94)) : null);
    }

    /** Optical hosts retain the rare-body catalogue. Magnetic remnants occupy the outskirts of stellar associations. */
    static List<OrbitalCompactBody> select(long seed, OrbitalCosmicScene scene) {
        var out=new ArrayList<OrbitalCompactBody>();
        var random=new SplittableRandom(seed^0x974bec8a51aa2f33L);
        for(var galaxy:scene.galaxies) {
            var type=galaxy.type();
            if(type==OrbitalCosmicScene.Morphology.PULSAR) {
                out.add(of(Kind.PULSAR,galaxy.center(),galaxy.radius()*.24f,galaxy.axis(),random.nextLong(),true));
            } else if(type==OrbitalCosmicScene.Morphology.BLACK_HOLE || type==OrbitalCosmicScene.Morphology.SUPERMASSIVE_BLACK_HOLE
                    || type==OrbitalCosmicScene.Morphology.QUASAR) {
                boolean jets=type==OrbitalCosmicScene.Morphology.QUASAR
                        || type==OrbitalCosmicScene.Morphology.SUPERMASSIVE_BLACK_HOLE && galaxy.luminosity()>.61f;
                out.add(of(Kind.KERR,galaxy.center(),galaxy.radius(),galaxy.axis(),random.nextLong(),jets));
            }
        }
        var remnants=List.of(Kind.MAGNETAR, Kind.NEUTRON_STAR);
        int index=0;
        for (var cluster:scene.stellarClusters) {
            if(index>=remnants.size()) break;
            if(cluster.center().length()<.30f*OrbitalCosmicScene.RADIUS) continue;
            var host=scene.galaxies.get(cluster.galaxy());
            var site=new Vector3f(cluster.center()).fma(.67f*cluster.radius(),host.axis());
            out.add(of(remnants.get(index++),site,.09f+random.nextFloat()*.045f,host.axis(),random.nextLong(),true));
        }
        return List.copyOf(out);
    }

    @Override public Family family() { return kind==Kind.KERR ? Family.OPTICAL : Family.STELLAR; }

    OrbitalCompactBody at(Vector3f newCenter) {
        return new OrbitalCompactBody(newCenter,radius,kind,spinAxis,inclination,rate,phase,jet,disk);
    }
}
