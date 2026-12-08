// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class OrbitalCosmicEventsTest {
    private static final long LIVE_SEED = -9049056397827770569L;
    private static final OrbitalCosmicScene SCENE = new OrbitalCosmicScene(LIVE_SEED);
    private static final OrbitalCosmicEvents EVENTS = new OrbitalCosmicEvents(SCENE, LIVE_SEED);
    private static final OrbitalCosmicEvents.Sample QUIET = new OrbitalCosmicEvents.Sample(0, 0, 0, 0, 0, -1);

    @Test
    void deterministicScheduleKeepsEveryWindowLocalAndSparse() {
        assertEquals(EVENTS.windows(), new OrbitalCosmicEvents(new OrbitalCosmicScene(LIVE_SEED), LIVE_SEED).windows());
        assertNotEquals(EVENTS.windows(), new OrbitalCosmicEvents(SCENE, LIVE_SEED ^ (1L << 52)).windows());
        assertThrows(UnsupportedOperationException.class, () -> EVENTS.windows().clear());
        assertTrue(EVENTS.windows().size() >= 8 && EVENTS.windows().size() <= 18);

        float previous = 0, occupied = 0;
        for (var window : EVENTS.windows()) {
            assertTrue(window.start() - previous > 150);
            assertTrue(window.start() < window.peak() && window.peak() < window.end());
            float duration = window.end() - window.start();
            assertTrue(duration >= 4 && duration <= 14);
            assertTrue(window.radius() > 0 && window.radius() <= 2.6f);
            float distance = (float) Math.sqrt(window.x() * window.x() + window.y() * window.y() + window.z() * window.z());
            assertTrue(distance + window.radius() <= OrbitalCosmicScene.RADIUS - .17f);
            assertTrue(window.amplitude() > 0 && window.amplitude() <= 1);
            occupied += duration;
            previous = window.end();
        }
        assertTrue(OrbitalCosmicEvents.PERIOD - previous > 150);
        assertTrue(occupied / OrbitalCosmicEvents.PERIOD < .015f);
    }

    @Test
    void playbackRisesAndFadesAtEachHostAndLoopsSilently() {
        for (var window : EVENTS.windows()) {
            assertEquals(QUIET, EVENTS.sample(window.start()));
            assertEquals(QUIET, EVENTS.sample(window.end()));
            assertEquals(.5f * window.amplitude(), EVENTS.sample((window.start() + window.peak()) * .5f).intensity(), .0001f);
            assertEquals(.5f * window.amplitude(), EVENTS.sample((window.peak() + window.end()) * .5f).intensity(), .0001f);
            var peak = new OrbitalCosmicEvents.Sample(window.x(), window.y(), window.z(), window.radius(),
                    window.amplitude(), window.kind());
            assertEquals(peak, EVENTS.sample(window.peak()));
            assertEquals(peak, EVENTS.sample(window.peak() + OrbitalCosmicEvents.PERIOD));
            assertEquals(peak, EVENTS.sample(window.peak() - OrbitalCosmicEvents.PERIOD));
        }

        for (float edge : new float[]{-.05f, 0, .05f, OrbitalCosmicEvents.PERIOD - .05f,
                OrbitalCosmicEvents.PERIOD, OrbitalCosmicEvents.PERIOD + .05f}) {
            assertSame(EVENTS.sample(0), EVENTS.sample(edge));
            assertEquals(QUIET, EVENTS.sample(edge));
        }
    }

    @Test
    void everyFamilyUsesAnExistingHostInTheReferenceScene() {
        var kinds = EVENTS.windows().stream().map(OrbitalCosmicEvents.Window::kind).collect(Collectors.toSet());
        assertEquals(Set.of(0, 1, 2, 3, 4), kinds);
        for (var window : EVENTS.windows()) {
            boolean hosted = switch (window.kind()) {
                case 0 -> Arrays.stream(SCENE.stars).anyMatch(star -> star.galaxy() < 0 && star.tier() == 0
                        && at(window, star.position()));
                case 1 -> SCENE.nebulae.stream().anyMatch(cloud -> (switch (cloud.kind()) {
                    case EMISSION, NURSERY, PLANETARY -> true;
                    default -> false;
                }) && at(window, cloud.center()));
                case 2 -> SCENE.galaxies.stream().anyMatch(galaxy -> (switch (galaxy.type()) {
                    case ACTIVE_NUCLEUS, SUPERMASSIVE_BLACK_HOLE, QUASAR -> true;
                    default -> false;
                }) && at(window, galaxy.center()));
                case 3 -> SCENE.clusterCenters.stream().anyMatch(center -> at(window, center));
                case 4 -> SCENE.galaxies.stream().anyMatch(galaxy -> galaxy.type() == OrbitalCosmicScene.Morphology.SUPERNOVA_REMNANT
                        && at(window, galaxy.center())) || SCENE.nebulae.stream().anyMatch(cloud ->
                        cloud.kind() == OrbitalNebulae.Kind.SUPERNOVA && at(window, cloud.center()));
                default -> false;
            };
            assertTrue(hosted, window.toString());
        }
    }

    private static boolean at(OrbitalCosmicEvents.Window window, Vector3f p) {
        return window.x() == p.x && window.y() == p.y && window.z() == p.z;
    }
}
