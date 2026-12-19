package com.dishanhai.gt_shanhai.common.machine.asteria;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

/** R5 rings and fixed V3 bridge. GT owns the exposed service panel, including the controller. */
public record AsteriaLayout(BlockPos center, Direction front) {
    static final int COUNT = 333934;
    private static final int WIDTH = 257, HEIGHT = 303, DEPTH = 301;
    private static final int PANEL_DROP = 11, PANEL_Z = 142;
    public static final int PANEL_WIDTH = 9, PANEL_HEIGHT = 3;
    static final int PLATING = 19;
    public static final int PORT_COUNT = PANEL_WIDTH * PANEL_HEIGHT - 1;
    public static final int SHELL = COUNT - PORT_COUNT - 1;

    public AsteriaLayout {
        if (!front.getAxis().isHorizontal()) throw new IllegalArgumentException("Vertical ASTERIA axis");
        center = center.immutable();
    }

    public static AsteriaLayout at(BlockPos controller, Direction front) {
        return new AsteriaLayout(controller.relative(front, -PANEL_Z).above(PANEL_DROP), front);
    }

    public BlockPos controller() { return center.relative(front, PANEL_Z).below(PANEL_DROP); }

    private static int panelIndex(int x, int y) {
        int col = x + PANEL_WIDTH / 2, row = y + PANEL_DROP + PANEL_HEIGHT / 2;
        return col >= 0 && col < PANEL_WIDTH && row >= 0 && row < PANEL_HEIGHT ? row * PANEL_WIDTH + col : -1;
    }

    private static int depth(int cell) { return (cell >>> 18 & 511) - 150; }

    /** Zero-based from the top left facing the controller. Positive depth projects towards the deck. */
    public static int panelOffset(int column, int row) {
        if (column < 0 || column >= PANEL_WIDTH || row < 0 || row >= PANEL_HEIGHT)
            throw new IndexOutOfBoundsException("Outside ASTERIA service panel");
        return depth(Data.PANEL[(PANEL_HEIGHT - 1 - row) * PANEL_WIDTH + column]) - PANEL_Z;
    }

    /** Coordinates in the south-facing ASB1 archive, shared with the world mesh. */
    public static boolean isPanelCell(int x, int y, int z) {
        int slot = panelIndex(x, y);
        return slot >= 0 && z >= PANEL_Z && depth(Data.PANEL[slot]) == z;
    }

    /** The bridge bounds include the fixed ports and exclude both rings in their rest positions. */
    public boolean bridge(BlockPos world) {
        int y = world.getY() - center.getY();
        if (y < -16 || y > 8) return false;
        int dx = world.getX() - center.getX(), dz = world.getZ() - center.getZ();
        int z = dx * front.getStepX() + dz * front.getStepZ();
        return z >= 131 && z <= 150 && Math.abs(dx * front.getStepZ() - dz * front.getStepX()) <= 23;
    }

    private static final class Data {
        static final byte[][] ROWS = new byte[HEIGHT * DEPTH][];
        static final int[] PANEL = new int[PORT_COUNT + 1];
        static final int[] CELLS = read();

        private static DataInputStream open() throws IOException {
            String path = "/data/gt_shanhai/asteria/rings.bin";
            var original = AsteriaLayout.class.getResourceAsStream(path + ".gz");
            if (original != null) return AsteriaTable.original(original);
            var packed = AsteriaLayout.class.getResourceAsStream(path + ".xz");
            if (packed == null) throw new IOException("Missing ASTERIA layout");
            return AsteriaTable.unpack(packed);
        }

        static int[] read() {
            int[] packed = new int[SHELL];
            int size = 0;
            try (var in = open()) {
                if (in.readInt() != 0x41534231 || in.readInt() != COUNT) throw new IOException("Bad ASB1 header");
                for (int i = 0; i < COUNT; i++) {
                    int x = in.readShort(), y = in.readShort(), z = in.readShort(), id = in.readUnsignedByte();
                    if (Math.abs(x) > 128 || Math.abs(y) > 151 || Math.abs(z) > 150 || id > 31)
                        throw new IOException("Invalid ASB1 position");
                    int row = (z + 150) * HEIGHT + y + 151;
                    if (ROWS[row] == null) ROWS[row] = new byte[WIDTH];
                    if (ROWS[row][x + 128] != 0) throw new IOException("Duplicate ASB1 position");
                    ROWS[row][x + 128] = (byte) (id + 1);
                    int cell = (x + 128) | ((y + 151) << 9) | ((z + 150) << 18) | (id << 27);
                    // Project from the deck towards the controller. Only the frontmost block
                    // in each column is replaceable. Recessed supports remain mandatory.
                    int slot = z >= PANEL_Z ? panelIndex(x, y) : -1;
                    if (slot >= 0 && z > depth(PANEL[slot])) {
                        int behind = PANEL[slot];
                        PANEL[slot] = cell;
                        if (behind == 0) continue;
                        cell = behind;
                    }
                    if (size >= SHELL) throw new IOException("Incomplete ASB1 panel");
                    packed[size++] = cell;
                }
                if (size != SHELL || in.read() != -1) throw new IOException("Incomplete ASB1 rings");
                int anchor = PANEL[PORT_COUNT / 2];
                if (depth(anchor) != PANEL_Z || (anchor >>> 27) != PLATING)
                    throw new IOException("Invalid ASB1 controller mounting");
                for (int cell : PANEL) {
                    // Keep real casings and hatches out of both the shell scan and its render mask.
                    int row = (depth(cell) + 150) * HEIGHT + (cell >>> 9 & 511);
                    ROWS[row][cell & 511] = 0;
                }
                return packed;
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
    }

    public int material(BlockPos world) {
        int dx = world.getX() - center.getX(), dz = world.getZ() - center.getZ();
        int x = dx * front.getStepZ() - dz * front.getStepX() + 128;
        int z = dx * front.getStepX() + dz * front.getStepZ() + 150;
        int y = world.getY() - center.getY() + 151;
        if (x < 0 || y < 0 || z < 0 || x >= WIDTH || y >= HEIGHT || z >= DEPTH) return -1;
        var row = Data.ROWS[z * HEIGHT + y];
        return row == null ? -1 : row[x] - 1;
    }

    /** Shell occupies [0, SHELL). The panel follows in row order with its original materials. */
    int locate(int index, BlockPos.MutableBlockPos target) {
        int cell = index < SHELL ? Data.CELLS[index] : Data.PANEL[index - SHELL];
        int x = (cell & 511) - 128, z = depth(cell);
        target.set(center.getX() + x * front.getStepZ() + z * front.getStepX(),
                center.getY() + (cell >> 9 & 511) - 151,
                center.getZ() + z * front.getStepZ() - x * front.getStepX());
        return cell >>> 27;
    }

    // Dirty only sections occupied by the real structure, never the entire bounding box.
    public LongOpenHashSet sections() {
        var sections = new LongOpenHashSet();
        var pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < SHELL; i++) {
            locate(i, pos);
            sections.add(SectionPos.asLong(pos));
        }
        return sections;
    }

    LongOpenHashSet chunks() {
        var chunks = new LongOpenHashSet();
        for (long section : sections()) chunks.add(ChunkPos.asLong(SectionPos.x(section), SectionPos.z(section)));
        return chunks;
    }
}
