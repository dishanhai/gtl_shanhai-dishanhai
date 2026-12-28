package com.dishanhai.gt_shanhai.common.item.terminal;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import com.dishanhai.gt_shanhai.testutil.VanillaTestBootstrap;
import net.minecraft.commands.CommandRuntimeException;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.BitSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ShanhaiHelioliftPlannerTest {
    private static final BlockPos CENTER = new BlockPos(2_700_001, 103, -1_850_019);

    @BeforeAll static void bootstrap() {
        VanillaTestBootstrap.initialize();
    }

    @ParameterizedTest @EnumSource(HelioliftLayout.Tier.class)
    void theReportAndAePreflightChargeOnlyForTheMissingWallAndPlatform(HelioliftLayout.Tier tier) {
        var layout = HelioliftLayout.of(tier);
        var existing = new BitSet();
        existing.set(0, layout.size());
        existing.set(layout.buildSize()); // already placed controller
        var report = scan(layout, null, null);
        var order = scan(layout, existing, null);
        assertEquals(43, order.size());
        assertEquals(layout.buildSize() - layout.size(), order.size());
        assertEquals(report.size(), order.size());
        var light = switch (tier) { case STANDARD -> "amber"; case AB -> "ice"; case O -> "violet"; };
        for (int i = 0; i < order.size(); i++) {
            var entry = order.get(i);
            assertEquals(report.get(i).pos(), entry.pos());
            assertEquals(layout.size() + i, layout.findBuild(entry.pos().subtract(CENTER)));
            assertTrue(entry.requiresMaterial());
            assertFalse(entry.canDismantle());
            var expected = light.equals(layout.material(layout.size() + i)) ? Blocks.GOLD_BLOCK : Blocks.IRON_BLOCK;
            assertTrue(entry.desired().is(expected.asItem()));
            assertSame(report.get(i).desiredState(), entry.desiredState());
        }
        var lights = order.stream().filter(e -> e.desiredState().is(Blocks.GOLD_BLOCK)).toList();
        assertEquals(4, lights.size());
        assertReason(assertThrows(CommandRuntimeException.class, () -> scan(layout, existing, lights.get(0).pos())), "changed");
        existing.set(layout.size());
        var changed = assertThrows(CommandRuntimeException.class, () -> scan(layout, existing, null));
        assertReason(changed, "changed");
    }

    @ParameterizedTest @EnumSource(HelioliftLayout.Tier.class)
    void aBlockedPlatformStopsBothTheScanAndOrderWithoutClearingAnything(HelioliftLayout.Tier tier) {
        var layout = HelioliftLayout.of(tier);
        assertEquals(45, layout.walkway().size());
        var obstruction = CENTER.offset(layout.walkway().get(0));
        assertReason(assertThrows(CommandRuntimeException.class, () -> scan(layout, null, obstruction)), "walkway");
        assertReason(assertThrows(CommandRuntimeException.class, () -> scan(layout, new BitSet(), obstruction)), "walkway");
        var beam = CENTER.offset(layout.beams().get(0).path().get(0));
        assertReason(assertThrows(CommandRuntimeException.class, () -> scan(layout, new BitSet(), beam)), "path");
    }

    @ParameterizedTest @EnumSource(HelioliftLayout.Tier.class)
    void displayPrioritizesTheLocalDeckButRetainsTheMostDistantShellLayer(HelioliftLayout.Tier tier) {
        var layout = HelioliftLayout.of(tier);
        int top = layout.size() - 1;
        var center = new BlockPos(CENTER.getX(), 320 - layout.y(top), CENTER.getZ());
        var highest = center.offset(layout.x(top), layout.y(top), layout.z(top));
        var report = ShanhaiStructurePlanner.helioliftEntries(layout, center.offset(layout.controller()), null,
                (pos, reason) -> !pos.equals(highest) && layout.find(pos.subtract(center)) >= 0
                        ? Blocks.IRON_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState(),
                index -> Blocks.IRON_BLOCK.defaultBlockState(), List.of(Blocks.BARREL));
        assertEquals(layout.size(), layout.findBuild(report.get(0).pos().subtract(center)));
        var height = ShanhaiStructureBuildHeightValidator.validatePositions(
                report.stream().map(ShanhaiStructurePlan.Entry::pos).toList(), -64,
                ShanhaiStructureBuildHeightValidator.effectiveMaxBuildHeight(512));
        assertEquals(1, height.violationCount());
        assertEquals(highest, height.firstViolation());
    }

    @ParameterizedTest @EnumSource(HelioliftLayout.Tier.class)
    void installedAndAvailableHatchesRemainVisibleAndNeverCreateOrders(HelioliftLayout.Tier tier) {
        var layout = HelioliftLayout.of(tier);
        var host = CENTER.offset(layout.controller());
        for (var existing : new BitSet[]{null, new BitSet()}) {
            var report = ShanhaiStructurePlanner.helioliftEntries(layout, host, existing, (pos, reason) -> {
                int i = layout.findBuild(pos.subtract(CENTER));
                if (i < 0) return Blocks.AIR.defaultBlockState();
                return (layout.hatch(i) && layout.y(i) > 0 ? Blocks.BARREL : Blocks.IRON_BLOCK).defaultBlockState();
            }, i -> Blocks.IRON_BLOCK.defaultBlockState(), List.of(Blocks.BARREL));
            assertEquals(existing == null ? 10 : 0, report.size());
            for (var e : report) {
                assertEquals(ShanhaiStructurePlan.Kind.CHAMBER_HINT, e.kind());
                assertTrue(e.chamberCapable() && e.currentMatchesStructure());
                assertFalse(e.requiresMaterial());
                assertEquals(2, e.candidates().size());
            }
        }
    }

    @Test
    void anOrphanedPanelOrWaterInEitherBayBlocksTheReportAndAeOrder() {
        var layout = HelioliftLayout.unified();
        var host = CENTER.offset(layout.controller());
        for (var existing : new BitSet[]{null, new BitSet()}) {
            for (var obstruction : List.of(Blocks.BARREL, Blocks.WATER)) {
                var blocked = CENTER.offset(116, 14, obstruction == Blocks.WATER ? 27 : -27);
                var error = assertThrows(CommandRuntimeException.class, () ->
                        ShanhaiStructurePlanner.helioliftEntries(layout, host, existing, (pos, reason) -> {
                            if (pos.equals(blocked)) return obstruction.defaultBlockState();
                            return layout.findBuild(pos.subtract(CENTER)) >= 0
                                    ? Blocks.IRON_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState();
                        }, i -> Blocks.IRON_BLOCK.defaultBlockState(), List.of(Blocks.BARREL)));
                assertReason(error, "occupied");
                assertTrue(error.getComponent().getString().contains(blocked.toShortString()));
            }
        }
    }

    @Test
    void onlyTheExpandedPlanOrdersBayMaterialsAndBothPlansIgnoreHollowSpace() {
        var base = HelioliftLayout.unified();
        var full = HelioliftLayout.expanded();
        var host = CENTER.offset(base.controller());
        var key = CENTER.offset(full.dockKey());
        var interior = CENTER.offset(106, 16, 26);
        assertEquals(-1, full.findBuild(interior.subtract(CENTER)));
        for (var layout : List.of(base, full)) {
            var existing = new BitSet();
            existing.set(0, base.buildSize());
            existing.set(layout.buildSize());
            if (layout == full) existing.set(full.dockStart());
            var order = ShanhaiStructurePlanner.helioliftEntries(layout, host, existing, (pos, reason) -> {
                assertNotEquals(interior, pos);
                return base.findBuild(pos.subtract(CENTER)) >= 0 || layout == full && key.equals(pos)
                        ? Blocks.IRON_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState();
            }, i -> Blocks.IRON_BLOCK.defaultBlockState(), List.of(Blocks.BARREL));
            assertEquals(layout == full ? full.buildSize() - full.dockStart() - 1 : 0, order.size());
            assertTrue(order.stream().allMatch(e -> e.requiresMaterial() && !key.equals(e.pos())));
        }
    }

    private static void assertReason(CommandRuntimeException error, String reason) {
        var key = assertInstanceOf(TranslatableContents.class, error.getComponent().getContents());
        assertEquals("gt_shanhai.heliolift.command.reason." + reason, key.getKey());
    }

    // Simulate a legacy shell at distant world coordinates with two vanilla materials.
    private static List<ShanhaiStructurePlan.Entry> scan(HelioliftLayout layout, BitSet existing, BlockPos blocked) {
        var host = CENTER.offset(layout.controller());
        return ShanhaiStructurePlanner.helioliftEntries(layout, host, existing, (pos, reason) -> {
            if (pos.equals(host)) fail("the host is not a replaceable blueprint part");
            return pos.equals(blocked) || layout.find(pos.subtract(CENTER)) >= 0
                    ? Blocks.IRON_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState();
        }, index -> index >= layout.size() && List.of("amber", "ice", "violet").contains(layout.material(index))
                ? Blocks.GOLD_BLOCK.defaultBlockState() : Blocks.IRON_BLOCK.defaultBlockState(), List.of(Blocks.BARREL));
    }
}
