package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Plan;

import java.util.List;
import java.util.Locale;

/** Construction is paid once by the account. Branches are proved by completed work, never editable plan counters. */
public final class HelioliftUpgrades {
    public static final List<Integer> MILESTONES = List.of(6, 8, 24, 48, 96);
    private HelioliftUpgrades() {}

    public static int next(int unlocked) {
        for (int n : MILESTONES) if (n > unlocked) return n;
        return 96;
    }

    /** Topological order is also the bounded, read-only wire mask. Only stable process IDs live in a save. */
    public enum Node {
        SEPARATION(6),
        SMELTING(6, SEPARATION),
        RECONSTRUCTION(8, SEPARATION),
        ALLOYS(24, SMELTING),
        SPACETIME(24, RECONSTRUCTION),
        CONFINEMENT(48, ALLOYS, SPACETIME),
        RING(96, CONFINEMENT),

        // Append only. The original seven bits and their unlock conditions are stable.
        ION_SORT(SEPARATION, 6, SEPARATION),
        ISOTOPE(SEPARATION, 8, ION_SORT, RECONSTRUCTION),
        CERAMICS(SMELTING, 6, SMELTING),
        MICROFAB(SMELTING, 8, CERAMICS, ION_SORT),
        CRYOGENICS(RECONSTRUCTION, 8, RECONSTRUCTION),
        CRYSTAL(RECONSTRUCTION, 24, CRYOGENICS, ISOTOPE),
        SUPERCONDUCTOR(ALLOYS, 24, ALLOYS),
        PHOTONICS(ALLOYS, 24, SUPERCONDUCTOR, MICROFAB),
        GRAVITY(SPACETIME, 24, SPACETIME),
        WORMHOLE(SPACETIME, 48, GRAVITY, CRYSTAL),
        PLASMA(CONFINEMENT, 48, CONFINEMENT, PHOTONICS),
        SINGULARITY(CONFINEMENT, 48, CONFINEMENT, WORMHOLE),
        PULSAR(RING, 96, RING, PLASMA),
        COSMOGENESIS(RING, 96, PULSAR, SINGULARITY);

        private static final List<Node> ALL = List.of(values());
        public static final List<Node> MAINS = ALL.subList(0, RING.ordinal() + 1);
        public static final List<Node> SPECIALTIES = ALL.subList(MAINS.size(), ALL.size());
        private final Node main;

        private final int slots;
        private final int required;
        private final List<Node> parents;

        Node(int slots, Node... parents) {
            this(null, slots, parents);
        }

        Node(Node main, int slots, Node... parents) {
            this.main = main == null ? this : main;
            this.slots = slots;
            this.parents = List.of(parents);
            int mask = 0;
            for (var parent : parents) mask |= parent.bit();
            required = mask;
        }

        public boolean specialty() { return main != this; }
        public Node main() { return main; }
        public int bit() { return 1 << ordinal(); }
        public int slots() { return slots; }
        public List<Node> parents() { return parents; }
        public boolean finished(int mask) { return (mask & bit()) != 0; }
        public boolean available(int unlocked, int mask) {
            return unlocked >= slots && (mask & required) == required;
        }
        public String key() { return "gt_shanhai.heliolift.upgrade." + name().toLowerCase(Locale.ROOT); }
        public List<HelioliftRecipe> recipes() {
            return HelioliftRecipe.all().stream().filter(r -> nodeOf(r) == this).toList();
        }
    }

    public static Node nodeOf(HelioliftRecipe recipe) {
        return switch (recipe.id()) {
            case "ion_sort_a", "ion_sort_b" -> Node.ION_SORT;
            case "isotope_a", "isotope_b" -> Node.ISOTOPE;
            case "ceramics_a", "ceramics_b" -> Node.CERAMICS;
            case "microfab_a", "microfab_b" -> Node.MICROFAB;
            case "cryogenics_a", "cryogenics_b" -> Node.CRYOGENICS;
            case "crystal_a", "crystal_b" -> Node.CRYSTAL;
            case "superconductor_a", "superconductor_b" -> Node.SUPERCONDUCTOR;
            case "photonics_a", "photonics_b" -> Node.PHOTONICS;
            case "gravity_a", "gravity_b" -> Node.GRAVITY;
            case "wormhole_a", "wormhole_b" -> Node.WORMHOLE;
            case "plasma_a" -> Node.PLASMA;
            case "singularity_a" -> Node.SINGULARITY;
            case "pulsar_a" -> Node.PULSAR;
            case "cosmogenesis_a" -> Node.COSMOGENESIS;
            default -> mainOf(recipe);
        };
    }

    private static Node mainOf(HelioliftRecipe recipe) {
        return switch (recipe.family()) {
            case SEPARATION -> Node.SEPARATION;
            case SMELTING -> recipe.minimum() == Tier.STANDARD ? Node.SMELTING : Node.ALLOYS;
            case RECONSTRUCTION -> recipe.minimum() == Tier.STANDARD ? Node.RECONSTRUCTION : Node.SPACETIME;
            case CONFINEMENT -> Node.CONFINEMENT;
            case RING -> Node.RING;
        };
    }

    static int completed(HelioliftIndustry industry) {
        int mask = 0;
        for (var entry : industry.totals.completed.entrySet()) {
            if (entry.getValue() > 0) mask |= nodeOf(HelioliftRecipe.find(entry.getKey())).bit();
        }
        return mask;
    }

    static boolean consistent(int unlocked, int mask) {
        if (mask < 0 || mask >= (1 << Node.ALL.size())) return false;
        for (var node : Node.ALL) if (node.finished(mask) && !node.available(unlocked, mask)) return false;
        return true;
    }

    public static boolean original(String id) {
        var recipe = HelioliftRecipe.find(id);
        return recipe != null && !nodeOf(recipe).specialty();
    }

    public static boolean original(Plan plan) {
        return plan != null && plan.orders().stream().allMatch(order -> original(order.recipe()));
    }

    static boolean legacy(HelioliftIndustry industry) {
        var totals = industry.totals;
        return industry.plans.values().stream().allMatch(HelioliftUpgrades::original)
                && totals.calibrations.keySet().stream().allMatch(HelioliftUpgrades::original)
                && totals.completed.keySet().stream().allMatch(HelioliftUpgrades::original)
                && totals.abandoned.keySet().stream().allMatch(HelioliftUpgrades::original);
    }

    public static boolean allowed(Plan plan, int unlocked, int mask) {
        if (plan == null || !consistent(unlocked, mask)) return false;
        for (var order : plan.orders()) {
            var recipe = HelioliftRecipe.find(order.recipe());
            if (recipe == null || !nodeOf(recipe).available(unlocked, mask)) return false;
        }
        return true;
    }

    static boolean valid(int unlocked, HelioliftIndustry state) {
        int mask = completed(state);
        if (!consistent(unlocked, mask)) return false;
        for (var plan : state.plans.values()) if (!allowed(plan, unlocked, mask)) return false;
        for (var id : state.totals.calibrations.keySet()) {
            var recipe = HelioliftRecipe.find(id);
            if (recipe == null || !nodeOf(recipe).available(unlocked, mask)) return false;
        }
        for (var id : state.totals.abandoned.keySet()) {
            var recipe = HelioliftRecipe.find(id);
            if (recipe == null || !nodeOf(recipe).available(unlocked, mask)) return false;
        }
        return true;
    }
}
