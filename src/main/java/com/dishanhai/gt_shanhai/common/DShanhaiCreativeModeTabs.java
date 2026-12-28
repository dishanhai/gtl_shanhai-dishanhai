package com.dishanhai.gt_shanhai.common;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.block.DShanhaiAE2Blocks;
import com.dishanhai.gt_shanhai.common.block.DShanhaiFumos;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

import com.tterrag.registrate.util.entry.RegistryEntry;

import java.util.Set;

import static com.dishanhai.gt_shanhai.GTDishanhaiRegistration.REGISTRATE;

public class DShanhaiCreativeModeTabs {

    private static final Set<String> LEGACY_HELIOLIFT_CONTROLLERS = Set.of(
            Tier.STANDARD.controllerId(), Tier.AB.controllerId(), Tier.O.controllerId());

    public static RegistryEntry<CreativeModeTab> TAB_DISHANHAI;

    // Tabs may be built before server tags arrive. Leave the old blocks registered for existing stations.
    static boolean isLegacyHelioliftController(ResourceLocation id) {
        return GTDishanhaiMod.MOD_ID.equals(id.getNamespace()) && LEGACY_HELIOLIFT_CONTROLLERS.contains(id.getPath());
    }

    public static void init() {
        TAB_DISHANHAI = REGISTRATE.defaultCreativeTab(
                "machine",
                builder -> builder
                        .title(net.minecraft.network.chat.Component.literal("山海的神人私货"))
                        .icon(() -> {
                            var items = REGISTRATE.getAll(Registries.ITEM);
                            if (items.isEmpty()) return ItemStack.EMPTY;
                            return items.stream()
                                    .filter(entry -> !isLegacyHelioliftController(entry.getId()))
                                    .map(e -> e.get())
                                    .filter(i -> i instanceof net.minecraft.world.item.Item)
                                    .map(i -> new ItemStack((net.minecraft.world.item.Item) i))
                                    .findFirst()
                                    .orElse(ItemStack.EMPTY);
                        })
                        .displayItems((parameters, output) -> {
                            for (RegistryEntry<?> entry : REGISTRATE.getAll(Registries.ITEM)) {
                                if (REGISTRATE.isInCreativeTab(entry, TAB_DISHANHAI)
                                        && !isLegacyHelioliftController(entry.getId())) {
                                    Object obj = entry.get();
                                    if (obj instanceof net.minecraft.world.item.Item item) {
                                        output.accept(new ItemStack(item));
                                    } else if (obj instanceof net.minecraft.world.level.block.Block block) {
                                        output.accept(new ItemStack(block));
                                    }
                                }
                            }
                            output.accept(new ItemStack(GTDishanhaiMod.ETERNAL_WORKSHOP_DATA_MODULE.get()));
                            output.accept(new ItemStack(GTDishanhaiMod.GUIXU_HYPERDIMENSIONAL_LINK_MODULE.get()));
                            output.accept(new ItemStack(GTDishanhaiMod.GUIXU_NYARLATHOTEP_LINK_MODULE.get()));
                            output.accept(new ItemStack(GTDishanhaiMod.STELLAR_ABYSS_RESONANCE_CORE.get()));
                            output.accept(new ItemStack(GTDishanhaiMod.GUIXU_EVENT_HORIZON_MATRIX.get()));
                            output.accept(new ItemStack(GTDishanhaiMod.GUIXU_HORIZON_INVERSION_MATRIX.get()));
                            output.accept(new ItemStack(GTDishanhaiMod.NYARLATHOTEP_ECHO_LINK_MODULE.get()));
                            output.accept(new ItemStack(GTDishanhaiMod.GRAVITON_SHARD.get()));
                            output.accept(new ItemStack(GTDishanhaiMod.VIRTUAL_ITEM_PROVIDER.get()));
                            output.accept(new ItemStack(GTDishanhaiMod.GUIDE_BOOK.get()));
                            output.accept(new ItemStack(GTDishanhaiMod.RECIPE_MODIFIER_DEV.get()));
                            output.accept(new ItemStack(GTDishanhaiMod.OMNIFORM_NUCLEUS.get()));
                            output.accept(new ItemStack(GTDishanhaiMod.UNIVERSE_SIMULATION_UNIT.get()));
                            output.accept(new ItemStack(GTDishanhaiMod.UNIVERSE_CIRCUIT_REASSEMBLY_UNIT.get()));
                            output.accept(new ItemStack(GTDishanhaiMod.GENESIS_CALCULATOR.get()));
                            output.accept(new ItemStack(DShanhaiAE2Blocks.QUANTUM_COMPUTER_ITEM.get()));
                            output.accept(new ItemStack(DShanhaiAE2Blocks.QUANTUM_COMPUTER_UNIT_ITEM.get()));
                            output.accept(new ItemStack(DShanhaiAE2Blocks.QUANTUM_PARALLEL_PROCESSOR_ITEM.get()));
                            output.accept(new ItemStack(DShanhaiAE2Blocks.QUANTUM_CRAFTING_STORAGE_ITEM.get()));
                            output.accept(new ItemStack(DShanhaiAE2Blocks.QUANTUM_STRUCTURE_ITEM.get()));
                            DShanhaiFumos.addCreativeItems(output);
                        })
        ).register();
    }

    private DShanhaiCreativeModeTabs() {}
}
