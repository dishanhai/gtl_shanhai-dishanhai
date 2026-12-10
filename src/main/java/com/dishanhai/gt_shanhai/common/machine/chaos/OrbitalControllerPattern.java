// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.google.common.base.Suppliers;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.pattern.BlockPattern;
import com.gregtechceu.gtceu.api.pattern.MultiblockShapeInfo;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.api.pattern.Predicates;
import com.gregtechceu.gtceu.api.pattern.TraceabilityPredicate;
import com.gregtechceu.gtceu.api.pattern.error.PatternError;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;
import com.lowdragmc.lowdraglib.utils.BlockInfo;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.Arrays;
import java.util.function.Supplier;

public final class OrbitalControllerPattern extends BlockPattern {
    private final Supplier<MultiblockShapeInfo> preview;
    private final TraceabilityPredicate[][][] constraints;

    private OrbitalControllerPattern(TraceabilityPredicate[][][] cells, int[][] repetitions, int[] center,
                                     Supplier<MultiblockShapeInfo> preview) {
        super(cells, new RelativeDirection[]{RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK},
                repetitions, center);
        this.preview = Suppliers.memoize(preview::get);
        constraints = cells;
    }

    static BlockPattern create(MultiblockMachineDefinition definition) {
        return forLayout(definition, OrbitalLayout.LEGACY);
    }

    private static final java.util.Map<OrbitalLayout, OrbitalControllerPattern> RIFT_PATTERNS =
            new java.util.EnumMap<>(OrbitalLayout.class);

    static synchronized OrbitalControllerPattern rift(MultiblockMachineDefinition definition, OrbitalLayout layout) {
        return RIFT_PATTERNS.computeIfAbsent(layout, key -> forLayout(definition, key));
    }

    private static OrbitalControllerPattern forLayout(MultiblockMachineDefinition definition, OrbitalLayout layout) {
        try {
            ChaosStructure structure = ChaosConstruction.orbitalStructure(layout);
            BlockPos controller = layout.controller();
            var palette = new TraceabilityPredicate[structure.palette.length + 1];
            var blocks = new BlockInfo[palette.length];
            palette[0] = Predicates.air();
            blocks[0] = BlockInfo.EMPTY;
            for (int material = 1; material < palette.length; material++) {
                var expected = ChaosConstruction.parseState(structure.palette[material - 1]);
                BlockInfo block = new BlockInfo(expected.blockState());
                blocks[material] = block;
                palette[material] = new ArchivePredicate(expected, block);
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

    private static final class ArchivePredicate extends TraceabilityPredicate {
        private final BlockStateParser.BlockResult expected;

        private ArchivePredicate(BlockStateParser.BlockResult expected, BlockInfo block) {
            super(state -> ChaosConstruction.matches(state.getBlockState(), expected), () -> new BlockInfo[]{block});
            this.expected = expected;
        }
    }

    public static boolean matchesBlock(TraceabilityPredicate predicate, BlockState state) {
        return predicate instanceof ArchivePredicate archive
                ? ChaosConstruction.matches(state, archive.expected) : state.isAir();
    }

    TraceabilityPredicate constraintAt(BlockPos origin, BlockPos position) {
        int radius = constraints.length / 2;
        return constraints[position.getZ() - origin.getZ() + radius]
                [position.getY() - origin.getY() + ChaosConstruction.ORBITAL_HEIGHT]
                [position.getX() - origin.getX() + radius];
    }

    static java.util.List<MultiblockShapeInfo> previews(MultiblockMachineDefinition definition) {
        // Original order/default first; the Rift is an additional native preview, not a migration.
        return java.util.List.of(((OrbitalControllerPattern) definition.getPatternFactory().get()).preview.get(),
                rift(definition, OrbitalLayout.RIFT).preview.get(), rift(definition, OrbitalLayout.SEALED).preview.get());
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
        if (!savePredicate && state.getWorld() instanceof ServerLevel
                && state.getController() instanceof OrbitalControllerMachine machine
                && state == machine.getMultiblockState()) return machine.checkPattern();
        boolean matched = super.checkPatternAt(state, center, Direction.NORTH, Direction.NORTH, false, savePredicate);
        if (!matched && state.error != null && state.error.getClass() == PatternError.class) {
            state.setError(archiveError());
        }
        return matched;
    }

    static PatternError archiveError() {
        return new PatternError() {
                @Override
                public Component getErrorInfo() {
                    if (worldState.predicate.isAir()) {
                        return Component.translatable("gtceu.multiblock.pattern.error",
                                Blocks.AIR.getName(), getPos().toShortString());
                    }
                    var names = Component.empty();
                    for (var candidates : getCandidates()) {
                        if (candidates.isEmpty()) continue;
                        if (!names.getSiblings().isEmpty()) names.append(", ");
                        names.append(candidates.getFirst().getHoverName());
                    }
                    return Component.translatable("gtceu.multiblock.pattern.error",
                            names, getPos().toShortString());
                }
        };
    }

    @Override
    public void autoBuild(Player player, MultiblockState state) {
        if (player instanceof ServerPlayer operator && state.getController() instanceof OrbitalControllerMachine machine) {
            ChaosConstruction.useTerminal(operator, machine.getPos(), ItemStack.EMPTY, false);
        }
    }
}
