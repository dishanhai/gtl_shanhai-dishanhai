
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.concurrent.atomic.AtomicInteger;

import static com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalCoreHologramMap.Mode.*;
import static org.junit.jupiter.api.Assertions.*;

final class OrbitalCoreHologramTest {
    @Test void onlyTheExactFormedAndInstalledRiftDisplaysAnything() {
        assertEquals(OFF, OrbitalCoreHologramMap.mode(false,true,true,true,true,false,false));
        assertEquals(OFF, OrbitalCoreHologramMap.mode(true,false,true,true,true,false,false));
        assertEquals(OFF, OrbitalCoreHologramMap.mode(true,true,false,true,true,false,false));
        assertEquals(MAP, OrbitalCoreHologramMap.mode(true,true,true,false,false,false,false));
    }

    @Test void runningEffectsNeedPowerAndComputationAndDoNotOverrideReducedMotion() {
        assertEquals(MAP, OrbitalCoreHologramMap.mode(true,true,true,false,true,false,false));
        assertEquals(MAP, OrbitalCoreHologramMap.mode(true,true,true,true,false,false,false));
        assertEquals(MAP, OrbitalCoreHologramMap.mode(true,true,true,true,true,true,false));
        assertEquals(MAP, OrbitalCoreHologramMap.mode(true,true,true,true,true,false,true));
        assertEquals(SIGNAL, OrbitalCoreHologramMap.mode(true,true,true,true,true,false,false));
    }

    @Test void projectorRemainsAReadableBlueprintAfterWorkReceiptExpires() {
        var fresh = new com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity.VisualState(
                net.minecraft.core.BlockPos.ZERO,1,"computing",true,8,100,72,2,0,0,0,63,0,0,0,0,0,7,1,
                true,true,true,true,null,null,0,18,8,0,true,true,100);
        assertEquals(MAP, OrbitalCoreHologram.mode(fresh,99,true,false,false));
        assertEquals(SIGNAL, OrbitalCoreHologram.mode(fresh,100,true,false,false));
        assertEquals(SIGNAL, OrbitalCoreHologram.mode(fresh,140,true,false,false));
        assertEquals(MAP, OrbitalCoreHologram.mode(fresh,141,true,false,false));
        assertEquals(OFF, OrbitalCoreHologram.mode(fresh,141,false,false,false));
    }

    @Test void fixtureChecksAreRateLimitedAndCanBeInvalidatedAtTheSameTick() {
        var monitor = new OrbitalCoreHologram.Fixture();
        var calls = new AtomicInteger();
        assertTrue(monitor.installed(12, () -> calls.incrementAndGet() == 1));
        for (int t=12;t<16;t++) assertTrue(monitor.installed(t, () -> calls.incrementAndGet() == 1));
        assertEquals(1, calls.get());
        assertFalse(monitor.installed(16, () -> calls.incrementAndGet() == 1));
        assertEquals(2, calls.get());
        monitor.forget();
        assertTrue(monitor.installed(16, () -> {calls.incrementAndGet();return true;}));
        assertEquals(3, calls.get());
    }

    @Test void sectionHasTrueDepthAndFitsTheFrustumEvenDuringMaximumLift() {
        var seen = new AtomicInteger();
        var colors = new HashSet<Integer>();
        var depths = new HashSet<Float>();
        var roles = new HashSet<Integer>();
        OrbitalCoreHologramMap.draw((x,y,z,c,u,v) -> {
            int role = (int)Math.floor(u/2);
            float uv=u-2*role, travel=(role==2||role==3)?OrbitalCoreRelief.LIFT_Y:0;
            assertAll(() -> assertTrue(Float.isFinite(x)&&x>=4.21f&&x<=6.79f),
                    () -> assertTrue(Float.isFinite(y)&&y-travel>=34.01f&&y+travel<=35.89f),
                    () -> assertTrue(z>=OrbitalCoreRelief.NEAR_Z && z<=OrbitalCoreRelief.FAR_Z),
                    () -> assertTrue(uv>=0&&uv<=1&&v>=0&&v<=1));
            seen.incrementAndGet();colors.add(c);depths.add(z);roles.add(role);
        });
        assertEquals(0,seen.get()%4);
        assertTrue(seen.get()>700 && seen.get()<=1800, "vertex budget: "+seen.get());
        assertTrue((seen.get()*24L)<=43_200L, "one bounded static Position/Color/UV mesh");
        assertTrue(colors.size()>=8); assertTrue(depths.size()>16);
        assertEquals(java.util.Set.of(0,1,2,3,4),roles);
        assertTrue(java.util.Collections.max(depths)-java.util.Collections.min(depths)>.32f);
    }

    @Test void physicalPlatenSweepsStayAboveTheCrystalAndInsideTheOptionalFixture() {
        var parts = new AtomicInteger();
        OrbitalCoreHologramMap.draw((x,y,z,c,u,v)->{
            if ((int)(u/2)!=3) return;
            parts.incrementAndGet();
            assertTrue(x>5 && x<6 && z>14 && z<15);
            assertTrue(y-OrbitalCoreRelief.LIFT_Y>34.09f && y+OrbitalCoreRelief.LIFT_Y<34.42f);
        });
        assertTrue(parts.get()>100);
    }

    @Test void mapRouteNeverLeadsVisitorsThroughAnOccupiedChamber() throws java.io.IOException {
        // Use the actual distributed-layout source, not another hand-drawn grid.
        try (var raw = java.nio.file.Files.newInputStream(java.nio.file.Path.of(
                "tools/chaos/rift/chaos_orbital_rift_sealed.json.gz"));
             var rd = new java.io.InputStreamReader(new java.util.zip.GZIPInputStream(raw),
                     java.nio.charset.StandardCharsets.UTF_8)) {
            var layout = com.google.gson.JsonParser.parseReader(rd).getAsJsonObject();
            var origin = layout.getAsJsonArray("origin"); var aisles = layout.getAsJsonArray("aisles");
            var predicates = layout.getAsJsonObject("predicates");
            int x = 21, z = 0;
            for (var next : OrbitalCoreRelief.HOST_ROUTE) {
                assertTrue(x == next.x() || z == next.z(), "orthogonal service route");
                int dx = Integer.signum(next.x()-x), dz = Integer.signum(next.z()-z);
                while (true) {
                    for (int y=31; y<=33; y++) {
                        char key = aisles.get(z+origin.get(2).getAsInt()).getAsJsonArray()
                                .get(y+origin.get(1).getAsInt()).getAsString().charAt(x+origin.get(0).getAsInt());
                        String type = predicates.getAsJsonObject(String.valueOf(key)).get("type").getAsString();
                        assertTrue(y == 31 ? type.equals("block") : (type.equals("air") || type.equals("any")),
                                "unwalkable cell " + x + "," + y + "," + z + " type=" + type);
                    }
                    if (x == next.x() && z == next.z()) break;
                    x+=dx; z+=dz;
                }
            }
            assertEquals(0,x); assertEquals(7,z); // in reach of the front face of the real controller.
        }
    }

    @Test void onlyActualWorkAnimatesTheStack() {
        for(var disabled:java.util.List.of(OFF, MAP))
            assertEquals(0,OrbitalCoreHologramMap.signal(disabled,64));
        assertEquals(0,OrbitalCoreHologramMap.signal(SIGNAL,0));
        assertEquals(0,OrbitalCoreHologramMap.signal(SIGNAL,-1));
        assertTrue(OrbitalCoreHologramMap.signal(SIGNAL,8)>OrbitalCoreHologramMap.signal(SIGNAL,4));
        assertEquals(1,OrbitalCoreHologramMap.signal(SIGNAL,64));
        assertEquals(1,OrbitalCoreHologramMap.signal(SIGNAL,Integer.MAX_VALUE));
    }

    @Test void approvedSixComponentsAndThreeReservedRoomsRemainDistinct() {
        assertEquals(6, new HashSet<>(OrbitalCoreHologramMap.PARTS).size());
        assertTrue(OrbitalCoreHologramMap.PARTS.stream()
                .allMatch(p -> p.x()>=4&&p.x()<=6&&p.z()==14&&(p.y()==32||p.y()==33)));
        assertEquals(3, OrbitalCoreHologramMap.ROOMS.stream().filter(OrbitalCoreHologramMap.Room::installed).count());
        assertEquals(3, OrbitalCoreHologramMap.ROOMS.stream().filter(r->!r.installed()).count());
    }
}
