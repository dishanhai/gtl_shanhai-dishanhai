package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe.Product;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades.Node;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

/** Shared by the server validator, the station editor and JEI. Masks address physical HLL1 rays. */
public final class HelioliftProgram {
    private HelioliftProgram() {}

    public static final long CWU = 16_384L;

    /** Progress per paid slot-tick. The physical group and the price of a tick do not depend on pace. */
    public enum Pace {
        LEGACY(1), BASE(2), MILLENNIUM(3), HARVESTER(3), BOTH(4);

        private final int work;

        Pace(int work) { this.work = work; }

        public int work() { return work; }
        public int ticksPerBatch() { return Math.ceilDiv(HelioliftTariff.DURATION, work); }

        static Pace linked(boolean millennium, boolean harvester) {
            if (millennium) return harvester ? BOTH : MILLENNIUM;
            return harvester ? HARVESTER : BASE;
        }
    }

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

    // The four existing names are persisted verbatim. New entries use stable names independent of locale.
    private static final List<String> PRESET_NAMES = List.of(
            "超并行仓", "递归逆转", "日相地脉", "星门基座",
            "@hl/foundry", "@hl/panels", "@hl/supplies", "@hl/trusses",
            "@hl/seals", "@hl/cores", "@hl/torrents", "@hl/restock",
            "@hl/ion_sort", "@hl/isotope", "@hl/ceramics", "@hl/microfab",
            "@hl/cryogenics", "@hl/crystal", "@hl/superconductor", "@hl/photonics",
            "@hl/gravity", "@hl/wormhole", "@hl/plasma", "@hl/singularity", "@hl/pulsar", "@hl/cosmogenesis");

    /** Stable suffix of the preset translation key, or -1 for a user-defined plan name. */
    public static int presetIndex(String name) {
        return name == null ? -1 : PRESET_NAMES.indexOf(name);
    }

    /** Equipment occupies 0..3. Keep the existing restock program at 11 between mains and specialties. */
    public static int guideIndex(Node node) {
        return 4 + node.ordinal() + (node.specialty() ? 1 : 0);
    }

    private static List<Group> quartets(Tier tier, int unlocked) {
        return groups(tier, unlocked, 4).stream().filter(g -> g.mask == 0x1b || g.mask == 0xe4).toList();
    }

    /** Original equipment targets for stations without a branch tree. */
    public static List<Plan> presets(Tier tier, int unlocked) {
        var result = new ArrayList<Plan>();
        var pairs = groups(tier, unlocked, 2);
        if (!pairs.isEmpty()) {
            var group = pairs.subList(0, Math.min(3, pairs.size()));
            result.add(new Plan(PRESET_NAMES.get(0), List.of(batch("dwarf_matter", group, group.size()))));
        }
        if (pairs.size() >= 12)
            result.add(new Plan(PRESET_NAMES.get(1), List.of(batch("cosmic_matter", pairs.subList(0, 10), 10),
                    batch("dense_matter", pairs.subList(10, 12), 2))));
        var quartets = quartets(tier, unlocked);
        if (quartets.size() == 24)
            result.add(new Plan(PRESET_NAMES.get(2), List.of(batch("stellar_confinement", quartets.subList(0, 8), 8),
                    batch("chaos", quartets.subList(8, 24), 16))));
        var rings = groups(tier, unlocked, 8);
        if (!rings.isEmpty()) result.add(new Plan(PRESET_NAMES.get(3), List.of(batch("spacetime_torrent", rings, 625))));
        return List.copyOf(result);
    }

    /** Only unified stations use branch progress. Opening or saving a preset never counts as production. */
    public static List<Plan> presets(Tier tier, int unlocked, int completedMask) {
        if (tier != Tier.O || !HelioliftUpgrades.MILESTONES.contains(unlocked)
                || !HelioliftUpgrades.consistent(unlocked, completedMask)) return List.of();
        var result = new ArrayList<>(presets(tier, unlocked));
        var singles = groups(tier, unlocked, 1);
        var pairs = groups(tier, unlocked, 2);
        var quads = quartets(tier, unlocked);
        var rings = groups(tier, unlocked, 8);
        // The seven main guides together cost 51 starts, within one stabilizer.
        firstWave(result, 4, singles, "foundry_metals", "light_alloys", "semiconductors");
        firstWave(result, 5, singles, "shell_panels", "heat_shields");
        firstWave(result, 6, pairs, "coolant_loop", "matrix_feed");
        firstWave(result, 7, singles, "orbital_trusses", "dwarf_armor");
        firstWave(result, 8, pairs, "coil_feed", "hull_seal");
        firstWave(result, 9, quads, "stellar_cores", "time_reversal", "chronal_bond");
        firstWave(result, 10, rings, "phase_torrent", "millennium_torrent", "harvester_torrent");
        if (HelioliftUpgrades.Node.SPACETIME.finished(completedMask)) {
            // Monitor distinct inputs. Shared helium and trinium could hide a shortage in either kit.
            result.add(new Plan(PRESET_NAMES.get(11), List.of(
                    replenish("coolant_loop", pairs.get(0), 1),
                    replenish("matrix_feed", pairs.get(1), 1),
                    replenish("coil_feed", pairs.get(2), 0))));
        }
        // Each specialty runs every one of its recipes exactly once on disjoint groups.
        for (var node : Node.SPECIALTIES) {
            if (!node.available(unlocked, completedMask)) continue;
            var recipes = node.recipes();
            var choices = switch (recipes.getFirst().beams()) {
                case 1 -> singles;
                case 2 -> pairs;
                case 4 -> quads;
                case 8 -> rings;
                default -> throw new IllegalStateException("Unsupported guide width: " + node);
            };
            firstWave(result, guideIndex(node), choices, recipes.stream().map(HelioliftRecipe::id).toArray(String[]::new));
        }
        return result.stream().filter(plan -> HelioliftUpgrades.allowed(plan, unlocked, completedMask)).toList();
    }

    private static void firstWave(List<Plan> plans, int index, List<Group> groups, String... recipes) {
        if (groups.size() < recipes.length) return;
        var orders = new ArrayList<Order>();
        for (int i = 0; i < recipes.length; i++) orders.add(batch(recipes[i], List.of(groups.get(i)), 1));
        plans.add(new Plan(PRESET_NAMES.get(index), orders));
    }

    private static Order replenish(String id, Group group, int product) {
        long amount = HelioliftRecipe.find(id).outputs().get(product).amount();
        return new Order(id, List.of(group), Policy.PRIORITY, product, amount);
    }
}
