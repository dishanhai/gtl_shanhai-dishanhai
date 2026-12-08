package com.dishanhai.gt_shanhai.common.machine.starlifter;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

/** Canonical spectrum order; recipe data is loaded by the normal stellar deconstruction pipeline. */
final class StellarPlasmaSpectrum {
    enum Group {
        BASIC(4, 160, 819200, "argon", "helium", "iron", "nickel", "nitrogen", "oxygen", "silver"),
        METAL(8, 240, 409600, "adamantium", "astraltitanium", "celestialtungsten", "crystalmatrix", "draconiumawakened", "echoite", "enderium", "infuscolium", "legendarium", "mithril", "orichalcum", "starmetal", "vibranium"),
        NUCLEAR(13, 320, 204800, "actinium_superhydride", "degenerate_rhenium", "flyb", "metastable_hassium", "plutonium_241", "quasifissioning", "taranium_rich_liquid_helium_4"),
        CORE(14, 480, 102400, "chaos", "cosmic_mesh", "dense_neutron", "heavy_quark_degenerate_matter", "high_energy_quark_gluon", "quantumchromodynamically_confined_matter", "quark_gluon", "raw_star_matter");

        final int stage;
        final List<Entry> entries;

        Group(int stage, int duration, int amount, String... names) {
            this.stage = stage;
            var values = new ArrayList<Entry>(names.length);
            for (String name : names) values.add(new Entry(new ResourceLocation("gt_shanhai",
                    "stellar_deconstruction/plasma/" + name), new ResourceLocation("gtceu", name + "_plasma"), stage, duration, amount));
            entries = List.copyOf(values);
        }

        Component label() {
            return Component.translatable(StarLifterTerminal.TEXT + "plasma.group." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    record Entry(ResourceLocation recipe, ResourceLocation fluid, int stage, int duration, int amount) {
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

        boolean available(CompoundTag data) {
            return (data.getLong("plasmaAvailable") & (1L << ENTRIES.indexOf(target()))) != 0;
        }
    }

    private StellarPlasmaSpectrum() {}
}
