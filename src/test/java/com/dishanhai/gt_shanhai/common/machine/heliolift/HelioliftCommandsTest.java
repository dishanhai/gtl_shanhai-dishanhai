package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftConstruction.Phase;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftConstruction.Result;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.BitSet;
import java.util.HashSet;
import java.util.List;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftConstruction.BEAM_PATH;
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
        if (index == BEAM_PATH || live.get(index)) {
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
        int[] visits = {0};
        int jobs = 3;
        for (int ticks = 0; ticks < 2000 && !plan.complete(); ticks++) {
            int previous = plan.placed();
            visits[0] = 0;
            plan.batch((pos, index, write) -> {
                visits[0]++;
                if (index == BEAM_PATH) {
                    assertNotEquals(Phase.PLACE, plan.phase());
                    assertTrue((plan.phase() == Phase.SCAN ? scanned : verified).add(pos));
                } else {
                    assertEquals(CENTER.offset(layout.x(index), layout.y(index), layout.z(index)), pos);
                    if (write) {
                        assertEquals(paths, scanned);
                        if (index == layout.anchorIndex()) {
                            assertEquals(Phase.VERIFY, plan.phase());
                            assertEquals(CENTER.offset(layout.anchor()), pos);
                            assertEquals(paths, verified);
                            assertEquals(layout.size() - 1, plan.placed());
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
        assertEquals(layout.size(), live.cardinality());
        assertEquals(layout.size(), plan.placed());
        assertEquals(CENTER.offset(layout.anchor()), plan.position());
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
                return index == BEAM_PATH ? PRESENT : AVAILABLE;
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
            assertEquals(obstruction == Phase.SCAN ? 0 : layout.size() - 1, plan.placed());
            assertFalse(live.get(layout.anchorIndex()));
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
    void interruptedPlacementCanResumeWithoutRewritingAnyCompletedBlock() {
        var layout = HelioliftLayout.of(Tier.O);
        var first = new HelioliftConstruction(layout, CENTER, true);
        var live = new BitSet();
        run(first, (pos, index, write) -> write && first.placed() == 418 ? DENIED : cell(live, index, write));
        assertEquals(DENIED, first.failure());
        assertEquals(418, first.placed());
        assertEquals(418, live.cardinality());
        for (int existing : List.of(418, layout.size())) {
            var resume = new HelioliftConstruction(layout, CENTER, true);
            run(resume, (pos, index, write) -> cell(live, index, write));
            assertTrue(resume.complete());
            assertEquals(existing, resume.existing());
            assertEquals(layout.size() - existing, resume.placed());
            assertEquals(layout.size(), live.cardinality());
        }
    }

    private static BlockPos world(HelioliftLayout layout, int index) {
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
    void changingAVerifiedBlockInTheFinalPlacementCallbackKeepsTheOriginalFailure() {
        var layout = HelioliftLayout.of(Tier.STANDARD);
        var plan = new HelioliftConstruction(layout, CENTER, true);
        BlockPos first = world(layout, 0);
        run(plan, (pos, index, write) -> {
            if (index != layout.anchorIndex()) return PRESENT;
            if (!write) return AVAILABLE;
            plan.changed(first);
            assertFalse(plan.mayRestoreAnchor());
            return DENIED;
        });
        assertEquals(CHANGED, plan.failure());
        assertEquals(first, plan.position());
        assertEquals(0, plan.placed());
        assertFalse(plan.complete());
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
                int[] paths = {0}, repairs = {0};
                for (int tick = 0; tick < 500 && !plan.complete(); tick++) {
                    paths[0] = 0;
                    plan.batch((pos, index, write) -> {
                        if (index == BEAM_PATH && plan.phase() == Phase.VERIFY) paths[0]++;
                        if (index != layout.anchorIndex()) {
                            assertFalse(plan.mayRestoreAnchor());
                            return PRESENT;
                        }
                        if (plan.phase() == Phase.SCAN) {
                            assertFalse(plan.mayRestoreAnchor());
                            return missingAtScan ? AVAILABLE : PRESENT;
                        }
                        assertEquals(172, paths[0]);
                        assertTrue(plan.mayRestoreAnchor());
                        repairs[0]++;
                        return PRESENT;
                    }, 1, () -> paths[0] != 0);
                    assertNull(plan.failure());
                }
                assertTrue(plan.complete());
                assertFalse(plan.mayRestoreAnchor());
                assertEquals(build ? 1 : 0, repairs[0]);
                assertEquals(layout.size() - (missingAtScan ? 1 : 0), plan.existing());
                assertEquals(0, plan.placed());
            }
        }
    }
}
