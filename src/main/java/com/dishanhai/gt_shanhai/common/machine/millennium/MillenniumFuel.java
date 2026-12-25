package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Canonical generator contracts. Keep the two original fuels first in the terminal. */
public record MillenniumFuel(String job, int tier, int ticks, int exponent, long wiredEU, @Nullable String item,
                             String fluid) {
    // A higher tier may reuse a plasma while keeping a distinct recipe and research ID.
    public MillenniumFuel(String job, int tier, int ticks, int exponent, long wiredEU, @Nullable String item) {
        this(job, tier, ticks, exponent, wiredEU, item, "gtceu:" + job + "_plasma");
    }

    private MillenniumFuel(String job, int tier, int ticks, int exponent) {
        this(job, tier, ticks, exponent, 0, null);
    }

    private static MillenniumFuel wired(String job, int ticks, long power) {
        return new MillenniumFuel(job, 1, ticks, 0, power, null);
    }

    private static MillenniumFuel rod(String item, int tier, int ticks, int exponent) {
        return new MillenniumFuel(new ResourceLocation(item).getPath(), tier, ticks, exponent, 0, item);
    }

    public static final String WIRELESS_EUT = "gt_shanhai:wireless_eut";
    public static final List<MillenniumFuel> ALL = List.of(
            wired("helium", 160, 8_388_608),
            wired("oxygen", 192, 9_437_184),
            wired("nitrogen", 256, 10_485_760),
            wired("argon", 320, 11_534_336),
            wired("iron", 384, 12_582_912),
            wired("silver", 512, 13_631_488),
            wired("nickel", 768, 14_680_064),
            new MillenniumFuel("mithril", 2, 320, 12),
            new MillenniumFuel("enderium", 2, 400, 13),
            new MillenniumFuel("adamantium", 2, 480, 14),
            new MillenniumFuel("vibranium", 2, 640, 15),
            new MillenniumFuel("starmetal", 2, 800, 16),
            new MillenniumFuel("draconiumawakened", 2, 960, 17),
            rod("kubejs:neutronium_antimatter_fuel_rod", 2, 400, 18),
            rod("kubejs:draconium_antimatter_fuel_rod", 2, 600, 19),
            new MillenniumFuel("plutonium_241", 3, 480, 20),
            new MillenniumFuel("degenerate_rhenium", 3, 640, 22),
            new MillenniumFuel("metastable_hassium", 3, 800, 24),
            new MillenniumFuel("quasifissioning", 3, 1200, 26),
            rod("kubejs:cosmicneutronium_antimatter_fuel_rod", 3, 1000, 28),
            new MillenniumFuel("quark_gluon", 4, 600, 32),
            new MillenniumFuel("dense_neutron", 4, 900, 34),
            new MillenniumFuel("high_energy_quark_gluon", 4, 1200, 36),
            new MillenniumFuel("heavy_quark_degenerate_matter", 4, 1800, 38),
            rod("kubejs:infinity_antimatter_fuel_rod", 4, 1600, 39),
            new MillenniumFuel("chaos", 4, 2400, 40),
            rod("gtladditions:eternity_dark_matter_fuel_rod", 4, 2000, 50),
            rod("gtladditions:strange_annihilation_fuel_rod", 4, 3200, 60));
    private static final Map<String, MillenniumFuel> BY_JOB = ALL.stream()
            .collect(Collectors.toUnmodifiableMap(MillenniumFuel::job, Function.identity()));
    private static final Map<ResourceLocation, MillenniumFuel> BY_ID = ALL.stream()
            .collect(Collectors.toUnmodifiableMap(MillenniumFuel::id, Function.identity()));

    public static @Nullable MillenniumFuel find(@Nullable String job) {
        return job == null ? null : BY_JOB.get(job);
    }

    public static @Nullable MillenniumFuel find(@Nullable ResourceLocation id) {
        return id == null ? null : BY_ID.get(id);
    }

    public ResourceLocation id() {
        return new ResourceLocation(GTDishanhaiMod.MOD_ID, "millennium_generation/" + job);
    }

    public boolean rod() { return item != null; }
    public String ingredient() { return rod() ? item : fluid(); }

    public int grade() {
        return switch (tier) {
            case 1 -> 1;
            case 2 -> 3;
            case 3 -> 5;
            case 4 -> 6;
            default -> throw new IllegalArgumentException("Unknown fuel tier " + tier);
        };
    }

    public int amount() { return rod() ? 1 : 16_384 >> (tier - 1); }

    /** One shared budget per paid tick. The computation tuning already reaches the transport limit. */
    public long cwu(long generationRating) {
        if (generationRating <= 0) return 0;
        return generationRating > Long.MAX_VALUE / tier ? Long.MAX_VALUE : generationRating * tier;
    }

    /** Creative construction can certify even stage VI before any computation research. */
    public long minimumCwu() {
        return cwu(MillenniumTech.BASE_CWU);
    }

    public int researchWeight() {
        return switch (tier) {
            case 1 -> 1;
            case 2 -> 3;
            case 3 -> 6;
            case 4 -> 12;
            default -> throw new IllegalArgumentException("Unknown fuel tier " + tier);
        };
    }

    /** Equivalent points, including the fraction carried into the next batch. */
    public String researchPoints(String strategy) {
        return BigDecimal.valueOf((long) duration(strategy) * researchWeight())
                .divide(BigDecimal.valueOf(MillenniumTech.UNITS_PER_POINT)).stripTrailingZeros().toPlainString();
    }

    public int amount(int mask, String profile) {
        return MillenniumTech.generationFuel(this, mask, profile);
    }

    public boolean wireless() { return tier > 1; }

    public static @Nullable MillenniumFuel standardRecipe(GTRecipe recipe) {
        var fuel = find(recipe.id);
        return fuel != null && fuel.job.equals(MillenniumProduction.job(recipe)) ? fuel : null;
    }

    public BigInteger rate(String strategy) {
        if (!wireless()) return BigInteger.valueOf(power(strategy));
        BigInteger standard = BigInteger.TEN.pow(exponent);
        return switch (strategy) {
            case "eco" -> standard.shiftRight(1);
            case "overdrive" -> standard.shiftLeft(1);
            default -> standard;
        };
    }

    /** Only a matching paid duration identifies a strategy after the plan has been stopped. */
    public String strategy(int duration) {
        if (duration == ticks) return "standard";
        if (duration == duration("eco")) return "eco";
        return duration == duration("overdrive") ? "overdrive" : "";
    }

    public static String format(BigInteger value) {
        if (value.abs().compareTo(BigInteger.TEN.pow(12)) < 0) return String.format(Locale.ROOT, "%,d", value);
        var number = new BigDecimal(value).stripTrailingZeros();
        int magnitude = number.precision() - number.scale() - 1;
        return number.movePointLeft(magnitude).toPlainString() + "E" + magnitude;
    }

    /** Only tier I goes to native EU output hatches. Never narrow wireless values to long. */
    public long power(String strategy) {
        if (wireless()) return 0;
        long standard = wiredEU;
        return switch (strategy) {
            case "eco" -> standard / 2;
            case "overdrive" -> standard * 2;
            default -> standard;
        };
    }

    public int duration(String strategy) {
        return switch (strategy) {
            case "eco" -> ticks * 5 / 2;
            case "overdrive" -> (ticks * 2 + 2) / 5; // Round to the nearest whole tick.
            default -> ticks;
        };
    }

    /** Shared by the terminal and JEI. Unknown recipes retain their relative order after built-ins. */
    public static int displayOrder(@Nullable ResourceLocation id) {
        return id == null ? Integer.MAX_VALUE : DisplayOrder.RANKS.getOrDefault(id, Integer.MAX_VALUE);
    }

    // Defer access to COMPUTE because MillenniumProduction itself initializes from ALL.
    private static final class DisplayOrder {
        static final Map<ResourceLocation, Integer> RANKS;

        static {
            var ids = ALL.stream().sorted(java.util.Comparator.comparingInt(MillenniumFuel::tier)
                            .thenComparing(fuel -> fuel.rate("standard"))
                            .thenComparingInt(MillenniumFuel::ticks))
                    .map(MillenniumFuel::id).collect(Collectors.toCollection(java.util.ArrayList::new));
            int tierOne = (int) ALL.stream().filter(fuel -> fuel.tier() == 1).count();
            ids.addAll(tierOne, MillenniumProduction.COMPUTE);
            RANKS = java.util.stream.IntStream.range(0, ids.size()).boxed()
                    .collect(Collectors.toUnmodifiableMap(ids::get, Function.identity()));
        }
    }
}
