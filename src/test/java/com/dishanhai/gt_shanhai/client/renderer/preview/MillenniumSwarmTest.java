package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumSwarm.*;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumSwarmTest {
    private record Vertex(Vector3f p, float u, float v, int material, int seed) {}

    private static List<Vertex> mesh() {
        var list = new ArrayList<Vertex>();
        emit((x,y,z,u,v,layer,material,seed,edge,fallback) -> {
            assertEquals(8, layer);
            assertEquals(255, edge);
            list.add(new Vertex(new Vector3f((float)x,(float)y,(float)z),u,v,material,seed));
        });
        return list;
    }

    private static List<Vertex> escorts(int group) {
        var list = new ArrayList<Vertex>();
        emitEscorts((x,y,z,u,v,layer,material,seed,edge,fallback) -> {
            assertEquals(8, layer);
            assertTrue(edge == 1 || edge == 2);
            assertTrue(material == WING || material == HUB || material == RIM);
            if (edge == group) list.add(new Vertex(new Vector3f((float)x,(float)y,(float)z),u,v,material,seed));
        });
        return list;
    }

    @Test
    void lightAnchorsFollowTheEightLargeHubs() {
        var main = mesh();
        assertEquals(8, LEADS);
        for (int i = 0; i < LEADS; i++) {
            int seed = leadSeed(i);
            assertEquals(Math.round(255f*i/LEADS),seed);
            var hub = main.stream().filter(v -> v.seed == seed && v.material == HUB).toList();
            // Opposite corners of the centrally symmetric octagonal prism bracket its centre.
            var p = hub.getFirst().p;
            var q = hub.stream().max(java.util.Comparator.comparingDouble(v -> v.p.distanceSquared(p)))
                    .orElseThrow().p;
            assertTrue(new Vector3f(p).lerp(q,.5f).distance(leadCenter(i)) < 1e-5f);
            assertEquals(-.22f,leadCenter(i).z,1e-5f);
        }
        assertThrows(IndexOutOfBoundsException.class, () -> leadCenter(LEADS));
        assertThrows(IndexOutOfBoundsException.class, () -> leadSeed(-1));
    }

    @Test
    void fourIndependentWingsAndOneHubPerCraft() {
        var list = mesh();
        assertEquals(list, mesh());
        assertEquals(24, list.stream().map(Vertex::seed).distinct().count());
        for (int i = 0; i < COUNT; i++) {
            int code = Math.round(i*255f/COUNT);
            var craft = list.stream().filter(v -> v.seed == code).toList();
            assertEquals(4*12*3, craft.stream().filter(v -> v.material == WING).count());
            assertEquals(12*3, craft.stream().filter(v -> v.material == HUB).count());
            assertEquals(5*16*3, craft.stream().filter(v -> v.material == RIM).count());
            var inverse = new Matrix4f().rotationZ((float)(i*Math.TAU/COUNT))
                    .translate(RADIUS,0,(i%3-1)*.22f).rotateY(.24f).invert();
            float scale = i%3 == 0 ? 1 : .68f;
            for (int arm = 0; arm < 4; arm++) {
                var dir = new Vector3f(1,0,0).rotateZ((float)(arm*Math.PI/2));
                double reach = craft.stream().filter(v -> v.material == WING)
                        .mapToDouble(v -> inverse.transformPosition(new Vector3f(v.p)).dot(dir)).max().orElseThrow();
                assertEquals(2*scale,reach,1e-5);
            }
        }
    }

    private record Edge(Vector3f a, Vector3f b) {}

    @Test
    void trianglesAreFiniteClosedAndConsistentlyWound() {
        checkTriangles(mesh());
        checkTriangles(escorts(1));
        checkTriangles(escorts(2));
    }

    private static void checkTriangles(List<Vertex> list) {
        Map<Edge,Integer> counts = new HashMap<>();
        for (int i = 0; i < list.size(); i += 3) {
            var a = list.get(i);
            var b = list.get(i+1);
            var c = list.get(i+2);
            assertEquals(a.material,b.material);
            assertEquals(a.material,c.material);
            assertTrue(a.p.isFinite() && b.p.isFinite() && c.p.isFinite());
            assertTrue(new Vector3f(b.p).sub(a.p).cross(new Vector3f(c.p).sub(a.p)).length() > .0005f);
            for (var e : List.of(new Edge(a.p,b.p), new Edge(b.p,c.p), new Edge(c.p,a.p))) {
                counts.merge(e,1,Integer::sum);
            }
        }
        for (var e : counts.keySet()) {
            assertEquals(1, counts.get(e));
            assertEquals(1, counts.get(new Edge(e.b,e.a)));
        }
    }

    // Midpoint is the closest point on a chord with endpoints on a sphere.
    private static double cageLimit() {
        return MillenniumGeometry.CAGE.stream().mapToDouble(s ->
                new Vector3f(s.from()).lerp(s.to(),.5f).length()-MillenniumGeometry.STRUT_RADIUS).min().orElseThrow();
    }

    @Test
    void continuousClearanceFromCageStarAndNeighbours() {
        double inner = cageLimit();
        double halfSpacing = RADIUS*Math.sin(Math.PI/COUNT);
        double min = Double.MAX_VALUE, max = 0, extent = 0;
        for (var v : mesh()) {
            int i = Math.round(v.seed*COUNT/255f);
            var center = new Vector3f(RADIUS,0,0).rotateZ((float)(i*Math.TAU/COUNT));
            min = Math.min(min, v.p.length());
            max = Math.max(max, v.p.length());
            extent = Math.max(extent, v.p.distance(center));
        }
        System.out.printf("vertex radii %.4f..%.4f, cage >= %.4f, orbit extent %.4f, half spacing %.4f%n",
                min,max,inner,extent,halfSpacing);
        assertTrue(max < inner-.5);
        assertTrue(RADIUS-extent > MillenniumGeometry.CORE_RADIUS+4);
        assertTrue(extent < halfSpacing-.25);
    }

    // A ball around each nominal centre bounds the entire solid, including triangle interiors.
    // The three rigid rotations preserve these disjoint radial intervals for all times.
    private static double craftExtent(List<Vertex> vertices, int count, float radius) {
        double extent = 0;
        for (var v : vertices) {
            int i = Math.round(v.seed * count / 255f);
            var centre = new Vector3f(radius,0,0).rotateZ((float)(i * Math.TAU / count));
            extent = Math.max(extent,v.p.distance(centre));
        }
        assertTrue(extent < radius * Math.sin(Math.PI / count) - .25);
        return extent;
    }

    @Test
    void escortShellsStayDisjointEvenAtOrbitCrossings() {
        var inner = escorts(1);
        var outer = escorts(2);
        assertEquals(12,inner.stream().map(Vertex::seed).distinct().count());
        assertEquals(18,outer.stream().map(Vertex::seed).distinct().count());
        assertEquals(INNER_COUNT * 4 * 36, inner.stream().filter(v -> v.material == WING).count());
        assertEquals(OUTER_COUNT * 2 * 36, outer.stream().filter(v -> v.material == WING).count());
        double a = craftExtent(inner,INNER_COUNT,INNER_RADIUS);
        double b = craftExtent(mesh(),COUNT,RADIUS);
        double c = craftExtent(outer,OUTER_COUNT,OUTER_RADIUS);
        System.out.printf("swarm radial bounds [%.4f, %.4f] [%.4f, %.4f] [%.4f, %.4f]%n",
                INNER_RADIUS-a,INNER_RADIUS+a,RADIUS-b,RADIUS+b,OUTER_RADIUS-c,OUTER_RADIUS+c);
        assertTrue(INNER_RADIUS - a > MillenniumGeometry.CORE_RADIUS + 1);
        assertTrue(INNER_RADIUS + a < RADIUS - b - .2);
        assertTrue(RADIUS + b < OUTER_RADIUS - c - .2);
        assertTrue(OUTER_RADIUS + c < cageLimit() - .2);
    }

    @Test
    void escortsHaveIndependentPeriodsAndOppositeDirectionsAcrossWrap() {
        for (int group : new int[]{1,2}) {
            int period = group == 1 ? 540 : 1080;
            float radius = group == 1 ? INNER_RADIUS : OUTER_RADIUS;
            for (int i = 0; i < 4; i++) {
                var heading = new Matrix4f().rotationY((float)(i*Math.PI*.5));
                var start = escort(new Matrix4f(heading),0,group);
                assertEquals(start,escort(new Matrix4f(heading),period,group));
                var x = new Vector3f(radius,0,0);
                var quarter = escort(new Matrix4f(heading),period/4.,group).transformPosition(new Vector3f(x));
                var expected = start.transformPosition(new Vector3f(0,group == 1 ? radius : -radius,0));
                assertTrue(quarter.distance(expected) < 1e-5f);
                var before = escort(new Matrix4f(heading),period-.01,group).transformPosition(new Vector3f(x));
                var after = escort(new Matrix4f(heading),.01,group).transformPosition(new Vector3f(x));
                assertEquals(2*radius*Math.sin(.01*Math.TAU/period),before.distance(after),1e-5);
                var local = escort(new Matrix4f(),197.25,group).transformPosition(new Vector3f(x));
                var world = escort(new Matrix4f(heading),197.25,group).transformPosition(new Vector3f(x));
                assertTrue(heading.transformPosition(local).distance(world) < 1e-5f);
            }
        }
        assertThrows(IllegalArgumentException.class, () -> escort(new Matrix4f(),0,0));
        assertThrows(IllegalArgumentException.class, () -> escort(new Matrix4f(),0,3));
    }

    @Test
    void orbitIsRigidAcrossHeadingsAndInterpolatesAcrossWrap() {
        var x = new Vector3f(RADIUS,0,0);
        for (int i = 0; i < 4; i++) {
            var heading = new Matrix4f().rotationY((float)(i*Math.PI*.5));
            var start = orbit(new Matrix4f(heading),0);
            assertEquals(start,orbit(new Matrix4f(heading),PERIOD));
            var before = orbit(new Matrix4f(heading),PERIOD-.01).transformPosition(new Vector3f(x));
            var after = orbit(new Matrix4f(heading),.01).transformPosition(new Vector3f(x));
            assertEquals(2*RADIUS*Math.sin(.01*Math.TAU/PERIOD),before.distance(after),1e-5);
            var quarter = orbit(new Matrix4f(heading),PERIOD/4.).transformPosition(new Vector3f(x));
            assertEquals(0f,start.transformPosition(new Vector3f(x)).dot(quarter),.00015f);
            var local = orbit(new Matrix4f(),197.25).transformPosition(new Vector3f(x));
            var world = orbit(new Matrix4f(heading),197.25).transformPosition(new Vector3f(x));
            assertTrue(heading.transformPosition(local).distance(world) < 1e-5);
        }
    }
}
