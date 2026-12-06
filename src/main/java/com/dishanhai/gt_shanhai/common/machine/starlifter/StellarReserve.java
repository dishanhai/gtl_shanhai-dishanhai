package com.dishanhai.gt_shanhai.common.machine.starlifter;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static java.math.BigInteger.ONE;
import static java.math.BigInteger.ZERO;

/** A star's independent layers. Callers mutate this on the server thread. */
final class StellarReserve {
    private static final List<Integer> DEFAULT_DEPTHS = List.of(10, 25, 35, 30);
    private record DeployedRange(int minimumExponent, int maximumExponent) {}
    private record ReserveRange(long minimum, long maximum) {}

    private static final Map<String, Long> PREVIOUS_LOW_TIER_MINIMUMS = Map.of(
            "red_dwarf", 2_000_000L, "yellow_dwarf", 20_000_000L, "white_main_sequence", 200_000_000L);
    private static final Map<String, ReserveRange> EXPANDED_LOW_TIER_DEFAULTS = Map.of(
            "red_dwarf", new ReserveRange(250_000_000L, 450_000_000L),
            "yellow_dwarf", new ReserveRange(600_000_000L, 1_200_000_000L),
            "white_main_sequence", new ReserveRange(2_000_000_000L, 6_000_000_000L));

    private static final Map<String, DeployedRange> OLD_DEFAULTS = Map.of(
            "red_dwarf", new DeployedRange(24, 26), "yellow_dwarf", new DeployedRange(26, 28),
            "white_main_sequence", new DeployedRange(28, 30), "blue_giant", new DeployedRange(30, 33),
            "red_supergiant", new DeployedRange(33, 36), "blue_supergiant", new DeployedRange(36, 39),
            "supermassive", new DeployedRange(39, 45), "universal_source", new DeployedRange(45, 60));
    static final int DEPTHS = 4;

    private final List<BigInteger> original;
    private final BigInteger[] remaining;
    private final BigInteger total;
    private BigInteger available;

    StellarReserve(BigInteger total) {
        this(total, DEFAULT_DEPTHS);
    }

    StellarReserve(BigInteger total, List<Integer> percentages) {
        this(split(total, percentages));
    }

    private StellarReserve(List<BigInteger> original) {
        this(original, original);
    }

    StellarReserve(List<BigInteger> original, List<BigInteger> remaining) {
        if (original.size() != DEPTHS || remaining.size() != DEPTHS) {
            throw new IllegalArgumentException("A star must have four resource layers");
        }
        this.original = List.copyOf(original);
        this.remaining = remaining.toArray(BigInteger[]::new);
        BigInteger total = ZERO;
        BigInteger available = ZERO;
        for (int i = 0; i < DEPTHS; i++) {
            if (this.remaining[i].signum() < 0 || this.remaining[i].compareTo(original.get(i)) > 0) {
                throw new IllegalArgumentException("Stellar layer outside its original reserve");
            }
            total = total.add(original.get(i));
            available = available.add(this.remaining[i]);
        }
        this.total = total;
        this.available = available;
    }

    private static List<BigInteger> split(BigInteger total, List<Integer> percentages) {
        if (total.signum() < 0 || percentages.size() != DEPTHS
                || percentages.stream().anyMatch(percentage -> percentage <= 0 || percentage > 100)
                || percentages.stream().mapToInt(Integer::intValue).sum() != 100) {
            throw new IllegalArgumentException("Invalid stellar depth distribution");
        }
        var hundred = BigInteger.valueOf(100);
        var outer = total.multiply(BigInteger.valueOf(percentages.get(0))).divide(hundred);
        var deep = total.multiply(BigInteger.valueOf(percentages.get(1))).divide(hundred);
        var dense = total.multiply(BigInteger.valueOf(percentages.get(2))).divide(hundred);
        return List.of(outer, deep, dense, total.subtract(outer).subtract(deep).subtract(dense));
    }

    BigInteger original() { return total; }
    BigInteger remaining() { return available; }
    BigInteger extracted() { return total.subtract(available); }
    List<BigInteger> originalLayers() { return original; }
    List<BigInteger> remainingLayers() { return List.of(remaining); }

    static BigInteger naturalAmount(long seed, BigInteger minimum, BigInteger maximum) {
        var range = maximum.subtract(minimum);
        return minimum.add(new BigInteger(range.bitLength() + 32, new Random(seed)).mod(range));
    }

    StellarReserve rebalanceDefault(long seed, StellarEvolutionRules.StarType profile, List<Integer> depths) {
        if (profile == null) return this;
        var trimmed = trimExpandedDefault(seed, profile, depths);
        if (trimmed != this) return trimmed;
        var expanded = expandLowTierDefault(seed, profile, depths);
        if (expanded != this || total.compareTo(profile.maxReserve()) < 0) return expanded;
        var old = OLD_DEFAULTS.get(profile.id());
        if (old == null || !total.equals(naturalAmount(seed, BigInteger.TEN.pow(old.minimumExponent()),
                BigInteger.TEN.pow(old.maximumExponent())))) return this;

        var rebasedLayers = split(naturalAmount(seed, profile.minReserve(), profile.maxReserve()), depths);
        var rest = new ArrayList<BigInteger>(DEPTHS);
        for (int layer = 0; layer < DEPTHS; layer++) {
            var originalSize = original.get(layer);
            // Round up to preserve a layer that still contains harvestable material.
            rest.add(originalSize.signum() == 0 ? ZERO
                    : remaining[layer].multiply(rebasedLayers.get(layer)).add(originalSize.subtract(ONE)).divide(originalSize));
        }
        return new StellarReserve(rebasedLayers, rest);
    }

    private StellarReserve trimExpandedDefault(long seed, StellarEvolutionRules.StarType profile, List<Integer> depths) {
        var old = EXPANDED_LOW_TIER_DEFAULTS.get(profile.id());
        if (old == null || !depths.equals(DEFAULT_DEPTHS)) return this;
        var minimum = BigInteger.valueOf(old.minimum());
        var maximum = BigInteger.valueOf(old.maximum());
        if (!profile.minReserve().equals(BigInteger.valueOf(old.minimum() / 4 * 3))
                || !profile.maxReserve().equals(BigInteger.valueOf(old.maximum() / 4 * 3))
                || total.compareTo(minimum) < 0 || total.compareTo(maximum) >= 0
                || !total.equals(naturalAmount(seed, minimum, maximum))
                || total.equals(naturalAmount(seed, profile.minReserve(), profile.maxReserve()))
                || !original.equals(split(total, DEFAULT_DEPTHS))) return this;

        var capacities = new ArrayList<BigInteger>(DEPTHS);
        var rest = new ArrayList<BigInteger>(DEPTHS);
        for (int layer = 0; layer < DEPTHS; layer++) {
            var reduction = remaining[layer].divide(BigInteger.valueOf(4));
            capacities.add(original.get(layer).subtract(reduction));
            rest.add(remaining[layer].subtract(reduction));
        }
        return rest.equals(remainingLayers()) ? this : new StellarReserve(capacities, rest);
    }

    private StellarReserve expandLowTierDefault(long seed, StellarEvolutionRules.StarType profile, List<Integer> depths) {
        var previousMinimum = PREVIOUS_LOW_TIER_MINIMUMS.get(profile.id());
        if (previousMinimum == null || !depths.equals(DEFAULT_DEPTHS)) return this;
        var minimum = BigInteger.valueOf(previousMinimum);
        var maximum = minimum.multiply(BigInteger.valueOf(3));
        if (profile.minReserve().compareTo(maximum) < 0 || total.compareTo(minimum) < 0
                || total.compareTo(maximum) >= 0
                || !total.equals(naturalAmount(seed, minimum, maximum))
                || !original.equals(split(total, DEFAULT_DEPTHS))) return this;

        var expanded = split(naturalAmount(seed, profile.minReserve(), profile.maxReserve()), depths);
        var rest = new ArrayList<BigInteger>(DEPTHS);
        for (int layer = 0; layer < DEPTHS; layer++) {
            var extracted = original.get(layer).subtract(remaining[layer]);
            rest.add(expanded.get(layer).subtract(extracted));
        }
        return new StellarReserve(expanded, rest);
    }

    BigInteger accessible(int depth) {
        if (depth < 1 || depth > DEPTHS) throw new IllegalArgumentException("Invalid stellar depth");
        if (depth == DEPTHS) return available;
        var amount = remaining[0];
        for (int layer = 1; layer < depth; layer++) amount = amount.add(remaining[layer]);
        return amount;
    }

    BigInteger initialAccessible(int depth) {
        var amount = ZERO;
        for (int layer = 0; layer < depth; layer++) amount = amount.add(original.get(layer));
        return amount;
    }

    void extract(int depth, BigInteger quantity) {
        if (quantity.signum() < 0 || accessible(depth).compareTo(quantity) < 0) {
            throw new IllegalArgumentException("Extraction exceeds accessible stellar reserve");
        }
        available = available.subtract(quantity);
        for (int layer = 0; layer < depth && quantity.signum() > 0; layer++) {
            var extracted = quantity.min(remaining[layer]);
            remaining[layer] = remaining[layer].subtract(extracted);
            quantity = quantity.subtract(extracted);
        }
    }
}
