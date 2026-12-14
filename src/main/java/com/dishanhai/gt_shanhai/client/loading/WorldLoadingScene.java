package com.dishanhai.gt_shanhai.client.loading;

import java.util.random.RandomGenerator;

/** 在进入世界时抽取一次。换屏、资源重载和淡出均沿用同一片星空。 */
record WorldLoadingScene(boolean millennium, int backdrop, int sky, int seed) {
    // 0, 1 and 3 are the terminal shader IDs. 2 (Off) is never drawn here.
    static final int UNIVERSE = 4;
    static final int SKIES = 4; // clouds.fsh: galactic plane, emission front, curtains, spiral.
    static final WorldLoadingScene HARVESTER = new WorldLoadingScene(false, -1, -1, 0);

    static WorldLoadingScene choose(RandomGenerator random) {
        return choose(random, SKIES);
    }

    static WorldLoadingScene choose(RandomGenerator random, int variants) {
        int slot = random.nextInt(4);
        int backdrop = slot < 2 ? slot : slot + 1;
        int sky = backdrop == UNIVERSE ? random.nextInt(variants) : -1;
        // The original model coin and the dust seed are not backdrop choices.
        return new WorldLoadingScene(random.nextBoolean(), backdrop, sky,
                backdrop == UNIVERSE ? random.nextInt(65536) : 0);
    }
}
