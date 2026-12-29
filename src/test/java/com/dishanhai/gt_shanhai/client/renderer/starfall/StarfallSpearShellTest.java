package com.dishanhai.gt_shanhai.client.renderer.starfall;

import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearLayout;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.*;

class StarfallSpearShellTest {
    // Distinct instances compare equal. Masks must follow the actual world instance.
    private record World() implements BlockGetter {
        @Override public BlockEntity getBlockEntity(BlockPos pos) { throw new AssertionError("queried entity"); }
        @Override public BlockState getBlockState(BlockPos pos) { throw new AssertionError("queried state"); }
        @Override public FluidState getFluidState(BlockPos pos) { throw new AssertionError("queried fluid"); }
        @Override public int getHeight() { return 384; }
        @Override public int getMinBuildHeight() { return -64; }
    }

    private static final BlockPos HOST = new BlockPos(-17, 63, 15);
    private static final World LEVEL = new World();

    @ParameterizedTest
    @EnumSource(value = Direction.class, names = {"NORTH", "EAST", "SOUTH", "WEST"})
    void matchingRolesOnlyAndExactSectionCoverage(Direction facing) {
        var index = new StarfallSpearShell.Index();
        var cursor = HOST.mutable();
        index.display(LEVEL, cursor, facing, true, 1);
        cursor.move(Direction.UP);
        var first = index.view;
        var sections = check(first, LEVEL, HOST, facing, true);
        assertFalse(sections.isEmpty());
        assertEquals(sections, index.dirty);
        index.dirty.clear();
        index.display(LEVEL, HOST, facing, true, 2);
        assertSame(first, index.view);
        assertTrue(index.dirty.isEmpty());
        index.display(LEVEL, HOST, facing, false, 3);
        assertEquals(sections, index.dirty);
        check(index.view, LEVEL, HOST, facing, false);
        // A terrain job may still own the view that preceded removal.
        check(first, LEVEL, HOST, facing, true);
    }

    @Test
    void rotationReloadAndWorldReplacement() {
        var index = new StarfallSpearShell.Index();
        index.display(LEVEL, HOST, Direction.NORTH, true, 1);
        var old = check(index.view, LEVEL, HOST, Direction.NORTH, true);
        index.dirty.clear();
        index.display(LEVEL, HOST, Direction.EAST, true, 2);
        var rotated = check(index.view, LEVEL, HOST, Direction.EAST, true);
        old.addAll(rotated);
        assertEquals(old, index.dirty);
        index.dirty.clear();
        index.clear();
        assertEquals(rotated, index.dirty);
        check(index.view, LEVEL, HOST, Direction.EAST, false);
        var next = new World();
        index.display(next, HOST, Direction.WEST, true, 3);
        index.display(LEVEL, HOST, Direction.WEST, false, 4);
        assertEquals(check(index.view, next, HOST, Direction.WEST, true), index.dirty);
        check(index.view, LEVEL, HOST, Direction.WEST, false);
        index.discard();
        assertTrue(index.dirty.isEmpty());
        check(index.view, next, HOST, Direction.WEST, false);
    }

    @Test
    void invalidationRangeAndLostRendererOnlyExpireAffectedHosts() {
        var index = new StarfallSpearShell.Index();
        int separation = StarfallSpearShell.VIEW_DISTANCE + 48;
        var other = HOST.offset(separation, 0, 0);
        var between = Vec3.atCenterOf(HOST.offset(separation / 2, 0, 0));
        index.display(LEVEL, HOST, Direction.NORTH, true, 1);
        index.display(LEVEL, other, Direction.SOUTH, true, 1);
        index.sweep(2, between, (pos, facing) -> pos.equals(other));
        check(index.view, LEVEL, HOST, Direction.NORTH, false);
        check(index.view, LEVEL, other, Direction.SOUTH, true);
        index.display(LEVEL, HOST, Direction.NORTH, true, 3);
        index.sweep(4, Vec3.atCenterOf(HOST), (pos, facing) -> true);
        check(index.view, LEVEL, other, Direction.SOUTH, false);
        index.display(LEVEL, HOST, Direction.NORTH, true, 19);
        index.sweep(25, between, (pos, facing) -> true);
        check(index.view, LEVEL, HOST, Direction.NORTH, true);
        index.sweep(40, between, (pos, facing) -> true);
        check(index.view, LEVEL, HOST, Direction.NORTH, false);
    }

    private static LongOpenHashSet check(StarfallSpearShell.View view, World world, BlockPos host,
                                         Direction facing, boolean expected) {
        var sections = new LongOpenHashSet();
        StarfallSpearLayout.forEach((x, y, z, role) -> {
            var pos = switch (facing) {
                case NORTH -> host.offset(x, y, z);
                case EAST -> host.offset(-z, y, x);
                case SOUTH -> host.offset(-x, y, -z);
                case WEST -> host.offset(z, y, -x);
                default -> throw new AssertionError(facing);
            };
            if (role != '~') sections.add(SectionPos.asLong(pos));
            for (char material : "CREO~".toCharArray()) {
                assertEquals(expected && material == role && role != '~', view.hidden(world, pos, material));
            }
        });
        return sections;
    }
}
