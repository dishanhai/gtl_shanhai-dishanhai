package com.dishanhai.gt_shanhai.client;

// Author: dishanhai
import com.gtladd.gtladditions.utils.CommonUtils;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.event.level.ChunkEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ShanhaiRingHelperTest {
    @AfterEach void clearRestorationLedger() { ShanhaiRingHelper.clearAll(); }

    @Test
    void currentDependencyProvidesAllThreeNonemptyRingPatterns() {
        String[][][] rings = ShanhaiRingHelper.ringPatterns();
        assertEquals(3, rings.length);
        for (String[][] ring : rings) {
            assertTrue(Arrays.stream(ring).flatMap(Arrays::stream)
                    .anyMatch(row -> row.chars().anyMatch(c -> c != ' ')));
        }
        assertSame(rings, ShanhaiRingHelper.ringPatterns());
    }

    @ParameterizedTest
    @EnumSource(value = Direction.class, names = {"NORTH", "SOUTH", "EAST", "WEST"})
    void sparseOffsetsMatchEveryOccupiedCellOfTheNativeBinInOrder(Direction facing) {
        var original = new LongArrayList();
        int denseCells = 0;
        for (String[][] ring : ShanhaiRingHelper.ringPatterns()) {
            for (int x = 0; x < ring.length; x++) {
                for (int y = 0; y < ring[x].length; y++) {
                    for (int z = 0; z < ring[x][y].length(); z++) {
                        denseCells++;
                        if (ring[x][y].charAt(z) == ' ') continue;
                        // The dense scanner's two legacy cell transforms, including the 94-wide correction.
                        BlockPos pos = BlockPos.containing(CommonUtils.INSTANCE.getRotatedRenderPosition(
                                Direction.EAST, facing, ring.length == 94 ? -123.0 : -122.0, 0.0, 0.0));
                        original.add(pos.offset(BlockPos.containing(CommonUtils.INSTANCE.getRotatedRenderPosition(
                                Direction.WEST, facing, x - ring.length / 2, ring[0].length / 2 - y,
                                z - ring[0][0].length() / 2))).asLong());
                    }
                }
            }
        }
        long[] offsets = ShanhaiRingHelper.ringOffsets(facing);
        assertArrayEquals(original.toLongArray(), offsets);
        assertTrue(offsets.length > 0 && offsets.length < denseCells / 10, "再掃描只訪問稀疏位置");
        assertSame(offsets, ShanhaiRingHelper.ringOffsets(facing));
    }

    @Test
    void lateChunkAndServerCorrectionAreReconciledOnTheNextScan() throws Exception {
        TestLevel level = testLevel();
        BlockPos machine = new BlockPos(-83, 85, 37);
        long[] offsets = ShanhaiRingHelper.ringOffsets(Direction.EAST);
        BlockPos first = machine.offset(BlockPos.of(offsets[0]));
        BlockPos late = Arrays.stream(offsets).mapToObj(BlockPos::of).map(machine::offset)
                .filter(pos -> ChunkPos.asLong(pos) != ChunkPos.asLong(first)).findFirst().orElseThrow();
        level.loaded.add(ChunkPos.asLong(first));
        level.states.put(first, Blocks.STONE.defaultBlockState());
        level.states.put(late, Blocks.IRON_BLOCK.defaultBlockState());
        ShanhaiRingHelper.hideRings(level, machine, Direction.EAST);
        assertTrue(level.getBlockState(first).isAir());
        assertSame(Blocks.IRON_BLOCK.defaultBlockState(), level.getBlockState(late));

        level.loaded.add(ChunkPos.asLong(late));
        level.states.put(first, Blocks.GOLD_BLOCK.defaultBlockState()); // authoritative block update
        level.now = 39;
        ShanhaiRingHelper.hideRings(level, machine, Direction.EAST);
        assertEquals(1, level.writes);
        level.now = 40;
        ShanhaiRingHelper.hideRings(level, machine, Direction.EAST);
        assertTrue(level.getBlockState(first).isAir());
        assertTrue(level.getBlockState(late).isAir());
        assertEquals(3, level.writes);

        level.states.put(late, Blocks.DIAMOND_BLOCK.defaultBlockState());
        ShanhaiRingHelper.restoreRings(level, machine, Direction.EAST);
        assertSame(Blocks.GOLD_BLOCK.defaultBlockState(), level.getBlockState(first));
        assertSame(Blocks.DIAMOND_BLOCK.defaultBlockState(), level.getBlockState(late));
        assertEquals(4, level.writes, "restoration never overwrites a live non-air block");
    }

    @Test
    void facingChangeRestoresThePreviousShapeAndChunkUnloadForgetsOldStates() throws Exception {
        TestLevel level = testLevel();
        BlockPos machine = new BlockPos(11, 82, -44);
        BlockPos east = machine.offset(BlockPos.of(ShanhaiRingHelper.ringOffsets(Direction.EAST)[0]));
        BlockPos west = machine.offset(BlockPos.of(ShanhaiRingHelper.ringOffsets(Direction.WEST)[0]));
        level.loaded.add(ChunkPos.asLong(east));
        level.loaded.add(ChunkPos.asLong(west));
        level.states.put(east, Blocks.STONE.defaultBlockState());
        level.states.put(west, Blocks.IRON_BLOCK.defaultBlockState());
        ShanhaiRingHelper.hideRings(level, machine, Direction.EAST);
        ShanhaiRingHelper.hideRings(level, machine, Direction.WEST); // same tick must not hold the old facing
        assertSame(Blocks.STONE.defaultBlockState(), level.getBlockState(east));
        assertTrue(level.getBlockState(west).isAir());
        assertTrue(ShanhaiRingHelper.isBlockProtected(level, west));

        TestChunk chunk = (TestChunk) unsafe().allocateInstance(TestChunk.class);
        chunk.owner = level;
        chunk.position = new ChunkPos(west);
        ShanhaiRingHelper.onChunkUnload(new ChunkEvent.Unload(chunk));
        level.states.remove(west); // a fresh server snapshot is air now
        assertFalse(ShanhaiRingHelper.isBlockProtected(level, west));
        ShanhaiRingHelper.restoreRings(level, machine, Direction.WEST);
        assertTrue(level.getBlockState(west).isAir(), "an unloaded snapshot cannot resurrect the removed block");
    }

    @Test
    void dismantlingCannotResurrectRemovedCellsOrReplaceIntactMaterials() throws Exception {
        TestLevel level = testLevel();
        BlockPos host = new BlockPos(24, 67, -120);
        long[] offsets = ShanhaiRingHelper.ringOffsets(Direction.NORTH);
        BlockPos broken = host.offset(BlockPos.of(offsets[0]));
        BlockPos intact = Arrays.stream(offsets).mapToObj(BlockPos::of).map(host::offset)
                .filter(p -> !p.equals(broken)).findFirst().orElseThrow();
        var original = Blocks.OAK_LOG.defaultBlockState().setValue(
                net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.X);
        for (BlockPos p : java.util.List.of(broken, intact)) {
            level.loaded.add(ChunkPos.asLong(p));
            level.states.put(p, original);
        }
        ShanhaiRingHelper.hideRings(level, host, Direction.NORTH);
        assertTrue(level.getBlockState(broken).isAir());
        ShanhaiRingHelper.forgetServerUpdatedCell(level, broken);
        ShanhaiRingHelper.restoreRings(level, host, Direction.NORTH);
        assertTrue(level.getBlockState(broken).isAir());
        assertSame(original, level.getBlockState(intact));

        ShanhaiRingHelper.hideRings(level, host, Direction.NORTH);
        TestChunk chunk = (TestChunk) unsafe().allocateInstance(TestChunk.class);
        chunk.owner = level;
        chunk.position = new ChunkPos(intact);
        level.states.remove(intact);
        ShanhaiRingHelper.onChunkLoad(new ChunkEvent.Load(chunk, false));
        ShanhaiRingHelper.restoreRings(level, host, Direction.NORTH);
        assertTrue(level.getBlockState(intact).isAir());
    }

    @Test
    void switchingFromGenericToOmegaRestoresAnUnrelatedMaterialEvenInTheSameTick() throws Exception {
        TestLevel level = testLevel();
        BlockPos host = new BlockPos(12, 70, 0);
        BlockPos cell = host.offset(BlockPos.of(ShanhaiRingHelper.ringOffsets(Direction.SOUTH)[0]));
        level.loaded.add(ChunkPos.asLong(cell));
        level.states.put(cell, Blocks.DIAMOND_BLOCK.defaultBlockState());
        ShanhaiRingHelper.hideRings(level, host, Direction.SOUTH, false);
        assertTrue(ShanhaiRingHelper.isBlockProtected(level, cell));
        ShanhaiRingHelper.hideRings(level, host, Direction.SOUTH, true);
        assertFalse(ShanhaiRingHelper.isBlockProtected(level, cell));
        assertSame(Blocks.DIAMOND_BLOCK.defaultBlockState(), level.getBlockState(cell));
    }

    @Test
    void omegaGeometryNeverMasksAReplacementOfAnotherMaterial() throws Exception {
        TestLevel level = testLevel();
        BlockPos host = new BlockPos(12, 70, 0);
        BlockPos replaced = host.offset(BlockPos.of(ShanhaiRingHelper.ringOffsets(Direction.SOUTH)[0]));
        level.loaded.add(ChunkPos.asLong(replaced));
        level.states.put(replaced, Blocks.DIAMOND_BLOCK.defaultBlockState());
        ShanhaiRingHelper.hideRings(level, host, Direction.SOUTH, true);
        assertFalse(ShanhaiRingHelper.isBlockProtected(level, replaced));
        assertEquals(0, level.writes);
        ShanhaiRingHelper.restoreRings(level, host, Direction.SOUTH);
        assertSame(Blocks.DIAMOND_BLOCK.defaultBlockState(), level.getBlockState(replaced));
    }

    private static TestLevel testLevel() throws Exception {
        Unsafe unsafe = unsafe();
        TestLevel level = (TestLevel) unsafe.allocateInstance(TestLevel.class);
        unsafe.putBoolean(level, unsafe.objectFieldOffset(net.minecraft.world.level.Level.class
                .getField("isClientSide")), true);
        level.states = new HashMap<>();
        level.loaded = new HashSet<>();
        return level;
    }

    private static Unsafe unsafe() throws ReflectiveOperationException {
        Field field = Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return (Unsafe) field.get(null);
    }

    /** Real helper, fake client chunk contents; no window or network connection. */
    private static final class TestLevel extends ClientLevel {
        Map<BlockPos, BlockState> states;
        Set<Long> loaded;
        long now;
        int writes;

        TestLevel() { super(null, null, null, null, 0, 0, null, null, false, 0L); }
        @Override public long getGameTime() { return now; }
        @Override public boolean isLoaded(BlockPos pos) { return loaded.contains(ChunkPos.asLong(pos)); }
        @Override public BlockState getBlockState(BlockPos pos) {
            return states.getOrDefault(pos, Blocks.AIR.defaultBlockState());
        }
        @Override public boolean setBlock(BlockPos pos, BlockState state, int flags) {
            assertTrue(isLoaded(pos));
            assertEquals(122, flags);
            writes++;
            states.put(pos.immutable(), state);
            return true;
        }
    }

    private static final class TestChunk extends LevelChunk {
        TestLevel owner;
        ChunkPos position;

        TestChunk() { super(null, null); }
        @Override public TestLevel getWorldForge() { return owner; }
        @Override public ChunkPos getPos() { return position; }
    }
}
