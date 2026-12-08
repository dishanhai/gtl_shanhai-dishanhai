package com.dishanhai.gt_shanhai.client.renderer.chaos;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Shortest material paths on the existing curved cluster graph, with two asymmetrical jet inlets. */
final class OrbitalGenesisNetwork {
    record Span(Vector3f a,Vector3f b,float width,float distance,float weight) {}
    record Node(Vector3f position,float distance,int degree) {}
    record Zones(float horizon,float ejecta,float formation,float mature,float deep) {}
    private record Edge(int a,int b,Vector3f[] samples,float length,float width) {}
    final List<Span> spans;
    final List<Node> nodes;
    final float phase;
    final float extent;
    private final Vector3f[] pickup = new Vector3f[6];

    OrbitalGenesisNetwork(OrbitalCosmicScene scene,OrbitalPrimordialCore core) {
        phase=core.phase();
        var ids=new LinkedHashMap<Vector3f,Integer>();
        var edges=new ArrayList<Edge>();
        for(var f:scene.network) {
            int a=vertex(ids,f.start()), b=vertex(ids,f.end());
            if(a==b) continue;
            var points=new Vector3f[13];
            for(int i=0;i<points.length;i++) points[i]=f.at(i/(float)(points.length-1));
            edges.add(new Edge(a,b,points,length(points),f.width()));
        }
        var points=new ArrayList<>(ids.keySet());
        var spans=new ArrayList<Span>();
        var activeNodes=new ArrayList<Node>();
        int count=points.size();
        var distance=new float[count];
        var degree=new int[count];
        var parent=new Edge[count];
        var done=new boolean[count];
        Arrays.fill(distance,Float.POSITIVE_INFINITY);
        for(var e:edges) { degree[e.a]++; degree[e.b]++; }
        var axis=new Vector3f(core.axisX(),core.axisY(),core.axisZ());
        int previous=-1;
        for(int side:new int[]{1,-1}) {
            var pole=new Vector3f(axis).mul(side);
            var launch=new Vector3f(pole).mul(1.08f*core.radius());
            var tangent=new Vector3f(pole).cross(.7f,.14f,.9f).normalize();
            var desired=new Vector3f(pole).mul(3.7f*core.radius()).fma(side==1?1.2f:2.9f,tangent);
            int root=-1;
            float best=Float.POSITIVE_INFINITY;
            for(int i=0;i<count;i++) {
                var at=points.get(i);
                if(i==previous || at.length()<core.radius()*1.65f || degree[i]<2) continue;
                float score=at.distanceSquared(desired)/(1+.12f*Math.min(5,degree[i]));
                if(score<best) { best=score; root=i; }
            }
            if(root<0) continue;
            var end=points.get(root);
            var one=new Vector3f(launch).fma(core.radius()*(side==1?2.48f:1.94f),pole);
            var two=new Vector3f(end).lerp(one,.32f).fma(side==1?2.0f:-1.4f,tangent);
            var curve=new Vector3f[16];
            for(int i=0;i<curve.length;i++) {
                float t=i/(float)(curve.length-1),u=1-t;
                curve[i]=new Vector3f(launch).mul(u*u*u).fma(3*u*u*t,one).fma(3*u*t*t,two).fma(t*t*t,end);
            }
            distance[root]=append(spans,curve,false,0,side==1?.145f:.101f,side==1?1:.72f);
            previous=root;
        }
        for(int iter=0;iter<count;iter++) {
            int best=-1;
            for(int i=0;i<count;i++) if(!done[i] && Float.isFinite(distance[i]) && (best<0||distance[i]<distance[best])) best=i;
            if(best<0) break;
            done[best]=true;
            for(var e:edges) {
                if(e.a!=best && e.b!=best) continue;
                int next=e.a==best?e.b:e.a;
                float proposed=distance[best]+e.length;
                if(proposed<distance[next]) { distance[next]=proposed; parent[next]=e; }
            }
        }
        var reached=new ArrayList<Integer>();
        for(int i=0;i<count;i++) if(done[i]) reached.add(i);
        reached.sort(Comparator.comparingDouble(i->distance[i]));
        var tree=new HashSet<Edge>();
        var lit=new boolean[count];
        for(int i:reached) {
            if(activeNodes.size()>=38) break;
            activeNodes.add(new Node(points.get(i),distance[i],degree[i]));
            lit[i]=true;
            var e=parent[i];
            if(e==null) continue;
            tree.add(e);
            int other=e.a==i?e.b:e.a;
            float width=Math.clamp(.078f+.052f*e.width,.082f,.17f);
            append(spans,e.samples,e.b!=i,distance[other],width,.57f+.10f*Math.min(3,degree[i]));
        }
        // Other connected components and non-tree bridges keep their actual positions.
        // A disconnected filament cannot receive a pulse from the core.
        for(var e:edges) {
            if(tree.contains(e)) continue;
            boolean reverse=distance[e.b]<distance[e.a];
            int root=reverse?e.b:e.a;
            float path=lit[root]?distance[root]:-8192;
            append(spans,e.samples,reverse,path,Math.clamp(.095f+.095f*e.width,.10f,.25f),
                    lit[root]?.33f:.23f+.038f*Math.min(4,degree[root]));
        }
        for(int i=0;i<count;i++) {
            if(!lit[i] && degree[i]>1) activeNodes.add(new Node(points.get(i),-8192,degree[i]));
        }
        this.spans=List.copyOf(spans);
        this.nodes=List.copyOf(activeNodes);
        extent=activeNodes.stream().map(Node::distance).max(Float::compareTo).orElse(0f);
        for (int port = 0; port < pickup.length; port++) {
            int portAxis = port / 2;
            float sign = (port & 1) == 0 ? -1 : 1;
            var goal = new Vector3f().setComponent(portAxis, sign * OrbitalCosmicScene.RADIUS * .68f);
            var node = activeNodes.stream().filter(n -> n.distance() >= 0
                            && n.position().get(portAxis) * sign > OrbitalCosmicScene.RADIUS * .34f)
                    .min(Comparator.comparingDouble(n -> n.position().distanceSquared(goal)));
            pickup[port] = node.map(Node::position).orElse(null);
        }
    }

    Vector3f pickup(int port) { return pickup[port]; }

    private static int vertex(Map<Vector3f,Integer> ids,Vector3f position) {
        return ids.computeIfAbsent(position,key->ids.size());
    }

    private static float length(Vector3f[] p) {
        float value=0;
        for(int i=1;i<p.length;i++) value+=p[i].distance(p[i-1]);
        return value;
    }

    private static float append(List<Span> spans,Vector3f[] points,boolean reverse,float start,float width,float weight) {
        float path=start;
        for(int i=1;i<points.length;i++) {
            var a=points[reverse?points.length-i:i-1];
            var b=points[reverse?points.length-1-i:i];
            if(a.distanceSquared(b)<.000001f) continue;
            spans.add(new Span(a,b,width,path,weight));
            path+=a.distance(b);
        }
        return path;
    }

    static float period(float phase) { return OrbitalCosmicEvents.PERIOD/(145+Math.round(4*phase)); }

    static float waveDistance(float seconds,float phase) {
        double cycles=(145+Math.round(4*phase))*(double)seconds/OrbitalCosmicEvents.PERIOD+phase/(2*Math.PI);
        return (float)((cycles-Math.floor(cycles))*period(phase)*1.38-1.2);
    }

    static float pulse(float wave,float path) {
        float x=(wave-path)/1.95f;
        if(Math.abs(x)>2.65f) return 0;
        return (float)Math.exp(-x*x);
    }

    OrbitalCosmicEvents.Sample localEvent(float seconds) {
        float wave=waveDistance(seconds,phase);
        if(wave<1 || wave>extent+4) return null;
        Node best=null;
        float high=.13f;
        for(var node:nodes) {
            float p=pulse(wave,node.distance)*Math.min(1,.53f+.12f*node.degree);
            if(p>high) { high=p; best=node; }
        }
        if(best==null) return null;
        var p=best.position;
        return new OrbitalCosmicEvents.Sample(p.x,p.y,p.z,2.62f,high*.78f,1);
    }

    static Zones zones(Vector3f p,float radius,float phase) {
        float r=p.length()/radius;
        float bend=(float)(.055*Math.sin(.29*p.x+.17*p.z+phase)+.044*Math.cos(.25*p.y-.22*p.z-phase));
        float d=r+bend*Math.min(1,r*3);
        float h=fall(d,.09f,.20f),e=fall(d,.22f,.43f),f=fall(d,.43f,.68f),m=fall(d,.72f,1.00f);
        return new Zones(h,e-h,f-e,m-f,1-m);
    }

    private static float fall(float x,float a,float b) {
        float v=Math.clamp((x-a)/(b-a),0,1);
        return 1-v*v*(3-2*v);
    }
}
