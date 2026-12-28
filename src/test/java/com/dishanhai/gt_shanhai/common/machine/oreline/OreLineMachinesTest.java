package com.dishanhai.gt_shanhai.common.machine.oreline;

import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OreLineMachinesTest {
    @Test
    void builderExportsKeepOneFrontControllerAndAccessiblePorts() {
        verify("gantry_fragment_collector", 12, 451);
        verify("compact_ore_processor", 8, 497);
    }

    private static void verify(String id, int height, int expected) {
        var data = OreLineStructure.load(id);
        assertEquals(3465, data.getInt("DataVersion"));
        var palette = data.getList("palette", Tag.TAG_COMPOUND);
        var planes = OreLineStructure.aisles(data);
        assertEquals(9, planes.length);
        int controllers = 0, ports = 0, count = 0;
        for (int z = 0; z < planes.length; z++) {
            assertEquals(height, planes[z].length);
            for (int row = 0; row < height; row++) {
                assertEquals(13, planes[z][row].length());
                for (int x = 0; x < 13; x++) {
                    char symbol = planes[z][row].charAt(x);
                    if (symbol == ' ') continue;
                    count++;
                    String block = palette.getCompound(symbol - 'A').getString("Name");
                    assertTrue(block.startsWith("gtceu:"), block);
                    if (block.equals("gtceu:hv_machine_casing")) {
                        assertEquals(0, z);
                        assertEquals(6, x);
                        assertEquals(height - 2, row);
                        controllers++;
                    }
                    if (block.equals("gtceu:clean_machine_casing")) {
                        assertTrue(z == 0 || z == 8);
                        assertTrue(row >= height - 2 && x >= 4 && x <= 8);
                        ports++;
                    }
                }
            }
        }
        assertEquals(1, controllers);
        assertEquals(19, ports);
        assertEquals(expected, count);
        assertEquals(expected, data.getList("blocks", Tag.TAG_COMPOUND).size());
    }

    @Test
    void parallelIsBoundedByPowerAndByMachine() {
        assertEquals(4, OreLineMachines.affordableParallel(8, 512, 4));
        assertEquals(16, OreLineMachines.affordableParallel(30, 512, 16));
        assertEquals(4, OreLineMachines.affordableParallel(30, 128, 16));
        assertEquals(1, OreLineMachines.affordableParallel(512, 512, 4));
        assertEquals(0, OreLineMachines.affordableParallel(513, 512, 4));
        assertEquals(0, OreLineMachines.affordableParallel(134217728, 512, 4));
        assertEquals(0, OreLineMachines.affordableParallel(8, 0, 4));
        assertEquals(0, OreLineMachines.affordableParallel(0, 512, 4));
        assertEquals(0, OreLineMachines.affordableParallel(-1, 512, 4));
    }
}
