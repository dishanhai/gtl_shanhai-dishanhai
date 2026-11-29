package com.dishanhai.gt_shanhai.common.machine.starlifter;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Material addresses are defined by the rest pose and are independent of world and camera coordinates. */
public final class StarLifterMaterialLayout {
    public static final int SECTORS = 64;
    public static final int RING_SURFACES = StarLifterGeometry.Surface.values().length;
    public static final int FIXED_START = StarLifterGeometry.RINGS.size() * RING_SURFACES * SECTORS;
    public static final int MAX_SLOTS = 8192;

    public record Fixture(int slot, BlockPos pos, char symbol, int distance) {}

    private StarLifterMaterialLayout() {}

    public static List<Fixture> fixtures() { return Layout.FIXTURES; }
    static Long2IntOpenHashMap positions() { return Layout.POSITIONS; }
    static int size() { return FIXED_START + fixtures().size(); }
    public static float ringOrigin(int ring) { return Layout.RING_ORIGINS[ring]; }

    static float delay(int slot) {
        if (slot >= FIXED_START) return Math.min(fixtures().get(slot - FIXED_START).distance * .75f, 47);
        int ring = slot / (RING_SURFACES * SECTORS);
        float angle = (slot % SECTORS + .5f) / SECTORS - ringOrigin(ring);
        return 26 + 48 * Math.abs(angle - Math.round(angle)) + 3 * ring;
    }

    private static final class Layout {
        private static final List<Fixture> FIXTURES;
        private static final Long2IntOpenHashMap POSITIONS = new Long2IntOpenHashMap();
        private static final float[] RING_ORIGINS = new float[StarLifterGeometry.RINGS.size()];

        static {
            POSITIONS.defaultReturnValue(-1);
            var cells = new ArrayList<Fixture>();
            int[] anchor = {-1};
            StarLifterStructure.forEachFixedPreviewBlock((x, y, z, symbol) -> {
                var pos = new BlockPos(x, y, z);
                int slot = FIXED_START + cells.size();
                if (symbol == '~') anchor[0] = cells.size();
                cells.add(new Fixture(slot, pos, symbol, 0));
                POSITIONS.put(pos.asLong(), slot);
            });
            if (FIXED_START + cells.size() > MAX_SLOTS) throw new IllegalStateException("Star Lifter material atlas overflow");
            var distances = new int[cells.size()];
            Arrays.fill(distances, -1);
            var queue = new ArrayDeque<Integer>();
            queue.add(anchor[0]);
            distances[anchor[0]] = 0;
            while (!queue.isEmpty()) {
                int i = queue.removeFirst();
                for (Direction side : Direction.values()) {
                    int next = POSITIONS.get(cells.get(i).pos.relative(side).asLong()) - FIXED_START;
                    if (next < 0 || distances[next] >= 0) continue;
                    distances[next] = distances[i] + 1;
                    queue.addLast(next);
                }
            }
            var controller = cells.get(anchor[0]).pos;
            for (int i = 0; i < cells.size(); i++) {
                var cell = cells.get(i);
                int distance = distances[i] >= 0 ? distances[i] : cell.pos.distManhattan(controller);
                cells.set(i, new Fixture(cell.slot, cell.pos, cell.symbol, distance));
            }
            FIXTURES = List.copyOf(cells);

            var rings = StarLifterGeometry.RINGS;
            var rest = rings.stream().map(ring -> ring.orientation(0).invert()).toList();
            var point = new Vector3f();
            for (int i = 0; i < rings.size(); i++) {
                rest.get(i).transform(point.set(controller.getX(), controller.getY(), controller.getZ()));
                RING_ORIGINS[i] = (float) (Math.atan2(point.z, point.x) / (2 * Math.PI));
            }
            StarLifterStructure.forEachMovingMaterialBlock((x, y, z, symbol) -> {
                float scale = StarLifterGeometry.DEFAULT_RADIUS;
                double best = Double.POSITIVE_INFINITY;
                int ring = 0, sector = 0;
                for (int i = 0; i < rings.size(); i++) {
                    rest.get(i).transform(point.set(x / scale, y / scale, z / scale));
                    double radial = Math.hypot(point.x, point.z) - rings.get(i).radius();
                    double error = radial * radial + point.y * point.y;
                    if (error >= best) continue;
                    best = error;
                    ring = i;
                    sector = Math.floorMod((int) Math.floor(Math.atan2(point.z, point.x) / (2 * Math.PI) * SECTORS), SECTORS);
                }
                POSITIONS.put(BlockPos.asLong(x, y, z), (ring * RING_SURFACES + symbol - 'B') * SECTORS + sector);
            });
        }
    }
}
