// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.google.common.base.Suppliers;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.pattern.BlockPattern;
import com.gregtechceu.gtceu.api.pattern.MultiblockShapeInfo;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.api.pattern.Predicates;
import com.gregtechceu.gtceu.api.pattern.TraceabilityPredicate;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;
import com.lowdragmc.lowdraglib.utils.BlockInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.Arrays;
import java.util.function.Supplier;

final class OrbitalControllerPattern extends BlockPattern {
    private final Supplier<MultiblockShapeInfo> preview;

    private OrbitalControllerPattern(TraceabilityPredicate[][][] cells, int[][] repetitions, int[] center,
                                     Supplier<MultiblockShapeInfo> preview) {
        super(cells, new RelativeDirection[]{RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK},
                repetitions, center);
        this.preview = Suppliers.memoize(preview::get);
    }

    static BlockPattern create(MultiblockMachineDefinition definition) {
        try {
            ChaosStructure structure = ChaosConstruction.orbitalStructure();
            BlockPos controller = OrbitalTopology.controllerOffset();
            var palette = new TraceabilityPredicate[structure.palette.length + 1];
            var blocks = new BlockInfo[palette.length];
            palette[0] = Predicates.air();
            blocks[0] = BlockInfo.EMPTY;
            for (int material = 1; material < palette.length; material++) {
                var expected = ChaosConstruction.parseState(structure.palette[material - 1]);
                BlockInfo block = new BlockInfo(expected.blockState());
                blocks[material] = block;
                palette[material] = new TraceabilityPredicate(
                        state -> ChaosConstruction.matches(state.getBlockState(), expected),
                        () -> new BlockInfo[]{block});
            }
            int radius = structure.radius;
            int height = ChaosConstruction.ORBITAL_HEIGHT;
            int width = radius * 2 + 1;
            var emptyRow = new TraceabilityPredicate[width];
            Arrays.fill(emptyRow, Predicates.any());
            var cells = new TraceabilityPredicate[width][height * 2 + 1][];
            var repetitions = new int[width][2];
            for (int z = 0; z < width; z++) {
                Arrays.fill(cells[z], emptyRow);
                Arrays.fill(repetitions[z], 1);
            }
            for (var section : structure.sections) {
                for (int entry : section.entries()) {
                    BlockPos relative = ChaosStructure.position(BlockPos.ZERO, section, entry);
                    int z = relative.getZ() + radius;
                    int y = relative.getY() + height;
                    var row = cells[z][y];
                    if (row == emptyRow) cells[z][y] = row = emptyRow.clone();
                    row[relative.getX() + radius] = relative.equals(controller)
                            ? Predicates.controller(Predicates.blocks(definition.getBlock()))
                            : palette[ChaosStructure.Section.material(entry)];
                }
            }
            int z = controller.getZ() + radius;
            return new OrbitalControllerPattern(cells, repetitions,
                    new int[]{controller.getX() + radius, controller.getY() + height, z, z, z},
                    () -> buildPreview(structure, blocks, controller, definition));
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException failure) {
            throw new IllegalStateException("Cannot resolve the orbital GTBSS pattern", failure);
        }
    }

    static MultiblockShapeInfo preview(MultiblockMachineDefinition definition) {
        return ((OrbitalControllerPattern) definition.getPatternFactory().get()).preview.get();
    }

    private static MultiblockShapeInfo buildPreview(ChaosStructure structure, BlockInfo[] palette,
                                                    BlockPos controller, MultiblockMachineDefinition definition) {
        int radius = structure.radius;
        int height = ChaosConstruction.ORBITAL_HEIGHT;
        int width = radius * 2 + 1;
        var blocks = new BlockInfo[width][height * 2 + 1][];
        var empty = new BlockInfo[0];
        for (var slice : blocks) Arrays.fill(slice, empty);
        for (var section : structure.sections) {
            for (int entry : section.entries()) {
                int material = ChaosStructure.Section.material(entry);
                if (material == 0) continue;
                BlockPos pos = ChaosStructure.position(BlockPos.ZERO, section, entry);
                int x = pos.getX() + radius;
                int y = pos.getY() + height;
                if (blocks[x][y] == empty) {
                    var row = new BlockInfo[width];
                    Arrays.fill(row, BlockInfo.EMPTY);
                    blocks[x][y] = row;
                }
                blocks[x][y][pos.getZ() + radius] = palette[material];
            }
        }
        var state = definition.getBlock().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,
                Direction.NORTH);
        blocks[controller.getX() + radius][controller.getY() + height][controller.getZ() + radius] =
                new BlockInfo(state, true);
        return new MultiblockShapeInfo(blocks);
    }

    @Override
    public boolean checkPatternAt(MultiblockState state, BlockPos center, Direction front,
                                  Direction upwards, boolean flipped, boolean savePredicate) {
        return super.checkPatternAt(state, center, Direction.NORTH, Direction.NORTH, false, savePredicate);
    }

    @Override
    public void autoBuild(Player player, MultiblockState state) {
        if (player instanceof ServerPlayer operator && state.getController() instanceof OrbitalControllerMachine machine) {
            ChaosConstruction.useTerminal(operator, machine.getPos(), ItemStack.EMPTY, false);
        }
    }
}
