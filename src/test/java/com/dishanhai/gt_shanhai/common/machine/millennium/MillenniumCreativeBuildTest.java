package com.dishanhai.gt_shanhai.common.machine.millennium;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumCreativeBuild.CellResult.*;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumCreativeBuildTest {
    @Test
    void allPathsVisitOnlyRequiredLayersAndDoNotResetBudgetsAtSeams() {
        for (int from = 1; from < 6; from++) {
            for (int target = from + 1; target <= 6; target++) {
                var cells = IntStream.rangeClosed(from + 1, target)
                        .mapToObj(MillenniumStructure::additions).flatMap(List::stream).toList();
                var plan = new MillenniumCreativeBuild.Plan(from, target);
                assertEquals(cells.size(), plan.progress().total());
                var it = cells.iterator();
                while (!plan.complete()) {
                    int previous = plan.progress().accepted();
                    assertEquals("", plan.batch(cell -> {
                        assertSame(it.next(), cell);
                        return PLACED;
                    }));
                    assertEquals(Math.min(cells.size(), previous + 192), plan.progress().accepted());
                }
                assertFalse(it.hasNext());
                assertEquals(cells.size(), plan.receipt("built").accepted());
                assertEquals(target, plan.progress().stage());
            }
        }
    }

    @Test
    void onlySuccessfulPlacementsCountOnTheReceipt() {
        for (int existing : List.of(0, 26_112, 87_260)) {
            var plan = new MillenniumCreativeBuild.Plan(1, 6);
            int[] visited = {0};
            int batches = 0;
            while (!plan.complete()) {
                int before = visited[0], placed = plan.receipt("blocked").accepted();
                assertEquals("", plan.batch(cell -> visited[0]++ < existing ? EXISTING : PLACED));
                assertTrue(visited[0] > before && visited[0] - before <= 1536);
                assertTrue(plan.receipt("blocked").accepted() - placed <= 192);
                assertEquals(visited[0], plan.progress().accepted());
                assertEquals(87_260, plan.progress().total());
                batches++;
            }
            assertEquals(87_260 - existing, plan.receipt("built").accepted());
            assertEquals(existing == 0 ? 455 : existing == 26_112 ? 336 : 57, batches);
        }
    }

    @Test
    void obstructionAndUnloadedStopBeforeTheOffendingCell() {
        for (var failure : List.of(BLOCKED, UNLOADED)) {
            var plan = new MillenniumCreativeBuild.Plan(2, 4);
            int[] visited = {0};
            assertEquals(failure == BLOCKED ? "blocked" : "unloaded",
                    plan.batch(cell -> switch (visited[0]++) {
                        case 0 -> PLACED;
                        case 1 -> EXISTING;
                        default -> failure;
                    }));
            assertEquals(3, visited[0]);
            assertEquals(2, plan.progress().accepted());
            assertEquals(1, plan.receipt("blocked").accepted());
            assertFalse(plan.complete());
        }
    }
}
