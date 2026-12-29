package com.dishanhai.gt_shanhai.common.machine.starfall;

import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearLayout.*;
import static org.junit.jupiter.api.Assertions.*;

class StarfallSpearLayoutTest {
    private static Map<BlockPos, Character> cells() {
        var cells = new HashMap<BlockPos, Character>();
        StarfallSpearLayout.forEach((x, y, z, role) -> {
            var p = new BlockPos(x, y, z);
            assertNull(cells.put(p, role), () -> "two blocks at " + p);
        });
        return cells;
    }

    @Test
    void loadedFootprintTracksTheBeamAndGateAcrossAllHorizontalRotations() {
        for (var origin : List.of(new BlockPos(3000, 235, 3000), new BlockPos(-1, 20, -16),
                new BlockPos(-1024, 2, 15))) {
            for (var front : Direction.Plane.HORIZONTAL) {
                var need = new HashSet<Long>();
                Visitor visit = (x, y, z, role) -> need.add(new ChunkPos(origin.relative(front.getClockWise(), x)
                        .relative(front, -z)).toLong());
                StarfallSpearLayout.forEach(visit);
                long beam = new ChunkPos(origin.relative(front.getClockWise(), 180).relative(front, -32)).toLong();
                assertFalse(need.contains(beam));
                StarfallSpearLayout.forEachClear(visit);
                assertTrue(need.contains(beam));
                long[] chunks = StarfallSpearStructure.requiredChunks(origin, front);
                assertEquals(need.size(), chunks.length);
                for (long packed : chunks) assertTrue(need.remove(packed));
                assertTrue(need.isEmpty());
            }
        }
    }

    @Test
    void tightBoundsAndBillOfMaterialsIncludeExactlyOneController() {
        var cells = cells();
        assertEquals(32_293, cells.size());
        assertEquals('~', cells.get(BlockPos.ZERO));
        var expected = Map.of('C', 19_512, 'R', 8_583, 'E', 1_404, 'O', 2_793, '~', 1);
        expected.forEach((role, quantity) -> {
            assertEquals(quantity.intValue(), Collections.frequency(cells.values(), role));
            assertEquals(quantity.intValue(), count(role));
        });
        assertEquals(new BlockPos(350, 97, 97), new BlockPos(WIDTH, HEIGHT, DEPTH));
        assertEquals(new BlockPos(125, 23, 16), new BlockPos(CONTROL_X, CONTROL_Y, CONTROL_Z));
        assertEquals(new BlockPos(125, 48, 48), new BlockPos(CONTROL_X, CONTROL_Y + CENTER_Y, CONTROL_Z + CENTER_Z));
        for (var axis : Direction.Axis.values()) {
            var range = cells.keySet().stream().mapToInt(p -> p.get(axis)).summaryStatistics();
            assertEquals(-axis.choose(CONTROL_X, CONTROL_Y, CONTROL_Z), range.getMin());
            assertEquals(axis.choose(WIDTH, HEIGHT, DEPTH), range.getMax() - range.getMin() + 1);
        }
    }

    @Test
    void stageDeltasCoverEveryPositionOnceAndKeepEachComponentConnected() {
        var stages = new HashMap<String, Integer>();
        stages.put("stator", 1);
        for (int i = 0; i < 7; i++) {
            stages.put("obelisk_core_" + i, 2);
            stages.put("obelisk_hull_" + i, 2);
        }
        for (var name : List.of("barrel_top", "barrel_bottom")) stages.put(name, 3);
        for (var name : List.of("focus_0", "focus_1", "gate")) stages.put(name, 4);
        var parts = new HashMap<String, Map<BlockPos, Character>>();
        var assembled = new HashMap<BlockPos, Character>();
        var added = new HashMap<Integer, Integer>();
        StarfallSpearLayout.forEachPart((x, y, z, role, stage, part) -> {
            assertEquals(stages.get(part), stage, part);
            var pos = new BlockPos(x, y, z);
            assertNull(assembled.put(pos, role));
            parts.computeIfAbsent(part, ignored -> new HashMap<>()).put(pos, role);
            added.merge(stage, 1, Integer::sum);
        });
        assertEquals(cells(), assembled);
        assertEquals(Map.of(1, 12_761, 2, 3_227, 3, 14_853, 4, 1_452), added);
        assertEquals(stages.keySet(), parts.keySet());
        assertEquals('~', parts.get("stator").get(BlockPos.ZERO));
        parts.forEach((name, section) -> {
            String allowed = name.equals("stator") ? "CR~" : name.startsWith("obelisk_hull_") ? "O"
                    : name.startsWith("obelisk_core_") ? "E" : name.startsWith("barrel_") ? "CE"
                    : name.equals("gate") ? "RE" : "R";
            assertEquals(List.of(section.size()), groups(section, allowed), name);
        });
        assertEquals(20, groups(assembled, "CREO~").size());
    }

    @Test
    void hollowPlateWallsAndAnnularRimsStayDistinctFromTheirCavities() {
        var cells = cells();
        var center = new BlockPos(0, 25, 32);
        for (int y : new int[]{18, -17}) {
            assertEquals('C', cells.get(center.offset(63, y, -4)));
            assertEquals('C', cells.get(center.offset(63, y, 4)));
            assertFalse(cells.containsKey(center.offset(63, y, 0)));
        }
        assertTrue(cells.containsKey(center.offset(4, 15, 38)));
        assertFalse(cells.containsKey(center.offset(4, 15, 36)));
        assertTrue(cells.containsKey(center.offset(0, 15, 36)));
        for (int x : new int[]{122, 142, 220}) {
            assertTrue(cells.keySet().stream().anyMatch(p -> p.getX() == x && cells.get(p) == 'R'));
        }
    }

    @Test
    void beamPathAndControllerAccessRemainClear() {
        var cells = cells();
        var requiredAir = new HashSet<BlockPos>();
        StarfallSpearLayout.forEachClear((x, y, z, role) -> {
            assertEquals(' ', role);
            assertTrue(clear(x, y, z));
            assertTrue(requiredAir.add(new BlockPos(x, y, z)));
        });
        assertEquals(15_850, requiredAir.size());
        assertTrue(Collections.disjoint(cells.keySet(), requiredAir));
        for (int x = 0; x <= 224; x++) assertTrue(requiredAir.contains(new BlockPos(x, 25, 32)));
        for (int x = -1; x <= 1; x++)
            for (int y = -1; y <= 2; y++)
                for (int z = -3; z <= -1; z++) assertTrue(requiredAir.contains(new BlockPos(x, y, z)));
        assertEquals('C', cells.get(new BlockPos(0, -2, -2)));
        assertFalse(cells.containsKey(new BlockPos(0, -2, -3)));
        assertFalse(clear(0, -2, -3));
        assertFalse(clear(-125, -23, -16));
        assertFalse(clear(225, 25, 32));
        for (var axis : AXES) {
            double at = (axis.primary() ? 16.7 : 13.2) * SCALE;
            assertTrue(clear((int) Math.round(axis.x() * at), (int) Math.round(axis.y() * at) + CENTER_Y,
                    (int) Math.round(axis.z() * at) + CENTER_Z));
        }
    }

    @Test
    void gtRightUpBackKeepsTheControllerAndOffAxisAnchorsInAllFourFacings() {
        for (var front : Direction.Plane.HORIZONTAL) {
            var right = RelativeDirection.RIGHT.getActualFacing(front);
            var up = RelativeDirection.UP.getActualFacing(front);
            var back = RelativeDirection.BACK.getActualFacing(front);
            var placed = new HashMap<BlockPos, Character>();
            StarfallSpearLayout.forEach((x, y, z, role) -> {
                var pos = BlockPos.ZERO.relative(right, x).relative(up, y).relative(back, z);
                assertNull(placed.put(pos, role));
                var north = switch (front) {
                    case NORTH -> pos;
                    case EAST -> new BlockPos(pos.getZ(), pos.getY(), -pos.getX());
                    case SOUTH -> new BlockPos(-pos.getX(), pos.getY(), -pos.getZ());
                    case WEST -> new BlockPos(-pos.getZ(), pos.getY(), pos.getX());
                    default -> throw new AssertionError(front);
                };
                assertEquals(new BlockPos(x, y, z), north);
            });
            assertEquals('~', placed.get(BlockPos.ZERO));
            assertEquals('O', placed.get(BlockPos.ZERO.relative(right, -125).above(25).relative(back, 32)));
            assertEquals('E', placed.get(BlockPos.ZERO.relative(right, 224).above(29).relative(back, 48)));
            assertEquals('C', placed.get(BlockPos.ZERO.below(2).relative(front, 2)));
        }
    }

    private static List<Integer> groups(Map<BlockPos, Character> cells, String roles) {
        var remaining = new HashSet<BlockPos>();
        cells.forEach((p, role) -> {
            if (roles.indexOf(role) >= 0) remaining.add(p);
        });
        var groups = new ArrayList<Integer>();
        var queue = new ArrayDeque<BlockPos>();
        while (!remaining.isEmpty()) {
            int start = remaining.size();
            var first = remaining.iterator().next();
            remaining.remove(first);
            queue.add(first);
            while (!queue.isEmpty()) {
                var p = queue.remove();
                for (var dir : Direction.values()) {
                    var adjacent = p.relative(dir);
                    if (remaining.remove(adjacent)) queue.add(adjacent);
                }
            }
            groups.add(start - remaining.size());
        }
        groups.sort(Collections.reverseOrder());
        return groups;
    }
}
