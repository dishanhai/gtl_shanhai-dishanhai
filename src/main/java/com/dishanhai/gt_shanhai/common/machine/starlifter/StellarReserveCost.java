package com.dishanhai.gt_shanhai.common.machine.starlifter;

import java.util.List;

record StellarReserveCost(List<Band> bands) {
    static final Band BASE = new Band(1, 100);
    static final int MAX_SURCHARGES = 8;
    static final StellarReserveCost DEFAULT = new StellarReserveCost(List.of(BASE,
            new Band(65_536, 105), new Band(1_048_576, 110),
            new Band(16_777_216, 115), new Band(268_435_456, 120)));

    record Band(long minimum, int percent) {}

    StellarReserveCost {
        bands = List.copyOf(bands);
        if (bands.isEmpty() || bands.size() > MAX_SURCHARGES + 1 || !bands.getFirst().equals(BASE)) {
            throw new IllegalArgumentException("Invalid stellar reserve cost bands");
        }
        for (int i = 1; i < bands.size(); i++) {
            var previous = bands.get(i - 1);
            var current = bands.get(i);
            if (current.minimum() <= previous.minimum() || current.percent() < previous.percent()) {
                throw new IllegalArgumentException("Stellar reserve cost thresholds must increase and multipliers must not decrease");
            }
        }
    }

    int percent(long parallel) {
        for (var band : bands.reversed()) {
            if (parallel >= band.minimum()) return band.percent();
        }
        return BASE.percent();
    }
}
