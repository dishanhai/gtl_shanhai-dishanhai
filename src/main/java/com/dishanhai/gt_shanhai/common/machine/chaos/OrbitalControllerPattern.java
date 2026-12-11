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
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public final class OrbitalControllerPattern extends BlockPattern {
    private final Supplier<MultiblockShapeInfo> preview;
    private final Map<OrbitalOrientation, MultiblockShapeInfo> worldPreviews = new EnumMap<>(OrbitalOrientation.class);
    private final java.util.function.Function<OrbitalOrientation, MultiblockShapeInfo> worldPreview;
    private final TraceabilityPredicate[][][] constraints;
    private final OrbitalLayout layout;

    private OrbitalControllerPattern(TraceabilityPredicate[][][] cells, int[][] repetitions, int[] center,
                                     java.util.function.Function<OrbitalOrientation, MultiblockShapeInfo> worldPreview, OrbitalLayout layout) {
        super(cells, new RelativeDirection[]{RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK},
                repetitions, center);
        this.preview = Suppliers.memoize(() -> worldPreview.apply(OrbitalOrientation.NORTH));
        this.worldPreview = worldPreview;
        constraints = cells;
        this.layout = layout;
    }

    static BlockPattern create(MultiblockMachineDefinition definition) {
        return forLayout(definition, OrbitalLayout.DEFAULT);
    }

    private static final Map<OrbitalLayout, OrbitalControllerPattern> PATTERNS = new EnumMap<>(OrbitalLayout.class);

    static synchronized OrbitalControllerPattern forLayout(MultiblockMachineDefinition definition, OrbitalLayout layout) {
        return PATTERNS.computeIfAbsent(layout, key -> buildPattern(definition, key));
    }

    private static OrbitalControllerPattern buildPattern(MultiblockMachineDefinition definition, OrbitalLayout layout) {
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
                    orientation -> buildPreview(structure, blocks, controller, definition, orientation), layout);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException failure) {
            throw new IllegalStateException("Cannot resolve the orbital GTBSS pattern", failure);
        }
    }

    private static final class ArchivePredicate extends TraceabilityPredicate {
        private final BlockStateParser.BlockResult expected;

        private ArchivePredicate(BlockStateParser.BlockResult expected, BlockInfo block) {
            super(state -> ChaosConstruction.matches(state.getBlockState(), expected,
                    state.getController() instanceof OrbitalControllerMachine machine
                            ? machine.archiveOrientation() : OrbitalOrientation.NORTH), () -> new BlockInfo[]{block});
            this.expected = expected;
        }
    }

    public static boolean matchesBlock(TraceabilityPredicate predicate, BlockState state, OrbitalOrientation orientation) {
        return predicate instanceof ArchivePredicate archive
                ? ChaosConstruction.matches(state, archive.expected, orientation) : state.isAir();
    }

    static boolean matchesAt(MultiblockState state, TraceabilityPredicate predicate, OrbitalOrientation orientation) {
        return predicate instanceof ArchivePredicate
                ? matchesBlock(predicate, state.getBlockState(), orientation) : predicate.test(state);
    }

    TraceabilityPredicate constraintAt(BlockPos position) {
        int radius = constraints.length / 2;
        return constraints[position.getZ() + radius]
                [position.getY() + ChaosConstruction.ORBITAL_HEIGHT]
                [position.getX() + radius];
    }

    static List<MultiblockShapeInfo> previews(MultiblockMachineDefinition definition) {
        return previews(definition, OrbitalLayout.DEFAULT);
    }

    static List<MultiblockShapeInfo> previews(MultiblockMachineDefinition definition, OrbitalLayout layout) {
        return List.of(forLayout(definition, layout).preview.get());
    }

    static List<MultiblockShapeInfo> worldPreviews(MultiblockMachineDefinition definition, OrbitalLayout layout,
                                                       OrbitalOrientation orientation) {
        var pattern = forLayout(definition, layout);
        if (orientation == OrbitalOrientation.NORTH) return List.of(pattern.preview.get());
        synchronized (pattern.worldPreviews) {
            return List.of(pattern.worldPreviews.computeIfAbsent(orientation, pattern.worldPreview));
        }
    }

    private static MultiblockShapeInfo buildPreview(ChaosStructure structure, BlockInfo[] palette,
                                                    BlockPos controller, MultiblockMachineDefinition definition, OrbitalOrientation orientation) {
        int radius = structure.radius;
        int height = ChaosConstruction.ORBITAL_HEIGHT;
        int width = radius * 2 + 1;
        // GT rotates the coordinates and machine states itself. Ordinary palette states need the same rotation here.
        if (orientation != OrbitalOrientation.NORTH) {
            palette = palette.clone();
            for (int i=1; i<palette.length; i++) {
                var state = palette[i].getBlockState();
                if (!(state.getBlock() instanceof com.gregtechceu.gtceu.api.block.MetaMachineBlock))
                    palette[i] = new BlockInfo(state.rotate(orientation.rotation()));
            }
        }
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
        var orientation = layout.orientation(front);
        boolean matched = super.checkPatternAt(state, center, orientation.front(), Direction.NORTH, false, savePredicate);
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
