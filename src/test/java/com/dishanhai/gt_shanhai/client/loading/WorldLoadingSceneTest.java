package com.dishanhai.gt_shanhai.client.loading;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class WorldLoadingSceneTest {
    @Test void exactBackdropBucketsAndConditionalDraws() {
        for (int count : new int[]{1, 3, WorldLoadingScene.SKIES, 7}) {
            int[] buckets = new int[5];
            int[] variants = new int[count];
            for (int model = 0; model < 2; model++) {
                for (int slot = 0; slot < 4; slot++) {
                    for (int sub = 0; sub < count; sub++) {
                        var rng = new Scripted(model != 0, slot, sub, count);
                        var choice = WorldLoadingScene.choose(rng, count);
                        assertEquals(model != 0, choice.millennium());
                        assertEquals(new int[]{0, 1, 3, WorldLoadingScene.UNIVERSE}[slot], choice.backdrop());
                        assertEquals(slot == 3 ? sub : -1, choice.sky());
                        assertEquals(slot == 3 ? 42219 : 0, choice.seed());
                        assertEquals(slot == 3 ? 3 : 1, rng.ints);
                        assertEquals(1, rng.models);
                        buckets[choice.backdrop()]++;
                        if (choice.sky() >= 0) variants[choice.sky()]++;
                    }
                }
            }
            assertArrayEquals(new int[]{2 * count, 2 * count, 0, 2 * count, 2 * count}, buckets);
            for (int seen : variants) assertEquals(2, seen);
        }
    }

    private static final class Scripted extends Random {
        final boolean model;
        final int slot, variant, count;
        int ints, models;

        Scripted(boolean model, int slot, int variant, int count) {
            this.model = model;
            this.slot = slot;
            this.variant = variant;
            this.count = count;
        }

        @Override public int nextInt(int bound) {
            return switch (ints++) {
                case 0 -> { assertEquals(4, bound); yield slot; }
                case 1 -> { assertEquals(count, bound); yield variant; }
                case 2 -> { assertEquals(65536, bound); yield 42219; }
                default -> throw new AssertionError("Unexpected backdrop draw");
            };
        }

        @Override public boolean nextBoolean() { models++; return model; }
    }

    @Test void repeatedWorldEntriesReachAllFourSkiesWithBothDevices() {
        var random = new Random(68042);
        int[][] totals = new int[2][5];
        int[][] variants = new int[2][WorldLoadingScene.SKIES];
        var seeds = new HashSet<Integer>();
        for (int i = 0; i < 65536; i++) {
            var choice = WorldLoadingScene.choose(random);
            int device = choice.millennium() ? 1 : 0;
            totals[device][choice.backdrop()]++;
            if (choice.backdrop() == WorldLoadingScene.UNIVERSE) {
                variants[device][choice.sky()]++;
                seeds.add(choice.seed());
            }
        }
        for (int device = 0; device < 2; device++) {
            assertEquals(0, totals[device][2]);
            for (int id : new int[]{0, 1, 3, WorldLoadingScene.UNIVERSE}) assertEquals(8192, totals[device][id], 420);
            for (int count : variants[device]) assertEquals(2048, count, 240);
        }
        assertTrue(seeds.size() > 12000);
    }

    @Test void artworkBeginsAfterTheGlassOnWideScreens() {
        for (int scale : new int[]{1, 2, 3, 4}) {
            int w = 1920 / scale, h = 1080 / scale;
            var box = ShanhaiLoadingLayout.glassPanel(w, h, true);
            assertEquals(box.x() + box.width(), ShanhaiLoadingLayout.artworkInset(w, h) * w, .001);
        }
        assertEquals(0f, ShanhaiLoadingLayout.artworkInset(320, 180));
        assertEquals(0f, ShanhaiLoadingLayout.artworkInset(540, 960));
    }

    @Test void reducedOrUnfocusedWorldAnimationDoesNotJumpOnReturn() {
        var cfg = new StarHarvesterSettings();
        var state = new ShanhaiLoadingState();
        state.begin(0);
        var motion = new StarHarvesterMotion();
        for (int i = 1; i <= 6; i++) {
            boolean reduced = i == 2 || i == 3;
            motion.updateWorld(i * 1_000_000_000L, cfg, state.snapshot(i * 1000, reduced), i != 4, reduced, 0, 0);
            assertEquals(i == 6 ? 1. : 0., motion.seconds);
        }
    }
}
