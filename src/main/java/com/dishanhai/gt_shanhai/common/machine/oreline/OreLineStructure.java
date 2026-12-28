package com.dishanhai.gt_shanhai.common.machine.oreline;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.pattern.BlockPattern;
import com.gregtechceu.gtceu.api.pattern.FactoryBlockPattern;
import com.gregtechceu.gtceu.api.pattern.Predicates;
import com.gregtechceu.gtceu.api.pattern.TraceabilityPredicate;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.config.ConfigHolder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.Objects;

/** The Builder MCP export is the pattern source. Its south face points towards the operator. */
final class OreLineStructure {
    private OreLineStructure() {}

    static BlockPattern create(String id, MultiblockMachineDefinition definition, boolean fluidOutput) {
        CompoundTag structure = load(id);
        var pattern = FactoryBlockPattern.start(RelativeDirection.RIGHT, RelativeDirection.DOWN, RelativeDirection.BACK);
        for (String[] aisle : aisles(structure)) pattern.aisle(aisle);
        var palette = structure.getList("palette", Tag.TAG_COMPOUND);
        for (int i = 0; i < palette.size(); i++) {
            String name = palette.getCompound(i).getString("Name");
            TraceabilityPredicate predicate = switch (name) {
                case "gtceu:hv_machine_casing" -> Predicates.controller(Predicates.blocks(definition.getBlock()));
                case "gtceu:clean_machine_casing" -> ports(fluidOutput);
                default -> {
                    var blockId = new ResourceLocation(name);
                    if (!"gtceu".equals(blockId.getNamespace()) || !ForgeRegistries.BLOCKS.containsKey(blockId)) {
                        throw new IllegalStateException(id + " has unknown GT block " + name);
                    }
                    // Accept all redstone states of a lamp so toggling the light never breaks the machine.
                    yield Predicates.blocks(ForgeRegistries.BLOCKS.getValue(blockId));
                }
            };
            pattern.where((char) ('A' + i), predicate);
        }
        return pattern.build();
    }

    private static TraceabilityPredicate ports(boolean fluidOutput) {
        var maintenance = Predicates.blocks(GTMachines.MAINTENANCE_HATCH.getBlock(),
                GTMachines.CONFIGURABLE_MAINTENANCE_HATCH.getBlock(), GTMachines.AUTO_MAINTENANCE_HATCH.getBlock(),
                GTMachines.CLEANING_MAINTENANCE_HATCH.getBlock());
        var ports = Predicates.blocks(GTBlocks.CASING_STAINLESS_CLEAN.get()).setMinGlobalLimited(9)
                .or(throughUV(GTMachines.ENERGY_INPUT_HATCH, GTMachines.ENERGY_INPUT_HATCH_4A,
                        GTMachines.ENERGY_INPUT_HATCH_16A).setExactLimit(1))
                .or(throughUV(GTMachines.ITEM_IMPORT_BUS).setMinGlobalLimited(1))
                .or(throughUV(GTMachines.ITEM_EXPORT_BUS).setMinGlobalLimited(1))
                .or(throughUV(GTMachines.FLUID_IMPORT_HATCH, GTMachines.FLUID_IMPORT_HATCH_4X,
                        GTMachines.FLUID_IMPORT_HATCH_9X).setPreviewCount(1))
                .or(maintenance.setMinGlobalLimited(ConfigHolder.INSTANCE.machines.enableMaintenance ? 1 : 0)
                        .setMaxGlobalLimited(1));
        if (fluidOutput) ports = ports.or(throughUV(GTMachines.FLUID_EXPORT_HATCH, GTMachines.FLUID_EXPORT_HATCH_4X,
                GTMachines.FLUID_EXPORT_HATCH_9X).setPreviewCount(1));
        return ports;
    }

    // PartAbility also includes addon ports and tiers above UV. Match only GT's own port families.
    private static TraceabilityPredicate throughUV(MachineDefinition[]... families) {
        Block[] blocks = Arrays.stream(families).flatMap(Arrays::stream)
                .filter(Objects::nonNull)
                .filter(part -> part.getTier() <= GTValues.UV && "gtceu".equals(part.getId().getNamespace()))
                .map(MachineDefinition::getBlock).toArray(Block[]::new);
        return Predicates.blocks(blocks);
    }

    static CompoundTag load(String id) {
        String path = "/assets/gt_shanhai/ore_line/" + id + ".nbt";
        try (var input = OreLineStructure.class.getResourceAsStream(path)) {
            if (input == null) throw new IllegalStateException("Missing " + path);
            return NbtIo.readCompressed(input);
        } catch (IOException e) {
            throw new UncheckedIOException(path, e);
        }
    }

    static String[][] aisles(CompoundTag structure) {
        var size = structure.getList("size", Tag.TAG_INT);
        int width = size.getInt(0), height = size.getInt(1), depth = size.getInt(2);
        char[][][] cells = new char[depth][height][width];
        for (var plane : cells) for (char[] row : plane) Arrays.fill(row, ' ');
        for (var block : structure.getList("blocks", Tag.TAG_COMPOUND)) {
            var data = (CompoundTag) block;
            var pos = data.getList("pos", Tag.TAG_INT);
            cells[depth - 1 - pos.getInt(2)][height - 1 - pos.getInt(1)][pos.getInt(0)] =
                    (char) ('A' + data.getInt("state"));
        }
        String[][] result = new String[depth][height];
        for (int z = 0; z < depth; z++) {
            for (int row = 0; row < height; row++) result[z][row] = new String(cells[z][row]);
        }
        return result;
    }
}
