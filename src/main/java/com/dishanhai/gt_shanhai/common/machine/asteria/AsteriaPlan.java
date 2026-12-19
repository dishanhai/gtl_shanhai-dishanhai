package com.dishanhai.gt_shanhai.common.machine.asteria;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;
import java.util.function.LongUnaryOperator;

/** The selected recipe and spending limits apply to new admissions only. */
record AsteriaPlan(String recipe, String policy, long min, long max, long cwu, long target, String product) {
    static final AsteriaPlan AUTO = new AsteriaPlan("", "max", 1, Long.MAX_VALUE, Long.MAX_VALUE, 0, "");
    // The GT lookup tree can store a branch or a leaf at one input signature. These two
    // ordinary drills are also prefixes of an opt-in isotope or deep mining operation.
    static final List<ResourceLocation> ORDINARY_DRILLS = List.of(
            new ResourceLocation("gt_shanhai", "asteria_mining/auriferous_asteroid"),
            new ResourceLocation("gt_shanhai", "asteria_mining/platinum_core"));
    private static final Set<String> POLICIES = Set.of("max", "fixed", "elastic", "target");
    private static final Set<String> FIELDS = Set.of("Action", "Recipe", "Policy", "Min", "Max", "Cwu", "Target", "Product");

    static boolean validId(String id) {
        if (id.isEmpty() || id.length() > 256 || id.indexOf(':') < 1 || id.endsWith(":")) return false;
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key != null && key.toString().equals(id);
    }

    static @Nullable AsteriaPlan command(CompoundTag tag) {
        if (tag == null || !FIELDS.containsAll(tag.getAllKeys())) return null;
        return switch (tag.getString("Action")) {
            case "reset" -> AUTO;
            case "apply" -> read(tag);
            default -> null;
        };
    }

    static @Nullable AsteriaPlan read(CompoundTag tag) {
        if (!tag.contains("Recipe", Tag.TAG_STRING) || !tag.contains("Product", Tag.TAG_STRING)
                || !tag.contains("Min", Tag.TAG_LONG) || !tag.contains("Max", Tag.TAG_LONG)
                || !tag.contains("Cwu", Tag.TAG_LONG) || !tag.contains("Target", Tag.TAG_LONG)) return null;
        String recipe = tag.getString("Recipe"), product = tag.getString("Product"), policy = tag.getString("Policy");
        long min = tag.getLong("Min"), max = tag.getLong("Max"), cwu = tag.getLong("Cwu"), target = tag.getLong("Target");
        if (!POLICIES.contains(policy) || min < 1 || max < min || cwu < 0 || target < 0
                || !recipe.isEmpty() && !validId(recipe) || !product.isEmpty() && !validId(product)
                || policy.equals("fixed") && max == Long.MAX_VALUE
                || policy.equals("target") && (target == 0 || recipe.isEmpty() || product.isEmpty())) return null;
        return new AsteriaPlan(recipe, policy, min, max, cwu, target, product);
    }

    CompoundTag write() {
        var data = new CompoundTag();
        data.putString("Recipe", recipe);
        data.putString("Policy", policy);
        data.putLong("Min", min);
        data.putLong("Max", max);
        data.putLong("Cwu", cwu);
        data.putLong("Target", target);
        data.putString("Product", product);
        return data;
    }

    static boolean explicit(ResourceLocation id) {
        return "gt_shanhai".equals(id.getNamespace()) && (id.getPath().startsWith("asteria_mining/focused_")
                || id.getPath().startsWith("asteria_mining/deep_"));
    }

    boolean allows(ResourceLocation id) {
        return recipe.isEmpty() ? !explicit(id) : recipe.equals(id.toString());
    }

    boolean targeted() { return policy.equals("target"); }

    boolean constrained() {
        return targeted() || max < Long.MAX_VALUE || cwu < Long.MAX_VALUE
                || !recipe.isEmpty() && AsteriaSurvey.minimumCwu(new ResourceLocation(recipe)) > 0;
    }

    long minimum() {
        return switch (policy) {
            case "fixed" -> max;
            case "elastic" -> min;
            default -> 1;
        };
    }

    /** Avoid overflow for Long.MAX_VALUE objectives and large individual outputs. */
    long limit(long done, long unit) {
        if (!targeted()) return max;
        if (unit <= 0 || done >= target) return 0;
        return Math.min(max, 1 + (target - done - 1) / unit);
    }

    /** For a half-step hub, two lanes can yield more than twice the rounded single-lane output. */
    long limit(long done, long unit, LongUnaryOperator batchOutput) {
        long upper = limit(done, unit);
        if (!targeted() || upper <= 1 || batchOutput.applyAsLong(upper - 1) < target - done) return upper;
        long low = 1, high = upper - 1;
        while (low < high) {
            long middle = low + (high - low) / 2;
            if (batchOutput.applyAsLong(middle) >= target - done) high = middle;
            else low = middle + 1;
        }
        return low;
    }

    long excess(long done, long unit) {
        if (!targeted()) return 0;
        if (done >= target) return done - target;
        if (unit <= 0) return 0;
        long rem = (target - done) % unit;
        return rem == 0 ? 0 : unit - rem;
    }
}
