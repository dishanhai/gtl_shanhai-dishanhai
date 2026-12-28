package com.dishanhai.gt_shanhai.common.machine.oreline;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UvOreStructureTest {
    private record Cell(int x, int y, int z) {}

    @Test
    void prismCollectorKeepsItsFrontPanelAndAmplifierSlots() {
        verify("prism_fragment_collector", 15, 537, 16, cell -> {
            int dx = Math.abs(cell.x() - 7), dy = Math.abs(cell.y() - 9);
            return dx <= 3 && dy <= 3 && dx + dy <= 5 && cell.z() >= 3 && cell.z() <= 7;
        });
    }

    @Test
    void cascadeProcessorKeepsItsFrontPanelAndAmplifierSlots() {
        verify("cascade_ore_processor", 12, 617, 18, cell -> {
            int dx = Math.abs(cell.x() - 7);
            boolean pump = dx <= 1 && cell.z() == 7 && cell.y() >= 4 && cell.y() <= 7;
            return pump || (dx >= 3 && dx <= 5 && cell.z() >= 4 && cell.z() <= 6 && cell.y() >= 4 && cell.y() <= 9);
        });
    }

    private static void verify(String id, int height, int expectedBlocks, int expectedUv, Predicate<Cell> renderSpace) {
        int width = 15, depth = 11;
        var data = OreLineStructure.load(id);
        assertEquals(3465, data.getInt("DataVersion"));
        var palette = data.getList("palette", Tag.TAG_COMPOUND);
        for (var entry : palette) {
            String name = ((CompoundTag) entry).getString("Name");
            assertFalse(name.contains("lamp") || name.contains("maintenance") || name.contains("muffler"), name);
        }
        var blocks = data.getList("blocks", Tag.TAG_COMPOUND);
        assertEquals(expectedBlocks, blocks.size());

        var aisles = OreLineStructure.aisles(data);
        assertEquals(depth, aisles.length);
        int filled = 0;
        for (var aisle : aisles) {
            assertEquals(height, aisle.length);
            for (var row : aisle) {
                assertEquals(width, row.length());
                for (int x = 0; x < width; x++) {
                    if (row.charAt(x) != ' ') filled++;
                }
            }
        }
        assertEquals(expectedBlocks, filled);

        var occupied = new HashSet<Cell>();
        int controllers = 0, ports = 0, amplifiers = 0, fixedUv = 0;
        for (var entry : blocks) {
            var block = (CompoundTag) entry;
            var pos = block.getList("pos", Tag.TAG_INT);
            int x = pos.getInt(0), y = pos.getInt(1), z = pos.getInt(2);
            var cell = new Cell(x, y, z);
            assertTrue(occupied.add(cell), () -> "Duplicate block at " + pos);
            assertFalse(renderSpace.test(cell), () -> "Block inside rendered core at " + pos);
            int state = block.getInt("state");
            String name = palette.getCompound(state).getString("Name");
            assertTrue(name.startsWith("gtceu:"), name);
            // The operator faces the +Z panel, which becomes the first aisle with rows from top to bottom.
            assertEquals((char) ('A' + state), aisles[depth - 1 - z][height - 1 - y].charAt(x), pos::toString);
            switch (name) {
                case "gtceu:uv_hermetic_casing" -> {
                    assertEquals(new Cell(width / 2, 1, depth - 1), cell);
                    controllers++;
                }
                case "gtceu:luv_machine_casing" -> {
                    assertEquals(depth - 1, z);
                    int offset = Math.abs(x - width / 2);
                    assertTrue(y == 1 && offset >= 1 && offset <= 3, pos::toString);
                    ports++;
                }
                case "gtceu:zpm_machine_casing" -> {
                    assertTrue((x == 0 || x == 14) && (z == 3 || z == 7) && y >= 3 && y <= 5, pos::toString);
                    amplifiers++;
                }
                case "gtceu:uv_machine_casing" -> fixedUv++;
            }
        }
        assertEquals(1, controllers);
        assertEquals(6, ports);
        assertEquals(12, amplifiers);
        assertEquals(expectedUv, fixedUv);
    }
}
