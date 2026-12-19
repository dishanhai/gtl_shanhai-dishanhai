package com.dishanhai.gt_shanhai.common.machine.asteria;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumComputation;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.pattern.BlockPattern;
import com.gregtechceu.gtceu.api.pattern.MultiblockShapeInfo;
import com.gregtechceu.gtceu.api.pattern.Predicates;
import com.gregtechceu.gtceu.api.pattern.TraceabilityPredicate;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;
import com.lowdragmc.lowdraglib.utils.BlockInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.Arrays;
import java.util.List;

/** A single north-facing projection for the native GT matcher, builder and structure viewer. */
final class AsteriaStructure {
    static final int X = 128, Y = 140, Z = 8;
    static final int WIDTH = 257, HEIGHT = 303, DEPTH = 301;
    static final int CONTROLLER = 32;
    private static BlockPattern pattern;
    private static List<MultiblockShapeInfo> previews;

    private AsteriaStructure() {}

    /** originalPortMaterial is negative for the fixed shell and the controller. */
    interface Visitor { void set(int x, int y, int z, int defaultMaterial, int originalPortMaterial); }

    static void visit(Visitor target) {
        var anchor = new BlockPos(X, Y, Z);
        var layout = AsteriaLayout.at(anchor, Direction.NORTH);
        var pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < AsteriaLayout.COUNT; i++) {
            int id = layout.locate(i, pos);
            if (i < AsteriaLayout.SHELL) target.set(pos.getX(), pos.getY(), pos.getZ(), id, -1);
            else if (pos.equals(anchor)) target.set(X, Y, Z, CONTROLLER, -1);
            else target.set(pos.getX(), pos.getY(), pos.getZ(), AsteriaLayout.PLATING, id);
        }
    }

    static synchronized BlockPattern pattern(MultiblockMachineDefinition definition) {
        if (pattern != null) return pattern;
        var palette = new TraceabilityPredicate[CONTROLLER + 1];
        AsteriaBlocks.entries().values().forEach(entry ->
                palette[entry.get().material()] = Predicates.blocks(entry.get()));
        palette[CONTROLLER] = Predicates.controller(Predicates.blocks(definition.getBlock()));
        var ports = Predicates.abilities(PartAbility.IMPORT_ITEMS, PartAbility.EXPORT_ITEMS,
                PartAbility.IMPORT_FLUIDS, PartAbility.INPUT_ENERGY)
                .or(Predicates.blocks(MillenniumComputation.RECEIVERS.toArray(Block[]::new)));
        var cells = new TraceabilityPredicate[DEPTH][HEIGHT][];
        var empty = new TraceabilityPredicate[WIDTH];
        Arrays.fill(empty, Predicates.any());
        for (var slice : cells) Arrays.fill(slice, empty);
        visit((x, y, z, id, original) -> {
            if (cells[z][y] == empty) cells[z][y] = empty.clone();
            var match = palette[id];
            if (original >= 0) {
                // Plating first for GT construction. Preserve the exact old trim at this position.
                if (original != id) match = match.or(palette[original]);
                match = match.or(ports);
            }
            cells[z][y][x] = match;
        });
        var repetitions = new int[DEPTH][2];
        for (var pair : repetitions) pair[0] = pair[1] = 1;
        return pattern = new BlockPattern(cells, new RelativeDirection[]{
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK},
                repetitions, new int[]{X, Y, Z, Z, Z});
    }

    static synchronized List<MultiblockShapeInfo> previews(MultiblockMachineDefinition definition) {
        if (previews != null) return previews;
        var palette = new BlockInfo[CONTROLLER + 1];
        AsteriaBlocks.entries().values().forEach(entry ->
                palette[entry.get().material()] = new BlockInfo(entry.get()));
        palette[CONTROLLER] = new BlockInfo(definition.getBlock().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH), true);
        // GTL expects null for unconstrained cells. Share only immutable empty rows.
        var blocks = new BlockInfo[WIDTH][HEIGHT][];
        var empty = new BlockInfo[DEPTH];
        for (var slice : blocks) Arrays.fill(slice, empty);
        visit((x, y, z, id, original) -> {
            if (blocks[x][y] == empty) blocks[x][y] = empty.clone();
            blocks[x][y][z] = palette[id];
        });
        return previews = List.of(new MultiblockShapeInfo(blocks));
    }
}
