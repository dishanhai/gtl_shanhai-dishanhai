package com.dishanhai.gt_shanhai.client.renderer.chaos;

import org.junit.jupiter.api.Test;
import net.minecraft.world.phys.Vec3;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalTopology;
import static org.junit.jupiter.api.Assertions.*;

class OrbitalReceiptEdgeTest {
    private static boolean edge(long a,long b,long interval) {
        return OrbitalReceiptEdge.isSingleStep(a,b,interval,180,200,205,1);
    }
    @Test void onlyOneImmediateReceiptCreatesASound() {
        assertTrue(edge(0,1,5));
        assertTrue(edge(17,18,10));
        assertFalse(edge(17,19,5));
        assertFalse(edge(-1,0,5));
        assertFalse(edge(18,18,5));
        assertFalse(edge(18,17,5));
        assertFalse(edge(17,18,11));
        assertFalse(edge(0,1,0));
        assertTrue(edge(Long.MAX_VALUE-1,Long.MAX_VALUE,5));
    }
    @Test void staleOrUnknownWorldFramesCannotPlayFirstReceiptAfterReconnect() {
        assertFalse(OrbitalReceiptEdge.isSingleStep(0,1,5,120,140,200,1));
        assertFalse(OrbitalReceiptEdge.isSingleStep(0,1,5,-1,-1,200,1));
        assertFalse(OrbitalReceiptEdge.isSingleStep(0,1,5,180,220,200,1));
        assertFalse(OrbitalReceiptEdge.isSingleStep(0,1,5,180,180,200,1));
        assertFalse(OrbitalReceiptEdge.isSingleStep(0,1,5,180,200,200,0));
        assertTrue(OrbitalReceiptEdge.isSingleStep(0,1,5,-1,200,200,1));
    }
    @Test void sealedControllerAndActualPaidCaptureIntakeCanHearFirstSampleWithoutSprint() {
        Vec3 center=new Vec3(200.5,90.5,400.5);
        var intake=OrbitalTerminalTopology.parts(true).stream().filter(part -> part.id().equals("capture_0")).findFirst().orElseThrow();
        var at=center.add(Vec3.atLowerCornerOf(intake.offset()));
        var controller=center.add(Vec3.atLowerCornerOf(OrbitalTerminalTopology.offset(true)));
        assertTrue(controller.distanceTo(at)>120);
        assertEquals(controller,OrbitalReceiptEdge.closestStation(controller,center,true,1 << intake.bit()));
        assertEquals(at,OrbitalReceiptEdge.closestStation(at,center,true,1 << intake.bit()));
        assertEquals(controller,OrbitalReceiptEdge.closestStation(at,center,true,0));
    }
}
