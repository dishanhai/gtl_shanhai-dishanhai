package com.dishanhai.gt_shanhai.client.loading;

import java.util.List;
import java.util.random.RandomGenerator;

/** 在进入世界时抽取一次。换屏、资源重载和淡出均沿用同一片星空。 */
record WorldLoadingScene(Model model, int backdrop, int sky, int seed) {
    enum Model { HARVESTER, MILLENNIUM, ASTERIA, STARFALL_SPEAR, HELIOLIFT, STELLAR_FOUNDRY }
    private static final Model[] MODELS = Model.values();

    boolean harvester() { return model == Model.HARVESTER; }

    // 0, 1 and 3 are the terminal shader IDs. 2 (Off) is never drawn here.
    static final int UNIVERSE = 4;
    static final int EDITORIAL = 5;
    static final int ASTERIA = 6;
    static final int SKIES = 4; // clouds.fsh: galactic plane, emission front, curtains, spiral.
    static final List<String> PRINTS = List.of("editorial", "editorial_vortex", "editorial_aurora", "editorial_tides");
    static final int EDITORIAL_SKIES = PRINTS.size();
    static final WorldLoadingScene HARVESTER = new WorldLoadingScene(Model.HARVESTER, -1, -1, 0);

    static WorldLoadingScene choose(RandomGenerator random) {
        return choose(random, SKIES);
    }

    // Zero means no previous Star Lifter in this client. Skip the previous slot without a retry loop.
    static int nextLifterTier(RandomGenerator random, int previous) {
        if (previous == 0) return 1 + random.nextInt(4);
        int tier = 1 + random.nextInt(3);
        return tier < previous ? tier : tier + 1;
    }

    static WorldLoadingScene choose(RandomGenerator random, int universeVariants) {
        int slot = random.nextInt(ASTERIA);
        int backdrop = slot < 2 ? slot : slot + 1;
        int sky = switch (backdrop) {
            case UNIVERSE -> random.nextInt(universeVariants);
            case EDITORIAL -> random.nextInt(EDITORIAL_SKIES);
            case ASTERIA -> random.nextInt(AsteriaSky.VIEWS.size());
            default -> -1;
        };
        return new WorldLoadingScene(MODELS[random.nextInt(MODELS.length)], backdrop, sky,
                backdrop == UNIVERSE ? random.nextInt(65536) : 0);
    }
}
