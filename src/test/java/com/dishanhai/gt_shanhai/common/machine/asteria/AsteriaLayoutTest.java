package com.dishanhai.gt_shanhai.common.machine.asteria;

import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.zip.GZIPInputStream;

import static org.junit.jupiter.api.Assertions.*;

class AsteriaLayoutTest {
    // Non-aligned, including negative coordinates and sections below Y=0.
    private static final BlockPos CENTER = new BlockPos(-235, 120, 175);
    private static final int[] MATERIAL_COUNTS = {
            16698, 0, 1933, 0, 64846, 0, 5688, 2023,
            1010, 233, 2155, 345, 428, 530, 1, 3155,
            0, 0, 362, 84253, 67, 3011, 5082, 1027,
            0, 16285, 54356, 46268, 0, 0, 1285, 22893
    };

    // Independent quarter turns of the south-facing schematic.
    private static BlockPos world(Direction front, int x, int y, int z) {
        return switch (front) {
            case SOUTH -> CENTER.offset(x, y, z);
            case WEST -> CENTER.offset(-z, y, x);
            case NORTH -> CENTER.offset(-x, y, -z);
            case EAST -> CENTER.offset(z, y, -x);
            default -> throw new IllegalArgumentException();
        };
    }

    @Test
    void onlyHorizontalControllersHaveARingPlane() {
        assertThrows(IllegalArgumentException.class, () -> AsteriaLayout.at(CENTER, Direction.UP));
        assertThrows(IllegalArgumentException.class, () -> AsteriaLayout.at(CENTER, Direction.DOWN));
    }

    @Test
    void diagramLooksAtTheExposedFaceFromTheDeck() {
        assertEquals(9, AsteriaLayout.PANEL_WIDTH);
        assertEquals(3, AsteriaLayout.PANEL_HEIGHT);
        for (int column = 0; column < 9; column++) {
            assertEquals(column == 0 || column == 8 ? 1 : 0, AsteriaLayout.panelOffset(column, 0));
            assertEquals(column == 1 || column == 7 ? 1 : 0, AsteriaLayout.panelOffset(column, 1));
            assertEquals(0, AsteriaLayout.panelOffset(column, 2));
        }
        assertThrows(IndexOutOfBoundsException.class, () -> AsteriaLayout.panelOffset(9, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> AsteriaLayout.panelOffset(-1, 0));
        assertThrows(IndexOutOfBoundsException.class, () -> AsteriaLayout.panelOffset(0, 3));
        assertThrows(IndexOutOfBoundsException.class, () -> AsteriaLayout.panelOffset(4, -1));
    }

    @ParameterizedTest
    @EnumSource(value = Direction.class, names = {"NORTH", "SOUTH", "EAST", "WEST"})
    void bridgeHasAnUnobstructedDeckAndRestoresAllFormerPanelArmor(Direction front) {
        var layout = new AsteriaLayout(CENTER, front);
        for (int x = -2; x <= 2; x++) {
            for (int y = -12; y <= -10; y++) {
                var armor = world(front, x, y, 125);
                assertFalse(layout.bridge(armor));
                assertEquals(19, layout.material(armor));
                var panel = world(front, x, y, 142);
                assertTrue(layout.bridge(panel));
                assertEquals(-1, layout.material(panel));
            }
        }
        for (int x = -4; x <= 4; x++) {
            for (int z = 143; z <= 150; z++) {
                assertEquals(-1, layout.material(world(front, x, -14, z)));
            }
        }
        assertTrue(layout.bridge(world(front, -23, -16, 131)));
        assertTrue(layout.bridge(world(front, 23, 8, 150)));
        assertFalse(layout.bridge(world(front, -24, 0, 142)));
        assertFalse(layout.bridge(world(front, 24, 0, 142)));
        assertFalse(layout.bridge(world(front, 0, -17, 142)));
        assertFalse(layout.bridge(world(front, 0, 9, 142)));
        assertFalse(layout.bridge(world(front, 0, 0, 130)));
        assertFalse(layout.bridge(world(front, 0, 0, 151)));
    }

    @ParameterizedTest
    @EnumSource(value = Direction.class, names = {"NORTH", "SOUTH", "EAST", "WEST"})
    void fullArchiveMatchesScanLookupAndChunkCoverageWithoutTheGtPanel(Direction front) throws IOException {
        var controller = world(front, 0, -11, 142);
        var layout = AsteriaLayout.at(controller, front);
        assertEquals(CENTER, layout.center());
        assertEquals(controller, layout.controller());
        assertEquals(-1, layout.material(CENTER));
        for (int sign : new int[]{-1, 1}) {
            assertEquals(-1, layout.material(world(front, sign * 129, 0, 0)));
            assertEquals(-1, layout.material(world(front, 0, sign * 152, 0)));
            assertEquals(-1, layout.material(world(front, 0, 0, sign * 151)));
        }

        var expected = new Long2ByteOpenHashMap(333907);
        expected.defaultReturnValue((byte) -1);
        var sections = new LongOpenHashSet();
        var chunks = new LongOpenHashSet();
        var panel = new Long2ByteOpenHashMap();
        panel.defaultReturnValue((byte) -1);
        int bridgeBlocks = 0;
        int[] counts = new int[32];
        int limits = 0;
        var resource = getClass().getResourceAsStream("/data/gt_shanhai/asteria/rings.bin.gz");
        assertNotNull(resource);
        try (resource; var input = new DataInputStream(new BufferedInputStream(new GZIPInputStream(resource)))) {
            assertEquals(0x41534231, input.readInt());
            assertEquals(333934, input.readInt());
            for (int i = 0; i < 333934; i++) {
                int x = input.readShort(), y = input.readShort(), z = input.readShort();
                int id = input.readUnsignedByte();
                assertTrue(id < counts.length);
                counts[id]++;
                assertTrue(Math.abs(x) <= 128 && Math.abs(y) <= 151 && Math.abs(z) <= 150);
                if (x == -128) limits |= 1;
                if (x == 128) limits |= 2;
                if (y == -151) limits |= 4;
                if (y == 151) limits |= 8;
                if (z == -150) limits |= 16;
                if (z == 150) limits |= 32;

                var pos = world(front, x, y, z);
                boolean bridge = Math.abs(x) <= 23 && y >= -16 && y <= 8 && z >= 131 && z <= 150;
                assertEquals(bridge, layout.bridge(pos));
                if (bridge) bridgeBlocks++;
                // Four cells project forward one block. The supports behind the rivets stay fixed.
                boolean raised = (Math.abs(x) == 3 && y == -11) || (Math.abs(x) == 4 && y == -10);
                boolean exposed = Math.abs(x) <= 4 && y >= -12 && y <= -10 && z == (raised ? 143 : 142);
                assertEquals(exposed, AsteriaLayout.isPanelCell(x, y, z));
                if (exposed) {
                    assertEquals(-1, panel.put(pos.asLong(), (byte) id));
                    assertEquals(-1, layout.material(pos));
                    continue;
                }
                assertEquals(-1, expected.put(pos.asLong(), (byte) id));
                assertEquals(id, layout.material(pos));
                sections.add(SectionPos.asLong(pos));
                chunks.add(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4));
            }
            assertEquals(-1, input.read());
        }
        assertArrayEquals(MATERIAL_COUNTS, counts);
        assertEquals(63, limits);
        assertEquals(27, panel.size());
        assertEquals(26, AsteriaLayout.PORT_COUNT);
        assertEquals(4338, bridgeBlocks);
        assertEquals(333934, AsteriaLayout.COUNT);
        assertEquals(333907, AsteriaLayout.SHELL);
        assertEquals(AsteriaLayout.SHELL, expected.size());
        var actual = new BlockPos.MutableBlockPos();
        for (int i = 0; i < AsteriaLayout.SHELL; i++) {
            int material = layout.locate(i, actual);
            assertEquals(material, expected.remove(actual.asLong()));
        }
        assertTrue(expected.isEmpty());
        for (int i = AsteriaLayout.SHELL; i < AsteriaLayout.COUNT; i++) {
            int material = layout.locate(i, actual);
            assertEquals(material, panel.remove(actual.asLong()));
            for (int ahead = 1; ahead <= 8; ahead++) {
                assertEquals(-1, layout.material(actual.relative(front, ahead)));
            }
        }
        assertTrue(panel.isEmpty());
        assertEquals(sections, layout.sections());
        assertEquals(chunks, layout.chunks());
    }
}
