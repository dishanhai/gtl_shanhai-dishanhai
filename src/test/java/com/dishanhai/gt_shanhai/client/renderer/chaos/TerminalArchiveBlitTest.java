
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class TerminalArchiveBlitTest {
    @Test void slicesTheDestinationAndItsUvInGuiSpaceWithoutFlippingTheImage() {
        var quad = new TerminalArchiveBlit.Placement(-10,20,200,100,40,45,160,105).visible();
        assertNotNull(quad);
        assertEquals(40,quad.left(),.0001f);
        assertEquals(45,quad.top(),.0001f);
        assertEquals(160,quad.right(),.0001f);
        assertEquals(105,quad.bottom(),.0001f);
        assertEquals(.25f,quad.uLeft(),.0001f);
        assertEquals(.85f,quad.uRight(),.0001f);
        assertEquals(.75f,quad.vTop(),.0001f);
        assertEquals(.15f,quad.vBottom(),.0001f);
    }

    @Test void whenTheFullImageFitsItKeepsBothVerticalEdgesAndAllUv() {
        var quad = new TerminalArchiveBlit.Placement(72.8f,43,207.3f,122,38,43,315,165).visible();
        assertNotNull(quad);
        assertEquals(43f,quad.top(),.0001f);
        assertEquals(165f,quad.bottom(),.0001f);
        assertEquals(1f,quad.vTop(),.0001f);
        assertEquals(0f,quad.vBottom(),.0001f);
        assertEquals(0f,quad.uLeft(),.0001f);
        assertEquals(1f,quad.uRight(),.0001f);
    }

    @Test void touchingOrInvertedAreasDoNotDrawAnything() {
        assertNull(new TerminalArchiveBlit.Placement(0,0,100,100,100,0,200,100).visible());
        assertNull(new TerminalArchiveBlit.Placement(0,0,100,100,50,51,60,50).visible());
        assertNull(new TerminalArchiveBlit.Placement(0,0,0,100,0,0,100,100).visible());
    }
}
