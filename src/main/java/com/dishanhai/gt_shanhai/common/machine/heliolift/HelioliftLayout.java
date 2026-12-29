package com.dishanhai.gt_shanhai.common.machine.heliolift;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.zip.GZIPInputStream;

/** Shared immutable placement and optical data, relative to the centre of the star. */
public final class HelioliftLayout {
    public enum Tier {
        STANDARD(29130, 63, 60, 63, -60, 62, 6),
        AB(45141, 77, 74, 72, -73, 75, 8),
        O(60662, 92, 88, 86, -86, 88, 8);

        private final int count, maxX, maxY, maxZ, anchorY, controllerX, beams;

        Tier(int count, int maxX, int maxY, int maxZ, int anchorY, int controllerX, int beams) {
            this.count = count;
            this.maxX = maxX;
            this.maxY = maxY;
            this.maxZ = maxZ;
            this.anchorY = anchorY;
            this.controllerX = controllerX;
            this.beams = beams;
        }

        int minCenterY(int minimum) { return minimum + maxY; }
        int maxCenterY(int exclusiveMaximum) { return exclusiveMaximum - 1 - maxY; }
        public int width() { return 2 * maxX + 1; }
        public int height() { return 2 * maxY + 1; }
        public int depth() { return 2 * maxZ + 1; }
        int controllerX() { return controllerX; }
        public String controllerId() { return "heliolift_controller_" + name().toLowerCase(Locale.ROOT); }
    }

    /** The two contacts use integer block centres. The ordered path excludes both lenses. */
    public record Beam(BlockPos source, BlockPos sink, Vec3 start, Vec3 end, List<BlockPos> path) {
        public Beam {
            source = source.immutable();
            sink = sink.immutable();
            path = path.stream().map(BlockPos::immutable).toList();
        }
    }

    private static final Map<Tier, HelioliftLayout> CACHE = new ConcurrentHashMap<>();
    private final Tier tier;
    private final boolean universal;
    private final int dockStart;
    private final List<Integer> hatchIndices;
    private static final int OUTER = 116;

    // Only the O star and its original HLL1 signature are shared. GT additions never change the old indices.
    private static final class NewStation {
        static final HelioliftLayout CORE = load(Tier.O, true, false);
        static final HelioliftLayout DOCKS = load(Tier.O, true, true);
    }

    public static HelioliftLayout unified() { return NewStation.CORE; }
    public static HelioliftLayout expanded() { return NewStation.DOCKS; }
    public boolean universal() { return universal; }
    public int dockStart() { return dockStart; }
    public int hatchCount() { return hatchIndices.size(); }
    List<Integer> hatchIndices() { return hatchIndices; }
    public BlockPos dockKey() { return controller.offset(3, -2, 3); }

    /** Original hull contacts, relative to the star. Each coupler sits one block outwards. */
    public void forEachPort(BiConsumer<BlockPos, Direction> consumer) {
        for (var port : HelioliftSite.Port.values()) consumer.accept(port.host(tier), port.outside);
    }

    /** A candidate is always an original GT panel or a service-bay port. Never replace a metered HLL1 cell. */
    public boolean hatch(int i) {
        if (i < size() || i >= buildSize()) return false;
        if (i >= dockStart) return i > dockStart && x(i) == OUTER && material(i).equals("port");
        return Math.abs(z(i)) <= 2 && (x(i) == controller.getX() && y(i) == 2
                || x(i) == controller.getX() + 3 && y(i) == -2);
    }

    public boolean inWorld(BlockPos center) {
        int left = universal ? buildWidth() / 2 : tier.width() / 2;
        return (long) center.getX() - left >= -30_000_000L
                && (long) center.getX() + buildWidth() - left - 1 <= 30_000_000L
                && Math.abs((long) center.getZ()) + buildDepth() / 2 <= 30_000_000L;
    }
    private final String[] names = new String[16];
    private final byte[] xs, ys, zs, states;
    private final BlockPos anchor;
    private final BlockPos controller;
    private final Map<BlockPos, Integer> annex;
    private final List<BlockPos> walkway;
    private final int anchorIndex;
    private final List<Beam> beams;

    public static HelioliftLayout of(Tier tier) {
        return CACHE.computeIfAbsent(tier, HelioliftLayout::load);
    }

    public Tier tier() { return tier; }
    /** Stable billable HLL1 indices. The GT-only wall and deck follow them in the same arrays. */
    public int size() { return tier.count; }
    public int buildSize() { return states.length; }
    public int buildWidth() { return universal ? 2 * OUTER + 1 : tier.maxX + 1 + Math.max(tier.maxX, controller.getX() + 3); }
    public int buildDepth() { return universal ? 2 * OUTER + 1 : tier.depth(); }
    public List<BlockPos> walkway() { return walkway; }
    public int findBuild(BlockPos relative) {
        int index = find(relative);
        return index >= 0 ? index : annex.getOrDefault(relative, -1);
    }
    public int x(int i) { return xs[i]; }
    public int y(int i) { return ys[i]; }
    public int z(int i) { return zs[i]; }
    public String material(int i) { return names[states[i] >>> 2]; }
    public int panel(int i) { return states[i] & 3; }
    /** Within one layout, equal keys resolve to the same block state. The polar anchor is a special flare. */
    public int panelKey(int i) { return i == anchorIndex ? names.length * 4 : states[i]; }
    int paletteSize() { return names.length * 4 + 1; }
    public List<Beam> beams() { return beams; }
    public BlockPos anchor() { return anchor; }
    /** Flush with the four frame ribs of the eastern equatorial tower. */
    public BlockPos controller() { return controller; }
    public int anchorIndex() { return anchorIndex; }

    private static HelioliftLayout load(Tier tier) {
        return load(tier, false, false);
    }

    private static HelioliftLayout load(Tier tier, boolean universal, boolean bays) {
        String path = "/data/gt_shanhai/heliolift/" + tier.name().toLowerCase(Locale.ROOT) + ".bin.gz";
        try (var raw = HelioliftLayout.class.getResourceAsStream(path)) {
            if (raw == null) throw new IOException("Missing layout");
            try (var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw)))) {
                return new HelioliftLayout(tier, in, universal, bays);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot load " + path, e);
        }
    }

    // HLL1 is generated by tools/heliolift/layout.py. All allocation limits come from the tier.
    private HelioliftLayout(Tier tier, DataInputStream in, boolean universal, boolean bays) throws IOException {
        this.universal = universal;
        this.tier = tier;
        if (in.readInt() != 0x484c4c31 || in.readInt() != tier.count || in.readUnsignedByte() != names.length)
            throw new IOException("Invalid HLL1 header");
        int[] panels = new int[names.length];
        for (int i = 0; i < names.length; i++) {
            names[i] = in.readUTF();
            panels[i] = in.readUnsignedByte();
            if (!names[i].matches("[a-z]{2,16}") || (i > 0 && names[i].compareTo(names[i - 1]) <= 0)
                    || panels[i] < 1 || panels[i] > 4)
                throw new IOException("Invalid HLL1 palette");
        }
        controller = new BlockPos(tier.controllerX(), 0, 0);
        var parts = platform();
        if (universal) collar(parts);
        dockStart = tier.count + parts.size();
        if (bays) serviceBays(parts);
        int length = tier.count + parts.size();
        in.readFully(xs = new byte[length], 0, tier.count);
        in.readFully(ys = new byte[length], 0, tier.count);
        in.readFully(zs = new byte[length], 0, tier.count);
        in.readFully(states = new byte[length], 0, tier.count);
        int previous = -1;
        for (int i = 0; i < size(); i++) {
            int pos = key(x(i), y(i), z(i));
            int slot = states[i] >>> 2;
            if (pos <= previous || Math.abs(x(i)) > tier.maxX || Math.abs(y(i)) > tier.maxY
                    || Math.abs(z(i)) > tier.maxZ || slot >= names.length || panel(i) >= panels[slot])
                throw new IOException("Invalid HLL1 cell " + i);
            previous = pos;
        }
        if (y(0) != -tier.maxY || y(size() - 1) != tier.maxY) throw new IOException("Unexpected vertical bounds");

        anchor = new BlockPos(0, tier.anchorY, 0);
        if (find(controller) >= 0) throw new IOException("Occupied east tower controller");
        for (var rib : List.of(controller.above(3), controller.below(3), controller.north(3), controller.south(3))) {
            int index = find(rib);
            if (index < 0 || !material(index).equals("frame")) throw new IOException("Missing east tower rib");
        }
        anchorIndex = find(anchor);
        if (anchorIndex < 0 || !material(anchorIndex).equals("flare") || panel(anchorIndex) != 0)
            throw new IOException("Missing lower tower beacon");
        if (in.readUnsignedByte() != tier.beams) throw new IOException("Invalid beam count");
        var used = new HashSet<BlockPos>();
        used.add(anchor);
        used.add(controller);
        var paths = new ArrayList<Beam>(tier.beams);
        for (int i = 0; i < tier.beams; i++) paths.add(readBeam(in, used));
        if (in.read() != -1) throw new IOException("Trailing HLL1 data");
        beams = List.copyOf(paths);
        var indices = new HashMap<BlockPos, Integer>();
        for (var part : parts) {
            int slot = Arrays.binarySearch(names, part.material());
            var pos = part.pos();
            if (slot < 0 || Math.abs(pos.getX()) > buildWidth() / 2 + 1 || Math.abs(pos.getZ()) > buildDepth() / 2
                    || Math.abs(pos.getY()) > tier.maxY || find(pos) >= 0 || !used.add(pos))
                throw new IOException("Invalid east tower panel at " + pos);
            int i = size() + indices.size();
            indices.put(pos, i);
            xs[i] = (byte) pos.getX();
            ys[i] = (byte) pos.getY();
            zs[i] = (byte) pos.getZ();
            states[i] = (byte) (slot << 2);
        }
        annex = Map.copyOf(indices);
        var sockets = new ArrayList<Integer>();
        for (int i = size(); i < buildSize(); i++) if (hatch(i)) sockets.add(i);
        hatchIndices = List.copyOf(sockets);
        var clear = new ArrayList<BlockPos>();
        for (int x = 1; x <= 3; x++) for (int y = -1; y <= 1; y++) for (int z = -2; z <= 2; z++) {
            var pos = controller.offset(x, y, z);
            if (find(pos) >= 0 || !used.add(pos)) throw new IOException("Obstructed east deck at " + pos);
            clear.add(pos);
        }
        walkway = List.copyOf(clear);
    }

    private record Panel(BlockPos pos, String material) {}

    /** The east face and the landing share one blueprint for construction, GT validation and JEI. */
    private List<Panel> platform() {
        String light = switch (tier) { case STANDARD -> "amber"; case AB -> "ice"; case O -> "violet"; };
        var parts = new ArrayList<Panel>();
        // Front elevation as seen from the landing. Keep the central console at eye level.
        String[] face = {"FNNNF", "FAGAF", "LG@GL", "FAGAF", "FFNFF"};
        for (int row = 0; row < face.length; row++) for (int col = 0; col < face[row].length(); col++) {
            char cell = face[row].charAt(col);
            if (cell == '@') continue;
            parts.add(new Panel(controller.offset(0, 2 - row, col - 2), switch (cell) {
                case 'F' -> "frame";
                case 'A' -> "armor";
                case 'G' -> "graphite";
                case 'N' -> "nickel";
                case 'L' -> light;
                default -> throw new IllegalArgumentException("Unknown east tower material");
            }));
        }
        for (int x = 1; x <= 3; x++) for (int z = -2; z <= 2; z++) {
            String material = Math.abs(z) == 2 ? (x == 3 ? light : "nickel") : x == 3 ? "frame" : "armor";
            parts.add(new Panel(controller.offset(x, -2, z), material));
        }
        for (int z : new int[]{-1, 1}) {
            parts.add(new Panel(controller.offset(1, -3, z), "frame"));
            parts.add(new Panel(controller.offset(2, -3, z), "graphite"));
        }
        return parts;
    }

    /** Two outer rails, an armoured equatorial deck and twelve load-bearing radial trusses. */
    private static void collar(List<Panel> parts) {
        for (int z = -112; z <= 112; z++) for (int x = -112; x <= 112; x++) {
            double radius = Math.hypot(x, z);
            if (radius < 102.5 || radius >= 111.5) continue;
            int lane = (int) Math.round(radius) - 107;
            int segment = (int) Math.round(Math.atan2(z, x) * 192 / Math.PI);
            boolean seam = Math.floorMod(segment, 8) == 0;
            boolean rib = Math.abs(segment - Math.round(segment / 32f) * 32) <= 1;
            int edge = Math.abs(lane);
            for (int y = -6; y <= 6; y++) {
                String material;
                if (y == -3) material = edge == 4 ? "frame" : seam ? "nickel" : "armor";
                else if (edge == 4 && y == -2) material = seam ? "node" : "claret";
                else if (rib && Math.abs(y) <= 4 && (edge == 4 || Math.abs(y) == 4))
                    material = edge == 4 && y == 0 ? "red" : "frame";
                else if (edge == 3 && (y == 3 || y == -4)) material = seam ? "circuit" : "alloy";
                else if (edge == 3 && (y == 2 || y == -5)) material = "red";
                else if (seam && edge == 3 && y >= -2 && y <= 1) material = "frame";
                else if (rib && edge <= 1 && Math.abs(y) >= 5) material = y == 6 ? "violet" : "fins";
                else continue;
                parts.add(new Panel(new BlockPos(x, y, z), material));
            }
        }
        // Keep the east-facing rack on the edge of the original platform accessible from +X.
        for (int sign : new int[]{-1, 1}) for (int u = 91; u <= 102; u++) for (int v = -2; v <= 2; v++) {
            String key = Math.abs(v) == 2 ? "frame" : v == 0 && u % 3 == 0 ? "circuit" : "graphite";
            parts.add(new Panel(new BlockPos(sign * u, -3, v), key));
        }
    }

    /** The port next to the south rail starts a paired expansion. The 12 service faces on each end stay exposed. */
    private void serviceBays(List<Panel> parts) {
        parts.add(new Panel(dockKey(), "port"));
        for (int side : new int[]{-1, 1}) {
            for (int x = 96; x <= OUTER; x++) for (int dy = -8; dy <= 8; dy++) for (int dz = -11; dz <= 11; dz++) {
                int vertical = Math.abs(dy), across = Math.abs(dz);
                int bevel = vertical + across;
                if (bevel > 15) continue;
                boolean edge = vertical == 8 || across == 11 || bevel == 15;
                boolean bulkhead = x == OUTER || x == 96;
                boolean rib = x % 5 == 1;
                String key;
                if (bulkhead && x == OUTER && (dy == -2 || dy == 2) && across <= 7 && across % 3 == 1)
                    key = "port";
                else if (bulkhead && edge || rib && edge) key = "frame";
                else if (edge && bevel == 15) key = "red";
                else if (bulkhead && (vertical == 4 || across == 9)) key = "nickel";
                else if (bulkhead && dy == 0 && across <= 7) key = "circuit";
                else if (edge && vertical == 8 && across >= 3) key = "fins";
                else if (edge || bulkhead) key = rib ? "graphite" : "armor";
                else if (dy == -7 && across == 0) key = "node";
                else continue;
                parts.add(new Panel(new BlockPos(x, dy + 16, side * 26 + dz), key));
            }
            for (int x = 101; x <= 105; x++) for (int z = 23; z <= 29; z++)
                for (int y = 4; y < 8; y++) {
                    if (x == 101 || x == 105 || z == 23 || z == 29)
                        parts.add(new Panel(new BlockPos(x, y, z * side), y == 6 ? "red" : "frame"));
                }
        }
    }

    // The four dense byte columns are ordered by Y, Z, X. No per-cell object or lookup table.
    private static int key(int x, int y, int z) {
        return ((y + 128) << 16) | ((z + 128) << 8) | (x + 128);
    }

    /** Lookup by offset from the star centre. Empty space and out-of-bounds offsets return -1. */
    public int find(BlockPos pos) {
        if (pos.getX() < -tier.maxX || pos.getX() > tier.maxX
                || pos.getY() < -tier.maxY || pos.getY() > tier.maxY
                || pos.getZ() < -tier.maxZ || pos.getZ() > tier.maxZ) return -1;
        int target = key(pos.getX(), pos.getY(), pos.getZ());
        int lo = 0, hi = size() - 1;
        while (lo <= hi) {
            int i = (lo + hi) >>> 1;
            int value = key(x(i), y(i), z(i));
            if (value == target) return i;
            if (value < target) lo = i + 1;
            else hi = i - 1;
        }
        return -1;
    }

    private static BlockPos position(DataInputStream in) throws IOException {
        return new BlockPos(in.readByte(), in.readByte(), in.readByte());
    }

    private Vec3 contact(DataInputStream in, BlockPos pos, Set<BlockPos> used) throws IOException {
        int i = find(pos);
        if (i < 0 || !material(i).equals("flare") || !used.add(pos)) throw new IOException("Invalid beam lens");
        Vec3 v = new Vec3(in.readDouble(), in.readDouble(), in.readDouble());
        double edge = Math.max(Math.abs(v.x - x(i)), Math.max(Math.abs(v.y - y(i)), Math.abs(v.z - z(i))));
        if (edge != 0.5) throw new IOException("Beam misses lens face");
        return v;
    }

    private Beam readBeam(DataInputStream in, Set<BlockPos> used) throws IOException {
        var source = position(in);
        var sink = position(in);
        var start = contact(in, source, used);
        var end = contact(in, sink, used);
        int count = in.readUnsignedByte();
        if (count < 1 || count > 32) throw new IOException("Invalid beam length");
        var path = new ArrayList<BlockPos>(count);
        var previous = source;
        for (int i = 0; i < count; i++) {
            var pos = position(in);
            if (pos.distManhattan(previous) != 1 || find(pos) >= 0 || !used.add(pos))
                throw new IOException("Invalid beam air path");
            path.add(pos);
            previous = pos;
        }
        if (previous.distManhattan(sink) != 1) throw new IOException("Beam misses receiver");
        return new Beam(source, sink, start, end, path);
    }
}
