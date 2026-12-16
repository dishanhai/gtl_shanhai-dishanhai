package com.dishanhai.gt_shanhai.client.gui.primordial;

import com.dishanhai.gt_shanhai.client.gui.primordial.OmegaDeck.Area;
import com.dishanhai.gt_shanhai.client.gui.primordial.OmegaDeck.Work;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Production geometry only; no renderer, world, client bootstrap or synthetic machine state. */
class OmegaDeckTest {
    private final OmegaDeck deck = OmegaDeck.INSTANCE;

    @Test void keepsNativeSlotsClearOfReadoutsAndActions() {
        var areas = new ArrayList<>(List.of(deck.getIdentity(), deck.getCore(), deck.getDetails()));
        areas.addAll(deck.getReadings());
        areas.addAll(deck.getSockets());
        areas.addAll(deck.getSocketLabels());
        areas.addAll(deck.getControls());
        assertEquals(List.of(new Area(195, 80, 18, 18), new Area(216, 80, 18, 18)), deck.getSockets());
        assertEquals(5, deck.getSwitches().size());
        assertEquals(5, deck.getLinks().size());
        for (int i = 0; i < areas.size(); i++) {
            var a = areas.get(i);
            assertTrue(a.getX() >= 0 && a.getY() >= 0 && a.getRight() <= 238 && a.getBottom() <= 138);
            for (int j = i + 1; j < areas.size(); j++) {
                var b = areas.get(j);
                assertTrue(a.getRight() <= b.getX() || a.getX() >= b.getRight() ||
                        a.getBottom() <= b.getY() || a.getY() >= b.getBottom(), () -> a + " overlaps " + b);
            }
        }
    }

    @Test void sixNativeControlsFitBelowBothTabsAndAboveTheBottomLeftToolbar() {
        int railHeight = 6 * (24 + 2) - 2;
        for (int height = 240; height <= 450; height++) {
            int frameY = (height - 232) / 2;
            int bottom = Math.min(232 - 4, height - frameY - 28);
            int top = bottom - railHeight;
            int tabY = deck.tabsY(top, 2);
            assertTrue(frameY + tabY + 8 >= 0);
            assertTrue(tabY + 8 + 24 * 2 + 2 <= top);
            assertTrue(frameY + top + railHeight <= height - 28);
            if (height == 240) assertEquals(-4, tabY);
            if (height >= 270) assertEquals(0, tabY);
        }
        assertEquals(0, deck.tabsY(232 - 4 - railHeight, 2));
    }

    @Test void switchHoverDoesNotClaimSeamsSlotsOrTheNavigationGap() {
        var controls = deck.getControls();
        for (int i = 0; i < controls.size(); i++) {
            var box = controls.get(i);
            assertEquals(i, deck.hovered(box.getX(), box.getY()));
            assertEquals(i, deck.hovered(box.getRight() - 1, box.getBottom() - 1));
            assertEquals(-1, deck.hovered(box.getRight(), box.getY()));
            assertEquals(-1, deck.hovered(box.getX(), box.getBottom()));
        }
        for (var socket : deck.getSockets()) {
            assertEquals(-1, deck.hovered(socket.getX(), socket.getY()));
            assertEquals(-1, deck.hovered(socket.getRight() - 1, socket.getBottom() - 1));
        }
        assertEquals(-1, deck.hovered(233, 116));
        assertEquals(9, deck.hovered(233, 136));
        assertEquals(-1, deck.hovered(233, 137));
    }

    @Test void resetFollowsTheShortArcEvenAfterManyRotations() {
        for (int angle = -1080; angle <= 1080; angle++) {
            float end = deck.resetAzimuth(angle);
            assertTrue(Math.abs(end - angle) <= 180f);
            assertEquals(0, Math.floorMod((int) end - 24, 360));
        }
    }

    @Test void zoomCanReverseWithoutDriftOrExceedingNativeLimits() {
        assertEquals(0.1f, deck.stepZoom(0.1f, true));
        assertEquals(999f, deck.stepZoom(999f, false));
        assertEquals(210f, deck.stepZoom(deck.stepZoom(210f, true), false), .0001f);
        assertEquals(1f, deck.stepZoom(deck.stepZoom(1f, false), true), .0001f);
    }

    @Test void protocolActivityDoesNotHideSimultaneousOutputBlockage() {
        assertEquals(Work.NONE, deck.work(false, false));
        assertEquals(Work.RUNNING, deck.work(true, false));
        assertEquals(Work.BLOCKED, deck.work(false, true));
        assertEquals(Work.MIXED, deck.work(true, true));
    }

    @Test void zeroIsNotABarAndHugePowerDoesNotOverflow() {
        var peak = BigInteger.ONE.shiftLeft(12000);
        assertEquals(0, deck.bar(BigInteger.ZERO, BigInteger.ZERO, 29));
        assertEquals(0, deck.bar(BigInteger.ZERO, peak, 29));
        assertEquals(1, deck.bar(BigInteger.ONE, peak, 29));
        assertEquals(14, deck.bar(peak.shiftRight(1), peak, 29));
        assertEquals(29, deck.bar(peak, peak, 29));
    }
}
