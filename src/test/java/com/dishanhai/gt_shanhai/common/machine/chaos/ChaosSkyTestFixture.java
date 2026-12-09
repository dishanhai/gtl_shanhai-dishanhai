package com.dishanhai.gt_shanhai.common.machine.chaos;

import java.nio.file.Path;
import java.util.UUID;

/** Pseudonymous fixture only; no live player skin, account name, or UUID. */
public final class ChaosSkyTestFixture {
    public static final UUID A = new UUID(0x4abc1101324f8a62L, 0x91874f2a8c239106L);
    public static final UUID B = new UUID(0x971230129a31fe7eL, 0x8d4c572da702ff1aL);
    public static final long EPOCH = 120_000, SITE = 0x315a7ffeff6040L, UNIVERSE = 0x5a349ca78f68aa09L;
    public static final String DIMENSION = "minecraft:overworld";

    private ChaosSkyTestFixture() {}
    public static ChaosSkyPlan plan(UUID player, long first) {
        return ChaosSkyPlan.create(Path.of("."), ChaosSkyPlan.personalUniverse(UNIVERSE, player),
                SITE, DIMENSION, EPOCH, first, false);
    }
}
