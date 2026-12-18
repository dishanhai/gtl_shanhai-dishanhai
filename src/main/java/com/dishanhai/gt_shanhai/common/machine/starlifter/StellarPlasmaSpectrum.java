package com.dishanhai.gt_shanhai.common.machine.starlifter;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** The registered recipe describes the full spectrum. Lower operating stages use a private copy. */
public final class StellarPlasmaSpectrum {
    public static final ResourceLocation ID = new ResourceLocation("gt_shanhai",
            "stellar_deconstruction/plasma/heavy_quark_degenerate_matter");
    public static final ResourceLocation RAW = new ResourceLocation("gtceu", "raw_star_matter_plasma");
    private static final ResourceLocation SPACETIME = new ResourceLocation("gtceu", "spacetime");
    private static final ResourceLocation CHARGE = new ResourceLocation("kubejs", "quantum_chromodynamic_charge");

    public enum Group {
        BASIC(4, 160, 8, 4, "argon", "helium", "iron", "nickel", "nitrogen", "oxygen", "silver"),
        METAL(8, 240, 4, 4, "adamantium", "astraltitanium", "celestialtungsten", "crystalmatrix", "draconiumawakened", "echoite", "enderium", "infuscolium", "legendarium", "mithril", "orichalcum", "starmetal", "vibranium"),
        NUCLEAR(13, 320, 2, 2, "actinium_superhydride", "degenerate_rhenium", "flyb", "metastable_hassium", "plutonium_241", "quasifissioning", "taranium_rich_liquid_helium_4"),
        CORE(14, 480, 1, 1, "chaos", "cosmic_mesh", "dense_neutron", "heavy_quark_degenerate_matter", "high_energy_quark_gluon", "quantumchromodynamically_confined_matter", "quark_gluon", "raw_star_matter");

        public final int stage;
        private final int ticks, powerDivisor, rawDivisor;
        final List<Entry> entries;

        Group(int stage, int ticks, int powerDivisor, int rawDivisor, String... names) {
            this.ticks = ticks;
            this.powerDivisor = powerDivisor;
            this.rawDivisor = rawDivisor;
            this.stage = stage;
            var values = new ArrayList<Entry>(names.length);
            for (String name : names) values.add(new Entry(new ResourceLocation("gt_shanhai",
                    "stellar_deconstruction/plasma/" + name), new ResourceLocation("gtceu", name + "_plasma"), stage));
            entries = List.copyOf(values);
        }

        public int duration(int fullTicks) { return Math.max(1, (int) ((long) fullTicks * ticks / CORE.ticks)); }
        public long power(long fullPower) { return Math.max(1, fullPower / powerDivisor); }
        public long requiredRaw(long fullAmount) { return Math.max(1, fullAmount / rawDivisor); }
        public String stageName() { return StellarEvolutionCommands.stageName(stage); }

        Component label() {
            return Component.translatable(StarLifterTerminal.TEXT + "plasma.group." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    record Entry(ResourceLocation legacyId, ResourceLocation fluid, int stage) {
        Component label() {
            var value = ForgeRegistries.FLUIDS.getValue(fluid);
            return value == null ? Component.literal(fluid.getPath()) : value.getFluidType().getDescription();
        }
    }

    static final List<Entry> ENTRIES = java.util.Arrays.stream(Group.values()).flatMap(g -> g.entries.stream()).toList();

    private static final Map<ResourceLocation, Entry> BY_FLUID = ENTRIES.stream()
            .collect(java.util.stream.Collectors.toUnmodifiableMap(Entry::fluid, e -> e));
    private static final java.util.Set<ResourceLocation> LEGACY = ENTRIES.stream()
            .map(Entry::legacyId).collect(java.util.stream.Collectors.toUnmodifiableSet());

    @Nullable
    static ResourceLocation canonical(@Nullable ResourceLocation id) {
        return isPlasma(id) ? ID : id;
    }

    static boolean isPlasma(@Nullable ResourceLocation id) {
        return id != null && LEGACY.contains(id);
    }

    static Component name(String id) {
        if (isPlasma(ResourceLocation.tryParse(id))) return Component.translatable("gtceu.stellar_plasma_spectroscopy");
        return id.isEmpty() || StellarHarvestRecipe.ID.toString().equals(id)
                ? Component.translatable("gt_shanhai.stellar_deconstruction.stellar_harvest") : Component.literal(id);
    }

    @Nullable
    public static Group unlocked(int stage) {
        if (stage >= Group.CORE.stage) return Group.CORE;
        if (stage >= Group.NUCLEAR.stage) return Group.NUCLEAR;
        if (stage >= Group.METAL.stage) return Group.METAL;
        return stage >= Group.BASIC.stage ? Group.BASIC : null;
    }

    static void validate(StellarHarvestRecipe plan) {
        var inputs = plan.settlement().inputs();
        var outputs = plan.settlement().outputs();
        if (!plan.catalysts().isEmpty() || inputs.size() != 3
                || inputs.entrySet().stream().noneMatch(e -> e.getKey() instanceof AEItemKey item
                        && CHARGE.equals(item.getId()) && BigInteger.valueOf(16).equals(e.getValue()))
                || inputs.keySet().stream().noneMatch(k -> k instanceof AEFluidKey fluid && RAW.equals(fluid.getId()))
                || inputs.keySet().stream().noneMatch(k -> k instanceof AEFluidKey fluid && SPACETIME.equals(fluid.getId()))
                || plan.source().getTickInputContents(EURecipeCapability.CAP).size() != 1
                || outputs.size() != ENTRIES.size()
                || outputs.keySet().stream().filter(AEFluidKey.class::isInstance).map(AEFluidKey.class::cast)
                        .map(AEFluidKey::getId).filter(BY_FLUID::containsKey).distinct().count() != ENTRIES.size()) {
            throw new IllegalArgumentException("Incomplete stellar plasma spectrum");
        }
    }

    private static ResourceLocation fluidId(Content content) {
        var fluid = (FluidIngredient) content.content;
        return BuiltInRegistries.FLUID.getKey(fluid.getStacks()[0].getFluid());
    }

    public static Group firstStage(ResourceLocation fluid) {
        var entry = BY_FLUID.get(fluid);
        return entry == null ? Group.CORE : unlocked(entry.stage);
    }

    static StellarHarvestRecipe atStage(StellarHarvestRecipe full, Group group) {
        return group == Group.CORE ? full : StellarHarvestRecipe.compile(project(full.source(), group));
    }

    public static GTRecipe project(GTRecipe source, Group group) {
        if (group == Group.CORE || !ID.equals(source.id)) return source;
        var recipe = source.copy();
        recipe.data = source.data.copy();
        recipe.data.putString("channel", "gtceu.stellar_plasma_spectroscopy");
        recipe.duration = group.duration(source.duration);
        RecipeHelper.setInputEUt(recipe, group.power(RecipeHelper.getInputEUt(source)));
        for (var input : recipe.getInputContents(FluidRecipeCapability.CAP)) {
            if (RAW.equals(fluidId(input))) {
                var fluid = (FluidIngredient) input.content;
                fluid.setAmount(group.requiredRaw(fluid.getAmount()));
            }
        }
        recipe.getOutputContents(FluidRecipeCapability.CAP).removeIf(output -> firstStage(fluidId(output)).stage > group.stage);
        return recipe;
    }

    // The terminal browses individual yields. Switching always selects a single batch.
    static long writeCatalog(@Nullable CompoundTag data, int stage, boolean natural,
                             Map<ResourceLocation, Integer> gates, Supplier<StellarHarvestRecipe> lookup) {
        int gate = gates.getOrDefault(ID, -1);
        var group = unlocked(stage);
        var plan = natural && gate >= 0 && stage >= gate && group != null ? lookup.get() : null;
        if (data != null) {
            data.putInt("plasmaGate", gate);
            data.putBoolean("plasmaNatural", natural);
            data.putInt("operating", stage);
            var yields = new CompoundTag();
            if (plan != null) {
                data.putInt("ticks", group.duration(plan.source().duration));
                plan.settlement().outputs().forEach((key, amount) -> {
                    if (key instanceof AEFluidKey fluid && firstStage(fluid.getId()).stage <= stage) {
                        yields.putString(fluid.getId().toString(), amount.toString());
                    }
                });
            }
            data.put("plasmaYields", yields);
        }
        return plan == null ? 0L : 1L;
    }

    static final class Selection {
        private int group;
        private int target;
        boolean open;

        Group group() { return Group.values()[group]; }
        Entry target() { return group().entries.get(target); }
        int position() { return target + 1; }
        int size() { return group().entries.size(); }

        void changeGroup(int step) {
            group = Math.floorMod(group + step, Group.values().length);
            target = 0;
        }

        void changeTarget(int step) { target = Math.floorMod(target + step, size()); }

        Component detail(CompoundTag data) {
            if (!data.contains("plasmaGate")) return Component.translatable(StarLifterTerminal.TEXT + "link.unavailable");
            var entry = target();
            int stage = Math.max(data.getInt("plasmaGate"), entry.stage());
            if (!data.getBoolean("plasmaNatural") || data.getInt("operating") < stage) {
                return Component.translatable(StarLifterTerminal.TEXT + "plasma.locked", StellarEvolutionCommands.stageName(stage));
            }
            var amount = data.getCompound("plasmaYields").getString(entry.fluid().toString());
            if (amount.isEmpty()) return Component.translatable(StarLifterTerminal.TEXT + "evolution.tree.compare.no_recipe");
            var seconds = BigDecimal.valueOf(data.getInt("ticks")).divide(BigDecimal.valueOf(20))
                    .stripTrailingZeros().toPlainString();
            return Component.translatable(StarLifterTerminal.TEXT + "plasma.stats", seconds, amount);
        }

        boolean available(CompoundTag data) {
            return data.getLong("plasmaAvailable") != 0;
        }
    }

    private StellarPlasmaSpectrum() {}
}
