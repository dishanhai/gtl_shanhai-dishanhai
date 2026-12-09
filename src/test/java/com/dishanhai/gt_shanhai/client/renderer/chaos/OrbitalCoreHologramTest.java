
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

    @Test void geometryIsBoundedInOneFacingPlaneAndHasABoundedStaticUpload() {
        var seen = new AtomicInteger();
        var roles = new HashSet<Integer>();
        OrbitalCoreHologramMap.draw((x,y,z,c,u,v) -> {
            assertAll(() -> assertTrue(Float.isFinite(x)&&x>=4.21f&&x<=6.79f),
                    () -> assertTrue(Float.isFinite(y)&&y>=34.01f&&y<=35.85f),
                    () -> assertEquals(14.29f,z),
                    () -> assertTrue(u>=0&&u<=1&&v>=0&&v<=1));
            seen.incrementAndGet();
            roles.add(c);
        });
        assertEquals(0,seen.get()%4);
        assertTrue(seen.get()>640 && seen.get()<1100, "vertex budget: "+seen.get());
        assertTrue(roles.size()>=8);
    }

    @Test void approvedSixComponentsAndThreeReservedRoomsRemainDistinct() {
        assertEquals(6, new HashSet<>(OrbitalCoreHologramMap.PARTS).size());
        assertTrue(OrbitalCoreHologramMap.PARTS.stream()
                .allMatch(p -> p.x()>=4&&p.x()<=6&&p.z()==14&&(p.y()==32||p.y()==33)));
        assertEquals(3, OrbitalCoreHologramMap.ROOMS.stream().filter(OrbitalCoreHologramMap.Room::installed).count());
        assertEquals(3, OrbitalCoreHologramMap.ROOMS.stream().filter(r->!r.installed()).count());
    }
}
