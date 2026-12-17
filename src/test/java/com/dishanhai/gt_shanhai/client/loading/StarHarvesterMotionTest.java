package com.dishanhai.gt_shanhai.client.loading;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.*;

class StarHarvesterMotionTest {
    @Test void worldKeepsItsTierUntilTheNextEntryAndAnnouncementAlwaysUsesTierFour() {
        var cfg = new StarHarvesterSettings();
        var state = new ShanhaiLoadingState();
        state.begin(0);
        for (int tier = 1; tier <= 4; tier++) {
            var motion = new StarHarvesterMotion();
            motion.tier = tier;
            for (int i = 1; i <= 4; i++) {
                motion.updateWorld(i * 1_000_000_000L, cfg, state.snapshot(i * 1000L, false), i != 2, i == 3, 0, 0);
                assertEquals(tier, motion.tier);
                assertEquals(tier == 4 ? 8 : tier, motion.spectrum);
                assertEquals(1, motion.flow);
            }
            motion.skipped = true;
            motion.updateAnnouncement(5_000_000_000L, cfg, true, false, 0, 0);
            assertEquals(4, motion.tier);
            assertEquals(8, motion.spectrum);
        }
    }

    @Test void tierFourKeepsTheFinalNaturalStarAtFullPowerEvenWithoutTelemetry() {
        var config = new StarHarvesterSettings();
        var state = new ShanhaiLoadingState();
        state.begin(0);
        state.update("recipes", "Recipes", "", 0, 100);
        for (var source : StarHarvesterSettings.Source.values()) {
            config.source = source;
            for (boolean world : new boolean[]{true, false}) {
                var motion = new StarHarvesterMotion();
                motion.skipped = true;
                for (int second : new int[]{0, 29, 43, 50}) {
                    long now = 1L + second * 1_000_000_000L;
                    if (world) motion.updateWorld(now, config, state.snapshot(second * 1000L, false), true, false, 0, 0);
                    else motion.updateAnnouncement(now, config, true, false, 0, 0);
                    assertEquals(StarHarvesterMotion.State.FULL_POWER, motion.state);
                    assertEquals(4, motion.tier);
                    assertEquals(8, motion.spectrum);
                    assertEquals(1, motion.reserve);
                    assertEquals(1, motion.nodes);
                    assertEquals(1, motion.field);
                    assertEquals(1, motion.flow);
                    assertEquals(0, motion.stress);
                }
            }
        }
        for (var phase : java.util.List.of(ShanhaiLoadingState.Phase.FAILED, ShanhaiLoadingState.Phase.CANCELLED)) {
            assertEquals(StarHarvesterMotion.State.SHUTDOWN, StarHarvesterMotion.worldState(
                    new ShanhaiLoadingState.Frame(phase, 0, 1, java.util.List.of())));
        }
    }

    @Test void thePresentationClockUsesElapsedTimeEvenAtVeryLowFrameRates() {
        var cfg = new StarHarvesterSettings();
        var fast = new StarHarvesterMotion();
        var slow = new StarHarvesterMotion();
        for (long now = 1; now <= 1_000_000_001L; now += 10_000_000L) {
            fast.update(now, cfg, null, 0, 1, true, false, 0, 0);
        }
        slow.update(1, cfg, null, 0, 1, true, false, 0, 0);
        slow.update(1_000_000_001L, cfg, null, 0, 1, true, false, 0, 0);
        assertEquals(fast.introTime, slow.introTime, 1e-9);
        assertEquals(fast.seconds, slow.seconds, 1e-9);
    }
    @Test
    void walksThroughAllStatesWithContinuousMotion() {
        var config = new StarHarvesterSettings();
        var motion = new StarHarvesterMotion();
        var observed = EnumSet.noneOf(StarHarvesterMotion.State.class);
        float last = 0;
        double lastRing = 0;
        for (int i = 0; i < 1600; i++) {
            motion.update(1 + 50_000_000L * i, config, null, 0, 1, true, false, .7f, -.1f);
            observed.add(motion.state);
            assertTrue(Math.abs(last - motion.flow) < .28f);
            assertTrue(motion.ringTicks > lastRing);
            last = motion.flow;
            lastRing = motion.ringTicks;
        }
        assertEquals(EnumSet.allOf(StarHarvesterMotion.State.class), observed);
    }

    @Test
    void pausesResumesAndSkipsWithoutLosingClockOrInventingLiveActivity() {
        var config = new StarHarvesterSettings();
        var motion = new StarHarvesterMotion();
        long now = 1;
        motion.update(now, config, null, 0, 1, true, false, 0, 0);
        for (int i = 0; i < 37; i++) motion.update(now += 100_000_000, config, null, 0, 1, true, false, 0, 0);
        double frozen = motion.introTime;
        motion.paused = true;
        motion.update(now += 100_000_000, config, null, 0, 1, true, false, 0, 0);
        assertEquals(frozen, motion.introTime);
        motion.paused = false;
        motion.update(now += 100_000_000, config, null, 0, 1, true, false, 0, 0);
        assertTrue(motion.introTime > frozen);
        motion.skipped = true;
        assertTrue(motion.reveal < 1);
        for (int i = 0; i < 30; i++) motion.update(now += 100_000_000, config, null, 0, 1, true, false, 0, 0);
        assertTrue(motion.reveal > .999f);
        assertEquals(0, motion.brand, .001);
        config.source = StarHarvesterSettings.Source.LIVE;
        motion.update(now += 100_000_000, config, StarHarvesterMotion.State.HARVESTING, .8f, .45f, true, false, 0, 0);
        assertTrue(motion.flow > 0);
        assertTrue(motion.reserve < 1);
        for (int i = 0; i < 50; i++) motion.update(now += 100_000_000, config, null, 0, 1, true, false, 0, 0);
        assertEquals(StarHarvesterMotion.State.STANDBY, motion.state);
        assertEquals(0, motion.flow, .001);
        double clock = motion.seconds;
        motion.update(now + 4_000_000_000L, config, null, 0, 1, false, false, 1, 1);
        assertEquals(clock, motion.seconds);
    }

    @Test
    void readsLegacyConfigAndClampsInvalidOptionsIndependently() {
        var config = StarHarvesterSettings.read(JsonParser.parseString("""
                {"theme":"STAR_HARVESTER", "quality":"nonsense", "distance":-120,
                 "camera":false, "ring_count":19, "layers":{"structure":0, "surface":[]}}
                """).getAsJsonObject());
        assertEquals(StarHarvesterSettings.Theme.STAR_HARVESTER, config.theme);
        assertEquals(StarHarvesterSettings.Quality.ADAPTIVE, config.quality);
        assertEquals(235, config.value(StarHarvesterSettings.Control.DISTANCE));
        assertEquals(4, config.value(StarHarvesterSettings.Control.RING_COUNT));
        assertFalse(config.camera);
        assertEquals(0, config.layer(StarHarvesterSettings.Layer.STRUCTURE));
        assertEquals(4, config.layer(StarHarvesterSettings.Layer.SURFACE));
        assertEquals(config.write(), config.copy().write());
        assertEquals(StarHarvesterSettings.Theme.STAR_HARVESTER, new StarHarvesterSettings().theme);
        assertEquals(StarHarvesterSettings.Theme.STAR_HARVESTER, StarHarvesterSettings.read(new com.google.gson.JsonObject()).theme);
        assertEquals(StarHarvesterSettings.Theme.SHANHAI,
                StarHarvesterSettings.read(JsonParser.parseString("{\"theme\":\"SHANHAI\"}").getAsJsonObject()).theme);
        assertEquals(StarHarvesterSettings.Theme.STAR_HARVESTER,
                StarHarvesterSettings.read(JsonParser.parseString("{\"theme\":\"unknown\"}").getAsJsonObject()).theme);
    }

    @Test
    void skippedIntroShowsTheSceneOnItsFirstFrame() {
        var motion = new StarHarvesterMotion();
        motion.skipped = true;
        motion.update(1, new StarHarvesterSettings(), null, 0, 1, true, false, 0, 0);
        assertEquals(1, motion.space);
        assertEquals(1, motion.star);
        assertEquals(1, motion.reveal);
    }
}
