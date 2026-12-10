package com.dishanhai.gt_shanhai.client.gui.terminal;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TerminalViewportTest {
    @Test void scaleIsAlreadyInGuiUnitsAndReflowsBeforeShrinkingText() {
        for (int[] v : new int[][]{{320,240},{427,267},{720,450},{1600,240},{400,1080}}) {
            var screen=new TerminalViewport(v[0],v[1]);
            assertEquals(1f, screen.chromeScale());
            assertEquals(18, screen.actionHeight());
        }
        assertTrue(new TerminalViewport(1600,240).compact());
        assertFalse(new TerminalViewport(720,450).compact());
        assertEquals(1.25f,new TerminalViewport(900,563).chromeScale());
        assertEquals(1.5f,new TerminalViewport(1440,900).chromeScale());
        assertEquals(1.5f,new TerminalViewport(7680,4320).chromeScale());
    }

    @Test void sharedPhysicalSamplingKeepsExistingAxisRatiosAndNativeGuiSpace() {
        assertEquals(961d/481,TerminalViewport.pixelsPerGuiUnit(961,481));
        var narrow=new TerminalViewport(320,240);
        assertEquals(8,narrow.frameOffset(18,284,26));
        assertEquals(0,new TerminalViewport(720,450).frameOffset(218,284,26));
        assertTrue(narrow.matches(320,240));
        assertFalse(new TerminalViewport(320,240).matches(321,240));
    }

    @Test void portraitWideAndNonIntegerTargetsKeepAspectAndCapBothAxes() {
        for (int[] v : new int[][]{{320,960,800,600},{1600,240,2048,512},{481,271,961,541},{384,216,1920,1080}})
            for(int cap:new int[]{420,840}) {
                double d=TerminalViewport.rasterDensity(v[0],v[1],v[0],v[1],v[2],v[3],cap);
                long w=Math.round(v[0]*d), h=Math.round(v[1]*d);
                assertTrue(w>0 && h>0 && w<=v[2] && h<=v[3] && w<=cap && h<=cap);
                assertEquals(v[0]/(double)v[1],w/(double)h,(1+v[0]/(double)v[1])/h);
            }
    }
}
