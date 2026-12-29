package com.dishanhai.gt_shanhai.common.machine.starfall;

import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialStructurePattern;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.pattern.BlockPattern;
import com.gregtechceu.gtceu.api.pattern.MultiblockShapeInfo;
import com.gregtechceu.gtceu.api.pattern.Predicates;
import com.gregtechceu.gtceu.api.pattern.TraceabilityPredicate;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;
import com.lowdragmc.lowdraglib.utils.BlockInfo;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearLayout.*;

/** 北向结构的字符、行、层分别沿 +X、+Y、+Z 增大。 */
final class StarfallSpearStructure {
    private StarfallSpearStructure() {}

    /** Include clear beam segments. They can span several chunks with no physical parts. */
    static long[] requiredChunks(BlockPos controller, Direction front) {
        var right = front.getClockWise();
        var chunks = new LongOpenHashSet();
        Visitor add = (x, y, z, role) -> chunks.add(ChunkPos.asLong(
                (controller.getX() + x * right.getStepX() - z * front.getStepX()) >> 4,
                (controller.getZ() + x * right.getStepZ() - z * front.getStepZ()) >> 4));
        StarfallSpearLayout.forEach(add);
        StarfallSpearLayout.forEachClear(add);
        return chunks.toLongArray();
    }

    static BlockPattern pattern(MultiblockMachineDefinition definition) {
        var palette = Map.of('C', Predicates.blocks(DShanhaiBlocks.STARFALL_SPEAR_CASING.get()),
                'R', Predicates.blocks(DShanhaiBlocks.STARFALL_SPEAR_RING.get()),
                'E', Predicates.blocks(DShanhaiBlocks.STARFALL_SPEAR_EMITTER.get()),
                'O', Predicates.blocks(DShanhaiBlocks.STARFALL_SPEAR_OBELISK.get()),
                ' ', Predicates.air(), '~', Predicates.controller(Predicates.blocks(definition.getBlock())));
        // Most of the 350 × 97 × 97 envelope is unconstrained. Keep its dimensions for GT tools,
        // share blank rows and only visit material cells and required clearance during a world check.
        var empty = new TraceabilityPredicate[WIDTH];
        Arrays.fill(empty, Predicates.any());
        var cells = new TraceabilityPredicate[DEPTH][HEIGHT][];
        for (var slice : cells) Arrays.fill(slice, empty);
        Visitor apply = (dx, dy, dz, role) -> {
            var slice = cells[dz + CONTROL_Z];
            int y = dy + CONTROL_Y;
            if (slice[y] == empty) slice[y] = empty.clone();
            slice[y][dx + CONTROL_X] = palette.get(role);
        };
        StarfallSpearLayout.forEach(apply);
        StarfallSpearLayout.forEachClear(apply);
        int[][] repetitions = new int[DEPTH][2];
        for (var pair : repetitions) Arrays.fill(pair, 1);
        return PrimordialStructurePattern.optimize(new BlockPattern(cells,
                new RelativeDirection[]{RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK},
                repetitions, new int[]{CONTROL_X, CONTROL_Y, CONTROL_Z, CONTROL_Z, CONTROL_Z}));
    }

    static List<MultiblockShapeInfo> previews(MultiblockMachineDefinition definition) {
        var palette = Map.of('C', new BlockInfo(DShanhaiBlocks.STARFALL_SPEAR_CASING.get()),
                'R', new BlockInfo(DShanhaiBlocks.STARFALL_SPEAR_RING.get()),
                'E', new BlockInfo(DShanhaiBlocks.STARFALL_SPEAR_EMITTER.get()),
                'O', new BlockInfo(DShanhaiBlocks.STARFALL_SPEAR_OBELISK.get()),
                '~', new BlockInfo(definition.getBlock().defaultBlockState()
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH), true));
        // GTLCore skips null cells. Filling the whole preview with EMPTY would insert over
        // three million unrelated positions into the JEI scene.
        var blocks = new BlockInfo[WIDTH][HEIGHT][];
        var empty = new BlockInfo[DEPTH];
        for (var slice : blocks) Arrays.fill(slice, empty);
        Visitor assign = (dx, dy, dz, role) -> {
            var slice = blocks[dx + CONTROL_X];
            int y = dy + CONTROL_Y;
            if (slice[y] == empty) slice[y] = empty.clone();
            slice[y][dz + CONTROL_Z] = role == ' ' ? BlockInfo.EMPTY : palette.get(role);
        };
        StarfallSpearLayout.forEach(assign);
        StarfallSpearLayout.forEachClear(assign);
        return List.of(new MultiblockShapeInfo(blocks));
    }
}
