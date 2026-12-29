package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftConstruction.Phase;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftConstruction.Result;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.testutil.VanillaTestBootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.BitSet;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftConstruction.BAY_PATH;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftConstruction.BEAM_PATH;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftConstruction.WALKWAY_PATH;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftConstruction.Result.*;
import static org.junit.jupiter.api.Assertions.*;

/** The runner consumes the same layout and site contract as the server, without creating a Minecraft level. */
class HelioliftCommandsTest {
    private static final BlockPos CENTER = new BlockPos(-211, 149, 912);

    private static void run(HelioliftConstruction plan, HelioliftConstruction.Site site) {
        for (int ticks = 0; ticks < 2000 && !plan.complete() && plan.failure() == null; ticks++) {
            plan.batch(site, 1, () -> false);
        }
        assertTrue(plan.complete() || plan.failure() != null);
    }

    private static Result cell(BitSet live, int index, boolean write) {
        if (index < 0 || live.get(index)) {
            assertFalse(write);
            return PRESENT;
        }
        if (!write) return AVAILABLE;
        live.set(index);
        return PLACED;
    }

    @ParameterizedTest
    @EnumSource(Tier.class)
    void visitsTheWholeBlueprintAndBothPathPassesBeforeActivatingTheAnchor(Tier tier) {
        var layout = HelioliftLayout.of(tier);
        var plan = new HelioliftConstruction(layout, CENTER, true);
        var live = new BitSet();
        var scanned = new HashSet<BlockPos>();
        var verified = new HashSet<BlockPos>();
        var paths = new HashSet<BlockPos>();
        layout.beams().forEach(beam -> beam.path().forEach(offset -> paths.add(CENTER.offset(offset))));
        var walkway = new HashSet<BlockPos>();
        layout.walkway().forEach(offset -> assertTrue(walkway.add(CENTER.offset(offset))));
        assertEquals(45, walkway.size());
        walkway.forEach(pos -> assertTrue(paths.add(pos)));
        int[] visits = {0};
        int jobs = 3;
        for (int ticks = 0; ticks < 2000 && !plan.complete(); ticks++) {
            int previous = plan.placed();
            visits[0] = 0;
            plan.batch((pos, index, write) -> {
                visits[0]++;
                if (index < 0) {
                    assertNotEquals(Phase.PLACE, plan.phase());
                    assertEquals(walkway.contains(pos) ? WALKWAY_PATH : BEAM_PATH, index);
                    assertTrue((plan.phase() == Phase.SCAN ? scanned : verified).add(pos));
                } else {
                    assertEquals(world(layout, index), pos);
                    if (write) {
                        assertEquals(paths, scanned);
                        if (index == layout.anchorIndex()) {
                            assertEquals(Phase.VERIFY, plan.phase());
                            assertEquals(CENTER.offset(layout.anchor()), pos);
                            assertEquals(paths, verified);
                            assertEquals(layout.buildSize(), plan.placed());
                        } else {
                            assertEquals(Phase.PLACE, plan.phase());
                        }
                    }
                }
                return cell(live, index, write);
            }, jobs, () -> false);
            assertNull(plan.failure());
            assertTrue(visits[0] > 0 && visits[0] <= HelioliftConstruction.CHECKS / jobs);
            assertTrue(plan.placed() - previous <= HelioliftConstruction.WRITES / jobs);
        }
        assertTrue(plan.complete());
        assertEquals(0, plan.existing());
        assertEquals(layout.buildSize() + 1, live.cardinality());
        assertEquals(layout.buildSize() + 1, plan.placed());
        assertEquals(CENTER.offset(layout.anchor()), plan.position());
    }

    @ParameterizedTest
    @EnumSource(Tier.class)
    void aLegacyStationNeedsOnlyThePlatformAndControllerAndRepeatingBuildIsIdempotent(Tier tier) {
        var layout = HelioliftLayout.of(tier);
        int east = switch (tier) {
            case STANDARD -> 62;
            case AB -> 75;
            case O -> 88;
        };
        assertEquals(new BlockPos(east, 0, 0), layout.controller());
        assertEquals(layout.size() + 43, layout.buildSize());
        var live = new BitSet();
        live.set(0, layout.size());
        var check = new HelioliftConstruction(layout, CENTER, false);
        run(check, (pos, index, write) -> {
            assertFalse(write);
            return cell(live, index, false);
        });
        assertEquals(layout.size(), check.existing());
        assertEquals(layout.buildSize() + 1 + layout.walkway().size()
                + layout.beams().stream().mapToInt(b -> b.path().size()).sum(), check.total());
        for (int missing : List.of(layout.buildSize() - layout.size() + 1, 0)) {
            var build = new HelioliftConstruction(layout, CENTER, true);
            run(build, (pos, index, write) -> {
                if (write) {
                    assertTrue(index >= layout.size());
                    if (index == layout.buildSize()) assertEquals(CENTER.offset(east, 0, 0), pos);
                    else assertEquals(index, layout.findBuild(pos.subtract(CENTER)));
                }
                return cell(live, index, write);
            });
            assertTrue(build.complete());
            assertEquals(layout.buildSize() + 1 - missing, build.existing());
            assertEquals(missing, build.placed());
        }
    }

    @Test
    void occupiedOrProtectedPlatformOrControllerStopsBeforeAnyShellWrite() {
        var layout = HelioliftLayout.of(Tier.STANDARD);
        for (int blocked : List.of(layout.size(), layout.buildSize())) {
            for (Result reason : List.of(OCCUPIED, DENIED, UNLOADED)) {
                var plan = new HelioliftConstruction(layout, CENTER, true);
                run(plan, (pos, index, write) -> {
                    assertFalse(write);
                    if (index == blocked) return reason;
                    return index < 0 ? PRESENT : AVAILABLE;
                });
                assertEquals(reason, plan.failure());
                assertEquals(world(layout, blocked), plan.position());
                assertEquals(0, plan.placed());
            }
        }
    }

    @Test
    void lossOfAnExistingOrNewControllerPreventsAnchorActivation() {
        var layout = HelioliftLayout.of(Tier.AB);
        for (Phase phase : List.of(Phase.PLACE, Phase.VERIFY)) {
            var plan = new HelioliftConstruction(layout, CENTER, true);
            var live = new BitSet();
            if (phase == Phase.PLACE) live.set(layout.buildSize());
            run(plan, (pos, index, write) -> {
                if (index == layout.buildSize() && plan.phase() == phase) live.clear(index);
                return cell(live, index, write);
            });
            assertEquals(CHANGED, plan.failure());
            assertEquals(world(layout, layout.buildSize()), plan.position());
            assertFalse(live.get(layout.anchorIndex()));
            assertFalse(live.get(layout.buildSize()));
        }
    }

    @Test
    void checkOnlyCountsExistingAndMissingAndHonorsTheDeadline() {
        var layout = HelioliftLayout.of(Tier.AB);
        var check = new HelioliftConstruction(layout, CENTER, false);
        var live = new BitSet();
        live.set(0, 724);
        HelioliftConstruction.Site inspect = (pos, index, write) -> {
            assertFalse(write);
            return cell(live, index, write);
        };
        check.batch(inspect, 1, () -> true);
        assertEquals(1, check.progress());
        run(check, inspect);
        assertTrue(check.complete());
        assertEquals(724, check.existing());
        assertEquals(0, check.placed());
        assertEquals(Phase.SCAN, check.phase());
    }

    @Test
    void evenTheLastPreflightFailureLeavesTheSiteUntouched() {
        var layout = HelioliftLayout.of(Tier.STANDARD);
        for (Result reason : List.of(BOUNDS, UNLOADED, OCCUPIED, DENIED)) {
            var plan = new HelioliftConstruction(layout, CENTER, true);
            run(plan, (pos, index, write) -> {
                assertFalse(write);
                if (index == layout.anchorIndex()) return reason;
                return index < 0 ? PRESENT : AVAILABLE;
            });
            assertEquals(reason, plan.failure());
            assertEquals(0, plan.placed());
            assertEquals(CENTER.offset(layout.anchor()), plan.position());
            assertFalse(plan.complete());
            plan.batch((pos, index, write) -> fail("failed job resumed"), 1, () -> false);
        }
    }

    @Test
    void obstructionDuringEitherPathPassNeverEnablesTheAnchor() {
        var layout = HelioliftLayout.of(Tier.STANDARD);
        var blocked = CENTER.offset(layout.beams().get(0).path().get(0));
        for (Phase obstruction : List.of(Phase.SCAN, Phase.VERIFY)) {
            var plan = new HelioliftConstruction(layout, CENTER, true);
            var live = new BitSet();
            run(plan, (pos, index, write) -> {
                if (pos.equals(blocked) && plan.phase() == obstruction) return PATH;
                return cell(live, index, write);
            });
            assertEquals(PATH, plan.failure());
            assertEquals(blocked, plan.position());
            assertEquals(obstruction == Phase.SCAN ? 0 : layout.buildSize(), plan.placed());
            assertFalse(live.get(layout.anchorIndex()));
        }
    }

    @Test
    void reservedBaysAreReadOnlyAndNeverCountedAsMissingMaterials() {
        var base = HelioliftLayout.unified();
        var full = HelioliftLayout.expanded();
        var plan = new HelioliftConstruction(base, CENTER, true);
        var expected = new HashSet<BlockPos>();
        for (int i = full.dockStart(); i < full.buildSize(); i++) expected.add(world(full, i));
        var scanned = new HashSet<BlockPos>();
        var verified = new HashSet<BlockPos>();
        run(plan, (pos, index, write) -> {
            assertFalse(write);
            if (expected.contains(pos)) {
                assertEquals(BAY_PATH, index);
                assertNotEquals(Phase.PLACE, plan.phase());
                assertTrue((plan.phase() == Phase.SCAN ? scanned : verified).add(pos));
            }
            return PRESENT;
        });
        assertTrue(plan.complete());
        assertEquals(expected.size(), scanned.size());
        assertEquals(expected.size(), verified.size());
        assertEquals(expected, scanned);
        assertEquals(expected, verified);
        assertEquals(base.buildSize() + 1, plan.blocks());
        assertEquals(plan.blocks(), plan.installed().cardinality());
        assertEquals(plan.blocks(), plan.existing());
        assertEquals(0, plan.placed());
    }

    @Test
    void anExpansionKeyAllowsOnlyMissingBayPartsToBeBuilt() {
        var full = HelioliftLayout.expanded();
        var plan = new HelioliftConstruction(full, CENTER, true);
        var live = new BitSet();
        live.set(0, full.dockStart() + 1);
        live.set(full.buildSize());
        int port = full.findBuild(new BlockPos(116, 14, -27));
        assertTrue(full.hatch(port));
        live.set(port);
        run(plan, (pos, index, write) -> {
            assertNotEquals(BAY_PATH, index);
            if (write) assertTrue(index > full.dockStart() && index < full.buildSize() && index != port);
            return cell(live, index, write);
        });
        assertTrue(plan.complete());
        assertEquals(full.buildSize() - full.dockStart() - 2, plan.placed());
        assertEquals(plan.blocks(), live.cardinality());
    }

    @Test
    void orphanedBayOrFluidStopsAtTheExactCellBeforeWritesOrAnchorActivation() {
        VanillaTestBootstrap.initialize();
        var base = HelioliftLayout.unified();
        var full = HelioliftLayout.expanded();
        var blocked = world(full, full.buildSize() - 1);
        for (var phase : List.of(Phase.SCAN, Phase.VERIFY)) {
            for (boolean build : List.of(false, true)) {
                if (!build && phase == Phase.VERIFY) continue;
                var plan = new HelioliftConstruction(base, CENTER, build);
                run(plan, (pos, index, write) -> {
                    assertFalse(write);
                    if (pos.equals(blocked) && plan.phase() == phase) {
                        assertEquals(BAY_PATH, index);
                        var block = phase == Phase.SCAN ? Blocks.WATER : Blocks.BARREL;
                        return HelioliftCommands.clearance(index, block.defaultBlockState(), false);
                    }
                    return index == base.anchorIndex() ? AVAILABLE : PRESENT;
                });
                assertEquals(OCCUPIED, plan.failure());
                assertEquals(blocked, plan.position());
                assertEquals(0, plan.placed());
                assertFalse(plan.complete());
            }
        }
    }

    @Test
    void anchorCallbackCannotLeaveAnObstructionInEitherReservedBay() {
        var base = HelioliftLayout.unified();
        for (int z : List.of(-27, 27)) {
            var blocked = CENTER.offset(116, 14, z);
            var plan = new HelioliftConstruction(base, CENTER, true);
            run(plan, (pos, index, write) -> {
                if (index != base.anchorIndex()) return PRESENT;
                if (!write) return AVAILABLE;
                return plan.recheckClearance((p, i, writable) -> {
                    assertFalse(writable);
                    return p.equals(blocked) ? OCCUPIED : PRESENT;
                });
            });
            assertEquals(OCCUPIED, plan.failure());
            assertEquals(blocked, plan.position());
            assertEquals(0, plan.placed());
        }
    }

    @Test
    void allClearancesRequirePureAirWithNoLiveOrPendingEntity() {
        VanillaTestBootstrap.initialize();
        for (int path : List.of(BEAM_PATH, WALKWAY_PATH, BAY_PATH)) {
            var blocked = path == BEAM_PATH ? PATH : path == WALKWAY_PATH ? WALKWAY : OCCUPIED;
            for (var air : List.of(Blocks.AIR, Blocks.CAVE_AIR, Blocks.VOID_AIR)) {
                assertEquals(PRESENT, HelioliftCommands.clearance(path, air.defaultBlockState(), true));
                assertEquals(blocked, HelioliftCommands.clearance(path, air.defaultBlockState(), false));
            }
            for (var block : List.of(Blocks.WATER, Blocks.STONE, Blocks.TALL_GRASS)) {
                assertEquals(blocked, HelioliftCommands.clearance(path, block.defaultBlockState(), true));
            }
        }
    }

    @Test
    void aBlockedUpperWalkwayStopsTheScanOrFinalActivationWithoutClearingAnything() {
        var layout = HelioliftLayout.of(Tier.STANDARD);
        var upper = layout.walkway().stream().max(Comparator.comparingInt(BlockPos::getY)).orElseThrow();
        assertTrue(upper.getY() > layout.controller().getY());
        var blocked = CENTER.offset(upper);
        for (Phase obstruction : List.of(Phase.SCAN, Phase.VERIFY)) {
            var plan = new HelioliftConstruction(layout, CENTER, true);
            var live = new BitSet();
            run(plan, (pos, index, write) -> {
                if (pos.equals(blocked)) {
                    assertEquals(WALKWAY_PATH, index);
                    assertFalse(write);
                    if (plan.phase() == obstruction) return WALKWAY;
                }
                return cell(live, index, write);
            });
            assertEquals(WALKWAY, plan.failure());
            assertEquals(blocked, plan.position());
            assertEquals(obstruction == Phase.SCAN ? 0 : layout.buildSize(), plan.placed());
            assertFalse(live.get(layout.anchorIndex()));
        }
    }

    @Test
    void anAnchorListenerBlockingTheWalkwayOrBeamInvalidatesTheFinalPlacement() {
        var layout = HelioliftLayout.of(Tier.STANDARD);
        for (var obstruction : List.of(WALKWAY, PATH)) {
            var plan = new HelioliftConstruction(layout, CENTER, true);
            var blocked = CENTER.offset(obstruction == WALKWAY ? layout.walkway().get(0)
                    : layout.beams().get(0).path().get(0));
            run(plan, (pos, index, write) -> {
                if (index != layout.anchorIndex()) return PRESENT;
                if (!write) return AVAILABLE;
                return plan.recheckClearance((checkPos, checkIndex, writable) -> {
                    assertFalse(writable);
                    assertTrue(checkIndex < 0);
                    return checkPos.equals(blocked) ? obstruction : PRESENT;
                });
            });
            assertEquals(obstruction, plan.failure());
            assertEquals(blocked, plan.position());
            assertEquals(0, plan.placed());
        }
    }

    @Test
    void removingAnExistingBlockOrBreakingANewBlockStopsWithoutRecreatingIt() {
        var layout = HelioliftLayout.of(Tier.STANDARD);
        for (Phase change : List.of(Phase.PLACE, Phase.VERIFY)) {
            var plan = new HelioliftConstruction(layout, CENTER, true);
            var live = new BitSet();
            if (change == Phase.PLACE) live.set(0);
            run(plan, (pos, index, write) -> {
                if (index == 0 && plan.phase() == change) live.clear(index);
                return cell(live, index, write);
            });
            assertEquals(CHANGED, plan.failure());
            assertFalse(live.get(0));
            assertFalse(live.get(layout.anchorIndex()));
        }
    }

    @Test
    void aPastedLensIsReservedForInPlaceActivationEvenWhenItsEntityNeedsRepair() {
        var layout = HelioliftLayout.of(Tier.STANDARD);
        for (var finalState : List.of(AVAILABLE, PRESENT, PLACED)) {
            var plan = new HelioliftConstruction(layout, CENTER, true);
            while (plan.phase() == Phase.SCAN && plan.failure() == null) {
                plan.batch((pos, index, write) -> {
                    assertEquals(Phase.SCAN, plan.phase(), "no writes before the terminal receives the scan");
                    return index == layout.anchorIndex() ? PENDING_ANCHOR : PRESENT;
                }, 1, () -> false);
            }
            assertEquals(Phase.PLACE, plan.phase());
            var installed = plan.installed();
            assertEquals(layout.buildSize() + 1, installed.cardinality());
            assertEquals(layout.buildSize(), plan.existing()); // check still reports the incomplete anchor
            installed.clear(); // a terminal must not be able to alter the no-rebuild mask
            run(plan, (pos, index, write) -> {
                assertFalse(write);
                if (index != layout.anchorIndex()) return PRESENT;
                assertTrue(plan.mayRestoreAnchor());
                assertTrue(plan.mayPromoteAnchor());
                return finalState;
            });
            assertEquals(finalState == AVAILABLE ? CHANGED : null, plan.failure());
            assertEquals(finalState != AVAILABLE, plan.complete());
            assertEquals(finalState == PLACED ? 1 : 0, plan.placed());
        }
    }

    @Test
    void interruptedPlacementCanResumeWithoutRewritingAnyCompletedBlock() {
        var layout = HelioliftLayout.of(Tier.O);
        var first = new HelioliftConstruction(layout, CENTER, true);
        var live = new BitSet();
        run(first, (pos, index, write) -> write && first.placed() == 418 ? DENIED : cell(live, index, write));
        assertEquals(DENIED, first.failure());
        assertEquals(418, first.placed());
        assertEquals(418, live.cardinality());
        for (int existing : List.of(418, layout.buildSize() + 1)) {
            var resume = new HelioliftConstruction(layout, CENTER, true);
            run(resume, (pos, index, write) -> cell(live, index, write));
            assertTrue(resume.complete());
            assertEquals(existing, resume.existing());
            assertEquals(layout.buildSize() + 1 - existing, resume.placed());
            assertEquals(layout.buildSize() + 1, live.cardinality());
        }
    }

    private static BlockPos world(HelioliftLayout layout, int index) {
        if (index == layout.buildSize()) return CENTER.offset(layout.controller());
        return CENTER.offset(layout.x(index), layout.y(index), layout.z(index));
    }

    @ParameterizedTest
    @EnumSource(Tier.class)
    void changesBehindTheVerificationCursorStopAtTheFirstAffectedPosition(Tier tier) {
        var layout = HelioliftLayout.of(tier);
        var plan = new HelioliftConstruction(layout, CENTER, true);
        int afterAnchor = layout.anchorIndex() + 1;
        for (int t = 0; t < 500 && (plan.phase() != Phase.VERIFY || plan.progress() < afterAnchor); t++) {
            plan.batch((pos, i, write) -> PRESENT, 1,
                    () -> plan.phase() == Phase.VERIFY && plan.progress() == afterAnchor);
        }
        assertEquals(Phase.VERIFY, plan.phase());
        assertEquals(afterAnchor, plan.progress());
        var affected = world(layout, afterAnchor);
        plan.changed(world(layout, afterAnchor + 1)); // still ahead of cursor
        plan.changed(CENTER.offset(layout.anchor()));
        plan.changed(affected.offset(256, 0, 0));
        plan.changed(CENTER.offset(layout.beams().get(0).path().get(0)));
        plan.unloaded(ChunkPos.asLong(affected.offset(1024, 0, 0)));
        assertNull(plan.failure());
        plan.changed(affected);
        plan.unloaded(ChunkPos.asLong(affected));
        plan.changed(world(layout, 0));
        plan.batch((pos, i, write) -> fail("invalidated job resumed"), 1, () -> false);
        assertEquals(CHANGED, plan.failure());
        assertEquals(affected, plan.position());
        assertFalse(plan.complete());
    }

    @Test
    void removingAnAlreadyVerifiedGtHatchWithoutAPartNotificationPreventsSuccess() {
        for (var layout : List.of(HelioliftLayout.unified(), HelioliftLayout.expanded())) {
            int hatch = layout.size();
            assertTrue(layout.hatch(hatch));
            for (boolean existingAnchor : List.of(true, false)) {
                var plan = new HelioliftConstruction(layout, CENTER, true);
                var live = new BitSet();
                live.set(0, plan.blocks());
                live.set(layout.anchorIndex(), existingAnchor);
                HelioliftConstruction.Site site = (pos, index, write) -> cell(live, index, write);
                for (int tick = 0; tick < 500 && (plan.phase() != Phase.VERIFY || plan.progress() <= hatch); tick++) {
                    plan.batch(site, 1, () -> false);
                }
                assertEquals(Phase.VERIFY, plan.phase());
                assertTrue(plan.progress() > hatch);
                live.clear(hatch); // GT removals do not call HelioliftPart.onRemove.
                run(plan, site);
                assertEquals(CHANGED, plan.failure());
                assertEquals(world(layout, hatch), plan.position());
                assertFalse(plan.complete());
                assertFalse(live.get(hatch));
                assertEquals(existingAnchor, live.get(layout.anchorIndex()));
                assertEquals(0, plan.placed());
            }
        }
    }

    @Test
    void anchorListenerCannotRemoveAServiceBayHatchAfterTheFinalCheck() {
        var layout = HelioliftLayout.expanded();
        int hatch = layout.findBuild(new BlockPos(116, 14, -27));
        assertTrue(layout.hatch(hatch));
        var plan = new HelioliftConstruction(layout, CENTER, true);
        run(plan, (pos, index, write) -> {
            if (index != layout.anchorIndex()) return PRESENT;
            if (!write) return AVAILABLE;
            return plan.recheckClearance((checkPos, checkIndex, writable) -> {
                assertFalse(writable);
                return checkIndex == hatch ? AVAILABLE : PRESENT;
            });
        });
        assertEquals(CHANGED, plan.failure());
        assertEquals(world(layout, hatch), plan.position());
        assertFalse(plan.complete());
        assertEquals(0, plan.placed());
    }

    @Test
    void changingAVerifiedBlockInTheFinalPlacementCallbackKeepsTheOriginalFailure() {
        var layout = HelioliftLayout.of(Tier.STANDARD);
        for (BlockPos changed : List.of(world(layout, 0), world(layout, layout.size()), world(layout, layout.buildSize()))) {
            var plan = new HelioliftConstruction(layout, CENTER, true);
            run(plan, (pos, index, write) -> {
                if (index != layout.anchorIndex()) return PRESENT;
                if (!write) return AVAILABLE;
                plan.changed(changed);
                assertFalse(plan.mayRestoreAnchor());
                return DENIED;
            });
            assertEquals(CHANGED, plan.failure());
            assertEquals(changed, plan.position());
            assertEquals(0, plan.placed());
            assertFalse(plan.complete());
        }
    }

    @Test
    void unloadingAnEarlierTargetChunkDuringAnchorActivationPreventsSuccess() {
        var layout = HelioliftLayout.of(Tier.STANDARD);
        var plan = new HelioliftConstruction(layout, CENTER, true);
        BlockPos first = world(layout, 0);
        run(plan, (pos, index, write) -> {
            if (index != layout.anchorIndex()) return PRESENT;
            if (!write) return AVAILABLE;
            plan.unloaded(ChunkPos.asLong(first));
            plan.changed(world(layout, 1));
            return CHANGED;
        });
        assertEquals(UNLOADED, plan.failure());
        assertEquals(first, plan.position());
        assertEquals(0, plan.placed());
        assertFalse(plan.complete());
    }

    @Test
    void onlyTheFinalUninterruptedBeamBatchMayRestoreAnEntityWithoutPlacingABlock() {
        var layout = HelioliftLayout.of(Tier.O);
        for (boolean build : List.of(false, true)) {
            for (boolean missingAtScan : List.of(false, true)) {
                var plan = new HelioliftConstruction(layout, CENTER, build);
                int[] paths = {0}, walkway = {0}, repairs = {0};
                boolean[] controller = {false};
                for (int tick = 0; tick < 500 && !plan.complete(); tick++) {
                    paths[0] = 0;
                    walkway[0] = 0;
                    controller[0] = false;
                    plan.batch((pos, index, write) -> {
                        if (index == layout.buildSize() && plan.phase() == Phase.VERIFY) controller[0] = true;
                        if (index == BEAM_PATH && plan.phase() == Phase.VERIFY) paths[0]++;
                        if (index == WALKWAY_PATH && plan.phase() == Phase.VERIFY) walkway[0]++;
                        if (index != layout.anchorIndex()) {
                            assertFalse(plan.mayRestoreAnchor());
                            return PRESENT;
                        }
                        if (plan.phase() == Phase.SCAN) {
                            assertFalse(plan.mayRestoreAnchor());
                            return missingAtScan ? AVAILABLE : PRESENT;
                        }
                        assertTrue(controller[0]);
                        assertEquals(172, paths[0]);
                        assertEquals(layout.walkway().size(), walkway[0]);
                        assertTrue(plan.mayRestoreAnchor());
                        repairs[0]++;
                        return PRESENT;
                    }, 1, () -> controller[0] || paths[0] != 0);
                    assertNull(plan.failure());
                }
                assertTrue(plan.complete());
                assertFalse(plan.mayRestoreAnchor());
                assertEquals(build ? 1 : 0, repairs[0]);
                assertEquals(layout.buildSize() + 1 - (missingAtScan ? 1 : 0), plan.existing());
                assertEquals(0, plan.placed());
            }
        }
    }
}
