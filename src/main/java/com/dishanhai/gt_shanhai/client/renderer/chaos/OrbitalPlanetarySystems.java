package com.dishanhai.gt_shanhai.client.renderer.chaos;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.SplittableRandom;

/** Sparse systems orbit existing stellar hosts at a smaller spatial scale than their parent galaxies. */
record OrbitalPlanetarySystems(List<Planet> planets, Binary binary, List<Event> events) {
    enum Kind { GAS_GIANT, RINGED, LAVA, ICE, TERRESTRIAL }
    enum Phenomenon { TIDAL_DISRUPTION, SUPERNOVA, CLUSTER_LENS }
    record Orbit(Vector3f x,Vector3f z,float semimajor,float eccentricity,int revolutions,float phase) {
        Vector3f offset(float seconds,Vector3f out) {
            double mean=2*Math.PI*revolutions*(seconds%18_000)/18_000+phase;
            double u=mean+eccentricity*Math.sin(mean);
            for(int i=0;i<3;i++) u-=(u-eccentricity*Math.sin(u)-mean)/(1-eccentricity*Math.cos(u));
            return out.set(x).mul(semimajor*((float)Math.cos(u)-eccentricity))
                    .fma((float)(semimajor*Math.sqrt(1-eccentricity*eccentricity)*Math.sin(u)),z);
        }
    }
    record Planet(Kind kind,OrbitalStellarBody host,float radius,Orbit orbit,Vector3f axis,float phase) {
        Vector3f position(float time) { return orbit.offset(time,new Vector3f()).add(host.position(time,new Vector3f())); }
        Vector3f sunlight(float time) { return orbit.offset(time,new Vector3f()).negate().normalize(); }
    }
    record Binary(OrbitalStellarBody host,OrbitalStellarBody secondary,OrbitalCompactBody compact,Orbit orbit,float massRatio) {
        Vector3f primary(float t) { return orbit.offset(t,new Vector3f()).mul(-massRatio).add(host.position(t,new Vector3f())); }
        Vector3f companion(float t) { return orbit.offset(t,new Vector3f()).mul(1-massRatio).add(host.position(t,new Vector3f())); }
    }
    record Event(Phenomenon kind,Vector3f center,float radius,Vector3f axis,float phase,float period) {
        float stage(float t) {
            double cycles=(t%18_000)/period+phase;
            return (float)(cycles-Math.floor(cycles));
        }
        float timeAt(float fraction) { return (1-phase+fraction)*period; }
    }

    static OrbitalPlanetarySystems create(long seed,OrbitalCosmicScene scene,List<OrbitalStellarBody> stars) {
        var random=new SplittableRandom(seed^0x86a4911bfdb2ad25L);
        var hosts=new ArrayList<>(stars);
        for(int i=hosts.size();i>1;i--) Collections.swap(hosts,i-1,random.nextInt(i));
        var kinds=new ArrayList<>(List.of(Kind.values()));
        for(int i=kinds.size();i>1;i--) Collections.swap(kinds,i-1,random.nextInt(i));
        var planets=new ArrayList<Planet>();
        int sites=Math.min(hosts.size(),2+random.nextInt(2));
        for(int i=0;i<sites;i++) {
            var host=hosts.get(i);
            var plane=new Vector3f(host.host().axis()).rotateX(random.nextFloat(-.38f,.38f)).normalize();
            int count=1+random.nextInt(2);
            for(int j=0;j<count;j++) {
                var kind=kinds.get(planets.size()%kinds.size());
                float radius=host.radius()*(kind==Kind.GAS_GIANT||kind==Kind.RINGED?.23f:.115f)*random.nextFloat(.85f,1.16f);
                float distance=Math.max(.46f,host.radius()*2.65f)*(1+1.39f*j);
                var orbit=orbit(plane,distance,j,random);
                var axis=new Vector3f(plane).rotateX(random.nextFloat(.17f,.54f)).rotateZ(random.nextFloat(.09f,.48f)).normalize();
                planets.add(new Planet(kind,host,radius,orbit,axis,random.nextFloat()*6.2831853f));
            }
        }
        Binary binary=null;
        if(hosts.size()>sites) {
            var primary=hosts.get(sites);
            var direction=primary.host().axis();
            float size=primary.radius()*.63f;
            boolean compact=random.nextInt(4)==0;
            var companion=compact?null:new OrbitalStellarBody(new Vector3f(),size,
                    primary.kind()==OrbitalStellarBody.Kind.BLUE_GIANT?OrbitalStellarBody.Kind.YELLOW_DWARF:OrbitalStellarBody.Kind.RED_DWARF,
                    random.nextFloat()*6.2831853f,null,0);
            var hole=compact?OrbitalCompactBody.of(OrbitalCompactBody.Kind.KERR,new Vector3f(),size,direction,random.nextLong(),false):null;
            binary=new Binary(primary,companion,hole,orbit(direction,Math.max(.63f,3.6f*primary.radius()),0,random),compact?.63f:.32f);
        }
        var events=new ArrayList<Event>();
        for(var g:scene.galaxies) {
            Phenomenon kind=switch(g.type()) {
                case BLACK_HOLE -> Phenomenon.TIDAL_DISRUPTION;
                case SUPERNOVA_REMNANT -> Phenomenon.SUPERNOVA;
                case SUPERMASSIVE_BLACK_HOLE, QUASAR -> Phenomenon.CLUSTER_LENS;
                default -> null;
            };
            if(kind==null || events.stream().anyMatch(e->e.kind==kind)) continue;
            float radius=g.radius()*(kind==Phenomenon.CLUSTER_LENS?2.8f:kind==Phenomenon.TIDAL_DISRUPTION?1.5f:1.08f);
            if(g.center().length()+radius>OrbitalCosmicScene.RADIUS-.15f) continue;
            events.add(new Event(kind,g.center(),radius,g.axis(),random.nextFloat(),18_000f/(23+random.nextInt(19))));
        }
        return new OrbitalPlanetarySystems(List.copyOf(planets),binary,List.copyOf(events));
    }

    private static Orbit orbit(Vector3f normal,float distance,int index,SplittableRandom random) {
        var ref=new Vector3f(Math.abs(normal.y)>.9f?1:0,Math.abs(normal.y)>.9f?0:1,0);
        var x=ref.cross(normal).normalize();
        var z=new Vector3f(normal).cross(x).normalize();
        int rate=Math.max(1,Math.round(random.nextFloat(19,34)/(1+index*1.53f)));
        return new Orbit(x,z,distance,random.nextFloat(.018f,.14f),rate,random.nextFloat()*6.2831853f);
    }
}
