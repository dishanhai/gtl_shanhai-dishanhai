package com.dishanhai.gt_shanhai.client.renderer.asteria;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AsteriaDeckTest {
    private final AsteriaDeck.Contacts contacts = new AsteriaDeck.Contacts();

    private void sample(double now, float x, int feet, int waves) {
        contacts.begin(now, false);
        if (feet != 0) contacts.touch(51, x, 1);
        contacts.finish(feet == 0 ? Set.of() : Set.of(51));
        assertEquals(feet, contacts.footCount());
        assertEquals(waves, contacts.waveCount());
    }

    @Test
    void stationaryContactDoesNotContinuouslyEmitWaves() {
        sample(10, 0, 0, 0);
        sample(11, 0, 1, 1);
        sample(11.5, .02f, 1, 1);
        sample(22, .03f, 1, 1);
        sample(43, .03f, 1, 0);
        sample(44, .8f, 1, 1);
        sample(46, 0, 0, 2);
        sample(68, 0, 0, 2);
        sample(79, 0, 0, 0);
    }

    @Test
    void rewindAndReducedMotionClearTransientRipples() {
        sample(10, 0, 1, 1);
        sample(2, 0, 0, 0);
        sample(3, 0, 1, 1);
        contacts.begin(4, true);
        contacts.touch(51, 0, 0);
        contacts.finish(Set.of(51));
        assertEquals(1, contacts.footCount());
        assertEquals(0, contacts.waveCount());
    }

    @Test
    void simultaneousLandingsStayInsideUniformBudget() {
        contacts.begin(80, false);
        for (int i = 1; i <= 12; i++) contacts.touch(i, i/4f, 0);
        contacts.finish(Set.of(1,2,3,4));
        assertEquals(4, contacts.footCount());
        assertEquals(4, contacts.waveCount());
        sample(82, 0, 0, 4);
    }
}
