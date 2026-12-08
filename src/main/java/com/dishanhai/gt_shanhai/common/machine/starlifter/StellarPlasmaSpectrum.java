package com.dishanhai.gt_shanhai.common.machine.starlifter;

import appeng.api.stacks.AEFluidKey;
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
import java.util.function.BiFunction;
import java.util.function.Function;

/** Canonical spectrum order; recipe data is loaded by the normal stellar deconstruction pipeline. */
final class StellarPlasmaSpectrum {
    enum Group {
        BASIC(4, "argon", "helium", "iron", "nickel", "nitrogen", "oxygen", "silver"),
        METAL(8, "adamantium", "astraltitanium", "celestialtungsten", "crystalmatrix", "draconiumawakened", "echoite", "enderium", "infuscolium", "legendarium", "mithril", "orichalcum", "starmetal", "vibranium"),
        NUCLEAR(13, "actinium_superhydride", "degenerate_rhenium", "flyb", "metastable_hassium", "plutonium_241", "quasifissioning", "taranium_rich_liquid_helium_4"),
        CORE(14, "chaos", "cosmic_mesh", "dense_neutron", "heavy_quark_degenerate_matter", "high_energy_quark_gluon", "quantumchromodynamically_confined_matter", "quark_gluon", "raw_star_matter");

        final int stage;
        final List<Entry> entries;

        Group(int stage, String... names) {
            this.stage = stage;
            var values = new ArrayList<Entry>(names.length);
            for (String name : names) values.add(new Entry(new ResourceLocation("gt_shanhai",
                    "stellar_deconstruction/plasma/" + name), new ResourceLocation("gtceu", name + "_plasma"), stage));
            entries = List.copyOf(values);
        }

        Component label() {
            return Component.translatable(StarLifterTerminal.TEXT + "plasma.group." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    record Entry(ResourceLocation recipe, ResourceLocation fluid, int stage) {
        Component label() {
            var value = ForgeRegistries.FLUIDS.getValue(fluid);
            return value == null ? Component.literal(fluid.getPath()) : value.getFluidType().getDescription();
        }
    }

    static final List<Entry> ENTRIES = java.util.Arrays.stream(Group.values()).flatMap(g -> g.entries.stream()).toList();

    static Entry entry(ResourceLocation id) {
        for (var entry : ENTRIES) if (entry.recipe.equals(id)) return entry;
        return null;
    }

    static boolean isPlasma(ResourceLocation id) {
        return entry(id) != null;
    }

    static Component name(String id) {
        var entry = entry(ResourceLocation.tryParse(id));
        if (entry != null) return entry.label();
        return id.isEmpty() || StellarHarvestRecipe.ID.toString().equals(id)
                ? Component.translatable("gt_shanhai.stellar_deconstruction.stellar_harvest") : Component.literal(id);
    }

    record Yield(int ticks, BigInteger millibuckets) {
        static Yield from(Entry entry, StellarHarvestRecipe plan) {
            var amount = BigInteger.ZERO;
            for (var output : plan.settlement().outputs().entrySet()) {
                if (output.getKey() instanceof AEFluidKey key && entry.fluid().equals(key.getId())) {
                    amount = amount.add(output.getValue());
                }
            }
            return new Yield(plan.source().duration, amount);
        }
    }

    // Jade and scripting need only the mask. Build and serialize the detailed catalog only for an open terminal.
    static <T> long writeCatalog(@Nullable CompoundTag data, int stage, boolean natural,
                                 Map<ResourceLocation, Integer> gates, Function<Entry, T> lookup,
                                 BiFunction<Entry, T, Yield> describe) {
        var required = data == null ? null : new int[ENTRIES.size()];
        var yields = data == null ? null : new CompoundTag();
        long available = 0;
        for (int i = 0; i < ENTRIES.size(); i++) {
            var entry = ENTRIES.get(i);
            int gate = gates.getOrDefault(entry.recipe(), -1);
            if (data != null) required[i] = gate;
            if (!natural || gate < 0 || stage < gate) continue;
            var recipe = lookup.apply(entry);
            if (recipe == null) continue;
            available |= 1L << i;
            if (data == null) continue;
            var result = describe.apply(entry, recipe);
            var stats = new CompoundTag();
            stats.putInt("ticks", result.ticks());
            stats.putString("mB", result.millibuckets().toString());
            yields.put(entry.recipe().getPath(), stats);
        }
        if (data != null) {
            data.putIntArray("plasmaGates", required);
            data.putBoolean("plasmaNatural", natural);
            data.putInt("operating", stage);
            data.put("plasmaYields", yields);
        }
        return available;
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

        void show(CompoundTag data) {
            open = true;
            var selected = entry(ResourceLocation.tryParse(data.getString("plasmaQueued")));
            if (selected == null) selected = entry(ResourceLocation.tryParse(data.getString("harvestId")));
            if (selected == null) return;
            for (var category : Group.values()) {
                int n = category.entries.indexOf(selected);
                if (n >= 0) {
                    group = category.ordinal();
                    target = n;
                    return;
                }
            }
        }

        Component detail(CompoundTag data) {
            var entry = target();
            int i = ENTRIES.indexOf(entry);
            var gates = data.getIntArray("plasmaGates");
            if (i >= gates.length) return Component.translatable(StarLifterTerminal.TEXT + "link.unavailable");
            if (gates[i] >= 0 && (!data.getBoolean("plasmaNatural") || data.getInt("operating") < gates[i])) {
                return Component.translatable(StarLifterTerminal.TEXT + "plasma.locked", StellarEvolutionCommands.stageName(gates[i]));
            }
            var result = data.getCompound("plasmaYields").getCompound(entry.recipe().getPath());
            if (result.isEmpty()) return Component.translatable(StarLifterTerminal.TEXT + "evolution.tree.compare.no_recipe");
            var seconds = BigDecimal.valueOf(result.getInt("ticks")).divide(BigDecimal.valueOf(20))
                    .stripTrailingZeros().toPlainString();
            return Component.translatable(StarLifterTerminal.TEXT + "plasma.stats", seconds, result.getString("mB"));
        }

        boolean available(CompoundTag data) {
            return (data.getLong("plasmaAvailable") & (1L << ENTRIES.indexOf(target()))) != 0;
        }
    }

    private StellarPlasmaSpectrum() {}
}
