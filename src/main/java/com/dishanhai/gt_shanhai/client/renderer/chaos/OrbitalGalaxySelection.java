// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import java.util.Arrays;
import java.util.Comparator;

/** Orders the original galaxy IDs for density changes without reseeding the universe. */
final class OrbitalGalaxySelection {
    private static final float[] SATELLITES = {1f, .72f, .46f, .26f, .12f};
    private static final float FADE_BAND = 12f;
    private final int[] ids;
    private final int[] ranks;
    private final int[] counts = new int[SATELLITES.length];

    OrbitalGalaxySelection(OrbitalCosmicScene scene) {
        int size = scene.galaxies.size();
        ids = new int[size];
        ranks = new int[size];
        int primary = scene.primaryCount;
        var satellites = new Integer[size - primary];
        for (int i = 0; i < satellites.length; i++) satellites[i] = primary + i;
        // Every level keeps the focus galaxies and cluster members. The visible satellite
        // sets are nested, with larger, brighter galaxies retained near the cutoff.
        Arrays.sort(satellites, Comparator.<Integer>comparingDouble(i -> {
            var galaxy = scene.galaxies.get(i);
            return galaxy.type().isGalaxy() ? galaxy.radius() * (.5 + .5 * galaxy.luminosity()) : Double.POSITIVE_INFINITY;
        }).reversed().thenComparingInt(i -> i));
        for (int i = 0; i < primary; i++) ids[i] = i;
        for (int i = 0; i < satellites.length; i++) ids[primary + i] = satellites[i];
        for (int i = 0; i < size; i++) ranks[ids[i]] = i;
        for (int detail = 0; detail < counts.length; detail++) {
            counts[detail] = primary + Math.round(satellites.length * SATELLITES[detail]);
        }
    }

    int rank(int id) { return ranks[id]; }

    int id(int rank) { return ids[rank]; }

    int count(int detail) { return counts[detail]; }

    float cutoff(float detail) {
        int fine = (int) detail;
        int coarse = Math.min(fine + 1, counts.length - 1);
        return counts[fine] + (counts[coarse] - counts[fine]) * (detail - fine);
    }

    float fadeWidth(float cutoff) {
        return Math.min(FADE_BAND, ids.length - cutoff);
    }
}
