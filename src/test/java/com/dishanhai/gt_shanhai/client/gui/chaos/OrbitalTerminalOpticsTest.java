package com.dishanhai.gt_shanhai.client.gui.chaos;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class OrbitalTerminalOpticsTest {
    @Test void opticalRadiusMatchesProjectedSphereAndNeverUsesAQuarterScreenCap(){
        double focal=450/(2*Math.tan(Math.toRadians(28)));
        int far=com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalViewport.opticalExtent(0,49,2.62,focal);
        int close=com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalViewport.opticalExtent(0,4.6,2.62,focal);
        assertEquals((int)Math.ceil(focal*2.62/Math.sqrt(49.*49-2.62*2.62)),far);
        assertTrue(close>225);assertTrue(com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalViewport.opticalExtent(1,4.6,2.62,focal)>close);
        assertTrue(com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalViewport.opticalExtent(0,2,2.62,focal)>450);
    }
}
