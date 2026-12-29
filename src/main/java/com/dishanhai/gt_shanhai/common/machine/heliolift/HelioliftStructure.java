package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.item.ShanhaiUltimateTerminalBehavior;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.pattern.BlockPattern;
import com.gregtechceu.gtceu.api.pattern.MultiblockShapeInfo;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.api.pattern.Predicates;
import com.gregtechceu.gtceu.api.pattern.TraceabilityPredicate;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;
import com.lowdragmc.lowdraglib.utils.BlockInfo;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;
import java.util.IdentityHashMap;

/** GT uses [z][y][x] for matching and [x][y][z] for previews. Both use the same HLL1 projection. */
final class HelioliftStructure extends BlockPattern {
    static final int CONTROLLER = -2;
    static final int CLEARANCE = -1;

    @FunctionalInterface
    interface Visitor {
        void set(int x, int y, int z, int index);
    }

    static void visit(HelioliftLayout layout, Visitor visitor) {
        var tier = layout.tier();
        int x = layout.universal() ? layout.buildWidth() / 2 : tier.width() / 2;
        int y = tier.height() / 2, z = layout.buildDepth() / 2;
        for (int i = 0; i < layout.buildSize(); i++) {
            visitor.set(x + layout.x(i), y + layout.y(i), z + layout.z(i), i);
        }
        for (var beam : layout.beams()) {
            for (var p : beam.path()) visitor.set(x + p.getX(), y + p.getY(), z + p.getZ(), CLEARANCE);
        }
        for (var p : layout.walkway()) visitor.set(x + p.getX(), y + p.getY(), z + p.getZ(), CLEARANCE);
        var p = layout.controller();
        visitor.set(x + p.getX(), y + p.getY(), z + p.getZ(), CONTROLLER);
    }

    private HelioliftStructure(TraceabilityPredicate[][][] cells, int[][] repetitions, int[] offset) {
        super(cells, new RelativeDirection[]{RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK},
                repetitions, offset);
    }

    static HelioliftStructure pattern(MultiblockMachineDefinition definition, HelioliftLayout layout) {
        var tier = layout.tier();
        var cells = new TraceabilityPredicate[layout.buildDepth()][tier.height()][];
        var empty = new TraceabilityPredicate[layout.buildWidth()];
        Arrays.fill(empty, Predicates.any());
        for (var slice : cells) Arrays.fill(slice, empty);
        var palette = new IdentityHashMap<BlockState, TraceabilityPredicate>();
        var sockets = new IdentityHashMap<BlockState, TraceabilityPredicate>();
        var docks = new IdentityHashMap<BlockState, TraceabilityPredicate>();
        var dockPorts = new IdentityHashMap<BlockState, TraceabilityPredicate>();
        var hatches = Predicates.blocks(HelioliftHatches.blocks(layout.universal()));
        var air = Predicates.air();
        var offset = new int[5];
        visit(layout, (x, y, z, i) -> {
            if (cells[z][y] == empty) cells[z][y] = empty.clone();
            if (i == CONTROLLER) {
                cells[z][y][x] = Predicates.controller(Predicates.blocks(definition.getBlock()));
                offset[0] = x;
                offset[1] = y;
                offset[2] = offset[3] = offset[4] = z;
            } else if (i == CLEARANCE) {
                cells[z][y][x] = air;
            } else {
                BlockState part = HelioliftBlocks.state(layout, i);
                boolean hatch = layout.hatch(i);
                if (i >= layout.dockStart()) {
                    cells[z][y][x] = (hatch ? dockPorts : docks).computeIfAbsent(part, p -> optionalBay(p, hatch));
                } else if (hatch) {
                    cells[z][y][x] = sockets.computeIfAbsent(part, p -> Predicates.states(p).or(hatches));
                } else {
                    cells[z][y][x] = palette.computeIfAbsent(part, Predicates::states);
                }
            }
        });
        var repetitions = new int[layout.buildDepth()][2];
        for (var pair : repetitions) Arrays.fill(pair, 1);
        return new HelioliftStructure(cells, repetitions, offset);
    }

    /** All optional cells must agree within the same GT pass. A partial bay cannot provide live ports. */
    private static TraceabilityPredicate optionalBay(BlockState panel, boolean port) {
        return new TraceabilityPredicate(state -> {
            var block = state.getBlockState();
            boolean present = !block.isAir();
            if (present ? block != panel && !(port && HelioliftHatches.accepts(block, true))
                    : !block.getFluidState().isEmpty()) return false;
            return state.getMatchContext().getOrPut("gt_shanhai.heliolift.bays", present) == present;
        }, () -> new BlockInfo[]{new BlockInfo(panel)});
    }

    static MultiblockShapeInfo preview(MultiblockMachineDefinition definition, HelioliftLayout layout) {
        var tier = layout.tier();
        var blocks = new BlockInfo[layout.buildWidth()][tier.height()][];
        // GTL skips null cells. Keep the full dimensions without allocating the empty volume.
        var empty = new BlockInfo[layout.buildDepth()];
        for (var slice : blocks) Arrays.fill(slice, empty);
        var palette = new IdentityHashMap<BlockState, BlockInfo>();
        visit(layout, (x, y, z, i) -> {
            if (i == CLEARANCE) return;
            if (blocks[x][y] == empty) blocks[x][y] = empty.clone();
            blocks[x][y][z] = i == CONTROLLER ? new BlockInfo(definition.getBlock().defaultBlockState(), true)
                    : palette.computeIfAbsent(HelioliftBlocks.state(layout, i), BlockInfo::new);
        });
        return new MultiblockShapeInfo(blocks);
    }

    @Override
    public boolean checkPatternAt(MultiblockState state, boolean savePredicate) {
        if (!(state.getController() instanceof HelioliftControllerMachine machine)) return false;
        if (state.world instanceof ServerLevel level) {
            var plan = machine.layout();
            var anchor = state.controllerPos.subtract(plan.controller()).offset(plan.anchor());
            // GTL reads block entities with IMMEDIATE, which could silently repair a missing anchor.
            if (!HelioliftInspection.anchor(level, anchor, plan)) {
                state.setError(level.hasChunkAt(anchor) ? MultiblockState.UNINIT_ERROR : MultiblockState.UNLOAD_ERROR);
                return false;
            }
        }
        // GT normally tries all four headings for a machine with no facing property. HLL1 is world-aligned.
        return checkPatternAt(state, state.controllerPos, Direction.NORTH, Direction.NORTH, false, savePredicate);
    }

    @Override
    public void autoBuild(Player player, MultiblockState state) {
        if (player instanceof ServerPlayer operator && state.getController() instanceof HelioliftControllerMachine machine) {
            ShanhaiUltimateTerminalBehavior.INSTANCE.buildHeliolift(operator, machine);
        }
    }
}
