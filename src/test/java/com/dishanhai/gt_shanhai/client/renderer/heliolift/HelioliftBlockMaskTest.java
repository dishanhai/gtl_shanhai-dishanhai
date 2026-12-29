// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.heliolift;

import com.dishanhai.gt_shanhai.api.structure.GTStructureBinary;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class HelioliftBlockMaskTest {
    // Deliberately equal across instances. Only level identity separates pending meshing jobs.
    private record World() implements BlockGetter {
        @Override public BlockEntity getBlockEntity(BlockPos pos) { throw new AssertionError("queried BE"); }
        @Override public BlockState getBlockState(BlockPos pos) { throw new AssertionError("queried level"); }
        @Override public FluidState getFluidState(BlockPos pos) { throw new AssertionError("queried fluid"); }
        @Override public int getHeight() { return 384; }
        @Override public int getMinBuildHeight() { return -64; }
    }

    private static final BlockState PANEL = Blocks.OAK_LOG.defaultBlockState();
    private static final BlockState WRONG_PANEL = PANEL.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
    private static final BlockState HATCH = Blocks.BIRCH_LOG.defaultBlockState()
            .setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z);
    private static final BlockState HOST = Blocks.SPRUCE_LOG.defaultBlockState()
            .setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
    private static final HelioliftBlockMask.Palette PALETTE = new HelioliftBlockMask.Palette(
            HOST.getBlock(), Set.of(HATCH.getBlock()), ignored -> PANEL);

    private static Stream<HelioliftLayout> layouts() {
        return Stream.concat(Stream.of(HelioliftLayout.Tier.values()).map(HelioliftLayout::of),
                Stream.of(HelioliftLayout.unified(), HelioliftLayout.expanded()));
    }

    @ParameterizedTest
    @MethodSource("layouts")
    void exactCellsAndMutableGtFacingsWithoutReadingTheWorld(HelioliftLayout layout) {
        var level = new World();
        var anchor = new BlockPos(-131, -41, -16);
        var center = anchor.subtract(layout.anchor());
        var index = new HelioliftBlockMask.Index();
        var dirty = index.set(level, anchor, layout, PALETTE);
        var view = index.snapshot(level);
        int ports = 0;
        for (int i = 0; i < layout.buildSize(); i++) {
            var pos = center.offset(layout.x(i), layout.y(i), layout.z(i));
            assertTrue(dirty.contains(SectionPos.asLong(pos)));
            assertTrue(view.hidden(pos, PANEL));
            assertFalse(view.hidden(pos, WRONG_PANEL));
            assertFalse(view.hidden(pos, HOST));
            assertEquals(layout.hatch(i), view.hidden(pos, HATCH));
            if (layout.hatch(i)) ports++;
        }
        assertEquals(layout.buildSize() > layout.dockStart() ? 34 : 10, ports);
        var host = center.offset(layout.controller());
        assertTrue(view.hidden(host, HOST));
        assertFalse(view.hidden(host, HATCH));
        assertFalse(view.hidden(host, PANEL));
        assertTrue(view.hidden(anchor, PANEL));
        assertFalse(view.hidden(center, PANEL));
        for (var pos : layout.walkway()) assertFalse(view.hidden(center.offset(pos), PANEL));
        for (var beam : layout.beams()) {
            for (var pos : beam.path()) assertFalse(view.hidden(center.offset(pos), PANEL));
        }
        assertSame(view, index.snapshot(level));
        assertTrue(index.set(level, anchor, layout, PALETTE).isEmpty());
        assertSame(view, index.snapshot(level));
        assertEquals(dirty, index.remove(level, anchor));
        assertTrue(index.remove(level, anchor).isEmpty());
        assertFalse(index.snapshot(level).hidden(host, HOST));
    }

    @Test
    void addingAndRemovingBaysInvalidatesOnlyTheirMeshAndAoNeighbours() {
        var level = new World();
        var index = new HelioliftBlockMask.Index();
        var anchor = new BlockPos(800, 88, 800);
        var base = HelioliftLayout.unified();
        var full = HelioliftLayout.expanded();
        var center = anchor.subtract(base.anchor());
        var dock = center.offset(full.dockKey());
        var direct = new LongOpenHashSet();
        var initial = index.set(level, anchor, base, PALETTE, direct);
        assertEquals(index.sections(level, anchor), direct);
        assertTrue(initial.size() > direct.size());
        direct.clear();
        assertFalse(index.snapshot(level).hidden(dock, PANEL));
        var delta = index.set(level, anchor, full, PALETTE, direct);
        assertTrue(index.snapshot(level).hidden(dock, PANEL));
        assertFalse(delta.contains(SectionPos.asLong(anchor)));
        assertTrue(delta.size() < initial.size());
        var expected = new LongOpenHashSet();
        var panels = new LongOpenHashSet();
        for (int i = full.dockStart(); i < full.buildSize(); i++) {
            var pos = center.offset(full.x(i), full.y(i), full.z(i));
            panels.add(SectionPos.asLong(pos));
            for (var adjacent : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1)))
                expected.add(SectionPos.asLong(adjacent));
        }
        assertEquals(expected, delta);
        assertEquals(panels, direct);
        direct.clear();
        assertTrue(index.set(level, anchor, full, PALETTE, direct).isEmpty());
        assertTrue(direct.isEmpty());
        assertEquals(expected, index.set(level, anchor, base, PALETTE, direct));
        assertTrue(direct.isEmpty());
        assertFalse(index.snapshot(level).hidden(dock, PANEL));
        assertTrue(index.snapshot(level).hidden(anchor, PANEL));
    }

    @Test
    void capturedBaseAndExpandedViewsKeepDistinctPanelVariantsAcrossDockChanges() {
        var level = new World();
        var index = new HelioliftBlockMask.Index();
        var full = HelioliftLayout.expanded();
        var base = HelioliftLayout.unified();
        var anchor = new BlockPos(-31, -16, -15);
        var center = anchor.subtract(full.anchor());
        var states = Blocks.NOTE_BLOCK.getStateDefinition().getPossibleStates();
        var variants = new HashMap<String, BlockState>();
        var palette = new HelioliftBlockMask.Palette(HOST.getBlock(), Set.of(HATCH.getBlock()), i -> {
            String key = i == full.anchorIndex() ? "anchor" : full.material(i) + full.panel(i);
            return variants.computeIfAbsent(key, ignored -> states.get(variants.size()));
        });
        index.set(level, anchor, base, palette);
        var before = index.snapshot(level);
        index.set(level, anchor, full, palette);
        var expanded = index.snapshot(level);
        index.set(level, anchor, base, palette);
        var after = index.snapshot(level);
        for (int i = 0; i < full.buildSize(); i++) {
            var pos = center.offset(full.x(i), full.y(i), full.z(i));
            var state = palette.panel().apply(i);
            assertTrue(expanded.hidden(pos, state));
            assertFalse(expanded.hidden(pos, states.getLast()));
            assertEquals(i < base.buildSize(), before.hidden(pos, state));
            assertEquals(i < base.buildSize(), after.hidden(pos, state));
        }
    }

    @Test
    void replacingALegacyHullAtTheSameAnchorLeavesSharedPanelsAlone() {
        var level = new World();
        var index = new HelioliftBlockMask.Index();
        var anchor = new BlockPos(-1, 32, -16);
        var old = HelioliftLayout.of(HelioliftLayout.Tier.O);
        var full = HelioliftLayout.expanded();
        var center = anchor.subtract(old.anchor());
        index.set(level, anchor, old, PALETTE);
        var added = new LongOpenHashSet();
        var changed = index.set(level, anchor, full, PALETTE, added);
        var extra = new LongOpenHashSet();
        for (int i = old.buildSize(); i < full.buildSize(); i++)
            extra.add(SectionPos.asLong(center.offset(full.x(i), full.y(i), full.z(i))));
        assertEquals(extra, added);
        assertFalse(changed.contains(SectionPos.asLong(anchor)));
        added.clear();
        assertEquals(changed, index.set(level, anchor, old, PALETTE, added));
        assertTrue(added.isEmpty());
    }

    @Test
    void capturedJobKeepsItsViewWhenTheWorldIsReplaced() {
        var old = new World();
        var next = new World();
        var index = new HelioliftBlockMask.Index();
        var anchor = new BlockPos.MutableBlockPos(15, -16, -15);
        var pos = anchor.immutable();
        var layout = HelioliftLayout.of(HelioliftLayout.Tier.STANDARD);
        var dirty = index.set(old, anchor, layout, PALETTE);
        anchor.move(Direction.EAST);
        var captured = CompletableFuture.supplyAsync(() -> index.snapshot(old)).join();
        assertFalse(index.snapshot(next).hidden(pos, PANEL));
        index.set(next, pos, layout, PALETTE);
        assertEquals(dirty, index.clear(old));
        assertTrue(index.clear(old).isEmpty());
        assertTrue(index.snapshot(next).hidden(pos, PANEL));
        CompletableFuture.runAsync(() -> {
            assertSame(Blocks.AIR.defaultBlockState(), captured.mesh(PANEL, 15, -16, -15));
            assertSame(WRONG_PANEL, captured.mesh(WRONG_PANEL, 15, -16, -15));
            assertSame(PANEL, index.snapshot(old).mesh(PANEL, 15, -16, -15));
        }).join();
    }

    @Test
    void foundryMasksOnlyItsSolidCellsAndSurvivesIndependentLiftReloads() throws Exception {
        var source = Path.of("src/main/resources/assets/gt_shanhai/multiblock/stellar_foundry.json");
        var grid = GTStructureBinary.parse(Files.readAllBytes(source));
        var origin = new BlockPos(44, 3, 31);
        var layout = new HelioliftBlockMask.Grid(grid, origin, symbol -> switch (symbol) {
            case 'X' -> Set.of(HOST.getBlock());
            case 'H' -> Set.of(HATCH.getBlock(), Blocks.IRON_BLOCK);
            default -> Set.of(PANEL.getBlock());
        });
        var level = new World();
        var index = new HelioliftBlockMask.Index();
        var anchor = new BlockPos(-17, -9, 31);
        var lift = anchor.offset(500, 0, 0);
        for (var rotation : net.minecraft.world.level.block.Rotation.values()) {
            var facing = rotation.rotate(Direction.NORTH);
            var dirty = index.setGrid(level, anchor, facing, layout);
            var view = index.snapshot(level);
            int count = 0;
            for (int z = 0; z < grid.depth(); z++) {
                for (int y = 0; y < grid.height(); y++) {
                    var row = grid.row(z, y);
                    for (int x = 0; x < grid.width(); x++) {
                        char symbol = row.charAt(x);
                        if (symbol == ' ' || symbol == '.') continue;
                        var pos = anchor.offset(new BlockPos(x, y, z).subtract(origin).rotate(rotation));
                        var expected = symbol == 'X' ? HOST : symbol == 'H' ? HATCH : PANEL;
                        assertTrue(dirty.contains(SectionPos.asLong(pos)));
                        assertTrue(view.mesh(expected, pos.getX(), pos.getY(), pos.getZ()).isAir());
                        assertFalse(view.hidden(pos, Blocks.DIRT.defaultBlockState()));
                        if (symbol == 'H') assertTrue(view.hidden(pos, Blocks.IRON_BLOCK.defaultBlockState()));
                        count++;
                    }
                }
            }
            assertEquals(13262, count);
            assertFalse(view.hidden(anchor.relative(facing), PANEL));
            assertFalse(view.hidden(anchor.above(45).relative(facing.getOpposite(), 13), PANEL));
            index.set(level, lift, HelioliftLayout.of(HelioliftLayout.Tier.STANDARD), PALETTE);
            assertTrue(index.snapshot(level).hidden(lift, PANEL));
            index.clear(level);
            assertFalse(index.snapshot(level).hidden(lift, PANEL));
            assertTrue(index.snapshot(level).hidden(anchor, HOST));
            assertEquals(dirty, index.removeGrid(level, anchor));
            assertFalse(index.snapshot(level).hidden(anchor, HOST));
            assertTrue(view.hidden(anchor, HOST));
        }
    }

    @Test
    void removingOneStationPreservesOtherCellsEvenInSharedSections() {
        var level = new World();
        var index = new HelioliftBlockMask.Index();
        var layout = HelioliftLayout.of(HelioliftLayout.Tier.STANDARD);
        var first = new BlockPos(0, 0, 0);
        var second = first.east();
        index.set(level, first, layout, PALETTE);
        index.set(level, second, layout, PALETTE);
        var prior = index.snapshot(level);
        assertTrue(prior.hidden(first, PANEL));
        assertTrue(prior.hidden(second, PANEL));
        index.remove(level, first);
        assertTrue(index.snapshot(level).hidden(second, PANEL));
        assertTrue(prior.hidden(first, PANEL));
        index.clear(level);
        assertFalse(index.snapshot(level).hidden(second, PANEL));
    }
}
