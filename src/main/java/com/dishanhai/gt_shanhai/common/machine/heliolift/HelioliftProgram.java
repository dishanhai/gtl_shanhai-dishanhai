package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe.Product;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

/** Shared by the server validator, the station editor and JEI. Masks address physical HLL1 rays. */
public final class HelioliftProgram {
    private HelioliftProgram() {}

    public static final long CWU = 16_384L;
    public static final String WATER = "gtceu:grade_16_purified_water";
    public static final String COIL = "gt_shanhai:heliolift_coil";
    public static final String MATRIX = "gt_shanhai:heliolift_matrix";
    public static final String STABILIZER = "gt_shanhai:heliolift_stabilizer";
    public static final String SYNC = "gt_shanhai:heliolift_sync_core";
    private static final BigInteger STANDARD_POWER = BigInteger.TEN.pow(12);
    private static final BigInteger AB_POWER = BigInteger.TEN.pow(20);
    private static final BigInteger O_POWER = BigInteger.TEN.pow(32);
    private static final int[] SMALL_PAIRS = {0x05, 0x0a, 0x30};
    private static final int[] LARGE_PAIRS = {0x09, 0x12, 0x24, 0xc0};
    private static final int[] SMALL = {1, 2, 4, 8, 16, 32};
    private static final int[] LARGE = {1, 2, 4, 8, 16, 32, 64, 128};
    private static final int[] QUARTETS = {0x1b, 0xe4, 0x2d, 0xd2, 0x36, 0xc9};
    private static final int[] RINGS = {0xff};
    private static final int[] NONE = {};

    public record Group(int layer, int mask) {
        int first(int width) { return (layer - 1) * width + Integer.numberOfTrailingZeros(mask); }
    }
    public enum Policy { LOOP, BATCHES, AMOUNT, STOCK, PRIORITY }
    public record Order(String recipe, List<Group> groups, Policy policy, int product, long target) {
        public Order { groups = List.copyOf(groups); }
        boolean inventory() { return policy == Policy.STOCK || policy == Policy.PRIORITY; }
        public long batches(HelioliftRecipe process) {
            return switch (policy) {
                case BATCHES -> target;
                case AMOUNT -> 1 + (target - 1) / process.outputs().get(product).amount();
                default -> Long.MAX_VALUE;
            };
        }
    }
    public record Plan(String name, List<Order> orders) {
        public Plan { orders = List.copyOf(orders); }
    }

    public static BigInteger power(Tier tier) {
        return switch (tier) {
            case STANDARD -> STANDARD_POWER;
            case AB -> AB_POWER;
            case O -> O_POWER;
        };
    }

    public static long water(Tier tier) {
        return switch (tier) {
            case STANDARD -> 4_096_000L;
            case AB -> 16_384_000L;
            case O -> 65_536_000L;
        };
    }

    public static long sample(Product product) { return product.fluid() ? 1_000L : 64L; }

    private static int[] masks(Tier tier, int beams) {
        return switch (beams) {
            case 1 -> tier == Tier.STANDARD ? SMALL : LARGE;
            case 2 -> tier == Tier.STANDARD ? SMALL_PAIRS : LARGE_PAIRS;
            case 4 -> tier == Tier.O ? QUARTETS : NONE;
            case 8 -> tier == Tier.O ? RINGS : NONE;
            default -> NONE;
        };
    }

    /** The first two four-ray choices form a complete layer. The other four are alternate pairings. */
    public static List<Group> groups(Tier tier, int unlocked, int beams) {
        if (tier == null || unlocked <= 0) return List.of();
        var price = HelioliftTariff.of(tier);
        if (unlocked > price.getSlots()) return List.of();
        int width = price.getBeams();
        int[] masks = masks(tier, beams);
        var result = new ArrayList<Group>();
        for (int base = 0; base < unlocked; base += width) {
            int limit = 1 << Math.min(width, unlocked - base);
            for (int mask : masks) if (mask < limit) result.add(new Group(1 + base / width, mask));
        }
        return List.copyOf(result);
    }

    public static boolean valid(Plan plan, Tier tier, int unlocked) {
        if (plan == null || tier == null || unlocked < 1 || plan.name == null || plan.name.isBlank()
                || plan.name.length() > 24 || plan.name.codePoints().anyMatch(c -> Character.isISOControl(c)
                || Character.getType(c) == Character.SURROGATE || c == 0xa7)
                || plan.orders.isEmpty() || plan.orders.size() > 96) return false;
        var price = HelioliftTariff.of(tier);
        if (unlocked > price.getSlots()) return false;
        int[] masks = new int[price.getRanks()];
        for (var order : plan.orders) {
            var recipe = HelioliftRecipe.find(order.recipe);
            if (recipe == null || recipe.minimum().ordinal() > tier.ordinal() || order.groups.isEmpty()
                    || order.groups.size() > 96 || order.product < 0 || order.product >= recipe.outputs().size()
                    || order.policy == null || (order.policy == Policy.LOOP ? order.target != 0 : order.target < 1))
                return false;
            var legal = masks(tier, recipe.beams());
            for (var group : order.groups) {
                if (group.layer < 1 || group.layer > masks.length || (masks[group.layer - 1] & group.mask) != 0)
                    return false;
                int highest = Integer.SIZE - Integer.numberOfLeadingZeros(group.mask);
                if ((group.layer - 1) * price.getBeams() + highest > unlocked) return false;
                boolean found = false;
                for (int mask : legal) if (mask == group.mask) { found = true; break; }
                if (!found) return false;
                masks[group.layer - 1] |= group.mask;
            }
        }
        return true;
    }

    private static Order batch(String recipe, List<Group> groups, int count) {
        return new Order(recipe, groups, Policy.BATCHES, 0, count);
    }

    public static List<Plan> presets(Tier tier, int unlocked) {
        var result = new ArrayList<Plan>();
        var pairs = groups(tier, unlocked, 2);
        if (!pairs.isEmpty()) {
            var group = pairs.subList(0, Math.min(3, pairs.size()));
            result.add(new Plan("超并行仓", List.of(batch("dwarf_matter", group, group.size()))));
        }
        if (pairs.size() >= 12)
            result.add(new Plan("递归逆转", List.of(batch("cosmic_matter", pairs.subList(0, 10), 10),
                    batch("dense_matter", pairs.subList(10, 12), 2))));
        var quartets = groups(tier, unlocked, 4).stream().filter(g -> g.mask == 0x1b || g.mask == 0xe4).toList();
        if (quartets.size() == 24)
            result.add(new Plan("日相地脉", List.of(batch("stellar_confinement", quartets.subList(0, 8), 8),
                    batch("chaos", quartets.subList(8, 24), 16))));
        var rings = groups(tier, unlocked, 8);
        if (!rings.isEmpty()) result.add(new Plan("星门基座", List.of(batch("spacetime_torrent", rings, 625))));
        return List.copyOf(result);
    }
}
