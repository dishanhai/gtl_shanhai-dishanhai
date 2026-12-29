package com.dishanhai.gt_shanhai.common.machine.starfall;

import java.util.List;

/** Characters, rows and aisles extend right, up and back from the console front. */
final class StarfallSupplyLayout {
    static final int DISTANCE = 6;
    static final List<List<String>> AISLES = List.of(
            List.of("CCC", "I~E", "CCC"),
            List.of("CCC", "FCf", "CMC"),
            List.of("CCC", "CCC", "CCC"));

    private StarfallSupplyLayout() {}

    interface Visitor {
        void cell(int right, int up, int back, char role);
    }

    static void visit(Visitor visitor) {
        for (int z = 0; z < 3; z++) {
            for (int y = 0; y < 3; y++) {
                String row = AISLES.get(z).get(y);
                for (int x = 0; x < 3; x++) visitor.cell(x - 1, y - 1, z, row.charAt(x));
            }
        }
    }
}
