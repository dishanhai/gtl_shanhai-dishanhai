package com.dishanhai.gt_shanhai.client.loading;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class WorldLoadingSceneTest {
    private static final int[] BACKDROPS = {0, 1, 3, WorldLoadingScene.UNIVERSE, WorldLoadingScene.EDITORIAL, WorldLoadingScene.ASTERIA};

    @Test void lifterTierIsUniformAmongAllOtherTiers() {
        for (int previous = 0; previous <= 4; previous++) {
            int bound = previous == 0 ? 4 : 3;
            var choices = new HashSet<Integer>();
            for (int slot = 0; slot < bound; slot++) {
                int draw = slot;
                int tier = WorldLoadingScene.nextLifterTier(new Random() {
                    @Override public int nextInt(int n) {
                        assertEquals(bound, n);
                        return draw;
                    }
                }, previous);
                assertTrue(tier >= 1 && tier <= 4);
                assertNotEquals(previous, tier);
                assertTrue(choices.add(tier));
            }
        }
    }

    @Test void exactBackdropBucketsAndConditionalDraws() {
        assertArrayEquals(new int[]{0, 1, 3, 4, 5, 6}, BACKDROPS);
        assertEquals(8, AsteriaSky.VIEWS.size());
        assertEquals(4, WorldLoadingScene.EDITORIAL_SKIES);
        for (int count : new int[]{1, 3, WorldLoadingScene.SKIES, 7}) {
            for (var model : WorldLoadingScene.Model.values()) {
                for (int slot = 0; slot < BACKDROPS.length; slot++) {
                    boolean universe = BACKDROPS[slot] == WorldLoadingScene.UNIVERSE;
                    boolean editorial = BACKDROPS[slot] == WorldLoadingScene.EDITORIAL;
                    boolean asteria = BACKDROPS[slot] == WorldLoadingScene.ASTERIA;
                    int variants = universe ? count : editorial ? WorldLoadingScene.EDITORIAL_SKIES : asteria ? 8 : 1;
                    for (int sub = 0; sub < variants; sub++) {
                        var rng = new Scripted(model.ordinal(), slot, sub, variants);
                        var choice = WorldLoadingScene.choose(rng, count);
                        assertEquals(model, choice.model());
                        assertEquals(BACKDROPS[slot], choice.backdrop());
                        assertEquals(universe || editorial || asteria ? sub : -1, choice.sky());
                        assertEquals(universe ? 42219 : 0, choice.seed());
                        assertEquals(universe ? 4 : editorial || asteria ? 3 : 2, rng.ints);
                    }
                }
            }
        }
    }

    private static final class Scripted extends Random {
        final int model;
        final int slot, variant, count;
        int ints;

        Scripted(int model, int slot, int variant, int count) {
            this.model = model;
            this.slot = slot;
            this.variant = variant;
            this.count = count;
        }

        @Override public int nextInt(int bound) {
            int call = ints++;
            if (call == 0) { assertEquals(BACKDROPS.length, bound); return slot; }
            boolean multiple = BACKDROPS[slot] >= WorldLoadingScene.UNIVERSE;
            if (multiple && call == 1) { assertEquals(count, bound); return variant; }
            if (call == (multiple ? 2 : 1)) { assertEquals(3, bound); return model; }
            assertEquals(65536, bound);
            return 42219;
        }
    }

    @Test void repeatedWorldEntriesReachAllBackdropsAndAllSkiesWithEveryDevice() {
        var random = new Random(68042);
        int models = WorldLoadingScene.Model.values().length;
        int[][] totals = new int[models][7];
        int[][] asteria = new int[models][AsteriaSky.VIEWS.size()];
        int[][] variants = new int[models][WorldLoadingScene.SKIES];
        int[][] editorial = new int[models][WorldLoadingScene.EDITORIAL_SKIES];
        var seeds = new HashSet<Integer>();
        // Keep 8192 expected draws per device and backdrop, regardless of sub-variants.
        for (int i = 0; i < models * BACKDROPS.length * 8192; i++) {
            var choice = WorldLoadingScene.choose(random);
            int device = choice.model().ordinal();
            totals[device][choice.backdrop()]++;
            if (choice.backdrop() == WorldLoadingScene.UNIVERSE) {
                variants[device][choice.sky()]++;
                seeds.add(choice.seed());
            } else if (choice.backdrop() == WorldLoadingScene.EDITORIAL) {
                editorial[device][choice.sky()]++;
            } else if (choice.backdrop() == WorldLoadingScene.ASTERIA) {
                asteria[device][choice.sky()]++;
            }
        }
        for (int device = 0; device < models; device++) {
            assertEquals(0, totals[device][2]);
            for (int id : BACKDROPS) assertEquals(8192, totals[device][id], 420);
            for (int count : variants[device]) assertEquals(8192. / WorldLoadingScene.SKIES, count, 240);
            for (int count : editorial[device]) assertEquals(8192. / WorldLoadingScene.EDITORIAL_SKIES, count, 240);
            for (int count : asteria[device]) assertEquals(8192. / AsteriaSky.VIEWS.size(), count, 160);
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
