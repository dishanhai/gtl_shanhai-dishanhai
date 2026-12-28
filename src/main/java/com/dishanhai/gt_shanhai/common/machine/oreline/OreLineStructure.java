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
import com.lowdragmc.lowdraglib.utils.BlockInfo;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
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
import java.util.stream.Stream;

/** The Builder MCP export is the pattern source. Its south face points towards the operator. */
final class OreLineStructure {
    static final String UPGRADES = "gt_shanhai.ore_line.upgrades";

    private OreLineStructure() {}

    static BlockPattern create(String id, MultiblockMachineDefinition definition, boolean fluidOutput) {
        return create(id, definition, fluidOutput, false);
    }

    static BlockPattern create(String id, MultiblockMachineDefinition definition, boolean fluidOutput, boolean uv) {
        CompoundTag structure = load(id);
        var pattern = FactoryBlockPattern.start(RelativeDirection.RIGHT, RelativeDirection.DOWN, RelativeDirection.BACK);
        for (String[] aisle : aisles(structure)) pattern.aisle(aisle);
        var palette = structure.getList("palette", Tag.TAG_COMPOUND);
        for (int i = 0; i < palette.size(); i++) {
            String name = palette.getCompound(i).getString("Name");
            TraceabilityPredicate predicate = switch (name) {
                case "gtceu:hv_machine_casing", "gtceu:uv_hermetic_casing" ->
                        Predicates.controller(Predicates.blocks(definition.getBlock()));
                case "gtceu:clean_machine_casing" -> uv ? Predicates.blocks(GTBlocks.CASING_STAINLESS_CLEAN.get())
                        : ports(fluidOutput, false);
                case "gtceu:luv_machine_casing" -> ports(fluidOutput, true);
                case "gtceu:zpm_machine_casing" -> upgradeNodes();
                default -> {
                    var blockId = new ResourceLocation(name);
                    if (!"gtceu".equals(blockId.getNamespace()) || !ForgeRegistries.BLOCKS.containsKey(blockId)) {
                        throw new IllegalStateException(id + " has unknown GT block " + name);
                    }
                    // Match block identity even when a coil or vent changes its active state.
                    yield Predicates.blocks(ForgeRegistries.BLOCKS.getValue(blockId));
                }
            };
            pattern.where((char) ('A' + i), predicate);
        }
        return pattern.build();
    }

    // Only original ZPM sockets participate. Fixed UV blocks elsewhere never count.
    private static TraceabilityPredicate upgradeNodes() {
        var base = GTBlocks.MACHINE_CASING_ZPM.get();
        var upgrade = GTBlocks.MACHINE_CASING_UV.get();
        return Predicates.custom(state -> {
            if (state.getBlockState().is(base)) return true;
            if (!state.getBlockState().is(upgrade)) return false;
            state.getMatchContext().getOrCreate(UPGRADES, LongOpenHashSet::new).add(state.getPos().asLong());
            return true;
        }, () -> new BlockInfo[]{BlockInfo.fromBlock(base), BlockInfo.fromBlock(upgrade)});
    }

    private static TraceabilityPredicate ports(boolean fluidOutput, boolean uv) {
        var casing = uv ? Predicates.blocks(GTBlocks.MACHINE_CASING_LuV.get())
                : Predicates.blocks(GTBlocks.CASING_STAINLESS_CLEAN.get()).setMinGlobalLimited(9);
        var ports = casing
                .or(throughUV(GTMachines.ENERGY_INPUT_HATCH, GTMachines.ENERGY_INPUT_HATCH_4A,
                        GTMachines.ENERGY_INPUT_HATCH_16A).setExactLimit(1))
                .or(io(uv, "input_bus", GTMachines.ITEM_IMPORT_BUS).setMinGlobalLimited(1))
                .or(io(uv, "output_bus", GTMachines.ITEM_EXPORT_BUS).setMinGlobalLimited(1))
                .or(io(uv, "input_hatch", GTMachines.FLUID_IMPORT_HATCH, GTMachines.FLUID_IMPORT_HATCH_4X,
                        GTMachines.FLUID_IMPORT_HATCH_9X).setPreviewCount(1));
        if (!uv) {
            var maintenance = Predicates.blocks(GTMachines.MAINTENANCE_HATCH.getBlock(),
                    GTMachines.CONFIGURABLE_MAINTENANCE_HATCH.getBlock(), GTMachines.AUTO_MAINTENANCE_HATCH.getBlock(),
                    GTMachines.CLEANING_MAINTENANCE_HATCH.getBlock());
            ports = ports.or(maintenance.setMinGlobalLimited(ConfigHolder.INSTANCE.machines.enableMaintenance ? 1 : 0)
                    .setMaxGlobalLimited(1));
        }
        if (fluidOutput) ports = ports.or(io(uv, "output_hatch", GTMachines.FLUID_EXPORT_HATCH, GTMachines.FLUID_EXPORT_HATCH_4X,
                GTMachines.FLUID_EXPORT_HATCH_9X).setPreviewCount(1));
        return ports;
    }

    private static TraceabilityPredicate throughUV(MachineDefinition[]... families) {
        return io(false, "", families);
    }

    // GTL replaces GT's AE machine registration. Keep a single shared minimum across bus variants.
    private static TraceabilityPredicate io(boolean me, String family, MachineDefinition[]... families) {
        Stream<Block> blocks = Arrays.stream(families).flatMap(Arrays::stream)
                .filter(Objects::nonNull)
                .filter(part -> part.getTier() <= GTValues.UV && "gtceu".equals(part.getId().getNamespace()))
                .map(MachineDefinition::getBlock);
        if (me) {
            var extra = Stream.of("me_", "me_stocking_")
                    .map(prefix -> new ResourceLocation("gtceu", prefix + family))
                    .filter(ForgeRegistries.BLOCKS::containsKey).map(ForgeRegistries.BLOCKS::getValue);
            blocks = Stream.concat(blocks, extra);
        }
        return Predicates.blocks(blocks.toArray(Block[]::new));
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
